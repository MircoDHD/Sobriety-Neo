package com.katiearose.sobriety.fragments

import android.animation.Animator
import android.animation.ObjectAnimator
import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.OneShotPreDrawListener
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.katiearose.sobriety.R
import com.katiearose.sobriety.activities.DailyNotes
import com.katiearose.sobriety.activities.Main
import com.katiearose.sobriety.databinding.FragmentCheckInBinding
import com.katiearose.sobriety.databinding.ListItemCheckInBinding
import com.katiearose.sobriety.shared.Addiction
import com.katiearose.sobriety.shared.CacheHandler
import com.katiearose.sobriety.shared.Mood
import com.katiearose.sobriety.shared.checkInSummary
import com.katiearose.sobriety.shared.setMood
import com.katiearose.sobriety.utils.Feature
import com.katiearose.sobriety.utils.HabitStore
import com.katiearose.sobriety.utils.PRESS_SCALE_BUTTON
import com.katiearose.sobriety.utils.isFeatureOn
import com.katiearose.sobriety.utils.PRESS_SCALE_CARD
import com.katiearose.sobriety.utils.Trackers
import com.katiearose.sobriety.utils.addMoodButtons
import com.katiearose.sobriety.utils.animateCountUp
import com.katiearose.sobriety.utils.animationSpeedFactor
import com.katiearose.sobriety.utils.animationsEnabled
import com.katiearose.sobriety.utils.applyElasticOverscroll
import com.katiearose.sobriety.utils.applyPressFeedback
import com.katiearose.sobriety.utils.cancelFade
import com.katiearose.sobriety.utils.cancelPop
import com.katiearose.sobriety.utils.cancelPressFeedback
import com.katiearose.sobriety.utils.cancelStaggeredEnter
import com.katiearose.sobriety.utils.crossFadeText
import com.katiearose.sobriety.utils.fadeIn
import com.katiearose.sobriety.utils.fadeOutToGone
import com.katiearose.sobriety.utils.hapticTick
import com.katiearose.sobriety.utils.moodName
import com.katiearose.sobriety.utils.pop
import com.katiearose.sobriety.utils.resetAnimationsOnChildDetach
import com.katiearose.sobriety.utils.resetElasticOverscroll
import com.katiearose.sobriety.utils.runStaggeredEnter
import com.katiearose.sobriety.utils.setGentleFloat
import com.katiearose.sobriety.utils.write
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import java.text.NumberFormat
import kotlin.math.roundToInt
import kotlin.time.Clock

/**
 * "Check-in" section of the new main screen (Sobriety Neo): one card per entry (except entries
 * that have not started yet) with today's mood as five faces. A tap saves the mood right away; a
 * tap on the chosen face removes it again (the note of the day is kept). Below: the check-in
 * streak and the average mood of the last 7 days, and buttons for today's note and for all days
 * (both open the daily notes screen of the entry). See CheckIns.kt in the shared module.
 *
 * The healthy habits of today have a card here, too ([HabitsCard]).
 */
class CheckInFragment : Fragment(), SectionPage {

    private companion object {
        /** How visible the faces that were not chosen stay once a mood is set. */
        const val RECEDED_ALPHA = 0.45f

        /** Fade of the faces that step back or come forward (speed "medium"). */
        const val RECEDE_MS = 220L

        const val TYPE_ENTRY = 0
        const val TYPE_HABITS = 1
    }

    private lateinit var binding: FragmentCheckInBinding
    private val adapter = EntryAdapter()

    /** Staggers the cards only on the first resume after the view was created. */
    private var animateFirstResume = false
    private var pendingEnter: OneShotPreDrawListener? = null
    /** Starts the streak count-up of the first visit once the cards are laid out. */
    private var pendingCountUp: OneShotPreDrawListener? = null
    private var detachListener: RecyclerView.OnChildAttachStateChangeListener? = null

