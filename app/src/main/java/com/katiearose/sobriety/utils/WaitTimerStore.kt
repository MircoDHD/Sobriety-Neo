package com.katiearose.sobriety.utils

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.edit

/**
 * The one 15 minute timer of "Help now", shared by every screen that shows it: the help section
 * of the new main screen and the own "Help now" screen (which the timer notification opens).
 *
 * Without a shared place, each screen kept its own timer: tapping the notification opened a
 * screen that knew nothing about the running timer, so it could not be followed or stopped there.
 *
 * The end is stored in [SystemClock.elapsedRealtime] (not changed when the user sets the clock).
 * That clock starts again at 0 after a reboot, so the boot count is stored with it; a timer from
 * before a reboot is dropped (its notification is gone after a reboot anyway).
 *
 * Stored in its own small preference file, not in the settings, because it is no setting.
 */
object WaitTimerStore {

    /** Length of the timer. */
    const val DURATION_MILLIS = 15 * 60 * 1000L

    private const val PREFS = "help_now_timer"
    private const val KEY_END = "end_elapsed"
    private const val KEY_BOOT = "boot_count"

    /**
     * End of the running timer in [SystemClock.elapsedRealtime], or 0 when no timer runs. A timer
     * that already ended is still returned (a value in the past), so the screen can show "done"
     * once; [clear] it after that.
     */
    fun endElapsed(context: Context): Long {
        val prefs = context.prefs()
        val end = prefs.getLong(KEY_END, 0L)
        if (end <= 0L) return 0L
        val left = end - SystemClock.elapsedRealtime()
        // Another boot, or an end further away than a whole timer: not a timer of this boot.
        if (prefs.getInt(KEY_BOOT, -1) != bootCount(context) || left > DURATION_MILLIS) {
            clear(context)
            return 0L
        }
        return end
    }

    /** Starts the shared timer now and returns its end in [SystemClock.elapsedRealtime]. */
    fun start(context: Context): Long {
        val end = SystemClock.elapsedRealtime() + DURATION_MILLIS
        context.prefs().edit {
            putLong(KEY_END, end)
            putInt(KEY_BOOT, bootCount(context))
        }
        return end
    }

    /** Stops (or forgets an ended) shared timer. */
    fun clear(context: Context) {
        context.prefs().edit { remove(KEY_END).remove(KEY_BOOT) }
    }

    private fun Context.prefs() = applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Android's boot counter (readable without permission); -1 if a system does not provide it. */
    private fun bootCount(context: Context): Int =
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
}
