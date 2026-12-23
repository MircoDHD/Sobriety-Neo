package com.katiearose.sobriety.utils

import android.content.Context
import android.os.SystemClock
import com.katiearose.sobriety.notifications.HabitReminder
import com.katiearose.sobriety.shared.Habit
import com.katiearose.sobriety.shared.HabitData
import com.katiearose.sobriety.shared.HabitFile
import com.katiearose.sobriety.shared.MAX_DAY_END_HOUR
import com.katiearose.sobriety.shared.habitDay
import com.katiearose.sobriety.shared.withHabit
import com.katiearose.sobriety.shared.withoutEntry
import com.katiearose.sobriety.widget.HabitsWidget
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

/**
 * The healthy habits of the app, shared by every screen, the reminders and the export.
 *
 * The data itself never changes in place ([HabitData] is immutable): [update] replaces it and
 * saves it at once. May be used on any thread: the list of the home screen widget and the
 * automatic backup work in the background.
 */
object HabitStore {

    private var data: HabitData? = null

    /** The habits, read from the file the first time (also after Android ended the process). */
    @Synchronized
    fun load(context: Context): HabitData = data ?: run {
        val start = SystemClock.elapsedRealtime()
        HabitFile(context.applicationContext).load().also {
            data = it
            logTime("habits_load", start, it)
        }
    }

    /** How long reading or writing took and how many habits there are, for the diagnostics log. */
    private fun logTime(event: String, start: Long, data: HabitData) =
        DiagnosticsLog.event(event, "ms" to (SystemClock.elapsedRealtime() - start), "habits" to data.habits.size)

    /** Changes the habits with [change], saves them, sets the next reminder, redraws the widget. */
    @Synchronized
    fun update(context: Context, change: (HabitData) -> HabitData) {
        val old = load(context)
        val new = change(old)
        if (new == old) return
        val start = SystemClock.elapsedRealtime()
        HabitFile(context.applicationContext).write(new)
        data = new
        logTime("habits_save", start, new)
        HabitReminder.reschedule(context.applicationContext)
        HabitsWidget.updateAll(context.applicationContext)
    }

    /** Changes one habit; does nothing if it was deleted meanwhile. */
    fun updateHabit(context: Context, id: String, change: (Habit) -> Habit) =
        update(context) { all -> all.habit(id)?.let { all.withHabit(change(it)) } ?: all }

    /** Call when the entry called [name] was deleted: the habits forget it. */
    fun forgetEntry(context: Context, name: String) = update(context) { it.withoutEntry(name) }
}

/** Setting (Settings → Entries and screens): hour at which the day of the habits ends, "0" to "3". */
const val PREF_HABIT_DAY_END = "habit_day_end"

/** The hour after midnight at which the habits' day ends; 0 (midnight) unless the user changed it. */
fun Context.habitDayEndHour(): Int =
    (getSharedPref().getString(PREF_HABIT_DAY_END, null)?.toIntOrNull() ?: 0).coerceIn(0, MAX_DAY_END_HOUR)

/** The day that marks count for right now, see [habitDay]. Use it wherever habits need "today". */
fun Context.currentHabitDay(): LocalDate =
    habitDay(System.currentTimeMillis(), TimeZone.currentSystemDefault(), habitDayEndHour())
