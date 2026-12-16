package com.katiearose.sobriety.shared

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus

/*
 * Achievement badges for one [Addiction] (Sobriety Neo).
 *
 * All calculations are pure and receive `now` and `timeZone` explicitly instead of reading the
 * system clock, so results are deterministic across machines and time zones.
 */

private const val DAY_MILLIS = 24L * 60 * 60 * 1000
private const val COMEBACK_DAYS = 7
private const val TEN_CRAVINGS_GOAL = 10
private const val SEVEN_NOTES_GOAL = 7

/**
 * All achievement badges an [Addiction] can earn, in display order.
 */
enum class BadgeId {
    /** Reached 1 calendar day in any counting attempt. */
    FIRST_DAY,

    /** Reached 1 calendar week in any counting attempt. */
    ONE_WEEK,

    /** Reached 1 calendar month in any counting attempt. */
    ONE_MONTH,

    /** Reached 3 calendar months in any counting attempt. */
    THREE_MONTHS,

    /** Reached 6 calendar months in any counting attempt. */
    SIX_MONTHS,

    /** Reached 1 calendar year in any counting attempt. */
    ONE_YEAR,

    /** Reached 2 calendar years in any counting attempt. */
    TWO_YEARS,

    /** Reached 5 calendar years in any counting attempt. */
    FIVE_YEARS,

    /** Beat every earlier attempt and 24 hours (strictly, in milliseconds) in a later attempt. */
    PERSONAL_BEST,

    /** Reached 7 calendar days in a later attempt (index 1 or higher). */
    COMEBACK,

    /** Logged at least 1 craving. */
    FIRST_CRAVING,

    /** Logged at least 10 cravings. */
    TEN_CRAVINGS,

    /** Entered at least one non-blank personal reason for quitting. */
    REASONS,

    /** Wrote at least 7 non-blank daily notes. */
    SEVEN_NOTES,
}

/**
 * Evaluated state of one badge for an [Addiction].
 *
 * @property id which badge this state describes
 * @property earned true once the badge requirement has been fulfilled
 * @property earnedAtMillis epoch milliseconds when the badge was first earned, or null when not
 *   earned yet or when the underlying data has no timestamps (reasons and daily notes)
 * @property progress completion ratio in `0.0..1.0`; always `1.0` when [earned] is true
 */
data class BadgeState(
    val id: BadgeId,
    val earned: Boolean,
    val earnedAtMillis: Long?,
    val progress: Double,
)

private data class CountingAttempt(
    val start: Long,
    val end: Long,
    val isOngoing: Boolean,
)

private val STREAK_TARGETS: Map<BadgeId, Pair<Int, DateTimeUnit>> = mapOf(
    BadgeId.FIRST_DAY to (1 to DateTimeUnit.DAY),
    BadgeId.ONE_WEEK to (1 to DateTimeUnit.WEEK),
    BadgeId.ONE_MONTH to (1 to DateTimeUnit.MONTH),
    BadgeId.THREE_MONTHS to (3 to DateTimeUnit.MONTH),
    BadgeId.SIX_MONTHS to (6 to DateTimeUnit.MONTH),
    BadgeId.ONE_YEAR to (1 to DateTimeUnit.YEAR),
    BadgeId.TWO_YEARS to (2 to DateTimeUnit.YEAR),
    BadgeId.FIVE_YEARS to (5 to DateTimeUnit.YEAR),
)

/**
 * Evaluates every achievement badge of this addiction at the moment [now] (epoch milliseconds),
 * using [timeZone] for calendar-based durations (days, weeks, months, years).
 *
 * @return one [BadgeState] per [BadgeId], in enum declaration order
 */