    private fun today(): LocalDate = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        binding = FragmentCheckInBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.checkInList.layoutManager = LinearLayoutManager(requireContext())
        binding.checkInList.adapter = adapter
        binding.checkInList.applyElasticOverscroll()
        detachListener = binding.checkInList.resetAnimationsOnChildDetach()
        // Only stagger on fresh creation, not when recreating after a rotation or resize.
        animateFirstResume = savedInstanceState == null
    }

    @SuppressLint("NotifyDataSetChanged")
    override fun onStart() {
        super.onStart()
        // Filled when started, so the section is ready while the user swipes towards it.
        refreshContent()
    }

    /** Entries, notes or the day may have changed while the section was not visible. */
    override fun refreshContent() {
        if (view == null) return
        if (Trackers.ensureLoaded(requireContext())) CacheHandler(requireContext()).write()
        // The section is shown while the check-in OR healthy habits are on; each shows its part.
        val moodsOn = requireContext().isFeatureOn(Feature.CHECK_IN)
        adapter.entries = if (moodsOn) Main.addictions.filter { it.status != Addiction.Status.Future } else emptyList()
        val oldPosition = adapter.habitsPosition
        adapter.habitsPosition = when {
            !requireContext().isFeatureOn(Feature.HABITS) -> RecyclerView.NO_POSITION
            // First with habits (something to check off), otherwise last (only an invitation).
            HabitStore.load(requireContext()).habits.any { !it.archived } -> 0
            else -> adapter.entries.size
        }
        adapter.today = today()
        adapter.notifyDataSetChanged()
        // The first habit was added: its card moved from the end to the top, so show it there.
        if (oldPosition > 0 && adapter.habitsPosition == 0) binding.checkInList.scrollToPosition(0)
        binding.checkInEmpty.visibility = if (adapter.itemCount == 0) View.VISIBLE else View.GONE
        binding.checkInEmpty.setGentleFloat(isResumed)
    }

    override fun onResume() {
        super.onResume()
        if (animateFirstResume) {
            animateFirstResume = false
            if (adapter.itemCount > 0) {
                pendingEnter?.removeListener()
                pendingEnter = binding.checkInList.runStaggeredEnter()
                // First visit: the "in a row" numbers count up while the cards come in.
                pendingCountUp?.removeListener()
                pendingCountUp = OneShotPreDrawListener.add(binding.checkInList) {
                    pendingCountUp = null
                    forEachHolder { it.playStreakCountUp() }
                }
            }
        }
        binding.checkInEmpty.setGentleFloat(true)
    }

    private fun forEachHolder(action: (EntryAdapter.Holder) -> Unit) {
        for (i in 0 until binding.checkInList.childCount) {
            val child = binding.checkInList.getChildAt(i) ?: continue
            (binding.checkInList.getChildViewHolder(child) as? EntryAdapter.Holder)?.let(action)
        }
    }

    override fun onPause() {
        cancelRunningAnimations()
        binding.checkInEmpty.setGentleFloat(false)
        super.onPause()
    }

    override fun onDestroyView() {
        cancelRunningAnimations()
        // The list must not keep the old views alive (adapter observers).
        binding.checkInList.adapter = null
        detachListener?.let { binding.checkInList.removeOnChildAttachStateChangeListener(it) }
        detachListener = null
        super.onDestroyView()
    }

    /** Stops staggered enters, overscroll, press springs, mood pops and cross-fades off-screen. */
    private fun cancelRunningAnimations() {
        binding.checkInList.cancelStaggeredEnter(pendingEnter)
        pendingEnter = null
        pendingCountUp?.removeListener()
        pendingCountUp = null
        binding.checkInList.resetElasticOverscroll()
        forEachHolder { it.cancelAnimations() }
        for (i in 0 until binding.checkInList.childCount) {
            val child = binding.checkInList.getChildAt(i) ?: continue
            (binding.checkInList.getChildViewHolder(child) as? HabitsCard)?.cancelAnimations()
        }
    }

    /** Opens the daily notes of [addiction]; with [writeToday] the sheet for today opens directly. */
    private fun openNotes(addiction: Addiction, writeToday: Boolean) {
        val position = Main.addictions.indexOfFirst { it === addiction }
        if (position < 0) return
        startActivity(
            Intent(requireContext(), DailyNotes::class.java)
                .putExtra(Main.EXTRA_ADDICTION_POSITION, position)
                .putExtra(DailyNotes.EXTRA_OPEN_CHECK_IN, writeToday)
        )
    }

    /** The mood cards of the entries, plus the card of the healthy habits ([HabitsCard]). */
    private inner class EntryAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        var entries: List<Addiction> = emptyList()
        var today: LocalDate = today()

        /** Place of the habits card in the list, [RecyclerView.NO_POSITION] = not shown. */
        var habitsPosition = RecyclerView.NO_POSITION

        override fun getItemCount() = entries.size + if (habitsPosition == RecyclerView.NO_POSITION) 0 else 1

        override fun getItemViewType(position: Int) = if (position == habitsPosition) TYPE_HABITS else TYPE_ENTRY

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder =
            if (viewType == TYPE_HABITS) HabitsCard.create(parent)
            else Holder(ListItemCheckInBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            when (holder) {
                is HabitsCard -> holder.bind()
                // The habits card at the top moves the entries down by one.
                is Holder -> holder.bind(entries[if (habitsPosition == 0) position - 1 else position])
            }
        }

        inner class Holder(private val b: ListItemCheckInBinding) : RecyclerView.ViewHolder(b.root) {
            private val buttons: Map<Int, MaterialButton> = requireContext().addMoodButtons(b.checkInMoods)
            private var entry: Addiction? = null
            /** True while the buttons are set from the data, so the listener does not save. */
            private var updating = false
            /** "In a row" number shown at the moment (-1 = none yet). */
            private var shownStreak = -1
            private var streakAnimator: Animator? = null
            private val recedeAnimators = mutableListOf<Animator>()

            private val listener = MaterialButtonToggleGroup.OnButtonCheckedListener { _, checkedId, isChecked ->
                val e = entry ?: return@OnButtonCheckedListener
                if (updating) return@OnButtonCheckedListener
                val mood = buttons.entries.firstOrNull { it.value.id == checkedId }?.key ?: return@OnButtonCheckedListener
                if (isChecked) {
                    e.setMood(today, mood)
                    buttons[mood]?.hapticTick()
                    buttons[mood]?.pop()
                    emphasizeMood(mood, animate = true)
                } else if (b.checkInMoods.checkedButtonId == View.NO_ID) {
                    // The chosen face was tapped again: no mood for today any more.
                    e.moods.remove(today)
                    emphasizeMood(null, animate = true)
                } else {
                    // Another face was chosen; its own "checked" call saves it.
                    return@OnButtonCheckedListener
                }
                CacheHandler(requireContext()).write()
                showTexts(e, animate = true)
            }

            init {
                // Allow the brief pop scale of a chosen face button to extend past its own bounds.
                b.checkInMoods.clipChildren = false
                b.checkInMoods.clipToPadding = false
                b.root.applyPressFeedback(PRESS_SCALE_CARD)
                buttons.values.forEach { it.applyPressFeedback(PRESS_SCALE_BUTTON) }
                b.checkInMoods.addOnButtonCheckedListener(listener)
                b.btnCheckInNote.setOnClickListener { entry?.let { openNotes(it, writeToday = true) } }
                b.btnCheckInHistory.setOnClickListener { entry?.let { openNotes(it, writeToday = false) } }
            }

            fun bind(addiction: Addiction) {
                entry = addiction
                b.checkInName.text = addiction.name
                b.root.cancelPressFeedback()
                buttons.values.forEach { it.cancelPop() }
                b.checkInQuestion.cancelFade()
                b.checkInStats.cancelFade()
                streakAnimator?.cancel()
                shownStreak = -1
                updating = true
                val mood = addiction.moods[today]
                if (mood == null) b.checkInMoods.clearChecked() else buttons[mood]?.let { b.checkInMoods.check(it.id) }
                updating = false
                emphasizeMood(mood, animate = false)
                showTexts(addiction, animate = false)
            }

            /**
             * Once a mood is chosen, the other faces step back (fade a little), so the choice
             * stands out; without a mood all faces are fully visible. Only the transparency
             * changes: the scale belongs to the press and pop animations.
             */
            private fun emphasizeMood(mood: Int?, animate: Boolean) {
                recedeAnimators.toList().forEach { it.cancel() }
                recedeAnimators.clear()
                val animated = animate && requireContext().animationsEnabled()
                val duration = (RECEDE_MS * requireContext().animationSpeedFactor()).toLong()
                for ((m, button) in buttons) {
                    val target = if (mood == null || m == mood) 1f else RECEDED_ALPHA
                    // The chosen face is shown fully at once (its pop draws the eye).
                    if (!animated || m == mood || button.alpha == target) {
                        button.alpha = target
                        continue
                    }
                    recedeAnimators += ObjectAnimator.ofFloat(button, View.ALPHA, target).apply {
                        this.duration = duration
                        start()
                    }
                }
            }

            /** First visit: the "in a row" number counts up from 0. */
            fun playStreakCountUp() {
                val e = entry ?: return
                if (b.checkInStats.visibility != View.VISIBLE) return
                val summary = e.checkInSummary(today)
                if (summary.streak < 2) return
                countStreak(0, summary.streak, averageText(summary.averageLastSevenDays))
            }

            private fun averageText(average: Double?): String =
                average?.let { NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }.format(it) } ?: "–"

            private fun statsLine(streak: Int, average: String) =
                getString(R.string.check_in_stats_line, streak, average, Mood.MAX)

            /** Lets the "in a row" number run from [from] to [to]; cancelling shows [to]. */
            private fun countStreak(from: Int, to: Int, average: String) {
                streakAnimator?.cancel()
                streakAnimator = requireContext().animateCountUp { f ->
                    b.checkInStats.text = statsLine((from + (to - from) * f).roundToInt(), average)
                    if (f >= 1f) streakAnimator = null
                }
            }

            /** Cancels button and text animations and settles the card into its final state. */
            fun cancelAnimations() {
                b.root.cancelPressFeedback()
                buttons.values.forEach { it.cancelPop() }
                streakAnimator?.cancel()
                recedeAnimators.toList().forEach { it.cancel() }
                recedeAnimators.clear()
                b.checkInQuestion.cancelFade()
                b.checkInStats.cancelFade()
                entry?.let { showTexts(it, animate = false) }
            }

            private fun showTexts(addiction: Addiction, animate: Boolean) {
                val mood = addiction.moods[today]
                val questionText = if (mood == null) getString(R.string.check_in_question_open)
                    else getString(R.string.check_in_question_with_mood, requireContext().moodName(mood))
                val summary = addiction.checkInSummary(today)
                val average = summary.averageLastSevenDays
                val showStats = average != null || summary.streak > 0
                val averageText = averageText(average)
                val statsText = statsLine(summary.streak, averageText)
                val previousStreak = shownStreak
                shownStreak = summary.streak

                if (animate) {
                    b.checkInQuestion.crossFadeText(questionText)
                    when {
                        showStats && b.checkInStats.visibility != View.VISIBLE -> {
                            b.checkInStats.text = statsText
                            b.checkInStats.fadeIn()
                        }
                        // The streak changed: the number runs to its new value.
                        showStats && previousStreak >= 0 && previousStreak != summary.streak ->
                            countStreak(previousStreak, summary.streak, averageText)
                        showStats -> b.checkInStats.crossFadeText(statsText)
                        else -> b.checkInStats.fadeOutToGone()
                    }
                } else {
                    b.checkInQuestion.text = questionText
                    b.checkInStats.visibility = if (showStats) View.VISIBLE else View.GONE
                    b.checkInStats.text = statsText
                }
            }
        }
    }
}
