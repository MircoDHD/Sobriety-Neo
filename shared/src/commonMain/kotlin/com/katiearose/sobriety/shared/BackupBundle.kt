package com.katiearose.sobriety.shared

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/**
 * One backup file for everything the app stores in separate files.
 *
 * Inside the app each module has its own file (entries: `Sobriety.cache`, healthy habits:
 * `Habits.json`). A backup or export stays **one** file with a section per module:
 *
 * ```
 * {"sobrietyNeoBackup": 1, "entries": [ ... ], "habits": { ... }}
 * ```
 *
 * Without habits the file is exactly what it always was, the plain list of entries `[ ... ]`.
 * So all older backups can be read, and as long as no habits are used, older versions and the
 * original app can read new ones.
 *
 * A new module adds its own section; a reader ignores sections it does not know. The sections are
 * put together as text, so the content of `Sobriety.cache` goes into the backup unchanged.
 */
object BackupBundle {

    private const val KEY_VERSION = "sobrietyNeoBackup"
    private const val KEY_ENTRIES = "entries"
    private const val KEY_HABITS = "habits"
    private const val VERSION = 1

    /** The sections of a backup as JSON text; [habits] is null if the file has none. */
    class Sections(val entries: String, val habits: String?)

    /**
     * Puts the sections together. Both must be valid JSON.
     *
     * @param habits the content of the habits file, or null if there are no habits
     */
    fun join(entries: String, habits: String?): String =
        if (habits == null) entries
        else """{"$KEY_VERSION":$VERSION,"$KEY_ENTRIES":$entries,"$KEY_HABITS":$habits}"""

    /**
     * Takes a backup of any version apart.
     *
     * @throws IllegalArgumentException if [text] is not a (decrypted) backup of this app
     *   (kotlinx' SerializationException for invalid JSON is one, too)
     */
    fun split(text: String): Sections = when (val root = Json.parseToJsonElement(text)) {
        is JsonArray -> Sections(text, null)
        is JsonObject -> {
            require(KEY_VERSION in root) { "Not a backup" }
            val entries = requireNotNull(root[KEY_ENTRIES] as? JsonArray) { "No entries" }
            Sections(entries.toString(), (root[KEY_HABITS] as? JsonObject)?.toString())
        }
        else -> throw IllegalArgumentException("Not a backup")
    }
}
