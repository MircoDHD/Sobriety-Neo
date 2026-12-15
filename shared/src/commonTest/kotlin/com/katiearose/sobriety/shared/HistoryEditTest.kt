package com.katiearose.sobriety.shared

import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Unit tests for [HistoryEditResult], `isEditableRelapse`, `relapseAt`, `moveRelapse`,
 * `deleteRelapse`, and `moveFirstStart` in HistoryEdit.kt.
 *
 * All timestamps and time zones are passed explicitly so tests never depend on the system
 * clock or the machine's local time zone.
 */
class HistoryEditTest {

    private val utc = TimeZone.UTC
    private val berlin = TimeZone.of("Europe/Berlin")
    private val hourMillis = 60L * 60 * 1000
    private val dayMillis = 24L * hourMillis

    private fun assertUnchanged(
        tracker: Addiction,
        expectedHistoryRef: LinkedHashMap<Long, Long>,
        expectedAttempts: List<Pair<Long, Long>>,
        expectedCosts: List<RelapseCost>,
        expectedStatus: Addiction.Status
    ) {
        assertSame(expectedHistoryRef, tracker.history)
        assertEquals(expectedAttempts, tracker.history.toList())
        assertEquals(expectedCosts, tracker.relapseCosts)
        assertEquals(expectedStatus, tracker.status)
    }

    private fun assertChronological(tracker: Addiction) {
        val keys = tracker.history.keys.toList()
        keys.zipWithNext { a, b ->
            assertTrue(a < b, "Expected chronological keys, but $a >= $b in $keys")
        }
    }

    // ---- isEditableRelapse -------------------------------------------------------------------

    @Test
    fun isEditableRelapseChecksIndexStoppedGapsAndStatuses() {
        val empty = tracker(status = Addiction.Status.Ongoing)
        assertFalse(empty.isEditableRelapse(1_000L))

        val t0 = at(utc, 2026, 1, 1)
        val t1 = at(utc, 2026, 1, 3)
        val t2 = at(utc, 2026, 1, 5)
        val t3 = at(utc, 2026, 1, 10) // restart after stopped gap [t2, t3)
        val t4 = at(utc, 2026, 1, 12)

        val ongoing = tracker(
            t0 to t1,
            t1 to t2,
            t3 to t4,
            t4 to 0L,
            status = Addiction.Status.Ongoing
        )
        assertFalse(ongoing.isEditableRelapse(t0))
        assertTrue(ongoing.isEditableRelapse(t1))
        assertFalse(ongoing.isEditableRelapse(t2)) // end of attempt before gap, not a start
        assertFalse(ongoing.isEditableRelapse(t3)) // restart after stopped gap
        assertTrue(ongoing.isEditableRelapse(t4))
        assertFalse(ongoing.isEditableRelapse(t4 + 1_000L)) // unknown

        val stopped = tracker(
            t0 to t1,
            t1 to t2,
            t3 to t4,
            status = Addiction.Status.Stopped
        )
        assertFalse(stopped.isEditableRelapse(t0))
        assertTrue(stopped.isEditableRelapse(t1))
        assertFalse(stopped.isEditableRelapse(t3))

        val futureStart = at(utc, 2026, 2, 1)
        val future = tracker(
            t0 to t1,
            t1 to t2,
            futureStart to 0L,
            status = Addiction.Status.Future
        )
        assertFalse(future.isEditableRelapse(t0))
        assertTrue(future.isEditableRelapse(t1))
        assertFalse(future.isEditableRelapse(futureStart))

        // Even if a waiting Future attempt happens to match the previous attempt's end, it is a plan.
        val futureAdjacent = tracker(
            t0 to t1,
            t1 to 0L,
            status = Addiction.Status.Future
        )
        assertFalse(futureAdjacent.isEditableRelapse(t1))
    }

    // ---- relapseAt ---------------------------------------------------------------------------

