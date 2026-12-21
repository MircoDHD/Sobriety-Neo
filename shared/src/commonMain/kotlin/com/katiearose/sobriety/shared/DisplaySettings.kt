package com.katiearose.sobriety.shared

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import kotlinx.serialization.Serializable
import kotlin.time.Instant

/*
 * Per-tracker display options of Sobriety Neo (stored in Addiction.display).
 *
 * They only change how the time is SHOWN. The time is always tracked to the millisecond.
 */

/** The units of the counter, from the largest to the smallest. The order matters. */
@Serializable
enum class TimeUnitLevel {
    YEARS, MONTHS, WEEKS, DAYS, HOURS, MINUTES, SECONDS
}

/** What the card on the main screen shows as its main information. */
@Serializable
enum class CounterMode {
    /** Time since the last relapse (the classic counter). */
    COUNTER,

    /** Countdown to the next milestone. */
    MILESTONE,

    /** Both, the counter first. */
    BOTH
}

/** Keys of the card buttons that can be hidden in the new UI (the relapse button can not). */
object CardButtons {
    const val TIMELINE = "timeline"
    const val NOTES = "notes"
    const val SAVINGS = "savings"
    const val MILESTONES = "milestones"
    const val STOP = "stop"
    const val DELETE = "delete"

    /** The display options of the card; can not be hidden, but can be the quick action. */
    const val OPTIONS = "options"

    /** All hideable buttons, in the order they appear on the card. */
    val ALL = listOf(TIMELINE, NOTES, SAVINGS, MILESTONES, STOP, DELETE)

    /** Actions that can be put on the card as quick access (deleting is never one of them). */
    val QUICK = listOf(TIMELINE, NOTES, SAVINGS, MILESTONES, OPTIONS, STOP)
}

/**
 * @property maxUnits how many units are shown at most, counted from the largest unit that is not
 *   zero (0 = no limit). Example: 1 shows only "2 years" or, below one year, only "5 months".
 * @property smallestUnit units smaller than this are hidden (e.g. MINUTES hides the seconds)
 * @property mode counter, countdown to the next milestone, or both
 * @property hiddenButtons keys from [CardButtons] that are not shown on the card (new UI only)
 * @property largestUnit the largest unit used; everything above it is counted in this unit.
 *   YEARS (the default) is the normal calendar counter. DAYS shows "45 days" instead of
 *   "1 month 2 weeks 1 day", HOURS shows "1083 hours", and so on. Added later (Sobriety Neo
 *   roadmap "show the streak in different ways"); older files without it read as YEARS.
 * @property quickAction key from [CardButtons.QUICK] shown as a chip between "More" and "Relapse"
 *   on the card (new UI only); null = none. Added later; older files without it read as null.
 */
@Serializable
data class DisplaySettings(
    val maxUnits: Int = 0,
    val smallestUnit: TimeUnitLevel = TimeUnitLevel.SECONDS,
    val mode: CounterMode = CounterMode.COUNTER,
    val hiddenButtons: Set<String> = emptySet(),
    val largestUnit: TimeUnitLevel = TimeUnitLevel.YEARS,
    // Appended at the end only (data compatibility, see AddictionSerializer).
    val quickAction: String? = null
) {
    /**
     * The smallest unit that is really used: never larger than [largestUnit] (with largest DAYS
     * and smallest MONTHS the days are shown). Use it for texts like "less than 1 day".
     */
    val effectiveSmallestUnit: TimeUnitLevel
        get() = if (smallestUnit.ordinal < largestUnit.ordinal) largestUnit else smallestUnit

    /** True if the time is shown completely, as in the original app. */
    val showsEverything: Boolean
        get() = maxUnits <= 0 && smallestUnit == TimeUnitLevel.SECONDS && largestUnit == TimeUnitLevel.YEARS
}

/** The value of each unit, in the order of [TimeUnitLevel]. */
fun ElapsedTime.unitValues(): List<Pair<TimeUnitLevel, Int>> = listOf(
    TimeUnitLevel.YEARS to years,
    TimeUnitLevel.MONTHS to months,
    TimeUnitLevel.WEEKS to weeks,
    TimeUnitLevel.DAYS to days,
    TimeUnitLevel.HOURS to hours,
    TimeUnitLevel.MINUTES to minutes,
    TimeUnitLevel.SECONDS to seconds
)

/**
 * The units that should be shown for this elapsed time.
 *
 * 1. Start at the largest unit that is not zero.
 * 2. Take the units down to [DisplaySettings.smallestUnit], at most [DisplaySettings.maxUnits].
 * 3. Leave out units that are zero ("1 year 3 days" instead of "1 year 0 months 0 weeks 3 days").
 *
 * @return the units to show, or an empty list if everything that may be shown is zero
 *   (e.g. smallest unit "years" and less than one year has passed); the UI then shows
 *   "less than 1 year".
 */
fun ElapsedTime.visibleUnits(settings: DisplaySettings): List<Pair<TimeUnitLevel, Int>> =
    unitValues().visibleUnits(settings)

/**
 * Same as [ElapsedTime.visibleUnits], for unit values that were already calculated (for example by
 * [unitValuesUpTo]). The values must be in the order of [TimeUnitLevel], largest first.
 * A smallest unit that is larger than the first unit of the list counts as that first unit, so a
 * contradicting setting (e.g. largest DAYS, smallest MONTHS) still shows the days.
 */
