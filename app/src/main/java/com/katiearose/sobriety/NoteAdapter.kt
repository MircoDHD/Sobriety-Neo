package com.katiearose.sobriety

import android.content.Context
import android.os.Build
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.RecyclerView.ViewHolder
import com.katiearose.sobriety.databinding.ListItemNoteBinding
import com.katiearose.sobriety.shared.Addiction
import com.katiearose.sobriety.utils.getDateFormatPattern
import com.katiearose.sobriety.utils.getSharedPref
import com.katiearose.sobriety.utils.getSortNotesPref
import com.katiearose.sobriety.utils.moodEmoji
import com.katiearose.sobriety.utils.moodName
import com.katiearose.sobriety.utils.toggleVisibility
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import java.time.format.DateTimeFormatter

/**
 * One day of the daily check-in: the mood (null if none was chosen) and the note (null if none
 * was written). At least one of them is set.
 */
data class CheckInRow(val date: LocalDate, val note: String?, val mood: Int?)

/**
 * List of the daily check-ins of one addiction (mood and note per day), sorted according to the
 * setting. Every day can be expanded / collapsed, edited and deleted.
 *
 * Sobriety Neo: a day can also have only a mood (daily check-in); the mood is shown as a symbol in
 * front of the date and as a word above the note.
 */
class NoteAdapter(
    private val addiction: Addiction,
    private val context: Context,
    private val editButtonAction: (LocalDate) -> Unit,
    private val deleteButtonAction: (LocalDate) -> Unit
) : ListAdapter<CheckInRow, NoteAdapter.NoteViewHolder>(object : DiffUtil.ItemCallback<CheckInRow>() {
    override fun areItemsTheSame(oldItem: CheckInRow, newItem: CheckInRow) = oldItem.date == newItem.date
    override fun areContentsTheSame(oldItem: CheckInRow, newItem: CheckInRow) = oldItem == newItem
}) {
    private val preferences = context.getSharedPref()
    private val dateFormat = DateTimeFormatter.ofPattern(preferences.getDateFormatPattern())

    init { update() }

    /**
     * Reads the sort setting and redraws the list. "No sorting" keeps the order in which the
     * notes were written, followed by the days that only have a mood.
     */
    fun update() {
        val days = LinkedHashSet<LocalDate>().apply {
            addAll(addiction.dailyNotes.keys)
            addAll(addiction.moods.keys)
        }
        val rows = days.map { CheckInRow(it, addiction.dailyNotes[it], addiction.moods[it]) }
        submitList(when (preferences.getSortNotesPref()) {
            "asc" -> rows.sortedBy { it.date }
            "desc" -> rows.sortedByDescending { it.date }
            else -> rows
        })
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): NoteViewHolder {
        val binding = ListItemNoteBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return NoteViewHolder(binding,
            { editButtonAction(currentList[it].date) },
            { deleteButtonAction(currentList[it].date) })
    }

    override fun onBindViewHolder(holder: NoteViewHolder, position: Int) {
        val row = currentList[position]
        val date = dateFormat.format(row.date.toJavaLocalDate())
        holder.date.text = if (row.mood == null) date else "${moodEmoji(row.mood)}  $date"
        // Screen readers read the mood as a word, not the name of the emoji.
        holder.date.contentDescription = if (row.mood == null) date else "$date, ${context.moodName(row.mood)}"
        holder.note.text = listOfNotNull(
            row.mood?.let { context.getString(R.string.check_in_mood_line, context.moodName(it)) },
            row.note?.takeIf { it.isNotBlank() }
        ).joinToString("\n\n")
    }

    class NoteViewHolder(
        binding: ListItemNoteBinding, editButtonAction: (Int) -> Unit,
        deleteButtonAction: (Int) -> Unit
    ) : ViewHolder(binding.root) {
        val date = binding.date
        val note = binding.note

        init {
            // Ignore taps while the position is unknown (row is being removed) instead of crashing.
            binding.btnEdit.setOnClickListener {
                if (adapterPosition != RecyclerView.NO_POSITION) editButtonAction(adapterPosition)
            }
            binding.btnDelete.setOnClickListener {
                if (adapterPosition != RecyclerView.NO_POSITION) deleteButtonAction(adapterPosition)
            }
            // Show or hide the text of the note.
            binding.btnExpandCollapse.setOnClickListener {
                binding.noteCard.toggleVisibility()
                binding.btnExpandCollapse.setImageResource(if (binding.noteCard.visibility == View.VISIBLE) R.drawable.expand_less_24px else R.drawable.expand_more_24px)
                binding.btnExpandCollapse.contentDescription =
                    if (binding.noteCard.visibility == View.VISIBLE) it.context.getString(R.string.collapse) else it.context.getString(R.string.expand)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                    binding.btnExpandCollapse.tooltipText =
                        if (binding.noteCard.visibility == View.VISIBLE) it.context.getString(R.string.collapse) else it.context.getString(R.string.expand)
            }
        }
    }
}