fun Addiction.badges(now: Long, timeZone: TimeZone): List<BadgeState> {
    val attempts = countingAttempts(now)
    // Sort a copy so out-of-order input never crashes or mutates the addiction's craving list.
    val sortedCravings = cravings.sortedBy { it.timeMillis }

    return BadgeId.values().map { id ->
        when (id) {
            BadgeId.FIRST_DAY,
            BadgeId.ONE_WEEK,
            BadgeId.ONE_MONTH,
            BadgeId.THREE_MONTHS,
            BadgeId.SIX_MONTHS,
            BadgeId.ONE_YEAR,
            BadgeId.TWO_YEARS,
            BadgeId.FIVE_YEARS -> {
                val (amount, unit) = STREAK_TARGETS.getValue(id)
                calendarStreakBadge(id, attempts, amount, unit, timeZone)
            }
            BadgeId.PERSONAL_BEST -> personalBestBadge(attempts)
            BadgeId.COMEBACK -> calendarStreakBadge(
                id = BadgeId.COMEBACK,
                attempts = attempts.drop(1),
                amount = COMEBACK_DAYS,
                unit = DateTimeUnit.DAY,
                timeZone = timeZone,
            )
            BadgeId.FIRST_CRAVING -> cravingBadge(id, sortedCravings, goal = 1)
            BadgeId.TEN_CRAVINGS -> cravingBadge(id, sortedCravings, goal = TEN_CRAVINGS_GOAL)
            BadgeId.REASONS -> reasonsBadge(reasons)
            BadgeId.SEVEN_NOTES -> sevenNotesBadge(dailyNotes)
        }
    }
}

private fun Addiction.countingAttempts(now: Long): List<CountingAttempt> {
    val entries = history.entries.toList()
    val result = ArrayList<CountingAttempt>(entries.size)
    for (i in entries.indices) {
        val (start, storedEnd) = entries[i]
        if (start > now) continue
        // end == 0 marks an unclosed attempt: only the final entry of an Ongoing addiction is
        // running (until `now`). A Future waiting entry or stale 0-end entry never counts.
        val isOngoing = storedEnd == 0L
        if (isOngoing && (status != Addiction.Status.Ongoing || i != entries.lastIndex)) continue
        val effectiveEnd = if (isOngoing) now else storedEnd
        if (effectiveEnd < start) continue
        result.add(CountingAttempt(start, effectiveEnd, isOngoing))
    }
    return result
}

private fun calendarStreakBadge(
    id: BadgeId,
    attempts: List<CountingAttempt>,
    amount: Int,
    unit: DateTimeUnit,
    timeZone: TimeZone,
): BadgeState {
    if (attempts.isEmpty()) {
        return BadgeState(id, earned = false, earnedAtMillis = null, progress = 0.0)
    }

    var earliestGoalMillis: Long? = null
    var earliestStart = Long.MAX_VALUE
    var bestProgress = 0.0

    for (attempt in attempts) {
        val goalInstant = calendarGoal(attempt.start, amount, unit, timeZone) ?: continue
        val endInstant = Instant.fromEpochMilliseconds(attempt.end)
        // Compare Instants directly rather than epoch millis so a goal clamped at Long.MAX_VALUE
        // cannot falsely look reached when `end` is also near Long.MAX_VALUE.
        if (goalInstant <= endInstant) {
            if (earliestGoalMillis == null || attempt.start < earliestStart) {
                earliestStart = attempt.start
                earliestGoalMillis = goalInstant.toEpochMilliseconds()
            }
        } else if (earliestGoalMillis == null) {
            val startInstant = Instant.fromEpochMilliseconds(attempt.start)
            val totalMillis = millisBetween(startInstant, goalInstant)
            if (totalMillis > 0.0) {
                val doneMillis = millisBetween(startInstant, endInstant)
                val ratio = (doneMillis / totalMillis).coerceIn(0.0, 1.0)
                if (ratio > bestProgress) bestProgress = ratio
            }
        }
    }

    return if (earliestGoalMillis != null) {
        BadgeState(id, earned = true, earnedAtMillis = earliestGoalMillis, progress = 1.0)
    } else {
        BadgeState(id, earned = false, earnedAtMillis = null, progress = bestProgress)
    }
}

