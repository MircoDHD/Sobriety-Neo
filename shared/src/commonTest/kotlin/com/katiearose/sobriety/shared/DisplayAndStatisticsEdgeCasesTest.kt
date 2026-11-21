package com.katiearose.sobriety.shared

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Edge-case tests for DisplaySettings.kt (`DisplaySettings`, `CardButtons`, `unitValues`,
 * `visibleUnits`, `nextMilestone`) and Statistics.kt (`YearMonth`, `statistics`,
 * `relapsesPerMonth`, `compactDurationUnits`).
 *
 * Covers empty trackers, boundary timestamps, leap days, DST vs. UTC differences, and
 * multi-year durations with explicit instants and time zones.
 */
class DisplayAndStatisticsEdgeCasesTest {

    private val utc = TimeZone.UTC
    private val berlin = TimeZone.of("Europe/Berlin")
    private val newYork = TimeZone.of("America/New_York")
    private val dayMillis = 24L * 60 * 60 * 1000

    // ---- DisplaySettings & CardButtons -------------------------------------------------------

    @Test
    fun displaySettingsShowsEverythingAndCardButtonsOrder() {
        assertTrue(DisplaySettings(maxUnits = 0, smallestUnit = TimeUnitLevel.SECONDS).showsEverything)
        assertTrue(DisplaySettings(maxUnits = -1, smallestUnit = TimeUnitLevel.SECONDS).showsEverything)
        assertFalse(DisplaySettings(maxUnits = 1, smallestUnit = TimeUnitLevel.SECONDS).showsEverything)
        assertFalse(DisplaySettings(maxUnits = 0, smallestUnit = TimeUnitLevel.MINUTES).showsEverything)

        assertEquals(
            listOf(
                CardButtons.TIMELINE,
                CardButtons.NOTES,
                CardButtons.SAVINGS,
                CardButtons.MILESTONES,
                CardButtons.STOP,
                CardButtons.DELETE
            ),
            CardButtons.ALL
        )
    }

    @Test
    fun unitValuesAndVisibleUnitsBoundaries() {
        val zero = ElapsedTime.between(1000L, 1000L, utc)
        assertEquals(
            listOf(
                TimeUnitLevel.YEARS to 0,
                TimeUnitLevel.MONTHS to 0,
                TimeUnitLevel.WEEKS to 0,
                TimeUnitLevel.DAYS to 0,
                TimeUnitLevel.HOURS to 0,
                TimeUnitLevel.MINUTES to 0,
                TimeUnitLevel.SECONDS to 0
            ),
            zero.unitValues()
        )
        assertTrue(zero.visibleUnits(DisplaySettings()).isEmpty())

        // 1 year 0 months 0 weeks 2 days 3 hours 4 minutes 5 seconds
        val elapsed = ElapsedTime(1, 0, 0, 2, 3, 4, 5, 367L, 2, 31)
        assertEquals(
            listOf(TimeUnitLevel.YEARS to 1),
            elapsed.visibleUnits(DisplaySettings(smallestUnit = TimeUnitLevel.YEARS))
        )
        assertEquals(
            listOf(
                TimeUnitLevel.YEARS to 1,
                TimeUnitLevel.DAYS to 2,
                TimeUnitLevel.HOURS to 3,
                TimeUnitLevel.MINUTES to 4,
                TimeUnitLevel.SECONDS to 5
            ),
            elapsed.visibleUnits(DisplaySettings(maxUnits = -5, smallestUnit = TimeUnitLevel.SECONDS))
        )
        assertEquals(
            elapsed.visibleUnits(DisplaySettings()),
            elapsed.visibleUnits(DisplaySettings(maxUnits = 99))
        )

        // Boundary where largest non-zero unit equals smallestUnit.
        val twoDaysFiveHours = ElapsedTime(0, 0, 0, 2, 5, 0, 0, 2L, 2, 30)
        assertEquals(
            listOf(TimeUnitLevel.DAYS to 2),
            twoDaysFiveHours.visibleUnits(DisplaySettings(smallestUnit = TimeUnitLevel.DAYS))
        )
    }

