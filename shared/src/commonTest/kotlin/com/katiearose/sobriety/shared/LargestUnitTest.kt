package com.katiearose.sobriety.shared

import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Tests for "show the streak in different ways": [unitValuesUpTo] with every largest unit and its
 * combination with [visibleUnits] / [DisplaySettings.effectiveSmallestUnit]. Explicit instants and
 * time zones only, so the results are the same on every machine.
 */
class LargestUnitTest {

    private val utc = TimeZone.UTC
    private val berlin = TimeZone.of("Europe/Berlin")

    @Test
    fun yearsIsTheNormalCalendarCounter() {
        val start = at(utc, 2025, 1, 10, 8)
        val end = at(utc, 2026, 3, 25, 11, 30, 15)
        assertEquals(
            ElapsedTime.between(start, end, utc).unitValues(),
            unitValuesUpTo(start, end, TimeUnitLevel.YEARS, utc)
        )
    }

    @Test
    fun monthsFoldTheYearsIntoMonths() {
        val v = unitValuesUpTo(at(utc, 2024, 1, 1), at(utc, 2025, 3, 15), TimeUnitLevel.MONTHS, utc)
        assertEquals(TimeUnitLevel.MONTHS to 14, v.first())
        assertEquals(TimeUnitLevel.WEEKS to 2, v[1])
        assertEquals(TimeUnitLevel.DAYS to 0, v[2])
    }

    @Test
    fun daysCountCalendarDaysWithClockRest() {
        // 45 days and 3 hours 20 minutes 5 seconds.
        val start = at(utc, 2026, 1, 1, 6)
        val end = at(utc, 2026, 2, 15, 9, 20, 5)
        assertEquals(
            listOf(
                TimeUnitLevel.DAYS to 45, TimeUnitLevel.HOURS to 3,
                TimeUnitLevel.MINUTES to 20, TimeUnitLevel.SECONDS to 5
            ),
            unitValuesUpTo(start, end, TimeUnitLevel.DAYS, utc)
        )
        // With the smallest unit "days" only "45 days" is left.
        val settings = DisplaySettings(largestUnit = TimeUnitLevel.DAYS, smallestUnit = TimeUnitLevel.DAYS)
        assertEquals(listOf(TimeUnitLevel.DAYS to 45), unitValuesUpTo(start, end, TimeUnitLevel.DAYS, utc).visibleUnits(settings))
    }

    @Test
    fun weeksSplitTheCalendarDays() {
        val v = unitValuesUpTo(at(utc, 2026, 1, 1), at(utc, 2026, 2, 15), TimeUnitLevel.WEEKS, utc)
        assertEquals(TimeUnitLevel.WEEKS to 6, v[0])
        assertEquals(TimeUnitLevel.DAYS to 3, v[1])
    }

    @Test
    fun aDayAcrossTheDaylightSavingChangeIsStillOneDay() {
        // Berlin switched to summer time on 2026-03-29: that day has only 23 hours.
        val start = at(berlin, 2026, 3, 28, 22)
        val end = at(berlin, 2026, 3, 29, 22)
        val v = unitValuesUpTo(start, end, TimeUnitLevel.DAYS, berlin)
        assertEquals(TimeUnitLevel.DAYS to 1, v[0])
        assertTrue(v.drop(1).all { it.second == 0 })
        // In real hours it is only 23.
        assertEquals(TimeUnitLevel.HOURS to 23, unitValuesUpTo(start, end, TimeUnitLevel.HOURS, berlin)[0])
    }

    @Test
    fun theDayTheClocksGoBackNeverShows24Hours() {
        // 2026-10-25 has 25 hours in Berlin.
        val start = at(berlin, 2026, 10, 24, 12)
        val end = at(berlin, 2026, 10, 25, 12) + 60 * 60 * 1000L // one real hour later than "1 day"
        val v = unitValuesUpTo(start, end, TimeUnitLevel.DAYS, berlin)
        assertTrue(v.first { it.first == TimeUnitLevel.HOURS }.second < 24)
    }

    @Test
    fun hoursMinutesAndSecondsAreRealElapsedTime() {
        val start = at(utc, 2026, 1, 1)
        val end = start + (1083L * 3600 + 7 * 60 + 9) * 1000
        assertEquals(
            listOf(TimeUnitLevel.HOURS to 1083, TimeUnitLevel.MINUTES to 7, TimeUnitLevel.SECONDS to 9),
            unitValuesUpTo(start, end, TimeUnitLevel.HOURS, utc)
        )
        assertEquals(
            listOf(TimeUnitLevel.MINUTES to 1083 * 60 + 7, TimeUnitLevel.SECONDS to 9),
            unitValuesUpTo(start, end, TimeUnitLevel.MINUTES, utc)
        )
    }

    @Test
    fun nothingElapsedGivesZerosNotNegativeValues() {
        val t = at(utc, 2026, 5, 1)
        for (level in TimeUnitLevel.values()) {
            assertTrue(unitValuesUpTo(t, t - 1000, level, utc).all { it.second == 0 })
        }
    }

    @Test
    fun contradictingSmallestUnitFallsBackToTheLargest() {
        // Largest "days" with smallest "months" still shows the days.
        val settings = DisplaySettings(largestUnit = TimeUnitLevel.DAYS, smallestUnit = TimeUnitLevel.MONTHS)
        assertEquals(TimeUnitLevel.DAYS, settings.effectiveSmallestUnit)
        val v = unitValuesUpTo(at(utc, 2026, 1, 1), at(utc, 2026, 2, 15, 5), TimeUnitLevel.DAYS, utc)
        assertEquals(listOf(TimeUnitLevel.DAYS to 45), v.visibleUnits(settings))
        // The default is still "show everything" as in the original app.
        assertTrue(DisplaySettings().showsEverything)
        assertEquals(false, DisplaySettings(largestUnit = TimeUnitLevel.DAYS).showsEverything)
    }
}
