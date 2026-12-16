package com.katiearose.sobriety.utils

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.os.Build
import android.view.View
import androidx.preference.PreferenceManager

/**
 * Sobriety Neo: hides the app's content while the screen is shared or recorded.
 *
 * Android 15 (API 35) added [View.setContentSensitivity]: when a view is marked
 * [View.CONTENT_SENSITIVITY_SENSITIVE] and the user shares or records the whole screen (for
 * example in a video call), Android blanks that window in the shared picture. The user still sees
 * everything normally on the phone.
 *
 * Why the whole window and not single views: almost every screen shows something private (entry
 * names, notes, cravings, moods), so marking the root view is simpler and leaves no gaps when new
 * screens are added.
 *
 * Unlike the app lock's FLAG_SECURE this does **not** block screenshots or hide the app in
 * "recent apps"; it only affects screen sharing and recording. It works without the app lock.
 *
 * On by default (setting [PREF_KEY]); does nothing below Android 15, where Settings hides the
 * switch.
 */
object ScreenShareProtection {

    /** Settings key of the switch in "Privacy". */
    const val PREF_KEY = "hide_on_screen_share"

    /** True when the system supports the protection (Android 15 / API 35 and newer). */
    val isSupported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM

    private fun isEnabled(context: Context): Boolean =
        PreferenceManager.getDefaultSharedPreferences(context).getBoolean(PREF_KEY, true)

    /**
     * Marks (or unmarks) the screen's window content. Called every time a screen comes to the
     * front, so a change in the settings also reaches screens that were already open.
     */
    fun apply(activity: Activity) {
        // Version check first: on older systems the window is not touched at all.
        if (!isSupported) return
        applyTo(activity.window?.decorView, activity)
    }

    /**
     * Dialogs and bottom sheets have their own window and need their own mark. [AppLock.secureDialog]
     * calls this for every dialog that shows entry data.
     */
    fun apply(dialog: Dialog) {
        if (!isSupported) return
        // decorView creates the dialog's window frame if it does not exist yet (dialogs get here
        // before show()); that is the same early access enableEdgeToEdge() does for screens.
        applyTo(dialog.window?.decorView, dialog.context)
    }

    private fun applyTo(root: View?, context: Context) {
        if (root == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
        root.contentSensitivity = if (isEnabled(context)) {
            View.CONTENT_SENSITIVITY_SENSITIVE
        } else {
            // AUTO lets Android decide on its own (it hides password fields, for example).
            View.CONTENT_SENSITIVITY_AUTO
        }
    }
}
