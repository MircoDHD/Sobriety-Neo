package com.katiearose.sobriety.notifications

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.text.format.DateUtils
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.katiearose.sobriety.R
import com.katiearose.sobriety.activities.Settings
import com.katiearose.sobriety.backup.AutoBackup
import com.katiearose.sobriety.utils.DiagnosticsLog
import com.katiearose.sobriety.utils.getSharedPref

/**
 * Optional notifications about the automatic backups (Sobriety Neo, both off by default,
 * Settings → Data): one after a backup was made, and one when the time set for it is over and there
 * is none. When that is, is calculated in [AutoBackup.checkMissed].
 *
 * Both are silent ([NotificationManager.IMPORTANCE_LOW]): they are for looking up, and backups
 * usually run at night. They replace each other, so there is never more than one. They contain
 * nothing about the user's entries, so the lock screen may show them.
 */
object BackupNotification {

    const val PREF_DONE = "auto_backup_notify_done"
    const val PREF_MISSED = "auto_backup_notify_missed"

    private const val CHANNEL_ID = "auto_backup"
    private const val NOTIFICATION_ID = 4312
    private const val REQUEST_OPEN = 4313

    fun wantsMissed(context: Context) = context.getSharedPref().getBoolean(PREF_MISSED, false)

    /** After an automatic backup: says when it was made. An older "no backup" is over now. */
    fun onDone(context: Context) {
        cancel(context)
        if (context.getSharedPref().getBoolean(PREF_DONE, false))
            post(context, R.string.auto_backup_done, lastBackup(context))
    }

    /** The time for the backup is over: says what went wrong, or that the conditions never fit. */
    fun onMissed(context: Context) {
        val reason = AutoBackup.lastProblem(context)?.let { context.getString(R.string.auto_backup_last_problem, context.getString(it)) }
            ?: context.getString(R.string.auto_backup_missed_conditions)
        post(context, R.string.auto_backup_missed, reason + "\n" + lastBackup(context))
        DiagnosticsLog.event("auto_backup_missed")
    }

    fun cancel(context: Context) = NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)

    /** "Last backup: 23 December, 03:10" or "No backup yet"; also used in the settings. */
    fun lastBackup(context: Context): String {
        val last = AutoBackup.lastSuccess(context)
        if (last <= 0L) return context.getString(R.string.auto_backup_never)
        val time = DateUtils.formatDateTime(context, last, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME)
        return context.getString(R.string.auto_backup_last, time)
    }

    private fun post(context: Context, @StringRes title: Int, text: String) {
        if (!MilestoneNotifier.hasPermission(context)) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        // Creating a channel that exists changes nothing but its name.
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.auto_backup_category), NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(
            context, REQUEST_OPEN,
            Intent(context, Settings::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification: Notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.sobriety_monochrome)
            .setContentTitle(context.getString(title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission taken away in the meantime: nothing to do.
        }
    }
}
