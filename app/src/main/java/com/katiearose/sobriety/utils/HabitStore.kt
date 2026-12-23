package com.katiearose.sobriety.utils

import android.content.Context
import com.katiearose.sobriety.notifications.HabitReminder
import com.katiearose.sobriety.shared.Habit
import com.katiearose.sobriety.shared.HabitData
import com.katiearose.sobriety.shared.HabitFile
import com.katiearose.sobriety.shared.withHabit
import com.katiearose.sobriety.shared.withoutEntry
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

/**
 * The healthy habits of the app, shared by every screen, the reminders and the export.
 *
 * The data itself never changes in place ([HabitData] is immutable): [update] replaces it and
 * saves it at once. Only used on the main thread, like [Trackers].
 */
object HabitStore {

    private var data: HabitData? = null

    /** The habits, read from the file the first time (also after Android ended the process). */
    fun load(context: Context): HabitData =
        data ?: HabitFile(context.applicationContext).load().also { data = it }

    /** Changes the habits with [change], saves them and sets the next reminder. */
    fun update(context: Context, change: (HabitData) -> HabitData) {
        val old = load(context)
        val new = change(old)
        if (new == old) return
        HabitFile(context.applicationContext).write(new)
        data = new
        HabitReminder.reschedule(context.applicationContext)
    }

    /** Changes one habit; does nothing if it was deleted meanwhile. */
    fun updateHabit(context: Context, id: String, change: (Habit) -> Habit) =
        update(context) { all -> all.habit(id)?.let { all.withHabit(change(it)) } ?: all }

    /** Call when the entry called [name] was deleted: the habits forget it. */
    fun forgetEntry(context: Context, name: String) = update(context) { it.withoutEntry(name) }
}

/** The current calendar day in the phone's time zone. */
fun currentDay(): LocalDate = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
