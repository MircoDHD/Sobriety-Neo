package com.katiearose.sobriety.shared

import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Tests for the helper functions in Utils.kt: [DateTimeUnit.toMillis], [LinkedHashMap.putLast],
 * and [Instant.secondsFromNow].
 */
class UtilsTest {

    @Test
    fun dateTimeUnitToMillisCoversTimeDayAndMonthBasedUnits() {
        assertEquals(0L, DateTimeUnit.NANOSECOND.toMillis())
        assertEquals(0L, DateTimeUnit.MICROSECOND.toMillis())
        assertEquals(1L, DateTimeUnit.MILLISECOND.toMillis())
        assertEquals(1_000L, DateTimeUnit.SECOND.toMillis())
        assertEquals(60_000L, DateTimeUnit.MINUTE.toMillis())
        assertEquals(3_600_000L, DateTimeUnit.HOUR.toMillis())

        assertEquals(86_400_000L, DateTimeUnit.DAY.toMillis())
        assertEquals(7 * 86_400_000L, DateTimeUnit.WEEK.toMillis())
        assertEquals(10 * 86_400_000L, DateTimeUnit.DayBased(10).toMillis())

        val expectedMonth = (30.4375 * 24 * 60 * 60 * 1000).toLong()
        assertEquals(expectedMonth, DateTimeUnit.MONTH.toMillis())
        assertEquals((3 * 30.4375 * 24 * 60 * 60 * 1000).toLong(), DateTimeUnit.QUARTER.toMillis())
        assertEquals((12 * 30.4375 * 24 * 60 * 60 * 1000).toLong(), DateTimeUnit.YEAR.toMillis())
        assertEquals((6 * 30.4375 * 24 * 60 * 60 * 1000).toLong(), (DateTimeUnit.MONTH * 6).toMillis())
    }

    @Test
    fun putLastUpdatesOnlyLastEntryAndRejectsEmptyMap() {
        val single = linkedMapOf(10L to 0L)
        single.putLast(99L)
        assertEquals(mapOf(10L to 99L), single)

        val multi = linkedMapOf(1L to 10L, 2L to 20L, 3L to 0L)
        multi.putLast(30L)
        assertEquals(listOf(1L, 2L, 3L), multi.keys.toList())
        assertEquals(listOf(10L, 20L, 30L), multi.values.toList())

        val empty = LinkedHashMap<Long, Long>()
        assertFailsWith<NoSuchElementException> {
            empty.putLast(1L)
        }
    }

    @Test
    fun secondsFromNowReflectsPastAndFutureInstants() {
        // secondsFromNow() reads the real clock, so the expected value is bracketed by two
        // clock readings. This checks the unit (seconds, not millis or days) and the sign.
        fun bracket(instant: Instant): Triple<Long, Long, Long> {
            val before = Clock.System.now().epochSeconds - instant.epochSeconds
            val actual = instant.secondsFromNow()
            val after = Clock.System.now().epochSeconds - instant.epochSeconds
            return Triple(before, actual, after)
        }

        val (pastLow, past, pastHigh) = bracket(Instant.fromEpochSeconds(0L))
        assertTrue(past in pastLow..pastHigh, "expected $past in $pastLow..$pastHigh")
        assertTrue(past > 0L)

        val (futLow, future, futHigh) = bracket(Instant.fromEpochSeconds(4_102_444_800L)) // 2100-01-01
        assertTrue(future in futLow..futHigh, "expected $future in $futLow..$futHigh")
        assertTrue(future < 0L)

        // An instant 90 seconds ago is 90 seconds away (allowing for one tick of the clock).
        val ninetyAgo = Instant.fromEpochSeconds(Clock.System.now().epochSeconds - 90)
        assertTrue(ninetyAgo.secondsFromNow() in 90L..91L)
    }
}
