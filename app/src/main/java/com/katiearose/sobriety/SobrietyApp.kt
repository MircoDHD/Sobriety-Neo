package com.katiearose.sobriety

import android.app.Activity
import android.app.Application
import android.content.ComponentCallbacks2
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.katiearose.sobriety.notifications.CheckInReminder
import com.katiearose.sobriety.notifications.HabitReminder
import com.katiearose.sobriety.notifications.MilestoneNotifier
import com.katiearose.sobriety.utils.AppLock
import com.katiearose.sobriety.utils.ScreenShareProtection
import com.katiearose.sobriety.utils.applyNightStyling
import com.katiearose.sobriety.utils.DiagnosticsLog

/**
 * Application class of Sobriety Neo (registered in AndroidManifest.xml with android:name).
 *
 * It runs the optional app lock for every screen (see [AppLock]), sets up the optional
 * milestone notifications (see [MilestoneNotifier]) and the optional
 * diagnostics log (see [DiagnosticsLog]):
 *  - it initializes the log,
 *  - records how long each screen takes to appear,
 *  - records crashes before Android shows the "app has stopped" message,
 *  - records when Android asks the app to free memory.
 * If diagnostics are turned off (the default), all of this does nothing.
 */
class SobrietyApp : Application() {

    override fun onCreate() {
        super.onCreate()
        DiagnosticsLog.init(this)
        // Milestone notifications: Android deletes the alarm when the app is force-stopped, so
        // check and set it again whenever the app process starts (only reads one setting if off).
        if (MilestoneNotifier.isEnabled(this)) MilestoneNotifier.check(this)
        // Same for the daily check-in reminder (also after a restore of a backup).
        if (CheckInReminder.isEnabled(this)) CheckInReminder.reschedule(this)
        // And for the reminders of the healthy habits (reads one small file).
        HabitReminder.reschedule(this, force = true)
        // And for automatic backups (the alarm also runs while the app process is started for it).
        if (com.katiearose.sobriety.backup.AutoBackup.isEnabled(this)) com.katiearose.sobriety.backup.AutoBackup.reschedule(this)

        // Record crashes, then let Android handle them as usual.
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                DiagnosticsLog.crash(throwable)
            } catch (ignored: Throwable) {
                // Never hide the original crash.
            }
            previous?.uncaughtException(thread, throwable)
        }

        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            // Time at which each screen was created, to measure how long it took to appear.
            private val created = HashMap<Activity, Long>()

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                created[activity] = SystemClock.elapsedRealtime()
                // Theme parts that need the final light / dark mode (see Utils.kt).
                activity.applyNightStyling()
                AppLock.onActivityCreated(activity)
            }

            /**
             * Applies edge-to-edge window insets centrally for every neo screen (API 29+ callback,
             * fine for neo minSdk 31; classic targets 34 and does not run edge-to-edge).
             *
             * With AppCompat 1.7+ and decorFitsSystemWindows=false, ActionBarOverlayLayout places
             * the window action bar below the status bar and dispatches inner insets to
             * android.R.id.content whose top already includes the visible action bar height (or
             * only the status bar height when the action bar is hidden, e.g. LockScreen).
             * Bottom takes max(navigation bars / cutout, IME) so text fields stay above the
             * keyboard. Returning CONSUMED avoids double padding on children such as
             * BottomNavigationView.
             */
            override fun onActivityPostCreated(activity: Activity, savedInstanceState: Bundle?) {
                if (!BuildConfig.NEW_UI) return
                val content = activity.findViewById<View>(android.R.id.content) ?: return
                ViewCompat.setOnApplyWindowInsetsListener(content) { view, insets ->
                    val bars = insets.getInsets(
                        WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
                    )
                    val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
                    view.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, ime.bottom))
                    WindowInsetsCompat.CONSUMED
                }
            }

            override fun onActivityResumed(activity: Activity) {
                // App lock: shows the lock screen on top when needed (see AppLock).
                AppLock.onActivityResumed(activity)
                // Hide the content while the screen is shared or recorded (Android 15+).
                ScreenShareProtection.apply(activity)
                val start = created.remove(activity) ?: return
                DiagnosticsLog.event(
                    "screen_" + activity.javaClass.simpleName.lowercase(),
                    "ms" to (SystemClock.elapsedRealtime() - start)
                )
            }

            override fun onActivityDestroyed(activity: Activity) {
                created.remove(activity)
            }

            override fun onActivityStarted(activity: Activity) {
                AppLock.onActivityStarted()
                // Mark the screen as soon as it becomes visible, not only when it gets the
                // focus (Android 15+; again in onActivityResumed for changed settings).
                ScreenShareProtection.apply(activity)
            }
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) = AppLock.onActivityStopped(activity)
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
        })
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // Only the levels that mean "memory is getting low while the app runs" are interesting.
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW && level < ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
            DiagnosticsLog.event("trim_memory", "level" to level)
    }
}
