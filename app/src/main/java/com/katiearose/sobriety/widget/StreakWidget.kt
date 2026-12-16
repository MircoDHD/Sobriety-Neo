package com.katiearose.sobriety.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.edit
import com.katiearose.sobriety.R
import com.katiearose.sobriety.activities.Main
import com.katiearose.sobriety.shared.Addiction
import com.katiearose.sobriety.shared.nextMilestone
import com.katiearose.sobriety.utils.DiagnosticsLog
import com.katiearose.sobriety.utils.Trackers
import com.katiearose.sobriety.utils.currentAttemptElapsed
import com.katiearose.sobriety.utils.getSharedPref
import com.katiearose.sobriety.utils.Feature
import com.katiearose.sobriety.utils.isFeatureOn
import com.katiearose.sobriety.utils.milestoneText
import com.katiearose.sobriety.utils.streakProgressPerMille

/**
 * Home screen widget "Streak" (Sobriety Neo): the number of days of the current attempt of one
 * entry, a bar towards the next milestone and an optional label.
 *
 * There are several variants (sizes), each its own provider class because Android lists every
 * provider as a separate widget: [StreakWidget] (2x2), [StreakWidgetSmall] (1x1, number only) and
 * [StreakWidgetWide] (4x1) and [StreakWidgetCover] (cover screen of flip phones). All share this code and the set-up screen; [Variant] says which parts
 * a layout has room for. Every layout has the same view ids.
 *
 * Which entry a widget shows and which label it has is chosen in [StreakWidgetConfigure] and
 * stored in the app preferences per widget id (see [WidgetSettings]). Entries are identified by
 * their name, which is unique in the app.
 *
 * Updates: Android calls [onUpdate] about every 30 minutes (streak_widget_info.xml), and the app
 * calls [updateAll] every time it saves data (utils/Utils.kt, CacheHandler.write()), so a relapse
 * or an edit is visible right away.
 *
 * Privacy: nothing is sent anywhere; the widget only reads the local data file. No names or
 * numbers go into the diagnostics log.
 */
