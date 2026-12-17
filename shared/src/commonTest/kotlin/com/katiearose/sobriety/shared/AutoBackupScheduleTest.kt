package com.katiearose.sobriety.shared

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

/** Tests of the timing of automatic local backups ([AutoBackupSchedule]). */
class AutoBackupScheduleTest {

    private val zone = TimeZone.of("Europe/Berlin")
    private val from = 23 * 60 // 23:00
    private val to = 6 * 60 // 06:00

    private fun at(text: String): Long = LocalDateTime.parse(text).toInstant(zone).toEpochMilliseconds()
    private fun show(millis: Long): String = Instant.fromEpochMilliseconds(millis).toLocalDateTime(zone).toString()

    @Test
    fun windowOverMidnight() {
        assertTrue(AutoBackupSchedule.inWindow(at("2026-12-16T23:00"), from, to, zone))
        assertTrue(AutoBackupSchedule.inWindow(at("2026-12-17T02:30"), from, to, zone))
        assertFalse(AutoBackupSchedule.inWindow(at("2026-12-17T06:00"), from, to, zone))
        assertFalse(AutoBackupSchedule.inWindow(at("2026-12-17T14:00"), from, to, zone))
    }

    @Test
    fun windowWithinOneDayAndWholeDay() {
        assertTrue(AutoBackupSchedule.inWindow(at("2026-12-17T02:00"), 60, 300, zone))
        assertFalse(AutoBackupSchedule.inWindow(at("2026-12-17T05:00"), 60, 300, zone))
        assertTrue(AutoBackupSchedule.inWindow(at("2026-12-17T12:00"), 120, 120, zone))
    }

    @Test
    fun firstBackupDuringTheDayWaitsForTheNight() {
        val next = AutoBackupSchedule.nextCheck(at("2026-12-17T14:00"), 0L, 1, true, from, to, zone)
        assertEquals("2026-12-17T23:00", show(next))
    }

    @Test
    fun firstBackupInsideTheWindowChecksNow() {
        val now = at("2026-12-18T01:15")
        assertEquals(now, AutoBackupSchedule.nextCheck(now, 0L, 1, true, from, to, zone))
    }

    @Test
    fun withoutNightOnlyAnyTimeCounts() {
        val now = at("2026-12-17T14:00")
        assertEquals(now, AutoBackupSchedule.nextCheck(now, 0L, 1, false, from, to, zone))
    }

    @Test
    fun afterANightlyBackupTheNextIsTheFollowingNight() {
        val done = at("2026-12-18T03:10")
        val next = AutoBackupSchedule.nextCheck(done + 30 * 60_000L, done, 1, true, from, to, zone)
        // Due again 21 hours later (24 hours minus the tolerance), inside the next night's window.
        assertEquals("2026-12-19T00:10", show(next))
    }

    @Test
    fun lateBackupDoesNotSkipTheNextNight() {
        // Done at 05:50; due again at 02:50 the next night (tolerance), which is inside the window.
        val done = at("2026-12-18T05:50")
        val next = AutoBackupSchedule.nextCheck(done, done, 1, true, from, to, zone)
        assertEquals("2026-12-19T02:50", show(next))
    }

    @Test
    fun weeklyBackup() {
        val done = at("2026-12-18T01:00")
        val next = AutoBackupSchedule.nextCheck(done, done, 7, true, from, to, zone)
        assertEquals("2026-12-24T23:00", show(next))
    }

    @Test
    fun retryAfterUnmetConditionsStaysInTheWindowOrMovesToTheNextNight() {
        val interval = 30 * 60_000L
        val inside = AutoBackupSchedule.nextCheck(at("2026-12-18T02:00") + interval, 0L, 1, true, from, to, zone)
        assertEquals("2026-12-18T02:30", show(inside))
        val pastEnd = AutoBackupSchedule.nextCheck(at("2026-12-18T05:45") + interval, 0L, 1, true, from, to, zone)
        assertEquals("2026-12-18T23:00", show(pastEnd))
    }

    @Test
    fun daylightSavingNightsKeepTheLocalTime() {
        // Night of the switch to summer time (29 March 2026, 02:00 -> 03:00).
        val next = AutoBackupSchedule.nextCheck(at("2026-03-29T12:00"), 0L, 1, true, from, to, zone)
        assertEquals("2026-03-29T23:00", show(next))
        // A window starting in the skipped hour starts at the first valid moment after it.
        val gap = AutoBackupSchedule.nextWindowStart(at("2026-03-29T01:00"), 2 * 60 + 30, zone)
        assertTrue(AutoBackupSchedule.inWindow(gap, 2 * 60 + 30, 5 * 60, zone) || show(gap).startsWith("2026-03-29T03"))
    }
}
