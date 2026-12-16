package com.katiearose.sobriety.utils

import android.content.Context
import android.content.Intent
import android.text.InputType
import android.view.View
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.katiearose.sobriety.R
import com.katiearose.sobriety.activities.HelpNow
import com.katiearose.sobriety.activities.Main
import com.katiearose.sobriety.databinding.DialogCravingBinding
import com.katiearose.sobriety.shared.Addiction
import com.katiearose.sobriety.shared.CacheHandler
import com.katiearose.sobriety.shared.Craving
import com.katiearose.sobriety.shared.logCraving
import kotlin.math.roundToInt

/*
 * Dialogs of the craving log and the personal reasons (Sobriety Neo), used by the "Help now"
 * screen, the craving log screen and the summary screen.
 */

/** Longest accepted personal reason; longer lines are cut (the user is told). */
private const val MAX_REASON_LENGTH = 300

/** Most reasons per entry; the screen should stay readable in a hard moment. */
private const val MAX_REASONS = 30

/**
 * Opens the "Help now" screen, for one entry or (with null) for all entries.
 * Works from both UI variants; the entry is passed as its position in [Main.addictions].
 */
fun Context.openHelpNow(addiction: Addiction? = null) {
    val intent = Intent(this, HelpNow::class.java)
    // By identity: two entries could have equal content (data class equality).
    val position = addiction?.let { a -> Main.addictions.indexOfFirst { it === a } } ?: -1
    if (position >= 0) intent.putExtra(Main.EXTRA_ADDICTION_POSITION, position)
    startActivity(intent)
}

/**
 * Runs [action] with one entry: directly if [preset] is given or only one of [trackers] (default:
 * all entries) exists, otherwise after the user picked one from a list. Shows a short message if there are no entries at all.
 */
fun Context.withChosenTracker(
    preset: Addiction?,
    trackers: List<Addiction> = Main.addictions.toList(),
    action: (Addiction) -> Unit
) {
    if (preset != null) return action(preset)
    when (trackers.size) {
        0 -> toast(R.string.help_no_entries)
        1 -> action(trackers[0])
        else -> {
            val dialog = MaterialAlertDialogBuilder(this)
                .setTitle(R.string.help_choose_entry)
                .setItems(trackers.map { it.name }.toTypedArray()) { _, which -> action(trackers[which]) }
                .setNegativeButton(android.R.string.cancel, null)
                .create()
            AppLock.secureDialog(dialog)
            dialog.show()
        }
    }
}

/**
 * Bottom sheet to log a craving of [addiction]: when (now or a picked moment), how strong (1-10),
 * an optional trigger (with suggestion chips) and an optional note. Saves to disk and calls
 * [onSaved] afterwards. Logging a craving never changes the counter.
 */
