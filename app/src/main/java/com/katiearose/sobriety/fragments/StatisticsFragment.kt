package com.katiearose.sobriety.fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.core.content.edit
import com.google.android.material.chip.Chip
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
import com.katiearose.sobriety.utils.applyPressFeedback
import com.katiearose.sobriety.utils.badgeColumns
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
import com.katiearose.sobriety.utils.write
import kotlinx.datetime.TimeZone
import java.text.DateFormatSymbols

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
 * The numbers come from Statistics.kt in the shared module. The screen is built when it is
 * opened and when the selection changes; it does not tick, so it costs nothing while it is not
 * on screen.
 */
class StatisticsFragment : Fragment(), SectionPage {

    private lateinit var binding: ActivityStatisticsBinding

    companion object {
        /** Boolean argument: also show the badges of the selected entry (Progress section). */
        const val ARG_SHOW_BADGES = "show_badges"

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
    }

    /** The chart chosen with the toggle (survives rebuilding the content). */
    private var chartChoice = R.id.chart_per_month

    /** The tracker shown at the moment (null = "All"); used by the chart toggle. */
    private var current: Addiction? = null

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
        cancelBadgeGridAnimations(binding.badgesGrid)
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
            binding.trackerChips.addView(chip)
            chip.id
        }

        val selectedIndex = choices.indexOfFirst { it?.name == remembered }.coerceAtLeast(0)
        binding.trackerChips.check(chipIds[selectedIndex])
        // Keep the chart the user chose (per month / attempts) when the content is rebuilt.
        binding.chartToggle.clearOnButtonCheckedListeners()
        binding.chartToggle.check(chartChoice)
        binding.chartToggle.addOnButtonCheckedListener { _, _, isChecked ->
            // Called for the button that is unchecked as well; react only once, to the new one.
            if (isChecked) {
                chartChoice = binding.chartToggle.checkedButtonId
                showChart(current, System.currentTimeMillis(), animate = true)
            }
        }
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
            requireContext().getSharedPref().edit {
                if (selected == null) remove(PREF_SELECTED) else putString(PREF_SELECTED, selected.name)
            }
            show(selected, animateTiles = true)
        }
    }

    /** Fills the tiles and the chart for "All" ([addiction] == null) or one tracker. */
    private fun show(addiction: Addiction?, animateTiles: Boolean = false) {
        current = addiction
        tileViews().forEach { it.cancelEnter() }
        val now = System.currentTimeMillis()
        if (addiction == null) showAllTiles(now) else showTrackerTiles(addiction, now)
        // The bars grow in when the user picks another entry, not when the content is only refreshed.
        showChart(addiction, now, animate = animateTiles)
        // Progress section with statistics turned off (only the badges are on): no tiles, no chart.
        if (!requireContext().isFeatureOn(Feature.STATISTICS)) {
            binding.tiles.visibility = View.GONE
            binding.chartCard.visibility = View.GONE
            binding.noData.visibility = View.GONE
        } else if (animateTiles) {
            staggerEnterViews(tileViews(), slideOffsetDp = 16f)
        }
        showBadges(addiction, now)
    }

    /**
     * Progress section only: the badges of the selected entry, or for "All" a hint to choose one.
     * Hidden on the statistics screen and when badges are turned off (Settings → Features).
     */
    private fun showBadges(addiction: Addiction?, now: Long) {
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
        requireContext().fillBadgeGrid(binding.badgesGrid, states, requireContext().badgeColumns())
    }

    private fun showAllTiles(now: Long) {
        val all = Trackers.addictions.map { it.statistics(now) }
        setTile(binding.tile1, Trackers.addictions.size.toString(), R.string.statistics_entries)
        setDurationTile(binding.tile2, all.sumOf { it.totalSober }, now, R.string.statistics_clean_total)
        setTile(binding.tile3, all.sumOf { it.relapseCount }.toString(), R.string.statistics_relapses_total)
        setTile(binding.tile4, all.sumOf { it.relapsesLast30Days }.toString(), R.string.statistics_relapses_30_days)
    }

    private fun showTrackerTiles(addiction: Addiction, now: Long) {
        val st = addiction.statistics(now)
        setTile(
            binding.tile1, currentStreakText(addiction, st, now), R.string.statistics_current_streak,
            spoken = currentStreakText(addiction, st, now, spoken = true)
        )
        setDurationTile(binding.tile2, st.longestStreak, now, R.string.statistics_longest_streak)
        setTile(binding.tile3, st.relapsesLast30Days.toString(), R.string.statistics_relapses_30_days)
        setDurationTile(binding.tile4, st.totalSober, now, R.string.statistics_clean_total)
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
    private fun setTile(tile: ItemStatisticsTileBinding, value: String, label: Int, spoken: String = value) {
        tile.tileValue.text = value
        tile.tileLabel.setText(label)
        // Read as one item by screen readers: "Current streak: 3 months 2 weeks".
        tile.root.contentDescription = "${getString(label)}: $spoken"
    }

    /** A tile with a duration: short text on screen ("3 mo 2 w"), full words for screen readers. */
    private fun setDurationTile(tile: ItemStatisticsTileBinding, millis: Long, now: Long, label: Int) {
        val context = requireContext()
        setTile(tile, context.compactDurationText(millis, now), label, context.spokenDurationText(millis, now))
    }
}
