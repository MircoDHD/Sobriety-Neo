package com.katiearose.sobriety.shared

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Tests for achievement badges ([badges], [BadgeId], [BadgeState]).
 *
 * Every test passes an explicit [TimeZone] and `now` timestamp so results are deterministic.
 */
class BadgesTest {

    private val utc = TimeZone.UTC
    private val berlin = TimeZone.of("Europe/Berlin")
    private val hourMillis = 60L * 60 * 1000
    private val dayMillis = 24L * hourMillis

    private fun List<BadgeState>.byId(id: BadgeId): BadgeState = single { it.id == id }

    @Test
    fun resultHasOneEntryPerBadgeIdInEnumOrder() {
        val empty = tracker()
        val result = empty.badges(now = at(utc, 2026, 6, 1, 12), timeZone = utc)

        assertEquals(BadgeId.values().toList(), result.map { it.id })
        for (state in result) {
            assertFalse(state.earned, "expected ${state.id} not to be earned")
            assertNull(state.earnedAtMillis, "expected ${state.id} earnedAtMillis to be null")
            assertEquals(0.0, state.progress, "expected ${state.id} progress to be 0.0")
        }
    }

    @Test
    fun allStreakBadgesEarnedAtExactCalendarGoals() {
        val start = at(utc, 2020, 1, 15, 10, 30)
        val now = at(utc, 2025, 2, 1, 0, 0)
        val a = tracker(start to 0L)
        val result = a.badges(now, utc)

        val expectedGoals = listOf(
            BadgeId.FIRST_DAY to Instant.fromEpochMilliseconds(start).plus(1, DateTimeUnit.DAY, utc),
            BadgeId.ONE_WEEK to Instant.fromEpochMilliseconds(start).plus(1, DateTimeUnit.WEEK, utc),
            BadgeId.ONE_MONTH to Instant.fromEpochMilliseconds(start).plus(1, DateTimeUnit.MONTH, utc),
            BadgeId.THREE_MONTHS to Instant.fromEpochMilliseconds(start).plus(3, DateTimeUnit.MONTH, utc),
            BadgeId.SIX_MONTHS to Instant.fromEpochMilliseconds(start).plus(6, DateTimeUnit.MONTH, utc),
            BadgeId.ONE_YEAR to Instant.fromEpochMilliseconds(start).plus(1, DateTimeUnit.YEAR, utc),
            BadgeId.TWO_YEARS to Instant.fromEpochMilliseconds(start).plus(2, DateTimeUnit.YEAR, utc),
            BadgeId.FIVE_YEARS to Instant.fromEpochMilliseconds(start).plus(5, DateTimeUnit.YEAR, utc),
        )

        for ((id, goalInstant) in expectedGoals) {
            val state = result.byId(id)
            assertTrue(state.earned, "expected $id to be earned")
            assertEquals(goalInstant.toEpochMilliseconds(), state.earnedAtMillis, "wrong earnedAt for $id")
            assertEquals(1.0, state.progress, "expected 1.0 progress for $id")
        }
    }

    @Test
    fun streakBadgesUseEarliestAttemptForEarnedAtAndBestAttemptForProgress() {
        val start0 = at(utc, 2026, 1, 1, 0)
        val end0 = start0 + 2 * dayMillis // Reached FIRST_DAY, did not reach ONE_WEEK (2/7)
        val start1 = at(utc, 2026, 2, 1, 0)
        val end1 = start1 + 5 * dayMillis // Also reached FIRST_DAY, best ONE_WEEK progress (5/7)
        val start2 = at(utc, 2026, 3, 1, 0)
        val now = start2 + 12 * hourMillis // Ongoing 0.5 day

        val a = tracker(start0 to end0, start1 to end1, start2 to 0L)
        val result = a.badges(now, utc)

        val firstDay = result.byId(BadgeId.FIRST_DAY)
        assertTrue(firstDay.earned)
        assertEquals(start0 + dayMillis, firstDay.earnedAtMillis)
        assertEquals(1.0, firstDay.progress)

        val oneWeek = result.byId(BadgeId.ONE_WEEK)
        assertFalse(oneWeek.earned)
        assertNull(oneWeek.earnedAtMillis)
        assertNear(5.0 / 7.0, oneWeek.progress)
    }

