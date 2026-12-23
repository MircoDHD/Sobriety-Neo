package com.katiearose.sobriety.fragments

import android.content.Intent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.katiearose.sobriety.R
import com.katiearose.sobriety.activities.Habits
import com.katiearose.sobriety.databinding.ItemHabitRowBinding
import com.katiearose.sobriety.databinding.ListItemHabitsCardBinding
import com.katiearose.sobriety.shared.shownOn
import com.katiearose.sobriety.utils.HabitStore
import com.katiearose.sobriety.utils.addHabit
import com.katiearose.sobriety.utils.bindHabit
import com.katiearose.sobriety.utils.currentHabitDay
import com.katiearose.sobriety.utils.habitDayHint
import com.katiearose.sobriety.utils.offerHabitRating

/**
 * The "Healthy habits" card of the check-in section (Sobriety Neo): the habits that are planned
 * for today (or already marked), to be checked off right here, and the ways to all habits and to
 * a new one. Without habits it is a short invitation.
 */
class HabitsCard(private val b: ListItemHabitsCardBinding) : RecyclerView.ViewHolder(b.root) {

    companion object {
        fun create(parent: ViewGroup) =
            HabitsCard(ListItemHabitsCardBinding.inflate(LayoutInflater.from(parent.context), parent, false))
    }

    init {
        b.btnHabitsAll.setOnClickListener { it.context.startActivity(Intent(it.context, Habits::class.java)) }
        b.btnHabitsAdd.setOnClickListener { it.context.addHabit() }
    }

    fun bind() {
        val context = b.root.context
        // Not the calendar day of the moods: the habits' day may end later (setting).
        val today = context.currentHabitDay()
        val data = HabitStore.load(context)
        val shown = data.shownOn(today)

        // Skipped habits are out of today's count.
        val counted = shown.filter { !it.isSkipped(today) }
        val summary = when {
            data.habits.all { it.archived } -> context.getString(R.string.habits_invitation)
            counted.isEmpty() -> context.getString(R.string.habits_none_today)
            else -> context.getString(R.string.habits_done_today, counted.count { it.isDone(today) }, counted.size)
        }
        b.habitsSummary.text = listOfNotNull(summary, context.habitDayHint()).joinToString("\n")
        b.btnHabitsAll.visibility = if (data.isEmpty) View.GONE else View.VISIBLE

        b.habitsRows.removeAllViews()
        for (habit in shown) {
            val row = ItemHabitRowBinding.inflate(LayoutInflater.from(context), b.habitsRows, true)
            row.bindHabit(habit, today) { justDone ->
                bind()
                if (justDone) b.root.offerHabitRating(habit.id) { bind() }
            }
        }
    }
}
