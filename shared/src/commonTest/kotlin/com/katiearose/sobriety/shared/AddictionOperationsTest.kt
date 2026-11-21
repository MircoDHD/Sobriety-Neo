package com.katiearose.sobriety.shared

import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Ignore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Tests for [Addiction] methods and edge cases not covered in [AddictionTest], including
 * attempt averages, daily notes and milestone sorting/filtering, status transitions, relapse
 * cost rules, and milestone progress boundary conditions.
 *
 * Most tests use explicit timestamps via `history`, `activateIfDue`, `Status.Stopped` /
 * `Status.Future` and `TimeBased` milestone units. A few methods (`stopAbstaining`, `relapse`,
 * `newInstance`) read the real clock inside the app code and take no `nowMillis` parameter;
 * their tests only assert bounds around clock readings or use dates far in the past/future.
 */
class AddictionOperationsTest {

    private val hourMillis = 60L * 60 * 1000
    private val dayMillis = 24L * hourMillis

    // ---- Attempt duration averages -----------------------------------------------------------

    @Test
    fun calculateAvgRelapseDurationCoversSingleSubsetZeroAndHugeDurations() {
        val a = tracker(
            0L to 1000L,                  // 1s
            1000L to 1000L,               // 0ms (relapse at same instant)
            2000L to 2000L + 5 * dayMillis, // 5 days
            10 * dayMillis to 0L          // running
        )
        assertEquals(0L, a.calculateAvgRelapseDuration(emptyList()))
        assertEquals(1000L, a.calculateAvgRelapseDuration(listOf(0)))
        assertEquals(0L, a.calculateAvgRelapseDuration(listOf(1)))
        assertEquals((1000L + 0L + 5 * dayMillis) / 3, a.calculateAvgRelapseDuration(listOf(2, 0, 1)))

        val multiYear = 3650L * dayMillis
        val longTracker = tracker(0L to multiYear, multiYear to 3 * multiYear)
        assertEquals((multiYear + 2 * multiYear) / 2, longTracker.calculateAvgRelapseDuration(listOf(0, 1)))
    }

    @Test
    fun calculateRecentAverageHandlesStatusesAndCounts() {
        val ongoingSingle = tracker(1000L to 0L, status = Addiction.Status.Ongoing)
        assertNull(ongoingSingle.calculateRecentAverage(1))

        val ongoingMulti = tracker(
            0L to 10_000L,
            10_000L to 30_000L,
            30_000L to 70_000L,
            70_000L to 0L,
            status = Addiction.Status.Ongoing
        )
        assertNull(ongoingMulti.calculateRecentAverage(0))
        assertNull(ongoingMulti.calculateRecentAverage(-2))
        assertEquals(40_000L, ongoingMulti.calculateRecentAverage(1))
        assertEquals(30_000L, ongoingMulti.calculateRecentAverage(2))
        // Requesting more attempts than finished returns average of all finished attempts.
        assertEquals((10_000L + 20_000L + 40_000L) / 3, ongoingMulti.calculateRecentAverage(10))

        val futureWithPrior = tracker(
            0L to 10_000L,
            4_102_444_800_000L to 0L,
            status = Addiction.Status.Future
        )
        assertEquals(10_000L, futureWithPrior.calculateRecentAverage(5))

        val futureOnly = tracker(4_102_444_800_000L to 0L, status = Addiction.Status.Future)
        assertNull(futureOnly.calculateRecentAverage(1))

        val stopped = tracker(
            0L to 10_000L,
            10_000L to 50_000L,
            status = Addiction.Status.Stopped
        )
        assertEquals(40_000L, stopped.calculateRecentAverage(1))
        assertEquals(25_000L, stopped.calculateRecentAverage(2))

        val emptyHistory = tracker(status = Addiction.Status.Ongoing)
        assertNull(emptyHistory.calculateRecentAverage(3))
    }

    // ---- Daily notes -------------------------------------------------------------------------

