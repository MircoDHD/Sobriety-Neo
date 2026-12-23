package com.katiearose.sobriety.notifications

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import com.katiearose.sobriety.R
import com.katiearose.sobriety.activities.Main
import com.katiearose.sobriety.shared.Addiction
import com.katiearose.sobriety.shared.reminderSearchStart
import com.katiearose.sobriety.utils.DiagnosticsLog
import com.katiearose.sobriety.utils.Feature
import com.katiearose.sobriety.utils.isFeatureOn
import com.katiearose.sobriety.utils.Trackers
import com.katiearose.sobriety.utils.getSharedPref
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Optional daily reminder for the check-in (Sobriety Neo, off by default, Settings →
 * Notifications).
 *
 * Works like the milestone notifications ([MilestoneNotifier]): ONE alarm at the next reminder
 * time with a 15 minute window (no exact-alarm permission; it may come up to 15 minutes late, and
 * later while the phone sleeps deeply; some phones also deliver it a few minutes early, see
 * [reminderSearchStart]). When it goes off,
 * [CheckInReminderReceiver] posts the notification if a running entry has no check-in for today
 * yet (never without running entries, never for a day that is already over), and sets the alarm
 * for the next day. [SystemEventsReceiver] sets it again
 * after a restart, an app update or a time change.
 *
 * Privacy: the notification never contains entry names, moods or notes. Tapping it opens the
 * main screen, which then asks which entry to check in for (see [EXTRA_CHECK_IN]).
 */
object CheckInReminder {

    const val PREF_ENABLED = "check_in_reminder"
    const val PREF_TIME = "check_in_reminder_time"

    /** Default reminder time: 20:00, in minutes after midnight. */
    const val DEFAULT_MINUTES = 20 * 60

    /** Boolean extra for [Main]: open the check-in of an entry (chosen by the user). */
    const val EXTRA_CHECK_IN = "com.katiearose.sobriety.EXTRA_CHECK_IN"

    private const val CHANNEL_ID = "check_in"
    private const val REQUEST_ALARM = 4202
    private const val REQUEST_OPEN = 4203
    private const val NOTIFICATION_ID = 4204
    private const val WINDOW_MILLIS = 15L * 60 * 1000

    /** The moment the pending alarm is meant for, and the last one that went off (epoch millis). */
    private const val PREF_PLANNED = "check_in_reminder_planned"
    private const val PREF_HANDLED = "check_in_reminder_handled"

    /** On if the user turned the reminder on and did not turn the check-in feature off. */
    fun isEnabled(context: Context): Boolean =
        context.getSharedPref().getBoolean(PREF_ENABLED, false) && context.isFeatureOn(Feature.CHECK_IN)

    /** The reminder time in minutes after midnight (local time). */
    fun minutes(context: Context): Int =
        context.getSharedPref().getInt(PREF_TIME, DEFAULT_MINUTES).coerceIn(0, 24 * 60 - 1)

