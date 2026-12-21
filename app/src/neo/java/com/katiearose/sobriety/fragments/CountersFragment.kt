package com.katiearose.sobriety.fragments

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.edit
import androidx.core.view.OneShotPreDrawListener
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.SimpleItemAnimator
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.katiearose.sobriety.R
import com.katiearose.sobriety.TrackerCardAdapter
import com.katiearose.sobriety.activities.Main
import com.katiearose.sobriety.activities.Tabs
import com.katiearose.sobriety.databinding.FragmentCountersBinding
import com.katiearose.sobriety.shared.Addiction
import com.katiearose.sobriety.utils.setGentleFloat
import com.katiearose.sobriety.utils.AppLock
import com.katiearose.sobriety.utils.DiagnosticsLog
import com.katiearose.sobriety.utils.PRESS_SCALE_BUTTON
import com.katiearose.sobriety.utils.TabStore
import com.katiearose.sobriety.utils.TrackerTab
import com.katiearose.sobriety.utils.applyElasticOverscroll
import com.katiearose.sobriety.utils.applyPressFeedback
import com.katiearose.sobriety.utils.bindShrinkOnScroll
import com.katiearose.sobriety.utils.cancelPressFeedback
import com.katiearose.sobriety.utils.cancelStaggeredEnter
import com.katiearose.sobriety.utils.extendIfNeeded
import com.katiearose.sobriety.utils.getSharedPref
import com.katiearose.sobriety.utils.resetAnimationsOnChildDetach
import com.katiearose.sobriety.utils.resetElasticOverscroll
import com.katiearose.sobriety.utils.isElasticallyStretched
import com.katiearose.sobriety.utils.runStaggeredEnter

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
class CountersFragment : Fragment(), SectionPage {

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
            if (main.activateDueAndSave()) refresh()
            // Skipped for a moment while the list is stretched by the elastic overscroll.
            else if (!binding.list.isElasticallyStretched()) adapter.tick()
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

