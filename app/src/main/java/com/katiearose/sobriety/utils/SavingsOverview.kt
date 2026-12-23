package com.katiearose.sobriety.utils

import android.animation.Animator
import android.view.LayoutInflater
import android.widget.LinearLayout
import androidx.core.view.children
import androidx.core.view.isVisible
import com.katiearose.sobriety.R
import com.katiearose.sobriety.databinding.ItemSavingsTotalBinding

/**
 * "Total saved" as a list (Sobriety Neo): one row per value (see [savingsRows]) with a symbol, a
 * large number and a detail line. Used on the Savings screen and on the summary of an entry.
 *
 * With [show] the rows come in one after another and their numbers count up; [update] only
 * renews the texts, so it can be called every second while the savings grow.
 *
 * @param container an empty, vertical layout that this class fills
 */
class SavingsOverview(private val container: LinearLayout) {

    private companion object {
        /** A bit longer than other count-ups: these numbers are what the user came for. */
        const val COUNT_MS = 900L

        /** Each row starts this much later than the one above it. */
        const val ROW_DELAY_MS = 130L

        /** How far the symbol grows when its number has arrived. */
        const val ICON_POP_SCALE = 1.25f
    }

    /** The newest values; a running count-up always runs towards them. */
    private var rows: List<SavingsRow> = emptyList()
    private var bindings: List<ItemSavingsTotalBinding> = emptyList()

    /** Running count-ups by row. */
    private val counting = HashMap<Int, Animator>()

    /** Shows [newRows]; with [animate] the rows come in and the numbers count up from 0. */
    fun show(newRows: List<SavingsRow>, animate: Boolean) {
        cancel()
        rows = newRows
        if (bindings.size != newRows.size) {
            container.removeAllViews()
            bindings = newRows.map { ItemSavingsTotalBinding.inflate(LayoutInflater.from(container.context), container, true) }
        }
        bindings.indices.forEach { showRow(it, 1.0) }
        if (!animate || !container.context.animationsEnabled()) return
        staggerEnterViews(container.children.toList(), slideOffsetDp = 16f)
        for (index in bindings.indices) {
            container.context.animateCountUp(COUNT_MS, startDelay = index * ROW_DELAY_MS) { f ->
                showRow(index, f.toDouble())
                // Not after cancel(), which has removed the animator before.
                if (f >= 1f && counting.remove(index) != null) bindings[index].savingsRowIcon.pop(ICON_POP_SCALE)
            }?.let { counting[index] = it }
        }
    }

    /** New values for the rows that are shown; rows that are still counting up arrive at them. */
    fun update(newRows: List<SavingsRow>) {
        if (newRows.size != bindings.size) return show(newRows, animate = false)
        rows = newRows
        for (index in bindings.indices) if (index !in counting) showRow(index, 1.0)
    }

    /** Ends all animations in their final state (the screen is left). */
    fun cancel() {
        val running = counting.values.toList()
        counting.clear()
        running.forEach { it.cancel() }
        for (binding in bindings) {
            binding.root.cancelEnter()
            binding.savingsRowIcon.cancelPop()
        }
    }

    /** Shows row [index] with [fraction] (0 to 1) of its values. */
    private fun showRow(index: Int, fraction: Double) {
        val row = rows.getOrNull(index) ?: return
        val b = bindings[index]
        b.savingsRowIcon.text = row.icon
        b.savingsRowLabel.text = row.label
        b.savingsRowValue.text = row.value(fraction)
        b.savingsRowDetail.text = row.detail(fraction)
        b.savingsRowDetail.isVisible = b.savingsRowDetail.text.isNotEmpty()
        // Screen readers get the row as one item, and never a number on its way.
        if (fraction >= 1.0) b.root.contentDescription =
            container.context.getString(R.string.savings_row_spoken, row.label, row.value(1.0), row.detail(1.0))
    }
}
