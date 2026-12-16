package com.katiearose.sobriety.fragments

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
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
import com.katiearose.sobriety.utils.Trackers
import com.katiearose.sobriety.utils.addMoodButtons
import com.katiearose.sobriety.utils.moodName
import com.katiearose.sobriety.utils.write
import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import java.text.NumberFormat

/**
 * "Check-in" section of the new main screen (Sobriety Neo): one card per entry (except entries
 * that have not started yet) with today's mood as five faces. A tap saves the mood right away; a
 * tap on the chosen face removes it again (the note of the day is kept). Below: the check-in
 * streak and the average mood of the last 7 days, and buttons for today's note and for all days
 * (both open the daily notes screen of the entry). See CheckIns.kt in the shared module.
 */
class CheckInFragment : Fragment() {

    private lateinit var binding: FragmentCheckInBinding
    private val adapter = EntryAdapter()

    private fun today(): LocalDate = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        binding = FragmentCheckInBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.checkInList.layoutManager = LinearLayoutManager(requireContext())
        binding.checkInList.adapter = adapter
    }

    @SuppressLint("NotifyDataSetChanged")
    override fun onResume() {
        super.onResume()
        // Entries, notes or the day may have changed while the section was not visible.
        if (Trackers.ensureLoaded(requireContext())) CacheHandler(requireContext()).write()
        adapter.entries = Main.addictions.filter { it.status != Addiction.Status.Future }
        adapter.today = today()
        adapter.notifyDataSetChanged()
        binding.checkInEmpty.visibility = if (adapter.entries.isEmpty()) View.VISIBLE else View.GONE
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
                } else if (b.checkInMoods.checkedButtonId == View.NO_ID) {
                    // The chosen face was tapped again: no mood for today any more.
                    e.moods.remove(today)
                } else {
                    // Another face was chosen; its own "checked" call saves it.
                    return@OnButtonCheckedListener
                }
                CacheHandler(requireContext()).write()
                showTexts(e)
            }

            init {
                b.checkInMoods.addOnButtonCheckedListener(listener)
                b.btnCheckInNote.setOnClickListener { entry?.let { openNotes(it, writeToday = true) } }
                b.btnCheckInHistory.setOnClickListener { entry?.let { openNotes(it, writeToday = false) } }
            }

            fun bind(addiction: Addiction) {
                entry = addiction
                b.checkInName.text = addiction.name
                updating = true
                val mood = addiction.moods[today]
                if (mood == null) b.checkInMoods.clearChecked() else buttons[mood]?.let { b.checkInMoods.check(it.id) }
                updating = false
                showTexts(addiction)
            }

            private fun showTexts(addiction: Addiction) {
                val mood = addiction.moods[today]
                b.checkInQuestion.text = if (mood == null) getString(R.string.check_in_question_open)
                    else getString(R.string.check_in_question_with_mood, requireContext().moodName(mood))
                val summary = addiction.checkInSummary(today)
                val average = summary.averageLastSevenDays
                b.checkInStats.visibility = if (average == null && summary.streak == 0) View.GONE else View.VISIBLE
                val format = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }
                b.checkInStats.text = getString(R.string.check_in_stats_line, summary.streak,
                    average?.let { format.format(it) } ?: "–", Mood.MAX)
            }
        }
    }
}