    /**
     * The next moment (epoch milliseconds) the reminder is due after [nowMillis]: today at the
     * reminder time if that is still ahead, otherwise tomorrow. Uses the calendar of [zone], so a
     * daylight saving change does not move the reminder to another hour.
     */
    fun nextTrigger(nowMillis: Long, minutes: Int, zone: ZoneId = ZoneId.systemDefault()): Long {
        val now = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(nowMillis), zone)
        val time = LocalTime.of(minutes / 60, minutes % 60)
        var next = ZonedDateTime.of(now.toLocalDate(), time, zone)
        if (!next.isAfter(now)) next = ZonedDateTime.of(now.toLocalDate().plusDays(1), time, zone)
        return next.toInstant().toEpochMilli()
    }

    /** Sets the alarm for the next reminder, or cancels it when the setting is off. Never throws. */
    fun reschedule(context: Context) {
        try {
            val alarms = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            // Extras do not matter for matching, so this cancels the alarm of any day.
            alarms.cancel(alarmIntent(context, -1))
            val prefs = context.getSharedPref()
            if (!isEnabled(context)) return prefs.edit { remove(PREF_PLANNED) }
            val from = reminderSearchStart(
                System.currentTimeMillis(), prefs.getLong(PREF_PLANNED, 0L), prefs.getLong(PREF_HANDLED, 0L), WINDOW_MILLIS
            )
            val next = nextTrigger(from, minutes(context))
            prefs.edit { putLong(PREF_PLANNED, next) }
            // A window of 15 minutes: still no exact-alarm permission needed, but Android may not
            // delay it by up to an hour as with a plain inexact alarm (seen on Android 12+).
            val day = java.time.Instant.ofEpochMilli(next).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
            alarms.setWindow(AlarmManager.RTC_WAKEUP, next, WINDOW_MILLIS, alarmIntent(context, day, next))
        } catch (e: Exception) {
            DiagnosticsLog.event("check_in_schedule_failed", "type" to e.javaClass)
        }
    }

    /** Called by the alarm: posts the reminder if a check-in is still missing, then reschedules. */
    fun onAlarm(context: Context, targetEpochDay: Long, planned: Long) {
        if (!isEnabled(context)) return
        val now = System.currentTimeMillis()
        // Early AND still the day before (reminder time shortly after midnight): wait for the day.
        if (now < planned && LocalDate.now().toEpochDay() < targetEpochDay) return reschedule(context)
        if (planned > 0) context.getSharedPref().edit { putLong(PREF_HANDLED, planned) }
        Trackers.ensureLoaded(context)
        val running = Trackers.addictions.filter { it.status == Addiction.Status.Ongoing }
        // A late alarm (e.g. 23:50 delivered after midnight) belongs to the day before: skip it
        // instead of checking the wrong day. Without running entries there is nothing to remind.
        val stillThatDay = targetEpochDay < 0 || LocalDate.now().toEpochDay() == targetEpochDay
        if (stillThatDay && missingToday(running).isNotEmpty()) post(context, if (planned > 0) (now - planned) / 1000 else 0)
        reschedule(context)
    }

    /** The entries of [entries] that have no check-in (mood or note) for today yet. */
    fun missingToday(entries: List<Addiction>): List<Addiction> {
        val now = LocalDate.now()
        val today = kotlinx.datetime.LocalDate(now.year, now.monthValue, now.dayOfMonth)
        return entries.filter { today !in it.moods && it.dailyNotes[today].isNullOrBlank() }
    }

    /** @param lateSeconds how late the alarm was (negative: early), only for the diagnostics log */
    private fun post(context: Context, lateSeconds: Long) {
        if (!MilestoneNotifier.hasPermission(context)) return
        createChannel(context)
        val open = PendingIntent.getActivity(
            context, REQUEST_OPEN,
            Intent(context, Main::class.java)
                .putExtra(EXTRA_CHECK_IN, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.sobriety_monochrome)
            .setContentTitle(context.getString(R.string.check_in_title))
            .setContentText(context.getString(R.string.check_in_reminder_text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            DiagnosticsLog.event("check_in_reminded", "late_s" to lateSeconds)
        } catch (_: SecurityException) {
            // Permission taken away in the meantime: nothing to do.
        }
    }

    /** The "Daily check-in" channel; users can change its sound or turn it off in Android's settings. */
    private fun createChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.check_in_title),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = context.getString(R.string.check_in_reminder_summary) }
        )
    }

    /** The alarm's intent; [epochDay] and [planned]: the day and moment it is meant for (-1, 0 = unknown). */
    private fun alarmIntent(context: Context, epochDay: Long, planned: Long = 0L): PendingIntent = PendingIntent.getBroadcast(
        context, REQUEST_ALARM,
        Intent(context, CheckInReminderReceiver::class.java)
            .putExtra(EXTRA_TARGET_DAY, epochDay).putExtra(EXTRA_PLANNED, planned),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    /** Long extra of the alarm: the day (epoch day) the reminder is meant for. */
    internal const val EXTRA_TARGET_DAY = "target_day"

    /** Long extra of the alarm: the moment (epoch milliseconds) it is meant for. */
    internal const val EXTRA_PLANNED = "planned"
}

/** Receives the daily check-in alarm set by [CheckInReminder.reschedule]. Not exported. */
class CheckInReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        CheckInReminder.onAlarm(
            context,
            intent?.getLongExtra(CheckInReminder.EXTRA_TARGET_DAY, -1L) ?: -1L,
            intent?.getLongExtra(CheckInReminder.EXTRA_PLANNED, 0L) ?: 0L
        )
    }
}
