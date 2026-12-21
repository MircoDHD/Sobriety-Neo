package com.katiearose.sobriety.utils

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import androidx.annotation.StringRes
import androidx.core.content.edit
import com.google.android.material.card.MaterialCardView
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
    // Only widely supported Unicode 6.0 emoji, which every Android version can draw without an extra font.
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

private const val BADGE_START_SCALE = 0.92f
private const val BADGE_ENTER_MS = 240L
private const val BADGE_STAGGER_MS = 30L
private const val BADGE_SYMBOL_POP_OFFSET_MS = 140L

/** How far the symbol of a newly earned badge grows in its celebration pop. */
private const val NEW_BADGE_POP_SCALE = 1.45f

/**
 * Setting (not shown to the user) with the badges the user has already seen, per entry:
 * "BADGE_ID:entry name", plus "*:entry name" once an entry was shown at all. Lets
 * [celebrateNewBadges] tell which badges are new. Local only, like all settings.
 */
private const val PREF_BADGES_SEEN = "badges_seen"

/**
 * Fills [container] (a vertical LinearLayout) with one card per badge, [columns] per row. Earned
 * badges come first and show their date; the others show their progress, with a dimmed symbol.
 * With [animate], cards appear staggered with a fade and small scale and earned badge symbols do
 * one short pop (only when the grid is visible: the Progress section fills it off-screen without).
 */
fun Context.fillBadgeGrid(container: LinearLayout, states: List<BadgeState>, columns: Int, animate: Boolean = true) {
    cancelBadgeGridAnimations(container)
    container.removeAllViews()
    val dateFormatter = DateTimeFormatter.ofPattern(getSharedPref().getDateFormatPattern())
    val inflater = LayoutInflater.from(this)
    var row: LinearLayout? = null
    val cards = mutableListOf<View>()
    val earnedSymbols = mutableListOf<Pair<Int, View>>()
    states.sortedByDescending { it.earned }.forEachIndexed { index, state ->
        if (index % columns == 0) {
            row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                // Cancel running card/symbol animators if the screen closes mid-animation.
                addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                    override fun onViewAttachedToWindow(v: View) = Unit
                    override fun onViewDetachedFromWindow(v: View) {
                        v.removeOnAttachStateChangeListener(this)
                        cancelBadgeRowAnimations(v as LinearLayout)
                    }
                })
            }
            container.addView(row)
        }
        val b = ListItemBadgeBinding.inflate(inflater, row, false)
        bindBadge(b, state, dateFormatter)
        b.root.setTag(R.id.tag_badge_id, state.id)
        b.root.applyPressFeedback(PRESS_SCALE_CARD)
        // Equal width per column; the margins of the card layout are kept.
        val params = (b.root.layoutParams as LinearLayout.LayoutParams).apply { width = 0; weight = 1f }
        row!!.addView(b.root, params)
        cards.add(b.root)
        if (state.earned) earnedSymbols.add(index to b.badgeSymbol)
    }
    // Fill up the last row so its cards keep the same width as the others.
    val last = row
    if (last != null) repeat(columns - last.childCount) {
        last.addView(View(this), LinearLayout.LayoutParams(0, 0, 1f))
    }
    if (animate && animationsEnabled() && cards.isNotEmpty()) {
        staggerEnterViews(
            cards,
            slideOffsetDp = 0f,
            startScale = BADGE_START_SCALE,
            durationMs = BADGE_ENTER_MS,
            staggerMs = BADGE_STAGGER_MS
        )
        for ((index, symbol) in earnedSymbols) {
            val cardDelay = minOf(index, MAX_STAGGER_STEPS) * BADGE_STAGGER_MS
            symbol.pop(peakScale = 1.18f, startDelay = cardDelay + BADGE_SYMBOL_POP_OFFSET_MS)
        }
    }
}

/**
 * Celebrates the badges of the entry [entryName] that were earned since the user last saw its
 * badges: their symbol pops bigger than usual and the card glows briefly, after [delayMs] (so the
 * cards of a freshly filled grid have popped in first). Then all earned badges count as seen.
 *
 * The first time an entry's badges are shown nothing is celebrated (otherwise every old badge
 * would celebrate after an update); from then on only new ones do. Call it only while the grid
 * is visible.
 */
fun Context.celebrateNewBadges(container: LinearLayout, entryName: String, states: List<BadgeState>, delayMs: Long) {
    val prefs = getSharedPref()
    val seen = prefs.getStringSet(PREF_BADGES_SEEN, null).orEmpty()
    val marker = "*:$entryName"
    val earned = states.filter { it.earned }.map { it.id }
    val newOnes = if (marker in seen) earned.filter { "${it.name}:$entryName" !in seen }.toSet() else emptySet()
    val updated = HashSet(seen).apply {
        add(marker)
        earned.forEach { add("${it.name}:$entryName") }
    }
    if (updated != seen) prefs.edit { putStringSet(PREF_BADGES_SEEN, updated) }
    if (newOnes.isEmpty() || !animationsEnabled()) return
    for (i in 0 until container.childCount) {
        val row = container.getChildAt(i) as? LinearLayout ?: continue
        for (j in 0 until row.childCount) {
            val card = row.getChildAt(j) as? MaterialCardView ?: continue
            if (card.getTag(R.id.tag_badge_id) !in newOnes) continue
            card.findViewById<View>(R.id.badge_symbol)?.pop(peakScale = NEW_BADGE_POP_SCALE, startDelay = delayMs)
            card.postDelayed({ if (card.isAttachedToWindow) card.highlightBriefly() }, delayMs)
        }
    }
}

/**
 * Cancels any running badge card and symbol animations inside [container] and restores their
 * resting state without altering the dimmed alpha of unearned badge symbols.
 */
fun cancelBadgeGridAnimations(container: LinearLayout) {
    for (i in 0 until container.childCount) {
        val row = container.getChildAt(i) as? LinearLayout ?: continue
        cancelBadgeRowAnimations(row)
    }
}

private fun cancelBadgeRowAnimations(row: LinearLayout) {
    for (i in 0 until row.childCount) {
        val card = row.getChildAt(i) ?: continue
        card.cancelPressFeedback()
        card.cancelEnter()
        card.findViewById<View>(R.id.badge_symbol)?.cancelPop()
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

/**
 * Two columns on phones, up to 4 on wide screens (about 180 dp per badge), bounded by
 * `max_content_width` so badges fit comfortably inside the centered wide-screen container.
 */
fun Context.badgeColumns(): Int {
    val maxWidthDp = (resources.getDimension(R.dimen.max_content_width) / resources.displayMetrics.density).toInt()
    val effectiveWidthDp = minOf(resources.configuration.screenWidthDp, maxWidthDp)
    return (effectiveWidthDp / 180).coerceIn(2, 5)
}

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
