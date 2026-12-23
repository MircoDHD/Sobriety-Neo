package com.katiearose.sobriety.utils

import android.content.Context
import android.content.Intent
import android.text.InputType
import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.appcompat.widget.PopupMenu
import androidx.core.content.edit
import androidx.core.text.buildSpannedString
import androidx.core.text.color
import androidx.core.view.children
import androidx.lifecycle.Lifecycle
import androidx.core.widget.CompoundButtonCompat
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.katiearose.sobriety.R
import com.katiearose.sobriety.activities.HabitDetail
import com.katiearose.sobriety.activities.HabitEdit
import com.katiearose.sobriety.activities.Main
import com.katiearose.sobriety.databinding.DialogRateHabitBinding
import com.katiearose.sobriety.databinding.ItemBreathChipBinding
import com.katiearose.sobriety.databinding.ItemHabitRowBinding
import com.katiearose.sobriety.databinding.ItemRateEntryBinding
import com.katiearose.sobriety.notifications.HabitReminder
import com.katiearose.sobriety.shared.Addiction
import com.katiearose.sobriety.shared.Habit
import com.katiearose.sobriety.shared.HabitFrequency
import com.katiearose.sobriety.shared.HabitHelp
import com.katiearose.sobriety.shared.HabitRating
import com.katiearose.sobriety.shared.entryId
import com.katiearose.sobriety.shared.habitDay
import com.katiearose.sobriety.shared.strength
import com.katiearose.sobriety.shared.withDone
import com.katiearose.sobriety.shared.withRatings
import com.katiearose.sobriety.shared.withSkipped
import com.katiearose.sobriety.shared.withoutMark
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.toKotlinLocalDate
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale

/*
 * Shared parts of the healthy habits' user interface (Sobriety Neo): texts, the row with today's
 * mark and the dialogs for an amount and a rating. Used by the check-in section, the habit
 * screens and Help now. The data and all calculations are in the shared module (Habit*.kt).
 */

/** Symbols of the suggestions in the string array `habit_ideas`, in the same order. */
val HABIT_IDEA_SYMBOLS = listOf("🏃", "🚶", "🧘", "🚿", "📖", "📞", "✍️", "🎵", "💧", "🛌")

/** Symbols offered when a habit is edited. Only emojis that Android 8 already knows. */
val HABIT_SYMBOLS = listOf(Habit.DEFAULT_SYMBOL) + HABIT_IDEA_SYMBOLS +
    listOf("🚴", "🏊", "💪", "🌳", "🐕", "🎨", "🎮", "🍎", "🍵", "🙏", "🧠", "☀️", "❤️", "🎯")

/** How far the symbol of a habit grows when it has just been done. */
private const val DONE_POP_SCALE = 1.25f

/** The question whether a habit helped waits until its check mark has been drawn. */
private const val RATE_DELAY_MS = 450L

/** Remembers whether one answer was used for all entries. */
private const val PREF_RATE_ALL = "habit_rate_all"

/** The language of the app (it can differ from the phone's). */
fun Context.appLocale(): Locale = resources.configuration.locales[0]

// --- Texts ----------------------------------------------------------------------------------------

/** "Mo", "Tue", ... in the app's language; [isoDay] 1 = Monday ... 7 = Sunday. */
fun Context.weekdayName(isoDay: Int, style: TextStyle = TextStyle.SHORT_STANDALONE): String =
    DayOfWeek.of(isoDay).getDisplayName(style, appLocale())

/** An amount without needless decimals: "30", "2.5". */
fun Context.habitNumber(value: Double): String =
    NumberFormat.getNumberInstance(appLocale()).apply { maximumFractionDigits = 2 }.format(value)

fun Context.habitPercent(value: Double): String = NumberFormat.getPercentInstance(appLocale()).format(value)

