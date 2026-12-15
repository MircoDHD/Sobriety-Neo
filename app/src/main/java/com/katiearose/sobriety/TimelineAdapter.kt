package com.katiearose.sobriety

import android.content.Context
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.katiearose.sobriety.databinding.ListItemTimelineBinding
import com.katiearose.sobriety.shared.Addiction
import com.katiearose.sobriety.utils.convertSecondsToString
import com.katiearose.sobriety.utils.getDateFormatPattern
import com.katiearose.sobriety.utils.getSharedPref
import com.katiearose.sobriety.utils.textResource
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Standard timeline: one row per attempt with "Attempt N", the start - end dates and the length.
 * The running attempt (end value 0) shows "ongoing" instead of an end date.
 *
 * @param onAttemptClick called with the attempt index (0 = first attempt) when a row is tapped;
 *   the timeline screen then offers to edit the relapse that started this attempt
 */
class TimelineAdapter(
    addiction: Addiction,
    private val context: Context,
    private val onAttemptClick: (Int) -> Unit = {}
):
    ListAdapter<Pair<Long, Long>, TimelineAdapter.TimelineViewHolder>(object : DiffUtil.ItemCallback<Pair<Long, Long>>() {
        override fun areItemsTheSame(
            oldItem: Pair<Long, Long>,
            newItem: Pair<Long, Long>
        // Rows are identified by their start time (the key of the history map).
        ): Boolean = oldItem.first == newItem.first

        override fun areContentsTheSame(
            oldItem: Pair<Long, Long>,
            newItem: Pair<Long, Long>
        ): Boolean = oldItem.second == newItem.second
    }) {

    private val preferences = context.getSharedPref()

    init { submitList(addiction.history.toList()) }

    private val dateFormat = DateTimeFormatter.ofPattern("HH:mm:ss ${preferences.getDateFormatPattern()}")

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TimelineViewHolder {
        val binding = ListItemTimelineBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return TimelineViewHolder(binding)
    }

    override fun onBindViewHolder(holder: TimelineViewHolder, position: Int) {
        // A pair is (start, end) in epoch milliseconds. An end of 0 means: still running.
        holder.attemptNo.text = context.getString(R.string.attempt, position + 1)
        // Read the position at click time: it can differ from the bound one after a change.
        holder.itemView.setOnClickListener {
            val index = holder.adapterPosition
            if (index != RecyclerView.NO_POSITION) onAttemptClick(index)
        }
        val pair = currentList[position]
        if (pair.second == 0L) {
            holder.dateRange.text = context.getString(R.string.time_started, dateFormat.format(Instant.ofEpochMilli(pair.first).atZone(ZoneId.systemDefault())))
            holder.abstainPeriod.textResource = R.string.ongoing
        } else {
            holder.dateRange.text = context.getString(R.string.time_range, dateFormat.format(Instant.ofEpochMilli(pair.first).atZone(ZoneId.systemDefault())),
                dateFormat.format(Instant.ofEpochMilli(pair.second).atZone(ZoneId.systemDefault())))
            holder.abstainPeriod.text = context.getString(R.string.duration, context.convertSecondsToString((pair.second - pair.first) / 1000))
        }
    }

    class TimelineViewHolder(binding: ListItemTimelineBinding): RecyclerView.ViewHolder(binding.root) {
        val attemptNo: TextView = binding.attemptNo
        val dateRange: TextView = binding.dateRange
        val abstainPeriod: TextView = binding.abstainPeriod
    }
}