    @Test
    fun relapseAtSplitsRunningAttemptIncludingExactNowBoundary() {
        val t0 = at(utc, 2026, 3, 1, 10, 0, 0)
        val t1 = at(utc, 2026, 3, 2, 10, 0, 0)
        val now = at(utc, 2026, 3, 5, 12, 0, 0)
        val a = tracker(t0 to 0L, status = Addiction.Status.Ongoing)
        val historyRef = a.history

        assertEquals(HistoryEditResult.OK, a.relapseAt(t1, now))
        assertSame(historyRef, a.history)
        assertEquals(listOf(t0 to t1, t1 to 0L), a.history.toList())
        assertChronological(a)
        assertEquals(Addiction.Status.Ongoing, a.status)

        // Exact boundary: timeMillis == nowMillis splits the running attempt at nowMillis.
        assertEquals(HistoryEditResult.OK, a.relapseAt(now, now))
        assertSame(historyRef, a.history)
        assertEquals(listOf(t0 to t1, t1 to now, now to 0L), a.history.toList())
        assertChronological(a)
    }

    @Test
    fun relapseAtSplitsOlderFinishedAttemptWithoutAffectingRunningAttempt() {
        val t0 = at(utc, 2026, 3, 1)
        val t1 = at(utc, 2026, 3, 4)
        val t2 = at(utc, 2026, 3, 8)
        val split1 = at(utc, 2026, 3, 2, 12, 0, 0)
        val split2 = at(utc, 2026, 3, 6, 15, 30, 0)
        val now = at(utc, 2026, 3, 10)

        val a = tracker(t0 to t1, t1 to t2, t2 to 0L, status = Addiction.Status.Ongoing)
        val historyRef = a.history

        assertEquals(HistoryEditResult.OK, a.relapseAt(split1, now))
        assertSame(historyRef, a.history)
        assertEquals(
            listOf(t0 to split1, split1 to t1, t1 to t2, t2 to 0L),
            a.history.toList()
        )
        assertChronological(a)

        assertEquals(HistoryEditResult.OK, a.relapseAt(split2, now))
        assertSame(historyRef, a.history)
        assertEquals(
            listOf(t0 to split1, split1 to t1, t1 to split2, split2 to t2, t2 to 0L),
            a.history.toList()
        )
        assertChronological(a)
    }

    @Test
    fun relapseAtSupportsStoppedAndFutureTrackers() {
        val t0 = at(utc, 2026, 4, 1)
        val t1 = at(utc, 2026, 4, 5)
        val split = at(utc, 2026, 4, 3)
        val now = at(utc, 2026, 4, 10)

        val stopped = tracker(t0 to t1, status = Addiction.Status.Stopped)
        val stoppedRef = stopped.history
        assertEquals(HistoryEditResult.OK, stopped.relapseAt(split, now))
        assertSame(stoppedRef, stopped.history)
        assertEquals(listOf(t0 to split, split to t1), stopped.history.toList())
        assertEquals(Addiction.Status.Stopped, stopped.status)

        // At exact stop end or after stop end (and <= now) is in stopped time.
        assertEquals(HistoryEditResult.IN_STOPPED_TIME, stopped.relapseAt(t1, now))
        assertEquals(HistoryEditResult.IN_STOPPED_TIME, stopped.relapseAt(t1 + 1_000L, now))
        assertEquals(listOf(t0 to split, split to t1), stopped.history.toList())

        val futureStart = at(utc, 2026, 5, 1)
        val future = tracker(t0 to t1, futureStart to 0L, status = Addiction.Status.Future)
        val futureRef = future.history
        assertEquals(HistoryEditResult.OK, future.relapseAt(split, now))
        assertSame(futureRef, future.history)
        assertEquals(
            listOf(t0 to split, split to t1, futureStart to 0L),
            future.history.toList()
        )
        assertEquals(Addiction.Status.Future, future.status)

        // Splitting the waiting future attempt lies in the future relative to now.
        assertEquals(HistoryEditResult.IN_FUTURE, future.relapseAt(futureStart + 1_000L, now))
    }

