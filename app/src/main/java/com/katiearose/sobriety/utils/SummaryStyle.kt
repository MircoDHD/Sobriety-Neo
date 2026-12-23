package com.katiearose.sobriety.utils

import android.app.Activity
import android.content.Context
import androidx.annotation.StringRes
import androidx.core.content.edit
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.katiearose.sobriety.R

/**
 * How the summary of an entry shows the units of the counter (Sobriety Neo). Chosen in the menu of
 * that screen or in Settings → Entries and screens; the same for all entries.
 *
 * @property key stored in the preferences, do not change
 */
enum class SummaryStyle(val key: String, @StringRes val label: Int) {
    /** Tall bars with the number inside, as in the original app. */
    BARS("bars", R.string.summary_style_bars),

    /** The number above a thin bar, with the percentage. */
    SLIM("slim", R.string.summary_style_slim),

    /** Rings next to each other with the number in the middle. */
    RINGS("rings", R.string.summary_style_rings),

    /** Tiles with large numbers, without any progress. */
    NUMBERS("numbers", R.string.summary_style_numbers),

    OFF("off", R.string.summary_style_off);

    /** Rings and tiles stand next to each other, bars below each other. */
    val isGrid get() = this == RINGS || this == NUMBERS
}

const val PREF_SUMMARY_STYLE = "summary_style"

fun Context.summaryStyle(): SummaryStyle {
    val key = getSharedPref().getString(PREF_SUMMARY_STYLE, null)
    return SummaryStyle.entries.firstOrNull { it.key == key } ?: SummaryStyle.BARS
}

/** Lets the user choose the style right on the summary; [onChosen] runs after it was saved. */
fun Activity.showSummaryStyleDialog(onChosen: () -> Unit) {
    val dialog = MaterialAlertDialogBuilder(this)
        .setTitle(R.string.summary_style)
        .setSingleChoiceItems(SummaryStyle.entries.map { getString(it.label) }.toTypedArray(), summaryStyle().ordinal) { d, which ->
            getSharedPref().edit { putString(PREF_SUMMARY_STYLE, SummaryStyle.entries[which].key) }
            d.dismiss()
            onChosen()
        }
        .setNegativeButton(android.R.string.cancel, null)
        .create()
    AppLock.secureDialog(dialog)
    dialog.show()
}