    @Test
    fun nextMilestoneHandlesEmptyBoundaryOverflowAndUnsorted() {
        val start = 1_700_000_000_000L
        val a = tracker(start to 0L)
        assertNull(a.nextMilestone(start))

        val m1h = 1 to DateTimeUnit.HOUR
        val m5h = 5 to DateTimeUnit.HOUR
        val m10h = 10 to DateTimeUnit.HOUR
        val mHuge = Int.MAX_VALUE to DateTimeUnit.YEAR
        a.milestones.addAll(listOf(mHuge, m10h, m1h, m5h))

        // At exact 1h goal, m1h is considered reached (`goal > nowMillis`), so m5h is next.
        val oneHourLater = start + 1 * 3_600_000L
        val nextAt1h = a.nextMilestone(oneHourLater)!!
        assertEquals(m5h, nextAt1h.first)
        assertEquals(start + 5 * 3_600_000L, nextAt1h.second)

        // Past all normal milestones, the overflowing Long.MAX_VALUE milestone is filtered out -> null.
        assertNull(a.nextMilestone(start + 10 * 3_600_000L))
    }

    // ---- YearMonth ---------------------------------------------------------------------------

    @Test
    fun yearMonthCompareToAndPreviousAcrossYearBoundary() {
        val jan2026 = YearMonth(2026, 1)
        val dec2025 = YearMonth(2025, 12)
        val feb2026 = YearMonth(2026, 2)

        assertEquals(dec2025, jan2026.previous())
        assertEquals(YearMonth(2025, 11), dec2025.previous())
        assertTrue(dec2025 < jan2026)
        assertTrue(jan2026 < feb2026)
        assertEquals(0, jan2026.compareTo(YearMonth(2026, 1)))
    }

    // ---- Addiction.statistics ----------------------------------------------------------------

    @Test
    fun statisticsHandlesEmptyStoppedAndFutureTrackers() {
        val empty = tracker(status = Addiction.Status.Stopped)
        val emptyStats = empty.statistics(10_000L)
        assertTrue(emptyStats.attemptDurations.isEmpty())
        assertEquals(0L, emptyStats.currentStreak)
        assertEquals(0L, emptyStats.longestStreak)
        assertEquals(0L, emptyStats.averageFinished)
        assertEquals(0, emptyStats.relapseCount)
        assertEquals(0, emptyStats.relapsesLast30Days)
        assertEquals(0L, emptyStats.totalSober)
        assertTrue(emptyStats.relapseTimes.isEmpty())

        // Stopped tracker: currentStreak must be 0 even with finished attempts.
        val stopped = tracker(0L to 5 * dayMillis, 5 * dayMillis to 15 * dayMillis, status = Addiction.Status.Stopped)
        val stoppedStats = stopped.statistics(100 * dayMillis)
        assertEquals(0L, stoppedStats.currentStreak)
        assertEquals(10 * dayMillis, stoppedStats.longestStreak)
        assertEquals((5 + 10) * dayMillis / 2, stoppedStats.averageFinished)
        assertEquals(15 * dayMillis, stoppedStats.totalSober)
        assertEquals(1, stoppedStats.relapseCount)

        // Future tracker with only the planned attempt: duration 0, nothing counted.
        val now = at(utc, 2026, 10, 10)
        val future = tracker(now + dayMillis to 0L, status = Addiction.Status.Future)
        val futureStats = future.statistics(now)
        assertEquals(listOf(0L), futureStats.attemptDurations)
        assertEquals(0L, futureStats.currentStreak)
        assertEquals(0, futureStats.relapseCount)
        assertTrue(futureStats.relapseTimes.isEmpty())

        // Future tracker WITH earlier attempts: the start of the planned attempt lies after
        // `now`, so it must not be counted as a relapse; the earlier relapse still is.
        val futureWithPast = tracker(
            now - 10 * dayMillis to now - 5 * dayMillis,
            now - 5 * dayMillis to now - 2 * dayMillis,
            now + dayMillis to 0L,
            status = Addiction.Status.Future
        )
        val fwpStats = futureWithPast.statistics(now)
        assertEquals(listOf(now - 5 * dayMillis), fwpStats.relapseTimes)
        assertEquals(1, fwpStats.relapseCount)
        assertEquals(0L, fwpStats.currentStreak)

        // Ongoing tracker queried before its start clamps duration to 0.
        val earlyCheck = tracker(now + 1000L to 0L, status = Addiction.Status.Ongoing).statistics(now)
        assertEquals(0L, earlyCheck.currentStreak)
        assertEquals(0L, earlyCheck.totalSober)
    }

