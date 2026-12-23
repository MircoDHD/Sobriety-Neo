package com.katiearose.sobriety.fragments

import android.animation.Animator
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.core.content.edit
import com.google.android.material.chip.Chip
import com.google.android.material.color.MaterialColors
import com.katiearose.sobriety.R
import com.katiearose.sobriety.databinding.ActivityStatisticsBinding
import com.katiearose.sobriety.databinding.ItemStatisticsChipBinding
import com.katiearose.sobriety.databinding.ItemStatisticsTileBinding
import com.katiearose.sobriety.shared.Addiction
import com.katiearose.sobriety.shared.AddictionStatistics
import com.katiearose.sobriety.shared.CacheHandler
import com.katiearose.sobriety.shared.badges
import com.katiearose.sobriety.shared.relapsesPerMonth
import com.katiearose.sobriety.shared.statistics
import com.katiearose.sobriety.utils.Feature
import com.katiearose.sobriety.utils.PRESS_SCALE_CARD
import com.katiearose.sobriety.utils.Trackers
import com.katiearose.sobriety.utils.animateCountUp
import com.katiearose.sobriety.utils.applyPressFeedback
import com.katiearose.sobriety.utils.badgeColumns
import com.katiearose.sobriety.utils.celebrateNewBadges
import com.katiearose.sobriety.utils.cancelBadgeGridAnimations
import com.katiearose.sobriety.utils.cancelEnter
import com.katiearose.sobriety.utils.cancelPressFeedback
import com.katiearose.sobriety.utils.compactDurationText
import com.katiearose.sobriety.utils.spokenDurationText
import com.katiearose.sobriety.utils.fillBadgeGrid
import com.katiearose.sobriety.utils.getSharedPref
import com.katiearose.sobriety.utils.isFeatureOn
import com.katiearose.sobriety.utils.staggerEnterViews
import com.katiearose.sobriety.utils.visibleBadges
import com.katiearose.sobriety.utils.setGentleFloat
import com.katiearose.sobriety.utils.write
import com.katiearose.sobriety.views.SlidingSelection
import kotlinx.datetime.TimeZone
import java.text.DateFormatSymbols
import kotlin.math.roundToInt

/**
 * Statistics (Sobriety Neo, both UI variants). Shown by the [com.katiearose.sobriety.activities.Statistics]
 * screen and, together with the badges of the selected entry ([ARG_SHOW_BADGES]), as the
 * "Progress" section of the new main screen.
 *
 * Shows one selection at a time instead of all trackers below each other (that was too cluttered):
 * 1. A selector at the top: "All" and one chip per tracker. The choice is remembered.
 * 2. Four tiles with the key numbers of the selection, durations in a short format ("3 mo 2 w").
 *    - All: entries, time clean in total, relapses in total, relapses in the last 30 days
 *    - One tracker: current streak, longest streak, relapses in the last 30 days, clean in total
 * 3. One chart at a time: relapses per month for "All"; for one tracker a toggle switches between
 *    relapses per month and the length of the attempts (with the average of the finished ones).
 *    Without any relapse there is nothing to compare, so a short hint replaces the chart.
 *
 * With [ARG_ENTRY] it shows only that entry, without the selector: part of the summary of an entry
 * ([com.katiearose.sobriety.activities.Summary]), which calls [playEntrance] when it scrolls into view.
 *
 * The numbers come from Statistics.kt in the shared module. The screen is built when it is
 * opened and when the selection changes; it does not tick, so it costs nothing while it is not
 * on screen.
 */
class StatisticsFragment : Fragment(), SectionPage {

    private lateinit var binding: ActivityStatisticsBinding

