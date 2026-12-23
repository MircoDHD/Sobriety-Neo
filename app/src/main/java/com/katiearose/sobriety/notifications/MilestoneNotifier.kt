package com.katiearose.sobriety.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.katiearose.sobriety.R
import com.katiearose.sobriety.activities.Main
import com.katiearose.sobriety.shared.Addiction
import com.katiearose.sobriety.shared.milestonesReachedBetween
import com.katiearose.sobriety.shared.nextMilestone
import com.katiearose.sobriety.utils.DiagnosticsLog
import com.katiearose.sobriety.utils.Feature
import com.katiearose.sobriety.utils.isFeatureOn
import com.katiearose.sobriety.utils.Trackers
import com.katiearose.sobriety.utils.getSharedPref
import com.katiearose.sobriety.utils.milestoneText
import kotlinx.datetime.DateTimeUnit

/**
 * Notifications when a milestone is reached (Sobriety Neo, opt-in in the settings).
 *
 * How it works, without exact alarms and without anything running in the background:
 * 1. [reschedule] asks Android for ONE alarm at the earliest upcoming milestone of all running
 *    entries. The alarm is inexact (Android may deliver it a few minutes late to save battery),
 *    so no special permission is needed.
 * 2. When it goes off, [MilestoneAlarmReceiver] calls [check]: every milestone reached since the
 *    last check gets one notification, then the next alarm is set.
 * 3. After a phone restart, a time or time zone change or an app update the alarm is gone or
 *    wrong; [SystemEventsReceiver] calls [reschedule] again. The app also calls it after every
 *    save (CacheHandler.write() in utils/Utils.kt), because relapses and edits move milestones.
 *
 * No spam: a milestone is announced at most once per attempt (key = entry, attempt start,
 * milestone), and only if it was reached within [MAX_AGE_MILLIS] (e.g. the phone was off).
 *
 * Privacy: the notification shows the entry name only when the phone is unlocked; on the lock
 * screen Android shows the public version without the name. Nothing leaves the phone and no
 * name or date goes into the diagnostics log.
 */
object MilestoneNotifier {

    /**
     * Versioned channel id so existing installs receive the gentle double-pulse vibration pattern.
     * Android ignores vibration pattern changes on an already-created channel (see [createChannel]).
     */
    private const val CHANNEL_ID = "milestones_v2"
    private const val OLD_CHANNEL_ID = "milestones"
    private const val PREF_ENABLED = "milestone_notifications"
    private const val PREF_LAST_CHECK = "milestone_last_check"
    private const val PREF_NOTIFIED = "milestone_notified"
    private const val REQUEST_ALARM = 4201

    /** Milestones reached longer ago than this are not announced any more (7 days). */
    private const val MAX_AGE_MILLIS = 7L * 24 * 60 * 60 * 1000

    /** On if the user turned the notifications on and did not turn the milestones feature off. */
    fun isEnabled(context: Context): Boolean =
        context.getSharedPref().getBoolean(PREF_ENABLED, false) && context.isFeatureOn(Feature.MILESTONES)

    /** True if the app may post notifications (always below Android 13). */
    fun hasPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * Called when the user turns the setting on: milestones reached before that moment are not
     * announced (it starts counting from now), then the first alarm is set.
     */
    fun onEnabled(context: Context) {
        context.getSharedPref().edit { putLong(PREF_LAST_CHECK, System.currentTimeMillis()) }
        reschedule(context)
    }