fun AppCompatActivity.showLogCravingSheet(addiction: Addiction, onSaved: () -> Unit = {}) {
    val sheet = DialogCravingBinding.inflate(layoutInflater)
    val dialog = BottomSheetDialog(this)
    dialog.setContentView(sheet.root)
    AppLock.secureDialog(dialog)
    sheet.cravingTitle.text = getString(R.string.craving_dialog_title, addiction.name)

    // null = "Now" (the moment "Save" is pressed), otherwise the picked moment.
    var pickedMillis: Long? = null
    fun showPickedTime() {
        val picked = pickedMillis
        sheet.btnCravingTime.text = if (picked == null) getString(R.string.craving_time_now) else formatMoment(picked)
        sheet.btnCravingTimeNow.visibility = if (picked == null) View.GONE else View.VISIBLE
    }
    sheet.btnCravingTime.setOnClickListener {
        pickMoment(pickedMillis ?: System.currentTimeMillis(), R.string.craving_pick_date, R.string.craving_pick_time) {
            // The date picker blocks future days, but a later time today is still possible.
            if (it > System.currentTimeMillis()) toast(R.string.craving_in_future)
            else {
                pickedMillis = it
                showPickedTime()
            }
        }
    }
    sheet.btnCravingTimeNow.setOnClickListener {
        pickedMillis = null
        showPickedTime()
    }

    fun showIntensity() {
        val text = getString(R.string.craving_intensity, sheet.cravingIntensity.value.roundToInt(), Craving.MAX_INTENSITY)
        sheet.cravingIntensityLabel.text = text
        // Screen readers read the same text for the slider.
        sheet.cravingIntensity.contentDescription = text
    }
    sheet.cravingIntensity.valueFrom = Craving.MIN_INTENSITY.toFloat()
    sheet.cravingIntensity.valueTo = Craving.MAX_INTENSITY.toFloat()
    sheet.cravingIntensity.value = Craving.DEFAULT_INTENSITY.toFloat()
    sheet.cravingIntensity.addOnChangeListener { _, _, _ -> showIntensity() }
    showIntensity()

    // Suggestion chips: tapping one fills in the trigger field (the user can still edit it).
    for (suggestion in resources.getStringArray(R.array.craving_trigger_suggestions)) {
        sheet.cravingTriggerChips.addView(Chip(this).apply {
            text = suggestion
            setOnClickListener {
                sheet.cravingTrigger.setText(suggestion)
                // The field may have cut a long (translated) text; use what it really holds.
                sheet.cravingTrigger.setSelection(sheet.cravingTrigger.text?.length ?: 0)
            }
        })
    }

    sheet.btnCravingSave.setOnClickListener {
        val time = pickedMillis ?: System.currentTimeMillis()
        addiction.logCraving(
            Craving(
                timeMillis = time,
                intensity = sheet.cravingIntensity.value.roundToInt(),
                trigger = sheet.cravingTrigger.text?.toString().orEmpty(),
                note = sheet.cravingNote.text?.toString().orEmpty()
            )
        )
        // Only that a craving was logged, never its content or time (privacy).
        DiagnosticsLog.event("craving_logged", "picked_time" to (pickedMillis != null))
        CacheHandler(this).write()
        sheet.btnCravingSave.hapticConfirm()
        toast(R.string.craving_saved)
        dialog.dismiss()
        onSaved()
    }
    dialog.show()
}

/**
 * Dialog to edit the personal reasons of [addiction]: one text field, one reason per line.
 * Empty lines are dropped. Saves to disk and calls [onSaved] afterwards.
 */
fun Context.showEditReasonsDialog(addiction: Addiction, onSaved: () -> Unit) {
    val layout = TextInputLayout(this).apply {
        // Short label; the example goes below the field, where long text can wrap.
        hint = getString(R.string.help_reasons_label)
        helperText = getString(R.string.help_reasons_hint)
    }
    // Created with the layout's context so it gets the text field style of the theme.
    val input = TextInputEditText(layout.context).apply {
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
            InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        minLines = 4
        // Long lists scroll inside the field instead of pushing the buttons off the screen.
        maxLines = 8
        setText(addiction.reasons.joinToString("\n"))
    }
    layout.addView(input)
    val container = FrameLayout(this).apply {
        val pad = (20 * resources.displayMetrics.density).toInt()
        setPadding(pad, pad / 2, pad, 0)
        addView(layout)
    }
    val dialog = MaterialAlertDialogBuilder(this)
        .setTitle(getString(R.string.help_reasons_dialog_title, addiction.name))
        .setView(container)
        .setPositiveButton(R.string.save) { _, _ ->
            val lines = input.text?.toString().orEmpty().lines().map { it.trim() }.filter { it.isNotEmpty() }
            val reasons = lines.map { it.take(MAX_REASON_LENGTH) }.take(MAX_REASONS)
            // Say so if something had to be cut, instead of losing it silently.
            if (lines.size > MAX_REASONS || lines.any { it.length > MAX_REASON_LENGTH })
                toast(getString(R.string.help_reasons_shortened, MAX_REASONS, MAX_REASON_LENGTH))
            addiction.reasons.clear()
            addiction.reasons.addAll(reasons)
            CacheHandler(this).write()
            onSaved()
        }
        .setNegativeButton(android.R.string.cancel, null)
        .create()
    AppLock.secureDialog(dialog)
    dialog.show()
}
