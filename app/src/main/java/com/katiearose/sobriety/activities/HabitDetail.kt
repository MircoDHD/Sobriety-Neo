package com.katiearose.sobriety.activities

import android.animation.ValueAnimator
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.children
import com.google.android.material.color.MaterialColors
import com.katiearose.sobriety.R
import com.katiearose.sobriety.databinding.ActivityHabitDetailBinding
import com.katiearose.sobriety.notifications.HabitReminder
import com.katiearose.sobriety.shared.CacheHandler
import com.katiearose.sobriety.shared.Habit
import com.katiearose.sobriety.shared.MIN_MOOD_DAYS
import com.katiearose.sobriety.shared.MIN_RATINGS
import com.katiearose.sobriety.shared.MIN_RELAPSES
import com.katiearose.sobriety.shared.entryName
import com.katiearose.sobriety.shared.helpSummaries
import com.katiearose.sobriety.shared.markedDays
import com.katiearose.sobriety.shared.moodComparison
import com.katiearose.sobriety.shared.relapseComparison
import com.katiearose.sobriety.shared.streak
import com.katiearose.sobriety.shared.strength
import com.katiearose.sobriety.shared.totalDone
import com.katiearose.sobriety.shared.withNextMark
import com.katiearose.sobriety.shared.withoutHabit
import com.katiearose.sobriety.utils.Feature
import com.katiearose.sobriety.utils.HabitStore
import com.katiearose.sobriety.utils.Trackers
import com.katiearose.sobriety.utils.appLocale
import com.katiearose.sobriety.utils.PRESS_SCALE_BUTTON
import com.katiearose.sobriety.utils.animateCountUp
import com.katiearose.sobriety.utils.applyPressFeedback
import com.katiearose.sobriety.utils.applyThemes
import com.katiearose.sobriety.utils.cancelEnter
import com.katiearose.sobriety.utils.cancelFade
import com.katiearose.sobriety.utils.cancelPop
import com.katiearose.sobriety.utils.cancelPressFeedback
import com.katiearose.sobriety.utils.cancelSlideIn
import com.katiearose.sobriety.utils.crossFadeText
import com.katiearose.sobriety.utils.currentHabitDay
import com.katiearose.sobriety.utils.habitAmount
import com.katiearose.sobriety.utils.habitDayEndHour
import com.katiearose.sobriety.utils.habitNumber
import com.katiearose.sobriety.utils.habitPercent
import com.katiearose.sobriety.utils.habitPlan
import com.katiearose.sobriety.utils.handleInfoMenuItem
import com.katiearose.sobriety.utils.hapticTick
import com.katiearose.sobriety.utils.isFeatureOn
import com.katiearose.sobriety.utils.markHabit
import com.katiearose.sobriety.utils.pop
import com.katiearose.sobriety.utils.showConfirmDialog
import com.katiearose.sobriety.utils.showHabitAmountDialog
import com.katiearose.sobriety.utils.showRateHabitDialog
import com.katiearose.sobriety.utils.slideInFrom
import com.katiearose.sobriety.utils.staggerEnterViews
import com.katiearose.sobriety.utils.weekdayName
import com.katiearose.sobriety.utils.write
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toKotlinLocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import kotlin.math.roundToInt

/**
 * One healthy habit (Sobriety Neo): its strength and numbers, a month calendar in which every
 * past day can be marked, and what the habit went along with (ratings, mood, relapses; see
 * HabitInsights.kt for the rules). Opened from the lists and from the reminder.
 */
class HabitDetail : AppCompatActivity() {

    companion object {
        /** String extra: the id of the habit. */
        const val EXTRA_HABIT_ID = "com.katiearose.sobriety.EXTRA_HABIT_ID"
        private const val STATE_MONTH = "month"

        /** How far a day of the calendar grows when it was marked. */
        private const val DAY_POP_SCALE = 1.18f
    }

    private lateinit var binding: ActivityHabitDetailBinding
    private lateinit var habitId: String
    private lateinit var month: YearMonth

    /** The shown days, so a tap only changes one of them and the focus stays where it is. */
    private val dayViews = LinkedHashMap<LocalDate, TextView>()

