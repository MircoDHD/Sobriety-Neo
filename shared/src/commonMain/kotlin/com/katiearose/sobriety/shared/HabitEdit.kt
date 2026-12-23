package com.katiearose.sobriety.shared

import kotlinx.datetime.LocalDate

/*
 * Changes to the healthy habits (see Habit.kt). Everything here is a pure function that returns
 * a new object, so it can be tested without Android; the app saves the result.
 */

// --- Days of one habit --------------------------------------------------------------------------

/** Marks [date] as done; for a measured habit with [amount] (default: exactly the target). */
fun Habit.withDone(date: LocalDate, amount: Double = target ?: 1.0): Habit =
    copy(days = days + (date to HabitDay(amount = amount.coerceIn(0.0, Habit.MAX_AMOUNT), goal = target ?: 1.0)))

/** Marks [date] as skipped on purpose. */
fun Habit.withSkipped(date: LocalDate): Habit = copy(days = days + (date to HabitDay(skipped = true, amount = 0.0)))

/** Removes the mark of [date]. */
fun Habit.withoutMark(date: LocalDate): Habit = copy(days = days - date)

/**
 * The next state when the user taps a day of a yes / no habit in the calendar:
 * not marked -> done -> skipped -> not marked.
 */
fun Habit.withNextMark(date: LocalDate): Habit = when {
    isSkipped(date) -> withoutMark(date)
    isDone(date) -> withSkipped(date)
    else -> withDone(date)
}

// --- The list -----------------------------------------------------------------------------------

/** Adds [habit], or replaces the one with the same id (its place in the list stays). */
fun HabitData.withHabit(habit: Habit): HabitData =
    if (habit(habit.id) == null) copy(habits = habits + habit)
    else copy(habits = habits.map { if (it.id == habit.id) habit else it })

/** Removes a habit with all its data, and references that nothing uses any more. */
fun HabitData.withoutHabit(id: String): HabitData =
    copy(habits = habits.filter { it.id != id }).withoutUnusedEntries()

// --- References to entries -----------------------------------------------------------------------

/** The id of the entry called [name], or null if no habit has referred to it yet. */
fun HabitData.entryId(name: String): String? = entries.firstOrNull { it.name == name }?.id

/** The current name of the entry with this id, or null if the reference is not known. */
fun HabitData.entryName(id: String): String? = entries.firstOrNull { it.id == id }?.name

/**
 * Makes sure the entry called [name] has an id.
 *
 * @return the data (changed only if a new id was needed) and the id
 */
fun HabitData.withEntry(name: String, newId: () -> String = ::newHabitId): Pair<HabitData, String> {
    entryId(name)?.let { return this to it }
    val ref = EntryRef(newId(), name)
    return copy(entries = entries + ref) to ref.id
}

/**
 * The entry called [name] was deleted: forgets its id, and the ratings about
 * it. The habits themselves and their marks stay. A later entry with the same name is a new one.
 */
fun HabitData.withoutEntry(name: String): HabitData {
    val id = entryId(name) ?: return this
    return copy(
        entries = entries.filter { it.id != id },
        habits = habits.map { habit ->
            habit.copy(ratings = habit.ratings.filter { it.entryId != id })
        }
    )
}

/**
 * Saves the answers to "did it help against a craving?" for one habit, one per entry.
 *
 * @param answers name of the entry -> answer; null = not answered
 * @param replaces which ratings the answers take the place of, e.g. those of today, so an answer
 *   can be corrected. Only for the entries in [answers]; nothing by default.
 */
fun HabitData.withRatings(
    habitId: String,
    answers: Map<String, HabitHelp?>,
    timeMillis: Long,
    inCraving: Boolean,
    newId: () -> String = ::newHabitId,
    replaces: (HabitRating) -> Boolean = { false }
): HabitData {
    var result = this
    val new = answers.mapNotNull { (name, help) ->
        val (changed, id) = result.withEntry(name, newId)
        result = changed
        help?.let { HabitRating(timeMillis, id, it, inCraving) }
    }
    val habit = result.habit(habitId) ?: return this
    val asked = answers.keys.mapNotNull { result.entryId(it) }.toSet()
    val kept = habit.ratings.filterNot { it.entryId in asked && replaces(it) }
    return result.withHabit(habit.copy(ratings = kept + new)).withoutUnusedEntries()
}

/** Drops ids that no habit uses, so the list does not grow for ever. */
private fun HabitData.withoutUnusedEntries(): HabitData {
    val used = habits.flatMap { h -> h.ratings.map { it.entryId } }.toSet()
    return copy(entries = entries.filter { it.id in used })
}

// --- Reading and importing ------------------------------------------------------------------------

/**
 * Repairs what a damaged or hand-edited file could contain, so the rest of the app can rely on
 * it: valid schedules, amounts and times, unique ids, and no reference to an unknown entry.
 */
fun HabitData.normalized(): HabitData {
    val refs = entries.filter { it.id.isNotBlank() && it.name.isNotBlank() }.distinctBy { it.id }.distinctBy { it.name }
    val known = refs.map { it.id }.toSet()
    return copy(
        version = HabitData.CURRENT_VERSION,
        entries = refs,
        habits = habits.filter { it.id.isNotBlank() }.distinctBy { it.id }.map { habit ->
            habit.copy(
                name = habit.name.trim().take(Habit.MAX_NAME_LENGTH),
                schedule = habit.schedule.normalized(),
                target = habit.target?.takeIf { it.isFinite() && it > 0.0 }?.coerceAtMost(Habit.MAX_AMOUNT),
                reminderMinute = habit.reminderMinute?.takeIf { it in 0 until 24 * 60 },
                ratings = habit.ratings.filter { it.entryId in known }.sortedBy { it.timeMillis },
                days = habit.days.mapValues { (_, day) ->
                    day.copy(
                        amount = day.amount.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0,
                        goal = day.goal.takeIf { it.isFinite() && it > 0.0 } ?: 1.0
                    )
                }
            )
        }
    )
}

/**
 * Adds the habits of an imported backup to this data. Nothing that is already here is changed or
 * lost:
 *  - a habit that is not here yet is added,
 *  - a habit with the same id (the same backup, or an older one of this phone) is completed: days
 *    that are not marked here and unknown ratings are added, everything else stays as it is.
 *
 * Imported entries may have got a new name ("Smoking" becomes "Smoking (2)" if that name was
 * taken), so the references are translated: old id -> old name -> new name -> id here.
 *
 * @param newNames name in the backup -> name in the app, for every imported entry
 */
fun HabitData.withImported(
    imported: HabitData,
    newNames: Map<String, String>,
    newId: () -> String = ::newHabitId
): HabitData {
    val source = imported.normalized()
    var result = this
    // Imported id -> id in this data. References to entries that are not in the backup are dropped.
    val ids = HashMap<String, String>()
    for (ref in source.entries) {
        val name = newNames[ref.name] ?: continue
        val (changed, id) = result.withEntry(name, newId)
        result = changed
        ids[ref.id] = id
    }
    for (habit in source.habits) {
        val translated = habit.copy(
            ratings = habit.ratings.mapNotNull { r -> ids[r.entryId]?.let { r.copy(entryId = it) } }
        )
        val existing = result.habit(habit.id)
        result = result.withHabit(
            if (existing == null) translated
            else existing.copy(
                createdOn = minOf(existing.createdOn, translated.createdOn),
                // The right side wins in a map sum, so what is already here comes last.
                days = translated.days + existing.days,
                ratings = (existing.ratings + translated.ratings).distinct().sortedBy { it.timeMillis }
            )
        )
    }
    return result.withoutUnusedEntries()
}
