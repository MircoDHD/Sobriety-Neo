package com.katiearose.sobriety.activities

import com.katiearose.sobriety.R
import com.katiearose.sobriety.utils.handleInfoMenuItem
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.doOnPreDraw
import androidx.core.view.isVisible
import androidx.core.widget.NestedScrollView
import androidx.lifecycle.Lifecycle
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.SimpleItemAnimator
import com.katiearose.sobriety.ProgressBarAdapter
import com.katiearose.sobriety.databinding.ActivitySummaryBinding
import com.katiearose.sobriety.fragments.StatisticsFragment
import com.katiearose.sobriety.shared.Addiction
import com.katiearose.sobriety.shared.calculateSavings
import com.katiearose.sobriety.shared.primaryCurrency
import com.katiearose.sobriety.shared.statistics
import com.katiearose.sobriety.utils.*

/**
 * "Summary" screen of one addiction: a progress bar for each unit of the running counter
 * (months, days, hours, ...), below it what was saved ([SavingsOverview]) and the statistics of this
 * entry ([StatisticsFragment]). Opened by tapping a card on the main screen.
 *
 * How the units of the counter look, or that they are hidden, is the user's choice ([SummaryStyle]).
 *
 * The lower two only appear if they have something to say: savings if there are any, statistics
 * after the first relapse (before that every number would be the current streak). Each one plays
 * its count-up when it is scrolled into view for the first time.
 */
class Summary : AppCompatActivity() {

    private companion object {
        /** So much of the savings has to be on the screen before they count up. */
        const val ENTRANCE_VISIBLE_DP = 96

        /** Least width of a ring or tile. */
        const val GRID_CELL_DP = 112
    }

    private lateinit var binding: ActivitySummaryBinding
    private lateinit var addiction: Addiction
    private lateinit var progressAdapter: ProgressBarAdapter
    private lateinit var overview: SavingsOverview

    /** True until the savings were seen once; not after a rotation. */
    private var savingsEntrancePending = false

    // One timer that refreshes the bars once per second, only while this screen is visible.
    // (Previously every adapter started its own endless timer that was never stopped.)
    private val tickHandler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            progressAdapter.update()
            // The savings grow every second, too.
            if (binding.savingsSection.isVisible) overview.update(currentSavings())
            // A stopped addiction does not change anymore, so there is no need to keep updating.
            if (addiction.status == Addiction.Status.Ongoing) tickHandler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        applyThemes()
        super.onCreate(savedInstanceState)
        binding = ActivitySummaryBinding.inflate(layoutInflater)
        setContentView(binding.root)
        addiction = loadAddictionFromIntent() ?: run {
            finish()
            return
        }
        title = addiction.name

        progressAdapter = ProgressBarAdapter(addiction, this)
        binding.progressBarList.layoutManager = GridLayoutManager(this, 1)
        binding.progressBarList.adapter = progressAdapter
        // No flashing animation when a bar changes every second.
        (binding.progressBarList.itemAnimator as SimpleItemAnimator).supportsChangeAnimations = false

