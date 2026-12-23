package com.katiearose.sobriety.shared

import kotlin.test.Test
import kotlin.test.assertEquals

/** Tests for [reminderSearchStart]: no reminder twice, none lost. Times in minutes for clarity. */
class ReminderTimingTest {

    private val window = 15L
    private val eight = 10_000L
    private val yesterday = eight - 24 * 60

    private fun start(now: Long, planned: Long, handled: Long) = reminderSearchStart(now, planned, handled, window)

    @Test
    fun normallySearchesFromNow() {
        assertEquals(eight - 300, start(eight - 300, planned = eight, handled = yesterday))
        assertEquals(eight - 300, start(eight - 300, planned = 0, handled = 0))
    }

    @Test
    fun earlyAlarmIsNotSetForTheSameTimeAgain() {
        // Went off 2 minutes early: 20:00 itself must not be found again, now or a minute later.
        assertEquals(eight, start(eight - 2, planned = eight, handled = eight))
        assertEquals(eight, start(eight - 1, planned = eight + 24 * 60, handled = eight))
    }

    @Test
    fun lateAlarmIsNotLost() {
        assertEquals(eight - 1, start(eight + 5, planned = eight, handled = yesterday))
        // At the exact moment as well.
        assertEquals(eight - 1, start(eight, planned = eight, handled = yesterday))
    }

    @Test
    fun answeredAlarmIsNotRepeated() {
        assertEquals(eight + 5, start(eight + 5, planned = eight, handled = eight))
    }

    @Test
    fun longPastAlarmIsNotMadeUpFor() {
        assertEquals(eight + 16, start(eight + 16, planned = eight, handled = yesterday))
    }

    @Test
    fun clockSetBackDoesNotBlockReminders() {
        assertEquals(eight - 300, start(eight - 300, planned = eight + 24 * 60, handled = eight))
    }
}
