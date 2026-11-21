package com.katiearose.sobriety.shared

import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Edge-case tests for [ElapsedTime.between]: month ends, leap days (Feb 29), DST-free UTC vs.
 * non-UTC time zones (including spring-forward and fall-back DST transitions), very long
 * multi-year streaks, and exact sub-second / minute boundaries.
 *
 * All instants and time zones are passed explicitly so results are completely deterministic.
 */
class ElapsedTimeEdgeCasesTest {

    private val utc = TimeZone.UTC
    private val berlin = TimeZone.of("Europe/Berlin")
    private val newYork = TimeZone.of("America/New_York")
    private val tokyo = TimeZone.of("Asia/Tokyo")

    // ---- Month ends --------------------------------------------------------------------------

    @Test
    fun monthEndsClampShorterMonthsWithoutSkippingOrOverflowing() {
        // Jan 31 -> Feb 28 (non-leap year): dayOfMonth 28 < 31, so periodUntil reports 0 months
        // and 28 days (4 weeks), with daysIntoCycle == daysInCycle == 28.
        val janToFeb = ElapsedTime.between(at(utc, 2026, 1, 31, 12), at(utc, 2026, 2, 28, 12), utc)
        assertEquals(0, janToFeb.months)
        assertEquals(4, janToFeb.weeks)
        assertEquals(0, janToFeb.days)
        assertEquals(28L, janToFeb.totalDays)
        assertEquals(28, janToFeb.daysIntoCycle)
        assertEquals(28, janToFeb.daysInCycle)

        // Jan 31 -> Mar 1 (non-leap year): Feb 28 + 1 day = 1 month 1 day, 29 total days.
        val janToMar1 = ElapsedTime.between(at(utc, 2026, 1, 31, 12), at(utc, 2026, 3, 1, 12), utc)
        assertEquals(1, janToMar1.months)
        assertEquals(0, janToMar1.weeks)
        assertEquals(1, janToMar1.days)
        assertEquals(29L, janToMar1.totalDays)
        assertEquals(1, janToMar1.daysIntoCycle)
        assertEquals(31, janToMar1.daysInCycle)

        // Jan 31 -> Mar 31: 2 full calendar months.
        val janToMar31 = ElapsedTime.between(at(utc, 2026, 1, 31, 12), at(utc, 2026, 3, 31, 12), utc)
        assertEquals(2, janToMar31.months)
        assertEquals(0, janToMar31.days)
        assertEquals(59L, janToMar31.totalDays)

        // Mar 31 -> Apr 30 (30-day month): 30 days, daysIntoCycle == daysInCycle == 30.
        val marToApr30 = ElapsedTime.between(at(utc, 2026, 3, 31, 12), at(utc, 2026, 4, 30, 12), utc)
        assertEquals(0, marToApr30.months)
        assertEquals(4, marToApr30.weeks)
        assertEquals(2, marToApr30.days)
        assertEquals(30L, marToApr30.totalDays)
        assertEquals(30, marToApr30.daysIntoCycle)
        assertEquals(30, marToApr30.daysInCycle)

        // Mar 31 -> May 1: Apr 30 + 1 day = 1 month 1 day; Mar 31 -> May 31: 2 full months.
        val marToMay1 = ElapsedTime.between(at(utc, 2026, 3, 31, 12), at(utc, 2026, 5, 1, 12), utc)
        assertEquals(1, marToMay1.months)
        assertEquals(0, marToMay1.weeks)
        assertEquals(1, marToMay1.days)
        assertEquals(31L, marToMay1.totalDays)
        assertEquals(1, marToMay1.daysIntoCycle)
        assertEquals(31, marToMay1.daysInCycle)

        val marToMay31 = ElapsedTime.between(at(utc, 2026, 3, 31, 12), at(utc, 2026, 5, 31, 12), utc)
        assertEquals(2, marToMay31.months)
        assertEquals(0, marToMay31.days)
    }

    // ---- Leap days (Feb 29) ------------------------------------------------------------------