        overview = SavingsOverview(binding.savingsRows)
        savingsEntrancePending = savedInstanceState == null
        binding.summaryScroll.setOnScrollChangeListener(
            NestedScrollView.OnScrollChangeListener { _, _, _, _, _ -> playVisibleEntrances() }
        )
    }

    /** Shows the units in the chosen style; it can be changed here and in the settings. */
    private fun applyStyle() {
        val style = summaryStyle()
        progressAdapter.style = style
        // As many rings or tiles side by side as fit.
        val width = minOf(resources.displayMetrics.widthPixels, resources.getDimensionPixelSize(R.dimen.max_content_width))
        val columns = (width / (GRID_CELL_DP * resources.displayMetrics.density)).toInt().coerceIn(3, 6)
        (binding.progressBarList.layoutManager as GridLayoutManager).spanCount = if (style.isGrid) columns else 1
        // Rings and tiles start at the edge of the cards below.
        val padding = if (style.isGrid) (8 * resources.displayMetrics.density).toInt() else 0
        binding.progressBarList.setPadding(padding, 0, padding, 0)
        binding.progressBarList.isVisible = style != SummaryStyle.OFF
        binding.summaryEmpty.isVisible = style == SummaryStyle.OFF &&
            !binding.savingsSection.isVisible && !binding.statisticsSection.isVisible
    }

    private fun currentSavings(): List<SavingsRow> = savingsRows(addiction.calculateSavings(), addiction.primaryCurrency)

    /** Entries, relapses and settings may have changed on another screen. */
    override fun onStart() {
        super.onStart()
        if (!::overview.isInitialized) return
        val savings = if (isFeatureOn(Feature.SAVINGS)) currentSavings() else emptyList()
        binding.savingsSection.isVisible = savings.isNotEmpty()
        overview.show(savings, animate = false)

        val showStatistics = isFeatureOn(Feature.STATISTICS) &&
            addiction.statistics(System.currentTimeMillis()).relapseCount > 0
        binding.statisticsSection.isVisible = showStatistics
        if (showStatistics && statisticsFragment() == null) supportFragmentManager.beginTransaction()
            .add(R.id.statistics_container, StatisticsFragment.forEntry(addiction.name)).commitNow()
        applyStyle()
    }

    private fun statisticsFragment() =
        supportFragmentManager.findFragmentById(R.id.statistics_container) as? StatisticsFragment

    /** Starts the count-ups of the parts that are on the screen now. */
    private fun playVisibleEntrances() {
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        /** How much of [section], from its top, is above the lower edge of the screen (pixels). */
        fun visibleHeight(section: View) =
            if (section.isVisible) binding.summaryScroll.scrollY + binding.summaryScroll.height - section.top else 0
        if (savingsEntrancePending &&
            visibleHeight(binding.savingsSection) >= ENTRANCE_VISIBLE_DP * resources.displayMetrics.density
        ) {
            savingsEntrancePending = false
            overview.show(currentSavings(), animate = true)
        }
        statisticsFragment()?.playEntrance(visibleHeight(binding.statisticsSection) - binding.statisticsContainer.top)
    }

    override fun onResume() {
        super.onResume()
        // Start (or restart) the one-second timer; the first update happens right away.
        if (::progressAdapter.isInitialized) {
            tickHandler.removeCallbacks(tick)
            tickHandler.post(tick)
            // After the layout, when it is known what is on the screen.
            binding.summaryScroll.doOnPreDraw { playVisibleEntrances() }
        }
    }

    override fun onPause() {
        // Screen is no longer visible: stop the timer.
        tickHandler.removeCallbacks(tick)
        if (::overview.isInitialized) overview.cancel()
        super.onPause()
    }

    /** Opens another screen for the same entry (same position in the list). */
    private fun openForThisEntry(cls: Class<*>) = startActivity(
        android.content.Intent(this, cls).putExtra(Main.EXTRA_ADDICTION_POSITION, checkValidIntentData())
    )

    // Top bar (Sobriety Neo): "Help now", "i" (see utils/InfoUtils.kt), and in the overflow menu
    // the badges, the craving log and the personal reasons of this entry.
    override fun onCreateOptionsMenu(menu: android.view.Menu): Boolean {
        menuInflater.inflate(R.menu.menu_summary, menu)
        // Entries of feature groups that are turned off are hidden.
        menu.findItem(R.id.help_now)?.isVisible = isFeatureOn(Feature.HELP_NOW)
        menu.findItem(R.id.reasons)?.isVisible = isFeatureOn(Feature.HELP_NOW)
        menu.findItem(R.id.cravings)?.isVisible = isFeatureOn(Feature.CRAVINGS)
        menu.findItem(R.id.badges)?.isVisible = isFeatureOn(Feature.BADGES)
        return true
    }

    override fun onOptionsItemSelected(item: android.view.MenuItem): Boolean {
        when (item.itemId) {
            R.id.help_now -> openHelpNow(addiction)
            R.id.cravings -> openForThisEntry(Cravings::class.java)
            R.id.badges -> openForThisEntry(Badges::class.java)
            R.id.reasons -> showEditReasonsDialog(addiction) {}
            R.id.summary_style -> showSummaryStyleDialog {
                applyStyle()
                // More of the sections below may be on the screen now.
                binding.summaryScroll.doOnPreDraw { playVisibleEntrances() }
            }
            else -> return handleInfoMenuItem(item.itemId, R.string.summary, R.string.info_summary) ||
                super.onOptionsItemSelected(item)
        }
        return true
    }
}
