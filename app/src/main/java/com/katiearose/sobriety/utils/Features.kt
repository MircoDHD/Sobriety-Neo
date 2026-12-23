package com.katiearose.sobriety.utils

import android.content.Context
import androidx.annotation.StringRes
import com.katiearose.sobriety.R

/**
 * Feature groups that the user can turn off (Sobriety Neo, Settings → Features). All are on by
 * default. Turning a group off only HIDES it: buttons, menu entries, sections of the new UI and
 * its notifications disappear, but no data is deleted, so turning it on again brings everything
 * back.
 *
 * The counter, the relapse button, the timeline and the settings are the core of the app and can
 * not be turned off.
 *
 * @property prefKey key of the switch in the default shared preferences
 * @property title name of the switch in the settings
 * @property summary what the group contains, shown below the switch
 */
enum class Feature(val prefKey: String, @StringRes val title: Int, @StringRes val summary: Int) {
    /** Savings: card button and text, savings screen, money / time spent in the relapse sheet. */
    SAVINGS("feature_savings", R.string.feature_savings, R.string.feature_savings_summary),

    /** Milestones: card button, milestone screen, milestone notifications. */
    MILESTONES("feature_milestones", R.string.feature_milestones, R.string.feature_milestones_summary),

    /** Daily check-in: mood and daily notes, the note after a relapse, the reminder. */
    CHECK_IN("feature_check_in", R.string.feature_check_in, R.string.feature_check_in_summary),

    /** Healthy habits: card in the check-in section, their screens, card on Help now, reminders. */
    HABITS("feature_habits", R.string.feature_habits, R.string.feature_habits_summary),

    /** "Help now" with the personal reasons. */
    HELP_NOW("feature_help_now", R.string.feature_help_now, R.string.feature_help_now_summary),

    /** Craving log. */
    CRAVINGS("feature_cravings", R.string.feature_cravings, R.string.feature_cravings_summary),

    /** Statistics screen. */
    STATISTICS("feature_statistics", R.string.feature_statistics, R.string.feature_statistics_summary),

    /** Badges. */
    BADGES("feature_badges", R.string.feature_badges, R.string.feature_badges_summary);
}

/** True if the user has not turned [feature] off (default: on). */
fun Context.isFeatureOn(feature: Feature): Boolean = getSharedPref().getBoolean(feature.prefKey, true)
