package com.katiearose.sobriety.utils

import android.app.Dialog
import android.graphics.Typeface
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.CircularProgressIndicator
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.katiearose.sobriety.R

/**
 * Dialogs for password-protected exports, imports and automatic backups (both variants).
 *
 * Passwords are handled as [CharArray] and never as [String], so they can be wiped from memory
 * after use; the text fields are cleared when a dialog closes. Autofill is off for these fields
 * (no password manager entry for a file password is offered by accident), and every dialog is
 * protected like the other dialogs with personal content ([AppLock.secureDialog]).
 */

/** Minimum length of a new backup password. A long passphrase is better; this is the floor. */
const val BACKUP_PASSWORD_MIN_LENGTH = 8

/**
 * Asks for a new password, entered twice.
 *
 * @param allowWithout shows a "Without password" button that calls [onResult] with null
 * @param onResult the password (the caller wipes it with `fill('\u0000')` after use), or null
 */
fun Fragment.askNewBackupPassword(
    title: Int,
    message: Int,
    allowWithout: Boolean,
    onResult: (CharArray?) -> Unit
) {
    val context = requireContext()
    val (firstLayout, first) = passwordField(R.string.backup_password)
    val (secondLayout, second) = passwordField(R.string.backup_password_repeat)
    val content = dialogContent(message, firstLayout, secondLayout)
    val builder = MaterialAlertDialogBuilder(context)
        .setTitle(title)
        .setView(content)
        .setPositiveButton(R.string.backup_password_use, null)
        .setNegativeButton(android.R.string.cancel, null)
    if (allowWithout) builder.setNeutralButton(R.string.backup_without_password) { _, _ -> onResult(null) }
    val dialog = builder.create()
    AppLock.secureDialog(dialog)
    dialog.setOnShowListener {
        // Own click handler: the dialog stays open while the input is not valid.
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            firstLayout.error = null
            secondLayout.error = null
            val a = first.text
            val b = second.text
            when {
                a == null || a.length < BACKUP_PASSWORD_MIN_LENGTH ->
                    firstLayout.error = getString(R.string.backup_password_too_short, BACKUP_PASSWORD_MIN_LENGTH)
                b == null || !a.contentEquals(b) ->
                    secondLayout.error = getString(R.string.backup_password_mismatch)
                else -> {
                    val password = a.toCharArray()
                    dialog.dismiss()
                    onResult(password)
                }
            }
        }
    }
    dialog.setOnDismissListener { first.text?.clear(); second.text?.clear() }
    dialog.show()
}

/**
 * Asks for the password of an encrypted file.
 *
 * @param wrongBefore shows "Wrong password" right away (after a failed attempt)
 */
fun Fragment.askBackupPassword(wrongBefore: Boolean, onPassword: (CharArray) -> Unit) {
    val (layout, field) = passwordField(R.string.backup_password)
    if (wrongBefore) layout.error = getString(R.string.backup_password_wrong)
    val dialog = MaterialAlertDialogBuilder(requireContext())
        .setTitle(R.string.backup_import_password_title)
        .setView(dialogContent(R.string.backup_import_password_text, layout))
        .setPositiveButton(R.string.data_import) { _, _ ->
            field.text?.let { if (it.isNotEmpty()) onPassword(it.toCharArray()) }
        }
        .setNegativeButton(android.R.string.cancel, null)
        .create()
    AppLock.secureDialog(dialog)
    dialog.setOnDismissListener { field.text?.clear() }
    dialog.show()
}

/**
 * Runs [work] on a background thread while a small, not cancellable progress dialog is shown
 * (the key derivation takes about a second on purpose), then calls [done] on the main thread,
 * but only while the screen still exists.
 */
fun <T> Fragment.runWithProgress(message: Int, work: () -> T, done: (Result<T>) -> Unit) {
    val context = requireContext()
    val padding = (24 * resources.displayMetrics.density).toInt()
    val content = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        setPadding(padding, padding, padding, padding)
        addView(CircularProgressIndicator(context).apply { isIndeterminate = true })
        addView(TextView(context).apply {
            setText(message)
            setPadding(padding, 0, 0, 0)
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        })
    }
    val dialog: Dialog = MaterialAlertDialogBuilder(context).setView(content).setCancelable(false).create()
    AppLock.secureDialog(dialog)
    dialog.show()
    val activity = requireActivity()
    Thread {
        val result = runCatching(work)
        activity.runOnUiThread {
            if (dialog.isShowing) dialog.dismiss()
            if (isAdded) done(result)
        }
    }.apply { name = "backup-crypto" }.start()
}

/** Copies the typed text into a new char array (no String copy of the password). */
private fun Editable.toCharArray(): CharArray = CharArray(length).also { TextUtils.getChars(this, 0, length, it, 0) }

private fun Fragment.passwordField(hint: Int): Pair<TextInputLayout, TextInputEditText> {
    val layout = TextInputLayout(requireContext()).apply {
        this.hint = getString(hint)
        endIconMode = TextInputLayout.END_ICON_PASSWORD_TOGGLE
    }
    val input = TextInputEditText(layout.context).apply {
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        // Password input switches to a monospace font; keep the normal one.
        typeface = Typeface.DEFAULT
    }
    layout.addView(input)
    return layout to input
}

private fun Fragment.dialogContent(message: Int, vararg fields: View): LinearLayout {
    val padding = (20 * resources.displayMetrics.density).toInt()
    return LinearLayout(requireContext()).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(padding, padding / 2, padding, 0)
        addView(TextView(context).apply { setText(message) })
        fields.forEach { addView(it) }
    }
}
