package com.katiearose.sobriety.activities

import android.Manifest
import android.os.Bundle
import android.text.format.DateFormat
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.children
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.DialogFragment
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import com.katiearose.sobriety.R
import com.katiearose.sobriety.databinding.ActivityHabitEditBinding
import com.katiearose.sobriety.databinding.ItemBreathChipBinding
import com.katiearose.sobriety.notifications.MilestoneNotifier
import com.katiearose.sobriety.shared.CacheHandler
import com.katiearose.sobriety.shared.Habit
import com.katiearose.sobriety.shared.HabitFrequency
import com.katiearose.sobriety.shared.HabitSchedule
import com.katiearose.sobriety.shared.entryName
import com.katiearose.sobriety.shared.newHabitId
import com.katiearose.sobriety.shared.withEntry
import com.katiearose.sobriety.shared.withHabit
import com.katiearose.sobriety.utils.HABIT_IDEA_SYMBOLS
import com.katiearose.sobriety.utils.HABIT_SYMBOLS
import com.katiearose.sobriety.utils.HabitStore
import com.katiearose.sobriety.utils.Trackers
import com.katiearose.sobriety.utils.appLocale
import com.katiearose.sobriety.utils.PRESS_SCALE_BUTTON
import com.katiearose.sobriety.utils.applyPressFeedback
import com.katiearose.sobriety.utils.applyThemes
import com.katiearose.sobriety.utils.cancelFade
import com.katiearose.sobriety.utils.currentHabitDay
import com.katiearose.sobriety.utils.fadeIn
import com.katiearose.sobriety.utils.handleInfoMenuItem
import com.katiearose.sobriety.utils.timeOfDay
import com.katiearose.sobriety.utils.toDoubleLenient
import com.katiearose.sobriety.utils.weekdayName
import com.katiearose.sobriety.utils.write
import java.text.NumberFormat
import java.time.temporal.WeekFields

/**
 * Adds a healthy habit, or changes the one in the extra [HabitDetail.EXTRA_HABIT_ID]
 * (Sobriety Neo): name, symbol, how often, an optional amount, the entries it helps with and an
 * optional reminder. Only the name is required.
 *
 * Text fields, radio buttons and the "measured" check box restore themselves after a rotation;
 * everything created in code is kept in [onSaveInstanceState].
 */
class HabitEdit : AppCompatActivity() {

    private companion object {
        const val STATE_SYMBOL = "symbol"
        const val STATE_WEEKDAYS = "weekdays"
        const val STATE_HELPS = "helps"
        const val STATE_REMINDER = "reminder"
        const val TAG_TIME = "habit_reminder_time"
        const val DEFAULT_REMINDER = 18 * 60
        const val NO_REMINDER = -1
    }

    private lateinit var binding: ActivityHabitEditBinding

    /** The habit that is changed, or null for a new one. */
    private var original: Habit? = null
    private var reminder = NO_REMINDER

