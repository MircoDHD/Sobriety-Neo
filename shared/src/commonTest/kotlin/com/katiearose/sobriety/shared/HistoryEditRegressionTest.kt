package com.katiearose.sobriety.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Regression tests for problems found in the cross-model review of the history editing
 * (HistoryEdit.kt): data written by older versions, relapse costs of neighbouring relapses, and
 * waiting attempts whose time has just passed. Every value is explicit; no real clock is used.
 */
class HistoryEditRegressionTest {

    private val day = 24L * 60 * 60 * 1000
    private val now = 100 * day

    @Test
    fun relapseStoredByOlderVersionsWithMillisecondGapIsEditable() {
        // Older versions read the clock three times: the old attempt ended 1 ms before the new
        // one started. That is still a relapse, not a stop + restart.
        val a = tracker(0L to 10 * day, 10 * day + 1 to 0L)
        assertTrue(a.isEditableRelapse(10 * day + 1))
        assertEquals(HistoryEditResult.OK, a.moveRelapse(10 * day + 1, 12 * day, now))
        assertEquals(listOf(0L to 12 * day, 12 * day to 0L), a.history.toList())

        val b = tracker(0L to 10 * day, 10 * day + 1 to 0L)
        assertEquals(HistoryEditResult.OK, b.deleteRelapse(10 * day + 1))
        assertEquals(listOf(0L to 0L), b.history.toList())
    }

    @Test
    fun gapLongerThanToleranceIsAStopNotARelapse() {
        val a = tracker(0L to 10 * day, 10 * day + 2_001 to 0L)
        assertEquals(false, a.isEditableRelapse(10 * day + 2_001))
        assertEquals(HistoryEditResult.NOT_A_RELAPSE, a.deleteRelapse(10 * day + 2_001))
    }

    @Test
    fun costsOfANeighbouringRelapseAreNotTakenAlong() {
        // Two relapses one second apart, each with its own cost stored exactly at its moment.
        val r1 = 10 * day
        val r2 = r1 + 1_000
        val a = tracker(0L to r1, r1 to r2, r2 to 0L)
        a.relapseCosts.add(RelapseCost(r1, money = 1.0))
        a.relapseCosts.add(RelapseCost(r2, money = 2.0))

        assertEquals(HistoryEditResult.OK, a.deleteRelapse(r1))
        // Only the cost of r1 is gone; the cost of r2 (closer to r2) stays.
        assertEquals(listOf(RelapseCost(r2, money = 2.0)), a.relapseCosts)
    }

    @Test
    fun movingARelapseMovesOnlyItsOwnCost() {
        val r1 = 10 * day
        val r2 = r1 + 1_500
        val a = tracker(0L to r1, r1 to r2, r2 to 0L)
        a.relapseCosts.add(RelapseCost(r1, money = 1.0))
        a.relapseCosts.add(RelapseCost(r2, money = 2.0))

        assertEquals(HistoryEditResult.OK, a.moveRelapse(r2, 20 * day, now))
        assertEquals(listOf(RelapseCost(r1, money = 1.0), RelapseCost(20 * day, money = 2.0)), a.relapseCosts)
    }

    @Test
    fun waitingAttemptWhoseTimeJustPassedIsNotSplit() {
        // activateIfDue() has not run yet: the status is still Future although the start passed.
        val start = now - day
        val a = tracker(0L to 5 * day, start to 0L, status = Addiction.Status.Future)
        assertEquals(HistoryEditResult.IN_STOPPED_TIME, a.relapseAt(now - 1_000, now))
        assertEquals(listOf(0L to 5 * day, start to 0L), a.history.toList())
        // Inside the older finished attempt it still works.
        assertEquals(HistoryEditResult.OK, a.relapseAt(2 * day, now))
    }

    @Test
    fun firstStartOfAFutureTrackerWithFinishedAttemptsCanBeMoved() {
        val a = tracker(10 * day to 20 * day, now + day to 0L, status = Addiction.Status.Future)
        assertEquals(HistoryEditResult.OK, a.moveFirstStart(8 * day, now))
        assertEquals(8 * day, a.history.keys.first())

        val onlyPlanned = tracker(now + day to 0L, status = Addiction.Status.Future)
        assertEquals(HistoryEditResult.NOT_RUNNING, onlyPlanned.moveFirstStart(now - day, now))
    }

    @Test
    fun relapseNeverGoesBackInTime() {
        // The running attempt starts in the "future" compared to the real clock (clock set back).
        val farFuture = 4_102_444_800_000L // 2100-01-01
        val a = tracker(0L to farFuture, farFuture to 0L)
        a.relapse()
        val list = a.history.toList()
        assertEquals(3, list.size)
        // The new attempt starts right after the previous start, never before it.
        assertEquals(farFuture + 1, list[1].second)
        assertEquals(farFuture + 1, list[2].first)
        assertTrue(list.zipWithNext().all { (x, y) -> x.first < y.first })
    }
}
