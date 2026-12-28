package com.goelinfosys.tuitionmanager.work

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.goelinfosys.tuitionmanager.TuitionApp
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.domain.schedule.ClassVisits
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.temporal.ChronoUnit

/**
 * BR-39: records when the teacher reaches and leaves a student's place. Runs from 20 minutes before a
 * class until the teacher has left, with a notification. A background check cannot do this: Android gives
 * a closed app a location only a few times an hour.
 */
class ClassTimeService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var loop: Job? = null
    private var awake: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val shown = runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, Notifier.classTimes(this, intent?.getStringExtra(EXTRA_TEXT).orEmpty()),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        }.onFailure { Log.w(TAG, "Not allowed to record class times", it) }.isSuccess
        if (!shown) stopSelf()
        else if (loop?.isActive != true) loop = scope.launch { follow() }
        return START_NOT_STICKY
    }

    private suspend fun follow() {
        val app = application as TuitionApp
        awake = getSystemService(PowerManager::class.java)?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "tuition:class-time")
            ?.apply { setReferenceCounted(false) }
        val visits = ClassVisits()
        var failures = 0
        while (failures < 5) {
            awake?.acquire(10 * 60_000L)
            val wait = try {
                check(app, visits).also { failures = 0 } ?: break
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // For example the database being replaced by a restore. Try again in a minute.
                Log.w(TAG, "Class time check failed", e)
                failures++
                60L
            }
            delay(wait * 1000)
        }
        stopSelf()
    }

    /** One check. Returns the seconds until the next one, or null when no class needs it any more. */
    private suspend fun check(app: TuitionApp, visits: ClassVisits): Long? {
        if (!app.settings.current().autoAttendanceOn || !PhoneLocation.hasForeground(this)) return null
        val before = app.repo.snapshotNow().autoCandidates(Dates.today())
        if (!visits.needed(Dates.timeNow(), before)) return null
        val fix = PhoneLocation.current(this, goodMetres = 100f, staleMs = 30_000)?.toFix()
        // Read again: finding the location can take 25 seconds, and the teacher may have marked the class.
        val snap = app.repo.snapshotNow()
        val today = snap.autoCandidates(Dates.today())
        val now = Dates.timeNow().truncatedTo(ChronoUnit.MINUTES)
        visits.check(now, fix, today).forEach { u ->
            val marked = u.mark && app.repo.mark(u.dayClass, "held", by = "auto")
            app.repo.setClassTimes(u.dayClass, u.arrived, u.left)
            if (marked) Notifier.autoMarked(this, snap, u.dayClass)
        }
        return visits.nextCheckSeconds(now, today).takeIf { visits.needed(now, today) }
    }

    override fun onDestroy() {
        scope.cancel()
        awake?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "ClassTime"
        private const val NOTIFICATION_ID = 1003
        private const val EXTRA_TEXT = "text"

        /**
         * Starts recording when a class is near. False when there is nothing to record, or when Android refuses:
         * a closed app may start it only with unrestricted battery use.
         */
        suspend fun startIfNeeded(app: TuitionApp): Boolean {
            if (!app.settings.current().autoAttendanceOn || !PhoneLocation.hasForeground(app) || !PhoneLocation.hasBackground(app)) return false
            val snap = app.repo.snapshotNow()
            val now = Dates.timeNow()
            val today = snap.autoCandidates(Dates.today())
            if (!ClassVisits.anyNear(now, today)) return false
            val dc = today.map { it.dayClass }.filter { it.status == null || it.status == "held" }
                .let { list -> list.firstOrNull { now < it.end } ?: list.last() }
            val name = snap.studentFor(dc.enrolmentId)?.name.orEmpty()
            val intent = Intent(app, ClassTimeService::class.java).putExtra(EXTRA_TEXT, "$name, ${Dates.showTime(dc.start)}")
            return try {
                ContextCompat.startForegroundService(app, intent)
                true
            } catch (e: IllegalStateException) {
                Log.i(TAG, "Android did not allow the class time service to start", e)
                false
            }
        }
    }
}
