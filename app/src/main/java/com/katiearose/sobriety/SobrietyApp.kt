package com.katiearose.sobriety

import android.app.Activity
import android.app.Application
import android.content.ComponentCallbacks2
import android.os.Bundle
import android.os.SystemClock
import com.katiearose.sobriety.notifications.CheckInReminder
import com.katiearose.sobriety.notifications.MilestoneNotifier
import com.katiearose.sobriety.utils.AppLock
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

            override fun onActivityResumed(activity: Activity) {
                // App lock: shows the lock screen on top when needed (see AppLock).
                AppLock.onActivityResumed(activity)
                val start = created.remove(activity) ?: return
                DiagnosticsLog.event(
                    "screen_" + activity.javaClass.simpleName.lowercase(),
                    "ms" to (SystemClock.elapsedRealtime() - start)
                )
            }

            override fun onActivityDestroyed(activity: Activity) {
                created.remove(activity)
            }

            override fun onActivityStarted(activity: Activity) = AppLock.onActivityStarted()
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