    @Test
    fun leapDayStartAndEndDatesAreHandledCalenderCorrectly() {
        // Jan 31 -> Feb 29 in leap year 2024: 29 days (4w 1d), daysIntoCycle == daysInCycle == 29.
        val janToLeapFeb = ElapsedTime.between(at(utc, 2024, 1, 31, 12), at(utc, 2024, 2, 29, 12), utc)
        assertEquals(0, janToLeapFeb.months)
        assertEquals(4, janToLeapFeb.weeks)
        assertEquals(1, janToLeapFeb.days)
        assertEquals(29L, janToLeapFeb.totalDays)
        assertEquals(29, janToLeapFeb.daysIntoCycle)
        assertEquals(29, janToLeapFeb.daysInCycle)

        // Feb 1 -> Feb 29 in 2024: 4 weeks, cycle length 29.
        val feb1To29 = ElapsedTime.between(at(utc, 2024, 2, 1, 12), at(utc, 2024, 2, 29, 12), utc)
        assertEquals(0, feb1To29.months)
        assertEquals(4, feb1To29.weeks)
        assertEquals(0, feb1To29.days)
        assertEquals(28, feb1To29.daysIntoCycle)
        assertEquals(29, feb1To29.daysInCycle)

        // Feb 15 -> Mar 1 in leap 2024 (15 days, cycle 29) vs non-leap 2025 (14 days, cycle 28).
        val leapMidFeb = ElapsedTime.between(at(utc, 2024, 2, 15, 12), at(utc, 2024, 3, 1, 12), utc)
        assertEquals(2, leapMidFeb.weeks)
        assertEquals(1, leapMidFeb.days)
        assertEquals(29, leapMidFeb.daysInCycle)

        val nonLeapMidFeb = ElapsedTime.between(at(utc, 2025, 2, 15, 12), at(utc, 2025, 3, 1, 12), utc)
        assertEquals(2, nonLeapMidFeb.weeks)
        assertEquals(0, nonLeapMidFeb.days)
        assertEquals(28, nonLeapMidFeb.daysInCycle)

        // Feb 29 2024 -> Mar 29 2024: 1 month, 29 total days.
        val feb29ToMar29 = ElapsedTime.between(at(utc, 2024, 2, 29, 12), at(utc, 2024, 3, 29, 12), utc)
        assertEquals(1, feb29ToMar29.months)
        assertEquals(0, feb29ToMar29.days)
        assertEquals(29L, feb29ToMar29.totalDays)

        // Feb 29 2024 -> Feb 28 2025: 11 months + 30 days (4w 2d), Mar 1 2025: 1y 1d, Feb 29 2028: 4y.
        val almostOneYear = ElapsedTime.between(at(utc, 2024, 2, 29, 12), at(utc, 2025, 2, 28, 12), utc)
        assertEquals(0, almostOneYear.years)
        assertEquals(11, almostOneYear.months)
        assertEquals(4, almostOneYear.weeks)
        assertEquals(2, almostOneYear.days)
        assertEquals(365L, almostOneYear.totalDays)
        assertEquals(30, almostOneYear.daysIntoCycle)
        assertEquals(30, almostOneYear.daysInCycle)

        val oneYearOneDay = ElapsedTime.between(at(utc, 2024, 2, 29, 12), at(utc, 2025, 3, 1, 12), utc)
        assertEquals(1, oneYearOneDay.years)
        assertEquals(0, oneYearOneDay.months)
        assertEquals(1, oneYearOneDay.days)
        assertEquals(1, oneYearOneDay.daysIntoCycle)
        assertEquals(29, oneYearOneDay.daysInCycle)
        assertEquals(366L, oneYearOneDay.totalDays)

        val fourYears = ElapsedTime.between(at(utc, 2024, 2, 29, 12), at(utc, 2028, 2, 29, 12), utc)
        assertEquals(4, fourYears.years)
        assertEquals(0, fourYears.months)
        assertEquals(0, fourYears.days)
        assertEquals(1461L, fourYears.totalDays)
    }

    // ---- DST-free UTC vs. non-UTC time zones -------------------------------------------------

    @Test
    fun springForwardDstDiffersBetweenBerlinAndUtc() {
        // 2026-03-29 in Europe/Berlin skips 02:00..03:00 (23 real hours between 22:00 and 22:00).
        val start = at(berlin, 2026, 3, 28, 22, 0)
        val end = at(berlin, 2026, 3, 29, 22, 0)

        val berlinResult = ElapsedTime.between(start, end, berlin)
        assertEquals(1, berlinResult.days)
        assertEquals(0, berlinResult.hours)
        assertEquals(0L, berlinResult.totalDays) // 23 real hours < 24h

        val utcResult = ElapsedTime.between(start, end, utc)
        assertEquals(0, utcResult.days)
        assertEquals(23, utcResult.hours)
        assertEquals(0L, utcResult.totalDays)
    }

    @Test
    fun fallBackDstDiffersBetweenBerlinAndUtc() {
        // 2026-10-25 in Europe/Berlin repeats 02:00..03:00 (25 real hours between 22:00 and 22:00).
        val start = at(berlin, 2026, 10, 24, 22, 0)
        val end = at(berlin, 2026, 10, 25, 22, 0)

        val berlinResult = ElapsedTime.between(start, end, berlin)
        assertEquals(1, berlinResult.days)
        assertEquals(0, berlinResult.hours)
        assertEquals(1L, berlinResult.totalDays)

        val utcResult = ElapsedTime.between(start, end, utc)
        assertEquals(1, utcResult.days)
        assertEquals(1, utcResult.hours)
        assertEquals(1L, utcResult.totalDays)
    }

