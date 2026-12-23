package com.katiearose.sobriety

import android.annotation.SuppressLint
import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView.ViewHolder
import com.katiearose.sobriety.databinding.ListItemProgressBarBinding
import com.katiearose.sobriety.databinding.ListItemTimeNumberBinding
import com.katiearose.sobriety.databinding.ListItemTimeRingBinding
import com.katiearose.sobriety.databinding.ListItemTimeSlimBinding
import com.katiearose.sobriety.shared.Addiction
import com.katiearose.sobriety.utils.SummaryStyle
import com.katiearose.sobriety.utils.convertRangeToPercentList
import kotlinx.datetime.DateTimeUnit
import java.text.NumberFormat

/**
 * List of progress bars on the summary screen (one bar per unit: years, months, days, hours,
 * minutes, seconds). Units that are still 0 at the top are left out. [style] decides how a unit
 * looks: tall or slim bars, rings, or only the numbers.
 *
 * The adapter does not refresh itself. The [com.katiearose.sobriety.activities.Summary] activity
 * calls [update] every second while it is visible. (The old version started a timer in this class
 * that was never stopped.)
 */
class ProgressBarAdapter(
    private val addiction: Addiction, private val context: Context,
) :
    ListAdapter<Triple<Int, Int, DateTimeUnit>, ProgressBarAdapter.ProgressBarViewHolder>(object :
        DiffUtil.ItemCallback<Triple<Int, Int, DateTimeUnit>>() {
        override fun areItemsTheSame(
            oldItem: Triple<Int, Int, DateTimeUnit>,
            newItem: Triple<Int, Int, DateTimeUnit>
        ): Boolean = oldItem.third == newItem.third

        // Triple.first is the number, second the per mille. Both can change independently
        // (for example when the month changes length), so compare the whole value.
        override fun areContentsTheSame(
            oldItem: Triple<Int, Int, DateTimeUnit>,
            newItem: Triple<Int, Int, DateTimeUnit>
        ): Boolean = oldItem == newItem
    }) {

    init {
        update()
    }

    /** Recalculates all bars for the current moment. */
    fun update() {
        // A stopped addiction stops counting at the moment it was stopped. The old code kept
        // counting up to "now", so the summary of a stopped addiction kept growing.
        val end = if (addiction.status == Addiction.Status.Stopped)
            addiction.history.values.last()
        else
            System.currentTimeMillis()
        val list = convertRangeToPercentList(addiction.history.keys.last(), end)
        // Filter initial zeros (for example no "0 years" bar). If everything is zero (right after
        // a relapse, or a stopped attempt of length 0) indexOfFirst returns -1 and the old code
        // crashed with subList(-1, ...). Show only the seconds bar in that case.
        val firstNonZero = list.indexOfFirst { it.first != 0 }
        submitList(if (firstNonZero == -1) list.takeLast(1) else list.subList(firstNonZero, list.size))
    }

    /** How the units are shown; the caller also has to set a fitting layout manager. */
    @SuppressLint("NotifyDataSetChanged")
    var style: SummaryStyle = SummaryStyle.BARS
        set(value) {
            if (field == value) return
            field = value
            notifyDataSetChanged()
        }

    override fun getItemViewType(position: Int) = style.ordinal

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ProgressBarViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (SummaryStyle.entries[viewType]) {
            SummaryStyle.SLIM -> ListItemTimeSlimBinding.inflate(inflater, parent, false).let { b ->
                ProgressBarViewHolder(b.root) { bar, text ->
                    b.timeUnit.text = text
                    b.timePercent.text = NumberFormat.getPercentInstance().format(bar.second / 1000.0)
                    b.timeProgress.progress = bar.second
                }
            }
            SummaryStyle.RINGS -> ListItemTimeRingBinding.inflate(inflater, parent, false).let { b ->
                ProgressBarViewHolder(b.root) { bar, text ->
                    b.timeNumber.text = bar.first.toString()
                    b.timeUnit.text = unitName(text, bar.first)
                    b.timeProgress.progress = bar.second
                    b.root.contentDescription = text
                }
            }
            SummaryStyle.NUMBERS -> ListItemTimeNumberBinding.inflate(inflater, parent, false).let { b ->
                ProgressBarViewHolder(b.root) { bar, text ->
                    b.timeNumber.text = bar.first.toString()
                    b.timeUnit.text = unitName(text, bar.first)
                    b.root.contentDescription = text
                }
            }
            SummaryStyle.BARS, SummaryStyle.OFF -> ListItemProgressBarBinding.inflate(inflater, parent, false).let { b ->
                ProgressBarViewHolder(b.root) { bar, text -> b.timeBar.show(text, bar.second / 1000f) }
            }
        }
    }

    /** "18 days" without its number: "days". */
    private fun unitName(text: String, number: Int) = text.replaceFirst(number.toString(), "").trim()

    override fun onBindViewHolder(holder: ProgressBarViewHolder, position: Int) {
        val bar = currentList[position]
        holder.show(bar, when (bar.third) {
            DateTimeUnit.SECOND -> context.resources.getQuantityString(R.plurals.seconds_plain, bar.first, bar.first)
            DateTimeUnit.MINUTE -> context.resources.getQuantityString(R.plurals.minutes_plain, bar.first, bar.first)
            DateTimeUnit.HOUR -> context.resources.getQuantityString(R.plurals.hours_plain, bar.first, bar.first)
            DateTimeUnit.DAY -> context.resources.getQuantityString(R.plurals.days_plain, bar.first, bar.first)
            DateTimeUnit.MONTH -> context.resources.getQuantityString(R.plurals.months_plain, bar.first, bar.first)
            DateTimeUnit.YEAR -> context.resources.getQuantityString(R.plurals.years_plain, bar.first, bar.first)
            else -> bar.first.toString()
        })
    }

    /** @property show fills the view with a unit (see [ProgressBarAdapter]) and its text, "18 days" */
    class ProgressBarViewHolder(root: View, val show: (bar: Triple<Int, Int, DateTimeUnit>, text: String) -> Unit) :
        ViewHolder(root)
}