    @Test
    fun calendarMonthUsesActualMonthLength31Vs28Days() {
        // February 2026 (non-leap): 28 days from Feb 1 to Mar 1.
        val febStart = at(utc, 2026, 2, 1, 12)
        val febAfter27Days = at(utc, 2026, 2, 28, 12)
        val febAtMonth = at(utc, 2026, 3, 1, 12)

        val febBefore = tracker(febStart to 0L).badges(febAfter27Days, utc).byId(BadgeId.ONE_MONTH)
        assertFalse(febBefore.earned)
        assertNear(27.0 / 28.0, febBefore.progress)

        val febDone = tracker(febStart to 0L).badges(febAtMonth, utc).byId(BadgeId.ONE_MONTH)
        assertTrue(febDone.earned)
        assertEquals(febAtMonth, febDone.earnedAtMillis)
        assertEquals(1.0, febDone.progress)

        // July 2026: 31 days from Jul 1 to Aug 1, so 28 days is not a month yet.
        val julStart = at(utc, 2026, 7, 1, 12)
        val julAfter28Days = at(utc, 2026, 7, 29, 12)
        val julAtMonth = at(utc, 2026, 8, 1, 12)

        val julStillGoing = tracker(julStart to 0L).badges(julAfter28Days, utc).byId(BadgeId.ONE_MONTH)
        assertFalse(julStillGoing.earned)
        assertNull(julStillGoing.earnedAtMillis)
        assertNear(28.0 / 31.0, julStillGoing.progress)

        val julDone = tracker(julStart to 0L).badges(julAtMonth, utc).byId(BadgeId.ONE_MONTH)
        assertTrue(julDone.earned)
        assertEquals(julAtMonth, julDone.earnedAtMillis)
        assertEquals(1.0, julDone.progress)
    }

    @Test
    fun dstSpringForwardInBerlinCounts23HourDayAsFirstDay() {
        // 2026-03-29 skips 02:00..03:00 in Europe/Berlin, so 22:00 to 22:00 is 23 real hours.
        val start = at(berlin, 2026, 3, 28, 22, 0)
        val oneHourBefore = at(berlin, 2026, 3, 29, 21, 0)
        val exactDay = at(berlin, 2026, 3, 29, 22, 0)

        val before = tracker(start to 0L).badges(oneHourBefore, berlin).byId(BadgeId.FIRST_DAY)
        assertFalse(before.earned)
        assertNull(before.earnedAtMillis)
        assertNear(22.0 / 23.0, before.progress)

        val earned = tracker(start to 0L).badges(exactDay, berlin).byId(BadgeId.FIRST_DAY)
        assertTrue(earned.earned)
        assertEquals(exactDay, earned.earnedAtMillis)
        assertEquals(1.0, earned.progress)
    }

    @Test
    fun dstFallBackInBerlinRequires25HoursForFirstDay() {
        // 2026-10-25 repeats 02:00..03:00 in Europe/Berlin, so 22:00 to 22:00 is 25 real hours.
        val start = at(berlin, 2026, 10, 24, 22, 0)
        val after24h = start + 24L * hourMillis
        val exactDay = at(berlin, 2026, 10, 25, 22, 0)

        val before = tracker(start to 0L).badges(after24h, berlin).byId(BadgeId.FIRST_DAY)
        assertFalse(before.earned)
        assertNear(24.0 / 25.0, before.progress)

        val earned = tracker(start to 0L).badges(exactDay, berlin).byId(BadgeId.FIRST_DAY)
        assertTrue(earned.earned)
        assertEquals(exactDay, earned.earnedAtMillis)
    }