    @Test
    fun relapseAtRejectsInvalidMomentsAndChangesNothing() {
        val t0 = at(utc, 2026, 5, 1)
        val t1 = at(utc, 2026, 5, 3)
        val t2 = at(utc, 2026, 5, 6) // restart after stopped gap [t1, t2)
        val now = at(utc, 2026, 5, 10)

        val empty = tracker(status = Addiction.Status.Ongoing)
        val emptyRef = empty.history
        assertEquals(HistoryEditResult.BEFORE_FIRST_START, empty.relapseAt(t0, now))
        assertUnchanged(empty, emptyRef, emptyList(), emptyList(), Addiction.Status.Ongoing)

        val a = tracker(t0 to t1, t2 to 0L, status = Addiction.Status.Ongoing)
        val existingCost = RelapseCost(t1, money = 5.0, minutes = 10L)
        a.relapseCosts.add(existingCost)
        val historyRef = a.history
        val expectedAttempts = listOf(t0 to t1, t2 to 0L)
        val expectedCosts = listOf(existingCost)

        assertEquals(HistoryEditResult.IN_FUTURE, a.relapseAt(now + 1L, now, RelapseCost(0L, 9.0, 5L)))
        assertUnchanged(a, historyRef, expectedAttempts, expectedCosts, Addiction.Status.Ongoing)

        assertEquals(HistoryEditResult.BEFORE_FIRST_START, a.relapseAt(t0 - 1L, now))
        assertUnchanged(a, historyRef, expectedAttempts, expectedCosts, Addiction.Status.Ongoing)

        assertEquals(HistoryEditResult.SAME_TIME, a.relapseAt(t0, now))
        assertUnchanged(a, historyRef, expectedAttempts, expectedCosts, Addiction.Status.Ongoing)

        assertEquals(HistoryEditResult.SAME_TIME, a.relapseAt(t2, now))
        assertUnchanged(a, historyRef, expectedAttempts, expectedCosts, Addiction.Status.Ongoing)

        // Exact end before a stopped gap, and strictly inside the gap.
        assertEquals(HistoryEditResult.IN_STOPPED_TIME, a.relapseAt(t1, now))
        assertUnchanged(a, historyRef, expectedAttempts, expectedCosts, Addiction.Status.Ongoing)

        assertEquals(HistoryEditResult.IN_STOPPED_TIME, a.relapseAt(t1 + 1L, now))
        assertUnchanged(a, historyRef, expectedAttempts, expectedCosts, Addiction.Status.Ongoing)

        assertEquals(HistoryEditResult.IN_STOPPED_TIME, a.relapseAt(t2 - 1L, now))
        assertUnchanged(a, historyRef, expectedAttempts, expectedCosts, Addiction.Status.Ongoing)
    }

    @Test
    fun relapseAtStoresCostsOnlyWhenMoneyOrMinutesPositive() {
        val t0 = at(utc, 2026, 6, 1)
        val now = at(utc, 2026, 6, 10)
        val a = tracker(t0 to 0L, status = Addiction.Status.Ongoing)

        assertEquals(HistoryEditResult.OK, a.relapseAt(t0 + dayMillis, now, null))
        assertEquals(HistoryEditResult.OK, a.relapseAt(t0 + 2 * dayMillis, now, RelapseCost(123L, 0.0, 0L)))
        assertEquals(HistoryEditResult.OK, a.relapseAt(t0 + 3 * dayMillis, now, RelapseCost(123L, -4.0, -5L)))
        assertTrue(a.relapseCosts.isEmpty())

        val moneyTime = t0 + 4 * dayMillis
        assertEquals(HistoryEditResult.OK, a.relapseAt(moneyTime, now, RelapseCost(999L, money = 12.5, minutes = 0L)))
        val minutesTime = t0 + 5 * dayMillis
        assertEquals(HistoryEditResult.OK, a.relapseAt(minutesTime, now, RelapseCost(999L, money = 0.0, minutes = 25L)))
        val bothTime = t0 + 6 * dayMillis
        assertEquals(HistoryEditResult.OK, a.relapseAt(bothTime, now, RelapseCost(999L, money = 3.75, minutes = 10L)))

        assertEquals(3, a.relapseCosts.size)
        assertEquals(moneyTime, a.relapseCosts[0].timeMillis)
        assertNear(12.5, a.relapseCosts[0].money)
        assertEquals(0L, a.relapseCosts[0].minutes)

        assertEquals(minutesTime, a.relapseCosts[1].timeMillis)
        assertNear(0.0, a.relapseCosts[1].money)
        assertEquals(25L, a.relapseCosts[1].minutes)

        assertEquals(bothTime, a.relapseCosts[2].timeMillis)
        assertNear(3.75, a.relapseCosts[2].money)
        assertEquals(10L, a.relapseCosts[2].minutes)
    }