    @Test
    fun getDailyNotesListSupportsAllSortModesAndEmpty() {
        val empty = tracker(1000L to 0L)
        assertTrue(empty.getDailyNotesList(SortMode.NONE).isEmpty())
        assertTrue(empty.getDailyNotesList(SortMode.ASC).isEmpty())
        assertTrue(empty.getDailyNotesList(SortMode.DESC).isEmpty())

        val d1 = LocalDate(2026, 10, 15)
        val d2 = LocalDate(2025, 12, 31)
        val d3 = LocalDate(2026, 10, 1)
        val a = tracker(1000L to 0L)
        a.dailyNotes[d1] = "mid"
        a.dailyNotes[d2] = "old"
        a.dailyNotes[d3] = "early"

        assertEquals(
            listOf(d1 to "mid", d2 to "old", d3 to "early"),
            a.getDailyNotesList(SortMode.NONE)
        )
        assertEquals(
            listOf(d2 to "old", d3 to "early", d1 to "mid"),
            a.getDailyNotesList(SortMode.ASC)
        )
        assertEquals(
            listOf(d1 to "mid", d3 to "early", d2 to "old"),
            a.getDailyNotesList(SortMode.DESC)
        )
    }

    // ---- Milestones --------------------------------------------------------------------------

    @Test
    fun getMilestonesListSortsAndFiltersCompletedMilestones() {
        val empty = tracker(1000L to 0L, status = Addiction.Status.Stopped)
        assertTrue(empty.getMilestonesList(SortMode.ASC, hideComplete = false).isEmpty())
        assertTrue(empty.getMilestonesList(SortMode.DESC, hideComplete = true).isEmpty())

        // Stopped after exactly 24 hours: 12h and 24h are complete; 25h and 720h are incomplete.
        val start = 1_700_000_000_000L
        val a = tracker(start to start + 24 * hourMillis, status = Addiction.Status.Stopped)
        val m25h = 25 to DateTimeUnit.HOUR
        val m12h = 12 to DateTimeUnit.HOUR
        val m720h = 720 to DateTimeUnit.HOUR
        val m24h = 24 to DateTimeUnit.HOUR
        a.milestones.addAll(listOf(m25h, m12h, m720h, m24h))

        assertEquals(listOf(m25h, m12h, m720h, m24h), a.getMilestonesList(SortMode.NONE, hideComplete = false))
        assertEquals(listOf(m12h, m24h, m25h, m720h), a.getMilestonesList(SortMode.ASC, hideComplete = false))
        assertEquals(listOf(m720h, m25h, m24h, m12h), a.getMilestonesList(SortMode.DESC, hideComplete = false))

        // hideComplete uses `reference < goal`, so the exact boundary m24h is excluded as complete.
        assertEquals(listOf(m25h, m720h), a.getMilestonesList(SortMode.ASC, hideComplete = true))
    }

    @Test
    fun getMilestonesListSortsAcrossUnitCategories() {
        val a = tracker(1_700_000_000_000L to 0L)
        val mYear = 1 to DateTimeUnit.YEAR
        val mMonth = 1 to DateTimeUnit.MONTH
        val mWeek = 2 to DateTimeUnit.WEEK
        val mDay = 1 to DateTimeUnit.DAY
        val mHour = 12 to DateTimeUnit.HOUR
        a.milestones.addAll(listOf(mYear, mHour, mMonth, mDay, mWeek))

        assertEquals(
            listOf(mHour, mDay, mWeek, mMonth, mYear),
            a.getMilestonesList(SortMode.ASC, hideComplete = false)
        )
        assertEquals(
            listOf(mYear, mMonth, mWeek, mDay, mHour),
            a.getMilestonesList(SortMode.DESC, hideComplete = false)
        )
    }

    // POSSIBLE BUG: getMilestonesList multiplies `m.first * m.second.toMillis()` as a 64-bit Long,
    // which overflows for huge milestones like (Int.MAX_VALUE, DateTimeUnit.YEAR) and sorts them
    // before small milestones like (1, DateTimeUnit.DAY).
    @Ignore
    @Test
    fun getMilestonesListDoesNotOverflowOnHugeMilestones() {
        val a = tracker(1_700_000_000_000L to 0L)
        val mDay = 1 to DateTimeUnit.DAY
        val mHuge = Int.MAX_VALUE to DateTimeUnit.YEAR
        a.milestones.addAll(listOf(mHuge, mDay))

        assertEquals(listOf(mDay, mHuge), a.getMilestonesList(SortMode.ASC, hideComplete = false))
    }

