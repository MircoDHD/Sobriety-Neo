package com.katiearose.sobriety.utils

import android.content.Context
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import com.katiearose.sobriety.BuildConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.concurrent.thread

/**
 * Optional, anonymous diagnostics log of Sobriety Neo.
 *
 * ## Privacy rules (please keep them when adding new events)
 *  - **Off by default.** Nothing is written unless the user turns on
 *    Settings → Diagnostics → "Collect diagnostic logs" ([PREF_ENABLED]).
 *  - **Stays on the device.** The log is a text file in the app's private storage. It only leaves
 *    the phone when the user exports it (Settings → Diagnostics → Export) and sends it to someone.
 *  - **Anonymous.** Only event names, numbers and true/false values are stored. Never store names
 *    of addictions, notes, amounts of money, savings names, dates of relapses, device model or any
 *    other free text. For this reason [event] only accepts numbers, booleans and names that are
 *    written in the code (enum constants, classes), never strings, and crashes are stored
 *    without the exception message (messages can contain user input).
 *  - **Nothing about relapses.** Every line has a time stamp, so even a bare "a relapse was logged"
 *    or "the history was edited" would tell when it happened. Older versions recorded both; those
 *    lines are removed ([removeRelapseEvents]).
 *  - **Small.** The file is limited to [MAX_BYTES]; when it is full the older half is dropped.
 *
 * ## What is recorded
 *  - `app_start`: time from creating the main screen until it is visible, number of trackers
 *  - `data_load` / `data_save`: duration in ms and number of trackers
 *  - `screen_<name>`: a screen was opened, and how long it took to appear (ms)
 *  - `ticks`: per visit of the main screen, how many counter updates ran and how many were slow
 *  - `habits_load` / `habits_save`: duration in ms and number of healthy habits
 *  - `habit_marked`: a mark was changed, and where (app, widget or notification); not which habit
 *  - `habit_reminded`, `check_in_reminded`: a reminder was shown, and how many seconds after its
 *    planned time (negative: Android delivered it too early)
 *  - `auto_backup`: the result of an automatic backup
 *  - `trim_memory`: Android asked the app to free memory (level number)
 *  - `crash`: exception type and the stack trace lines (no message)
 *
 * The header of an exported file contains the app version, Android version (API level), and
 * screen size class.
 */
object DiagnosticsLog {

    const val PREF_ENABLED = "diagnostics_enabled"
    private const val TAG = "SobrietyDiagnostics"
    private const val FILE_NAME = "diagnostics.log"
    private const val MAX_BYTES = 256 * 1024

    /** Set once the log of an older version was cleaned by [removeRelapseEvents]. */
    private const val PREF_RELAPSES_REMOVED = "diagnostics_relapses_removed"

    /** Events of older versions (up to v12.2.0) that told when a relapse was logged or changed. */
    private val RELAPSE_EVENTS = setOf("relapse_logged", "history_edited")

