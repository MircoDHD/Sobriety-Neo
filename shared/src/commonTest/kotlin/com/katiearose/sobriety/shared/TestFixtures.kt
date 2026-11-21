package com.katiearose.sobriety.shared

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.math.abs
import kotlin.test.assertTrue

/*
 * Shared helpers for the edge-case test classes in this package.
 *
 * Why a separate file: the same three helpers were copied into several test classes. Keeping
 * them in one place means a change to the model (for example a new constructor parameter of
 * [Addiction]) has to be made only once. The older test classes keep their own private helpers
 * on purpose; a private member function always wins over these top-level ones, so both styles
 * can live side by side without conflicts.
 */

/**
 * Epoch milliseconds of a wall-clock time in the given [tz].
 * Tests pass the time zone explicitly so they never depend on the machine's time zone.
 */
internal fun at(
    tz: TimeZone,
    year: Int,
    month: Int,
    day: Int,
    hour: Int = 0,
    minute: Int = 0,
    second: Int = 0
): Long = LocalDateTime(year, month, day, hour, minute, second).toInstant(tz).toEpochMilliseconds()

/**
 * Builds a minimal tracker from (start, end) pairs, in order. An end of `0` marks the running
 * attempt, exactly like the app's own history format. Everything else is empty or neutral.
 */
internal fun tracker(
    vararg attempts: Pair<Long, Long>,
    status: Addiction.Status = Addiction.Status.Ongoing
): Addiction {
    val history = LinkedHashMap<Long, Long>()
    attempts.forEach { history[it.first] = it.second }
    return Addiction(
        name = "test",
        status = status,
        history = history,
        priority = Addiction.Priority.MEDIUM,
        dailyNotes = LinkedHashMap(),
        timeSaving = LocalTime(0, 0),
        savings = LinkedHashMap(),
        milestones = LinkedHashSet()
    )
}

/** Compares doubles with a small tolerance, because savings are calculated in fractional days. */
internal fun assertNear(expected: Double, actual: Double, eps: Double = 1e-6) =
    assertTrue(abs(expected - actual) < eps, "expected $expected but was $actual")
