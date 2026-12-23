package com.katiearose.sobriety.utils

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.katiearose.sobriety.BuildConfig
import com.katiearose.sobriety.R

/**
 * One page inside a modular tutorial topic.
 *
 * All user-visible strings are referenced by resource ID (see `res/values/strings_tutorial.xml`)
 * rather than hard-coded text so copy stays decoupled from UI logic and ready for translation.
 *
 * @property iconRes existing vector drawable resource shown at the top of the page card
 * @property titleRes heading resource of the page
 * @property bodyRes body text resource (1-3 short sentences)
 */
data class TutorialPage(
    @DrawableRes val iconRes: Int,
    @StringRes val titleRes: Int,
    @StringRes val bodyRes: Int
)

/**
 * A self-contained, short tutorial module displayed as a card in the tutorial topic list.
 *
 * Keeping topics small (2-4 pages each) lets users learn one feature at a time without forcing
 * them through a long linear onboarding flow.
 *
 * @property id stable identifier used by [isTutorialTopicDone] and [markTutorialTopicDone];
 *   do not rename existing IDs so check marks survive updates
 * @property iconRes existing vector drawable resource shown on the topic card
 * @property titleRes title shown on the topic card and in the top bar while viewing
 * @property summaryRes one-line description shown on the topic card
 * @property pages ordered 2-4 pages shown in the topic viewer
 */
data class TutorialTopic(
    val id: String,
    @DrawableRes val iconRes: Int,
    @StringRes val titleRes: Int,
    @StringRes val summaryRes: Int,
    val pages: List<TutorialPage>
)

/**
 * Catalogue of modular tutorial topics shared by both product flavors (`neo` and `classic`).
 *
 * Both flavors compile `src/main`, so flavor-specific features—such as swipeable tabs, card sort
 * order, hideable card buttons and the card progress ring—are gated on [BuildConfig.NEW_UI] so
 * Classic users never read instructions for UI elements that do not exist in their app.
 */
object TutorialContent {

    /**
     * Builds the ordered list of tutorial topics for the active UI variant.
     *
     * @param isNewUi `true` for the `neo` flavor ([BuildConfig.NEW_UI]), `false` for `classic`
     */
    fun topics(isNewUi: Boolean = BuildConfig.NEW_UI): List<TutorialTopic> = listOf(
        gettingStarted(),
        hardMoments(),
        yourHistory(),
        savings(),
        milestones(isNewUi),
        looksAndTabs(isNewUi),
        widget(),
        privacyAndBackup()
    )

    /** Topic (Sobriety Neo): "Help now", craving log, reasons, healthy habits and badges. */
    private fun hardMoments() = TutorialTopic(
        id = "hard_moments",
        iconRes = R.drawable.favorite_24px,
        titleRes = R.string.tutorial_topic_help_title,
        summaryRes = R.string.tutorial_topic_help_summary,
        pages = listOf(
            TutorialPage(
                iconRes = R.drawable.favorite_24px,
                titleRes = R.string.tutorial_help_p1_title,
                bodyRes = R.string.tutorial_help_p1_body
            ),
            TutorialPage(
                iconRes = R.drawable.edit_note_24px,
                titleRes = R.string.tutorial_help_p2_title,
                bodyRes = R.string.tutorial_help_p2_body
            ),
            TutorialPage(
                iconRes = R.drawable.check_24px,
                titleRes = R.string.tutorial_help_p4_title,
                bodyRes = R.string.tutorial_help_p4_body
            ),
            TutorialPage(
                iconRes = R.drawable.emoji_flags,
                titleRes = R.string.tutorial_help_p3_title,
                bodyRes = R.string.tutorial_help_p3_body
            )
        )
    )

