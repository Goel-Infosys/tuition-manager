package com.goelinfosys.tuitionmanager.work

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.goelinfosys.tuitionmanager.TuitionApp
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.domain.schedule.AutoAttendance
import com.goelinfosys.tuitionmanager.domain.schedule.AutoCandidate
import com.goelinfosys.tuitionmanager.domain.schedule.Fix
import com.goelinfosys.tuitionmanager.domain.schedule.Place
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalTime
import java.util.concurrent.Executors
import kotlin.coroutines.resume

object PhoneLocation {
    fun hasForeground(c: Context) =
        ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun hasBackground(c: Context) =
        ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** One location fix from the phone's own GPS or network provider. No Google Play Services. */
    @SuppressLint("MissingPermission")
    suspend fun current(c: Context): Location? {
        if (!hasForeground(c)) return null
        val lm = c.getSystemService(LocationManager::class.java) ?: return null
        val provider = when {
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            else -> return null
        }
        return withTimeoutOrNull(30_000) {
            suspendCancellableCoroutine { cont ->
                val signal = androidx.core.os.CancellationSignal()
                cont.invokeOnCancellation { signal.cancel() }
                LocationManagerCompat.getCurrentLocation(lm, provider, signal, Executors.newSingleThreadExecutor()) { loc ->
                    if (cont.isActive) cont.resume(loc)
                }
            }
        }
    }
}

/** BR-10 to BR-12: checks every 15 minutes; only does work while a class with a saved place is running. */
class AutoAttendanceWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as TuitionApp
        if (!app.settings.current().autoAttendanceOn) return Result.success()
        if (!PhoneLocation.hasBackground(applicationContext)) return Result.success()

        val snap = app.repo.snapshotNow()
        val today = Dates.today()
        val now = LocalTime.now(Dates.clock)
        val candidates = snap.classesOn(today).mapNotNull { dc ->
            val e = snap.enrolmentById[dc.enrolmentId] ?: return@mapNotNull null
            if (!e.autoAttendance || e.placeLat == null || e.placeLng == null) return@mapNotNull null
            AutoCandidate(dc, Place(e.placeLat, e.placeLng))
        }
        // No class running now: do not even ask for a location (saves battery).
        val running = candidates.any { !now.isBefore(it.dayClass.start) && now.isBefore(it.dayClass.end) && it.dayClass.status == null }
        if (!running) return Result.success()

        val loc = PhoneLocation.current(applicationContext) ?: return Result.success()
        val fix = Fix(loc.latitude, loc.longitude, if (loc.hasAccuracy()) loc.accuracy else 999f)
        AutoAttendance.toMark(now, fix, candidates).forEach { dc ->
            app.repo.mark(dc, "held", by = "auto")
            val name = snap.studentFor(dc.enrolmentId)?.name ?: "Student"
            Notifier.autoMarked(applicationContext, dc.enrolmentId + dc.on + dc.start,
                "$name, ${Dates.showTime(dc.start)}. Open the app to undo.")
        }
        return Result.success()
    }
}
