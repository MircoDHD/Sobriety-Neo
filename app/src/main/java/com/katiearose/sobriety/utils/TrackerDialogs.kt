package com.katiearose.sobriety.utils

import android.app.Dialog
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.edit
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.katiearose.sobriety.R
import com.katiearose.sobriety.databinding.DialogAddNoteAfterRelapseBinding
import com.katiearose.sobriety.databinding.DialogRelapseBinding
import com.katiearose.sobriety.shared.Addiction
import com.katiearose.sobriety.shared.CacheHandler
import com.katiearose.sobriety.shared.HistoryEditResult
import com.katiearose.sobriety.shared.RelapseCost
import com.katiearose.sobriety.shared.primaryCurrency
import com.katiearose.sobriety.shared.relapseAt
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

/*
 * Dialogs used by both main screens (new UI and classic UI) when a relapse is logged.
 */

/** Upper limits for the "time spent" fields of the relapse dialog. */
private const val MAX_RELAPSE_HOURS = 999L
private const val MAX_RELAPSE_MINUTES = 59999L

/**
 * Bottom sheet for logging a relapse, with optional fields for the money and time spent.
 * Empty fields count as 0. The costs are stored with the relapse and subtracted from the
 * savings (see SavingsCalculator.kt).
 *
 * "When did it happen?" is "Now" by default. The user can pick another moment instead; the
 * relapse is then logged with [relapseAt] (HistoryEdit.kt in the shared module), which also
 * handles a moment inside an older attempt (that attempt is split, the streak stays).
 */
fun AppCompatActivity.showRelapseSheet(addiction: Addiction, onLogged: () -> Unit) {
    val sheet = DialogRelapseBinding.inflate(layoutInflater)
    val dialog = BottomSheetDialog(this)
    dialog.setContentView(sheet.root)
    // Own window: hide it from screenshots too while the app lock is on.
    AppLock.secureDialog(dialog)
    sheet.relapseQuestion.text = getString(R.string.relapse_confirm, addiction.name)
    sheet.btnInfo.setInfoClick(R.string.relapse, R.string.info_relapse)
    // Feature switches: costs belong to the savings, the link to "Help now".
    if (!isFeatureOn(Feature.SAVINGS)) listOf(sheet.relapseCostsHeader, sheet.moneyInputLayout, sheet.relapseTimeSpentRow)
        .forEach { it.visibility = View.GONE }
    if (!isFeatureOn(Feature.HELP_NOW)) sheet.btnOnlyCraving.visibility = View.GONE
    // Not a relapse yet, only a strong urge: offer the "Help now" screen instead.
    sheet.btnOnlyCraving.setOnClickListener {
        dialog.dismiss()
        openHelpNow(addiction)
    }

    // null = "Now" (the moment the button is pressed), otherwise the picked moment.
    var pickedMillis: Long? = null
    fun showPickedTime() {
        val picked = pickedMillis
        sheet.btnRelapseTime.text = if (picked == null) getString(R.string.relapse_time_now) else formatMoment(picked)
        sheet.btnRelapseTimeNow.visibility = if (picked == null) View.GONE else View.VISIBLE
        sheet.relapseTimeError.visibility = View.GONE
    }
    sheet.btnRelapseTime.setOnClickListener {
        pickMoment(pickedMillis ?: System.currentTimeMillis(), R.string.pick_relapse_date, R.string.pick_relapse_time) {
            pickedMillis = it
            showPickedTime()
        }
    }
    sheet.btnRelapseTimeNow.setOnClickListener {
        pickedMillis = null
        showPickedTime()
    }
    // Show the currency of the money savings in the hint, e.g. "Money spent (€)".
    val currency = addiction.primaryCurrency
    if (currency.isNotEmpty())
        sheet.moneyInputLayout.hint = getString(R.string.relapse_money_spent_with_currency, currency)
    sheet.btnCancel.setOnClickListener { dialog.dismiss() }
    sheet.btnLogRelapse.setOnClickListener {
        val moneyText = sheet.moneyInput.text.toString()
        val money = if (moneyText.isBlank()) 0.0 else moneyText.toDoubleLenient()
        val hours = sheet.hoursInput.text.toString().trim().let { t -> if (t.isEmpty()) 0L else t.toLongOrNull() }
        val minutes = sheet.minutesInput.text.toString().trim().let { t -> if (t.isEmpty()) 0L else t.toLongOrNull() }
        // Check the inputs; nothing is saved while one of them is invalid.
        sheet.moneyInputLayout.error =
            if (money == null || money < 0) getString(R.string.error_invalid_amount) else null
        sheet.hoursInputLayout.error =
            if (hours == null || hours !in 0..MAX_RELAPSE_HOURS) getString(R.string.error_amount_too_large, MAX_RELAPSE_HOURS) else null
        sheet.minutesInputLayout.error =
            if (minutes == null || minutes !in 0..MAX_RELAPSE_MINUTES) getString(R.string.error_amount_too_large, MAX_RELAPSE_MINUTES) else null
        if (money == null || money < 0 || hours == null || hours !in 0..MAX_RELAPSE_HOURS ||
            minutes == null || minutes !in 0..MAX_RELAPSE_MINUTES) return@setOnClickListener

        val cost = RelapseCost(System.currentTimeMillis(), money, hours * 60 + minutes)
        val picked = pickedMillis
        val relapseMillis: Long
        if (picked == null) {
            // The usual case: the relapse happens right now.
            addiction.relapse(cost)
            relapseMillis = addiction.history.keys.last()
        } else {
            val result = addiction.relapseAt(picked, System.currentTimeMillis(), cost)
            if (result != HistoryEditResult.OK) {
                // Nothing was changed; explain why and let the user pick another moment.
                sheet.relapseTimeError.text = historyEditErrorText(result)
                sheet.relapseTimeError.visibility = View.VISIBLE
                return@setOnClickListener
            }
            relapseMillis = picked
            // A moment inside an older attempt does not touch the current streak; say so,
            // otherwise it looks as if nothing happened.
            if (addiction.history.keys.last() != picked) toast(R.string.relapse_added_to_history)
        }
        // Only whether a time was picked is logged, never the time itself (privacy).
        DiagnosticsLog.event(
            "relapse_logged",
            "with_costs" to (money > 0 || hours > 0 || minutes > 0),
            "picked_time" to (picked != null)
        )
        CacheHandler(this).write()
        onLogged()
        dialog.dismiss()
        // The note belongs to the day of the relapse, which may be an earlier day.
        val relapseDate = Instant.fromEpochMilliseconds(relapseMillis)
            .toLocalDateTime(TimeZone.currentSystemDefault()).date
        showNoteAfterRelapseIfEnabled(addiction, relapseDate)
    }
    dialog.show()
}