    /** Topic a: adding entries, calendar-correct counter, relapses and per-screen (i) help. */
    private fun gettingStarted() = TutorialTopic(
        id = "getting_started",
        iconRes = R.drawable.add_24px,
        titleRes = R.string.tutorial_topic_start_title,
        summaryRes = R.string.tutorial_topic_start_summary,
        pages = listOf(
            TutorialPage(
                iconRes = R.drawable.add_24px,
                titleRes = R.string.tutorial_start_p1_title,
                bodyRes = R.string.tutorial_start_p1_body
            ),
            TutorialPage(
                iconRes = R.drawable.hourglass_bottom,
                titleRes = R.string.tutorial_start_p2_title,
                bodyRes = R.string.tutorial_start_p2_body
            ),
            TutorialPage(
                iconRes = R.drawable.ic_reset,
                titleRes = R.string.tutorial_start_p3_title,
                bodyRes = R.string.tutorial_start_p3_body
            ),
            TutorialPage(
                iconRes = R.drawable.info_24px,
                titleRes = R.string.tutorial_start_p4_title,
                bodyRes = R.string.tutorial_start_p4_body
            )
        )
    )

    /** Topic b: timeline attempts, editing/adding past relapses and statistics charts. */
    private fun yourHistory() = TutorialTopic(
        id = "history",
        iconRes = R.drawable.view_timeline_24,
        titleRes = R.string.tutorial_topic_history_title,
        summaryRes = R.string.tutorial_topic_history_summary,
        pages = listOf(
            TutorialPage(
                iconRes = R.drawable.view_timeline_24,
                titleRes = R.string.tutorial_history_p1_title,
                bodyRes = R.string.tutorial_history_p1_body
            ),
            TutorialPage(
                iconRes = R.drawable.add_24px,
                titleRes = R.string.tutorial_history_p2_title,
                bodyRes = R.string.tutorial_history_p2_body
            ),
            TutorialPage(
                iconRes = R.drawable.bar_chart_24px,
                titleRes = R.string.tutorial_history_p3_title,
                bodyRes = R.string.tutorial_history_p3_body
            )
        )
    )

    /** Topic c: money, time and custom savings plus relapse cost subtraction. */
    private fun savings() = TutorialTopic(
        id = "savings",
        iconRes = R.drawable.credit_card,
        titleRes = R.string.tutorial_topic_savings_title,
        summaryRes = R.string.tutorial_topic_savings_summary,
        pages = listOf(
            TutorialPage(
                iconRes = R.drawable.credit_card,
                titleRes = R.string.tutorial_savings_p1_title,
                bodyRes = R.string.tutorial_savings_p1_body
            ),
            TutorialPage(
                iconRes = R.drawable.ic_reset,
                titleRes = R.string.tutorial_savings_p2_title,
                bodyRes = R.string.tutorial_savings_p2_body
            )
        )
    )

    /**
     * Topic d: milestone goals, default milestones for new entries and visual progress.
     * Mentions the card progress ring only in the `neo` variant where cards draw a ring.
     */
    private fun milestones(isNewUi: Boolean) = TutorialTopic(
        id = "milestones",
        iconRes = R.drawable.emoji_flags,
        titleRes = R.string.tutorial_topic_milestones_title,
        summaryRes = R.string.tutorial_topic_milestones_summary,
        pages = listOf(
            TutorialPage(
                iconRes = R.drawable.emoji_flags,
                titleRes = R.string.tutorial_milestones_p1_title,
                bodyRes = R.string.tutorial_milestones_p1_body
            ),
            TutorialPage(
                iconRes = R.drawable.hourglass_bottom,
                titleRes = R.string.tutorial_milestones_p2_title,
                bodyRes = if (isNewUi) {
                    R.string.tutorial_milestones_p2_body_neo
                } else {
                    R.string.tutorial_milestones_p2_body_classic
                }
            ),
            // Added with the milestone notifications (notifications/MilestoneNotifier.kt).
            TutorialPage(
                iconRes = R.drawable.emoji_flags,
                titleRes = R.string.tutorial_milestones_p3_title,
                bodyRes = R.string.tutorial_milestones_p3_body
            )
        )
    )