    /**
     * Sets the alarm for the next milestone of all running entries, or cancels it when the
     * setting is off or there is nothing to wait for. Never throws: a problem here must never
     * break saving the data.
     */
    fun reschedule(context: Context) {
        try {
            val alarms = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val pending = alarmIntent(context)
            alarms.cancel(pending)
            if (!isEnabled(context)) return
            Trackers.ensureLoaded(context)
            val now = System.currentTimeMillis()
            val next = Trackers.addictions
                .filter { it.status == Addiction.Status.Ongoing }
                .mapNotNull { it.nextMilestone(now)?.second }
                .minOrNull() ?: return
            // Inexact on purpose (no exact-alarm permission needed); "AllowWhileIdle" so it still
            // goes off while the phone is in doze, only a little later.
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending)
        } catch (e: Exception) {
            DiagnosticsLog.event("milestone_schedule_failed", "type" to e.javaClass)
        }
    }

    /** Announces every milestone reached since the last check, then sets the next alarm. */
    fun check(context: Context) {
        if (!isEnabled(context)) return
        Trackers.ensureLoaded(context)
        val pref = context.getSharedPref()
        val now = System.currentTimeMillis()
        val from = maxOf(pref.getLong(PREF_LAST_CHECK, now), now - MAX_AGE_MILLIS)
        val notified = pref.getStringSet(PREF_NOTIFIED, emptySet())!!.toMutableSet()
        val currentKeys = HashSet<String>()
        var posted = 0

        for (addiction in Trackers.addictions) {
            val attemptStart = addiction.history.keys.last()
            addiction.milestones.forEach { currentKeys += key(addiction, attemptStart, it) }
            for ((milestone, _) in addiction.milestonesReachedBetween(from, now)) {
                val k = key(addiction, attemptStart, milestone)
                if (k in notified) continue
                if (post(context, addiction, milestone)) {
                    notified += k
                    posted++
                }
            }
        }
        // Forget keys of old attempts and deleted entries, so the set never grows.
        notified.retainAll(currentKeys)
        pref.edit {
            putLong(PREF_LAST_CHECK, now)
            putStringSet(PREF_NOTIFIED, notified)
        }
        if (posted > 0) DiagnosticsLog.event("milestone_notified", "count" to posted)
        reschedule(context)
    }

    /**
     * Identifies "this milestone in this attempt of this entry". The name is hashed: the
     * preferences then never contain entry names in clear text for this feature.
     */
    private fun key(addiction: Addiction, attemptStart: Long, milestone: Pair<Int, *>): String =
        "${addiction.name.hashCode()}:$attemptStart:${milestone.first}:${milestone.second}"

    /** Posts one notification; false if notifications are not allowed. */
    private fun post(context: Context, addiction: Addiction, milestone: Pair<Int, DateTimeUnit>): Boolean {
        if (!hasPermission(context)) return false
        createChannel(context)
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, Main::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val text = context.getString(R.string.milestone_notification_text, addiction.name, context.milestoneText(milestone))
        // What the lock screen shows: no name, no milestone.
        val public = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.sobriety_monochrome)
            .setContentTitle(context.getString(R.string.milestone_notification_title))
            .setContentText(context.getString(R.string.milestone_notification_public))
            .build()
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.sobriety_monochrome)
            .setContentTitle(context.getString(R.string.milestone_notification_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(public)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        return try {
            // One notification per entry and milestone; the id only has to be stable, not secret.
            NotificationManagerCompat.from(context).notify(key(addiction, 0, milestone).hashCode(), notification)
            true
        } catch (e: SecurityException) {
            false
        }
    }

    /**
     * The "Milestones" channel: silent, without sound or vibration (owner's decision for v12.3.0).
     * Users can change that in Android's settings.
     *
     * Older versions created it with sound and vibration. Android lets an app lower the importance
     * of an existing channel as long as the user has not changed the channel, and keeps the
     * user's own choice otherwise, so this runs before every notification.
     *
     * "milestones_v2" replaced "milestones" in an earlier version; a user who had blocked that one
     * does not get it back.
     */
    private fun createChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val oldChannel = manager.getNotificationChannel(OLD_CHANNEL_ID)
        val blocked = oldChannel?.importance == NotificationManager.IMPORTANCE_NONE
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.milestone_channel_name),
                if (blocked) NotificationManager.IMPORTANCE_NONE else NotificationManager.IMPORTANCE_LOW
            ).apply { description = context.getString(R.string.milestone_channel_description) }
        )
        if (oldChannel != null) manager.deleteNotificationChannel(OLD_CHANNEL_ID)
    }

    private fun alarmIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, REQUEST_ALARM,
        Intent(context, MilestoneAlarmReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}

/** Receives the milestone alarm set by [MilestoneNotifier.reschedule]. Not exported. */
class MilestoneAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        MilestoneNotifier.check(context)
    }
}

/**
 * Sets the milestone alarm (and the daily check-in reminder) again after events that delete or shift it: phone restart, app
 * update, time or time zone change. Only system broadcasts reach it (not exported).
 */
class SystemEventsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                // A milestone may have been reached while the phone was off: check() announces
                // it and sets the next alarm; with the setting off, reschedule() only cancels.
                if (MilestoneNotifier.isEnabled(context)) MilestoneNotifier.check(context)
                else MilestoneNotifier.reschedule(context)
                // The daily check-in reminder is lost or shifted by the same events.
                CheckInReminder.reschedule(context)
                HabitReminder.reschedule(context, force = true)
                // A new clock time or zone can also mean another day.
                com.katiearose.sobriety.widget.HabitsWidget.updateAll(context)
                // Automatic backups: their alarm is lost after a reboot as well.
                com.katiearose.sobriety.backup.AutoBackup.reschedule(context)
            }
        }
    }
}