    @Test
    fun futureAndStoppedStatusBehavior() {
        val base = at(utc, 2026, 5, 1, 12)

        // Future addiction with only a waiting attempt never counts, even if `now` is later.
        val futureOnly = tracker(base + dayMillis to 0L, status = Addiction.Status.Future)
        val futureAfter = futureOnly.badges(base + 10 * dayMillis, utc)
        assertFalse(futureAfter.byId(BadgeId.FIRST_DAY).earned)
        assertEquals(0.0, futureAfter.byId(BadgeId.FIRST_DAY).progress)

        val futureNotDueYet = tracker(base to 0L, status = Addiction.Status.Future)
            .badges(base + 10 * dayMillis, utc)
        assertFalse(futureNotDueYet.byId(BadgeId.FIRST_DAY).earned)
        assertEquals(0.0, futureNotDueYet.byId(BadgeId.FIRST_DAY).progress)

        // Future addiction with an earlier finished attempt counts the finished attempt only.
        val futureWithPast = tracker(
            base to base + 2 * dayMillis,
            base + 20 * dayMillis to 0L,
            status = Addiction.Status.Future,
        ).badges(base + 30 * dayMillis, utc)
        assertTrue(futureWithPast.byId(BadgeId.FIRST_DAY).earned)
        assertEquals(base + dayMillis, futureWithPast.byId(BadgeId.FIRST_DAY).earnedAtMillis)
        assertFalse(futureWithPast.byId(BadgeId.COMEBACK).earned)
        assertEquals(0.0, futureWithPast.byId(BadgeId.COMEBACK).progress)

        // Stopped addiction uses stored end, never `now`, and has 0 progress on PERSONAL_BEST.
        val stopped = tracker(
            base to base + 3 * dayMillis,
            base + 4 * dayMillis to base + 5 * dayMillis,
            status = Addiction.Status.Stopped,
        ).badges(base + 100 * dayMillis, utc)
        assertTrue(stopped.byId(BadgeId.FIRST_DAY).earned)
        assertFalse(stopped.byId(BadgeId.ONE_WEEK).earned)
        assertNear(3.0 / 7.0, stopped.byId(BadgeId.ONE_WEEK).progress)
        assertFalse(stopped.byId(BadgeId.PERSONAL_BEST).earned)
        assertEquals(0.0, stopped.byId(BadgeId.PERSONAL_BEST).progress)
    }

    @Test
    fun personalBestRequiresIndexAtLeastOneAndStrictlyLongerThanEarlierAndOneDay() {
        val t0 = at(utc, 2026, 1, 1, 0)

        // Single attempt > 1 day cannot earn PERSONAL_BEST and has progress 0.
        val single = tracker(t0 to 0L).badges(t0 + 10 * dayMillis, utc).byId(BadgeId.PERSONAL_BEST)
        assertFalse(single.earned)
        assertNull(single.earnedAtMillis)
        assertEquals(0.0, single.progress)

        // Earlier attempt shorter than 1 day (6h): threshold is 1 day, must be strictly > 1 day.
        val t1 = t0 + 6 * hourMillis
        val atExactOneDay = tracker(t0 to t1, t1 to 0L).badges(t1 + dayMillis, utc).byId(BadgeId.PERSONAL_BEST)
        assertFalse(atExactOneDay.earned)
        assertNull(atExactOneDay.earnedAtMillis)
        assertEquals(1.0, atExactOneDay.progress)

        val oneMsMore = tracker(t0 to t1, t1 to 0L).badges(t1 + dayMillis + 1L, utc).byId(BadgeId.PERSONAL_BEST)
        assertTrue(oneMsMore.earned)
        assertEquals(t1 + dayMillis + 1L, oneMsMore.earnedAtMillis)
        assertEquals(1.0, oneMsMore.progress)

        // Earlier attempt = 3 days: equal duration (3 days) is NOT a personal best.
        val threeDays = 3 * dayMillis
        val s1 = t0 + threeDays
        val equal = tracker(t0 to s1, s1 to 0L).badges(s1 + threeDays, utc).byId(BadgeId.PERSONAL_BEST)
        assertFalse(equal.earned)
        assertEquals(1.0, equal.progress)

        // Halfway through chasing the 3-day record.
        val halfway = tracker(t0 to s1, s1 to 0L).badges(s1 + threeDays / 2, utc).byId(BadgeId.PERSONAL_BEST)
        assertFalse(halfway.earned)
        assertNear(0.5, halfway.progress)

        // First beating attempt wins earnedAtMillis, even when a later attempt is even longer.
        val s2 = s1 + threeDays + 5000L
        val multiBest = tracker(t0 to s1, s1 to s2, s2 to 0L)
            .badges(s2 + 10 * dayMillis, utc)
            .byId(BadgeId.PERSONAL_BEST)
        assertTrue(multiBest.earned)
        assertEquals(s1 + threeDays + 1L, multiBest.earnedAtMillis)
    }

