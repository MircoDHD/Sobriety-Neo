package com.katiearose.sobriety.notifications

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import com.katiearose.sobriety.R
import com.katiearose.sobriety.activities.HabitDetail
import com.katiearose.sobriety.shared.Habit
import com.katiearose.sobriety.shared.habitDay
import com.katiearose.sobriety.shared.nextReminderAt
import com.katiearose.sobriety.shared.reminderSearchStart
import com.katiearose.sobriety.shared.remindersFor
import com.katiearose.sobriety.shared.withDone
import com.katiearose.sobriety.shared.withSkipped
import com.katiearose.sobriety.utils.DiagnosticsLog
import com.katiearose.sobriety.utils.Feature
import com.katiearose.sobriety.utils.HabitMarkSource
import com.katiearose.sobriety.utils.HabitStore
import com.katiearose.sobriety.utils.currentHabitDay
import com.katiearose.sobriety.utils.getSharedPref
import com.katiearose.sobriety.utils.habitDayEndHour
import com.katiearose.sobriety.utils.isFeatureOn
import com.katiearose.sobriety.utils.markHabit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * Reminders of the healthy habits (Sobriety Neo): each habit can have its own time of day, set
 * on its edit screen (off by default).
 *
 * Works like [CheckInReminder]: ONE alarm at the next reminder time of all habits, inexact with a
 * 15 minute window, so no extra permission is needed. When it goes off, every habit with that
 * time that is planned for today and still open gets a notification, then the next alarm is set.
 *
 * The notification has the buttons "Done" and "Skip", so a habit can be marked without opening
 * the app. Privacy: the lock screen only shows a neutral text, never the name of the habit.
 */
object HabitReminder {

    private const val CHANNEL_ID = "habits"
    private const val REQUEST_ALARM = 4220
    private const val NOTIFICATION_ID = 4221
    private const val WINDOW_MILLIS = 15L * 60 * 1000

    /** The moment the pending alarm is meant for (epoch milliseconds), see [reschedule]. */
    private const val PREF_PLANNED = "habit_reminder_planned"

    /** The moment the last alarm that went off was meant for, see [reminderSearchStart]. */
    private const val PREF_HANDLED = "habit_reminder_handled"

    internal const val ACTION_REMIND = "com.katiearose.sobriety.HABIT_REMIND"
    internal const val ACTION_DONE = "com.katiearose.sobriety.HABIT_DONE"
    internal const val ACTION_SKIP = "com.katiearose.sobriety.HABIT_SKIP"
    private const val EXTRA_PLANNED = "planned"
    private const val EXTRA_HABIT = "habit"
    private const val EXTRA_DAY = "day"

    /**
     * Sets the alarm for the next reminder, or cancels it if there is none. Called after every
     * change of the habits. Never throws: a problem here must never break saving the data.
     *
     * The alarm may arrive up to 15 minutes late. If something is saved in that time, the overdue
     * alarm has to stay, otherwise that reminder would be lost.
     *
     * @param force after a restart, an app update or a clock change, when Android may have
     *   dropped the alarm: always set it again
     */
    fun reschedule(context: Context, force: Boolean = false) {
        val now = System.currentTimeMillis()
        val planned = context.getSharedPref().getLong(PREF_PLANNED, 0L)
        val from = reminderSearchStart(now, planned, context.getSharedPref().getLong(PREF_HANDLED, 0L), WINDOW_MILLIS)
        // Before "planned" means: that alarm is overdue. Set again, it goes off at once.
        if (from == planned - 1 && !force) return
        schedule(context, from)
    }

    private fun schedule(context: Context, after: Long) {
        try {
            val alarms = context.getSystemService(AlarmManager::class.java) ?: return
            alarms.cancel(alarmIntent(context, 0L))
            val next = if (!context.isFeatureOn(Feature.HABITS)) null
                else HabitStore.load(context).nextReminderAt(after, TimeZone.currentSystemDefault())
            context.getSharedPref().edit { putLong(PREF_PLANNED, next ?: 0L) }
            if (next == null) return
            alarms.setWindow(AlarmManager.RTC_WAKEUP, next, WINDOW_MILLIS, alarmIntent(context, next))
        } catch (e: Exception) {
            DiagnosticsLog.event("habit_schedule_failed", "type" to e.javaClass)
        }
    }

