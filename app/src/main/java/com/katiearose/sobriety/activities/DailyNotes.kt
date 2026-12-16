package com.katiearose.sobriety.activities

import com.katiearose.sobriety.utils.AppLock
import com.katiearose.sobriety.utils.handleInfoMenuItem
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.datepicker.CalendarConstraints
import com.google.android.material.datepicker.DateValidatorPointBackward
import com.google.android.material.datepicker.MaterialDatePicker
import com.katiearose.sobriety.NoteAdapter
import com.katiearose.sobriety.R
import com.katiearose.sobriety.databinding.ActivityDailyNotesBinding
import com.katiearose.sobriety.databinding.DialogAddNoteBinding
import com.katiearose.sobriety.shared.Addiction
import com.katiearose.sobriety.shared.CacheHandler
import com.katiearose.sobriety.shared.Mood
import com.katiearose.sobriety.shared.checkInSummary
import com.katiearose.sobriety.shared.deleteCheckIn
import com.katiearose.sobriety.shared.setMood
import com.katiearose.sobriety.utils.PRESS_SCALE_BUTTON
import com.katiearose.sobriety.utils.applyElasticOverscroll
import com.katiearose.sobriety.utils.applyPressFeedback
import com.katiearose.sobriety.utils.applyThemes
import com.katiearose.sobriety.utils.cancelPressFeedback
import com.katiearose.sobriety.utils.loadAddictionFromIntent
import com.katiearose.sobriety.utils.getDateFormatPattern
import com.katiearose.sobriety.utils.getSharedPref
import com.katiearose.sobriety.utils.hapticTick
import com.katiearose.sobriety.utils.moodEmoji
import com.katiearose.sobriety.utils.addMoodButtons
import com.katiearose.sobriety.utils.moodName
import com.katiearose.sobriety.utils.resetElasticOverscroll
import com.katiearose.sobriety.utils.showConfirmDialog
import com.katiearose.sobriety.utils.write
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toLocalDateTime
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * "Daily notes" screen of one addiction: the daily check-in (Sobriety Neo) with a mood (1-5) and
 * a free-text note per calendar day (a small diary). Opened from the notes button on a card.
 *
 * The card at the top shows today's check-in, the average mood of the last 7 days and how many
 * days in a row the user checked in. The mood is stored in `Addiction.moods`, the note in
 * `Addiction.dailyNotes` as before (see CheckIns.kt in the shared module).
 *
 * With the extra [EXTRA_OPEN_CHECK_IN] the check-in sheet for today opens right away (used by the
 * daily reminder notification).
 */
class DailyNotes : AppCompatActivity() {

    companion object {
        /** Boolean extra: open the check-in sheet for today when the screen starts. */
        const val EXTRA_OPEN_CHECK_IN = "com.katiearose.sobriety.EXTRA_OPEN_CHECK_IN"
        private const val TAG_DATE_PICKER = "check_in_date"
    }

    private lateinit var binding: ActivityDailyNotesBinding
    private lateinit var adapter: NoteAdapter
    private lateinit var dateFormat: DateTimeFormatter
    private lateinit var addiction: Addiction
    private lateinit var cacheHandler: CacheHandler

    private fun today(): LocalDate = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date

    override fun onCreate(savedInstanceState: Bundle?) {
        applyThemes()
        super.onCreate(savedInstanceState)
        binding = ActivityDailyNotesBinding.inflate(layoutInflater)
        setContentView(binding.root)
        // A date picker brought back after a rotation lost its callback (and its sheet): close it.
        (supportFragmentManager.findFragmentByTag(TAG_DATE_PICKER) as? androidx.fragment.app.DialogFragment)
            ?.dismissAllowingStateLoss()
        dateFormat = DateTimeFormatter.ofPattern(getSharedPref().getDateFormatPattern())
        cacheHandler = CacheHandler(this)

        addiction = loadAddictionFromIntent() ?: run {
            finish()
            return
        }
        supportActionBar?.subtitle = addiction.name
        adapter = NoteAdapter(addiction, this, { showCheckInSheet(true, it) }) { date ->
            showConfirmDialog(
                getString(R.string.delete),
                getString(R.string.check_in_delete_confirm, dateFormat.format(date.toJavaLocalDate()))
            ) {
                addiction.deleteCheckIn(date)
                updateNotesList()
            }
        }
        binding.notesList.layoutManager = LinearLayoutManager(this)
        binding.notesList.adapter = adapter
        binding.notesList.applyElasticOverscroll()

        binding.addNoteFab.applyPressFeedback(PRESS_SCALE_BUTTON)
        binding.addNoteFab.setOnClickListener { showCheckInSheet(false, today()) }
        binding.btnCheckIn.setOnClickListener { showCheckInSheet(today() in addiction.moods || today() in addiction.dailyNotes, today()) }
        showSummary()

        // Only on the first start, not again after a rotation.
        if (savedInstanceState == null && intent.getBooleanExtra(EXTRA_OPEN_CHECK_IN, false)) {
            showCheckInSheet(false, today())
        }
    }

    override fun onResume() {
        super.onResume()
        // The day may have changed while the screen was in the background.
        if (::addiction.isInitialized) showSummary()
    }

    override fun onPause() {
        if (::binding.isInitialized) {
            binding.notesList.resetElasticOverscroll()
            binding.addNoteFab.cancelPressFeedback()
        }
        super.onPause()
    }

    override fun onDestroy() {
        if (::binding.isInitialized) {
            binding.notesList.resetElasticOverscroll()
            binding.addNoteFab.cancelPressFeedback()
        }
        super.onDestroy()
    }

