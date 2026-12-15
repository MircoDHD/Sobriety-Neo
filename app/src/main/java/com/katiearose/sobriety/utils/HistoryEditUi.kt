package com.katiearose.sobriety.utils

import android.content.Context
import android.text.format.DateFormat
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.DialogFragment
import com.google.android.material.datepicker.CalendarConstraints
import com.google.android.material.datepicker.DateValidatorPointBackward
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import com.katiearose.sobriety.R
import com.katiearose.sobriety.shared.HistoryEditResult
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/*
 * UI helpers for editing the history (Sobriety Neo): choosing a moment with the date and time
 * pickers, showing a moment as text, and turning a HistoryEditResult into a message.
 * Used by the relapse sheet (TrackerDialogs.kt) and the timeline screen.
 */

/**
 * Shows a moment in the user's chosen date format with hours and minutes, for example
 * "14:30 March 05 2026". Seconds are left out on purpose: the pickers only choose minutes.
 */
fun Context.formatMoment(millis: Long): String {
    val pattern = "HH:mm ${getSharedPref().getDateFormatPattern()}"
    return DateTimeFormatter.ofPattern(pattern)
        .format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))
}

/**
 * Lets the user choose a moment: first the date, then the time. Days in the future can not be
 * picked (a relapse can not happen tomorrow); a time later today is caught by the caller through
 * [HistoryEditResult.IN_FUTURE].
 *
 * @param initialMillis the moment both pickers open at
 * @param dateTitle title of the date picker
 * @param timeTitle title of the time picker
 * @param onPicked called with the chosen moment in epoch milliseconds (seconds are 0)
 */
fun AppCompatActivity.pickMoment(
    initialMillis: Long,
    @StringRes dateTitle: Int,
    @StringRes timeTitle: Int,
    onPicked: (Long) -> Unit
) {
    val zone = ZoneId.systemDefault()
    val initial = Instant.ofEpochMilli(initialMillis).atZone(zone)
    // The date picker works with midnight in UTC of the selected day, see Create.kt.
    val initialSelection = initial.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val datePicker = MaterialDatePicker.Builder.datePicker()
        .setTitleText(dateTitle)
        .setSelection(initialSelection)
        .setCalendarConstraints(
            CalendarConstraints.Builder().setValidator(DateValidatorPointBackward.now()).build()
        )
        .build()
    datePicker.addOnPositiveButtonClickListener { selection ->
        val date: LocalDate = Instant.ofEpochMilli(selection).atZone(ZoneOffset.UTC).toLocalDate()
        val timePicker = MaterialTimePicker.Builder()
            .setTitleText(timeTitle)
            // Follow the phone's 12 / 24 hour setting.
            .setTimeFormat(if (DateFormat.is24HourFormat(this)) TimeFormat.CLOCK_24H else TimeFormat.CLOCK_12H)
            .setHour(initial.hour)
            .setMinute(initial.minute)
            .build()
        timePicker.addOnPositiveButtonClickListener {
            // The pickers only know minutes. If the user kept the day, hour and minute they were
            // shown, keep the exact moment (with seconds): otherwise confirming an unchanged time
            // would move a relapse back by up to 59 seconds, possibly before another one.
            if (date == initial.toLocalDate() && timePicker.hour == initial.hour && timePicker.minute == initial.minute) {
                onPicked(initialMillis)
                return@addOnPositiveButtonClickListener
            }
            val moment = ZonedDateTime.of(date, LocalTime.of(timePicker.hour, timePicker.minute), zone)
            onPicked(moment.toInstant().toEpochMilli())
        }
        if (!supportFragmentManager.isStateSaved) timePicker.show(supportFragmentManager, TAG_TIME)
    }
    if (!supportFragmentManager.isStateSaved) datePicker.show(supportFragmentManager, TAG_DATE)
}

private const val TAG_DATE = "history_date"
private const val TAG_TIME = "history_time"

/**
 * Closes date / time pickers of [pickMoment] that Android brought back after the screen was
 * rotated. Their "OK" callback lived in the old screen and is gone, so they would do nothing;
 * it is clearer to close them (the user simply starts again). Call after super.onCreate().
 */
fun AppCompatActivity.dismissOrphanedMomentPickers() {
    listOf(TAG_DATE, TAG_TIME).forEach { tag ->
        (supportFragmentManager.findFragmentByTag(tag) as? DialogFragment)?.dismissAllowingStateLoss()
    }
}

/** A short, user-facing explanation why a history edit was refused. */
fun Context.historyEditErrorText(result: HistoryEditResult): String = getString(
    when (result) {
        HistoryEditResult.OK -> R.string.history_saved
        HistoryEditResult.IN_FUTURE -> R.string.history_error_in_future
        HistoryEditResult.BEFORE_FIRST_START -> R.string.history_error_before_first_start
        HistoryEditResult.IN_STOPPED_TIME -> R.string.history_error_in_stopped_time
        HistoryEditResult.SAME_TIME -> R.string.history_error_same_time
        HistoryEditResult.BEFORE_PREVIOUS -> R.string.history_error_before_previous
        HistoryEditResult.AFTER_NEXT -> R.string.history_error_after_next
        HistoryEditResult.NOT_RUNNING -> R.string.history_error_not_running
        HistoryEditResult.NOT_A_RELAPSE -> R.string.history_error_not_a_relapse
    }
)