    @Test
    fun milestoneGoalMillisAndProgressForStoppedAndFutureTrackers() {
        val start = 1_700_000_000_000L
        val stopped = tracker(start to start + 5 * hourMillis, status = Addiction.Status.Stopped)

        assertEquals(start + 10 * hourMillis, stopped.milestoneGoalMillis(10 to DateTimeUnit.HOUR))
        assertEquals(start, stopped.milestoneGoalMillis(0 to DateTimeUnit.HOUR))
        assertEquals(start - 2 * hourMillis, stopped.milestoneGoalMillis(-2 to DateTimeUnit.HOUR))
        assertEquals(Long.MAX_VALUE, stopped.milestoneGoalMillis(Int.MAX_VALUE to DateTimeUnit.YEAR))

        assertEquals(Pair(start + 10 * hourMillis, 50), stopped.calculateMilestoneProgressionPercentage(10 to DateTimeUnit.HOUR))
        assertEquals(Pair(start + 5 * hourMillis, 100), stopped.calculateMilestoneProgressionPercentage(5 to DateTimeUnit.HOUR))
        assertEquals(Pair(start + 2 * hourMillis, 100), stopped.calculateMilestoneProgressionPercentage(2 to DateTimeUnit.HOUR))
        assertEquals(Pair(start, 100), stopped.calculateMilestoneProgressionPercentage(0 to DateTimeUnit.HOUR))
        assertEquals(Pair(start - hourMillis, 100), stopped.calculateMilestoneProgressionPercentage(-1 to DateTimeUnit.HOUR))
        assertEquals(Pair(Long.MAX_VALUE, 0), stopped.calculateMilestoneProgressionPercentage(Int.MAX_VALUE to DateTimeUnit.YEAR))

        // Negative duration in corrupted stopped history is clamped to 0%.
        // The end lies a whole hour before the start, so the raw value is -10% and the clamp
        // really has to work (a few milliseconds would already round to 0 before clamping).
        val corrupted = tracker(start to start - hourMillis, status = Addiction.Status.Stopped)
        assertEquals(0, corrupted.calculateMilestoneProgressionPercentage(10 to DateTimeUnit.HOUR).second)

        // Future tracker always reports 0% even for a 0-unit milestone.
        val future = tracker(4_102_444_800_000L to 0L, status = Addiction.Status.Future)
        assertEquals(0, future.calculateMilestoneProgressionPercentage(10 to DateTimeUnit.HOUR).second)
        assertEquals(0, future.calculateMilestoneProgressionPercentage(0 to DateTimeUnit.HOUR).second)
    }

    // POSSIBLE BUG: When history.keys.last() is negative (pre-1970) and milestoneGoalMillis overflows
    // to Long.MAX_VALUE, `(goal - start)` overflows signed Long to negative, causing `total <= 0.0`
    // and returning 100% instead of 0%.
    @Ignore
    @Test
    fun overflowingMilestoneWithPreEpochStartReportsZeroPercent() {
        val a = tracker(-1000L to 0L, status = Addiction.Status.Stopped)
        val (_, percent) = a.calculateMilestoneProgressionPercentage(Int.MAX_VALUE to DateTimeUnit.YEAR)
        assertEquals(0, percent)
    }

    // ---- Status transitions and relapses -----------------------------------------------------

    @Test
    fun activateIfDueOnlyTransitionsFutureTrackersAtOrAfterStart() {
        val start = 1_700_000_000_000L
        val ongoing = tracker(start to 0L, status = Addiction.Status.Ongoing)
        assertFalse(ongoing.activateIfDue(start + 10_000L))
        assertEquals(Addiction.Status.Ongoing, ongoing.status)

        val stopped = tracker(start to start + 1000L, status = Addiction.Status.Stopped)
        assertFalse(stopped.activateIfDue(start + 10_000L))
        assertEquals(Addiction.Status.Stopped, stopped.status)

        val future = tracker(start to 0L, status = Addiction.Status.Future)
        assertFalse(future.activateIfDue(start - 1L))
        assertEquals(Addiction.Status.Future, future.status)
        assertTrue(future.activateIfDue(start))
        assertEquals(Addiction.Status.Ongoing, future.status)
        assertFalse(future.activateIfDue(start))
    }

