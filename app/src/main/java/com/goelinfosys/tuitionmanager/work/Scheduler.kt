package com.goelinfosys.tuitionmanager.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

object Scheduler {
    private const val FEES = "fee-reminders"
    private const val AUTO = "auto-attendance"
    private const val DRIVE = "drive-backup"

    /** Daily fee reminder near the chosen hour, and a 15 minute attendance check (WorkManager minimum). */
    fun ensure(context: Context, reminderHour: Int = 9, replace: Boolean = false) {
        val wm = WorkManager.getInstance(context)
        val now = LocalDateTime.now()
        var next = now.with(LocalTime.of(reminderHour, 0))
        if (!next.isAfter(now)) next = next.plusDays(1)
        val delay = Duration.between(now, next).toMinutes()
        val fees = PeriodicWorkRequestBuilder<FeeReminderWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(delay, TimeUnit.MINUTES)
            .build()
        wm.enqueueUniquePeriodicWork(FEES, if (replace) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP, fees)
        val auto = PeriodicWorkRequestBuilder<AutoAttendanceWorker>(15, TimeUnit.MINUTES).build()
        wm.enqueueUniquePeriodicWork(AUTO, ExistingPeriodicWorkPolicy.KEEP, auto)
        // Drive backup: daily, only with internet; the worker does nothing unless the teacher turned it on.
        val drive = PeriodicWorkRequestBuilder<DriveBackupWorker>(1, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        wm.enqueueUniquePeriodicWork(DRIVE, ExistingPeriodicWorkPolicy.KEEP, drive)
    }
}