    @Test
    fun comebackRequiresIndexAtLeastOneAndTracksBestLaterFraction() {
        val t0 = at(utc, 2026, 4, 1, 0)

        // First attempt reaching 14 days does not earn COMEBACK.
        val onlyFirst = tracker(t0 to 0L).badges(t0 + 14 * dayMillis, utc).byId(BadgeId.COMEBACK)
        assertFalse(onlyFirst.earned)
        assertNull(onlyFirst.earnedAtMillis)
        assertEquals(0.0, onlyFirst.progress)

        // Second attempt failed at 5 days, third is ongoing at 2 days -> best fraction is 5/7.
        val t1 = t0 + 10 * dayMillis
        val t2 = t1 + 5 * dayMillis
        val chasing = tracker(t0 to t1, t1 to t2, t2 to 0L)
            .badges(t2 + 2 * dayMillis, utc)
            .byId(BadgeId.COMEBACK)
        assertFalse(chasing.earned)
        assertNull(chasing.earnedAtMillis)
        assertNear(5.0 / 7.0, chasing.progress)

        // First attempt with index >= 1 reaching 7 calendar days earns COMEBACK at its 7-day goal.
        val earned = tracker(t0 to t1, t1 to t2, t2 to 0L)
            .badges(t2 + 8 * dayMillis, utc)
            .byId(BadgeId.COMEBACK)
        assertTrue(earned.earned)
        assertEquals(Instant.fromEpochMilliseconds(t2).plus(7, DateTimeUnit.DAY, utc).toEpochMilliseconds(), earned.earnedAtMillis)
        assertEquals(1.0, earned.progress)
    }

    @Test
    fun cravingBadgesHandleOutOfOrderCravingsWithoutMutatingInput() {
        val t0 = at(utc, 2026, 6, 1, 0)
        val a = tracker(t0 to 0L)
        a.cravings.addAll(
            listOf(
                Craving(t0 + 4000L),
                Craving(t0 + 1000L),
                Craving(t0 + 3000L),
                Craving(t0 + 2000L),
            )
        )
        val originalOrder = a.cravings.map { it.timeMillis }

        val four = a.badges(t0 + dayMillis, utc)
        assertEquals(originalOrder, a.cravings.map { it.timeMillis })

        val firstCraving = four.byId(BadgeId.FIRST_CRAVING)
        assertTrue(firstCraving.earned)
        assertEquals(t0 + 1000L, firstCraving.earnedAtMillis)
        assertEquals(1.0, firstCraving.progress)

        val tenPartial = four.byId(BadgeId.TEN_CRAVINGS)
        assertFalse(tenPartial.earned)
        assertNull(tenPartial.earnedAtMillis)
        assertNear(0.4, tenPartial.progress)

        // Add 8 more out-of-order cravings -> total 12, 10th sorted is t0 + 10000L.
        a.cravings.addAll(
            listOf(
                Craving(t0 + 12000L),
                Craving(t0 + 6000L),
                Craving(t0 + 9000L),
                Craving(t0 + 5000L),
                Craving(t0 + 11000L),
                Craving(t0 + 8000L),
                Craving(t0 + 7000L),
                Craving(t0 + 10000L),
            )
        )
        val tenDone = a.badges(t0 + dayMillis, utc).byId(BadgeId.TEN_CRAVINGS)
        assertTrue(tenDone.earned)
        assertEquals(t0 + 10000L, tenDone.earnedAtMillis)
        assertEquals(1.0, tenDone.progress)
    }