    /** The first card's numbers as they are on the screen, so that a change can run from them. */
    private class Numbers(val strength: Double, val streak: Int, val total: Int)
    private var shownNumbers: Numbers? = null
    private var numbersAnimator: ValueAnimator? = null
    private var animateFirstResume = false

    override fun onCreate(savedInstanceState: Bundle?) {
        applyThemes()
        super.onCreate(savedInstanceState)
        binding = ActivityHabitDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)
        habitId = intent.getStringExtra(EXTRA_HABIT_ID).orEmpty()
        // Mood and relapses come from the entries (not loaded yet if opened from a reminder).
        if (Trackers.ensureLoaded(this)) CacheHandler(this).write()
        month = savedInstanceState?.getString(STATE_MONTH)?.let { YearMonth.parse(it) } ?: currentMonth()

        binding.btnMonthBack.setOnClickListener { turnMonth(forward = false) }
        binding.btnMonthNext.setOnClickListener { turnMonth(forward = true) }
        binding.btnHabitRate.setOnClickListener {
            showRateHabitDialog(habitId, inCraving = false) { showHabit(animate = true) }
        }
        buttons().forEach { it.applyPressFeedback(PRESS_SCALE_BUTTON) }
        // Not again after a rotation.
        animateFirstResume = savedInstanceState == null
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_MONTH, month.toString())
    }

    override fun onResume() {
        super.onResume()
        // Changed on the edit screen or by a reminder; deleted habits have nothing to show.
        if (habit() == null) return finish()
        // First visit: the cards come in while the strength grows from 0.
        if (animateFirstResume) shownNumbers = Numbers(0.0, 0, 0)
        showHabit(animate = animateFirstResume)
        showMonth(month)
        if (animateFirstResume) staggerEnterViews(binding.habitCards.children.toList())
        animateFirstResume = false
        invalidateOptionsMenu()
    }

    /** Stops everything that moves; all views show their final state then. */
    override fun onPause() {
        numbersAnimator?.cancel()
        binding.habitCards.children.forEach { it.cancelEnter() }
        binding.habitInsights.cancelFade()
        binding.habitMonth.cancelFade()
        binding.habitCalendar.cancelSlideIn()
        dayViews.values.forEach { it.cancelPop() }
        buttons().forEach { it.cancelPressFeedback() }
        super.onPause()
    }

    private fun buttons() = listOf(binding.btnMonthBack, binding.btnMonthNext, binding.btnHabitRate)

    private fun currentMonth(): YearMonth = YearMonth.from(currentHabitDay().toJavaLocalDate())

    private fun habit(): Habit? = HabitStore.load(this).habit(habitId)

    // --- Numbers and insights ---------------------------------------------------------------------

    private fun showHabit(animate: Boolean = false) {
        val habit = habit() ?: return
        val data = HabitStore.load(this)
        val today = currentHabitDay()
        title = habit.name
        binding.habitTitle.text = "${habit.symbol} ${habit.name}"

        val helpsWith = habit.helpsWith.mapNotNull { data.entryName(it) }
        binding.habitPlan.text = buildList {
            add(habitPlan(habit))
            if (helpsWith.isNotEmpty()) add(getString(R.string.habit_helps_with, helpsWith.joinToString(", ")))
            if (habit.archived) add(getString(R.string.habits_archived))
        }.joinToString("\n")

        showNumbers(Numbers(habit.strength(today), habit.streak(today), habit.totalDone()), animate)
        val insights = insights(habit).joinToString("\n\n")
        // On the first visit the whole card fades in already.
        if (animate && !animateFirstResume) binding.habitInsights.crossFadeText(insights)
        else binding.habitInsights.text = insights
    }

    /** Shows strength, streak and total; with [animate] they run from the shown values to [new]. */
    private fun showNumbers(new: Numbers, animate: Boolean) {
        // Ends a running animation in its final state (see animateCountUp).
        numbersAnimator?.cancel()
        numbersAnimator = null
        val old = shownNumbers.takeIf { animate } ?: new
        shownNumbers = new
        fun draw(f: Float) {
            fun between(from: Int, to: Int) = (from + (to - from) * f).roundToInt()
            val strength = old.strength + (new.strength - old.strength) * f
            binding.habitStrength.text = getString(R.string.habit_strength, habitPercent(strength))
            binding.habitStrengthBar.progress = (strength * 1000).roundToInt()
            binding.habitNumbers.text =
                getString(R.string.habit_numbers, between(old.streak, new.streak), between(old.total, new.total))
        }
        if (animate) numbersAnimator = animateCountUp { draw(it) } else draw(1f)
    }

    /** One text per observation; hints while there is too little data for one. */
    private fun insights(habit: Habit): List<String> {
        val data = HabitStore.load(this)
        val today = currentHabitDay()
        val lines = mutableListOf<String>()

        val summaries = habit.helpSummaries()
        for (summary in summaries) {
            val name = data.entryName(summary.entryId) ?: continue
            lines += if (summary.enough) getString(R.string.habit_helped_summary, name, summary.helped, summary.rated, summary.aLot)
                else getString(R.string.habit_helped_early, name, summary.rated, MIN_RATINGS)
        }
        if (summaries.isEmpty()) lines += getString(R.string.habit_not_rated)

        val mood = if (isFeatureOn(Feature.CHECK_IN)) habit.moodComparison(Main.addictions, today) else null
        if (mood != null) lines += getString(
            R.string.habit_mood_comparison,
            habitNumber((mood.withHabit * 10).roundToInt() / 10.0), mood.withDays,
            habitNumber((mood.withoutHabit * 10).roundToInt() / 10.0), mood.withoutDays
        )

        // Relapses only for the entries this habit has to do with.
        val entries = (habit.helpsWith + summaries.map { it.entryId }).distinct().mapNotNull { data.entryName(it) }
        val zone = TimeZone.currentSystemDefault()
        val markedDays = data.markedDays()
        var relapses = false
        for (addiction in Main.addictions.filter { it.name in entries }) {
            val r = habit.relapseComparison(addiction, markedDays, today, zone, habitDayEndHour()) ?: continue
            relapses = true
            lines += getString(
                R.string.habit_relapse_comparison, addiction.name, r.doneBefore, r.relapses, r.doneOther, r.otherDays
            )
        }
        if (mood == null && !relapses) lines += getString(R.string.habit_insights_early, MIN_MOOD_DAYS, MIN_RELAPSES)
        return lines
    }

    // --- Calendar -----------------------------------------------------------------------------------

    /** The month before or after: its days slide in from that side. */
    private fun turnMonth(forward: Boolean) {
        binding.habitMonth.crossFadeText(monthName(if (forward) month.plusMonths(1) else month.minusMonths(1)))
        showMonth(if (forward) month.plusMonths(1) else month.minusMonths(1), keepTitle = true)
        binding.habitCalendar.slideInFrom(forward)
    }

    // "LLLL" is the month name standing alone ("czerwiec", not "czerwca").
    private fun monthName(month: YearMonth): String =
        month.format(DateTimeFormatter.ofPattern("LLLL yyyy", appLocale())).replaceFirstChar { it.titlecase(appLocale()) }

    /** Builds the calendar of [newMonth]: a row with the weekdays, then one row per week. */
    private fun showMonth(newMonth: YearMonth, keepTitle: Boolean = false) {
        val habit = habit() ?: return
        month = newMonth
        val locale = appLocale()
        if (!keepTitle) binding.habitMonth.text = monthName(month)
        // Days in the future can not be marked, so there is nothing to see in later months.
        val isCurrent = month >= currentMonth()
        binding.btnMonthNext.isEnabled = !isCurrent
        binding.btnMonthNext.alpha = if (isCurrent) 0.3f else 1f
        binding.habitCalendarHint.setText(
            if (habit.isMeasured) R.string.habit_calendar_hint_measured else R.string.habit_calendar_hint
        )

        binding.habitCalendar.removeAllViews()
        dayViews.clear()
        val firstWeekday = WeekFields.of(locale).firstDayOfWeek
        addRow(24) { column ->
            text = weekdayName(firstWeekday.plus(column.toLong()).value, TextStyle.NARROW_STANDALONE)
            textSize = 12f
            // The days below are read with their full date.
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val first = month.atDay(1)
        val emptyBefore = (first.dayOfWeek.value - firstWeekday.value + 7) % 7
        for (week in 0 until (emptyBefore + month.lengthOfMonth() + 6) / 7) addRow(48) { column ->
            val number = week * 7 + column - emptyBefore + 1
            if (number !in 1..month.lengthOfMonth()) {
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                return@addRow
            }
            val date = month.atDay(number).toKotlinLocalDate()
            text = habitNumber(number.toDouble())
            dayViews[date] = this
            if (date <= currentHabitDay()) setOnClickListener { onDayTapped(date) } else alpha = 0.35f
            showDay(habit, date)
        }
    }

    /** Adds a row of 7 equally wide cells, [heightDp] high; [cell] fills one of them. */
    private fun addRow(heightDp: Int, cell: TextView.(column: Int) -> Unit) {
        val row = LinearLayout(this)
        val height = (heightDp * resources.displayMetrics.density).toInt()
        repeat(7) { column ->
            row.addView(
                TextView(this).apply {
                    gravity = Gravity.CENTER
                    cell(column)
                },
                LinearLayout.LayoutParams(0, height, 1f)
            )
        }
        binding.habitCalendar.addView(row)
    }

    /** Shows the mark of [date]: filled = done, thick outline = partly done, dash = skipped. */
    private fun showDay(habit: Habit, date: LocalDate) {
        val view = dayViews[date] ?: return
        val day = habit.days[date]
        val accent = MaterialColors.getColor(view, R.attr.colorPrimary)
        val normal = MaterialColors.getColor(view, android.R.attr.textColorPrimary, Color.GRAY)
        val done = day?.isDone == true
        val density = resources.displayMetrics.density
        val circle = GradientDrawable().apply {
            // Fully rounded corners: a circle on phones, a pill in the wider cells of a tablet.
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 20 * density
            when {
                done -> setColor(accent)
                day?.skipped == true -> setStroke((1 * density).toInt(), normal, 3 * density, 3 * density)
                day != null -> setStroke((2 * density).toInt(), accent)
            }
        }
        view.background = if (day == null) null else InsetDrawable(circle, (4 * density).toInt())
        view.setTextColor(if (done) MaterialColors.getColor(view, com.google.android.material.R.attr.colorOnPrimary) else normal)
        view.typeface = if (date == currentHabitDay()) android.graphics.Typeface.DEFAULT_BOLD else android.graphics.Typeface.DEFAULT

        val state = when {
            day == null -> getString(R.string.habit_not_marked)
            day.skipped -> getString(R.string.habit_skipped)
            habit.isMeasured -> habitAmount(habit, date)
            else -> getString(R.string.habit_done)
        }
        val name = date.toJavaLocalDate()
            .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(appLocale()))
        view.contentDescription = "$name, $state"
    }

    private fun onDayTapped(date: LocalDate) {
        val habit = habit() ?: return
        fun changed() {
            habit()?.let { showDay(it, date) }
            dayViews[date]?.pop(DAY_POP_SCALE)
            showHabit(animate = true)
        }
        if (habit.isMeasured) showHabitAmountDialog(habit, date) { changed() }
        else {
            markHabit(habitId) { it.withNextMark(date) }
            dayViews[date]?.hapticTick()
            changed()
        }
    }

    // --- Menu ------------------------------------------------------------------------------------------

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_habit, menu)
        return true
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        menu.findItem(R.id.archive_habit)?.setTitle(
            if (habit()?.archived == true) R.string.habit_unarchive else R.string.habit_archive
        )
        return super.onPrepareOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        val habit = habit() ?: return super.onOptionsItemSelected(item)
        when (item.itemId) {
            R.id.edit_habit -> startActivity(Intent(this, HabitEdit::class.java).putExtra(EXTRA_HABIT_ID, habitId))
            R.id.archive_habit -> {
                markHabit(habitId) { it.copy(archived = !it.archived) }
                showHabit()
                invalidateOptionsMenu()
            }
            R.id.delete_habit -> showConfirmDialog(
                getString(R.string.delete), getString(R.string.habit_delete_confirm, habit.name)
            ) {
                HabitStore.update(this) { it.withoutHabit(habitId) }
                HabitReminder.cancel(this, habitId)
                finish()
            }
            else -> return handleInfoMenuItem(item.itemId, R.string.habits, R.string.info_habit_detail) ||
                super.onOptionsItemSelected(item)
        }
        return true
    }
}
