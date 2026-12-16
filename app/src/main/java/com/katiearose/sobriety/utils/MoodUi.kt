package com.katiearose.sobriety.utils

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.katiearose.sobriety.R
import com.katiearose.sobriety.activities.DailyNotes
import com.katiearose.sobriety.activities.Main
import com.katiearose.sobriety.notifications.CheckInReminder
import com.katiearose.sobriety.shared.Addiction
import com.katiearose.sobriety.shared.Mood

/*
 * How the mood of the daily check-in (1 = very bad ... 5 = very good, see shared/CheckIns.kt) is
 * shown: a face symbol and a word.
 */

/**
 * Face symbols for the moods 1 to 5. Only emoji from Unicode 6.0, which every supported Android
 * version (5.0+) can draw without an extra font.
 */
private val MOOD_EMOJI = listOf("😢", "😞", "😶", "😊", "😄")

private val MOOD_NAMES = listOf(R.string.mood_1, R.string.mood_2, R.string.mood_3, R.string.mood_4, R.string.mood_5)

/** The face symbol of [mood] (clamped into the scale). */
fun moodEmoji(mood: Int): String = MOOD_EMOJI[mood.coerceIn(Mood.MIN, Mood.MAX) - Mood.MIN]

/** The word for [mood] (clamped into the scale), for example "Good". */
fun Context.moodName(mood: Int): String = getString(MOOD_NAMES[mood.coerceIn(Mood.MIN, Mood.MAX) - Mood.MIN])

/**
 * Opens the check-in sheet of an entry if [intent] came from the daily reminder notification
 * (extra [CheckInReminder.EXTRA_CHECK_IN]). With more than
 * one entry the user picks it first. The extra is removed, so a rotation does not open it again.
 */
fun Activity.handleCheckInIntent(intent: Intent?) {
    if (intent?.getBooleanExtra(CheckInReminder.EXTRA_CHECK_IN, false) != true) return
    // Started again from the recent apps: Android repeats the old intent, the reminder is old.
    if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
    intent.removeExtra(CheckInReminder.EXTRA_CHECK_IN)
    Trackers.ensureLoaded(this)
    // Offer the running entries without a check-in today; if that is only one, open it directly.
    val running = Main.addictions.filter { it.status == Addiction.Status.Ongoing }
    val candidates = CheckInReminder.missingToday(running).ifEmpty { Main.addictions.toList() }
    withChosenTracker(candidates.singleOrNull(), candidates) { chosen ->
        val position = Main.addictions.indexOfFirst { it === chosen }
        if (position >= 0) startActivity(
            Intent(this, DailyNotes::class.java)
                .putExtra(Main.EXTRA_ADDICTION_POSITION, position)
                .putExtra(DailyNotes.EXTRA_OPEN_CHECK_IN, true)
        )
    }
}

/**
 * Adds one button per mood (1..5, face symbol, read as the word) to [group], equally wide over
 * the full width (each would otherwise be at least 88 dp wide, and five do not fit on a phone).
 * @return the buttons by mood
 */
fun Context.addMoodButtons(group: MaterialButtonToggleGroup): Map<Int, MaterialButton> =
    (Mood.MIN..Mood.MAX).associateWith { mood ->
        MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            id = View.generateViewId()
            text = moodEmoji(mood)
            textSize = 22f
            minWidth = 0
            minimumWidth = 0
            setPadding(0, paddingTop, 0, paddingBottom)
            contentDescription = moodName(mood)
            group.addView(this, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
    }
