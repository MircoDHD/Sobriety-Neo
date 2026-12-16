package com.katiearose.sobriety.shared

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/*
 * Daily check-in of an [Addiction] (Sobriety Neo): a mood per calendar day, together with the
 * daily note of that day ([Addiction.dailyNotes]). The mood is stored in [Addiction.moods]
 * (JSON key `moods`); the note stays where it always was, so older versions still show it.
 */

/** Scale of the daily mood: 1 = very bad ... 5 = very good. */
object Mood {
    const val MIN = 1
    const val MAX = 5
}

/**
 * Key numbers of the check-ins of one addiction.
 *
 * @property averageLastSevenDays average mood of the 7 days up to and including today, or null if
 *   no mood was entered in that time
 * @property moodDaysLastSevenDays on how many of these 7 days a mood was entered
 * @property streak days in a row with a check-in (mood or note), ending today; if today has none
 *   yet, ending yesterday (so the streak is not shown as broken before the day is over)
 */
data class CheckInSummary(
    val averageLastSevenDays: Double?,
    val moodDaysLastSevenDays: Int,
    val streak: Int
)

/** Sets the mood of [date], clamped into [Mood.MIN]..[Mood.MAX]. */
fun Addiction.setMood(date: LocalDate, mood: Int) {
    moods[date] = mood.coerceIn(Mood.MIN, Mood.MAX)
}

/** Days with a check-in: a mood or a non-blank daily note. */
fun Addiction.checkInDays(): Set<LocalDate> =
    moods.keys + dailyNotes.filterValues { it.isNotBlank() }.keys

/**
 * Removes the check-in of [date]: its mood and its daily note.
 * @return true if something was removed
 */
fun Addiction.deleteCheckIn(date: LocalDate): Boolean {
    val hadMood = moods.remove(date) != null
    val hadNote = dailyNotes.remove(date) != null
    return hadMood || hadNote
}

/** Builds the [CheckInSummary] for the calendar day [today] (in the user's time zone). */
fun Addiction.checkInSummary(today: LocalDate): CheckInSummary {
    val weekStart = today.minus(DatePeriod(days = 6))
    val lastWeek = moods.filterKeys { it in weekStart..today }.values
    val average = if (lastWeek.isEmpty()) null else lastWeek.average()

    val days = checkInDays()
    var day = if (today in days) today else today.minus(DatePeriod(days = 1))
    var streak = 0
    while (day in days) {
        streak++
        day = day.minus(DatePeriod(days = 1))
    }
    return CheckInSummary(average, lastWeek.size, streak)
}