    // ---- moveRelapse -------------------------------------------------------------------------

    @Test
    fun moveRelapseShiftsMiddleAndRunningRelapsesAndPreservesMapAndOrder() {
        val t0 = at(utc, 2026, 7, 1)
        val t1 = at(utc, 2026, 7, 4)
        val t2 = at(utc, 2026, 7, 8)
        val now = at(utc, 2026, 7, 12)

        val a = tracker(t0 to t1, t1 to t2, t2 to 0L, status = Addiction.Status.Ongoing)
        val historyRef = a.history

        // No-op move to exact same millisecond returns OK.
        assertEquals(HistoryEditResult.OK, a.moveRelapse(t1, t1, now))
        assertEquals(listOf(t0 to t1, t1 to t2, t2 to 0L), a.history.toList())

        // Move middle relapse earlier (to t0 + 1ms) and later (to t2 - 1ms).
        assertEquals(HistoryEditResult.OK, a.moveRelapse(t1, t0 + 1L, now))
        assertSame(historyRef, a.history)
        assertEquals(listOf(t0 to (t0 + 1L), (t0 + 1L) to t2, t2 to 0L), a.history.toList())
        assertChronological(a)

        assertEquals(HistoryEditResult.OK, a.moveRelapse(t0 + 1L, t2 - 1L, now))
        assertSame(historyRef, a.history)
        assertEquals(listOf(t0 to (t2 - 1L), (t2 - 1L) to t2, t2 to 0L), a.history.toList())
        assertChronological(a)

        // Move running relapse earlier and up to exact nowMillis.
        assertEquals(HistoryEditResult.OK, a.moveRelapse(t2, now, now))
        assertSame(historyRef, a.history)
        assertEquals(listOf(t0 to (t2 - 1L), (t2 - 1L) to now, now to 0L), a.history.toList())
        assertChronological(a)

        // Also works on Stopped and earlier relapses in Future trackers.
        val stopped = tracker(t0 to t1, t1 to t2, status = Addiction.Status.Stopped)
        assertEquals(HistoryEditResult.OK, stopped.moveRelapse(t1, t1 + dayMillis, now))
        assertEquals(listOf(t0 to (t1 + dayMillis), (t1 + dayMillis) to t2), stopped.history.toList())
        assertEquals(Addiction.Status.Stopped, stopped.status)

        val futureStart = at(utc, 2026, 8, 1)
        val future = tracker(t0 to t1, t1 to t2, futureStart to 0L, status = Addiction.Status.Future)
        assertEquals(HistoryEditResult.OK, future.moveRelapse(t1, t1 - dayMillis, now))
        assertEquals(
            listOf(t0 to (t1 - dayMillis), (t1 - dayMillis) to t2, futureStart to 0L),
            future.history.toList()
        )
        assertEquals(Addiction.Status.Future, future.status)
    }

