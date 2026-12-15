package com.katiearose.sobriety.utils

import android.content.Context
import androidx.core.content.edit

/*
 * Persistence helpers for the Tutorials screen (first-start flag and per-topic completion).
 *
 * All flags live in the default SharedPreferences (via [getSharedPref]) so they stay strictly
 * local to each app variant (neo and classic have separate application IDs) without requiring
 * changes to the user's tracker JSON file.
 */

/**
 * SharedPreferences key recording whether the tutorial screen has already been shown (or dismissed)
 * on first app launch. Keeping the exact key name stable prevents showing the welcome prompt again
 * after app updates.
 */
const val PREF_TUTORIAL_SHOWN = "tutorial_shown"

/**
 * Prefix for per-topic completion booleans in SharedPreferences.
 *
 * Storing one boolean per topic ID avoids `SharedPreferences.getStringSet`, whose returned mutable
 * reference is unsafe to modify in place on older Android versions.
 */
private const val PREF_TOPIC_DONE_PREFIX = "tutorial_topic_done_"

/**
 * Returns `true` when the app should open the tutorial automatically on launch because the user
 * has not seen or dismissed it yet (`tutorial_shown` is `false`).
 */
fun Context.shouldShowTutorialOnStart(): Boolean =
    !getSharedPref().getBoolean(PREF_TUTORIAL_SHOWN, false)

/**
 * Marks the first-start tutorial as shown (`tutorial_shown = true`) so subsequent app launches go
 * straight to the main screen. The user can still open the tutorial anytime from Settings.
 */
fun Context.markTutorialShown() {
    getSharedPref().edit {
        putBoolean(PREF_TUTORIAL_SHOWN, true)
    }
}

/**
 * Returns `true` if the user has already viewed the tutorial topic identified by [id].
 *
 * @param id stable topic identifier from [TutorialTopic.id]
 */
fun Context.isTutorialTopicDone(id: String): Boolean =
    getSharedPref().getBoolean(PREF_TOPIC_DONE_PREFIX + id, false)

/**
 * Records that the user finished viewing the tutorial topic identified by [id], so a check mark
 * appears next to it in the topic list.
 *
 * @param id stable topic identifier from [TutorialTopic.id]
 */
fun Context.markTutorialTopicDone(id: String) {
    getSharedPref().edit {
        putBoolean(PREF_TOPIC_DONE_PREFIX + id, true)
    }
}
