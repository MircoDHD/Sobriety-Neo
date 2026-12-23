package com.katiearose.sobriety.shared

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.time.Instant

/*
 * Numbers about one healthy habit: is it due today, its strength and its streak.
 *
 * The strength (0 to 1) is the main number on purpose. One missed day only lowers it a little,
 * while a streak falls back to 0, which discourages many people exactly when they need courage.
 * Skipped days change nothing at all.
 */

/** After this many days of doing a daily habit without a gap, half of the missing strength is gained. */
private const val HALF_LIFE_DAYS = 13.0

/** "[times] within any [days] days in a row", for schedules without fixed days. */
private data class Window(val times: Int, val days: Int)

private fun HabitSchedule.window(): Window? = when (frequency) {
    HabitFrequency.TIMES_PER_WEEK -> Window(count.coerceIn(1, 7), 7)
    HabitFrequency.EVERY_N_DAYS -> Window(1, count.coerceIn(1, HabitSchedule.MAX_INTERVAL))
    else -> null
}

/** Only for schedules with fixed days: whether [date] is one of them. */
private fun HabitSchedule.isFixedDay(date: LocalDate): Boolean =
    frequency != HabitFrequency.WEEKDAYS || weekdays.isEmpty() || date.dayOfWeek.isoDayNumber in weekdays

/** How many days of an average week the habit should be done, from 1/30 to 1. */
private fun HabitSchedule.perDay(): Double {
    window()?.let { return it.times.toDouble() / it.days }
    return if (frequency == HabitFrequency.WEEKDAYS && weekdays.isNotEmpty()) weekdays.size / 7.0 else 1.0
}

// --- Days -------------------------------------------------------------------------------------------

/** The latest hour to which the user can move the end of a day, see [habitDay]. */
const val MAX_DAY_END_HOUR = 3

/**
 * The day that a moment counts for. Normally the calendar day. With [dayEndHour] 1 to 3 the day
 * goes on after midnight: with 3, something done at 0:30 still belongs to the day before.
 *
 * Only healthy habits use this; counters, moods and notes keep the calendar day.
 */
fun habitDay(millis: Long, zone: TimeZone, dayEndHour: Int): LocalDate {
    val local = Instant.fromEpochMilliseconds(millis).toLocalDateTime(zone)
    return if (local.hour < dayEndHour.coerceIn(0, MAX_DAY_END_HOUR)) local.date.minus(1, DateTimeUnit.DAY) else local.date
}

/** The moment after [millis] at which the next [habitDay] begins, to refresh what shows "today". */
fun nextHabitDayAt(millis: Long, zone: TimeZone, dayEndHour: Int): Long {
    val hour = dayEndHour.coerceIn(0, MAX_DAY_END_HOUR)
    val next = habitDay(millis, zone, hour).plus(1, DateTimeUnit.DAY)
    return LocalDateTime(next, LocalTime(hour, 0)).toInstant(zone).toEpochMilliseconds()
}

/** The habits to show for [date]: active ones that are planned for it or already marked. */
fun HabitData.shownOn(date: LocalDate): List<Habit> =
    habits.filter { !it.archived && (it.isDue(date) || it.days[date] != null) }

/** How often the habit was done in the [days] days up to and including [last]. */
fun Habit.doneWithin(last: LocalDate, days: Int): Int =
    (0 until days).count { isDone(last.minus(it, DateTimeUnit.DAY)) }

/**
 * Whether the habit is planned for [date], independent of whether it was already done then.
 * For "3 times a week" that is every day until the 3 times are reached within 7 days.
 */
fun Habit.isDue(date: LocalDate): Boolean {
    val window = schedule.window() ?: return schedule.isFixedDay(date)
    return doneWithin(date.minus(1, DateTimeUnit.DAY), window.days - 1) < window.times
}

/** The first day that counts: when the habit was added, or an earlier day marked afterwards. */
fun Habit.firstDay(): LocalDate = days.keys.minOrNull()?.let { minOf(it, createdOn) } ?: createdOn

