package com.katiearose.sobriety.shared

import kotlin.math.abs

/*
 * Editing the history of an addiction (Sobriety Neo): log a relapse at a chosen moment, move a
 * past relapse to another moment, delete a past relapse, and change the very first start.
 *
 * How the history looks (see Addiction.history): a map of attempt start -> attempt end, in
 * chronological order. An end of 0 means "still running". A normal relapse closes one attempt
 * and starts the next one at the same moment, so the end of attempt i equals the start of
 * attempt i + 1. After "stop" and a later "start again" there is a gap between two attempts
 * instead; such a restart is not a relapse and can not be moved or deleted here.
 *
 * All functions:
 * - take the current time as a parameter ([nowMillis]) instead of reading the clock, so they are
 *   easy to test and behave the same in every time zone,
 * - check everything first and change nothing when the edit is not allowed; the reason is
 *   returned as a [HistoryEditResult],
 * - keep the history map ordered by time (it is rebuilt in place, the map object stays the same).
 *
 * No data format change: only the existing keys `history` and `relapse_costs` are touched.
 */

/** Outcome of a history edit. Everything except [OK] means: nothing was changed. */
enum class HistoryEditResult {
    /** The edit was applied. */
    OK,

    /** The chosen moment lies in the future. */
    IN_FUTURE,

    /** The chosen moment lies before the first start of the history. */
    BEFORE_FIRST_START,

    /** The chosen moment lies in a time when the addiction was stopped (between two attempts). */
    IN_STOPPED_TIME,

    /** Another relapse or start already happens at exactly this moment. */
    SAME_TIME,

    /** The new moment would jump over the previous relapse (or the start). */
    BEFORE_PREVIOUS,

    /** The new moment would jump over the next relapse (or the end of the attempt). */
    AFTER_NEXT,

    /** Only possible while the addiction is running ([Addiction.Status.Ongoing]). */
    NOT_RUNNING,

    /** The given moment is not a relapse that can be edited (for example a restart after stop). */
    NOT_A_RELAPSE,
}

/**
 * How far apart (in milliseconds) a stored [RelapseCost] may be from its relapse and still belong
 * to it. Older versions read the clock several times while logging one relapse, so the stored
 * cost time can be a few milliseconds off the history entry.
 */
private const val COST_MATCH_TOLERANCE_MILLIS = 2_000L

/**
 * True if an attempt that ended at [previousEnd] and the next one that started at [nextStart] are
 * connected by a relapse (and not separated by stopped time). Older versions read the clock
 * several times while logging one relapse, so the two values can be a few milliseconds apart;
 * anything within [COST_MATCH_TOLERANCE_MILLIS] counts as the same moment.
 */
fun isRelapseBoundary(previousEnd: Long, nextStart: Long): Boolean =
    previousEnd != 0L && nextStart - previousEnd in 0..COST_MATCH_TOLERANCE_MILLIS

/** The history as a list of (start, end) pairs, in order. */
private fun Addiction.attempts(): List<Pair<Long, Long>> = history.toList()

/** Replaces the history with [attempts], keeping the same map object (and its order). */
private fun Addiction.replaceHistory(attempts: List<Pair<Long, Long>>) {
    history.clear()
    attempts.forEach { (start, end) -> history[start] = end }
}

/** Index of the attempt that starts at [startMillis], or -1. */
private fun Addiction.indexOfStart(startMillis: Long): Int =
    attempts().indexOfFirst { it.first == startMillis }

/**
 * True if the attempt starting at [startMillis] began with a relapse that can be edited: it is
 * not the first attempt, it directly follows the previous attempt (no stopped time in between),
 * and it is not a planned attempt that has not started yet.
 */
fun Addiction.isEditableRelapse(startMillis: Long): Boolean {
    val list = attempts()
    val index = list.indexOfFirst { it.first == startMillis }
    if (index < 1) return false
    // A waiting (future) last attempt is a plan, not a relapse.
    if (status == Addiction.Status.Future && index == list.lastIndex) return false
    return isRelapseBoundary(list[index - 1].second, startMillis)
}

/**
 * Logs a relapse that happened at [timeMillis] instead of "now".
 *
 * - Inside the running attempt: the running attempt ends at [timeMillis] and a new one starts
 *   there (the counter restarts from that moment).
 * - Inside an older, finished attempt ("I forgot to log it last week"): that attempt is split
 *   into two at [timeMillis]. The running attempt and the counter do not change.
 *
 * This works for every status: a stopped addiction can still get relapses inside its finished
 * attempts, and the waiting attempt of a [Addiction.Status.Future] addiction lies after "now", so
 * it can never be split (the moment would be in the future).
 *
 * @param nowMillis the current time; [timeMillis] must not be later
 * @param cost optional money / time spent; stored with [timeMillis] if one of them is above 0
 */
