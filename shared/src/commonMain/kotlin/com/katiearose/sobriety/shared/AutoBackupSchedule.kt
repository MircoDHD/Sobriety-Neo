package com.katiearose.sobriety.shared

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * When the automatic local backup should next look at the phone's state (pure calculation, no
 * Android, so it is unit tested).
 *
 * The idea (owner's design): a backup is **due** once per chosen number of days. While it is due,
 * the app checks every few minutes whether the chosen conditions are met (for example charging
 * and screen off). With "only at night" the checks only happen between two times of day, so a
 * backup still happens when the user goes to sleep at a different time each night: the first
 * check after the screen went off in the window catches it.
 *
 * All times are milliseconds since 1970 (UTC); [zone] decides what "23:00" means.
 */
object AutoBackupSchedule {

    private const val MINUTE = 60_000L
    private const val DAY = 24 * 60 * MINUTE

    /**
     * A backup counts as due this much before the full period is over. Without it, a nightly
     * backup made at 03:10 would not be due the next night before 03:10, and a backup made late
     * in the window would push the next one later and later.
     */
    const val DUE_TOLERANCE_MILLIS = 3 * 60 * MINUTE

    /** The moment from which the next backup is due (0 = due now, no backup yet). */
    fun dueAt(lastSuccess: Long, frequencyDays: Int): Long =
        if (lastSuccess <= 0L) 0L else lastSuccess + frequencyDays.coerceAtLeast(1) * DAY - DUE_TOLERANCE_MILLIS

    /**
     * True if [millis] lies in the daily window from [fromMinute] to [toMinute] (minutes after
     * midnight, end excluded). A window may pass midnight (23:00 to 06:00); equal start and end
     * mean the whole day.
     */
    fun inWindow(millis: Long, fromMinute: Int, toMinute: Int, zone: TimeZone): Boolean {
        if (fromMinute == toMinute) return true
        val time = Instant.fromEpochMilliseconds(millis).toLocalDateTime(zone).time
        val minute = time.hour * 60 + time.minute
        return if (fromMinute < toMinute) minute in fromMinute until toMinute
        else minute >= fromMinute || minute < toMinute
    }

    /** The next start of the window at or after [millis]. */
    fun nextWindowStart(millis: Long, fromMinute: Int, zone: TimeZone): Long {
        val local = Instant.fromEpochMilliseconds(millis).toLocalDateTime(zone)
        val start = LocalTime(fromMinute / 60, fromMinute % 60)
        val today = LocalDateTime(local.date, start).toInstant(zone).toEpochMilliseconds()
        if (today >= millis) return today
        val tomorrow = local.date.plus(DatePeriod(days = 1))
        return LocalDateTime(tomorrow, start).toInstant(zone).toEpochMilliseconds()
    }

    /**
     * When to check next: not before [earliest] (now, or now plus the check interval after a
     * check whose conditions were not met), not before the backup is due, and with
     * [nightOnly] inside the window.
     */
    fun nextCheck(
        earliest: Long,
        lastSuccess: Long,
        frequencyDays: Int,
        nightOnly: Boolean,
        fromMinute: Int,
        toMinute: Int,
        zone: TimeZone
    ): Long {
        val t = maxOf(earliest, dueAt(lastSuccess, frequencyDays))
        if (!nightOnly || inWindow(t, fromMinute, toMinute, zone)) return t
        return nextWindowStart(t, fromMinute, zone)
    }

    /** With less of a night left than this (or half of a short one), the next night counts. */
    private const val MIN_CHANCE = 60 * MINUTE

    /** Without a night: time to meet the conditions (e.g. charging) after the full period is over. */
    private const val DAY_GRACE = 12 * 60 * MINUTE

    /**
     * When a backup counts as missed if there still is none: at the end of the first night in
     * which it was due, or without [nightOnly] half a day after the period is over.
     *
     * @param since not before this moment; when the backups were turned on or their settings
     *   changed, or when a missed backup was last reported (the next night is a new chance)
     */
    fun missedAt(
        since: Long,
        lastSuccess: Long,
        frequencyDays: Int,
        nightOnly: Boolean,
        fromMinute: Int,
        toMinute: Int,
        zone: TimeZone
    ): Long {
        val t = maxOf(since, dueAt(lastSuccess, frequencyDays))
        if (!nightOnly || fromMinute == toMinute) return t + DUE_TOLERANCE_MILLIS + DAY_GRACE
        // The end of a window is calculated like the start of one at that time of day.
        fun endAfter(moment: Long) = nextWindowStart(moment + 1, toMinute, zone)
        val start = if (inWindow(t, fromMinute, toMinute, zone)) t else nextWindowStart(t, fromMinute, zone)
        val end = endAfter(start)
        val length = ((toMinute - fromMinute + 24 * 60) % (24 * 60)) * MINUTE
        if (end - start >= minOf(MIN_CHANCE, length / 2)) return end
        return endAfter(nextWindowStart(end, fromMinute, zone))
    }
}
