package com.katiearose.sobriety.shared

import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/*
 * Healthy habits (Sobriety Neo): things the user wants to do regularly because they are good for
 * them (going for a run, meditating, calling a friend) and that may help against cravings.
 *
 * They are a module of their own: they live in their OWN file (`Habits.json`, see HabitFile in
 * androidMain) with its own format version. The main file (`Sobriety.cache`, see
 * [AddictionSerializer]) knows nothing about them and does not change.
 *
 * Rules for the format (every user's data depends on it):
 *  - never rename or remove a key, only add new ones, always with a default value,
 *  - unknown keys and unknown enum values are tolerated when reading (see [HabitJson]),
 *  - other things are referenced by a stable id, never by a name (see [EntryRef]).
 *
 * All classes are immutable; a change makes a new copy (functions in HabitEdit.kt).
 * The calculations are in HabitStats.kt and HabitInsights.kt.
 */

/** Reader and writer of the habits section: tolerant when reading, complete when writing. */
val HabitJson = Json {
    ignoreUnknownKeys = true
    // A value this version does not know (e.g. a new kind of schedule) becomes the default.
    coerceInputValues = true
    encodeDefaults = true
}

/**
 * The whole content of the habits file.
 *
 * @property version format version of this section, for later changes that need a conversion
 * @property habits all habits, in the order the user sees them
 * @property entries the entries (addictions) that habits refer to, see [EntryRef]
 */
@Serializable
data class HabitData(
    val version: Int = CURRENT_VERSION,
    val habits: List<Habit> = emptyList(),
    val entries: List<EntryRef> = emptyList()
) {
    companion object {
        const val CURRENT_VERSION = 1
    }

    /** Nothing worth saving: such a backup is written without a habits section. */
    val isEmpty: Boolean get() = habits.isEmpty()

    fun habit(id: String): Habit? = habits.firstOrNull { it.id == id }
}

/**
 * Stable id of an entry (addiction) of the main file.
 *
 * Entries only have their unique name there, and that file must stay as it is. So this module
 * keeps its own list "id -> name". Habits and ratings only ever store the [id]; the name is in
 * this one place, so a renamed entry (it can get a new name during an import) needs one change.
 */
@Serializable
data class EntryRef(val id: String, val name: String)

/**
 * One healthy habit.
 *
 * @property id stable id, never shown and never changed
 * @property symbol an emoji shown next to the name
 * @property schedule how often the user wants to do it
 * @property target amount per day that counts as done (e.g. 30), or null for a yes / no habit
 * @property unit unit of [target], free text such as "min"; empty for a yes / no habit
 * @property reminderMinute time of the daily reminder in minutes after midnight, null = none
 * @property createdOn the day the habit was added; statistics start here or at an earlier mark
 * @property archived hidden from "today" and without reminder, all data is kept
 * @property helpsWith ids ([EntryRef.id]) of the entries this habit is meant to help with
 * @property days what happened on each day; a day that is missing here was not marked
 * @property ratings how well the habit helped against cravings, oldest first
 */
@Serializable
data class Habit(
    val id: String,
    val name: String,
    val symbol: String = DEFAULT_SYMBOL,
    val schedule: HabitSchedule = HabitSchedule(),
    val target: Double? = null,
    val unit: String = "",
    @SerialName("reminder_minute") val reminderMinute: Int? = null,
    @SerialName("created_on") val createdOn: LocalDate,
    val archived: Boolean = false,
    @SerialName("helps_with") val helpsWith: List<String> = emptyList(),
    val days: Map<LocalDate, HabitDay> = emptyMap(),
    val ratings: List<HabitRating> = emptyList()
) {
    /** True for habits with an amount ("30 min"), false for yes / no habits. */
    val isMeasured: Boolean get() = target != null

    /** Whether [date] counts as done: marked, not skipped and (if measured) the target reached. */
    fun isDone(date: LocalDate): Boolean = days[date]?.isDone == true

    fun isSkipped(date: LocalDate): Boolean = days[date]?.skipped == true

    companion object {
        const val DEFAULT_SYMBOL = "🌱"
        const val MAX_NAME_LENGTH = 60
        const val MAX_UNIT_LENGTH = 12
        const val MAX_AMOUNT = 100_000.0
    }
}

/** The kinds of [HabitSchedule]. The names are stored in the file, never rename them. */
@Serializable
enum class HabitFrequency { DAILY, WEEKDAYS, TIMES_PER_WEEK, EVERY_N_DAYS }

/**
 * How often a habit should be done. Applies to the whole history, also when it is changed later.
 *
 * @property weekdays only for [HabitFrequency.WEEKDAYS]: ISO day numbers, 1 = Monday ... 7 = Sunday
 * @property count for [HabitFrequency.TIMES_PER_WEEK] the times in any 7 days (1-7), for
 *   [HabitFrequency.EVERY_N_DAYS] the length of the interval (2-[MAX_INTERVAL])
 */
@Serializable
data class HabitSchedule(
    val frequency: HabitFrequency = HabitFrequency.DAILY,
    val weekdays: Set<Int> = emptySet(),
    val count: Int = 1
) {
    companion object {
        const val MAX_INTERVAL = 30
    }

    /** The same schedule with every value in its valid range (a file may be edited by hand). */
    fun normalized(): HabitSchedule = when (frequency) {
        HabitFrequency.DAILY -> HabitSchedule()
        HabitFrequency.WEEKDAYS -> {
            val valid = weekdays.filter { it in 1..7 }.toSet()
            // No day or every day is simply "daily".
            if (valid.isEmpty() || valid.size == 7) HabitSchedule() else copy(weekdays = valid, count = 1)
        }
        HabitFrequency.TIMES_PER_WEEK ->
            if (count >= 7) HabitSchedule() else copy(weekdays = emptySet(), count = count.coerceAtLeast(1))
        HabitFrequency.EVERY_N_DAYS ->
            if (count <= 1) HabitSchedule() else copy(weekdays = emptySet(), count = count.coerceAtMost(MAX_INTERVAL))
    }
}

/**
 * The mark of one day.
 *
 * @property skipped left out on purpose (ill, on holiday): neither good nor bad for the statistics
 * @property amount how much was done; 1 for a yes / no habit
 * @property goal the target when the day was marked; 1 for a yes / no habit. Kept per day, so a new
 *   target (say 30 instead of 20 minutes) never turns days that were done into missed ones.
 */
@Serializable
data class HabitDay(val skipped: Boolean = false, val amount: Double = 1.0, val goal: Double = 1.0) {
    val isDone: Boolean get() = !skipped && amount >= goal
}

/** How well a habit helped against a craving. The names are stored in the file. */
@Serializable
enum class HabitHelp { NOT, A_BIT, A_LOT, UNSURE }

/**
 * One answer to "did it help against the craving?".
 *
 * @property timeMillis when it was rated (epoch milliseconds)
 * @property entryId the entry the craving was about ([EntryRef.id])
 * @property inCraving true if the habit was picked on "Help now", i.e. as a reaction to a craving,
 *   false for a rating after a normal check-off. Kept apart because habits that are used in hard
 *   moments would otherwise look as if they went along with hard moments.
 */
@Serializable
data class HabitRating(
    @SerialName("time") val timeMillis: Long,
    @SerialName("entry") val entryId: String,
    val help: HabitHelp = HabitHelp.UNSURE,
    @SerialName("in_craving") val inCraving: Boolean = false
)

/** A new random id for a habit or an [EntryRef]. */
@OptIn(ExperimentalUuidApi::class)
fun newHabitId(): String = Uuid.random().toString()
