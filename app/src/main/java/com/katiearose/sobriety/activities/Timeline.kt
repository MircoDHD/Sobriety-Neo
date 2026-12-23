package com.katiearose.sobriety.activities

import com.katiearose.sobriety.utils.AppLock
import android.annotation.SuppressLint
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import com.katiearose.sobriety.utils.handleInfoMenuItem
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.katiearose.sobriety.R
import com.katiearose.sobriety.TimelineAdapter
import com.katiearose.sobriety.TimelineAdapterAlt
import com.katiearose.sobriety.databinding.ActivityTimelineBinding
import com.katiearose.sobriety.shared.Addiction
import com.katiearose.sobriety.shared.CacheHandler
import com.katiearose.sobriety.shared.HistoryEditResult
import com.katiearose.sobriety.shared.deleteRelapse
import com.katiearose.sobriety.shared.isEditableRelapse
import com.katiearose.sobriety.shared.moveFirstStart
import com.katiearose.sobriety.shared.moveRelapse
import com.katiearose.sobriety.shared.relapseAt
import com.katiearose.sobriety.utils.DiagnosticsLog
import com.katiearose.sobriety.utils.formatMoment
import com.katiearose.sobriety.utils.historyEditErrorText
import com.katiearose.sobriety.utils.dismissOrphanedMomentPickers
import com.katiearose.sobriety.utils.pickMoment
import com.katiearose.sobriety.utils.write
import com.katiearose.sobriety.utils.applyThemes
import com.katiearose.sobriety.utils.loadAddictionFromIntent
import com.katiearose.sobriety.utils.convertSecondsToString
import com.katiearose.sobriety.utils.getAltTimelinePref
import com.katiearose.sobriety.utils.getSharedPref
import com.katiearose.sobriety.utils.toast

/**
 * "Timeline" screen: the list of all attempts of one addiction (start, end and length), in one of
 * two layouts (see the "alternative timeline" setting). The menu can calculate the average length
 * of attempts that the user picks.
 */
class Timeline : AppCompatActivity() {

    private companion object {
        const val STATE_AVG_DURATION = "state_avg_duration"
    }

    private lateinit var binding: ActivityTimelineBinding
    private lateinit var addiction: Addiction

    override fun onCreate(savedInstanceState: Bundle?) {
        applyThemes()
        super.onCreate(savedInstanceState)
        binding = ActivityTimelineBinding.inflate(layoutInflater)
        setContentView(binding.root)
        dismissOrphanedMomentPickers()
        val useAltTimelinePref = getSharedPref().getAltTimelinePref()
        addiction = loadAddictionFromIntent() ?: run {
            finish()
            return
        }
        binding.timelineNotice.text = getString(R.string.showing_timeline, addiction.name)
        savedInstanceState?.getCharSequence(STATE_AVG_DURATION)?.let { binding.avgDuration.text = it }
        with(binding.timelineList) {
            layoutManager = LinearLayoutManager(this@Timeline)
            setHasFixedSize(true)
            if (!useAltTimelinePref)
                addItemDecoration(DividerItemDecoration(this@Timeline, DividerItemDecoration.VERTICAL))
        }
        showHistory()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (::binding.isInitialized) {
            outState.putCharSequence(STATE_AVG_DURATION, binding.avgDuration.text)
        }
    }

    /**
     * (Re)creates the list from the current history. After an edit the attempts can shift (one
     * more, one less, other numbers), so a fresh adapter is simpler and safer than a diff.
     */
    private fun showHistory() {
        binding.timelineList.adapter = if (getSharedPref().getAltTimelinePref())
            TimelineAdapterAlt(this, addiction, ::showAttemptOptions)
        else TimelineAdapter(addiction, this, ::showAttemptOptions)
    }

