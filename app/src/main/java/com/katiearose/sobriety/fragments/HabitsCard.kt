package com.katiearose.sobriety.fragments

import android.animation.Animator
import android.content.Intent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.katiearose.sobriety.R
import com.katiearose.sobriety.activities.Habits
import com.katiearose.sobriety.databinding.ListItemHabitsCardBinding
import com.katiearose.sobriety.shared.shownOn
import com.katiearose.sobriety.utils.HabitStore
import com.katiearose.sobriety.utils.PRESS_SCALE_BUTTON
import com.katiearose.sobriety.utils.addHabit
import com.katiearose.sobriety.utils.applyPressFeedback
import com.katiearose.sobriety.utils.cancelFade
import com.katiearose.sobriety.utils.cancelHabitRowAnimations
import com.katiearose.sobriety.utils.cancelPressFeedback
import com.katiearose.sobriety.utils.crossFadeText
import com.katiearose.sobriety.utils.currentHabitDay
import com.katiearose.sobriety.utils.habitDayHint
import com.katiearose.sobriety.utils.hapticConfirm
import com.katiearose.sobriety.utils.highlightBriefly
import com.katiearose.sobriety.utils.offerHabitRating
import com.katiearose.sobriety.utils.showHabitRows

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

    /** Habits still open when the card was last shown (-1 = not shown yet), to notice the last one. */
    private var shownOpen = -1
    private var highlight: Animator? = null

    init {
        for (button in listOf(b.btnHabitsAll, b.btnHabitsAdd)) button.applyPressFeedback(PRESS_SCALE_BUTTON)
        b.btnHabitsAll.setOnClickListener { it.context.startActivity(Intent(it.context, Habits::class.java)) }
        b.btnHabitsAdd.setOnClickListener { it.context.addHabit() }
    }

    /** @param animate after a tap in the card: texts fade over, and the last habit done lets it glow */
    fun bind(animate: Boolean = false) {
        val context = b.root.context
        // Not the calendar day of the moods: the habits' day may end later (setting).
        val today = context.currentHabitDay()
        val data = HabitStore.load(context)
        val shown = data.shownOn(today)

        // Skipped habits are out of today's count.
        val counted = shown.filter { !it.isSkipped(today) }
        val done = counted.count { it.isDone(today) }
        val summary = listOfNotNull(
            when {
                data.habits.all { it.archived } -> context.getString(R.string.habits_invitation)
                counted.isEmpty() -> context.getString(R.string.habits_none_today)
                else -> context.getString(R.string.habits_done_today, done, counted.size)
            },
            context.habitDayHint()
        ).joinToString("\n")
        if (animate) b.habitsSummary.crossFadeText(summary) else {
            b.habitsSummary.cancelFade()
            b.habitsSummary.text = summary
        }
        b.btnHabitsAll.visibility = if (data.isEmpty) View.GONE else View.VISIBLE

        b.habitsRows.showHabitRows(shown, today, animate) { id, justDone ->
            bind(animate = true)
            if (justDone) b.root.offerHabitRating(id) { bind() }
        }

        val open = counted.size - done
        if (animate && shownOpen > 0 && open == 0 && done > 0) {
            highlight?.cancel()
            highlight = b.root.highlightBriefly()
            b.root.hapticConfirm()
        }
        shownOpen = open
    }

    /** The section is left: everything stops in its final state. */
    fun cancelAnimations() {
        highlight?.cancel()
        highlight = null
        b.habitsSummary.cancelFade()
        b.btnHabitsAll.cancelPressFeedback()
        b.btnHabitsAdd.cancelPressFeedback()
        b.habitsRows.cancelHabitRowAnimations()
    }
}
