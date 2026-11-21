package com.katiearose.sobriety.shared

import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlin.test.Ignore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Edge-case tests for SavingsCalculator.kt: `primaryCurrency`, `hasMoneySaving`,
 * `migrateLegacyTimeSaving`, `soberMillisBetween`, `startOfMonthMillis`, and `calculateSavings`.
 *
 * Focuses on empty trackers, zero/negative/huge amounts, same-instant relapses, leap days,
 * month boundaries in UTC vs. non-UTC time zones, and multi-year streaks. All timestamps and
 * time zones are passed explicitly.
 */
class SavingsCalculatorEdgeCasesTest {

    private val utc = TimeZone.UTC
    private val berlin = TimeZone.of("Europe/Berlin")
    private val newYork = TimeZone.of("America/New_York")
    private val tokyo = TimeZone.of("Asia/Tokyo")
    private val day = 24L * 60 * 60 * 1000

    // ---- primaryCurrency & hasMoneySaving ----------------------------------------------------

    @Test
    fun primaryCurrencyAndHasMoneySavingReflectMoneyEntriesInOrder() {
        val a = tracker(1000L to 0L)
        assertEquals("", a.primaryCurrency)
        assertFalse(a.hasMoneySaving)

        // Custom and TIME entries do not count as money.
        a.savings["Drinks"] = Pair(3.0, "cups")
        a.savings["Time"] = Pair(1.0, TIME_SAVING_UNIT)
        a.savingsMeta["Time"] = SavingMeta(SavingCategory.TIME, RatePeriod.DAY, 1.0)
        // Orphan metadata without an entry in `savings` is ignored.
        a.savingsMeta["Orphan"] = SavingMeta(SavingCategory.MONEY, RatePeriod.DAY, 5.0)
        assertEquals("", a.primaryCurrency)
        assertFalse(a.hasMoneySaving)

        a.savings["Cash1"] = Pair(5.0, "CHF")
        a.savingsMeta["Cash1"] = SavingMeta(SavingCategory.MONEY, RatePeriod.DAY, 5.0)
        a.savings["Cash2"] = Pair(2.0, "USD")
        a.savingsMeta["Cash2"] = SavingMeta(SavingCategory.MONEY, RatePeriod.DAY, 2.0)

        assertTrue(a.hasMoneySaving)
        assertEquals("CHF", a.primaryCurrency)
    }

    // ---- migrateLegacyTimeSaving -------------------------------------------------------------

    @Test
    fun migrateLegacyTimeSavingHandlesZeroAndDuplicateNames() {
        val a = tracker(1000L to 0L)
        assertFalse(a.migrateLegacyTimeSaving("Time"))
        assertTrue(a.savings.isEmpty())

        // Pre-populate "Time" and "Time (2)" to exercise collision suffixing.
        a.savings["Time"] = Pair(1.0, "x")
        a.savings["Time (2)"] = Pair(2.0, "y")
        a.timeSaving = LocalTime(2, 15)

        assertTrue(a.migrateLegacyTimeSaving("Time"))
        assertEquals(LocalTime(0, 0), a.timeSaving)
        assertEquals(Pair(2.25, TIME_SAVING_UNIT), a.savings["Time (3)"])
        assertEquals(SavingMeta(SavingCategory.TIME, RatePeriod.DAY, 2.25), a.savingsMeta["Time (3)"])
    }

    // ---- soberMillisBetween ------------------------------------------------------------------