    @Test
    fun moveRelapseEnforcesBoundariesAndChangesNothingOnFailure() {
        val t0 = at(utc, 2026, 7, 1)
        val t1 = at(utc, 2026, 7, 3)
        val t2 = at(utc, 2026, 7, 6)
        val t3 = at(utc, 2026, 7, 9) // restart after stopped gap [t2, t3)
        val t4 = at(utc, 2026, 7, 11)
        val now = at(utc, 2026, 7, 15)

        val a = tracker(
            t0 to t1,
            t1 to t2,
            t3 to t4,
            t4 to 0L,
            status = Addiction.Status.Ongoing
        )
        val c1 = RelapseCost(t1, money = 10.0, minutes = 5L)
        a.relapseCosts.add(c1)
        val historyRef = a.history
        val expectedAttempts = listOf(t0 to t1, t1 to t2, t3 to t4, t4 to 0L)
        val expectedCosts = listOf(c1)

        // Not editable: first start, restart after gap, unknown, even when old == new.
        assertEquals(HistoryEditResult.NOT_A_RELAPSE, a.moveRelapse(t0, t0, now))
        assertUnchanged(a, historyRef, expectedAttempts, expectedCosts, Addiction.Status.Ongoing)

        assertEquals(HistoryEditResult.NOT_A_RELAPSE, a.moveRelapse(t3, t3 + hourMillis, now))
        assertUnchanged(a, historyRef, expectedAttempts, expectedCosts, Addiction.Status.Ongoing)

        assertEquals(HistoryEditResult.NOT_A_RELAPSE, a.moveRelapse(t1 + 500L, t1 + 1000L, now))
        assertUnchanged(a, historyRef, expectedAttempts, expectedCosts, Addiction.Status.Ongoing)

        // Future waiting attempt is not a relapse.
        val futureStart = at(utc, 2026, 8, 1)
        val future = tracker(t0 to t1, futureStart to 0L, status = Addiction.Status.Future)
        assertEquals(HistoryEditResult.NOT_A_RELAPSE, future.moveRelapse(futureStart, futureStart + 1000L, now))

        // IN_FUTURE: 1ms after nowMillis on running relapse.
        assertEquals(HistoryEditResult.IN_FUTURE, a.moveRelapse(t4, now + 1L, now))
        assertUnchanged(a, historyRef, expectedAttempts, expectedCosts, Addiction.Status.Ongoing)

        // Equal to the previous start is SAME_TIME, before it BEFORE_PREVIOUS (t0 for t1; t3 for t4).
        assertEquals(HistoryEditResult.SAME_TIME, a.moveRelapse(t1, t0, now))
        assertUnchanged(a, historyRef, expectedAttempts, expectedCosts, Addiction.Status.Ongoing)

        assertEquals(HistoryEditResult.BEFORE_PREVIOUS, a.moveRelapse(t1, t0 - 1L, now))
        assertUnchanged(a, historyRef, expectedAttempts, expectedCosts, Addiction.Status.Ongoing)

        assertEquals(HistoryEditResult.SAME_TIME, a.moveRelapse(t4, t3, now))
        assertUnchanged(a, historyRef, expectedAttempts, expectedCosts, Addiction.Status.Ongoing)

        // Equal to the end of the finished attempt is SAME_TIME, after it AFTER_NEXT (t2 for t1).
        assertEquals(HistoryEditResult.SAME_TIME, a.moveRelapse(t1, t2, now))
        assertUnchanged(a, historyRef, expectedAttempts, expectedCosts, Addiction.Status.Ongoing)

        assertEquals(HistoryEditResult.AFTER_NEXT, a.moveRelapse(t1, t2 + 1L, now))
        assertUnchanged(a, historyRef, expectedAttempts, expectedCosts, Addiction.Status.Ongoing)
    }

