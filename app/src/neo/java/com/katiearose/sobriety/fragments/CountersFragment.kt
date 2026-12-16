package com.katiearose.sobriety.fragments

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.edit
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.SimpleItemAnimator
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.katiearose.sobriety.R
import com.katiearose.sobriety.TrackerCardAdapter
import com.katiearose.sobriety.activities.Main
import com.katiearose.sobriety.activities.Tabs
import com.katiearose.sobriety.databinding.FragmentCountersBinding
import com.katiearose.sobriety.shared.Addiction
import com.katiearose.sobriety.utils.AppLock
import com.katiearose.sobriety.utils.DiagnosticsLog
import com.katiearose.sobriety.utils.TabStore
import com.katiearose.sobriety.utils.TrackerTab
import com.katiearose.sobriety.utils.getSharedPref

/**
 * "Counters" section of the new main screen (flavor "neo"): the tracker cards.
 *
 * At the top a filter selector replaces the former swipeable tabs (sideways swiping now switches
 * the sections): "All" (can be hidden in the settings) or one of the user's filters (see
 * [TabStore] and the Tabs screen), filled automatically by a rule, by hand, or both. The choice is
 * remembered by the filter's id. The cards are sorted as chosen in the settings.
 *
 * The card buttons are handled by [Main] (it implements [TrackerCardAdapter.Actions]). This
 * section runs the one-second timer that refreshes the counters, only while it is visible.
 */
class CountersFragment : Fragment() {

    private companion object {
        /** Id of the selected filter; missing = "All". */
        const val PREF_FILTER = "counters_filter_id"
        const val SLOW_TICK_MS = 16L
    }

    private lateinit var binding: FragmentCountersBinding
    private lateinit var adapter: TrackerCardAdapter
    private val main get() = requireActivity() as Main

    // One timer for the visible counters; nothing runs in the background.
    private val tickHandler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            val started = SystemClock.elapsedRealtime()
            // A tracker whose start time has passed starts now; that changes the whole list.
            if (main.activateDueAndSave()) refresh() else adapter.tick()
            tickHandler.postDelayed(this, 1000)
            val took = SystemClock.elapsedRealtime() - started
            tickCount++
            if (took > SLOW_TICK_MS) slowTickCount++
            if (took > maxTickMs) maxTickMs = took
        }
    }

    // Diagnostics (see DiagnosticsLog)
    private var tickCount = 0
    private var slowTickCount = 0
    private var maxTickMs = 0L

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        binding = FragmentCountersBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        adapter = TrackerCardAdapter(requireContext(), main)
        binding.list.layoutManager = LinearLayoutManager(requireContext())
        binding.list.adapter = adapter
        // No flashing when a counter changes every second.
        (binding.list.itemAnimator as? SimpleItemAnimator)?.supportsChangeAnimations = false
        binding.addCardButton.setOnClickListener { main.addTracker() }
        binding.filterButton.setOnClickListener { chooseFilter() }
    }

    override fun onResume() {
        super.onResume()
        // Filters, sort order, feature switches or data may have changed on another screen.
        refresh()
        tickHandler.removeCallbacks(tick)
        tickHandler.post(tick)
    }

    override fun onPause() {
        tickHandler.removeCallbacks(tick)
        if (tickCount > 0) {
            DiagnosticsLog.event("ticks", "count" to tickCount, "slow" to slowTickCount, "max_ms" to maxTickMs)
            tickCount = 0; slowTickCount = 0; maxTickMs = 0L
        }
        super.onPause()
    }

    /** The filters to choose from: null stands for "All". */
    private fun filters(): List<TrackerTab?> {
        val tabs = TabStore.load(requireContext())
        val all: List<TrackerTab?> = if (TabStore.showAllTab(requireContext()) || tabs.isEmpty()) listOf(null) else emptyList()
        return all + tabs
    }

    /** The selected filter (null = "All"); falls back to the first one if it no longer exists. */
    private fun selectedFilter(): TrackerTab? {
        val choices = filters()
        val id = requireContext().getSharedPref().getLong(PREF_FILTER, -1L)
        return choices.firstOrNull { it?.id == id } ?: choices.firstOrNull()
    }

    /** Lets the user pick a filter; the last entry opens the screen to manage the filters. */
    private fun chooseFilter() {
        val choices = filters()
        val names = choices.map { it?.name ?: getString(R.string.tab_all) } + getString(R.string.manage_tabs)
        val current = choices.indexOf(selectedFilter())
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.filter_title)
            .setSingleChoiceItems(names.toTypedArray(), current) { d, which ->
                d.dismiss()
                if (which == choices.size) {
                    startActivity(Intent(requireContext(), Tabs::class.java))
                } else {
                    requireContext().getSharedPref().edit {
                        val chosen = choices[which]
                        if (chosen == null) remove(PREF_FILTER) else putLong(PREF_FILTER, chosen.id)
                    }
                    refresh()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        AppLock.secureDialog(dialog)
        dialog.show()
    }

    /** Redraws the filter selector and all cards (filtered and sorted). */
    fun refresh() {
        if (!::binding.isInitialized || view == null) return
        val filter = selectedFilter()
        // The selector is only useful when there is something to choose.
        binding.filterButton.visibility = if (filters().size > 1) View.VISIBLE else View.GONE
        binding.filterButton.text = getString(R.string.entry_selector, filter?.name ?: getString(R.string.tab_all))
        binding.filterButton.contentDescription = getString(R.string.filter_a11y, filter?.name ?: getString(R.string.tab_all))

        val all = Main.addictions
        val filtered: List<Addiction> = if (filter == null) all.toList() else all.filter { filter.contains(it) }
        adapter.submit(TabStore.sort(requireContext(), filtered, System.currentTimeMillis()))
        binding.prompt.visibility = if (all.isEmpty()) View.VISIBLE else View.GONE
        binding.empty.visibility = if (filtered.isEmpty() && all.isNotEmpty()) View.VISIBLE else View.GONE
    }
}
