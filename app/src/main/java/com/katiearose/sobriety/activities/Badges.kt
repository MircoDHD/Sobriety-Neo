package com.katiearose.sobriety.activities

import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.katiearose.sobriety.R
import com.katiearose.sobriety.databinding.ActivityBadgesBinding
import com.katiearose.sobriety.databinding.ListItemBadgeBinding
import com.katiearose.sobriety.shared.Addiction
import com.katiearose.sobriety.shared.BadgeId
import com.katiearose.sobriety.shared.BadgeState
import com.katiearose.sobriety.shared.badges
import com.katiearose.sobriety.utils.applyThemes
import com.katiearose.sobriety.utils.getDateFormatPattern
import com.katiearose.sobriety.utils.getSharedPref
import com.katiearose.sobriety.utils.handleInfoMenuItem
import com.katiearose.sobriety.utils.loadAddictionFromIntent
import kotlinx.datetime.TimeZone
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/**
 * Badges of one entry (Sobriety Neo): a grid of all badges, earned ones with their date, the
 * others greyed out with their progress. The badges are calculated from the entry's data each
 * time (see `badges()` in the shared module); nothing extra is stored. Opened from the summary
 * screen.
 */
class Badges : AppCompatActivity() {

    /** Display name, explanation and symbol of a badge. */
    private data class BadgeLook(@StringRes val name: Int, @StringRes val text: Int, val symbol: String)

    private companion object {
        /** How transparent a badge that is not earned yet looks. */
        const val NOT_EARNED_ALPHA = 0.3f

        // Only emoji from Unicode 6.0 or older, which every supported Android version (5.0+)
        // can draw without an extra font; newer ones (medals) show as empty boxes on Android 5-6.
        val LOOKS = mapOf(
            BadgeId.FIRST_DAY to BadgeLook(R.string.badge_first_day, R.string.badge_first_day_text, "🌱"),
            BadgeId.ONE_WEEK to BadgeLook(R.string.badge_one_week, R.string.badge_one_week_text, "⭐"),
            BadgeId.ONE_MONTH to BadgeLook(R.string.badge_one_month, R.string.badge_one_month_text, "🌙"),
            BadgeId.THREE_MONTHS to BadgeLook(R.string.badge_three_months, R.string.badge_three_months_text, "🌿"),
            BadgeId.SIX_MONTHS to BadgeLook(R.string.badge_six_months, R.string.badge_six_months_text, "🌳"),
            BadgeId.ONE_YEAR to BadgeLook(R.string.badge_one_year, R.string.badge_one_year_text, "🎉"),
            BadgeId.TWO_YEARS to BadgeLook(R.string.badge_two_years, R.string.badge_two_years_text, "🌟"),
            BadgeId.FIVE_YEARS to BadgeLook(R.string.badge_five_years, R.string.badge_five_years_text, "👑"),
            BadgeId.PERSONAL_BEST to BadgeLook(R.string.badge_personal_best, R.string.badge_personal_best_text, "🏆"),
            BadgeId.COMEBACK to BadgeLook(R.string.badge_comeback, R.string.badge_comeback_text, "💪"),
            BadgeId.FIRST_CRAVING to BadgeLook(R.string.badge_first_craving, R.string.badge_first_craving_text, "👀"),
            BadgeId.TEN_CRAVINGS to BadgeLook(R.string.badge_ten_cravings, R.string.badge_ten_cravings_text, "🔍"),
            BadgeId.REASONS to BadgeLook(R.string.badge_reasons, R.string.badge_reasons_text, "💡"),
            BadgeId.SEVEN_NOTES to BadgeLook(R.string.badge_seven_notes, R.string.badge_seven_notes_text, "📓"),
        )
    }

    private lateinit var binding: ActivityBadgesBinding
    private lateinit var addiction: Addiction
    private lateinit var dateFormatter: DateTimeFormatter

    override fun onCreate(savedInstanceState: Bundle?) {
        applyThemes()
        super.onCreate(savedInstanceState)
        binding = ActivityBadgesBinding.inflate(layoutInflater)
        setContentView(binding.root)
        addiction = loadAddictionFromIntent() ?: run {
            finish()
            return
        }
        title = getString(R.string.badges)
        supportActionBar?.subtitle = addiction.name
        dateFormatter = DateTimeFormatter.ofPattern(getSharedPref().getDateFormatPattern())

        // Two columns on phones, more on wide screens (about 180 dp per badge).
        val widthDp = resources.configuration.screenWidthDp
        binding.badgeList.layoutManager = GridLayoutManager(this, (widthDp / 180).coerceIn(2, 5))
    }

    override fun onResume() {
        super.onResume()
        if (!::addiction.isInitialized) return
        // Recalculated every time: the data may have changed on another screen.
        val states = addiction.badges(System.currentTimeMillis(), TimeZone.currentSystemDefault())
        binding.badgesCount.text = getString(R.string.badges_count, states.count { it.earned }, states.size)
        // Earned badges first (in their usual order), then the rest.
        binding.badgeList.adapter = BadgeAdapter(states.sortedByDescending { it.earned })
    }

    private inner class BadgeAdapter(private val states: List<BadgeState>) :
        RecyclerView.Adapter<BadgeAdapter.Holder>() {

        override fun getItemCount() = states.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(ListItemBadgeBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val state = states[position]
            val look = LOOKS.getValue(state.id)
            val b = holder.b
            b.badgeSymbol.text = look.symbol
            b.badgeName.setText(look.name)
            b.badgeText.setText(look.text)
            // Only the symbol is dimmed, so the texts keep their full contrast.
            b.badgeSymbol.alpha = if (state.earned) 1f else NOT_EARNED_ALPHA
            if (state.earned) {
                b.badgeProgress.visibility = View.GONE
                b.badgeStatus.text = state.earnedAtMillis?.let { millis ->
                    getString(R.string.badge_earned_on,
                        dateFormatter.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())))
                } ?: getString(R.string.badge_earned)
            } else {
                val percent = (state.progress * 100).roundToInt().coerceIn(0, 99)
                b.badgeProgress.visibility = View.VISIBLE
                b.badgeProgress.progress = percent
                b.badgeStatus.text = getString(R.string.badge_progress, percent)
            }
        }

        inner class Holder(val b: ListItemBadgeBinding) : RecyclerView.ViewHolder(b.root)
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_info, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        handleInfoMenuItem(item.itemId, R.string.badges, R.string.info_badges) || super.onOptionsItemSelected(item)
}