open class StreakWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { update(context, manager, it) }
    }

    /** A widget was removed from the home screen: forget its settings. */
    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        appWidgetIds.forEach { WidgetSettings.delete(context, it) }
    }

    /**
     * What a layout has room for.
     * @property layout the RemoteViews layout (same as initialLayout in its widget info xml)
     */
    enum class Variant(val layout: Int, val label: Boolean, val bar: Boolean, val next: Boolean) {
        NORMAL(R.layout.widget_streak, label = true, bar = true, next = true),
        SMALL(R.layout.widget_streak_small, label = false, bar = false, next = false),
        WIDE(R.layout.widget_streak_wide, label = true, bar = true, next = true),
        COVER(R.layout.widget_streak_cover, label = true, bar = true, next = true);

        companion object {
            /** The variant of a placed widget, from the layout Android has on record for it. */
            fun of(manager: AppWidgetManager, widgetId: Int): Variant {
                val layout = manager.getAppWidgetInfo(widgetId)?.initialLayout
                return values().firstOrNull { it.layout == layout } ?: NORMAL
            }
        }
    }

    companion object {

        /** All provider classes; a new variant must be added here and in the manifest. */
        private val PROVIDERS = listOf(
            StreakWidget::class.java, StreakWidgetSmall::class.java, StreakWidgetWide::class.java,
            StreakWidgetCover::class.java
        )

        /** Redraws every streak widget of every variant, e.g. after the app saved. Never throws. */
        fun updateAll(context: Context) {
            try {
                val manager = AppWidgetManager.getInstance(context) ?: return
                val ids = PROVIDERS.flatMap { manager.getAppWidgetIds(ComponentName(context, it)).toList() }
                ids.forEach { update(context, manager, it) }
            } catch (e: Exception) {
                // A widget problem must never break saving the data.
                DiagnosticsLog.event("widget_update_failed", "type" to e.javaClass.simpleName)
            }
        }

        /** Draws one widget from the current data. */
        fun update(context: Context, manager: AppWidgetManager, widgetId: Int) {
            // The app process may have been started just for the widget: load the data first.
            Trackers.ensureLoaded(context)
            val settings = WidgetSettings.load(context, widgetId)
            val variant = Variant.of(manager, widgetId)
            val views = RemoteViews(context.packageName, variant.layout)

            // Tapping the widget opens the app (an immutable intent, as Android 12+ requires).
            // The three home widgets use @android:id/background on their root so Android 12+
            // launchers recognize and clip the rounded background; the cover widget keeps
            // widget_root untouched.
            val open = PendingIntent.getActivity(
                context, 0,
                Intent(context, Main::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val rootId = if (variant == Variant.COVER) R.id.widget_root else android.R.id.background
            views.setOnClickPendingIntent(rootId, open)

            // Without settings (a cover screen or launcher that skips the set-up screen) the first
            // entry is shown, without a name. With settings, the chosen entry.
            val addiction = if (settings == null) Trackers.addictions.firstOrNull()
            else Trackers.addictions.firstOrNull { it.name == settings.entryName }
            if (addiction == null) {
                // No entries at all, or the chosen entry was deleted.
                views.setViewVisibility(R.id.widget_label, View.GONE)
                views.setTextViewText(R.id.widget_days, "–")
                views.setTextViewText(R.id.widget_unit, context.getString(R.string.widget_entry_missing))
                views.setViewVisibility(R.id.widget_progress, View.GONE)
                views.setViewVisibility(R.id.widget_next, View.GONE)
                manager.updateAppWidget(widgetId, views)
                return
            }

            // Label: the name, an own label, or nothing (the default, for privacy).
            val label = when {
                settings == null -> null
                // The cover screen is also visible while the phone is locked: never the name
                // there, only an own label (if one was chosen).
                settings.showName && variant != Variant.COVER -> addiction.name
                settings.ownLabel.isNotBlank() -> settings.ownLabel
                else -> null
            }
            views.setViewVisibility(R.id.widget_label, if (label == null || !variant.label) View.GONE else View.VISIBLE)
            views.setTextViewText(R.id.widget_label, label ?: "")

            val now = System.currentTimeMillis()
            val days = addiction.currentAttemptElapsed(now).totalDays.toInt()
            views.setTextViewText(R.id.widget_days, days.toString())
            views.setTextViewText(
                R.id.widget_unit,
                when (addiction.status) {
                    Addiction.Status.Ongoing -> context.resources.getQuantityString(R.plurals.days_label, days)
                    Addiction.Status.Stopped -> context.getString(R.string.widget_stopped)
                    Addiction.Status.Future -> context.getString(R.string.widget_not_started)
                }
            )
            views.setViewVisibility(R.id.widget_progress, if (variant.bar) View.VISIBLE else View.GONE)
            views.setProgressBar(R.id.widget_progress, 1000, addiction.streakProgressPerMille(now), false)

            // No "next milestone" when milestones are turned off (Settings → Features).
            val next = if (addiction.status == Addiction.Status.Ongoing && context.isFeatureOn(Feature.MILESTONES))
                addiction.nextMilestone(now) else null
            views.setViewVisibility(R.id.widget_next, if (next == null || !variant.next) View.GONE else View.VISIBLE)
            if (next != null) {
                views.setTextViewText(R.id.widget_next, context.getString(R.string.widget_next, context.milestoneText(next.first)))
            }
            manager.updateAppWidget(widgetId, views)
        }
    }
}

/** 1x1 variant of [StreakWidget]: only the number of days. */
class StreakWidgetSmall : StreakWidget()

/** 4x1 variant of [StreakWidget]: days, label, bar and next milestone in one row. */
class StreakWidgetWide : StreakWidget()

/**
 * Variant for the cover screen of flip phones (Samsung Galaxy Z Flip "Flex Window"): large,
 * white on black. Registered with Samsung's extra meta-data in the manifest.
 */
class StreakWidgetCover : StreakWidget()

/**
 * What one widget shows. Stored in the app preferences with the widget id in the key, because
 * Android only gives the widget an id and nothing else.
 *
 * @property entryName name of the entry (names are unique in the app)
 * @property showName show the entry name on the home screen
 * @property ownLabel shown instead when the name is hidden; empty = no label
 */
data class WidgetSettings(val entryName: String, val showName: Boolean, val ownLabel: String) {
    companion object {
        private fun key(id: Int, part: String) = "widget_${id}_$part"

        fun load(context: Context, id: Int): WidgetSettings? {
            val pref = context.getSharedPref()
            val name = pref.getString(key(id, "entry"), null) ?: return null
            return WidgetSettings(
                name,
                pref.getBoolean(key(id, "show_name"), false),
                pref.getString(key(id, "label"), "") ?: ""
            )
        }

        fun save(context: Context, id: Int, settings: WidgetSettings) = context.getSharedPref().edit {
            putString(key(id, "entry"), settings.entryName)
            putBoolean(key(id, "show_name"), settings.showName)
            putString(key(id, "label"), settings.ownLabel)
        }

        fun delete(context: Context, id: Int) = context.getSharedPref().edit {
            remove(key(id, "entry"))
            remove(key(id, "show_name"))
            remove(key(id, "label"))
        }
    }
}