    companion object {
        /** Boolean argument: also show the badges of the selected entry (Progress section). */
        const val ARG_SHOW_BADGES = "show_badges"

        /** String argument: the name of the only entry to show (summary of an entry). */
        private const val ARG_ENTRY = "entry"

        fun forEntry(name: String) = StatisticsFragment().apply {
            arguments = Bundle().apply { putString(ARG_ENTRY, name) }
        }

        fun newInstance(showBadges: Boolean) = StatisticsFragment().apply {
            arguments = Bundle().apply { putBoolean(ARG_SHOW_BADGES, showBadges) }
        }

        private const val MONTHS = 12
        private const val MAX_ATTEMPT_BARS = 15
        private const val DAY_MILLIS = 24.0 * 60 * 60 * 1000

        /** Name of the selected tracker; missing or unknown means "All". */
        private const val PREF_SELECTED = "statistics_selected_tracker"
        /** Saved toggle state so "Attempt lengths" stays selected across rotations. */
        private const val STATE_CHART_ATTEMPTS = "state_chart_attempts"

        /** So much of the numbers or the chart has to be visible before they play their entrance. */
        private const val ENTRANCE_VISIBLE_DP = 80

        /** Wait until the badge cards have popped in before celebrating a new one. */
        private const val BADGE_CELEBRATE_DELAY_MS = 450L
    }

    /** The chart chosen with the toggle (survives rebuilding the content). */
    private var chartChoice = R.id.chart_per_month

    /** Name of the only entry to show, or null for the full screen with its selector. */
    private val onlyEntry: String? get() = arguments?.getString(ARG_ENTRY)

    /** The tracker shown at the moment (null = "All"); used by the chart toggle. */
    private var current: Addiction? = null

    /** Sliding highlight of the chips "All / entry …" (created with the first chip). */
    private var chipSelection: SlidingSelection? = null

    /** Sliding highlight of the toggle "Per month | Attempts". */
    private lateinit var toggleSelection: SlidingSelection

    /** Running count-ups of the tile numbers (cancelling one shows its final value). */
    private val tileAnimators = mutableListOf<Animator>()

    /**
     * True until the section was shown once: then tiles, numbers, bars and badges play their
     * entrance (the content is built earlier, while the section is still off-screen).
     */
    private var entrancePending = false