    @Test
    fun soberMillisBetweenClipsWindowsEmptyAndFutureAttempts() {
        val empty = tracker(status = Addiction.Status.Stopped)
        assertEquals(0L, empty.soberMillisBetween(0L, 100_000L, 100_000L))

        val a = tracker(
            1000L to 5000L,  // 4000 ms
            6000L to 9000L,  // 3000 ms
            12000L to 0L     // running
        )
        // Reversed or empty window gives 0.
        assertEquals(0L, a.soberMillisBetween(5000L, 5000L, 20_000L))
        assertEquals(0L, a.soberMillisBetween(6000L, 2000L, 20_000L))
        // Window completely before first attempt.
        assertEquals(0L, a.soberMillisBetween(0L, 1000L, 20_000L))
        // Partial overlap across two attempts and the running attempt.
        assertEquals(
            (5000L - 3000L) + (9000L - 6000L) + (15000L - 12000L),
            a.soberMillisBetween(3000L, 18000L, 15000L)
        )
        // When nowMillis is earlier than a closed attempt's end, it clamps to nowMillis.
        assertEquals(2000L, a.soberMillisBetween(0L, 10_000L, 3000L))
    }

    // ---- startOfMonthMillis ------------------------------------------------------------------

    @Test
    fun startOfMonthMillisRespectsTimeZonesAndLeapDays() {
        // 2026-10-01T01:00:00Z is Oct 1 in UTC and Tokyo, but Sep 30 21:00 in New York.
        val instant = at(utc, 2026, 10, 1, 1, 0)
        assertEquals(at(utc, 2026, 10, 1, 0, 0), startOfMonthMillis(instant, utc))
        assertEquals(at(tokyo, 2026, 10, 1, 0, 0), startOfMonthMillis(instant, tokyo))
        assertEquals(at(newYork, 2026, 9, 1, 0, 0), startOfMonthMillis(instant, newYork))

        // Leap day at 23:59:59 -> Feb 1 00:00.
        val leapEnd = at(utc, 2024, 2, 29, 23, 59, 59)
        assertEquals(at(utc, 2024, 2, 1, 0, 0), startOfMonthMillis(leapEnd, utc))

        // March in Berlin (month containing spring DST).
        val berlinMar = at(berlin, 2026, 3, 31, 15, 0)
        assertEquals(at(berlin, 2026, 3, 1, 0, 0), startOfMonthMillis(berlinMar, berlin))
    }

    // ---- calculateSavings edge cases ---------------------------------------------------------

    @Test
    fun stoppedTrackerWithEmptyHistoryReturnsZeroSavings() {
        // A tracker without any savings is "empty" no matter what its history looks like.
        val emptyStopped = tracker(status = Addiction.Status.Stopped)
        val s = emptyStopped.calculateSavings(at(utc, 2026, 10, 10), utc)
        assertTrue(s.isEmpty)
        assertFalse(s.hasCurrentStreak)
        assertNull(s.timeTotalMinutes)
        assertTrue(s.items.isEmpty())

        // The interesting case: savings ARE configured, but there is no sober time at all.
        // Every configured item must still be listed, with all totals exactly 0.
        val configured = tracker(status = Addiction.Status.Stopped)
        configured.savings["Cash"] = Pair(5.0, "EUR")
        configured.savings["Drinks"] = Pair(2.0, "cups")
        val c = configured.calculateSavings(at(utc, 2026, 10, 10), utc)
        assertFalse(c.isEmpty)
        assertFalse(c.hasCurrentStreak)
        assertEquals(listOf("Cash", "Drinks"), c.items.map { it.name })
        c.items.forEach {
            assertNear(0.0, it.total)
            assertNear(0.0, it.thisMonth)
            assertNear(0.0, it.currentStreak)
        }
    }

    // POSSIBLE BUG: Addiction.calculateSavings calls `history.keys.last()` unconditionally when
    // status == Status.Ongoing, throwing NoSuchElementException if history is empty (whereas
    // Addiction.statistics() handles an empty history safely).
    @Ignore
    @Test
    fun ongoingTrackerWithEmptyHistoryDoesNotCrashCalculateSavings() {
        val emptyOngoing = tracker(status = Addiction.Status.Ongoing)
        val s = emptyOngoing.calculateSavings(at(utc, 2026, 10, 10), utc)
        assertTrue(s.isEmpty)
    }

