package com.katiearose.sobriety.utils

import android.content.Context
import android.widget.Button
import androidx.core.content.edit
import com.katiearose.sobriety.R
import com.katiearose.sobriety.activities.Main
import com.katiearose.sobriety.shared.Addiction

/*
 * Which entry a section of the new main screen shows (Sobriety Neo), for sections that show one
 * entry at a time (craving log, progress). The choice is remembered by name: names are unique and,
 * unlike a list position, survive restarts and changes of the order.
 */

/** The remembered entry for [key], or the first entry if none (or an unknown one) is remembered. */
fun Context.selectedEntry(key: String): Addiction? {
    val name = getSharedPref().getString(key, null)
    return Main.addictions.firstOrNull { it.name == name } ?: Main.addictions.firstOrNull()
}

/** Remembers [addiction] as the entry shown for [key]. */
fun Context.rememberSelectedEntry(key: String, addiction: Addiction) =
    getSharedPref().edit { putString(key, addiction.name) }

/**
 * Makes [button] the entry selector of a section: it shows the name of [current] with a ▾, and a
 * tap lets the user pick another entry, which is remembered for [key] and passed to [onChosen].
 */
fun Button.bindEntrySelector(key: String, current: Addiction?, onChosen: (Addiction) -> Unit) {
    // With only one entry there is nothing to choose: plain name, no ▾, not clickable.
    val canChoose = Main.addictions.size > 1
    text = current?.let { if (canChoose) context.getString(R.string.entry_selector, it.name) else it.name }.orEmpty()
    contentDescription = current?.let { context.getString(R.string.entry_selector_a11y, it.name) }
    isClickable = canChoose
    if (!canChoose) {
        setOnClickListener(null)
        isClickable = false
        return
    }
    setOnClickListener {
        context.withChosenTracker(null) { chosen ->
            context.rememberSelectedEntry(key, chosen)
            onChosen(chosen)
        }
    }
}
