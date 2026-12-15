package com.katiearose.sobriety.shared

import kotlinx.datetime.DateTimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Tests for [milestonesReachedBetween], the core of the milestone notifications: exactly the
 * milestones whose goal lies in the checked window, never for stopped or waiting entries.
 * Only hours and days are used, so the results do not depend on the machine's time zone.
 */
class MilestonesReachedTest {

    private val hour = 60L * 60 * 1000
    private val day = 24 * hour
    private val start = 1_000 * day

    private fun withMilestones(status: Addiction.Status = Addiction.Status.Ongoing) =
        tracker(start to 0L, status = status).apply {
            milestones.add(12 to DateTimeUnit.HOUR)
            milestones.add(1 to DateTimeUnit.DAY)
            milestones.add(7 to DateTimeUnit.DAY)
        }

    @Test
    fun onlyMilestonesInsideTheWindowAreReturnedInOrder() {
        val a = withMilestones()
        val reached = a.milestonesReachedBetween(start, start + 2 * day)
        assertEquals(listOf(12 to DateTimeUnit.HOUR, 1 to DateTimeUnit.DAY), reached.map { it.first })
        assertEquals(listOf(start + 12 * hour, start + day), reached.map { it.second })
    }

    @Test
    fun windowBoundsAreExclusiveThenInclusive() {
        val a = withMilestones()
        // A goal exactly at the start of the window was handled by the previous check.
        assertTrue(a.milestonesReachedBetween(start + day, start + 2 * day).isEmpty())
        // A goal exactly at the end of the window is reached now.
        assertEquals(listOf(1 to DateTimeUnit.DAY), a.milestonesReachedBetween(start + day - 1, start + day).map { it.first })
    }

    @Test
    fun stoppedAndWaitingEntriesReachNothing() {
        assertTrue(withMilestones(Addiction.Status.Stopped).milestonesReachedBetween(start, start + 30 * day).isEmpty())
        assertTrue(withMilestones(Addiction.Status.Future).milestonesReachedBetween(start, start + 30 * day).isEmpty())
    }

    @Test
    fun emptyOrReversedWindowGivesNothing() {
        val a = withMilestones()
        assertTrue(a.milestonesReachedBetween(start + day, start + day).isEmpty())
        assertTrue(a.milestonesReachedBetween(start + 2 * day, start).isEmpty())
    }
}