    @Test
    fun zeroNegativeAndHugeSavingAmounts() {
        val start = at(utc, 2026, 10, 1)
        val now = start + 10 * day
        val a = tracker(start to 0L)
        a.savings["ZeroMoney"] = Pair(0.0, "€")
        a.savingsMeta["ZeroMoney"] = SavingMeta(SavingCategory.MONEY, RatePeriod.DAY, 0.0)
        a.savings["ZeroTime"] = Pair(0.0, TIME_SAVING_UNIT)
        a.savingsMeta["ZeroTime"] = SavingMeta(SavingCategory.TIME, RatePeriod.DAY, 0.0)
        a.savings["Negative"] = Pair(-2.0, "USD")
        a.savingsMeta["Negative"] = SavingMeta(SavingCategory.MONEY, RatePeriod.DAY, -2.0)
        a.savings["Huge"] = Pair(1e9, "JPY")
        a.savingsMeta["Huge"] = SavingMeta(SavingCategory.MONEY, RatePeriod.DAY, 1e9)
        a.relapseCosts.add(RelapseCost(start + 2 * day, money = 100.0, minutes = 30L))

        val s = a.calculateSavings(now, utc)
        assertFalse(s.isEmpty)
        assertNull(s.timeTotalMinutes) // 0.0 time per day counts as not set
        assertNear(-100.0, s.moneyByCurrency.getValue("€").total) // 0 saved - 100 relapse cost
        assertNear(-20.0, s.moneyByCurrency.getValue("USD").total) // secondary currency untouched by relapse cost
        assertNear(1e10, s.moneyByCurrency.getValue("JPY").total)
    }

    @Test
    fun relapseCostAtExactMonthStartIsIncludedInThisMonthWhilePriorIsNot() {
        val start = at(utc, 2026, 9, 20)
        val sepRelapse = at(utc, 2026, 9, 30, 23, 59, 59) + 999L // 1ms before Oct 1 00:00
        val octStart = at(utc, 2026, 10, 1, 0, 0, 0)
        val now = at(utc, 2026, 10, 11)

        val a = tracker(
            start to sepRelapse,
            sepRelapse to octStart,
            octStart to 0L
        )
        a.savings["Cash"] = Pair(10.0, "€")
        a.savingsMeta["Cash"] = SavingMeta(SavingCategory.MONEY, RatePeriod.DAY, 10.0)
        a.savings["Time"] = Pair(1.0, TIME_SAVING_UNIT)
        a.savingsMeta["Time"] = SavingMeta(SavingCategory.TIME, RatePeriod.DAY, 1.0)
        a.relapseCosts.add(RelapseCost(sepRelapse, money = 50.0, minutes = 20L))
        a.relapseCosts.add(RelapseCost(octStart, money = 25.0, minutes = 10L))

        val s = a.calculateSavings(now, utc)
        assertNear(75.0, s.moneySpentTotal)
        assertNear(25.0, s.moneySpentThisMonth)
        assertEquals(30L, s.minutesSpentTotal)
        assertEquals(10L, s.minutesSpentThisMonth)
        // 10 days in October * 10€/day - 25€ = 75€
        assertNear(75.0, s.moneyByCurrency.getValue("€").thisMonth)
        // 10 days in October * 60min/day - 10min = 590min
        assertNear(590.0, s.timeThisMonthMinutes!!)
    }

    @Test
    fun relapseCostsWithoutMoneySavingStillReportSpentTotals() {
        val start = at(utc, 2026, 10, 1)
        val a = tracker(start to start + day, start + day to 0L)
        a.savings["Cigs"] = Pair(10.0, "pcs")
        a.relapseCosts.add(RelapseCost(start + day, money = 12.0, minutes = 15L))

        val s = a.calculateSavings(start + 2 * day, utc)
        assertTrue(s.moneyByCurrency.isEmpty())
        assertNear(12.0, s.moneySpentTotal)
        assertEquals(15L, s.minutesSpentTotal)
    }