fun Addiction.relapseAt(timeMillis: Long, nowMillis: Long, cost: RelapseCost? = null): HistoryEditResult {
    if (timeMillis > nowMillis) return HistoryEditResult.IN_FUTURE
    val list = attempts()
    if (list.isEmpty() || timeMillis < list.first().first) return HistoryEditResult.BEFORE_FIRST_START
    if (list.any { it.first == timeMillis }) return HistoryEditResult.SAME_TIME

    // Find the attempt that contains the moment. The running attempt (end 0) lasts until now.
    val waitingIndex = if (status == Addiction.Status.Future) list.lastIndex else -1
    val index = list.indices.indexOfFirst { i ->
        val (start, end) = list[i]
        // A waiting (planned) attempt has not started, even if its time has just passed and
        // activateIfDue() has not run yet: it can not contain a relapse.
        i != waitingIndex &&
            start < timeMillis && (if (end == 0L) timeMillis <= nowMillis else timeMillis < end)
    }
    if (index == -1) {
        // Exactly at the end of an attempt that is followed by stopped time, or inside a gap.
        return HistoryEditResult.IN_STOPPED_TIME
    }

    val (start, end) = list[index]
    val newList = list.toMutableList()
    newList[index] = start to timeMillis
    newList.add(index + 1, timeMillis to end)
    replaceHistory(newList)

    if (cost != null && (cost.money > 0.0 || cost.minutes > 0L)) {
        relapseCosts.add(cost.copy(timeMillis = timeMillis))
    }
    return HistoryEditResult.OK
}

/**
 * Moves the relapse at [oldMillis] to [newMillis]. The attempt before it gets longer or shorter
 * and the attempt after it starts at the new moment. Money / time spent that was stored with
 * this relapse moves along.
 *
 * The new moment must stay between the previous relapse (or start) and the next relapse (or the
 * end of the attempt, or now for the running attempt), so the order of the history never changes.
 */
fun Addiction.moveRelapse(oldMillis: Long, newMillis: Long, nowMillis: Long): HistoryEditResult {
    if (!isEditableRelapse(oldMillis)) return HistoryEditResult.NOT_A_RELAPSE
    if (newMillis == oldMillis) return HistoryEditResult.OK
    if (newMillis > nowMillis) return HistoryEditResult.IN_FUTURE
    val list = attempts()
    val index = indexOfStart(oldMillis)
    val previousStart = list[index - 1].first
    val end = list[index].second
    if (newMillis == previousStart || newMillis == end) return HistoryEditResult.SAME_TIME
    if (newMillis < previousStart) return HistoryEditResult.BEFORE_PREVIOUS
    // A running attempt is limited by "now" (checked above), a finished one by its end.
    if (end != 0L && newMillis > end) return HistoryEditResult.AFTER_NEXT

    val newList = list.toMutableList()
    newList[index - 1] = previousStart to newMillis
    newList[index] = newMillis to end
    replaceHistory(newList)
    moveCosts(oldMillis, newMillis, list.map { it.first })
    return HistoryEditResult.OK
}

/**
 * Deletes the relapse at [relapseMillis]: the attempt before it and the attempt after it become
 * one attempt. Money / time spent that was stored with this relapse is deleted as well.
 */
fun Addiction.deleteRelapse(relapseMillis: Long): HistoryEditResult {
    if (!isEditableRelapse(relapseMillis)) return HistoryEditResult.NOT_A_RELAPSE
    val list = attempts()
    val index = indexOfStart(relapseMillis)
    val newList = list.toMutableList()
    // The previous attempt now lasts until the end of the deleted one (0 if that was running).
    newList[index - 1] = list[index - 1].first to list[index].second
    newList.removeAt(index)
    replaceHistory(newList)
    relapseCosts.removeAll { belongsTo(it, relapseMillis, list.map { a -> a.first }) }
    return HistoryEditResult.OK
}

/**
 * Changes the very first start of the history (when tracking began). It must stay before the end
 * of the first attempt, or before now if the first attempt is still running. A waiting (future)
 * addiction is changed by creating it again, not here.
 */
fun Addiction.moveFirstStart(newMillis: Long, nowMillis: Long): HistoryEditResult {
    val list = attempts()
    if (list.isEmpty()) return HistoryEditResult.NOT_A_RELAPSE
    // Only the planned attempt itself can not be changed here; older finished ones can.
    if (status == Addiction.Status.Future && list.size == 1) return HistoryEditResult.NOT_RUNNING
    val (start, end) = list.first()
    if (newMillis == start) return HistoryEditResult.OK
    if (newMillis > nowMillis) return HistoryEditResult.IN_FUTURE
    if (newMillis == end) return HistoryEditResult.SAME_TIME
    if (end != 0L && newMillis > end) return HistoryEditResult.AFTER_NEXT

    val newList = list.toMutableList()
    newList[0] = newMillis to end
    replaceHistory(newList)
    return HistoryEditResult.OK
}

/**
 * Moves the relapse costs that belong to the relapse at [oldMillis] to [newMillis].
 * [starts] are the attempt starts as they were BEFORE the move.
 */
private fun Addiction.moveCosts(oldMillis: Long, newMillis: Long, starts: List<Long>) {
    for (i in relapseCosts.indices) {
        if (belongsTo(relapseCosts[i], oldMillis, starts)) {
            relapseCosts[i] = relapseCosts[i].copy(timeMillis = newMillis)
        }
    }
}

/**
 * True if [cost] was stored with the relapse at [relapseMillis]: it lies within the tolerance AND
 * no other attempt start ([starts]) is at least as close. Without the second rule, two relapses
 * logged within two seconds of each other could take each other's costs.
 */
private fun belongsTo(cost: RelapseCost, relapseMillis: Long, starts: List<Long>): Boolean {
    val distance = abs(cost.timeMillis - relapseMillis)
    if (distance > COST_MATCH_TOLERANCE_MILLIS) return false
    return starts.none { it != relapseMillis && abs(cost.timeMillis - it) <= distance }
}
