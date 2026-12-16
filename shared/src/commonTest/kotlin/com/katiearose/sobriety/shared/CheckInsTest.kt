package com.katiearose.sobriety.shared

import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Tests for the daily check-in (CheckIns.kt) and its JSON key `moods`. */
class CheckInsTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val today = LocalDate(2026, 3, 2) // the day after Feb 28 in a non-leap year

    private fun addiction() = Addiction.newInstance("Test", 1_700_000_000_000L, Addiction.Priority.MEDIUM)

    @Test
    fun setMoodClampsIntoTheScale() {
        val a = addiction()
        a.setMood(today, 9)
        a.setMood(LocalDate(2026, 3, 1), -3)
        assertEquals(Mood.MAX, a.moods[today])
        assertEquals(Mood.MIN, a.moods[LocalDate(2026, 3, 1)])
    }

    @Test
    fun emptySummary() {
        val s = addiction().checkInSummary(today)
        assertNull(s.averageLastSevenDays)
        assertEquals(0, s.moodDaysLastSevenDays)
        assertEquals(0, s.streak)
    }

    @Test
    fun averageOnlyCountsTheLastSevenDaysIncludingToday() {
        val a = addiction()
        a.setMood(today, 5)                    // counted
        a.setMood(LocalDate(2026, 2, 24), 1)   // 6 days before today: counted
        a.setMood(LocalDate(2026, 2, 23), 1)   // 7 days before: not counted
        a.setMood(LocalDate(2026, 3, 3), 1)    // tomorrow: not counted
        val s = a.checkInSummary(today)
        assertEquals(3.0, s.averageLastSevenDays)
        assertEquals(2, s.moodDaysLastSevenDays)
    }

    @Test
    fun streakCountsMoodsAndNotesAcrossTheMonthEnd() {
        val a = addiction()
        a.setMood(today, 3)
        a.dailyNotes[LocalDate(2026, 3, 1)] = "note only"
        a.setMood(LocalDate(2026, 2, 28), 4)
        a.dailyNotes[LocalDate(2026, 2, 27)] = "   " // blank note is no check-in
        a.setMood(LocalDate(2026, 2, 26), 4)
        assertEquals(3, a.checkInSummary(today).streak)
    }

    @Test
    fun streakIsNotBrokenBeforeTheDayIsOver() {
        val a = addiction()
        a.setMood(LocalDate(2026, 3, 1), 3)
        a.setMood(LocalDate(2026, 2, 28), 3)
        // Nothing today yet: the streak up to yesterday still counts.
        assertEquals(2, a.checkInSummary(today).streak)
        // A gap of a whole day breaks it.
        assertEquals(0, a.checkInSummary(LocalDate(2026, 3, 3)).streak)
    }

    @Test
    fun deleteCheckInRemovesMoodAndNote() {
        val a = addiction()
        a.setMood(today, 2)
        a.dailyNotes[today] = "x"
        assertTrue(a.deleteCheckIn(today))
        assertTrue(a.moods.isEmpty())
        assertTrue(a.dailyNotes.isEmpty())
        assertFalse(a.deleteCheckIn(today))
    }

    @Test
    fun moodsSurviveJsonRoundTripAndOldFilesHaveNone() {
        val a = addiction()
        a.setMood(today, 4)
        a.setMood(LocalDate(2024, 2, 29), 1)
        val back = json.decodeFromString(AddictionSerializer, json.encodeToString(AddictionSerializer, a))
        assertEquals(a.moods, back.moods)
        assertEquals(a, back)

        val old = """{"name":"Old","status":"Ongoing","history":{"1700000000000":0},"priority":1,
            |"daily_notes":{},"time_saving":"00:00","savings":{},"milestones":[]}""".trimMargin()
        val oldAddiction = json.decodeFromString(AddictionSerializer, old)
        assertTrue(oldAddiction.moods.isEmpty())
        oldAddiction.setMood(today, 3) // must be mutable
    }

    @Test
    fun moodOutsideTheScaleIsClampedWhenRead() {
        val file = """{"name":"X","status":"Ongoing","history":{"1700000000000":0},"priority":1,
            |"daily_notes":{},"time_saving":"00:00","savings":{},"milestones":[],
            |"moods":{"2026-03-01":7,"2026-03-02":0}}""".trimMargin()
        val a = json.decodeFromString(AddictionSerializer, file)
        assertEquals(Mood.MAX, a.moods[LocalDate(2026, 3, 1)])
        assertEquals(Mood.MIN, a.moods[today])
    }
}
