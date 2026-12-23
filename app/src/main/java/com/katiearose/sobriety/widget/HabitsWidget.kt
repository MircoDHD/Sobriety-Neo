package com.katiearose.sobriety.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.katiearose.sobriety.R
import com.katiearose.sobriety.activities.Habits
import com.katiearose.sobriety.shared.Habit
import com.katiearose.sobriety.shared.nextHabitDayAt
import com.katiearose.sobriety.shared.shownOn
import com.katiearose.sobriety.shared.withDone
import com.katiearose.sobriety.shared.withoutMark
import com.katiearose.sobriety.utils.DiagnosticsLog
import com.katiearose.sobriety.utils.Feature
import com.katiearose.sobriety.utils.HabitMarkSource
import com.katiearose.sobriety.utils.HabitStore
import com.katiearose.sobriety.utils.currentHabitDay
import com.katiearose.sobriety.utils.habitAmount
import com.katiearose.sobriety.utils.habitDayEndHour
import com.katiearose.sobriety.utils.habitDayHint
import com.katiearose.sobriety.utils.isFeatureOn
import com.katiearose.sobriety.utils.markHabit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

/**
 * Home screen widget "Healthy habits" (Sobriety Neo): today's habits as a list that scrolls. Every
 * habit has a mark that can be tapped: a gray cross (still open) becomes a green check (done), and
 * back. A dash means skipped. The title opens the list of all habits in the app.
 *
 * How it works: the launcher shows the list. On Android 12+ it gets all rows together with the
 * rest of the widget; before that it asks a service for them ([HabitsWidgetService]). A tap arrives
 * as a broadcast ([HabitsWidgetReceiver]). The widget is
 * redrawn after every change of the habits ([HabitStore.update]), at the start of a new day (an
 * alarm that does not wake the phone) and about every 30 minutes by Android.
 *
 * Privacy: unlike the streak widget it can not hide the names, they are its content. It is only
 * there if the user adds it, and the explanations say that it is visible while the app is locked.
 */
class HabitsWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) = updateAll(context)

    override fun onEnabled(context: Context) = DiagnosticsLog.event("habits_widget", "on" to true)

    /** The last habits widget was removed: this cancels the alarm. */
    override fun onDisabled(context: Context) {
        DiagnosticsLog.event("habits_widget", "on" to false)
        updateAll(context)
    }

    companion object {
        private const val REQUEST_OPEN = 4230
        private const val REQUEST_TAP = 4231
        private const val REQUEST_NEW_DAY = 4232

        /** The refresh for a new day may come this much later, to save battery. */
        private const val WINDOW_MILLIS = 10L * 60 * 1000

        /** Redraws all habits widgets. Never throws: this must not break saving the data. */
        fun updateAll(context: Context) {
            try {
                val manager = AppWidgetManager.getInstance(context) ?: return
                val ids = manager.getAppWidgetIds(ComponentName(context, HabitsWidget::class.java))
                scheduleNewDay(context, ids.isNotEmpty())
                if (ids.isEmpty()) return
                manager.updateAppWidget(ids, build(context))
                // Before Android 12 the rows are not part of that; this makes the service build them
                // again. Not on newer versions: there it could bring back the old title and count.
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S)
                    manager.notifyAppWidgetViewDataChanged(ids, R.id.widget_habits_list)
            } catch (e: Exception) {
                DiagnosticsLog.event("habits_widget_failed", "type" to e.javaClass)
            }
        }

        /** The whole widget: title, hint after midnight, rows, text for an empty list, taps. */
        private fun build(context: Context): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_habits)
            val on = context.isFeatureOn(Feature.HABITS)
            val data = HabitStore.load(context)
            val today = context.currentHabitDay()
            val shown = if (on) data.shownOn(today) else emptyList()

            // The launcher would show the text of the layout in the phone's language, not the app's.
            views.setTextViewText(R.id.widget_habits_title, context.getString(R.string.habits))
            // Skipped habits are out of the count, like in the app.
            val counted = shown.filter { !it.isSkipped(today) }
            val done = counted.count { it.isDone(today) }
            val countVisibility = if (counted.isEmpty()) View.GONE else View.VISIBLE
            views.setTextViewText(R.id.widget_habits_count, "$done/${counted.size}")
            views.setContentDescription(
                R.id.widget_habits_count, context.getString(R.string.habits_done_today, done, counted.size)
            )
            views.setViewVisibility(R.id.widget_habits_count, countVisibility)
            views.setProgressBar(R.id.widget_habits_progress, counted.size, done, false)
            views.setViewVisibility(R.id.widget_habits_progress, countVisibility)
            val hint = if (shown.isEmpty()) null else context.habitDayHint()
            views.setTextViewText(R.id.widget_habits_hint, hint.orEmpty())
            views.setViewVisibility(R.id.widget_habits_hint, if (hint == null) View.GONE else View.VISIBLE)
            views.setTextViewText(
                R.id.widget_habits_empty,
                context.getString(
                    when {
                        !on -> R.string.feature_off_hint
                        data.habits.all { it.archived } -> R.string.widget_habits_none
                        else -> R.string.habits_none_today
                    }
                )
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val rows = RemoteViews.RemoteCollectionItems.Builder().setHasStableIds(true).setViewTypeCount(1)
                for (habit in shown) rows.addItem(rowId(habit), row(context, habit, today))
                views.setRemoteAdapter(R.id.widget_habits_list, rows.build())
            } else views.setRemoteAdapter(R.id.widget_habits_list, Intent(context, HabitsWidgetService::class.java))
            views.setEmptyView(R.id.widget_habits_list, R.id.widget_habits_empty)

            val open = PendingIntent.getActivity(
                context, REQUEST_OPEN,
                Intent(context, Habits::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_habits_header, open)
            views.setOnClickPendingIntent(R.id.widget_habits_empty, open)

            // One intent for all rows; each row adds which habit was tapped. For that it has to be
            // mutable. It names the receiver of this app explicitly, which is not exported.
            val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            views.setPendingIntentTemplate(
                R.id.widget_habits_list,
                PendingIntent.getBroadcast(
                    context, REQUEST_TAP,
                    Intent(context, HabitsWidgetReceiver::class.java).setAction(HabitsWidgetReceiver.ACTION_TAP),
                    PendingIntent.FLAG_UPDATE_CURRENT or mutable
                )
            )
            return views
        }

        /** Stays the same for a habit, so the launcher can keep its row (and the running animation). */
        internal fun rowId(habit: Habit) = habit.id.hashCode().toLong()

        /** One habit of the list with the mark of [today]. */
        internal fun row(context: Context, habit: Habit, today: LocalDate): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_habit_row)
            views.setTextViewText(R.id.widget_habit_symbol, habit.symbol)
            views.setTextViewText(R.id.widget_habit_name, habit.name)
            val skipped = habit.isSkipped(today)
            val done = habit.isDone(today)
            views.setTextViewText(R.id.widget_habit_amount, context.habitAmount(habit, today))
            views.setViewVisibility(R.id.widget_habit_amount, if (habit.isMeasured && !skipped) View.VISIBLE else View.GONE)

            val state = when {
                done -> R.string.habit_done
                skipped -> R.string.habit_skipped
                else -> R.string.habit_not_marked
            }
            // Only the mark reacts, so scrolling over a name never changes anything.
            val tap = HabitsWidgetReceiver.tapExtras(habit.id, today, wantDone = !done)
            val description = "${habit.name}: ${context.getString(state)}"

            // Android 12+: a check box (layout-v31). It changes at once with its animation, before
            // the app has even saved the mark. A skipped day has a third state, so it is a picture.
            val checkBox = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !skipped
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                views.setViewVisibility(R.id.widget_habit_toggle, if (checkBox) View.VISIBLE else View.GONE)
                views.setViewVisibility(R.id.widget_habit_mark, if (checkBox) View.GONE else View.VISIBLE)
                if (checkBox) {
                    views.setCompoundButtonChecked(R.id.widget_habit_toggle, done)
                    // The box itself says "checked"; the description only needs the name.
                    views.setContentDescription(R.id.widget_habit_toggle, habit.name)
                    views.setOnCheckedChangeResponse(
                        R.id.widget_habit_toggle, RemoteViews.RemoteResponse.fromFillInIntent(tap)
                    )
                }
            }
            if (!checkBox) {
                views.setImageViewResource(
                    R.id.widget_habit_mark,
                    when {
                        done -> R.drawable.habit_mark_done
                        skipped -> R.drawable.habit_mark_skipped
                        else -> R.drawable.habit_mark_open
                    }
                )
                views.setContentDescription(R.id.widget_habit_mark, description)
                views.setOnClickFillInIntent(R.id.widget_habit_mark, tap)
            }
            return views
        }

        /** Sets the alarm that shows the new day, or cancels it if there is no widget. */
        private fun scheduleNewDay(context: Context, needed: Boolean) {
            val alarms = context.getSystemService(AlarmManager::class.java) ?: return
            val intent = PendingIntent.getBroadcast(
                context, REQUEST_NEW_DAY,
                Intent(context, HabitsWidgetReceiver::class.java).setAction(HabitsWidgetReceiver.ACTION_NEW_DAY),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            if (!needed) return alarms.cancel(intent)
            val next = nextHabitDayAt(System.currentTimeMillis(), TimeZone.currentSystemDefault(), context.habitDayEndHour())
            // RTC without WAKEUP: nobody sees the widget while the screen is off, so it waits.
            alarms.setWindow(AlarmManager.RTC, next, WINDOW_MILLIS, intent)
        }
    }
}