/** How often the habit is planned and, if measured, how much: "3 times a week · 30 min". */
fun Context.habitPlan(habit: Habit): String {
    val schedule = habit.schedule
    val often = when (schedule.frequency) {
        HabitFrequency.DAILY -> getString(R.string.habit_every_day)
        HabitFrequency.WEEKDAYS -> schedule.weekdays.sorted().joinToString(", ") { weekdayName(it) }
        HabitFrequency.TIMES_PER_WEEK ->
            resources.getQuantityString(R.plurals.habit_times_a_week, schedule.count, schedule.count)
        HabitFrequency.EVERY_N_DAYS ->
            resources.getQuantityString(R.plurals.habit_every_n_days, schedule.count, schedule.count)
    }
    val target = habit.target ?: return often
    return "$often · ${habitNumber(target)} ${habit.unit}".trim()
}

/** "20 / 30 min": what was done on [date] and the target of that day. */
fun Context.habitAmount(habit: Habit, date: LocalDate): String {
    val day = habit.days[date]
    val goal = day?.goal ?: habit.target ?: 1.0
    return "${habitNumber(day?.amount ?: 0.0)} / ${habitNumber(goal)} ${habit.unit}".trim()
}

/** A time of day (minutes after midnight) in the phone's 12 or 24 hour format. */
fun Context.timeOfDay(minutes: Int): String = DateFormat.getTimeFormat(this).format(
    // A fixed day in January, so a daylight saving change today can not shift the hour.
    GregorianCalendar(2000, Calendar.JANUARY, 15, minutes / 60, minutes % 60).time
)

/**
 * After midnight with a later end of the day (setting): "Still counts for Monday (until 3:00)",
 * so nobody has to wonder about yesterday's list. Otherwise null.
 */
fun Context.habitDayHint(): String? {
    val day = currentHabitDay()
    if (day == java.time.LocalDate.now().toKotlinLocalDate()) return null
    return getString(
        R.string.habit_day_hint,
        weekdayName(day.dayOfWeek.isoDayNumber, TextStyle.FULL_STANDALONE), timeOfDay(habitDayEndHour() * 60)
    )
}

/** The answers to "did it help against a craving?". */
@StringRes
fun HabitHelp.label(): Int = when (this) {
    HabitHelp.NO_CRAVING -> R.string.habit_no_craving
    HabitHelp.NOT -> R.string.habit_helped_not
    HabitHelp.A_BIT -> R.string.habit_helped_a_bit
    HabitHelp.A_LOT -> R.string.habit_helped_a_lot
}

// --- Marking a day ----------------------------------------------------------------------------------

/** Where a habit was marked; only for the diagnostics log. */
enum class HabitMarkSource { APP, WIDGET, NOTIFICATION }

/**
 * Changes the mark of a habit, saves it and removes a reminder that is still shown (it is
 * answered now). All marks go through here, also those of the widget and the notifications.
 */
fun Context.markHabit(id: String, source: HabitMarkSource = HabitMarkSource.APP, change: (Habit) -> Habit) {
    HabitStore.updateHabit(this, id, change)
    // Neither the habit nor its new state is recorded (privacy).
    DiagnosticsLog.event("habit_marked", "source" to source)
    HabitReminder.cancel(this, id)
}

/** Opens the screen of one habit. */
fun Context.openHabit(id: String) =
    startActivity(Intent(this, HabitDetail::class.java).putExtra(HabitDetail.EXTRA_HABIT_ID, id))

/** Opens the screen to add a habit. */
fun Context.addHabit() = startActivity(Intent(this, HabitEdit::class.java))

/**
 * Shows [habits] as rows with the marks of [today] in this (vertical) layout. Rows that are
 * already there are only updated, so their check marks and texts can move and the focus stays;
 * the list is built again only if other habits are shown.
 *
 * @param animate animate what changed (after a tap); false when the screen is filled
 * @param onChanged runs after a mark was saved: the habit's id and whether it has just been done
 */