    /** Staggers the cards only on the first resume after view creation (and on filter changes). */
    private var animateFirstResume = false
    private var pendingEnter: OneShotPreDrawListener? = null
    private var scrollListener: RecyclerView.OnScrollListener? = null
    private var detachListener: RecyclerView.OnChildAttachStateChangeListener? = null
    /** Current column count applied to [binding.list] (1 on phones, 2-3 on wide screens). */
    private var currentColumns = 0

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        binding = FragmentCountersBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        adapter = TrackerCardAdapter(requireContext(), main)
        applyLayoutManager()
        binding.list.adapter = adapter
        // No flashing when a counter changes every second.
        (binding.list.itemAnimator as? SimpleItemAnimator)?.supportsChangeAnimations = false
        binding.list.applyElasticOverscroll()
        scrollListener = binding.list.bindShrinkOnScroll(binding.addCardButton)
        detachListener = binding.list.resetAnimationsOnChildDetach()
        // Only stagger on fresh creation, not when recreating after a rotation or resize.
        animateFirstResume = savedInstanceState == null
        binding.addCardButton.applyPressFeedback(PRESS_SCALE_BUTTON)
        binding.addCardButton.setOnClickListener { main.addTracker() }
        binding.filterButton.setOnClickListener { chooseFilter() }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!::binding.isInitialized || view == null) return
        // Re-evaluate column count and grid padding if a configuration change occurs without
        // recreating the activity (for example in multi-window resize flows).
        applyLayoutManager()
    }

    /**
     * Picks a single-column [LinearLayoutManager] on phones (identical behaviour to before) or a
     * multi-column [GridLayoutManager] when the window width resolves `counter_columns > 1`
     * (values-w600dp = 2, values-w1240dp = 3), keeping outer and inter-column gutters even.
     */
    private fun applyLayoutManager() {
        val columns = resources.getInteger(R.integer.counter_columns).coerceAtLeast(1)
        val horizontalPadding = resources.getDimensionPixelSize(R.dimen.tracker_list_padding_horizontal)
        binding.list.setPaddingRelative(
            horizontalPadding,
            binding.list.paddingTop,
            horizontalPadding,
            binding.list.paddingBottom
        )
        if (columns == currentColumns && binding.list.layoutManager != null) return
        binding.list.resetElasticOverscroll()
        currentColumns = columns
        binding.list.layoutManager = if (columns > 1) {
            GridLayoutManager(requireContext(), columns)
        } else {
            LinearLayoutManager(requireContext())
        }
    }

    override fun onStart() {
        super.onStart()
        // Filled when started, so the section is ready while the user swipes towards it.
        // Filters, sort order, feature switches or data may have changed on another screen.
        val animate = animateFirstResume
        animateFirstResume = false
        refresh(animate = animate)
    }

    override fun onResume() {
        super.onResume()
        tickHandler.removeCallbacks(tick)
        tickHandler.post(tick)
        setEmptyHintsFloating(true)
    }

    /** The hints shown instead of cards float gently while the section is visible. */
    private fun setEmptyHintsFloating(on: Boolean) {
        binding.prompt.setGentleFloat(on)
        binding.empty.setGentleFloat(on)
    }

    override fun refreshContent() = refresh()

    override fun onPause() {
        tickHandler.removeCallbacks(tick)
        setEmptyHintsFloating(false)
        binding.list.cancelStaggeredEnter(pendingEnter)
        pendingEnter = null
        binding.list.resetElasticOverscroll()
        adapter.cancelRunningAnimations(binding.list)
        binding.addCardButton.cancelPressFeedback()
        if (tickCount > 0) {
            DiagnosticsLog.event("ticks", "count" to tickCount, "slow" to slowTickCount, "max_ms" to maxTickMs)
            tickCount = 0; slowTickCount = 0; maxTickMs = 0L
        }
        super.onPause()
    }

    override fun onDestroyView() {
        adapter.cancelRunningAnimations(binding.list)
        binding.list.resetElasticOverscroll()
        binding.addCardButton.cancelPressFeedback()
        // The list must not keep the old views alive (adapter observers).
        binding.list.adapter = null
        binding.list.cancelStaggeredEnter(pendingEnter)
        pendingEnter = null
        scrollListener?.let { binding.list.removeOnScrollListener(it) }
        scrollListener = null
        detachListener?.let { binding.list.removeOnChildAttachStateChangeListener(it) }
        detachListener = null
        currentColumns = 0
        super.onDestroyView()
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

    /** Lets the user pick a filter; a button opens the screen to manage the filters. */
    private fun chooseFilter() {
        val choices = filters()
        val names = choices.map { it?.name ?: getString(R.string.tab_all) }
        val current = choices.indexOf(selectedFilter())
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.filter_title)
            .setSingleChoiceItems(names.toTypedArray(), current) { d, which ->
                d.dismiss()
                val changed = which != current
                requireContext().getSharedPref().edit {
                    val chosen = choices[which]
                    if (chosen == null) remove(PREF_FILTER) else putLong(PREF_FILTER, chosen.id)
                }
                if (changed) binding.addCardButton.extendIfNeeded()
                refresh(animate = changed)
            }
            // A button, not a list item: screen readers must not read it as a filter to choose.
            .setNeutralButton(R.string.manage_tabs) { _, _ -> startActivity(Intent(requireContext(), Tabs::class.java)) }
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        AppLock.secureDialog(dialog)
        dialog.show()
    }

    /**
     * Redraws the filter selector and all cards (filtered and sorted).
     * When [animate] is true (first show or filter switch, never the 1-second tick), cards slide
     * up and fade in staggered.
     */
    fun refresh(animate: Boolean = false) {
        if (!::binding.isInitialized || view == null) return
        pendingEnter?.removeListener()
        pendingEnter = null
        val filter = selectedFilter()
        // The selector is only useful when there is something to choose.
        // Also shown when a filter other than "All" is active, so it is clear why cards are missing.
        binding.filterButton.visibility = if (filters().size > 1 || filter != null) View.VISIBLE else View.GONE
        binding.filterButton.text = getString(R.string.entry_selector, filter?.name ?: getString(R.string.tab_all))
        binding.filterButton.contentDescription = getString(R.string.filter_a11y, filter?.name ?: getString(R.string.tab_all))

        val all = Main.addictions
        val filtered: List<Addiction> = if (filter == null) all.toList() else all.filter { filter.contains(it) }
        adapter.submit(TabStore.sort(requireContext(), filtered, System.currentTimeMillis()))
        binding.prompt.visibility = if (all.isEmpty()) View.VISIBLE else View.GONE
        binding.empty.visibility = if (filtered.isEmpty() && all.isNotEmpty()) View.VISIBLE else View.GONE
        setEmptyHintsFloating(isResumed)
        if (animate && filtered.isNotEmpty()) {
            pendingEnter = binding.list.runStaggeredEnter()
        } else if (filtered.isEmpty()) {
            binding.addCardButton.extendIfNeeded()
        }
    }
}