/** Builds the rows of [HabitsWidget] for launchers before Android 12. Only the system can connect to it. */
class HabitsWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = Rows(applicationContext)

    /** The rows; Android calls these functions in the background. */
    private class Rows(private val context: Context) : RemoteViewsFactory {
        private var today: LocalDate = context.currentHabitDay()
        private var habits: List<Habit> = emptyList()

        override fun onCreate() = Unit
        override fun onDestroy() = Unit

        override fun onDataSetChanged() {
            today = context.currentHabitDay()
            habits = if (context.isFeatureOn(Feature.HABITS)) HabitStore.load(context).shownOn(today) else emptyList()
        }

        override fun getCount() = habits.size
        override fun getViewTypeCount() = 1
        override fun getLoadingView(): RemoteViews? = null
        override fun hasStableIds() = true
        override fun getItemId(position: Int) = habits.getOrNull(position)?.let { HabitsWidget.rowId(it) } ?: 0L

        override fun getViewAt(position: Int): RemoteViews? =
            habits.getOrNull(position)?.let { HabitsWidget.row(context, it, today) }
    }
}

/** Taps on the widget and the start of a new day. Not exported. */
class HabitsWidgetReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_TAP = "com.katiearose.sobriety.HABIT_WIDGET_TAP"
        const val ACTION_NEW_DAY = "com.katiearose.sobriety.HABIT_WIDGET_NEW_DAY"
        private const val EXTRA_HABIT = "habit"
        private const val EXTRA_DAY = "day"
        private const val EXTRA_WANT_DONE = "want_done"

        /** Same as [RemoteViews.EXTRA_CHECKED], which only exists since Android 12. */
        private const val EXTRA_CHECKED = "android.widget.extra.CHECKED"

        /**
         * What a tap on a row means. The wanted state is part of it instead of "the opposite of
         * now": two quick taps on a cross then still end with a check.
         */
        fun tapExtras(habitId: String, day: LocalDate, wantDone: Boolean): Intent = Intent()
            .putExtra(EXTRA_HABIT, habitId).putExtra(EXTRA_DAY, day.toString()).putExtra(EXTRA_WANT_DONE, wantDone)
    }

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == ACTION_TAP) onTap(context, intent)
        // Also after a tap that changed nothing: then the widget was out of date.
        HabitsWidget.updateAll(context)
    }

    private fun onTap(context: Context, intent: Intent) {
        val id = intent.getStringExtra(EXTRA_HABIT) ?: return
        // A check box adds its new state itself. It wins: the box may have been tapped twice.
        val wantDone = intent.getBooleanExtra(EXTRA_CHECKED, intent.getBooleanExtra(EXTRA_WANT_DONE, false))
        val today = context.currentHabitDay()
        // The widget may still show the day that has just ended. A tap on a cross means "done now",
        // so it counts for today; a tap on yesterday's check must not take yesterday's mark away.
        val sameDay = intent.getStringExtra(EXTRA_DAY) == today.toString()
        if (!wantDone && !sameDay) return
        context.markHabit(id, HabitMarkSource.WIDGET) {
            when {
                !wantDone -> it.withoutMark(today)
                // Keeps a larger amount that was entered in the app meanwhile.
                it.isDone(today) -> it
                else -> it.withDone(today)
            }
        }
    }
}