    /** The same for the chart alone, see [playEntrance]. */
    private var chartEntrancePending = false

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        binding = ActivityStatisticsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        if (savedInstanceState?.getBoolean(STATE_CHART_ATTEMPTS, false) == true) {
            chartChoice = R.id.chart_attempts
        }
        tileViews().forEach { it.applyPressFeedback(PRESS_SCALE_CARD) }
        toggleSelection = SlidingSelection.forToggle(
            binding.chartToggle,
            MaterialColors.getColor(view, com.google.android.material.R.attr.colorSecondaryContainer, 0)
        )
        // Not again after a rotation (the user has seen the section already).
        entrancePending = savedInstanceState == null
    }

    override fun onResume() {
        super.onResume()
        if (onlyEntry != null) {
            // The summary decides when, see playEntrance(). It shows no badges.
        } else if (entrancePending && Trackers.addictions.isNotEmpty()) {
            playEntrance()
            celebrateNewBadges(current, delayMs = BADGE_CELEBRATE_DELAY_MS)
        } else {
            // Badges earned since the section was last visible get their short celebration.
            celebrateNewBadges(current, delayMs = 0L)
        }
        binding.noData.setGentleFloat(true)
    }

    /** Lets the numbers count up and the bars grow, once: when the section is first seen. */
    private fun playEntrance() {
        entrancePending = false
        show(current, animateTiles = true)
    }

    /**
     * For [ARG_ENTRY]: plays the entrance of what can be seen, first the numbers and then the
     * chart, each once.
     *
     * @param visibleHeight how much of this view, from its top, is on the screen (pixels)
     */
    fun playEntrance(visibleHeight: Int) {
        if (view == null) return
        val enough = ENTRANCE_VISIBLE_DP * resources.displayMetrics.density
        if (entrancePending && visibleHeight >= enough) {
            entrancePending = false
            chartEntrancePending = true
            show(current, animateTiles = true, animateChart = false)
        }
        if (chartEntrancePending && visibleHeight >= binding.chartCard.top + enough) {
            chartEntrancePending = false
            showChart(current, System.currentTimeMillis(), animate = true)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_CHART_ATTEMPTS, chartChoice == R.id.chart_attempts)
    }

    override fun onStart() {
        super.onStart()
        refreshContent()
    }

    /**
     * Built every time the section or screen comes back (onStart, so a neighbouring section is
     * ready while the user swipes): entries or data may have changed.
     */
    override fun refreshContent() {
        if (view == null) return
        if (Trackers.ensureLoaded(requireContext())) CacheHandler(requireContext()).write()
        binding.trackerChips.setOnCheckedStateChangeListener(null)
        binding.trackerChips.removeAllViews()
        val addictions = Trackers.addictions
        onlyEntry?.let { name ->
            binding.trackerChips.visibility = View.GONE
            setUpChartToggle()
            // Deleted meanwhile: the summary closes itself.
            addictions.firstOrNull { it.name == name }?.let { show(it) }
            return
        }
        if (addictions.isEmpty()) {
            showEmpty()
            return
        }
        binding.trackerChips.visibility = View.VISIBLE
        binding.tiles.visibility = View.VISIBLE
        buildSelector(addictions)
    }

    override fun onPause() {
        cancelRunningAnimations()
        binding.noData.setGentleFloat(false)
        super.onPause()
    }

    override fun onDestroyView() {
        cancelRunningAnimations()
        super.onDestroyView()
    }

    private fun tileViews(): List<View> =
        listOf(binding.tile1.root, binding.tile2.root, binding.tile3.root, binding.tile4.root)

    private fun cancelRunningAnimations() {
        tileViews().forEach {
            it.cancelPressFeedback()
            it.cancelEnter()
        }
        cancelTileCountUps()
        chipSelection?.cancel()
        if (::toggleSelection.isInitialized) toggleSelection.cancel()
        cancelBadgeGridAnimations(binding.badgesGrid)
    }

    /** Stops the tile count-ups; each tile jumps to its final value. */
    private fun cancelTileCountUps() {
        val running = tileAnimators.toList()
        tileAnimators.clear()
        running.forEach { it.cancel() }
    }

    /** Without any tracker there is nothing to select: only a hint, no tiles and no chart. */
    private fun showEmpty() {
        binding.trackerChips.visibility = View.GONE
        binding.tiles.visibility = View.GONE
        binding.badgesSection.visibility = View.GONE
        showNoData(R.string.statistics_empty)
    }

    /** Hides the chart card and shows [text] in its place. */
    private fun showNoData(text: Int) {
        binding.chartCard.visibility = View.GONE
        binding.noData.visibility = View.VISIBLE
        binding.noData.setText(text)
        binding.noData.setGentleFloat(isResumed)
    }

    /**
     * Adds the chips ("All" + one per tracker) and selects the remembered one.
     *
     * Trackers are identified by name: names are unique (see the import, which renames
     * duplicates), and a name survives restarts, unlike a list position.
     */
    private fun buildSelector(addictions: List<Addiction>) {
        val remembered = requireContext().getSharedPref().getString(PREF_SELECTED, null)
        // null stands for "All".
        val choices: List<Addiction?> = listOf<Addiction?>(null) + addictions
        val chipIds = choices.map { addiction ->
            val chip: Chip = ItemStatisticsChipBinding.inflate(layoutInflater, binding.trackerChips, false).root
            chip.id = View.generateViewId()
            chip.text = addiction?.name ?: getString(R.string.statistics_all)
            // The selection highlight slides between the chips (colors taken from the first chip).
            if (chipSelection == null) chipSelection = SlidingSelection.forChips(binding.trackerChips, chip)
            SlidingSelection.prepareChip(chip)
            binding.trackerChips.addView(chip)
            chip.id
        }

        val selectedIndex = choices.indexOfFirst { it?.name == remembered }.coerceAtLeast(0)
        binding.trackerChips.check(chipIds[selectedIndex])
        chipSelection?.select(binding.trackerChips.findViewById(chipIds[selectedIndex]), animate = false)
        setUpChartToggle()
        show(choices[selectedIndex], animateTiles = false)
        // Scroll the selected chip into view once the chips have been laid out.
        binding.trackerChips.post {
            binding.trackerChips.findViewById<View>(chipIds[selectedIndex])?.let { chip ->
                (binding.trackerChips.parent as? View)?.scrollTo(chip.left, 0)
            }
        }

        binding.trackerChips.setOnCheckedStateChangeListener { _, checkedIds ->
            val index = chipIds.indexOf(checkedIds.firstOrNull() ?: return@setOnCheckedStateChangeListener)
            if (index < 0) return@setOnCheckedStateChangeListener
            val selected = choices[index]
            if (selected === current) return@setOnCheckedStateChangeListener
            chipSelection?.select(binding.trackerChips.findViewById(chipIds[index]), animate = true)
            requireContext().getSharedPref().edit {
                if (selected == null) remove(PREF_SELECTED) else putString(PREF_SELECTED, selected.name)
            }
            show(selected, animateTiles = true)
            celebrateNewBadges(selected, delayMs = BADGE_CELEBRATE_DELAY_MS)
        }
    }

    /** The toggle "Per month | Attempts". */
    private fun setUpChartToggle() {
        // Keep the chart the user chose (per month / attempts) when the content is rebuilt.
        binding.chartToggle.clearOnButtonCheckedListeners()
        binding.chartToggle.check(chartChoice)
        toggleSelection.select(binding.chartToggle.findViewById(chartChoice), animate = false)
        binding.chartToggle.addOnButtonCheckedListener { _, checkedId, isChecked ->
            // Called for the button that is unchecked as well; react only once, to the new one.
            if (isChecked) {
                toggleSelection.select(binding.chartToggle.findViewById(checkedId), animate = true)
                chartChoice = binding.chartToggle.checkedButtonId
                showChart(current, System.currentTimeMillis(), animate = true)
            }
        }
    }

    /** Fills the tiles and the chart for "All" ([addiction] == null) or one tracker. */
    private fun show(addiction: Addiction?, animateTiles: Boolean = false, animateChart: Boolean = animateTiles) {
        current = addiction
        tileViews().forEach { it.cancelEnter() }
        cancelTileCountUps()
        val now = System.currentTimeMillis()
        // The numbers count up when the user picks another entry (and on the first visit).
        if (addiction == null) showAllTiles(now, animateTiles) else showTrackerTiles(addiction, now, animateTiles)
        // The bars grow in when the user picks another entry, not when the content is only refreshed.
        showChart(addiction, now, animate = animateChart)
        // Progress section with statistics turned off (only the badges are on): no tiles, no chart.
        if (!requireContext().isFeatureOn(Feature.STATISTICS)) {
            binding.tiles.visibility = View.GONE
            binding.chartCard.visibility = View.GONE
            binding.noData.visibility = View.GONE
            binding.noData.setGentleFloat(false)
        } else if (animateTiles) {
            staggerEnterViews(tileViews(), slideOffsetDp = 16f)
        }
        showBadges(addiction, now, animateTiles)
    }

    /**
     * Progress section only: the badges of the selected entry, or for "All" a hint to choose one.
     * Hidden on the statistics screen and when badges are turned off (Settings → Features).
     */
    private fun showBadges(addiction: Addiction?, now: Long, animate: Boolean) {
        val show = arguments?.getBoolean(ARG_SHOW_BADGES) == true && requireContext().isFeatureOn(Feature.BADGES)
        binding.badgesSection.visibility = if (show) View.VISIBLE else View.GONE
        if (!show) {
            cancelBadgeGridAnimations(binding.badgesGrid)
            return
        }
        if (addiction == null) {
            binding.badgesTitle.setText(R.string.badges_choose_entry)
            cancelBadgeGridAnimations(binding.badgesGrid)
            binding.badgesGrid.removeAllViews()
            return
        }
        val states = requireContext().visibleBadges(addiction.badges(now, TimeZone.currentSystemDefault()))
        binding.badgesTitle.text = getString(R.string.badges_count, states.count { it.earned }, states.size)
        requireContext().fillBadgeGrid(binding.badgesGrid, states, requireContext().badgeColumns(), animate)
    }

    /**
     * A short pop and glow on badges of [addiction] that were earned since they were last shown.
     * Called only while the section is visible (the user must see it to count as "shown").
     */
    private fun celebrateNewBadges(addiction: Addiction?, delayMs: Long) {
        if (addiction == null || binding.badgesSection.visibility != View.VISIBLE) return
        val states = requireContext().visibleBadges(addiction.badges(System.currentTimeMillis(), TimeZone.currentSystemDefault()))
        requireContext().celebrateNewBadges(binding.badgesGrid, addiction.name, states, delayMs)
    }

    private fun showAllTiles(now: Long, animate: Boolean) {
        val all = Trackers.addictions.map { it.statistics(now) }
        setCountTile(binding.tile1, Trackers.addictions.size, R.string.statistics_entries, animate)
        setDurationTile(binding.tile2, all.sumOf { it.totalSober }, now, R.string.statistics_clean_total, animate)
        setCountTile(binding.tile3, all.sumOf { it.relapseCount }, R.string.statistics_relapses_total, animate)
        setCountTile(binding.tile4, all.sumOf { it.relapsesLast30Days }, R.string.statistics_relapses_30_days, animate)
    }

    private fun showTrackerTiles(addiction: Addiction, now: Long, animate: Boolean) {
        val st = addiction.statistics(now)
        // Only a running streak counts up; "Stopped" / "Not started" is a word, not a number.
        val streakCountUp: ((Float) -> String)? = if (addiction.status == Addiction.Status.Ongoing) {
            { f -> requireContext().compactDurationText((st.currentStreak * f).toLong(), now) }
        } else null
        setTile(
            binding.tile1, currentStreakText(addiction, st, now), R.string.statistics_current_streak,
            spoken = currentStreakText(addiction, st, now, spoken = true),
            countUp = streakCountUp.takeIf { animate }
        )
        setDurationTile(binding.tile2, st.longestStreak, now, R.string.statistics_longest_streak, animate)
        setCountTile(binding.tile3, st.relapsesLast30Days, R.string.statistics_relapses_30_days, animate)
        setDurationTile(binding.tile4, st.totalSober, now, R.string.statistics_clean_total, animate)
    }

    /**
     * Shows the chart for "All" ([addiction] == null) or one tracker, or a hint if there was no
     * relapse yet (a single attempt and an empty monthly chart say nothing).
     * @param animate let the bars grow from the bottom one after another (the user switched the
     *   chart or the entry); a plain refresh shows them at once
     */
    private fun showChart(addiction: Addiction?, now: Long, animate: Boolean = false) {
        val addictions = if (addiction == null) Trackers.addictions else listOf(addiction)
        val stats = addictions.map { it.statistics(now) }
        if (stats.sumOf { it.relapseCount } == 0) {
            showNoData(if (addiction == null) R.string.statistics_no_relapses_all else R.string.statistics_no_relapses)
            return
        }
        binding.noData.visibility = View.GONE
        binding.noData.setGentleFloat(false)
        binding.chartCard.visibility = View.VISIBLE
        // "All" has only the monthly chart: a plain title instead of the toggle.
        binding.chartToggle.visibility = if (addiction == null) View.GONE else View.VISIBLE
        binding.chartTitle.visibility = if (addiction == null) View.VISIBLE else View.GONE

        val attempts = addiction != null && binding.chartToggle.checkedButtonId == R.id.chart_attempts
        if (attempts) {
            val st = stats.single()
            val shown = st.attemptDurations.takeLast(MAX_ATTEMPT_BARS)
            val firstNumber = st.attemptDurations.size - shown.size + 1
            binding.chart.setData(
                shown.mapIndexed { i, ms -> "#${firstNumber + i}" to (ms / DAY_MILLIS).toFloat() },
                formatter = { days -> if (days < 10f) "%.1f".format(days) else "%.0f".format(days) },
                animate = animate
            )
            var caption = getString(R.string.statistics_caption_attempts, MAX_ATTEMPT_BARS)
            var spokenCaption = caption
            if (st.averageFinished > 0) {
                caption += "\n" + getString(R.string.statistics_average_attempt, requireContext().compactDurationText(st.averageFinished, now))
                // Screen readers get the average in full words (see spokenDurationText).
                spokenCaption += "\n" + getString(R.string.statistics_average_attempt, requireContext().spokenDurationText(st.averageFinished, now))
            }
            binding.chartCaption.text = caption
            binding.chartCaption.contentDescription = spokenCaption
        } else {
            val monthNames = DateFormatSymbols.getInstance().shortMonths
            val perMonth = relapsesPerMonth(addictions, now, MONTHS, TimeZone.currentSystemDefault())
            binding.chart.setData(
                perMonth.map { (month, count) -> monthNames[month.month - 1] to count.toFloat() },
                animate = animate
            )
            binding.chartCaption.setText(R.string.statistics_caption_months)
            binding.chartCaption.contentDescription = null
        }
    }

    /**
     * The current streak, or why there is none (stopped, or the start lies in the future).
     * @param spoken full words for screen readers instead of the short format
     */
    private fun currentStreakText(addiction: Addiction, st: AddictionStatistics, now: Long, spoken: Boolean = false): String =
        when (addiction.status) {
            Addiction.Status.Ongoing ->
                if (spoken) requireContext().spokenDurationText(st.currentStreak, now)
                else requireContext().compactDurationText(st.currentStreak, now)
            Addiction.Status.Stopped -> getString(R.string.statistics_stopped)
            Addiction.Status.Future -> getString(R.string.statistics_not_started)
        }

    /**
     * @param spoken what screen readers say for [value]; defaults to the value itself. Durations
     *   pass the full words (see [setDurationTile]).
     */
    private fun setTile(
        tile: ItemStatisticsTileBinding, value: String, label: Int, spoken: String = value,
        countUp: ((Float) -> String)? = null
    ) {
        tile.tileLabel.setText(label)
        // Read as one item by screen readers: "Current streak: 3 months 2 weeks".
        tile.root.contentDescription = "${getString(label)}: $spoken"
        // countUp turns a fraction (0..1) into the text shown on the way to the final value.
        if (countUp == null) {
            tile.tileValue.text = value
            return
        }
        requireContext().animateCountUp { f -> tile.tileValue.text = if (f >= 1f) value else countUp(f) }
            ?.let { tileAnimators += it }
    }

    /** A tile with a whole number, e.g. the number of relapses; [animate] counts it up from 0. */
    private fun setCountTile(tile: ItemStatisticsTileBinding, count: Int, label: Int, animate: Boolean) {
        setTile(tile, count.toString(), label, countUp = if (animate) { f -> (count * f).roundToInt().toString() } else null)
    }

    /**
     * A tile with a duration: short text on screen ("3 mo 2 w"), full words for screen readers.
     * [animate] lets the duration run up from 0 like a fast clock.
     */
    private fun setDurationTile(tile: ItemStatisticsTileBinding, millis: Long, now: Long, label: Int, animate: Boolean) {
        val context = requireContext()
        setTile(
            tile, context.compactDurationText(millis, now), label, context.spokenDurationText(millis, now),
            countUp = if (animate) { f -> context.compactDurationText((millis * f).toLong(), now) } else null
        )
    }
}