fun LinearLayout.showHabitRows(
    habits: List<Habit>, today: LocalDate, animate: Boolean, onChanged: (id: String, justDone: Boolean) -> Unit
) {
    val rows = children.mapNotNull { it.getTag(R.id.tag_habit_row) as? ItemHabitRowBinding }.toList()
    val sameHabits = rows.map { it.root.tag } == habits.map { it.id }
    if (!sameHabits) removeAllViews()
    habits.forEachIndexed { index, habit ->
        val row = if (sameHabits) rows[index] else
            ItemHabitRowBinding.inflate(LayoutInflater.from(context), this, true).also {
                it.root.tag = habit.id
                it.root.setTag(R.id.tag_habit_row, it)
                it.root.applyPressFeedback(PRESS_SCALE_CARD)
                it.habitAmount.applyPressFeedback(PRESS_SCALE_BUTTON)
                // The mark brings its own colors (gray and green); a theme must not tint them.
                CompoundButtonCompat.setButtonTintList(it.habitCheck, null)
            }
        row.bindHabit(habit, today, animate && sameHabits) { justDone -> onChanged(habit.id, justDone) }
    }
}

/** Stops everything that moves in the rows of [showHabitRows] and shows their final state. */
fun LinearLayout.cancelHabitRowAnimations() {
    for (row in children.mapNotNull { it.getTag(R.id.tag_habit_row) as? ItemHabitRowBinding }) {
        row.root.cancelEnter()
        row.habitSymbol.cancelPop()
        row.habitAmount.cancelPressFeedback()
        row.habitLine.cancelFade()
    }
}

/**
 * Shows [habit] with the mark of [today] in this row and handles all taps on it.
 *
 * Mark: done or not. Button (habit with an amount, or a skipped day): opens the amount dialog, or
 * takes back the skipping. Long press: menu to skip today. Tap: the habit's screen.
 */
private fun ItemHabitRowBinding.bindHabit(
    habit: Habit, today: LocalDate, animate: Boolean, onChanged: (justDone: Boolean) -> Unit
) {
    val context = root.context
    val skipped = habit.isSkipped(today)
    val done = habit.isDone(today)
    habitSymbol.text = habit.symbol
    habitName.text = habit.name
    val line = context.getString(
        R.string.habit_row_line, context.habitPlan(habit), context.habitPercent(habit.strength(today))
    )
    if (animate) habitLine.crossFadeText(line) else {
        habitLine.cancelFade()
        habitLine.text = line
    }
    // A small reward for a habit that has just been done.
    if (animate && done && root.getTag(R.id.tag_habit_done) == false) habitSymbol.pop(DONE_POP_SCALE)
    root.setTag(R.id.tag_habit_done, done)
    root.setOnClickListener { context.openHabit(habit.id) }

    habitCheck.setOnCheckedChangeListener(null)
    habitCheck.visibility = if (habit.archived || habit.isMeasured || skipped) View.GONE else View.VISIBLE
    habitCheck.isChecked = done
    // Without this the mark would draw its change when a list is filled for the first time.
    if (!animate) habitCheck.jumpDrawablesToCurrentState()
    habitCheck.contentDescription = context.getString(R.string.habit_check_description, habit.name)
    habitCheck.setOnCheckedChangeListener { view, checked ->
        context.markHabit(habit.id) { if (checked) it.withDone(today) else it.withoutMark(today) }
        if (checked) view.hapticTick()
        // Later: the list may be rebuilt now, but not while this check box handles its tap.
        view.post { onChanged(checked) }
    }

    habitAmount.visibility = if (!habit.archived && (habit.isMeasured || skipped)) View.VISIBLE else View.GONE
    val amount = if (skipped) context.getString(R.string.habit_skipped) else context.habitAmount(habit, today)
    // The target is reached: the same green check as the mark of a habit without an amount.
    habitAmount.text = if (!done) amount
        else buildSpannedString { color(context.getColor(R.color.habit_done)) { append("✓ ").append(amount) } }
    habitAmount.contentDescription = listOfNotNull(
        "${habit.name}: $amount", if (done) context.getString(R.string.habit_done) else null
    ).joinToString(", ")
    habitAmount.setOnClickListener {
        if (skipped) {
            context.markHabit(habit.id) { it.withoutMark(today) }
            onChanged(false)
        } else context.showHabitAmountDialog(habit, today, onChanged)
    }

    if (habit.archived) {
        root.setOnLongClickListener(null)
        root.isLongClickable = false
    } else root.setOnLongClickListener { anchor ->
        val menu = PopupMenu(context, anchor)
        menu.menu.add(if (skipped) R.string.habit_remove_mark else R.string.habit_skip_today)
        menu.setOnMenuItemClickListener {
            context.markHabit(habit.id) { if (skipped) it.withoutMark(today) else it.withSkipped(today) }
            onChanged(false)
            true
        }
        menu.show()
        true
    }
}

