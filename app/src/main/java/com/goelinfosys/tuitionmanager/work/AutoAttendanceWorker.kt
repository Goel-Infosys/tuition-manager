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
import android.os.Build
import android.os.SystemClock
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalTime

object PhoneLocation {
    /** Precise or approximate location allowed. */
    fun hasForeground(c: Context) =
        ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun hasBackground(c: Context) =
        ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun isOn(c: Context): Boolean =
        c.getSystemService(LocationManager::class.java)?.let { LocationManagerCompat.isLocationEnabled(it) } ?: false

    /** R2: a last-known fix older than this is not trusted as "where I am now". */
    const val STALE_MS = 120_000L

    /** Precise location allowed. Without it Android gives fixes of a few km, too rough to save a place. */
    fun hasPrecise(c: Context) =
        ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Opens this app's page in Android settings, where Location can be set to precise. */
    fun openAppSettings(c: Context) = c.startActivity(
        android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", c.packageName, null))
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
    )

    private fun ageMs(l: Location) = (SystemClock.elapsedRealtimeNanos() - l.elapsedRealtimeNanos) / 1_000_000

    private fun acc(l: Location) = if (l.hasAccuracy()) l.accuracy else 9999f

    /**
     * One location fix from the phone's own providers (fused on Android 12+, GPS, network). No Google Play Services.
     * A fresh, good last-known fix is used at once. Otherwise all providers are asked together and the first fix
     * within [goodMetres] wins; if none is that good by [timeoutMs], the best one received (or a last-known fix
     * under 10 minutes old) is returned.
     */
    @SuppressLint("MissingPermission")
    suspend fun current(c: Context, timeoutMs: Long = 25_000, goodMetres: Float = 50f): Location? {
        if (!hasForeground(c)) return null
        val lm = c.getSystemService(LocationManager::class.java) ?: return null
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= 31 && LocationManager.FUSED_PROVIDER in lm.allProviders &&
                lm.isProviderEnabled(LocationManager.FUSED_PROVIDER)) add(LocationManager.FUSED_PROVIDER)
            if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) add(LocationManager.GPS_PROVIDER)
            if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) add(LocationManager.NETWORK_PROVIDER)
        }
        if (providers.isEmpty()) return null
        val lastKnown = providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
        lastKnown.filter { ageMs(it) < STALE_MS && acc(it) <= goodMetres }.minByOrNull(::acc)?.let { return it }

        val got = Channel<Location?>(Channel.UNLIMITED)
        var best: Location? = null
        val signals = providers.map { p ->
            android.os.CancellationSignal().also { sig ->
                LocationManagerCompat.getCurrentLocation(lm, p, sig, ContextCompat.getMainExecutor(c)) { got.trySend(it) }
            }
        }
        try {
            withTimeoutOrNull(timeoutMs) {
                repeat(providers.size) {
                    val l = got.receive() ?: return@repeat
                    if (best == null || acc(l) < acc(best!!)) best = l
                    if (acc(l) <= goodMetres) return@withTimeoutOrNull
                }
            }
        } finally {
            signals.forEach { it.cancel() }
        }
        // Only a fix from the last 2 minutes may stand in for a fresh one; an older one may be from the road.
        return best ?: lastKnown.filter { ageMs(it) < STALE_MS }.minByOrNull(::acc)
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