    /**
     * Offers the edits that are possible for the attempt at [index] (Sobriety Neo):
     * - first attempt: change when tracking started,
     * - an attempt that began with a relapse: change the time of that relapse, or delete it,
     * - an attempt that began after "Stop" / "start again", or a planned one: explain why not.
     */
    private fun showAttemptOptions(index: Int) {
        val attempts = addiction.history.toList()
        val start = attempts.getOrNull(index)?.first ?: return
        val labels = mutableListOf<String>()
        val actions = mutableListOf<() -> Unit>()

        if (index == 0 && !(addiction.status == Addiction.Status.Future && attempts.size == 1)) {
            labels += getString(R.string.timeline_edit_start_time)
            actions += {
                pickMoment(start, R.string.pick_start_date, R.string.pick_start_time) { picked ->
                    applyEdit(HistoryEdit.MOVE_START, addiction.moveFirstStart(picked, System.currentTimeMillis()))
                }
            }
        } else if (addiction.isEditableRelapse(start)) {
            labels += getString(R.string.timeline_edit_relapse_time)
            actions += {
                pickMoment(start, R.string.pick_relapse_date, R.string.pick_relapse_time) { picked ->
                    applyEdit(HistoryEdit.MOVE_RELAPSE, addiction.moveRelapse(start, picked, System.currentTimeMillis()))
                }
            }
            labels += getString(R.string.timeline_delete_relapse)
            actions += {
                MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.timeline_delete_relapse_title)
                    .setMessage(getString(R.string.timeline_delete_relapse_message, formatMoment(start), index, index + 1))
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.delete) { _, _ ->
                        applyEdit(HistoryEdit.DELETE_RELAPSE, addiction.deleteRelapse(start))
                    }
                    .show().also { AppLock.secureDialog(it) }
            }
        }

        if (labels.isEmpty()) {
            // Nothing can be edited here: a planned start, or a start after "Stop".
            val reason = if (addiction.status == Addiction.Status.Future && index == attempts.lastIndex)
                HistoryEditResult.NOT_RUNNING else HistoryEditResult.NOT_A_RELAPSE
            showMessage(historyEditErrorText(reason))
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.timeline_edit_title, index + 1))
            .setItems(labels.toTypedArray()) { _, which -> actions[which]() }
            .setNegativeButton(android.R.string.cancel, null)
            .show().also { AppLock.secureDialog(it) }
    }

    /** Adds a relapse that the user forgot to log, at a moment they pick. */
    private fun addPastRelapse() {
        pickMoment(System.currentTimeMillis(), R.string.pick_relapse_date, R.string.pick_relapse_time) { picked ->
            val result = addiction.relapseAt(picked, System.currentTimeMillis())
            applyEdit(HistoryEdit.ADD_RELAPSE, result)
            // "Your current streak did not change" only makes sense while there is a streak.
            if (result == HistoryEditResult.OK && addiction.status == Addiction.Status.Ongoing &&
                addiction.history.keys.last() != picked) toast(R.string.relapse_added_to_history)
        }
    }

    /** The kinds of edits, for the diagnostics log. */
    private enum class HistoryEdit { MOVE_START, MOVE_RELAPSE, DELETE_RELAPSE, ADD_RELAPSE }

    /**
     * Saves and shows the history after a successful edit, or explains why it was refused (in
     * that case nothing was changed). Only the kind of edit goes into the diagnostics log, never
     * a date (privacy).
     */
    private fun applyEdit(action: HistoryEdit, result: HistoryEditResult) {
        if (result != HistoryEditResult.OK) {
            showMessage(historyEditErrorText(result))
            return
        }
        CacheHandler(this).write()
        DiagnosticsLog.event("history_edited", "action" to action)
        // An average shown before the edit may no longer be right.
        binding.avgDuration.text = ""
        showHistory()
    }

    private fun showMessage(text: String) {
        MaterialAlertDialogBuilder(this)
            .setMessage(text)
            .setPositiveButton(android.R.string.ok, null)
            .show().also { AppLock.secureDialog(it) }
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menuInflater.inflate(R.menu.menu_timeline, menu)
        return true
    }
    /**
     * Handles the "average duration" menu entry: lets the user tick attempts and shows the
     * average length of the ticked ones.
     */
    @SuppressLint("StringFormatMatches")
    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        // Builds ", 3, 4" for the indices after the first one (the first is written separately).
        fun buildNonZeroIndicesAsString(list: List<Int>): StringBuilder = StringBuilder().apply {
            list.forEachIndexed { index, i ->
                if (index > 0) {
                    append(", ${i + 1}")
                }
            }
        }

        val id = item.itemId
        if (handleInfoMenuItem(id, R.string.timeline, R.string.info_timeline)) return true
        if (id == R.id.add_past_relapse) {
            addPastRelapse()
            return true
        }
        if (id == R.id.calc_avg_duration) {
            // At least two finished attempts are needed to calculate an average.
            if (addiction.history.size == 1 || (addiction.history.size == 2 && addiction.history.values.last() == 0L)) {
                toast(R.string.only_one_attempt)
            } else {
                // The running attempt is not finished, so it can not be part of an average.
                val checked = when (addiction.status) {
                    Addiction.Status.Ongoing,
                    Addiction.Status.Future -> BooleanArray(addiction.history.size - 1)

                    Addiction.Status.Stopped -> BooleanArray(addiction.history.size)
                }
                val items = List(checked.size) { index -> getString(R.string.attempt, index + 1) }.toTypedArray()
                MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.calc_avg_durations)
                    .setMultiChoiceItems(items, checked) { _, which, isChecked -> checked[which] = isChecked }
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(android.R.string.ok) { _, _ ->
                        val indices = checked.mapIndexed { index, b ->
                            if (b) index else -1
                        }.filter { it != -1 }
                        when (indices.size) {
                            0 -> toast(R.string.nothing_is_chosen)
                            1 -> toast(R.string.only_one_attempt_is_chosen)
                            else -> binding.avgDuration.text = StringBuilder(getString(R.string.avg_duration))
                                .append(" ${indices[0] + 1}")
                                .append(buildNonZeroIndicesAsString(indices))
                                .append(": ${convertSecondsToString(addiction.calculateAvgRelapseDuration(indices) / 1000)}")
                        }
                    }
                    .show().also { AppLock.secureDialog(it) }
            }
            return true
        }
        return super.onOptionsItemSelected(item)
    }
}