/**
 * Asks how much of a measured habit was done on [date]. An empty field or 0 removes the mark;
 * "Skip" marks the day as left out on purpose.
 *
 * @param onChanged runs after the mark was saved; true if the target has just been reached
 */
fun Context.showHabitAmountDialog(habit: Habit, date: LocalDate, onChanged: (justDone: Boolean) -> Unit) {
    val layout = TextInputLayout(this).apply {
        hint = habit.unit.ifBlank { getString(R.string.habit_amount) }
        helperText = getString(R.string.habit_amount_hint)
    }
    val input = TextInputEditText(layout.context).apply {
        inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        // The target is the most likely answer; it is selected, so typing replaces it.
        val amount = habit.days[date]?.takeIf { !it.skipped }?.amount ?: habit.target ?: 1.0
        setText(NumberFormat.getNumberInstance(appLocale()).apply {
            maximumFractionDigits = 2
            isGroupingUsed = false
        }.format(amount))
        setSelectAllOnFocus(true)
    }
    layout.addView(input)
    val container = FrameLayout(this).apply {
        val pad = (20 * resources.displayMetrics.density).toInt()
        setPadding(pad, pad / 2, pad, 0)
        addView(layout)
    }
    val dialog = MaterialAlertDialogBuilder(this)
        .setTitle("${habit.symbol} ${habit.name}")
        .setView(container)
        .setPositiveButton(R.string.save, null)
        .setNeutralButton(R.string.habit_skip) { _, _ ->
            markHabit(habit.id) { it.withSkipped(date) }
            onChanged(false)
        }
        .setNegativeButton(android.R.string.cancel, null)
        .create()
    AppLock.secureDialog(dialog)
    dialog.show()
    // Set after show(), so that a wrong number keeps the dialog open.
    dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
        val text = input.text?.toString().orEmpty()
        val amount = if (text.isBlank()) 0.0 else text.toDoubleLenient()
        if (amount == null || amount > Habit.MAX_AMOUNT) {
            layout.error = getString(R.string.error_invalid_amount)
            return@setOnClickListener
        }
        val wasDone = habit.isDone(date)
        markHabit(habit.id) { if (amount == 0.0) it.withoutMark(date) else it.withDone(date, amount) }
        dialog.dismiss()
        val isDone = HabitStore.load(this).habit(habit.id)?.isDone(date) == true
        onChanged(isDone && !wasDone)
    }
}

// --- Rating ------------------------------------------------------------------------------------------

/**
 * After a habit was checked off in the app: asks whether it helped, for every entry. The mark is
 * already saved, so the question can simply be closed.
 */
fun View.askHabitRating(habitId: String, onSaved: () -> Unit) {
    postDelayed({
        // The screen may have been left meanwhile.
        val screen = context as? ComponentActivity
        if (isAttachedToWindow && screen?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) == true)
            screen.showRateHabitDialog(habitId, inCraving = false, onSaved = onSaved)
    }, RATE_DELAY_MS)
}

/** The entries a habit can be rated for: everything that is running. */
fun ratableEntries(): List<Addiction> = Main.addictions.filter { it.status == Addiction.Status.Ongoing }

