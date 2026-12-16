package com.katiearose.sobriety.utils

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import androidx.annotation.StringRes
import com.katiearose.sobriety.R
import com.katiearose.sobriety.databinding.ListItemBadgeBinding
import com.katiearose.sobriety.shared.BadgeId
import com.katiearose.sobriety.shared.BadgeState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/*
 * Drawing the badges (Sobriety Neo, see Badges.kt in the shared module). Used by the badges screen
 * and by the "Progress" section of the new main screen.
 */

/** Display name, explanation and symbol of a badge. */
private data class BadgeLook(@StringRes val name: Int, @StringRes val text: Int, val symbol: String)

private object BadgeLooks {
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

/** How transparent the symbol of a badge that is not earned yet looks. */
private const val NOT_EARNED_ALPHA = 0.3f

/**
 * Fills [container] (a vertical LinearLayout) with one card per badge, [columns] per row. Earned
 * badges come first and show their date; the others show their progress, with a dimmed symbol.
 */
fun Context.fillBadgeGrid(container: LinearLayout, states: List<BadgeState>, columns: Int) {
    container.removeAllViews()
    val dateFormatter = DateTimeFormatter.ofPattern(getSharedPref().getDateFormatPattern())
    val inflater = LayoutInflater.from(this)
    var row: LinearLayout? = null
    states.sortedByDescending { it.earned }.forEachIndexed { index, state ->
        if (index % columns == 0) {
            row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            container.addView(row)
        }
        val b = ListItemBadgeBinding.inflate(inflater, row, false)
        bindBadge(b, state, dateFormatter)
        // Equal width per column; the margins of the card layout are kept.
        val params = (b.root.layoutParams as LinearLayout.LayoutParams).apply { width = 0; weight = 1f }
        row!!.addView(b.root, params)
    }
    // Fill up the last row so its cards keep the same width as the others.
    val last = row
    if (last != null) repeat(columns - last.childCount) {
        last.addView(View(this), LinearLayout.LayoutParams(0, 0, 1f))
    }
}

private fun Context.bindBadge(b: ListItemBadgeBinding, state: BadgeState, dateFormatter: DateTimeFormatter) {
    val look = BadgeLooks.LOOKS.getValue(state.id)
    b.badgeSymbol.text = look.symbol
    b.badgeName.setText(look.name)
    b.badgeText.setText(look.text)
    // Only the symbol is dimmed, so the texts keep their full contrast.
    b.badgeSymbol.alpha = if (state.earned) 1f else NOT_EARNED_ALPHA
    if (state.earned) {
        b.badgeProgress.visibility = View.GONE
        b.badgeStatus.text = state.earnedAtMillis?.let { millis ->
            getString(R.string.badge_earned_on, dateFormatter.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())))
        } ?: getString(R.string.badge_earned)
    } else {
        val percent = (state.progress * 100).roundToInt().coerceIn(0, 99)
        b.badgeProgress.visibility = View.VISIBLE
        b.badgeProgress.progress = percent
        b.badgeStatus.text = getString(R.string.badge_progress, percent)
    }
}

/** Two columns on phones, more on wide screens (about 180 dp per badge). */
fun Context.badgeColumns(): Int = (resources.configuration.screenWidthDp / 180).coerceIn(2, 5)

/**
 * The badges to show: badges that reward a turned-off feature group (Settings → Features) are
 * left out, for example the craving badges when the craving log is off.
 */
fun Context.visibleBadges(states: List<BadgeState>): List<BadgeState> = states.filter { state ->
    val feature = when (state.id) {
        BadgeId.FIRST_CRAVING, BadgeId.TEN_CRAVINGS -> Feature.CRAVINGS
        BadgeId.REASONS -> Feature.HELP_NOW
        BadgeId.SEVEN_NOTES -> Feature.CHECK_IN
        else -> null
    }
    feature == null || isFeatureOn(feature)
}