    @Test
    fun monthBoundaryDiffersBetweenUtcAndNonUtcZones() {
        // 2026-03-01T01:00Z -> 2026-03-29T01:00Z is:
        // - UTC: Mar 1 01:00 -> Mar 29 01:00 = 0 months, 4 weeks, 0 days
        // - America/New_York: Feb 28 20:00 (EST) -> Mar 28 21:00 (EDT) = 1 month, 0 days, 1 hour
        val start = at(utc, 2026, 3, 1, 1, 0)
        val end = at(utc, 2026, 3, 29, 1, 0)

        val utcRes = ElapsedTime.between(start, end, utc)
        assertEquals(0, utcRes.months)
        assertEquals(4, utcRes.weeks)
        assertEquals(0, utcRes.days)
        assertEquals(0, utcRes.hours)
        assertEquals(31, utcRes.daysInCycle)

        val nyRes = ElapsedTime.between(start, end, newYork)
        assertEquals(1, nyRes.months)
        assertEquals(0, nyRes.weeks)
        assertEquals(0, nyRes.days)
        assertEquals(1, nyRes.hours)
        assertEquals(31, nyRes.daysInCycle)

        // Fixed-offset non-DST zone (Asia/Tokyo, UTC+9):
        // 2026-01-31T20:00Z -> 2026-02-28T20:00Z is Jan 31..Feb 28 in UTC (0 months 4 weeks),
        // but Feb 1..Mar 1 in Tokyo (1 month 0 days).
        val s2 = at(utc, 2026, 1, 31, 20, 0)
        val e2 = at(utc, 2026, 2, 28, 20, 0)
        val utc2 = ElapsedTime.between(s2, e2, utc)
        val tokyo2 = ElapsedTime.between(s2, e2, tokyo)
        assertEquals(0, utc2.months)
        assertEquals(4, utc2.weeks)
        assertEquals(28, utc2.daysInCycle)   // Jan 31 -> Feb 28
        assertEquals(1, tokyo2.months)
        assertEquals(0, tokyo2.weeks)
        assertEquals(31, tokyo2.daysInCycle) // Mar 1 -> Apr 1
        assertEquals(28L, utc2.totalDays)
        assertEquals(28L, tokyo2.totalDays)
    }

    // ---- Very long streaks (years) -----------------------------------------------------------

    @Test
    fun veryLongMultiYearAndDecadeStreaks() {
        // 10 years spanning 2016, 2020, 2024 leap years = 3653 days.
        val tenYears = ElapsedTime.between(at(utc, 2016, 1, 1, 0), at(utc, 2026, 1, 1, 0), utc)
        assertEquals(10, tenYears.years)
        assertEquals(0, tenYears.months)
        assertEquals(0, tenYears.weeks)
        assertEquals(0, tenYears.days)
        assertEquals(3653L, tenYears.totalDays)

        // 50 years from leap day 1976-02-29 to 2026-05-19 plus all smaller units.
        val fiftyYears = ElapsedTime.between(
            at(utc, 1976, 2, 29, 10, 20, 30),
            at(utc, 2026, 5, 19, 14, 25, 36),
            utc
        )
        assertEquals(50, fiftyYears.years)
        assertEquals(2, fiftyYears.months)
        assertEquals(2, fiftyYears.weeks) // Apr 29 -> May 19 = 20 days = 2w 6d
        assertEquals(6, fiftyYears.days)
        assertEquals(4, fiftyYears.hours)
        assertEquals(5, fiftyYears.minutes)
        assertEquals(6, fiftyYears.seconds)
        // Exact values: 18,342 calendar days in total; the current month cycle runs from
        // Apr 29 to May 29 (30 days) and 20 of them have passed.
        assertEquals(18_342L, fiftyYears.totalDays)
        assertEquals(20, fiftyYears.daysIntoCycle)
        assertEquals(30, fiftyYears.daysInCycle)
    }

    // ---- Sub-second and unit rollovers -------------------------------------------------------

    @Test
    fun subSecondAndUnitRolloverBoundaries() {
        val start = at(utc, 2024, 2, 10, 12, 0, 0)

        val subSecond = ElapsedTime.between(start, start + 999L, utc)
        assertEquals(0, subSecond.seconds)
        assertEquals(0L, subSecond.totalDays)
        assertEquals(29, subSecond.daysInCycle) // Feb 2024 is leap month

        val oneSecond = ElapsedTime.between(start, start + 1000L, utc)
        assertEquals(1, oneSecond.seconds)

        val fiftyNineSeconds = ElapsedTime.between(start, start + 59_999L, utc)
        assertEquals(0, fiftyNineSeconds.minutes)
        assertEquals(59, fiftyNineSeconds.seconds)

        val oneMinute = ElapsedTime.between(start, start + 60_000L, utc)
        assertEquals(1, oneMinute.minutes)
        assertEquals(0, oneMinute.seconds)

        val minLong = ElapsedTime.between(start, Long.MIN_VALUE, utc)
        assertEquals(0, minLong.seconds)
        assertEquals(30, minLong.daysInCycle)
    }
}