private fun calendarGoal(
    startMillis: Long,
    amount: Int,
    unit: DateTimeUnit,
    timeZone: TimeZone,
): Instant? = try {
    Instant.fromEpochMilliseconds(startMillis).plus(amount, unit, timeZone)
} catch (_: Exception) {
    // Huge timestamps can overflow Instant/LocalDateTime arithmetic; treat as unreachable.
    null
}

private fun millisBetween(start: Instant, end: Instant): Double =
    (end.epochSeconds.toDouble() - start.epochSeconds.toDouble()) * 1_000.0 +
        (end.nanosecondsOfSecond - start.nanosecondsOfSecond) / 1_000_000.0

private fun personalBestBadge(attempts: List<CountingAttempt>): BadgeState {
    if (attempts.size < 2) {
        return BadgeState(BadgeId.PERSONAL_BEST, earned = false, earnedAtMillis = null, progress = 0.0)
    }

    var longestEarlier = safeDurationMillis(attempts[0].start, attempts[0].end)
    var lastThreshold = DAY_MILLIS
    for (i in 1 until attempts.size) {
        val attempt = attempts[i]
        val duration = safeDurationMillis(attempt.start, attempt.end)
        val threshold = maxOf(longestEarlier, DAY_MILLIS)
        if (duration > threshold) {
            val earnedAt = safeAddMillis(attempt.start, threshold, 1L)
            return BadgeState(
                id = BadgeId.PERSONAL_BEST,
                earned = true,
                earnedAtMillis = earnedAt,
                progress = 1.0,
            )
        }
        lastThreshold = threshold
        if (duration > longestEarlier) {
            longestEarlier = duration
        }
    }

    val last = attempts.last()
    val progress = if (last.isOngoing) {
        val currentDuration = safeDurationMillis(last.start, last.end)
        (currentDuration.toDouble() / lastThreshold.toDouble()).coerceIn(0.0, 1.0)
    } else {
        0.0
    }
    return BadgeState(BadgeId.PERSONAL_BEST, earned = false, earnedAtMillis = null, progress = progress)
}

private fun safeDurationMillis(start: Long, end: Long): Long {
    val diff = end - start
    // If start < 0 and end >= 0, a negative result means signed 64-bit subtraction overflowed.
    return if (start < 0L && end >= 0L && diff < 0L) Long.MAX_VALUE else diff
}

private fun safeAddMillis(start: Long, threshold: Long, offset: Long): Long {
    val step1 = if (start > 0L && threshold > Long.MAX_VALUE - start) Long.MAX_VALUE else start + threshold
    return if (step1 > Long.MAX_VALUE - offset) Long.MAX_VALUE else step1 + offset
}

private fun cravingBadge(id: BadgeId, sortedCravings: List<Craving>, goal: Int): BadgeState {
    val earned = sortedCravings.size >= goal
    return BadgeState(
        id = id,
        earned = earned,
        earnedAtMillis = if (earned) sortedCravings[goal - 1].timeMillis else null,
        progress = if (earned) 1.0 else (sortedCravings.size.toDouble() / goal.toDouble()).coerceIn(0.0, 1.0),
    )
}

private fun reasonsBadge(reasons: List<String>): BadgeState {
    val earned = reasons.any { it.isNotBlank() }
    return BadgeState(
        id = BadgeId.REASONS,
        earned = earned,
        earnedAtMillis = null,
        progress = if (earned) 1.0 else 0.0,
    )
}

private fun sevenNotesBadge(dailyNotes: Map<*, String>): BadgeState {
    val count = dailyNotes.values.count { it.isNotBlank() }
    val earned = count >= SEVEN_NOTES_GOAL
    return BadgeState(
        id = BadgeId.SEVEN_NOTES,
        earned = earned,
        earnedAtMillis = null,
        progress = if (earned) 1.0 else (count.toDouble() / SEVEN_NOTES_GOAL.toDouble()).coerceIn(0.0, 1.0),
    )
}
