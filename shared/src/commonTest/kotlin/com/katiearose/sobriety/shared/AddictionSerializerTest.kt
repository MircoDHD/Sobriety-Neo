package com.katiearose.sobriety.shared

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Tests for [AddictionSerializer] covering full-fidelity JSON round-trips and backward
 * compatibility with older app versions.
 *
 * Every user's tracker data lives in a single JSON file serialized by [AddictionSerializer].
 * These tests protect against accidental key renames, missing defaults for optional fields,
 * legacy format regressions (`last_relapse`, `is_stopped`), unknown keys from newer/forked
 * versions, and crashes on malformed or boundary values.
 */
class AddictionSerializerTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val listSerializer = ListSerializer(AddictionSerializer)

    @Test
    fun fullRoundTripPreservesAllFieldsAndOrder() {
        val history = LinkedHashMap<Long, Long>().apply {
            put(1_700_000_000_000L, 1_700_500_000_000L)
            put(1_700_500_000_000L, 0L)
        }
        val notes = LinkedHashMap<LocalDate, String>().apply {
            put(LocalDate(2026, 2, 28), "First note")
            put(LocalDate(2024, 2, 29), "Leap day note")
        }
        val savings = LinkedHashMap<String, Pair<Double, String>>().apply {
            put("Coffee", Pair(4.5, "€"))
            put("Cigarettes", Pair(20.0, "pcs"))
            put("Time", Pair(1.5, TIME_SAVING_UNIT))
        }
        val milestones = LinkedHashSet<Pair<Int, DateTimeUnit>>().apply {
            add(12 to DateTimeUnit.HOUR)
            add(1 to DateTimeUnit.DAY)
            add(2 to DateTimeUnit.WEEK)
            add(3 to DateTimeUnit.MONTH)
            add(1 to DateTimeUnit.YEAR)
        }
        val savingsMeta = LinkedHashMap<String, SavingMeta>().apply {
            put("Coffee", SavingMeta(SavingCategory.MONEY, RatePeriod.DAY, 4.5))
            put("Cigarettes", SavingMeta(SavingCategory.CUSTOM, RatePeriod.WEEK, 140.0))
            put("Time", SavingMeta(SavingCategory.TIME, RatePeriod.MONTH, 45.0))
        }
        val relapseCosts = mutableListOf(
            RelapseCost(1_700_500_000_000L, money = 12.75, minutes = 45L),
            RelapseCost(1_700_600_000_000L, money = 0.0, minutes = 15L)
        )
        val display = DisplaySettings(
            maxUnits = 3,
            smallestUnit = TimeUnitLevel.MINUTES,
            mode = CounterMode.BOTH,
            hiddenButtons = setOf(CardButtons.STOP, CardButtons.DELETE)
        )
        val original = Addiction(
            name = "Full Tracker",
            status = Addiction.Status.Ongoing,
            history = history,
            priority = Addiction.Priority.HIGH,
            dailyNotes = notes,
            timeSaving = LocalTime(1, 30, 15),
            savings = savings,
            milestones = milestones,
            savingsMeta = savingsMeta,
            relapseCosts = relapseCosts,
            display = display
        )

        val encoded = json.encodeToString(AddictionSerializer, original)
        // Legacy keys are read-only and must never be written out.
        assertFalse(encoded.contains("last_relapse"))
        assertFalse(encoded.contains("is_stopped"))

        val decoded = json.decodeFromString(AddictionSerializer, encoded)
        assertEquals(original, decoded)
        assertEquals(history.keys.toList(), decoded.history.keys.toList())
        assertEquals(notes.keys.toList(), decoded.dailyNotes.keys.toList())
        assertEquals(milestones.toList(), decoded.milestones.toList())
    }

    @Test
    fun roundTripSupportsAllStatusesAndPrioritiesInList() {
        val ongoing = Addiction.newInstance("A", 1_600_000_000_000L, Addiction.Priority.HIGH)
        val stopped = Addiction(
            name = "B",
            status = Addiction.Status.Stopped,
            history = linkedMapOf(1_600_000_000_000L to 1_600_086_400_000L),
            priority = Addiction.Priority.MEDIUM,
            dailyNotes = LinkedHashMap(),
            timeSaving = LocalTime(0, 0),
            savings = LinkedHashMap(),
            milestones = LinkedHashSet()
        )
        val future = Addiction.newInstance("C", 4_102_444_800_000L, Addiction.Priority.LOW)

        val list = listOf(ongoing, stopped, future)
        val encoded = json.encodeToString(listSerializer, list)
        val decoded = json.decodeFromString(listSerializer, encoded)
        assertEquals(list, decoded)

        assertEquals(emptyList<Addiction>(), json.decodeFromString(listSerializer, "[]"))
    }

    @Test
    fun emptyJsonObjectUsesDefaultsAndCreatesNonEmptyHistory() {
        val decoded = json.decodeFromString(AddictionSerializer, "{}")
        assertEquals("", decoded.name)
        assertEquals(Addiction.Status.Ongoing, decoded.status)
        assertEquals(Addiction.Priority.MEDIUM, decoded.priority)
        assertEquals(LocalTime(0, 0), decoded.timeSaving)
        assertTrue(decoded.dailyNotes.isEmpty())
        assertTrue(decoded.savings.isEmpty())
        assertTrue(decoded.milestones.isEmpty())
        assertTrue(decoded.savingsMeta.isEmpty())
        assertTrue(decoded.relapseCosts.isEmpty())
        assertEquals(DisplaySettings(), decoded.display)
        assertEquals(1, decoded.history.size)
        assertEquals(0L, decoded.history.values.single())
    }

    @Test
    fun originalAppFormatWithoutNeoKeysDeserializesWithDefaults() {
        val legacyJson = """
            {
              "name": "Smoking",
              "status": "Stopped",
              "history": {"1600000000000": 1600086400000},
              "priority": 0,
              "daily_notes": {"2020-09-13": "Day 1"},
              "time_saving": "00:45",
              "savings": {"Packs": {"first": 8.0, "second": "USD"}},
              "milestones": [{"first": 1, "second": {"type": "DayBased", "days": 7}}]
            }
        """.trimIndent()

        val decoded = json.decodeFromString(AddictionSerializer, legacyJson)
        assertEquals("Smoking", decoded.name)
        assertEquals(Addiction.Status.Stopped, decoded.status)
        assertEquals(Addiction.Priority.HIGH, decoded.priority)
        assertEquals(mapOf(1_600_000_000_000L to 1_600_086_400_000L), decoded.history)
        assertEquals(mapOf(LocalDate(2020, 9, 13) to "Day 1"), decoded.dailyNotes)
        assertEquals(LocalTime(0, 45), decoded.timeSaving)
        assertEquals(Pair(8.0, "USD"), decoded.savings["Packs"])
        assertEquals(setOf<Pair<Int, DateTimeUnit>>(1 to DateTimeUnit.WEEK), decoded.milestones)
        assertTrue(decoded.savingsMeta.isEmpty())
        assertTrue(decoded.relapseCosts.isEmpty())
        assertEquals(DisplaySettings(), decoded.display)
    }

    @Test
    fun legacyLastRelapseInPastProducesOngoingHistory() {
        val pastSeconds = 1_600_000_000L
        val legacyJson = """
            {
              "name": "Legacy Past",
              "priority": 2,
              "last_relapse": {"epochSeconds": $pastSeconds, "nanosecondsOfSecond": 0},
              "is_stopped": false
            }
        """.trimIndent()

        val decoded = json.decodeFromString(AddictionSerializer, legacyJson)
        assertEquals(Addiction.Status.Ongoing, decoded.status)
        assertEquals(Addiction.Priority.LOW, decoded.priority)
        assertEquals(mapOf(pastSeconds * 1000L to 0L), decoded.history)
    }

    @Test
    fun legacyLastRelapseInFutureProducesFutureStatusAndHistory() {
        val futureSeconds = 4_102_444_800L // 2100-01-01T00:00:00Z
        val legacyJson = """
            {
              "name": "Legacy Future",
              "last_relapse": {"epochSeconds": $futureSeconds, "nanosecondsOfSecond": 0}
            }
        """.trimIndent()

        val decoded = json.decodeFromString(AddictionSerializer, legacyJson)
        assertEquals(Addiction.Status.Future, decoded.status)
        assertEquals(mapOf(futureSeconds * 1000L to 0L), decoded.history)
    }

    @Test
    fun legacyLastRelapseWithIsStoppedCreatesZeroLengthFinishedAttempt() {
        val pastSeconds = 1_600_000_000L
        val legacyJson = """
            {
              "name": "Legacy Stopped",
              "last_relapse": {"epochSeconds": $pastSeconds, "nanosecondsOfSecond": 0},
              "is_stopped": true
            }
        """.trimIndent()

        val decoded = json.decodeFromString(AddictionSerializer, legacyJson)
        assertEquals(Addiction.Status.Stopped, decoded.status)
        val expectedMillis = pastSeconds * 1000L
        assertEquals(mapOf(expectedMillis to expectedMillis), decoded.history)
    }

    @Test
    fun emptyHistoryWithStoppedStatusSynthesizesZeroLengthAttempt() {
        val jsonText = """{"name": "Stopped Empty", "status": "Stopped", "history": {}}"""
        val decoded = json.decodeFromString(AddictionSerializer, jsonText)
        assertEquals(Addiction.Status.Stopped, decoded.status)
        assertEquals(1, decoded.history.size)
        val entry = decoded.history.entries.single()
        assertEquals(entry.key, entry.value)
    }

    @Test
    fun outOfRangePriorityFallsBackToMedium() {
        val tooHigh = json.decodeFromString(
            AddictionSerializer,
            """{"name": "A", "history": {"1000": 0}, "priority": 99}"""
        )
        val negative = json.decodeFromString(
            AddictionSerializer,
            """{"name": "B", "history": {"1000": 0}, "priority": -1}"""
        )
        assertEquals(Addiction.Priority.MEDIUM, tooHigh.priority)
        assertEquals(Addiction.Priority.MEDIUM, negative.priority)
    }

    @Test
    fun unknownExtraKeysAndArbitraryKeyOrderAreAccepted() {
        val jsonText = """
            {
              "future_top_level_flag": true,
              "extra_nested": {"a": [1, 2, 3]},
              "display": {"maxUnits": 2, "unknown_display_key": "ignored"},
              "relapse_costs": [{"timeMillis": 5000, "extra": 42}],
              "savings_meta": {"Coffee": {"enteredAmount": 3.5, "extra_meta": "x"}},
              "history": {"1000": 0},
              "name": "Reordered"
            }
        """.trimIndent()

        val decoded = json.decodeFromString(AddictionSerializer, jsonText)
        assertEquals("Reordered", decoded.name)
        assertEquals(DisplaySettings(maxUnits = 2), decoded.display)
        assertEquals(listOf(RelapseCost(timeMillis = 5000L, money = 0.0, minutes = 0L)), decoded.relapseCosts)
        assertEquals(
            SavingMeta(category = SavingCategory.CUSTOM, period = RatePeriod.DAY, enteredAmount = 3.5),
            decoded.savingsMeta["Coffee"]
        )
    }

    @Test
    fun zeroNegativeAndHugeAmountsSurviveRoundTrip() {
        val a = Addiction(
            name = "Extreme",
            status = Addiction.Status.Ongoing,
            history = linkedMapOf(1_000L to 0L),
            priority = Addiction.Priority.MEDIUM,
            dailyNotes = LinkedHashMap(),
            timeSaving = LocalTime(0, 0),
            savings = linkedMapOf(
                "Zero" to Pair(0.0, "€"),
                "Negative" to Pair(-12.5, "€"),
                "Huge" to Pair(1e15, "€")
            ),
            milestones = LinkedHashSet(),
            relapseCosts = mutableListOf(
                RelapseCost(1000L, money = -5.0, minutes = -10L),
                RelapseCost(2000L, money = 1e12, minutes = Long.MAX_VALUE / 2)
            )
        )

        val decoded = json.decodeFromString(
            AddictionSerializer,
            json.encodeToString(AddictionSerializer, a)
        )
        assertEquals(a, decoded)
    }
}