    @Test
    fun moveRelapseUpdatesCostsWithinTwoSecondToleranceOnly() {
        val t0 = at(utc, 2026, 7, 1)
        val t1 = at(utc, 2026, 7, 5)
        val t2 = at(utc, 2026, 7, 10)
        val newT1 = at(utc, 2026, 7, 6)
        val now = at(utc, 2026, 7, 15)

        val a = tracker(t0 to t1, t1 to t2, t2 to 0L, status = Addiction.Status.Ongoing)
        a.relapseCosts.addAll(
            listOf(
                RelapseCost(t1, money = 10.0, minutes = 5L),
                RelapseCost(t1 + 2_000L, money = 2.0, minutes = 1L),
                RelapseCost(t1 - 2_000L, money = 3.0, minutes = 2L),
                RelapseCost(t1 + 2_001L, money = 4.0, minutes = 3L),
                RelapseCost(t1 - 2_001L, money = 5.0, minutes = 4L),
                RelapseCost(t2, money = 99.0, minutes = 60L)
            )
        )

        assertEquals(HistoryEditResult.OK, a.moveRelapse(t1, newT1, now))
        assertEquals(newT1, a.relapseCosts[0].timeMillis)
        assertNear(10.0, a.relapseCosts[0].money)
        assertEquals(5L, a.relapseCosts[0].minutes)

        assertEquals(newT1, a.relapseCosts[1].timeMillis)
        assertEquals(newT1, a.relapseCosts[2].timeMillis)

        // Outside +-2000ms tolerance and other relapse's cost stay untouched.
        assertEquals(t1 + 2_001L, a.relapseCosts[3].timeMillis)
        assertEquals(t1 - 2_001L, a.relapseCosts[4].timeMillis)
        assertEquals(t2, a.relapseCosts[5].timeMillis)
    }

    // ---- deleteRelapse -----------------------------------------------------------------------

    @Test
    fun deleteRelapseMergesAttemptsPreservesGapsAndRemovesMatchingCosts() {
        val t0 = at(utc, 2026, 8, 1)
        val t1 = at(utc, 2026, 8, 3)
        val t2 = at(utc, 2026, 8, 6)
        val t3 = at(utc, 2026, 8, 9) // restart after stopped gap [t2, t3)
        val t4 = at(utc, 2026, 8, 12)

        val a = tracker(
            t0 to t1,
            t1 to t2,
            t3 to t4,
            t4 to 0L,
            status = Addiction.Status.Ongoing
        )
        a.relapseCosts.addAll(
            listOf(
                RelapseCost(t1, money = 10.0, minutes = 5L),
                RelapseCost(t1 + 2_000L, money = 1.0, minutes = 1L),
                RelapseCost(t1 - 2_000L, money = 2.0, minutes = 2L),
                RelapseCost(t1 + 2_001L, money = 3.0, minutes = 3L),
                RelapseCost(t4, money = 20.0, minutes = 30L)
            )
        )
        val historyRef = a.history

        // Delete middle relapse t1 (right before stopped gap [t2, t3)): merges [t0, t1) + [t1, t2).
        assertEquals(HistoryEditResult.OK, a.deleteRelapse(t1))
        assertSame(historyRef, a.history)
        assertEquals(listOf(t0 to t2, t3 to t4, t4 to 0L), a.history.toList())
        assertChronological(a)
        assertEquals(
            listOf(
                RelapseCost(t1 + 2_001L, money = 3.0, minutes = 3L),
                RelapseCost(t4, money = 20.0, minutes = 30L)
            ),
            a.relapseCosts
        )

        // Delete relapse t4 (bordering running attempt): t3 becomes running again.
        assertEquals(HistoryEditResult.OK, a.deleteRelapse(t4))
        assertSame(historyRef, a.history)
        assertEquals(listOf(t0 to t2, t3 to 0L), a.history.toList())
        assertChronological(a)
        assertEquals(
            listOf(RelapseCost(t1 + 2_001L, money = 3.0, minutes = 3L)),
            a.relapseCosts
        )

        // Deleting non-relapses fails and changes nothing.
        val expectedAttempts = listOf(t0 to t2, t3 to 0L)
        val expectedCosts = listOf(RelapseCost(t1 + 2_001L, money = 3.0, minutes = 3L))
        assertEquals(HistoryEditResult.NOT_A_RELAPSE, a.deleteRelapse(t0))
        assertUnchanged(a, historyRef, expectedAttempts, expectedCosts, Addiction.Status.Ongoing)
        assertEquals(HistoryEditResult.NOT_A_RELAPSE, a.deleteRelapse(t3))
        assertUnchanged(a, historyRef, expectedAttempts, expectedCosts, Addiction.Status.Ongoing)
        assertEquals(HistoryEditResult.NOT_A_RELAPSE, a.deleteRelapse(t2))
        assertUnchanged(a, historyRef, expectedAttempts, expectedCosts, Addiction.Status.Ongoing)

        // Works for Stopped and earlier relapses in Future trackers; Future last entry fails.
        val stopped = tracker(t0 to t1, t1 to t2, status = Addiction.Status.Stopped)
        assertEquals(HistoryEditResult.OK, stopped.deleteRelapse(t1))
        assertEquals(listOf(t0 to t2), stopped.history.toList())
        assertEquals(Addiction.Status.Stopped, stopped.status)

        val futureStart = at(utc, 2026, 9, 1)
        val future = tracker(t0 to t1, t1 to t2, futureStart to 0L, status = Addiction.Status.Future)
        assertEquals(HistoryEditResult.NOT_A_RELAPSE, future.deleteRelapse(futureStart))
        assertEquals(HistoryEditResult.OK, future.deleteRelapse(t1))
        assertEquals(listOf(t0 to t2, futureStart to 0L), future.history.toList())
        assertEquals(Addiction.Status.Future, future.status)
    }