/**
 * Asks the user whether to write a note about the relapse (can be turned off in the
 * settings or with the "don't show again" checkbox). The note is saved for [date], the day of
 * the relapse (today unless the user picked an earlier moment).
 */
fun AppCompatActivity.showNoteAfterRelapseIfEnabled(
    addiction: Addiction,
    date: LocalDate = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
) {
    val pref = getSharedPref()
    // The note belongs to the daily check-in; nothing to offer when that feature is off.
    if (pref.getAddNoteAfterRelapsePref() && isFeatureOn(Feature.CHECK_IN)) {
        var dialog: Dialog? = null
        val dialogViewBinding = DialogAddNoteAfterRelapseBinding.inflate(layoutInflater)
        val today = date
        with(dialogViewBinding) {
            // The default text speaks of "today"; for an earlier day name that day instead.
            val realToday = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
            if (date != realToday) {
                val dayText = java.time.LocalDate.of(date.year, date.month.number, date.day)
                    .format(java.time.format.DateTimeFormatter.ofPattern(pref.getDateFormatPattern()))
                noteQuestion.text = getString(R.string.add_note_after_past_relapse, dayText)
            }
            noteInput.setText(addiction.dailyNotes[today]) //TextView.setText does accept a null CharSequence.
            btnSave.setOnClickListener { _ ->
                if (noteInput.isInputEmpty()) {
                    noteInputLayout.error = getString(R.string.error_empty_note)
                } else {
                    addiction.dailyNotes[today] = noteInput.text.toString()
                    CacheHandler(this@showNoteAfterRelapseIfEnabled).write()
                    requireNotNull(dialog).dismiss()
                }
            }
        }
        with(BottomSheetDialog(this)) {
            dialog = this
            setContentView(dialogViewBinding.root)
            AppLock.secureDialog(this)
            setOnDismissListener {
                if (dialogViewBinding.dontShowAgain.isChecked) {
                    pref.edit { putBoolean("add_note_after_relapse", false) }
                }
            }
            show()
        }
    }
}