/**
 * Strength of the habit on [today], from 0 to 1.
 *
 * Every planned day pulls the strength towards 1 (done) or 0 (not done), recent days more than
 * old ones (exponential smoothing). A daily habit reaches about 80 % after a month. Habits that
 * are done less often move more slowly, so a week always weighs about the same. Skipped days
 * are left out, and today only counts once it is done (the day is not over yet).
 */
fun Habit.strength(today: LocalDate): Double {
    val perDay = schedule.perDay()
    val window = schedule.window()
    // With fixed days only the planned days move the value, so each of them weighs more.
    val step = if (window != null) sqrt(perDay) else 1 / sqrt(perDay)
    val keep = 0.5.pow(step / HALF_LIFE_DAYS)

    var strength = 0.0
    var date = firstDay()
    var dayNumber = 0
    while (date <= today) {
        dayNumber++
        val done = isDone(date)
        val counts = !isSkipped(date) && (date < today || done) && (window != null || schedule.isFixedDay(date))
        if (counts) {
            val value = if (window == null) (if (done) 1.0 else 0.0) else {
                // In the first days the window is not full yet: expect less, in proportion.
                val length = minOf(window.days, dayNumber)
                val expected = window.times.toDouble() * length / window.days
                (doneWithin(date, length) / expected).coerceAtMost(1.0)
            }
            strength = strength * keep + value * (1 - keep)
        }
        date = date.plus(1, DateTimeUnit.DAY)
    }
    return strength.coerceIn(0.0, 1.0)
}

/**
 * Days in a row, up to today, on which the plan was kept. With fixed days: planned days that were
 * done. Without fixed days ("3 times a week"): days on which the last 7 days had enough. Skipped
 * days neither break nor extend it, and today does not break it while it is still open.
 */
fun Habit.streak(today: LocalDate): Int {
    val window = schedule.window()
    val first = firstDay()
    var date = today
    var streak = 0
    while (date >= first) {
        val kept = if (window == null) isDone(date) else doneWithin(date, window.days) >= window.times
        when {
            isSkipped(date) -> Unit
            window == null && !schedule.isFixedDay(date) -> Unit
            kept -> streak++
            date == today -> Unit
            else -> return streak
        }
        date = date.minus(1, DateTimeUnit.DAY)
    }
    return streak
}

/** All days on which the habit was done. */
fun Habit.totalDone(): Int = days.keys.count { isDone(it) }

/** Monday of the week of this day. */
fun LocalDate.startOfWeek(): LocalDate = minus(dayOfWeek.isoDayNumber - 1, DateTimeUnit.DAY)

// --- Reminders ------------------------------------------------------------------------------------

/** Active habits with a reminder at [minute] (after midnight) that are still open on [date]. */
fun HabitData.remindersFor(date: LocalDate, minute: Int): List<Habit> = habits.filter {
    !it.archived && it.reminderMinute == minute && it.isDue(date) && !it.isDone(date) && !it.isSkipped(date)
}

/**
 * The next moment after [afterMillis] at which any active habit has its reminder time, or null
 * without reminders. Whether the habit is still open is only checked at that moment.
 */
fun HabitData.nextReminderAt(afterMillis: Long, zone: TimeZone): Long? {
    val today = Instant.fromEpochMilliseconds(afterMillis).toLocalDateTime(zone).date
    return habits.filter { !it.archived }.mapNotNull { it.reminderMinute }.distinct()
        .filter { it in 0 until 24 * 60 }
        .minOfOrNull { minute ->
            val time = LocalTime(minute / 60, minute % 60)
            // Calendar days, so a daylight saving change does not move the hour. Two days ahead
            // because in the gap of such a change a time can be moved to a moment already over.
            (0..2).map { today.plus(DatePeriod(days = it)) }
                .map { LocalDateTime(it, time).toInstant(zone).toEpochMilliseconds() }
                .first { it > afterMillis }
        }
}