    // ---- moveFirstStart ----------------------------------------------------------------------

    @Test
    fun moveFirstStartHandlesOngoingStoppedFutureEmptyAndBoundaries() {
        val t0 = at(utc, 2026, 10, 5)
        val t1 = at(utc, 2026, 10, 10)
        val now = at(utc, 2026, 10, 15)

        // Future tracker returns NOT_RUNNING even when newMillis == t0.
        val future = tracker(at(utc, 2026, 11, 1) to 0L, status = Addiction.Status.Future)
        val futureRef = future.history
        val futureStart = future.history.keys.single()
        assertEquals(HistoryEditResult.NOT_RUNNING, future.moveFirstStart(futureStart, now))
        assertUnchanged(future, futureRef, listOf(futureStart to 0L), emptyList(), Addiction.Status.Future)

        // Empty history returns NOT_A_RELAPSE.
        val empty = tracker(status = Addiction.Status.Ongoing)
        val emptyRef = empty.history
        assertEquals(HistoryEditResult.NOT_A_RELAPSE, empty.moveFirstStart(t0, now))
        assertUnchanged(empty, emptyRef, emptyList(), emptyList(), Addiction.Status.Ongoing)

        // Single running attempt: can move earlier, later, and up to nowMillis; > nowMillis fails.
        val single = tracker(t0 to 0L, status = Addiction.Status.Ongoing)
        val singleRef = single.history
        assertEquals(HistoryEditResult.OK, single.moveFirstStart(t0, now))
        assertEquals(HistoryEditResult.IN_FUTURE, single.moveFirstStart(now + 1L, now))
        assertUnchanged(single, singleRef, listOf(t0 to 0L), emptyList(), Addiction.Status.Ongoing)

        assertEquals(HistoryEditResult.OK, single.moveFirstStart(t0 - dayMillis, now))
        assertSame(singleRef, single.history)
        assertEquals(listOf((t0 - dayMillis) to 0L), single.history.toList())

        assertEquals(HistoryEditResult.OK, single.moveFirstStart(now, now))
        assertSame(singleRef, single.history)
        assertEquals(listOf(now to 0L), single.history.toList())

        // Multi-attempt Ongoing: cannot reach or pass the end of the first attempt (t1).
        val multi = tracker(t0 to t1, t1 to 0L, status = Addiction.Status.Ongoing)
        val cost = RelapseCost(t1, money = 8.0, minutes = 10L)
        multi.relapseCosts.add(cost)
        val multiRef = multi.history

        assertEquals(HistoryEditResult.SAME_TIME, multi.moveFirstStart(t1, now))
        assertUnchanged(multi, multiRef, listOf(t0 to t1, t1 to 0L), listOf(cost), Addiction.Status.Ongoing)

        assertEquals(HistoryEditResult.AFTER_NEXT, multi.moveFirstStart(t1 + 1L, now))
        assertUnchanged(multi, multiRef, listOf(t0 to t1, t1 to 0L), listOf(cost), Addiction.Status.Ongoing)

        assertEquals(HistoryEditResult.OK, multi.moveFirstStart(t1 - 1L, now))
        assertSame(multiRef, multi.history)
        assertEquals(listOf((t1 - 1L) to t1, t1 to 0L), multi.history.toList())
        assertChronological(multi)
        assertEquals(listOf(cost), multi.relapseCosts)

        // Stopped tracker: can move first start while staying < firstEnd and <= nowMillis.
        val stopped = tracker(t0 to t1, status = Addiction.Status.Stopped)
        val stoppedRef = stopped.history
        assertEquals(HistoryEditResult.SAME_TIME, stopped.moveFirstStart(t1, now))
        assertUnchanged(stopped, stoppedRef, listOf(t0 to t1), emptyList(), Addiction.Status.Stopped)

        assertEquals(HistoryEditResult.IN_FUTURE, stopped.moveFirstStart(now + 1L, now))
        assertUnchanged(stopped, stoppedRef, listOf(t0 to t1), emptyList(), Addiction.Status.Stopped)

        assertEquals(HistoryEditResult.OK, stopped.moveFirstStart(t0 - 2 * dayMillis, now))
        assertSame(stoppedRef, stopped.history)
        assertEquals(listOf((t0 - 2 * dayMillis) to t1), stopped.history.toList())
        assertEquals(Addiction.Status.Stopped, stopped.status)
    }

