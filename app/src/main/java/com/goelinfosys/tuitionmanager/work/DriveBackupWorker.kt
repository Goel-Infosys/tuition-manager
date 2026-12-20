package com.goelinfosys.tuitionmanager.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.goelinfosys.tuitionmanager.TuitionApp
import com.goelinfosys.tuitionmanager.backup.DriveBackup
import com.goelinfosys.tuitionmanager.backup.DriveConsentNeeded

/** FR-67: once a day, when the phone is online, upload a backup to Google Drive. */
class DriveBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as TuitionApp
        if (!app.settings.current().driveBackupOn) return Result.success()
        return try {
            DriveBackup.backupNow(app)
            Result.success()
        } catch (e: DriveConsentNeeded) {
            Notifier.driveNeedsSignIn(applicationContext)
            Result.success()
        } catch (e: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}
