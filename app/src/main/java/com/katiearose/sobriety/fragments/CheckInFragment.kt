package com.katiearose.sobriety.fragments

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
import com.katiearose.sobriety.utils.PRESS_SCALE_BUTTON
import com.katiearose.sobriety.utils.PRESS_SCALE_CARD
import com.katiearose.sobriety.utils.Trackers
import com.katiearose.sobriety.utils.addMoodButtons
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
import com.katiearose.sobriety.utils.write
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import java.text.NumberFormat
import kotlin.time.Clock

/**
 * "Check-in" section of the new main screen (Sobriety Neo): one card per entry (except entries
 * that have not started yet) with today's mood as five faces. A tap saves the mood right away; a
 * tap on the chosen face removes it again (the note of the day is kept). Below: the check-in
 * streak and the average mood of the last 7 days, and buttons for today's note and for all days
 * (both open the daily notes screen of the entry). See CheckIns.kt in the shared module.
 */
class CheckInFragment : Fragment(), SectionPage {

    private lateinit var binding: FragmentCheckInBinding
    private val adapter = EntryAdapter()

    /** Staggers the cards only on the first resume after the view was created. */
    private var animateFirstResume = false
    private var pendingEnter: OneShotPreDrawListener? = null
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
        adapter.entries = Main.addictions.filter { it.status != Addiction.Status.Future }
        adapter.today = today()
        adapter.notifyDataSetChanged()
        binding.checkInEmpty.visibility = if (adapter.entries.isEmpty()) View.VISIBLE else View.GONE
    }

    override fun onResume() {
        super.onResume()
        if (animateFirstResume) {
            animateFirstResume = false
            if (adapter.entries.isNotEmpty()) {
                pendingEnter?.removeListener()
                pendingEnter = binding.checkInList.runStaggeredEnter()
            }
        }
    }

    override fun onPause() {
        cancelRunningAnimations()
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
        binding.checkInList.resetElasticOverscroll()
        for (i in 0 until binding.checkInList.childCount) {
            val child = binding.checkInList.getChildAt(i) ?: continue
            (binding.checkInList.getChildViewHolder(child) as? EntryAdapter.Holder)?.cancelAnimations()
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

    private inner class EntryAdapter : RecyclerView.Adapter<EntryAdapter.Holder>() {
        var entries: List<Addiction> = emptyList()
        var today: LocalDate = today()

        override fun getItemCount() = entries.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(ListItemCheckInBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(entries[position])

        inner class Holder(private val b: ListItemCheckInBinding) : RecyclerView.ViewHolder(b.root) {
            private val buttons: Map<Int, MaterialButton> = requireContext().addMoodButtons(b.checkInMoods)
            private var entry: Addiction? = null
            /** True while the buttons are set from the data, so the listener does not save. */
            private var updating = false

            private val listener = MaterialButtonToggleGroup.OnButtonCheckedListener { _, checkedId, isChecked ->
                val e = entry ?: return@OnButtonCheckedListener
                if (updating) return@OnButtonCheckedListener
                val mood = buttons.entries.firstOrNull { it.value.id == checkedId }?.key ?: return@OnButtonCheckedListener
                if (isChecked) {
                    e.setMood(today, mood)
                    buttons[mood]?.hapticTick()
                    buttons[mood]?.pop()
                } else if (b.checkInMoods.checkedButtonId == View.NO_ID) {
                    // The chosen face was tapped again: no mood for today any more.
                    e.moods.remove(today)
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
                updating = true
                val mood = addiction.moods[today]
                if (mood == null) b.checkInMoods.clearChecked() else buttons[mood]?.let { b.checkInMoods.check(it.id) }
                updating = false
                showTexts(addiction, animate = false)
            }

            /** Cancels button and text animations and settles the card into its final state. */
            fun cancelAnimations() {
                b.root.cancelPressFeedback()
                buttons.values.forEach { it.cancelPop() }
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
                val format = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }
                val statsText = getString(R.string.check_in_stats_line, summary.streak,
                    average?.let { format.format(it) } ?: "–", Mood.MAX)

                if (animate) {
                    b.checkInQuestion.crossFadeText(questionText)
                    when {
                        showStats && b.checkInStats.visibility != View.VISIBLE -> {
                            b.checkInStats.text = statsText
                            b.checkInStats.fadeIn()
                        }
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