    @Test
    fun combinesLegacyTimeSavingAndTimeCategoryAndSupportsMonthlyRate() {
        val start = at(utc, 2026, 10, 1)
        val a = tracker(start to 0L)
        a.timeSaving = LocalTime(0, 30) // 30 min/day legacy
        a.savings["ExtraTime"] = Pair(1.5, TIME_SAVING_UNIT) // 90 min/day TIME category
        a.savingsMeta["ExtraTime"] = SavingMeta(SavingCategory.TIME, RatePeriod.DAY, 1.5)

        val monthlyAmount = 300.0
        val perDay = monthlyAmount / RatePeriod.MONTH.days
        a.savings["Sub"] = Pair(perDay, "€")
        a.savingsMeta["Sub"] = SavingMeta(SavingCategory.MONEY, RatePeriod.MONTH, monthlyAmount)

        // Check combined time over 2 days: (30 + 90) * 2 = 240 minutes.
        val s2 = a.calculateSavings(start + 2 * day, utc)
        assertNear(240.0, s2.timeTotalMinutes!!)

        // Check 12 months rate over 365.2425 days (= 1 average Gregorian year).
        val avgYearMillis = (365.2425 * day).toLong()
        val sYear = a.calculateSavings(start + avgYearMillis, utc)
        assertNear(12.0 * monthlyAmount, sYear.moneyByCurrency.getValue("€").total, eps = 1e-3)
    }

    @Test
    fun futureTrackerWithPriorAttemptAndSameInstantRelapse() {
        val t1 = at(utc, 2026, 9, 1)
        val t2 = t1 + 5 * day
        val futureStart = at(utc, 2026, 10, 10)
        // Prior 5-day attempt + zero-length same-instant attempt at t2 + future attempt.
        val a = tracker(
            t1 to t2,
            t2 to t2,
            futureStart to 0L,
            status = Addiction.Status.Future
        )
        a.savings["Cash"] = Pair(10.0, "€")
        a.savingsMeta["Cash"] = SavingMeta(SavingCategory.MONEY, RatePeriod.DAY, 10.0)
        a.timeSaving = LocalTime(1, 0)

        val s = a.calculateSavings(at(utc, 2026, 10, 1), utc)
        assertFalse(s.hasCurrentStreak)
        assertNear(50.0, s.moneyByCurrency.getValue("€").total)
        assertNear(0.0, s.moneyByCurrency.getValue("€").currentStreak)
        assertNear(300.0, s.timeTotalMinutes!!)
        assertNear(0.0, s.timeCurrentStreakMinutes!!)
    }

    @Test
    fun multiYearStreakAndTimeZoneSensitiveThisMonth() {
        // 10 years from 2016-01-01 to 2026-01-01 (3653 days) + 1 hour into Jan 1 2026 UTC.
        val start = at(utc, 2016, 1, 1, 0, 0)
        val now = at(utc, 2026, 1, 1, 1, 0)
        val a = tracker(start to 0L)
        a.savings["Cash"] = Pair(24.0, "€")
        a.savingsMeta["Cash"] = SavingMeta(SavingCategory.MONEY, RatePeriod.DAY, 24.0)

        val utcSavings = a.calculateSavings(now, utc).moneyByCurrency.getValue("€")
        val nySavings = a.calculateSavings(now, newYork).moneyByCurrency.getValue("€")

        // Total is identical (time-zone independent).
        assertNear(3653 * 24.0 + 1.0, utcSavings.total)
        assertNear(utcSavings.total, nySavings.total)

        // In UTC it's 1 hour into Jan 2026 (1€); in New York it's Dec 31 20:00 (30d 20h into Dec = 740€).
        assertNear(1.0, utcSavings.thisMonth)
        assertNear((30 * 24 + 20) * 1.0, nySavings.thisMonth)
    }
}