    private var appContext: Context? = null
    private val timeFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }

    /** Called once from [com.katiearose.sobriety.SobrietyApp.onCreate]. */
    fun init(context: Context) {
        appContext = context.applicationContext
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        if (!prefs.getBoolean(PREF_RELAPSES_REMOVED, false)) thread {
            if (removeRelapseEvents(context)) prefs.edit { putBoolean(PREF_RELAPSES_REMOVED, true) }
        }
    }

    /**
     * Deletes the lines about relapses that older versions wrote ([RELAPSE_EVENTS]), also when
     * diagnostics are turned off by now. Everything else stays.
     *
     * @return true if the log is clean now
     */
    @Synchronized
    private fun removeRelapseEvents(context: Context): Boolean = try {
        val f = file(context)
        if (f.exists()) {
            val lines = f.readLines()
            // "2026-12-20T18:00:00Z event=name key=value": the name is the second word.
            val kept = lines.filterNot { it.split(' ').getOrNull(1)?.removePrefix("event=") in RELAPSE_EVENTS }
            if (kept.size < lines.size) f.writeText(kept.joinToString("") { it + "\n" })
        }
        true
    } catch (e: Exception) {
        Log.w(TAG, "Could not clean the log", e)
        false
    }

    private fun file(context: Context) = File(context.filesDir, FILE_NAME)

    /** True if the user has turned diagnostics on. */
    fun isEnabled(context: Context? = appContext): Boolean =
        context != null && PreferenceManager.getDefaultSharedPreferences(context)
            .getBoolean(PREF_ENABLED, false)

    /**
     * Records an event, if diagnostics are enabled.
     *
     * @param name a fixed event name written in the code (never user input)
     * @param fields key/value pairs; values must be numbers, booleans, enum constants or classes
     *   (the type of an error). Anything else is dropped, strings in particular: they could
     *   contain something the user typed.
     */
    fun event(name: String, vararg fields: Pair<String, Any>) {
        val context = appContext ?: return
        if (!isEnabled(context)) return
        val line = buildString {
            append(timeFormat.format(Date())).append(" event=").append(name)
            for ((key, value) in fields) {
                val text = when (value) {
                    is Number, is Boolean -> value.toString()
                    is Enum<*> -> value.name
                    is Class<*> -> value.simpleName
                    else -> continue
                }
                append(' ').append(key).append('=').append(text)
            }
        }
        append(context, line)
    }

    /** Overload kept for call sites that already have a context at hand. */
    @Suppress("UNUSED_PARAMETER")
    fun event(context: Context, name: String, vararg fields: Pair<String, Any>) = event(name, *fields)

    /** Records a crash: the exception types and stack trace lines, without messages. */
    fun crash(throwable: Throwable) {
        val context = appContext ?: return
        if (!isEnabled(context)) return
        val text = buildString {
            append(timeFormat.format(Date())).append(" event=crash\n")
            var t: Throwable? = throwable
            var depth = 0
            while (t != null && depth < 5) {
                append(if (depth == 0) "  type=" else "  caused_by=").append(t.javaClass.name).append('\n')
                for (frame in t.stackTrace.take(25)) append("    at ").append(frame.toString()).append('\n')
                t = t.cause
                depth++
            }
        }
        append(context, text.trimEnd())
    }

    @Synchronized
    private fun append(context: Context, text: String) {
        try {
            val f = file(context)
            if (f.exists() && f.length() > MAX_BYTES) {
                // Keep the newer half of the file.
                val content = f.readText()
                f.writeText(content.substring(content.length / 2).substringAfter('\n'))
            }
            f.appendText(text + "\n")
        } catch (e: Exception) {
            // Diagnostics must never break the app.
            Log.w(TAG, "Could not write diagnostics", e)
        }
    }

    /** Size of the log file in bytes (0 if there is none). */
    fun sizeBytes(context: Context): Long = file(context).let { if (it.exists()) it.length() else 0L }

    /** Deletes all recorded diagnostics. */
    @Synchronized
    fun clear(context: Context) {
        file(context).delete()
    }

    /** Header for an exported file: versions and screen size class only. */
    private fun header(context: Context): String {
        val config = context.resources.configuration
        return buildString {
            append("# Sobriety Neo diagnostics log\n")
            append("# app_version=").append(BuildConfig.VERSION_NAME)
                .append(" version_code=").append(BuildConfig.VERSION_CODE).append('\n')
            append("# android_api=").append(Build.VERSION.SDK_INT).append('\n')
            append("# screen_width_dp=").append(config.screenWidthDp)
                .append(" screen_height_dp=").append(config.screenHeightDp).append('\n')
            append("# exported=").append(timeFormat.format(Date())).append('\n')
        }
    }

    /**
     * Writes the header and the log to [uri] (chosen by the user in the system file picker).
     *
     * @return true on success
     */
    @Synchronized
    fun export(context: Context, uri: Uri): Boolean = try {
        // Normally done long ago; makes sure that nothing about relapses ever leaves the phone.
        check(removeRelapseEvents(context))
        val f = file(context)
        val body = if (f.exists()) f.readText() else ""
        context.contentResolver.openOutputStream(uri, "wt")?.bufferedWriter()?.use {
            it.write(header(context))
            it.write(body)
        } != null
    } catch (e: Exception) {
        Log.w(TAG, "Export failed", e)
        false
    }
}