    /**
     * Topic e: display customization.
     *
     * `neo` covers per-entry display options, hideable card buttons, swipeable tabs and card sort
     * order; `classic` has no tabs, custom card sorting or hideable buttons, so it shows a focused
     * topic on display options only.
     */
    private fun looksAndTabs(isNewUi: Boolean): TutorialTopic = if (isNewUi) {
        TutorialTopic(
            id = "looks_and_tabs",
            iconRes = R.drawable.tune_24px,
            titleRes = R.string.tutorial_topic_looks_title_neo,
            summaryRes = R.string.tutorial_topic_looks_summary_neo,
            pages = listOf(
                TutorialPage(
                    iconRes = R.drawable.tune_24px,
                    titleRes = R.string.tutorial_looks_p1_title_neo,
                    bodyRes = R.string.tutorial_looks_p1_body_neo
                ),
                // "Largest unit shown" (DisplaySettings.largestUnit): 45 days instead of months.
                TutorialPage(
                    iconRes = R.drawable.hourglass_bottom,
                    titleRes = R.string.tutorial_looks_style_title,
                    bodyRes = R.string.tutorial_looks_style_body
                ),
                TutorialPage(
                    iconRes = R.drawable.more_horiz_24px,
                    titleRes = R.string.tutorial_looks_p2_title_neo,
                    bodyRes = R.string.tutorial_looks_p2_body_neo
                ),
                TutorialPage(
                    iconRes = R.drawable.ic_baseline_settings_24,
                    titleRes = R.string.tutorial_looks_p3_title_neo,
                    bodyRes = R.string.tutorial_looks_p3_body_neo
                )
            )
        )
    } else {
        TutorialTopic(
            id = "looks_and_tabs",
            iconRes = R.drawable.tune_24px,
            titleRes = R.string.tutorial_topic_looks_title_classic,
            summaryRes = R.string.tutorial_topic_looks_summary_classic,
            pages = listOf(
                TutorialPage(
                    iconRes = R.drawable.tune_24px,
                    titleRes = R.string.tutorial_looks_p1_title_classic,
                    bodyRes = R.string.tutorial_looks_p1_body_classic
                ),
                // "Largest unit shown" (DisplaySettings.largestUnit): 45 days instead of months.
                TutorialPage(
                    iconRes = R.drawable.hourglass_bottom,
                    titleRes = R.string.tutorial_looks_style_title,
                    bodyRes = R.string.tutorial_looks_style_body
                ),
                TutorialPage(
                    iconRes = R.drawable.ic_baseline_settings_24,
                    titleRes = R.string.tutorial_looks_p2_title_classic,
                    bodyRes = R.string.tutorial_looks_p2_body_classic
                )
            )
        )
    }

    /** Topic: the home screen widgets (widget/StreakWidget.kt), added after the first draft. */
    private fun widget() = TutorialTopic(
        id = "widget",
        iconRes = R.drawable.bar_chart_24px,
        titleRes = R.string.tutorial_topic_widget_title,
        summaryRes = R.string.tutorial_topic_widget_summary,
        pages = listOf(
            TutorialPage(
                iconRes = R.drawable.bar_chart_24px,
                titleRes = R.string.tutorial_widget_p1_title,
                bodyRes = R.string.tutorial_widget_p1_body
            ),
            TutorialPage(
                iconRes = R.drawable.info_24px,
                titleRes = R.string.tutorial_widget_p2_title,
                bodyRes = R.string.tutorial_widget_p2_body
            )
        )
    )

    /** Topic f: offline privacy, manual export/import backups and opt-in anonymous diagnostics. */
    private fun privacyAndBackup() = TutorialTopic(
        id = "privacy_and_backup",
        iconRes = R.drawable.ic_baseline_settings_24,
        titleRes = R.string.tutorial_topic_privacy_title,
        summaryRes = R.string.tutorial_topic_privacy_summary,
        pages = listOf(
            TutorialPage(
                iconRes = R.drawable.info_24px,
                titleRes = R.string.tutorial_privacy_p1_title,
                bodyRes = R.string.tutorial_privacy_p1_body
            ),
            TutorialPage(
                iconRes = R.drawable.ic_baseline_settings_24,
                titleRes = R.string.tutorial_privacy_p2_title,
                bodyRes = R.string.tutorial_privacy_p2_body
            ),
            TutorialPage(
                iconRes = R.drawable.edit_note_24px,
                titleRes = R.string.tutorial_privacy_p3_title,
                bodyRes = R.string.tutorial_privacy_p3_body
            ),
            // Added with the app lock (utils/AppLock.kt).
            TutorialPage(
                iconRes = R.drawable.ic_baseline_settings_24,
                titleRes = R.string.tutorial_privacy_lock_title,
                bodyRes = R.string.tutorial_privacy_lock_body
            )
        )
    )
}