    // ---- End-to-end with non-UTC timezone and savings ----------------------------------------

    @Test
    fun historyEditsWithBerlinTimezoneStayConsistentWithSavings() {
        // Across the October DST fallback in Europe/Berlin (2026-10-25 has 25 hours).
        val start = at(berlin, 2026, 10, 24, 12, 0, 0)
        val relapse1 = at(berlin, 2026, 10, 25, 12, 0, 0)
        val movedRelapse1 = at(berlin, 2026, 10, 26, 12, 0, 0)
        val now = at(berlin, 2026, 10, 27, 12, 0, 0)

        val a = tracker(start to 0L, status = Addiction.Status.Ongoing)
        a.savings["Coffee"] = Pair(24.0, "EUR")
        a.savingsMeta["Coffee"] = SavingMeta(SavingCategory.MONEY, RatePeriod.DAY, 24.0)

        // Log a past relapse with a 5 EUR cost, move it, then delete it.
        assertEquals(
            HistoryEditResult.OK,
            a.relapseAt(relapse1, now, RelapseCost(0L, money = 5.0, minutes = 0L))
        )
        assertEquals(HistoryEditResult.OK, a.moveRelapse(relapse1, movedRelapse1, now))

        // Total elapsed is 73h (Oct 24 12:00 -> Oct 27 12:00 in Berlin spans 25h on Oct 25 + 24h + 24h).
        val summaryAfterMove = a.calculateSavings(nowMillis = now, timeZone = berlin)
        assertNear((73.0 / 24.0) * 24.0 - 5.0, summaryAfterMove.moneyByCurrency.getValue("EUR").total)
        assertNear(24.0, summaryAfterMove.moneyByCurrency.getValue("EUR").currentStreak)

        assertEquals(HistoryEditResult.OK, a.deleteRelapse(movedRelapse1))
        val summaryAfterDelete = a.calculateSavings(nowMillis = now, timeZone = berlin)
        assertNear(73.0, summaryAfterDelete.moneyByCurrency.getValue("EUR").total)
        assertNear(73.0, summaryAfterDelete.moneyByCurrency.getValue("EUR").currentStreak)
        assertTrue(a.relapseCosts.isEmpty())
    }
}
