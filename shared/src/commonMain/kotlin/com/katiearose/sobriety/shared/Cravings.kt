package com.katiearose.sobriety.shared

import kotlinx.serialization.Serializable

/**
 * One logged craving (urge) of an [Addiction], see the craving log in the app.
 *
 * A craving is not a relapse: it is the moment the user wanted to do the addiction. Logging them
 * helps to see patterns (which situations, how strong, how often), which is a common part of
 * relapse prevention.
 *
 * Stored in the `cravings` key of the JSON file (see [AddictionSerializer]); every field has a
 * default so that later versions can add fields without breaking older files.
 *
 * @property timeMillis when the craving happened (epoch milliseconds)
 * @property intensity how strong it was, from [MIN_INTENSITY] to [MAX_INTENSITY]
 * @property trigger what triggered it, free text (for example "stress"); empty if not entered
 * @property note optional free-text note; empty if not entered
 */
@Serializable
data class Craving(
    val timeMillis: Long,
    val intensity: Int = DEFAULT_INTENSITY,
    val trigger: String = "",
    val note: String = ""
) {
    companion object {
        const val MIN_INTENSITY = 1
        const val MAX_INTENSITY = 10
        const val DEFAULT_INTENSITY = 5
    }
}

/**
 * Key numbers of the craving log of one addiction.
 *
 * @property total number of logged cravings
 * @property lastSevenDays cravings in the 7 days before `now` (inclusive of now)
 * @property averageIntensity average intensity of all cravings, or null if there are none
 * @property topTriggers the most frequent triggers, most frequent first (at most 3), each with its
 *   count; triggers are compared without case and surrounding spaces, the shown spelling is the
 *   most recent one
 */
data class CravingSummary(
    val total: Int,
    val lastSevenDays: Int,
    val averageIntensity: Double?,
    val topTriggers: List<Pair<String, Int>>
)

private const val DAY_MILLIS = 24L * 60 * 60 * 1000

/**
 * Adds a craving and keeps the log sorted by time (oldest first), so that cravings entered for a
 * past moment end up at the right place. The intensity is clamped into the valid range.
 */
fun Addiction.logCraving(craving: Craving) {
    val clamped = craving.copy(
        intensity = craving.intensity.coerceIn(Craving.MIN_INTENSITY, Craving.MAX_INTENSITY),
        trigger = craving.trigger.trim(),
        note = craving.note.trim()
    )
    // Insert after every entry with the same or an earlier time (stable for equal times).
    val index = cravings.indexOfFirst { it.timeMillis > clamped.timeMillis }
    if (index < 0) cravings.add(clamped) else cravings.add(index, clamped)
}

/** Removes one craving (the first equal entry). Returns false if it was not found. */
fun Addiction.deleteCraving(craving: Craving): Boolean = cravings.remove(craving)

/** Builds the [CravingSummary] of this addiction at the moment [now] (epoch milliseconds). */
fun Addiction.cravingSummary(now: Long): CravingSummary {
    val weekAgo = now - 7 * DAY_MILLIS
    val lastSevenDays = cravings.count { it.timeMillis in weekAgo..now }
    val average = if (cravings.isEmpty()) null else cravings.map { it.intensity }.average()

    // Group triggers without case; remember the newest spelling for display.
    val counts = LinkedHashMap<String, Int>()
    val spelling = HashMap<String, String>()
    for (craving in cravings.sortedBy { it.timeMillis }) {
        val trimmed = craving.trigger.trim()
        if (trimmed.isEmpty()) continue
        val key = trimmed.lowercase()
        counts[key] = (counts[key] ?: 0) + 1
        spelling[key] = trimmed
    }
    val top = counts.entries
        .sortedByDescending { it.value } // stable: equal counts keep first-seen order
        .take(3)
        .map { spelling.getValue(it.key) to it.value }

    return CravingSummary(cravings.size, lastSevenDays, average, top)
}