/**
 * Asks how well a habit helped against a craving, with one row of answers for every running entry.
 * The check box "same answer for all" copies each tap to all rows and is remembered. Rows without
 * an answer are fine: nothing is saved for them.
 *
 * @param inCraving true from Help now, see [HabitRating.inCraving]: each time is a rating of its
 *   own. Otherwise there is one answer per entry and day; today's answers are shown and can be changed.
 * @param only asks for this entry alone (Help now for one entry); null = all running ones
 */
fun Context.showRateHabitDialog(
    habitId: String, inCraving: Boolean, only: Addiction? = null, onSaved: () -> Unit = {}
) {
    val data = HabitStore.load(this)
    val habit = data.habit(habitId) ?: return
    val entries = if (only != null) listOf(only) else ratableEntries()
    if (entries.isEmpty()) return
    val today = currentHabitDay()
    val zone = TimeZone.currentSystemDefault()
    val dayEndHour = habitDayEndHour()
    fun ofToday(rating: HabitRating) =
        !inCraving && !rating.inCraving && habitDay(rating.timeMillis, zone, dayEndHour) == today

    val binding = DialogRateHabitBinding.inflate(LayoutInflater.from(this))
    val groups = entries.map { entry ->
        val row = ItemRateEntryBinding.inflate(LayoutInflater.from(this), binding.rateEntries, true)
        row.rateEntryName.text = entry.name
        val old = habit.ratings.lastOrNull { ofToday(it) && it.entryId == data.entryId(entry.name) }?.help
        for (help in HabitHelp.entries) {
            val chip = ItemBreathChipBinding.inflate(LayoutInflater.from(this), row.rateAnswers, false).root
            chip.id = View.generateViewId()
            chip.setText(help.label())
            chip.tag = help
            row.rateAnswers.addView(chip)
            if (help == old) row.rateAnswers.check(chip.id)
        }
        row.rateAnswers
    }

    fun ChipGroup.answer(): HabitHelp? = children.filterIsInstance<Chip>().firstOrNull { it.isChecked }?.tag as? HabitHelp
    fun ChipGroup.choose(help: HabitHelp?) {
        val chip = children.firstOrNull { it.tag == help }
        if (chip == null) clearCheck() else check(chip.id)
    }

    val prefs = getSharedPref()
    binding.rateAll.visibility = if (entries.size > 1) View.VISIBLE else View.GONE
    binding.rateAll.isChecked = entries.size > 1 && prefs.getBoolean(PREF_RATE_ALL, false)
    binding.rateAll.setOnCheckedChangeListener { _, all ->
        prefs.edit { putBoolean(PREF_RATE_ALL, all) }
        // The first answer that was already given is taken over at once.
        val given = groups.firstNotNullOfOrNull { it.answer() }
        if (all && given != null) groups.forEach { it.choose(given) }
    }
    // A click listener, not a change listener: copying the answer must not call itself again.
    for (group in groups) for (chip in group.children) chip.setOnClickListener {
        if (binding.rateAll.isChecked) group.answer().let { answer -> groups.forEach { it.choose(answer) } }
    }

    val dialog = MaterialAlertDialogBuilder(this)
        .setTitle("${habit.symbol} ${habit.name}")
        .setView(binding.root)
        .setPositiveButton(R.string.save) { _, _ ->
            val answers = entries.map { it.name }.zip(groups.map { it.answer() }).toMap()
            val before = HabitStore.load(this)
            HabitStore.update(this) {
                it.withRatings(habitId, answers, System.currentTimeMillis(), inCraving, replaces = ::ofToday)
            }
            if (HabitStore.load(this) == before) return@setPositiveButton
            DiagnosticsLog.event("habit_rated", "in_craving" to inCraving, "entries" to answers.values.count { it != null })
            toast(R.string.habit_rated)
            onSaved()
        }
        .setNegativeButton(R.string.habit_rate_not, null)
        .create()
    AppLock.secureDialog(dialog)
    dialog.show()
}
