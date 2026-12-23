package com.katiearose.sobriety.shared

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus

/*
 * What a healthy habit went along with: the user's own ratings, their mood, and relapses.
 *
 * These numbers are easy to misread, so the functions are strict:
 *  - They only count what was observed and return the raw counts. The app shows "1 of 4", never
 *    "75 % fewer relapses", and never claims that one thing caused the other.
 *  - Below a minimum amount of data they return null, and the app says that it is too early.
 *  - A day without any mark is unknown, not "not done": the user may simply not have opened the app.
 */

/** Fewest ratings (without "hard to tell") before a summary is shown. */
const val MIN_RATINGS = 3

/** Fewest days with a mood on each side (with and without the habit). */
const val MIN_MOOD_DAYS = 7

/** Fewest relapses, and fewest other days, before the days before a relapse are compared. */
const val MIN_RELAPSES = 3
const val MIN_OTHER_DAYS = 14

/**
 * The user's ratings of one habit for one entry.
 *
 * @property unsure "hard to tell", shown separately and not part of [rated]
 */
data class HelpSummary(val entryId: String, val aLot: Int, val aBit: Int, val not: Int, val unsure: Int) {
    val rated: Int get() = aLot + aBit + not
    val helped: Int get() = aLot + aBit
    val enough: Boolean get() = rated >= MIN_RATINGS
}

/** The ratings per entry, the most rated entry first. */
fun Habit.helpSummaries(): List<HelpSummary> = ratings.groupBy { it.entryId }.map { (entry, list) ->
    fun count(help: HabitHelp) = list.count { it.help == help }
    HelpSummary(entry, count(HabitHelp.A_LOT), count(HabitHelp.A_BIT), count(HabitHelp.NOT), count(HabitHelp.UNSURE))
}.sortedByDescending { it.rated }

/**
 * Order of the habits on "Help now": first the ones that are meant for this entry or have helped
 * with it, most helpful first. A habit without ratings starts in the middle, so one bad rating
 * does not count more than none at all.
 *
 * @param entryId the entry the screen is about, or null for all entries
 */
fun HabitData.habitsForCraving(entryId: String?): List<Habit> {
    fun score(habit: Habit): Double {
        val relevant = habit.ratings.filter { entryId == null || it.entryId == entryId }
        val points = relevant.sumOf {
            when (it.help) {
                HabitHelp.A_LOT -> 1.0
                HabitHelp.A_BIT -> 0.6
                HabitHelp.UNSURE -> 0.5
                HabitHelp.NOT -> 0.0
            }
        }
        // Two imagined "in the middle" ratings keep a single real one from deciding everything.
        val rating = (points + 1.0) / (relevant.size + 2.0)
        val linked = entryId != null && entryId in habit.helpsWith
        return rating + if (linked) 1.0 else 0.0
    }
    return habits.filter { !it.archived }.sortedByDescending { score(it) }
}

/** Average mood (1 to 5) on days with and without the habit, each with the number of days. */
data class MoodComparison(val withHabit: Double, val withDays: Int, val withoutHabit: Double, val withoutDays: Int)

/**
 * Compares the mood on days with and without this habit, or null if there are too few days.
 *
 * Only days with a mood count: on those the user did open the app, so a missing mark means "not
 * done". Skipped days and the still open [today] (unless done) are left out.
 */
fun Habit.moodComparison(addictions: List<Addiction>, today: LocalDate): MoodComparison? {
    val first = firstDay()
    // One mood per day: the average over all entries.
    val moods = addictions.flatMap { it.moods.entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.average() }
        .filterKeys { it in first..today && !isSkipped(it) && (it < today || isDone(it)) }
    val (with, without) = moods.entries.partition { isDone(it.key) }
    if (with.size < MIN_MOOD_DAYS || without.size < MIN_MOOD_DAYS) return null
    return MoodComparison(with.map { it.value }.average(), with.size, without.map { it.value }.average(), without.size)
}

/**
 * How often the habit was done on the day before a relapse, and on all other days.
 *
 * @property relapses relapses whose day before is known; [doneBefore] of them had the habit
 * @property otherDays known days that were not followed by a relapse; [doneOther] had the habit
 */
data class RelapseComparison(val doneBefore: Int, val relapses: Int, val doneOther: Int, val otherDays: Int)

/**
 * Compares the days before a relapse of [addiction] with the other days while it was running, or
 * null if there are too few relapses or days.
 *
 * The day BEFORE is used because the marks of the relapse day itself may have been made after
 * the relapse. Known days are those on which any habit was marked ([HabitData.markedDays]).
 */
fun Habit.relapseComparison(
    addiction: Addiction,
    markedDays: Set<LocalDate>,
    today: LocalDate,
    zone: TimeZone,
    dayEndHour: Int = 0
): RelapseComparison? {
    // The same days as the marks, also if the user's day ends after midnight.
    fun Long.day() = habitDay(this, zone, dayEndHour)
    val attempts = addiction.history.entries.toList()
    // Only real relapses: an attempt that starts where the last one ended. After a gap the user
    // had stopped tracking and started again, which is not a relapse.
    val relapseDays = attempts.zipWithNext()
        .filter { (before, after) -> before.value == after.key }
        .map { (_, after) -> after.key.day() }
        .filter { it <= today }.toSet()

    fun wasRunning(day: LocalDate) = attempts.any { (start, end) ->
        start.day() <= day && (end == 0L || day <= end.day())
    }

    val first = firstDay()
    val known = markedDays.filter { it in first..<today && !isSkipped(it) && wasRunning(it) }
    val (before, other) = known.partition { it.plus(1, DateTimeUnit.DAY) in relapseDays }
    if (before.size < MIN_RELAPSES || other.size < MIN_OTHER_DAYS) return null
    return RelapseComparison(before.count { isDone(it) }, before.size, other.count { isDone(it) }, other.size)
}

/** Every day on which at least one habit was marked, i.e. on which the user kept the list. */
fun HabitData.markedDays(): Set<LocalDate> = habits.flatMapTo(HashSet()) { it.days.keys }