    /** The time picked while the notification permission is being asked for. */
    private var wantedReminder = NO_REMINDER
    private val askPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) reminder = wantedReminder
        else Toast.makeText(this, R.string.milestone_notifications_denied, Toast.LENGTH_LONG).show()
        showReminder()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        applyThemes()
        super.onCreate(savedInstanceState)
        binding = ActivityHabitEditBinding.inflate(layoutInflater)
        setContentView(binding.root)
        if (Trackers.ensureLoaded(this)) CacheHandler(this).write()
        val id = intent.getStringExtra(HabitDetail.EXTRA_HABIT_ID)
        val habit = id?.let { HabitStore.load(this).habit(it) }
        // Deleted meanwhile: there is nothing to change.
        if (id != null && habit == null) return finish()
        original = habit
        setTitle(if (habit == null) R.string.habit_new else R.string.habit_edit)

        // A time picker brought back after a rotation lost its "OK" callback: close it.
        (supportFragmentManager.findFragmentByTag(TAG_TIME) as? DialogFragment)?.dismissAllowingStateLoss()

        if (savedInstanceState == null) fillFields(habit)
        val state = savedInstanceState ?: Bundle()
        addSymbols(state.getString(STATE_SYMBOL) ?: habit?.symbol ?: Habit.DEFAULT_SYMBOL)
        addWeekdays(state.getIntArray(STATE_WEEKDAYS)?.toSet() ?: habit?.schedule?.weekdays.orEmpty())
        addEntries(state.getStringArray(STATE_HELPS)?.toSet() ?: linkedNames(habit))
        reminder = state.getInt(STATE_REMINDER, habit?.reminderMinute ?: NO_REMINDER)
        if (habit == null) addIdeas() else {
            binding.habitIdeasTitle.visibility = View.GONE
            binding.habitIdeas.visibility = View.GONE
        }

        binding.habitFrequency.setOnCheckedChangeListener { _, _ -> showFields(animate = true) }
        binding.habitMeasured.setOnCheckedChangeListener { _, _ -> showFields(animate = true) }
        for (button in listOf(binding.btnHabitSave, binding.btnHabitReminder, binding.btnHabitReminderOff))
            button.applyPressFeedback(PRESS_SCALE_BUTTON)
        binding.habitNameInput.doAfterTextChanged { binding.habitNameLayout.error = null }
        binding.habitCountInput.doAfterTextChanged { binding.habitCountLayout.error = null }
        binding.habitTargetInput.doAfterTextChanged { binding.habitTargetLayout.error = null }
        binding.btnHabitReminder.setOnClickListener { pickReminder() }
        binding.btnHabitReminderOff.setOnClickListener {
            reminder = NO_REMINDER
            showReminder()
        }
        binding.btnHabitSave.setOnClickListener { save() }
        showFields()
        showReminder()
    }

    /** After the views got their old state back: show the fields that belong to it. */
    override fun onRestoreInstanceState(savedInstanceState: Bundle) {
        super.onRestoreInstanceState(savedInstanceState)
        showFields()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_SYMBOL, checkedTags(binding.habitSymbols).firstOrNull() as? String)
        outState.putIntArray(STATE_WEEKDAYS, checkedWeekdays().toIntArray())
        outState.putStringArray(STATE_HELPS, checkedEntries().toTypedArray())
        outState.putInt(STATE_REMINDER, reminder)
    }

    // --- Filling the form -----------------------------------------------------------------------------

    private fun fillFields(habit: Habit?) {
        binding.habitNameInput.setText(habit?.name)
        val schedule = habit?.schedule ?: HabitSchedule()
        binding.habitFrequency.check(
            when (schedule.frequency) {
                HabitFrequency.DAILY -> R.id.habit_daily
                HabitFrequency.WEEKDAYS -> R.id.habit_weekdays
                HabitFrequency.TIMES_PER_WEEK -> R.id.habit_times
                HabitFrequency.EVERY_N_DAYS -> R.id.habit_interval
            }
        )
        // "3" fits both "times a week" and "every ... days" as a start.
        val usesCount = schedule.frequency == HabitFrequency.TIMES_PER_WEEK || schedule.frequency == HabitFrequency.EVERY_N_DAYS
        binding.habitCountInput.setText((if (usesCount) schedule.count else 3).toString())
        binding.habitMeasured.isChecked = habit?.isMeasured == true
        habit?.target?.let { target ->
            val format = NumberFormat.getNumberInstance(appLocale()).apply {
                maximumFractionDigits = 2
                isGroupingUsed = false
            }
            binding.habitTargetInput.setText(format.format(target))
        }
        binding.habitUnitInput.setText(habit?.unit ?: getString(R.string.habit_unit_default))
    }

    /** Suggestions: a tap fills in the name and chooses the symbol. */
    private fun addIdeas() {
        resources.getStringArray(R.array.habit_ideas).forEachIndexed { index, idea ->
            val symbol = HABIT_IDEA_SYMBOLS[index]
            binding.habitIdeas.addView(Chip(this).apply {
                text = "$symbol $idea"
                setOnClickListener {
                    binding.habitNameInput.setText(idea)
                    binding.habitNameInput.setSelection(binding.habitNameInput.text?.length ?: 0)
                    binding.habitSymbols.children.firstOrNull { it.tag == symbol }?.let { binding.habitSymbols.check(it.id) }
                }
            })
        }
    }

    /** A chip that can be chosen in [group]; [value] is what it stands for. */
    private fun addChoice(group: ChipGroup, label: String, value: Any, chosen: Boolean) {
        val chip = ItemBreathChipBinding.inflate(layoutInflater, group, false).root
        chip.id = View.generateViewId()
        chip.text = label
        chip.tag = value
        // Restored by this screen; the ids are new after every rotation.
        chip.isSaveEnabled = false
        group.addView(chip)
        if (chosen) group.check(chip.id)
    }

    private fun checkedTags(group: ChipGroup): List<Any> =
        group.children.filterIsInstance<Chip>().filter { it.isChecked }.mapNotNull { it.tag }.toList()

    private fun addSymbols(chosen: String) {
        // A symbol from a later version of the app stays available.
        for (symbol in (HABIT_SYMBOLS + chosen).distinct())
            addChoice(binding.habitSymbols, symbol, symbol, symbol == chosen)
    }

    /** The weekdays, starting with the first day of the week in the user's region. */
    private fun addWeekdays(chosen: Set<Int>) {
        val first = WeekFields.of(appLocale()).firstDayOfWeek
        for (offset in 0L..6L) {
            val day = first.plus(offset).value
            addChoice(binding.habitWeekdayChips, weekdayName(day), day, day in chosen)
        }
    }

    private fun checkedWeekdays(): Set<Int> = checkedTags(binding.habitWeekdayChips).filterIsInstance<Int>().toSet()

    private fun linkedNames(habit: Habit?): Set<String> {
        val data = HabitStore.load(this)
        return habit?.helpsWith.orEmpty().mapNotNull { data.entryName(it) }.toSet()
    }

    private fun addEntries(chosen: Set<String>) {
        binding.habitHelpsTitle.visibility = if (Main.addictions.isEmpty()) View.GONE else View.VISIBLE
        for (addiction in Main.addictions) {
            binding.habitHelps.addView(MaterialCheckBox(this).apply {
                text = addiction.name
                isChecked = addiction.name in chosen
            })
        }
    }

    private fun checkedEntries(): List<String> =
        binding.habitHelps.children.filterIsInstance<MaterialCheckBox>().filter { it.isChecked }.map { it.text.toString() }.toList()

    /** Shows only the fields that belong to the chosen options; with [animate] new ones fade in. */
    private fun showFields(animate: Boolean = false) {
        fun View.showIf(condition: Boolean) {
            if (condition && animate && visibility != View.VISIBLE) return fadeIn()
            // Already visible and still fading in: let it finish.
            if (condition == (visibility == View.VISIBLE) && animate) return
            cancelFade()
            visibility = if (condition) View.VISIBLE else View.GONE
        }
        val frequency = binding.habitFrequency.checkedRadioButtonId
        binding.habitWeekdayChips.showIf(frequency == R.id.habit_weekdays)
        binding.habitCountLayout.showIf(frequency == R.id.habit_times || frequency == R.id.habit_interval)
        binding.habitCountLayout.hint =
            if (frequency == R.id.habit_interval) getString(R.string.habit_interval_hint, HabitSchedule.MAX_INTERVAL)
            else getString(R.string.habit_times_hint)
        binding.habitCountLayout.error = null
        binding.habitTargetRow.showIf(binding.habitMeasured.isChecked)
    }

    // --- Reminder -----------------------------------------------------------------------------------------

    private fun showReminder() {
        binding.btnHabitReminderOff.visibility = if (reminder == NO_REMINDER) View.GONE else View.VISIBLE
        binding.btnHabitReminder.text = if (reminder == NO_REMINDER) getString(R.string.habit_reminder_none)
            else timeOfDay(reminder)
    }

    private fun pickReminder() {
        if (supportFragmentManager.isStateSaved) return
        val start = if (reminder == NO_REMINDER) DEFAULT_REMINDER else reminder
        val picker = MaterialTimePicker.Builder()
            .setTitleText(R.string.habit_reminder)
            .setTimeFormat(if (DateFormat.is24HourFormat(this)) TimeFormat.CLOCK_24H else TimeFormat.CLOCK_12H)
            .setHour(start / 60)
            .setMinute(start % 60)
            .build()
        picker.addOnPositiveButtonClickListener {
            val chosen = picker.hour * 60 + picker.minute
            if (MilestoneNotifier.hasPermission(this)) {
                reminder = chosen
                showReminder()
            } else {
                wantedReminder = chosen
                askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        picker.show(supportFragmentManager, TAG_TIME)
    }

    // --- Saving ---------------------------------------------------------------------------------------------

    /** The chosen schedule, or null (with an error at the field) if something is missing. */
    private fun chosenSchedule(): HabitSchedule? {
        val frequency = when (binding.habitFrequency.checkedRadioButtonId) {
            R.id.habit_weekdays -> {
                val days = checkedWeekdays()
                if (days.isEmpty()) {
                    Toast.makeText(this, R.string.habit_error_weekdays, Toast.LENGTH_SHORT).show()
                    return null
                }
                return HabitSchedule(HabitFrequency.WEEKDAYS, weekdays = days).normalized()
            }
            R.id.habit_times -> HabitFrequency.TIMES_PER_WEEK
            R.id.habit_interval -> HabitFrequency.EVERY_N_DAYS
            else -> return HabitSchedule()
        }
        val allowed = if (frequency == HabitFrequency.TIMES_PER_WEEK) 1..6 else 2..HabitSchedule.MAX_INTERVAL
        val count = binding.habitCountInput.text?.toString()?.trim()?.toIntOrNull()
        if (count == null || count !in allowed) {
            binding.habitCountLayout.error = getString(R.string.habit_error_count, allowed.first, allowed.last)
            return null
        }
        return HabitSchedule(frequency, count = count)
    }

    private fun save() {
        val name = binding.habitNameInput.text?.toString().orEmpty().trim()
        if (name.isEmpty()) {
            binding.habitNameLayout.error = getString(R.string.error_empty_name)
            binding.habitNameInput.requestFocus()
            return
        }
        val schedule = chosenSchedule() ?: return
        val measured = binding.habitMeasured.isChecked
        val target = if (!measured) null else {
            val value = binding.habitTargetInput.text?.toString()?.toDoubleLenient()
            if (value == null || value <= 0.0 || value > Habit.MAX_AMOUNT) {
                binding.habitTargetLayout.error = getString(R.string.error_invalid_amount)
                binding.habitTargetInput.requestFocus()
                return
            }
            value
        }
        val entries = checkedEntries()
        HabitStore.update(this) { data ->
            // The current version, not the one from when the screen opened: a reminder may have
            // marked a day meanwhile.
            val base = original?.let { data.habit(it.id) ?: return@update data }
                ?: Habit(id = newHabitId(), name = name, createdOn = currentHabitDay())
            var all = data
            val ids = entries.map { entry ->
                val (changed, id) = all.withEntry(entry)
                all = changed
                id
            }
            all.withHabit(
                base.copy(
                    name = name,
                    symbol = checkedTags(binding.habitSymbols).firstOrNull() as? String ?: base.symbol,
                    schedule = schedule,
                    target = target,
                    unit = if (measured) binding.habitUnitInput.text?.toString().orEmpty().trim() else "",
                    reminderMinute = reminder.takeIf { it != NO_REMINDER },
                    helpsWith = ids
                )
            )
        }
        finish()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_info, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        handleInfoMenuItem(item.itemId, R.string.habits, R.string.info_habit_edit) || super.onOptionsItemSelected(item)
}