    @Test
    fun stopAbstainingHandlesStoppedFutureAndOngoing() {
        val stopped = tracker(1000L to 5000L, status = Addiction.Status.Stopped)
        stopped.stopAbstaining()
        assertEquals(Addiction.Status.Stopped, stopped.status)
        assertEquals(mapOf(1000L to 5000L), stopped.history)

        // Future tracker with a prior finished attempt drops only the future attempt (no clock needed).
        val futureWithHistory = tracker(
            1000L to 5000L,
            4_102_444_800_000L to 0L,
            status = Addiction.Status.Future
        )
        futureWithHistory.stopAbstaining()
        assertEquals(Addiction.Status.Stopped, futureWithHistory.status)
        assertEquals(mapOf(1000L to 5000L), futureWithHistory.history)

        // Future tracker with only the future attempt gets a zero-length finished attempt.
        val futureOnly = tracker(4_102_444_800_000L to 0L, status = Addiction.Status.Future)
        futureOnly.stopAbstaining()
        assertEquals(Addiction.Status.Stopped, futureOnly.status)
        assertEquals(1, futureOnly.history.size)
        val entry = futureOnly.history.entries.single()
        assertEquals(entry.key, entry.value)

        // Ongoing tracker: the running attempt is closed with "now". The app reads the real
        // clock here, so the test only checks that the end lies between two clock readings
        // taken before and after the call.
        val ongoing = tracker(1000L to 5000L, 10_000L to 0L)
        val before = Clock.System.now().toEpochMilliseconds()
        ongoing.stopAbstaining()
        val after = Clock.System.now().toEpochMilliseconds()
        assertEquals(Addiction.Status.Stopped, ongoing.status)
        assertEquals(listOf(1000L, 10_000L), ongoing.history.keys.toList())
        assertEquals(5000L, ongoing.history[1000L])
        assertTrue(ongoing.history.getValue(10_000L) in before..after)
    }

    @Test
    fun relapseFromStoppedAndFutureStartsOngoingWithoutRecordingCost() {
        val stopped = tracker(946_684_800_000L to 946_771_200_000L, status = Addiction.Status.Stopped)
        stopped.relapse(RelapseCost(0L, money = 25.0, minutes = 60L))
        assertEquals(Addiction.Status.Ongoing, stopped.status)
        assertEquals(2, stopped.history.size)
        assertEquals(0L, stopped.history.values.last())
        assertTrue(stopped.relapseCosts.isEmpty())

        val future = tracker(4_102_444_800_000L to 0L, status = Addiction.Status.Future)
        future.relapse(RelapseCost(0L, money = 10.0, minutes = 15L))
        assertEquals(Addiction.Status.Ongoing, future.status)
        assertEquals(1, future.history.size)
        assertEquals(0L, future.history.values.single())
        assertTrue(future.relapseCosts.isEmpty())
    }

    @Test
    fun relapseDoesNotStoreZeroOrNegativeCosts() {
        val ongoing = tracker(946_684_800_000L to 0L, status = Addiction.Status.Ongoing)
        ongoing.relapse(RelapseCost(0L, money = 0.0, minutes = 0L))
        assertTrue(ongoing.relapseCosts.isEmpty())

        val ongoingNeg = tracker(946_684_800_000L to 0L, status = Addiction.Status.Ongoing)
        ongoingNeg.relapse(RelapseCost(0L, money = -5.0, minutes = -10L))
        assertTrue(ongoingNeg.relapseCosts.isEmpty())
    }

    // POSSIBLE BUG: Addiction.history is a LinkedHashMap keyed by start epoch milliseconds, and
    // relapse() reads Clock.System.now().toEpochMilliseconds() directly. Two relapses occurring
    // within the same millisecond overwrite the same map key instead of preserving both attempts.
    @Ignore
    @Test
    fun consecutiveRelapsesInSameMillisecondKeepAllAttempts() {
        val a = Addiction.newInstance("x", 946_684_800_000L, Addiction.Priority.LOW)
        a.relapse()
        a.relapse()
        assertEquals(3, a.history.size)
    }

    @Test
    fun newInstanceSetsInitialFieldsAndStatus() {
        val past = Addiction.newInstance("Past", 946_684_800_000L, Addiction.Priority.HIGH)
        assertEquals("Past", past.name)
        assertEquals(Addiction.Status.Ongoing, past.status)
        assertEquals(Addiction.Priority.HIGH, past.priority)
        assertEquals(mapOf(946_684_800_000L to 0L), past.history)
        assertEquals(LocalTime(0, 0), past.timeSaving)
        assertTrue(past.dailyNotes.isEmpty())
        assertTrue(past.savings.isEmpty())
        assertTrue(past.milestones.isEmpty())
        assertTrue(past.savingsMeta.isEmpty())
        assertTrue(past.relapseCosts.isEmpty())
        assertEquals(DisplaySettings(), past.display)

        val future = Addiction.newInstance("Future", 4_102_444_800_000L, Addiction.Priority.LOW)
        assertEquals(Addiction.Status.Future, future.status)
    }
}
