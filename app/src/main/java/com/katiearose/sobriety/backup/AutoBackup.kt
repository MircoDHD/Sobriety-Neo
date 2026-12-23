package com.katiearose.sobriety.backup

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.BatteryManager
import android.os.PowerManager
import android.provider.DocumentsContract
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import androidx.annotation.StringRes
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import com.katiearose.sobriety.BuildConfig
import com.katiearose.sobriety.R
import com.katiearose.sobriety.notifications.BackupNotification
import com.katiearose.sobriety.shared.AutoBackupSchedule
import com.katiearose.sobriety.shared.BackupBundle
import com.katiearose.sobriety.shared.BackupCrypto
import com.katiearose.sobriety.shared.CacheHandler
import com.katiearose.sobriety.shared.HabitFile
import com.katiearose.sobriety.utils.DiagnosticsLog
import com.katiearose.sobriety.utils.HabitStore
import kotlinx.datetime.TimeZone
import java.io.File
import java.security.KeyStore
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Automatic local backups (both variants, off by default; Settings → Data).
 *
 * **What:** the app's data (entries and healthy habits, one file) is copied into a folder the
 * user picked (for example on the
 * phone's storage or an SD card), as a normal export file, by default protected with a password
 * ([BackupCrypto]). Only the newest [keepCount] backups of this app are kept in the folder.
 *
 * **When:** once every [frequencyDays] days. While a backup is due, an alarm checks every
 * [checkIntervalMinutes] minutes whether the chosen conditions are met: only at night (between
 * two times, default 23:00 to 06:00), only while charging, only with the screen off (all three
 * on by default). The timing is calculated in [AutoBackupSchedule]. The alarm is inexact and
 * allowed while the phone is idle, so it needs no extra permission and costs almost no battery.
 *
 * **The password** is asked once when the backups are set up. The app keeps only the key derived
 * from it (PBKDF2, as in a manual export), and that key is itself encrypted with a key of the
 * Android Keystore, which never leaves the phone's secure hardware (where available). So backups
 * run at night without asking, and the files can be imported anywhere with the password. The key
 * is never part of an Android backup (see the backup rules in res/xml).
 *
 * Status (last success, last problem) is shown in the settings; notifications are optional
 * ([BackupNotification]).
 */
object AutoBackup {

    // Settings (default preferences, visible in Settings → Data)
    const val PREF_ENABLED = "auto_backup"
    const val PREF_FOLDER = "auto_backup_folder"
    const val PREF_PASSWORD = "auto_backup_password"
    const val PREF_FREQUENCY = "auto_backup_frequency"
    const val PREF_NIGHT_ONLY = "auto_backup_night_only"
    const val PREF_NIGHT_FROM = "auto_backup_night_from"
    const val PREF_NIGHT_TO = "auto_backup_night_to"
    const val PREF_CHARGING = "auto_backup_charging"
    const val PREF_SCREEN_OFF = "auto_backup_screen_off"
    const val PREF_CHECK_INTERVAL = "auto_backup_check_interval"
    const val PREF_KEEP = "auto_backup_keep"
    const val PREF_NOW = "auto_backup_now"

    const val DEFAULT_NIGHT_FROM = 23 * 60
    const val DEFAULT_NIGHT_TO = 6 * 60

    /** Own preference files; both are excluded from Android backups (device-bound content). */
    const val STATE_FILE = "auto_backup_state"
    const val SECRET_FILE = "auto_backup_secret"

    private const val STATE_FOLDER_URI = "folder_uri"
    private const val STATE_LAST_SUCCESS = "last_success"
    private const val STATE_LAST_ATTEMPT = "last_attempt"
    private const val STATE_LAST_RESULT = "last_result"
    private const val STATE_ENCRYPTED = "encrypted"

    /** From when on a missed backup is looked for, see [AutoBackupSchedule.missedAt]. */
    private const val STATE_WATCH_SINCE = "watch_since"

    private const val SECRET_WRAPPED_KEY = "wrapped_key"
    private const val SECRET_WRAP_IV = "wrap_iv"
    private const val SECRET_SALT = "salt"
    private const val SECRET_ITERATIONS = "iterations"
    private const val KEYSTORE_ALIAS = "sobriety_auto_backup"

    private const val REQUEST_ALARM = 4310
    private const val REQUEST_MISSED = 4311

    /** Outcome of a backup attempt, stored for the settings screen. */
    enum class Result { OK, NO_DATA, NO_FOLDER, KEY_LOST, WRITE_FAILED }

    // --- Settings --------------------------------------------------------------------------

    private fun prefs(context: Context) = PreferenceManager.getDefaultSharedPreferences(context)
    private fun state(context: Context) = context.getSharedPreferences(STATE_FILE, Context.MODE_PRIVATE)
    private fun secret(context: Context) = context.getSharedPreferences(SECRET_FILE, Context.MODE_PRIVATE)

    fun isEnabled(context: Context) = prefs(context).getBoolean(PREF_ENABLED, false)
    fun frequencyDays(context: Context) = prefs(context).getString(PREF_FREQUENCY, "1")?.toIntOrNull() ?: 1
    fun nightOnly(context: Context) = prefs(context).getBoolean(PREF_NIGHT_ONLY, true)
    fun nightFrom(context: Context) = prefs(context).getInt(PREF_NIGHT_FROM, DEFAULT_NIGHT_FROM)
    fun nightTo(context: Context) = prefs(context).getInt(PREF_NIGHT_TO, DEFAULT_NIGHT_TO)
    fun onlyCharging(context: Context) = prefs(context).getBoolean(PREF_CHARGING, true)
    fun onlyScreenOff(context: Context) = prefs(context).getBoolean(PREF_SCREEN_OFF, true)
    fun checkIntervalMinutes(context: Context) =
        (prefs(context).getString(PREF_CHECK_INTERVAL, "30")?.toIntOrNull() ?: 30).coerceAtLeast(15)
    fun keepCount(context: Context) = (prefs(context).getString(PREF_KEEP, "10")?.toIntOrNull() ?: 10).coerceAtLeast(1)

    fun folder(context: Context): Uri? = state(context).getString(STATE_FOLDER_URI, null)?.let(Uri::parse)

    /** Remembers the folder picked with the system's folder picker (and keeps the access). */
    fun setFolder(context: Context, tree: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        // Give back the access to an earlier folder, so the app does not collect permissions.
        folder(context)?.takeIf { it != tree }?.let {
            try { context.contentResolver.releasePersistableUriPermission(it, flags) } catch (_: Exception) { }
        }
        context.contentResolver.takePersistableUriPermission(tree, flags)
        state(context).edit { putString(STATE_FOLDER_URI, tree.toString()) }
    }

    /** True while the app still has write access to the chosen folder. */
    fun hasFolderAccess(context: Context): Boolean {
        val tree = folder(context) ?: return false
        return context.contentResolver.persistedUriPermissions.any { it.uri == tree && it.isWritePermission }
    }

    /** True if the backups are protected with a password. */
    fun isEncrypted(context: Context) = state(context).getBoolean(STATE_ENCRYPTED, true)

    /**
     * Stores the key for password-protected backups (or, with null, switches to backups without
     * password). [key] comes from [BackupCrypto.deriveNewKey] and is wiped here.
     */
    fun setKey(context: Context, key: BackupCrypto.DerivedKey?) {
        if (key == null) {
            secret(context).edit { clear() }
            state(context).edit { putBoolean(STATE_ENCRYPTED, false) }
            return
        }
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, keystoreKey())
            val wrapped = cipher.doFinal(key.key)
            val b64 = Base64.getEncoder()
            secret(context).edit {
                putString(SECRET_WRAPPED_KEY, b64.encodeToString(wrapped))
                putString(SECRET_WRAP_IV, b64.encodeToString(cipher.iv))
                putString(SECRET_SALT, b64.encodeToString(key.salt))
                putInt(SECRET_ITERATIONS, key.iterations)
            }
            state(context).edit { putBoolean(STATE_ENCRYPTED, true) }
        } finally {
            key.key.fill(0)
        }
    }

    /** True if a password-protected backup has its key (false after a restore or Keystore loss). */
    fun hasKey(context: Context) = secret(context).contains(SECRET_WRAPPED_KEY)

    fun lastSuccess(context: Context) = state(context).getLong(STATE_LAST_SUCCESS, 0L)
    fun lastAttempt(context: Context) = state(context).getLong(STATE_LAST_ATTEMPT, 0L)
    fun lastResult(context: Context): Result? =
        state(context).getString(STATE_LAST_RESULT, null)?.let { runCatching { Result.valueOf(it) }.getOrNull() }

    /** What went wrong at the last attempt, or null if it worked or there was none since a success. */
    @StringRes
    fun lastProblem(context: Context): Int? = if (lastAttempt(context) <= lastSuccess(context)) null else
        when (lastResult(context)) {
            Result.NO_FOLDER -> R.string.auto_backup_problem_folder
            Result.KEY_LOST -> R.string.auto_backup_problem_key
            Result.WRITE_FAILED -> R.string.auto_backup_problem_write
            else -> null
        }

    // --- Scheduling ------------------------------------------------------------------------

    /**
     * Sets the alarm for the next check (or cancels it when the backups are off). Call after
     * every change of the settings, after a reboot and when the clock or time zone changed.
     *
     * @param earliest not before this moment (now, or now plus the check interval)
     */
    fun reschedule(context: Context, earliest: Long = System.currentTimeMillis()) {
        try {
            val alarms = context.getSystemService(AlarmManager::class.java) ?: return
            alarms.cancel(alarmIntent(context))
            if (!isEnabled(context)) return
            val next = AutoBackupSchedule.nextCheck(
                earliest, lastSuccess(context), frequencyDays(context),
                nightOnly(context), nightFrom(context), nightTo(context), TimeZone.currentSystemDefault()
            )
            // Inexact but allowed in Doze: no exact-alarm permission, at most a few minutes late.
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, alarmIntent(context))
        } catch (e: Exception) {
            DiagnosticsLog.event("auto_backup_schedule_failed", "type" to e.javaClass)
        }
        checkMissed(context)
    }

    /** The user changed a setting: a missed backup is only counted from now on. */
    fun onSettingsChanged(context: Context) {
        state(context).edit { putLong(STATE_WATCH_SINCE, System.currentTimeMillis()) }
        reschedule(context)
    }

    /**
     * Notifies if the time for the backup is over and there is none, and sets the alarm for the
     * next time to look. That alarm does not wake the phone: the message can wait until it is used.
     */
    fun checkMissed(context: Context) {
        try {
            val alarms = context.getSystemService(AlarmManager::class.java) ?: return
            val intent = alarmIntent(context, REQUEST_MISSED, AutoBackupReceiver.ACTION_MISSED)
            alarms.cancel(intent)
            if (!isEnabled(context) || !BackupNotification.wantsMissed(context)) return
            val now = System.currentTimeMillis()
            fun missedAt(since: Long) = AutoBackupSchedule.missedAt(
                since, lastSuccess(context), frequencyDays(context),
                nightOnly(context), nightFrom(context), nightTo(context), TimeZone.currentSystemDefault()
            )
            val since = state(context).getLong(STATE_WATCH_SINCE, 0L)
            // Not known yet, or the clock was set back: start watching now.
            val start = if (since in 1..now) since else now
            var next = missedAt(start)
            if (next <= now) {
                BackupNotification.onMissed(context)
                // Not reported again before the next night is over, too.
                next = missedAt(now)
                state(context).edit { putLong(STATE_WATCH_SINCE, now) }
            } else if (start != since) state(context).edit { putLong(STATE_WATCH_SINCE, start) }
            alarms.set(AlarmManager.RTC, next, intent)
        } catch (e: Exception) {
            DiagnosticsLog.event("auto_backup_schedule_failed", "type" to e.javaClass)
        }
    }

    private fun alarmIntent(context: Context, request: Int = REQUEST_ALARM, action: String? = null) = PendingIntent.getBroadcast(
        context, request, Intent(context, AutoBackupReceiver::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    /** Called by the alarm (in the background): backs up if due and allowed, then reschedules. */
    fun onAlarm(context: Context) {
        if (!isEnabled(context)) return
        val now = System.currentTimeMillis()
        val zone = TimeZone.currentSystemDefault()
        val due = now >= AutoBackupSchedule.dueAt(lastSuccess(context), frequencyDays(context))
        val inWindow = !nightOnly(context) || AutoBackupSchedule.inWindow(now, nightFrom(context), nightTo(context), zone)
        if (due && inWindow && conditionsMet(context)) {
            if (run(context) == Result.OK) BackupNotification.onDone(context)
        }
        // Not done (conditions not met or the backup failed): look again after the interval.
        // Done: reschedule() waits until the next one is due.
        reschedule(context, now + checkIntervalMinutes(context) * 60_000L)
    }

    /** Charging and screen-off conditions, as far as they are switched on. */
    private fun conditionsMet(context: Context): Boolean {
        if (onlyCharging(context)) {
            val battery = context.getSystemService(BatteryManager::class.java)
            if (battery?.isCharging != true) return false
        }
        if (onlyScreenOff(context)) {
            val power = context.getSystemService(PowerManager::class.java)
            if (power?.isInteractive != false) return false
        }
        return true
    }

    // --- The backup itself -----------------------------------------------------------------

    /**
     * Makes one backup now, without checking any condition ("Back up now", or from [onAlarm]).
     * Runs on the calling thread; reads, encrypts and writes a small file.
     */
    fun run(context: Context): Result {
        val result = try {
            backUp(context)
        } catch (e: Exception) {
            DiagnosticsLog.event("auto_backup_error", "type" to e.javaClass)
            Result.WRITE_FAILED
        }
        val now = System.currentTimeMillis()
        state(context).edit {
            putLong(STATE_LAST_ATTEMPT, now)
            putString(STATE_LAST_RESULT, result.name)
            if (result == Result.OK || result == Result.NO_DATA) putLong(STATE_LAST_SUCCESS, now)
        }
        // Also after "Back up now": a message that there is no backup is out of date.
        if (result == Result.OK) BackupNotification.cancel(context)
        DiagnosticsLog.event("auto_backup", "result" to result)
        return result
    }

    private fun backUp(context: Context): Result {
        val tree = folder(context)
        if (tree == null || !hasFolderAccess(context)) return Result.NO_FOLDER
        val plain = backupContent(context) ?: return Result.NO_DATA
        val content = if (isEncrypted(context)) {
            val key = storedKey(context) ?: return Result.KEY_LOST
            try {
                BackupCrypto.encrypt(plain, key)
            } finally {
                key.key.fill(0)
                plain.fill(0)
            }
        } else {
            String(plain, Charsets.UTF_8)
        }

        val resolver = context.contentResolver
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val name = filePrefix() + SimpleDateFormat("yyyy-MM-dd-HHmmss", Locale.ROOT).format(Date()) + ".json"
        val doc = DocumentsContract.createDocument(resolver, parent, "application/json", name)
            ?: return Result.WRITE_FAILED
        val stream = resolver.openOutputStream(doc, "wt") ?: return Result.WRITE_FAILED
        stream.bufferedWriter(Charsets.UTF_8).use { it.write(content) }
        deleteOldBackups(context, tree)
        return Result.OK
    }

    /**
     * Everything the app stores as one JSON text (see [BackupBundle]), or null if there is nothing.
     * The files are written with AtomicFile, so this reads a complete version of each.
     */
    private fun backupContent(context: Context): ByteArray? {
        val file = File(context.filesDir, CacheHandler.CACHE_FILE_NAME)
        val entries = if (file.exists()) AtomicFile(file).readFully() else null
        // From the app's data instead of the file, so that a damaged habits file can never make
        // the whole backup unreadable: the store is empty then, and the entries are backed up.
        val habits = HabitStore.load(context)
        if (habits.isEmpty) return entries
        val entriesText = entries?.let { String(it, Charsets.UTF_8) } ?: "[]"
        entries?.fill(0)
        return BackupBundle.join(entriesText, HabitFile.toJson(habits)).toByteArray(Charsets.UTF_8)
    }

    /**
     * Keeps only the newest [keepCount] backups of this app in the folder. Only files with this
     * app's own name pattern are touched; the time in the name sorts them.
     */
    private fun deleteOldBackups(context: Context, tree: Uri) {
        val resolver = context.contentResolver
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val ours = mutableListOf<Pair<String, String>>() // name to document id
        resolver.query(
            children,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getString(0) ?: continue
                val name = cursor.getString(1) ?: continue
                if (name.startsWith(filePrefix()) && name.endsWith(".json")) ours += name to id
            }
        }
        ours.sortedByDescending { it.first }.drop(keepCount(context)).forEach { (_, id) ->
            try {
                DocumentsContract.deleteDocument(resolver, DocumentsContract.buildDocumentUriUsingTree(tree, id))
            } catch (_: Exception) {
                // A file that can not be deleted stays; the next backup tries again.
            }
        }
    }

    /** Different names per variant, so both apps can share a folder without deleting each other's files. */
    private fun filePrefix() = if (BuildConfig.NEW_UI) "sobriety-neo-backup-" else "sobriety-neo-classic-backup-"

    private fun storedKey(context: Context): BackupCrypto.DerivedKey? {
        val s = secret(context)
        val b64 = Base64.getDecoder()
        return try {
            val wrapped = b64.decode(s.getString(SECRET_WRAPPED_KEY, null) ?: return null)
            val iv = b64.decode(s.getString(SECRET_WRAP_IV, null) ?: return null)
            val salt = b64.decode(s.getString(SECRET_SALT, null) ?: return null)
            val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val wrapKey = keyStore.getKey(KEYSTORE_ALIAS, null) as? SecretKey ?: return null
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, wrapKey, GCMParameterSpec(128, iv))
            BackupCrypto.DerivedKey(cipher.doFinal(wrapped), salt, s.getInt(SECRET_ITERATIONS, BackupCrypto.DEFAULT_ITERATIONS))
        } catch (e: Exception) {
            null
        }
    }

    /**
     * The Keystore key that protects the stored backup key. It must work with the screen locked
     * (backups run at night), so it does not require user authentication.
     */
    private fun keystoreKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(KEYSTORE_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(KEYSTORE_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }
}

/** Receives the backup alarm; the work runs on a background thread (goAsync). */
class AutoBackupReceiver : BroadcastReceiver() {

    companion object {
        /** The time for the backup is over; without an action it is the time to look at the conditions. */
        const val ACTION_MISSED = "com.katiearose.sobriety.AUTO_BACKUP_MISSED"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val pending = goAsync()
        val app = context.applicationContext
        Thread {
            try {
                if (intent?.action == ACTION_MISSED) AutoBackup.checkMissed(app) else AutoBackup.onAlarm(app)
            } finally {
                pending.finish()
            }
        }.apply { name = "auto-backup" }.start()
    }
}