fun List<Pair<TimeUnitLevel, Int>>.visibleUnits(settings: DisplaySettings): List<Pair<TimeUnitLevel, Int>> {
    val all = this
    if (all.isEmpty()) return emptyList()
    val smallest = (settings.smallestUnit.ordinal - all.first().first.ordinal)
        .coerceIn(0, all.lastIndex)
    val first = all.indexOfFirst { it.second != 0 }
    if (first == -1 || first > smallest) return emptyList()
    var window = all.subList(first, smallest + 1)
    if (settings.maxUnits > 0) window = window.take(settings.maxUnits)
    return window.filter { it.second != 0 }
}

private const val MILLIS_PER_SECOND = 1000L
private const val MILLIS_PER_MINUTE = 60 * MILLIS_PER_SECOND
private const val MILLIS_PER_HOUR = 60 * MILLIS_PER_MINUTE

/**
 * The time between two moments split into units, where [largest] is the largest unit: everything
 * above it is counted in it. YEARS gives the normal calendar counter ([ElapsedTime.unitValues]).
 *
 * - MONTHS: years are counted as 12 months each.
 * - WEEKS / DAYS: calendar days in [timeZone] (a day across a daylight saving change is still one
 *   day, like the normal counter), then hours, minutes and seconds of the rest.
 * - HOURS / MINUTES / SECONDS: real elapsed time.
 *
 * @return the values from [largest] down to seconds, in the order of [TimeUnitLevel]; all zero if
 *   [endMillis] is not after [startMillis]
 */
fun unitValuesUpTo(
    startMillis: Long,
    endMillis: Long,
    largest: TimeUnitLevel,
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
): List<Pair<TimeUnitLevel, Int>> {
    val levels = TimeUnitLevel.values().filter { it.ordinal >= largest.ordinal }
    if (endMillis <= startMillis) return levels.map { it to 0 }
    val elapsed = ElapsedTime.between(startMillis, endMillis, timeZone)
    return when (largest) {
        TimeUnitLevel.YEARS -> elapsed.unitValues()
        TimeUnitLevel.MONTHS -> listOf(TimeUnitLevel.MONTHS to elapsed.years * 12 + elapsed.months) +
            elapsed.unitValues().drop(2)
        TimeUnitLevel.WEEKS, TimeUnitLevel.DAYS -> {
            val start = Instant.fromEpochMilliseconds(startMillis)
            val end = Instant.fromEpochMilliseconds(endMillis)
            var days = start.daysUntil(end, timeZone)
            var rest = endMillis - start.plus(days, DateTimeUnit.DAY, timeZone).toEpochMilliseconds()
            // On the day the clocks go back a calendar day has 25 hours; never show "24 hours".
            if (rest >= 24 * MILLIS_PER_HOUR) { days += 1; rest -= 24 * MILLIS_PER_HOUR }
            val clock = listOf(
                TimeUnitLevel.HOURS to (rest / MILLIS_PER_HOUR).toInt(),
                TimeUnitLevel.MINUTES to (rest % MILLIS_PER_HOUR / MILLIS_PER_MINUTE).toInt(),
                TimeUnitLevel.SECONDS to (rest % MILLIS_PER_MINUTE / MILLIS_PER_SECOND).toInt(),
            )
            if (largest == TimeUnitLevel.WEEKS)
                listOf(TimeUnitLevel.WEEKS to days / 7, TimeUnitLevel.DAYS to days % 7) + clock
            else listOf(TimeUnitLevel.DAYS to days) + clock
        }
        TimeUnitLevel.HOURS, TimeUnitLevel.MINUTES, TimeUnitLevel.SECONDS -> {
            val total = endMillis - startMillis
            val all = listOf(
                TimeUnitLevel.HOURS to total / MILLIS_PER_HOUR,
                TimeUnitLevel.MINUTES to total % MILLIS_PER_HOUR / MILLIS_PER_MINUTE,
                TimeUnitLevel.SECONDS to total % MILLIS_PER_MINUTE / MILLIS_PER_SECOND,
            )
            // Fold the units above the largest one into it (e.g. minutes = hours * 60 + minutes).
            when (largest) {
                TimeUnitLevel.HOURS -> all
                TimeUnitLevel.MINUTES -> listOf(
                    TimeUnitLevel.MINUTES to total / MILLIS_PER_MINUTE,
                    TimeUnitLevel.SECONDS to total % MILLIS_PER_MINUTE / MILLIS_PER_SECOND
                )
                else -> listOf(TimeUnitLevel.SECONDS to total / MILLIS_PER_SECOND)
            }.map { (level, value) -> level to value.coerceAtMost(Int.MAX_VALUE.toLong()).toInt() }
        }
    }
}

/**
 * The next milestone that has not been reached yet, with its goal time.
 *
 * @return (milestone, goal in epoch milliseconds), or null if there is none left
 */
fun Addiction.nextMilestone(nowMillis: Long): Pair<Pair<Int, DateTimeUnit>, Long>? =
    milestones
        .map { it to milestoneGoalMillis(it) }
        .filter { it.second > nowMillis && it.second != Long.MAX_VALUE }
        .minByOrNull { it.second }

/**
 * The milestones of the running attempt that were reached after [fromExclusive] and not later
 * than [toInclusive], with their goal times, the earliest first. Used for the milestone
 * notifications: the app checks the time since its last check. A stopped or waiting entry
 * reaches no milestones.
 */
fun Addiction.milestonesReachedBetween(
    fromExclusive: Long,
    toInclusive: Long
): List<Pair<Pair<Int, DateTimeUnit>, Long>> {
    if (status != Addiction.Status.Ongoing || toInclusive <= fromExclusive) return emptyList()
    return milestones
        .map { it to milestoneGoalMillis(it) }
        .filter { it.second != Long.MAX_VALUE && it.second > fromExclusive && it.second <= toInclusive }
        .sortedBy { it.second }
}
