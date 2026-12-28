package com.goelinfosys.tuitionmanager.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.goelinfosys.tuitionmanager.MainActivity
import com.goelinfosys.tuitionmanager.R
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.data.repo.Snapshot
import com.goelinfosys.tuitionmanager.domain.schedule.DayClass

/** Notifications go to the teacher only. Nothing is ever sent to students or parents. */
object Notifier {
    const val CH_FEES = "fees"
    const val CH_ATTENDANCE = "attendance"
    private const val ID_FEES = 1001

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_FEES, "Fee reminders", NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(CH_ATTENDANCE, "Automatic attendance", NotificationManager.IMPORTANCE_LOW))
    }

    fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun openApp(context: Context, route: String): PendingIntent {
        val i = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_ROUTE, route)
        }
        return PendingIntent.getActivity(context, route.hashCode(), i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    fun fees(context: Context, title: String, lines: List<String>) {
        if (!canPost(context)) return
        val style = NotificationCompat.InboxStyle()
        lines.take(6).forEach { style.addLine(it) }
        val n = NotificationCompat.Builder(context, CH_FEES)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(lines.firstOrNull() ?: "")
            .setStyle(style)
            .setContentIntent(openApp(context, "fees"))
            .setAutoCancel(true)
            .build()
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(ID_FEES, n)
    }

    fun driveNeedsSignIn(context: Context) {
        if (!canPost(context)) return
        val n = NotificationCompat.Builder(context, CH_FEES)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Google Drive backup paused")
            .setContentText("Open Settings and turn on Drive backup again to sign in.")
            .setContentIntent(openApp(context, "settings"))
            .setAutoCancel(true)
            .build()
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(1002, n)
    }

    /** BR-39: shown while the from and to times of a class are being recorded. Android requires it. */
    fun classTimes(context: Context, text: String) = NotificationCompat.Builder(context, CH_ATTENDANCE)
        .setSmallIcon(R.drawable.ic_launcher_foreground)
        .setContentTitle(context.getString(R.string.class_times_running))
        .setContentText(text)
        .setContentIntent(openApp(context, "home"))
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .build()

    fun autoMarked(context: Context, snap: Snapshot, dc: DayClass, note: String? = null) {
        if (!canPost(context)) return
        val name = snap.studentFor(dc.enrolmentId)?.name ?: "Student"
        val sessionKey = dc.enrolmentId + dc.on + dc.start
        val text = listOfNotNull("$name, ${Dates.showTime(dc.start)}. Open the app to undo.", note).joinToString(" ")
        val n = NotificationCompat.Builder(context, CH_ATTENDANCE)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Class marked as held")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openApp(context, "home"))
            .setAutoCancel(true)
            .build()
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(sessionKey.hashCode(), n)
    }
}