    private fun alarmIntent(context: Context, planned: Long): PendingIntent = PendingIntent.getBroadcast(
        context, REQUEST_ALARM,
        Intent(context, HabitReminderReceiver::class.java).setAction(ACTION_REMIND).putExtra(EXTRA_PLANNED, planned),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    /** The alarm went off: reminds of the open habits with that time and sets the next alarm. */
    internal fun onAlarm(context: Context, intent: Intent) {
        val now = System.currentTimeMillis()
        val planned = intent.getLongExtra(EXTRA_PLANNED, now)
        val zone = TimeZone.currentSystemDefault()
        // The day the reminder is about; with a later end of the day, 0:30 belongs to the day before.
        val day = habitDay(planned, zone, context.habitDayEndHour())
        // Some phones deliver alarms a few minutes early. If the day has not even begun, wait for it.
        if (now < planned && day > context.currentHabitDay()) return schedule(context, now)
        context.getSharedPref().edit { putLong(PREF_HANDLED, planned) }
        // Delivered too late (phone in deep sleep): that day is over, say nothing.
        if (context.isFeatureOn(Feature.HABITS) && day == context.currentHabitDay()) {
            val time = Instant.fromEpochMilliseconds(planned).toLocalDateTime(zone)
            val open = HabitStore.load(context).remindersFor(day, time.hour * 60 + time.minute)
            open.forEach { post(context, it, day) }
            DiagnosticsLog.event("habit_reminded", "count" to open.size, "late_s" to (now - planned) / 1000)
        }
        // Continue after the planned moment, not after now: another habit's time may have passed
        // while this alarm was late. Much older ones are not made up for.
        schedule(context, maxOf(planned, now - WINDOW_MILLIS))
    }

    /** "Done" or "Skip" was tapped in the notification of a habit. */
    internal fun onAction(context: Context, intent: Intent) {
        val id = intent.getStringExtra(EXTRA_HABIT) ?: return
        // The day of the reminder, also if the button is tapped after midnight.
        val day = LocalDate.parse(intent.getStringExtra(EXTRA_DAY) ?: return)
        context.markHabit(id, HabitMarkSource.NOTIFICATION) {
            if (intent.action == ACTION_DONE) it.withDone(day) else it.withSkipped(day)
        }
    }

    /** Removes the notification of a habit, e.g. because it was marked in the app. */
    fun cancel(context: Context, habitId: String) =
        NotificationManagerCompat.from(context).cancel(habitId, NOTIFICATION_ID)

    private fun post(context: Context, habit: Habit, day: LocalDate) {
        if (!MilestoneNotifier.hasPermission(context)) return
        createChannel(context)
        // The data URI makes the PendingIntents of different habits different (extras do not).
        val uri = Uri.fromParts("habit", habit.id, null)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        fun action(name: String) = PendingIntent.getBroadcast(
            context, 0,
            Intent(context, HabitReminderReceiver::class.java).setAction(name).setData(uri)
                .putExtra(EXTRA_HABIT, habit.id).putExtra(EXTRA_DAY, day.toString()),
            flags
        )
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, HabitDetail::class.java).setData(uri)
                .putExtra(HabitDetail.EXTRA_HABIT_ID, habit.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            flags
        )
        // What the lock screen shows: no name.
        val public = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.sobriety_monochrome)
            .setContentTitle(context.getString(R.string.habits))
            .setContentText(context.getString(R.string.habit_reminder_public))
            .build()
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.sobriety_monochrome)
            .setContentTitle("${habit.symbol} ${habit.name}")
            .setContentText(context.getString(R.string.habit_reminder_text))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(public)
            .setContentIntent(open)
            .addAction(0, context.getString(R.string.habit_done), action(ACTION_DONE))
            .addAction(0, context.getString(R.string.habit_skip), action(ACTION_SKIP))
            .setAutoCancel(true)
            // The same reminder may be posted twice (see reschedule): do not make a sound again.
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(habit.id, NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission taken away in the meantime: nothing to do.
        }
    }

    /** The "Healthy habits" channel; its sound can be changed in Android's settings. */
    private fun createChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.habits), NotificationManager.IMPORTANCE_DEFAULT)
        )
    }
}

/** Receives the reminder alarm and the buttons of the notifications. Not exported. */
class HabitReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            HabitReminder.ACTION_REMIND -> HabitReminder.onAlarm(context, intent)
            HabitReminder.ACTION_DONE, HabitReminder.ACTION_SKIP -> HabitReminder.onAction(context, intent)
        }
    }
}
