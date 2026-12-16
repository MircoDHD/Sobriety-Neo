package com.katiearose.sobriety.notifications

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import com.katiearose.sobriety.R
import com.katiearose.sobriety.activities.HelpNow
import com.katiearose.sobriety.utils.Feature
import com.katiearose.sobriety.utils.getSharedPref
import com.katiearose.sobriety.utils.isFeatureOn

/**
 * Silent ongoing notification for the 15-minute "wait out the craving" timer on the Help now
 * screen (Sobriety Neo, on by default, Settings → Notifications).
 *
 * On Android 16 (API 36) and newer this requests promotion to a Live Update chip in the status
 * bar and on the lock screen via [Notification.Builder.setRequestPromotedOngoing]. No short
 * critical text is set on purpose: it would replace the ticking countdown in the status bar chip
 * with a fixed word. The platform [Notification.Builder] is used
 * directly because the bundled androidx.core version predates the promoted ongoing APIs.
 *
 * Promotion requirements satisfied here: ongoing, non-empty content title, standard style (no
 * custom RemoteViews), not colorized, not a group summary, channel importance
 * [NotificationManager.IMPORTANCE_DEFAULT] (not MIN), and
 * `POST_PROMOTED_NOTIFICATIONS` declared in AndroidManifest.xml.
 *
 * Privacy: neutral text only, never an entry name, so [Notification.VISIBILITY_PUBLIC] is safe
 * on the lock screen. If `POST_NOTIFICATIONS` is not granted on Android 13+, posting is silently
 * skipped (this feature never prompts for permission on its own).
 */
object WaitTimerNotification {

    const val PREF_ENABLED = "wait_timer_notification"

    private const val CHANNEL_ID = "wait_timer"
    private const val REQUEST_OPEN = 4205
    private const val NOTIFICATION_ID = 4206
    /** Same key as [Notification.EXTRA_REQUEST_PROMOTED_ONGOING], for base Android 16 (API 36.0). */
    private const val EXTRA_REQUEST_PROMOTED_ONGOING = "android.requestPromotedOngoing"

    /** On by default unless the user turned the setting or the Help now feature off. */
    fun isEnabled(context: Context): Boolean =
        context.getSharedPref().getBoolean(PREF_ENABLED, true) && context.isFeatureOn(Feature.HELP_NOW)

    /**
     * Posts or updates the ongoing countdown notification targeting [endWallClockMillis].
     *
     * Idempotent: repeated calls reuse [NOTIFICATION_ID] with `setOnlyAlertOnce(true)` so
     * restoring the Help now screen does not re-alert or duplicate the notification.
     * `setTimeoutAfter` ensures Android dismisses it automatically when the timer runs out even
     * if the user does not return to the app.
     */
    fun show(context: Context, endWallClockMillis: Long) {
        if (!isEnabled(context)) {
            cancel(context)
            return
        }
        // Silently skip without prompting when POST_NOTIFICATIONS is not granted on API 33+.
        if (!MilestoneNotifier.hasPermission(context)) return
        val remaining = endWallClockMillis - System.currentTimeMillis()
        if (remaining <= 0L) {
            cancel(context)
            return
        }
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        createChannel(context, manager)

        val open = PendingIntent.getActivity(
            context,
            REQUEST_OPEN,
            Intent(context, HelpNow::class.java)
                // CLEAR_TOP + SINGLE_TOP: an open Help now screen comes back to the front instead
                // of a second one. Either way it shows the same timer (WaitTimerStore).
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                ),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val category = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Notification.CATEGORY_STOPWATCH
        } else {
            Notification.CATEGORY_PROGRESS
        }

        val builder = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.sobriety_monochrome)
            .setContentTitle(context.getString(R.string.wait_timer_notification_title))
            .setContentText(context.getString(R.string.wait_timer_notification_text))
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setWhen(endWallClockMillis)
            .setShowWhen(true)
            .setTimeoutAfter(remaining)
            .setCategory(category)
            .setVisibility(Notification.VISIBILITY_PUBLIC)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            // setRequestPromotedOngoing(boolean) was added in Android 16 QPR / API 36.1
            // (BAKLAVA_1); on base Android 16 (API 36.0) the same request is passed via
            // EXTRA_REQUEST_PROMOTED_ONGOING.
            if (Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.BAKLAVA_1) {
                builder.setRequestPromotedOngoing(true)
            } else {
                builder.addExtras(Bundle().apply {
                    putBoolean(EXTRA_REQUEST_PROMOTED_ONGOING, true)
                })
            }
        }

        try {
            manager.notify(NOTIFICATION_ID, builder.build())
        } catch (_: SecurityException) {
            // Permission revoked in the meantime: silently skip.
        }
    }

    /** Dismisses the ongoing wait timer notification, if shown. */
    fun cancel(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
    }

    /**
     * Silent channel at [NotificationManager.IMPORTANCE_DEFAULT] (sound and vibration disabled).
     * Importance must be higher than MIN so Android 16+ allows Live Update promotion.
     */
    private fun createChannel(context: Context, manager: NotificationManager) {
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.wait_timer_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.wait_timer_channel_description)
            setSound(null, null)
            enableVibration(false)
        }
        manager.createNotificationChannel(channel)
    }
}
