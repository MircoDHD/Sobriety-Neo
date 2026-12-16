package com.katiearose.sobriety.shared

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Tests for the craving log ([Craving], Cravings.kt) and the personal reasons, including their
 * JSON keys `cravings` and `reasons` in [AddictionSerializer].
 */
class CravingsTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val day = 24L * 60 * 60 * 1000
    private val now = 1_800_000_000_000L

    private fun addiction() = Addiction.newInstance("Test", now - 30 * day, Addiction.Priority.MEDIUM)

    @Test
    fun logCravingKeepsTimeOrderAndClampsValues() {
        val a = addiction()
        a.logCraving(Craving(now - day, 7, " Stress ", " note "))
        a.logCraving(Craving(now - 3 * day, 15, "boredom"))
        a.logCraving(Craving(now, 0))
        a.logCraving(Craving(now - day, 2, "same time, added later"))

        assertEquals(listOf(now - 3 * day, now - day, now - day, now), a.cravings.map { it.timeMillis })
        assertEquals(Craving.MAX_INTENSITY, a.cravings[0].intensity)
        assertEquals(Craving.MIN_INTENSITY, a.cravings[3].intensity)
        assertEquals("Stress", a.cravings[1].trigger)
        assertEquals("note", a.cravings[1].note)
        // Equal times keep the order in which they were logged.
        assertEquals("same time, added later", a.cravings[2].trigger)
    }

    @Test
    fun deleteCravingRemovesOnlyThatEntry() {
        val a = addiction()
        a.logCraving(Craving(now - day, 4, "a"))
        a.logCraving(Craving(now, 6, "b"))
        assertTrue(a.deleteCraving(a.cravings[0]))
        assertEquals(listOf("b"), a.cravings.map { it.trigger })
        assertFalse(a.deleteCraving(Craving(123L)))
    }

    @Test
    fun summaryOfEmptyLog() {
        val s = addiction().cravingSummary(now)
        assertEquals(0, s.total)
        assertEquals(0, s.lastSevenDays)
        assertNull(s.averageIntensity)
        assertTrue(s.topTriggers.isEmpty())
    }

    @Test
    fun summaryCountsLastSevenDaysAndGroupsTriggersWithoutCase() {
        val a = addiction()
        a.logCraving(Craving(now - 10 * day, 2, "stress"))
        a.logCraving(Craving(now - 7 * day, 4, "Boredom")) // exactly 7 days ago: counted
        a.logCraving(Craving(now - day, 6, "STRESS "))
        a.logCraving(Craving(now - 1000, 8, "Stress"))
        a.logCraving(Craving(now, 10, ""))
        a.logCraving(Craving(now + day, 10, "party")) // in the future: not in the last 7 days

        val s = a.cravingSummary(now)
        assertEquals(6, s.total)
        assertEquals(4, s.lastSevenDays)
        assertEquals((2 + 4 + 6 + 8 + 10 + 10) / 6.0, s.averageIntensity)
        // Newest spelling is shown; empty triggers are not counted; at most three.
        assertEquals(listOf("Stress" to 3, "Boredom" to 1, "party" to 1), s.topTriggers)
    }

    @Test
    fun reasonsAndCravingsSurviveJsonRoundTrip() {
        val a = addiction()
        a.reasons += listOf("My health", "Money for travel", "Ümlauts & \"quotes\"")
        a.logCraving(Craving(now - day, 7, "stress", "after work"))
        a.logCraving(Craving(now, 3))

        val back = json.decodeFromString(AddictionSerializer, json.encodeToString(AddictionSerializer, a))
        assertEquals(a.reasons, back.reasons)
        assertEquals(a.cravings, back.cravings)
        assertEquals(a, back)
    }

    @Test
    fun oldFilesWithoutTheNewKeysGetEmptyLists() {
        val old = """{"name":"Old","status":"Ongoing","history":{"1700000000000":0},"priority":1,
            |"daily_notes":{},"time_saving":"00:00","savings":{},"milestones":[]}""".trimMargin()
        val a = json.decodeFromString(AddictionSerializer, old)
        assertTrue(a.reasons.isEmpty())
        assertTrue(a.cravings.isEmpty())
        // The lists must be mutable so the app can add to them.
        a.reasons.add("x")
        a.logCraving(Craving(now))
        assertEquals(1, a.cravings.size)
    }

    @Test
    fun cravingsReadFromFileAreSortedAndMissingFieldsGetDefaults() {
        val file = """{"name":"X","status":"Ongoing","history":{"1700000000000":0},"priority":1,
            |"daily_notes":{},"time_saving":"00:00","savings":{},"milestones":[],
            |"cravings":[{"timeMillis":300},{"timeMillis":100,"intensity":9,"trigger":"t","future_field":1}],
            |"reasons":["a"]}""".trimMargin()
        val a = json.decodeFromString(AddictionSerializer, file)
        assertEquals(listOf(100L, 300L), a.cravings.map { it.timeMillis })
        assertEquals(Craving.DEFAULT_INTENSITY, a.cravings[1].intensity)
        assertEquals("", a.cravings[1].trigger)
        assertEquals(listOf("a"), a.reasons)
    }

    @Test
    fun intensityOutsideTheRangeIsClampedWhenRead() {
        val file = """{"name":"X","status":"Ongoing","history":{"1700000000000":0},"priority":1,
            |"daily_notes":{},"time_saving":"00:00","savings":{},"milestones":[],
            |"cravings":[{"timeMillis":1,"intensity":99},{"timeMillis":2,"intensity":-5}]}""".trimMargin()
        val a = json.decodeFromString(AddictionSerializer, file)
        assertEquals(listOf(Craving.MAX_INTENSITY, Craving.MIN_INTENSITY), a.cravings.map { it.intensity })
    }
}