    @Test
    fun statisticsThirtyDayCutoffSameInstantAndMultiYearStreaks() {
        val now = at(utc, 2026, 10, 31, 12, 0)
        val exactly30DaysAgo = now - 30 * dayMillis
        val justInside30Days = exactly30DaysAgo + 1L

        val a = tracker(
            now - 2000 * dayMillis to exactly30DaysAgo, // 2000 - 30 = 1970 days (multi-year)
            exactly30DaysAgo to justInside30Days,       // 1ms attempt (relapse at boundary, NOT in last 30d)
            justInside30Days to now,                    // 30d - 1ms (relapse inside last 30d)
            now to 0L                                   // relapse at exact `now` (0ms current streak)
        )
        val st = a.statistics(now)
        assertEquals(4, st.attemptDurations.size)
        assertEquals(0L, st.currentStreak)
        assertEquals(1970 * dayMillis, st.longestStreak)
        assertEquals(3, st.relapseCount)
        assertEquals(listOf(exactly30DaysAgo, justInside30Days, now), st.relapseTimes)
        // Strictly greater than `now - 30 days`: excludes `exactly30DaysAgo`, includes the other 2.
        assertEquals(2, st.relapsesLast30Days)
        assertEquals(2000 * dayMillis, st.totalSober)
    }

    // ---- relapsesPerMonth --------------------------------------------------------------------

    @Test
    fun relapsesPerMonthHandlesEmptyZeroMonthsYearWrapAndTimeZoneBoundaries() {
        val now = at(utc, 2026, 1, 15, 12, 0)
        assertTrue(relapsesPerMonth(emptyList(), now, 0, utc).isEmpty())
        assertEquals(
            listOf(YearMonth(2025, 11) to 0, YearMonth(2025, 12) to 0, YearMonth(2026, 1) to 0),
            relapsesPerMonth(emptyList(), now, 3, utc)
        )

        // Relapse at 2026-01-01T01:00Z: Jan 2026 in UTC, Dec 2025 in America/New_York.
        val boundaryRelapse = at(utc, 2026, 1, 1, 1, 0)
        val oldRelapse = at(utc, 2025, 9, 15, 12, 0) // outside 3-month window
        val futureRelapse = at(utc, 2026, 2, 1, 0, 0) // after `now`

        val a1 = tracker(
            at(utc, 2025, 8, 1) to oldRelapse,
            oldRelapse to boundaryRelapse,
            boundaryRelapse to futureRelapse,
            futureRelapse to 0L
        )
        val a2 = tracker(
            at(utc, 2025, 11, 1) to at(utc, 2025, 12, 20),
            at(utc, 2025, 12, 20) to 0L
        )

        assertEquals(
            listOf(YearMonth(2025, 11) to 0, YearMonth(2025, 12) to 1, YearMonth(2026, 1) to 1),
            relapsesPerMonth(listOf(a1, a2), now, 3, utc)
        )
        assertEquals(
            listOf(YearMonth(2025, 11) to 0, YearMonth(2025, 12) to 2, YearMonth(2026, 1) to 0),
            relapsesPerMonth(listOf(a1, a2), now, 3, newYork)
        )
        assertEquals(
            listOf(YearMonth(2026, 1) to 1),
            relapsesPerMonth(listOf(a1, a2), now, 1, utc)
        )
    }

    // ---- compactDurationUnits ----------------------------------------------------------------

    @Test
    fun compactDurationUnitsCoversMinuteBoundaryLeapDayDstAndYears() {
        val now = at(utc, 2024, 3, 1, 12, 0)
        assertTrue(compactDurationUnits(59_999L, now, utc).isEmpty())
        assertEquals(listOf(TimeUnitLevel.MINUTES to 1), compactDurationUnits(60_000L, now, utc))

        // 29 days ending on 2024-03-01 starts on 2024-02-01 (leap Feb) -> exactly 1 month.
        assertEquals(
            listOf(TimeUnitLevel.MONTHS to 1),
            compactDurationUnits(29 * dayMillis, now, utc)
        )

        // Spring DST in Berlin: 23 real hours ending 2026-03-29 22:00 is 1 day in Berlin, 23h in UTC.
        val dstEnd = at(berlin, 2026, 3, 29, 22, 0)
        val twentyThreeHours = 23L * 3_600_000L
        assertEquals(
            listOf(TimeUnitLevel.DAYS to 1),
            compactDurationUnits(twentyThreeHours, dstEnd, berlin)
        )
        assertEquals(
            listOf(TimeUnitLevel.HOURS to 23),
            compactDurationUnits(twentyThreeHours, dstEnd, utc)
        )

        // Multi-year duration shows at most 2 largest non-zero units.
        val multiYear = at(utc, 2026, 5, 20, 12, 0) - at(utc, 2021, 1, 10, 12, 0)
        assertEquals(
            listOf(TimeUnitLevel.YEARS to 5, TimeUnitLevel.MONTHS to 4),
            compactDurationUnits(multiYear, at(utc, 2026, 5, 20, 12, 0), utc)
        )
    }
}