    @Test
    fun reasonsBadgeRequiresNonBlankEntry() {
        val t0 = at(utc, 2026, 6, 1, 0)
        val a = tracker(t0 to 0L)
        a.reasons.addAll(listOf("", "   ", "\t\n"))

        val blankOnly = a.badges(t0, utc).byId(BadgeId.REASONS)
        assertFalse(blankOnly.earned)
        assertNull(blankOnly.earnedAtMillis)
        assertEquals(0.0, blankOnly.progress)

        a.reasons.add("Stay healthy")
        val withReason = a.badges(t0, utc).byId(BadgeId.REASONS)
        assertTrue(withReason.earned)
        assertNull(withReason.earnedAtMillis)
        assertEquals(1.0, withReason.progress)
    }

    @Test
    fun sevenNotesBadgeCountsNonBlankNotesAndReportsFraction() {
        val t0 = at(utc, 2026, 6, 1, 0)
        val a = tracker(t0 to 0L)
        for (day in 1..5) {
            a.dailyNotes[LocalDate(2026, 6, day)] = "Note $day"
        }
        a.dailyNotes[LocalDate(2026, 6, 6)] = "   "
        a.dailyNotes[LocalDate(2026, 6, 7)] = ""

        val five = a.badges(t0, utc).byId(BadgeId.SEVEN_NOTES)
        assertFalse(five.earned)
        assertNull(five.earnedAtMillis)
        assertNear(5.0 / 7.0, five.progress)

        a.dailyNotes[LocalDate(2026, 6, 8)] = "Note 6"
        a.dailyNotes[LocalDate(2026, 6, 9)] = "Note 7"
        a.dailyNotes[LocalDate(2026, 6, 10)] = "Note 8"

        val eight = a.badges(t0, utc).byId(BadgeId.SEVEN_NOTES)
        assertTrue(eight.earned)
        assertNull(eight.earnedAtMillis)
        assertEquals(1.0, eight.progress)
    }

    @Test
    fun corruptAndHugeHistoryEntriesNeverCrash() {
        val t0 = at(utc, 2026, 6, 1, 0)

        // Reversed (end < start) and future-start attempts are ignored; the single valid attempt
        // becomes index 0 and must not falsely trigger COMEBACK.
        val mixed = tracker(
            t0 to t0 - 1000L,
            t0 + dayMillis to t0 + 10 * dayMillis,
            t0 + 50 * dayMillis to 0L,
        ).badges(t0 + 20 * dayMillis, utc)
        assertTrue(mixed.byId(BadgeId.ONE_WEEK).earned)
        assertFalse(mixed.byId(BadgeId.COMEBACK).earned)
        assertFalse(mixed.byId(BadgeId.PERSONAL_BEST).earned)

        // Huge timestamps near Long.MAX_VALUE and Long.MIN_VALUE must never crash or falsely earn.
        val nearMax = tracker(Long.MAX_VALUE - 1000L to 0L).badges(Long.MAX_VALUE, utc)
        assertFalse(nearMax.byId(BadgeId.FIRST_DAY).earned)
        assertTrue(nearMax.byId(BadgeId.FIRST_DAY).progress in 0.0..1.0)

        val nearMin = tracker(Long.MIN_VALUE + 1000L to Long.MIN_VALUE + 5000L, status = Addiction.Status.Stopped)
            .badges(0L, utc)
        assertFalse(nearMin.byId(BadgeId.FIRST_DAY).earned)
        assertTrue(nearMin.byId(BadgeId.FIRST_DAY).progress in 0.0..1.0)

        // Huge span across negative to positive Long bounds.
        val hugeSpan = tracker(-5_000_000_000_000_000_000L to 0L, 100L to 0L)
            .badges(5_000_000_000_000_000_000L, utc)
        assertFalse(hugeSpan.byId(BadgeId.PERSONAL_BEST).earned)
    }
}