    /** Fills the check-in card at the top. */
    private fun showSummary() {
        val today = today()
        val summary = addiction.checkInSummary(today)
        val mood = addiction.moods[today]
        val hasNote = !addiction.dailyNotes[today].isNullOrBlank()
        binding.checkInToday.text = when {
            mood != null -> getString(R.string.check_in_today_done, "${moodEmoji(mood)} ${moodName(mood)}")
            hasNote -> getString(R.string.check_in_today_done, getString(R.string.note))
            else -> getString(R.string.check_in_today_open)
        }
        val format = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }
        binding.checkInAverage.text = summary.averageLastSevenDays?.let {
            getString(R.string.check_in_average, format.format(it), Mood.MAX)
        }
        binding.checkInAverage.visibility = if (summary.averageLastSevenDays == null) View.GONE else View.VISIBLE
        binding.checkInStreak.text = getString(R.string.check_in_streak, summary.streak)
        binding.checkInStreak.visibility = if (summary.streak == 0) View.GONE else View.VISIBLE
    }

    /**
     * Shows the bottom sheet for the check-in of a day: a mood and / or a note.
     *
     * @param isEdit true to change the check-in of [date] (the date can not be changed then),
     *   false for a new one, where the date can be picked (default: today, no future days)
     * @param date the day of the check-in
     */
    private fun showCheckInSheet(isEdit: Boolean, date: LocalDate) {
        var pickedDate = date
        val sheet = DialogAddNoteBinding.inflate(layoutInflater)
        val dialog = BottomSheetDialog(this)
        // Own window: hide it from screenshots too while the app lock is on.
        AppLock.secureDialog(dialog)
        dialog.setContentView(sheet.root)

        // Mood buttons 1..5; the checked one is the mood (none checked = no mood).
        val moodButtons = addMoodButtons(sheet.moodGroup)
        moodButtons.values.forEach { it.applyPressFeedback(PRESS_SCALE_BUTTON) }
        var updatingMood = false
        fun chosenMood(): Int? = moodButtons.entries.firstOrNull { it.value.id == sheet.moodGroup.checkedButtonId }?.key
        fun showMoodLabel() {
            sheet.moodLabel.text = chosenMood()?.let { moodName(it) }.orEmpty()
        }
        sheet.moodGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!updatingMood && isChecked) {
                moodButtons.values.firstOrNull { it.id == checkedId }?.hapticTick()
            }
            showMoodLabel()
            sheet.noteInputLayout.error = null
        }
        /** Shows the mood and note already saved for [day] (or empty fields). */
        fun fillIn(day: LocalDate) {
            updatingMood = true
            try {
                val saved = addiction.moods[day]
                if (saved != null) moodButtons[saved]?.let { sheet.moodGroup.check(it.id) } else sheet.moodGroup.clearChecked()
            } finally {
                updatingMood = false
            }
            sheet.noteInput.setText(addiction.dailyNotes[day].orEmpty())
            showMoodLabel()
        }
        fillIn(date)
        dialog.setOnDismissListener {
            moodButtons.values.forEach { it.cancelPressFeedback() }
        }

        if (isEdit) {
            sheet.dateStr.visibility = View.GONE
            sheet.noteDate.visibility = View.GONE
        } else {
            sheet.noteDate.text = dateFormat.format(pickedDate.toJavaLocalDate())
            sheet.noteDate.setOnClickListener {
                if (supportFragmentManager.isStateSaved) return@setOnClickListener
                val picker = MaterialDatePicker.Builder.datePicker()
                    // A check-in for a day that has not come yet makes no sense.
                    .setCalendarConstraints(CalendarConstraints.Builder().setValidator(DateValidatorPointBackward.now()).build())
                    .build()
                picker.addOnPositiveButtonClickListener {
                    // The date picker returns midnight in UTC, so convert it in UTC as well.
                    // Using the local zone here could shift the date by one day.
                    pickedDate = Instant.fromEpochMilliseconds(it).toLocalDateTime(TimeZone.UTC).date
                    sheet.noteDate.text = dateFormat.format(pickedDate.toJavaLocalDate())
                    fillIn(pickedDate)
                }
                picker.show(supportFragmentManager, TAG_DATE_PICKER)
            }
        }
        sheet.btnSave.setOnClickListener {
            val mood = chosenMood()
            val note = sheet.noteInput.text?.toString().orEmpty()
            if (mood == null && note.isBlank()) {
                sheet.noteInputLayout.error = getString(R.string.check_in_empty)
                return@setOnClickListener
            }
            if (mood != null) addiction.setMood(pickedDate, mood) else addiction.moods.remove(pickedDate)
            if (note.isNotBlank()) addiction.dailyNotes[pickedDate] = note else addiction.dailyNotes.remove(pickedDate)
            updateNotesList()
            dialog.dismiss()
        }
        dialog.show()
    }

    /** Saves the check-ins and refreshes the list and the card. */
    private fun updateNotesList() {
        cacheHandler.write()
        adapter.update()
        showSummary()
    }

    // "i" button in the top bar (Sobriety Neo), see utils/InfoUtils.kt.
    override fun onCreateOptionsMenu(menu: android.view.Menu): Boolean {
        menuInflater.inflate(R.menu.menu_info, menu)
        return true
    }

    override fun onOptionsItemSelected(item: android.view.MenuItem): Boolean =
        handleInfoMenuItem(item.itemId, R.string.daily_notes, R.string.info_daily_notes) || super.onOptionsItemSelected(item)
}
