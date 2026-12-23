package com.katiearose.sobriety.shared

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.AtomicFile
import android.widget.Toast
import java.io.File
import java.io.FileNotFoundException

/**
 * Reads and writes the healthy habits, in their own file next to the main one.
 *
 * Works like [CacheHandler] (atomic writing, a damaged file is kept aside and never crashes the
 * app), but the two are independent: a problem with one file never touches the other.
 *
 * Reading while another thread writes can lose the write (a property of [AtomicFile] on older
 * Android versions). In the app only `HabitStore` uses this class; it lets one thread in at a time.
 */
class HabitFile(private val context: Context) {

    companion object {
        /** File name inside `Context.filesDir`. Do not change it, users have this file. */
        const val FILE_NAME = "Habits.json"

        /** A damaged file is copied here, so that new data never overwrites the only copy. */
        private const val CORRUPT_FILE_NAME = "Habits.json.corrupt"

        /** Turns the habits section of a file or backup into data and repairs invalid values. */
        fun parse(json: String): HabitData = HabitJson.decodeFromString<HabitData>(json).normalized()

        /** The JSON text of [data], for the file and for backups. */
        fun toJson(data: HabitData): String = HabitJson.encodeToString(data)
    }

    private val file get() = File(context.filesDir, FILE_NAME)

    /** The saved habits; empty data if there are none yet or the file is damaged. */
    fun load(): HabitData = try {
        read() ?: HabitData()
    } catch (e: Exception) {
        try {
            file.copyTo(File(context.filesDir, CORRUPT_FILE_NAME), overwrite = true)
        } catch (_: Exception) {
            // Nothing more we can do. The important thing is that the app still starts.
        }
        // Posted, because a toast can only be shown from the main thread.
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(context, R.string.cache_corrupt, Toast.LENGTH_LONG).show()
        }
        HabitData()
    }

    /** The saved habits, or null if there is no file. Throws if the file is damaged. */
    private fun read(): HabitData? = try {
        // openRead() also brings back the previous version if the app was killed while writing.
        parse(AtomicFile(file).openRead().bufferedReader(Charsets.UTF_8).use { it.readText() })
    } catch (_: FileNotFoundException) {
        null
    }

    /** Saves everything; the old version stays until the new one is completely written. */
    fun write(data: HabitData) {
        val atomicFile = AtomicFile(file)
        val out = atomicFile.startWrite()
        try {
            out.write(toJson(data).toByteArray(Charsets.UTF_8))
            atomicFile.finishWrite(out)
        } catch (t: Throwable) {
            atomicFile.failWrite(out)
            throw t
        }
    }
}
