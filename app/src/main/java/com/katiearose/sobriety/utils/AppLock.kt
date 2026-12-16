package com.katiearose.sobriety.utils

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.SystemClock
import android.util.Base64
import android.view.WindowManager
import androidx.biometric.BiometricManager
import androidx.core.content.edit
import com.katiearose.sobriety.activities.LockScreen
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * App lock with a PIN and, optionally, the fingerprint (Sobriety Neo roadmap feature).
 *
 * - The PIN is never stored. Only a salted PBKDF2 hash is kept, in its own private preferences
 *   file ("app_lock"), so it is not mixed with the normal settings.
 * - After [MAX_FREE_ATTEMPTS] wrong PINs the user has to wait, longer after every further mistake,
 *   so the PIN can not simply be tried out.
 * - The app locks when its process starts and when it was in the background for longer than the
 *   chosen time ([timeoutMillis]). [SobrietyApp][com.katiearose.sobriety.SobrietyApp] calls
 *   [onActivityStarted], [onActivityStopped] and [onActivityResumed] for every screen.
 * - While the lock is on, every screen gets FLAG_SECURE: the app is hidden in the list of recent
 *   apps (no preview picture of your entries) and screenshots are blocked.
 *
 * What it does not protect (said in the explanation, too): the home screen widget and the
 * milestone notifications, which are shown by Android outside the app, and a phone that is
 * unlocked and rooted / backed up via adb. A forgotten PIN can not be recovered; the only way back
 * is clearing the app data in Android's settings, which deletes the entries (export first).
 */
object AppLock {

    private const val PREFS = "app_lock"
    private const val KEY_HASH = "pin_hash"
    private const val KEY_SALT = "pin_salt"
    private const val KEY_ALGORITHM = "pin_algorithm"
    private const val KEY_FAILED = "failed_attempts"
    private const val KEY_BLOCKED_UNTIL = "blocked_until_wall"
    private const val KEY_BLOCKED_UNTIL_ELAPSED = "blocked_until_elapsed"
    private const val MAX_WAIT_SECONDS = 3600L

    /** Keys in the normal settings (root_preferences.xml). */
    const val PREF_ENABLED = "app_lock_enabled"
    const val PREF_BIOMETRIC = "app_lock_biometric"
    const val PREF_TIMEOUT = "app_lock_timeout"

    const val PIN_MIN = 4
    const val PIN_MAX = 8
    private const val ITERATIONS = 20_000
    private const val MAX_FREE_ATTEMPTS = 5

    /** Screens currently started (visible or about to be); 0 = the app is in the background. */
    private var startedScreens = 0

    /** When the app went to the background ([SystemClock.elapsedRealtime]), or null. */
    private var backgroundSince: Long? = null

    /** True after a successful unlock in this process. A new process always starts locked. */
    private var unlocked = false

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean =
        context.getSharedPref().getBoolean(PREF_ENABLED, false) && prefs(context).contains(KEY_HASH)

    fun isBiometricEnabled(context: Context): Boolean =
        context.getSharedPref().getBoolean(PREF_BIOMETRIC, false) && canUseBiometric(context)

    /** True if the phone has a fingerprint (or face unlock of the strong / weak class) set up. */
    fun canUseBiometric(context: Context): Boolean =
        BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
            BiometricManager.BIOMETRIC_SUCCESS

    /** How long the app may be in the background before it locks again (0 = immediately). */
    private fun timeoutMillis(context: Context): Long =
        (context.getSharedPref().getString(PREF_TIMEOUT, "0")?.toLongOrNull() ?: 0L) * 1000

    // ---- PIN ------------------------------------------------------------------------------

    /** Stores a new PIN (as a salted hash) and resets the wrong-attempt counter. */
    fun setPin(context: Context, pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val algorithm = bestAlgorithm()
        prefs(context).edit {
            putString(KEY_HASH, encode(hash(pin, salt, algorithm)))
            putString(KEY_SALT, encode(salt))
            putString(KEY_ALGORITHM, algorithm)
            putInt(KEY_FAILED, 0)
            putLong(KEY_BLOCKED_UNTIL, 0)
        }
    }

    /** Removes the PIN (when the lock is turned off). */
    fun clearPin(context: Context) = prefs(context).edit { clear() }

    /**
     * Checks a PIN. Wrong PINs count; from the [MAX_FREE_ATTEMPTS]th on, the next try is blocked
     * for 30 s, then 60 s, 120 s ... (at most 1 hour).
     *
     * @return true if the PIN is right (the app is then unlocked)
     */
    fun checkPin(context: Context, pin: String): Boolean {
        val p = prefs(context)
        val stored = p.getString(KEY_HASH, null) ?: return false
        val salt = decode(p.getString(KEY_SALT, null) ?: return false)
        val algorithm = p.getString(KEY_ALGORITHM, null) ?: return false
        // Constant-time comparison, so the timing does not tell how much of the PIN was right.
        val ok = MessageDigest.isEqual(hash(pin, salt, algorithm), decode(stored))
        if (ok) {
            p.edit { putInt(KEY_FAILED, 0); putLong(KEY_BLOCKED_UNTIL, 0); putLong(KEY_BLOCKED_UNTIL_ELAPSED, 0) }
            markUnlocked()
        } else {
            val failed = p.getInt(KEY_FAILED, 0) + 1
            val extra = failed - MAX_FREE_ATTEMPTS
            val waitSeconds = if (extra < 0) 0L else minOf(MAX_WAIT_SECONDS, 30L shl minOf(extra, 7))
            p.edit {
                putInt(KEY_FAILED, failed)
                // Wall-clock time, so the wait also survives a restart of the app, and the time
                // since boot, so setting the phone's clock forward does not skip the wait.
                putLong(KEY_BLOCKED_UNTIL, if (waitSeconds > 0) System.currentTimeMillis() + waitSeconds * 1000 else 0)
                putLong(KEY_BLOCKED_UNTIL_ELAPSED, if (waitSeconds > 0) SystemClock.elapsedRealtime() + waitSeconds * 1000 else 0)
            }
        }
        return ok
    }

    /** Seconds the user still has to wait before the next PIN try (0 = may try now). */
    fun secondsBlocked(context: Context): Long {
        val p = prefs(context)
        val wallLeft = p.getLong(KEY_BLOCKED_UNTIL, 0) - System.currentTimeMillis()
        // Time since boot can not be changed by the user. After a restart of the phone it starts
        // at 0 again; a value further away than the longest wait then means "other boot", ignore it.
        val elapsedLeft = (p.getLong(KEY_BLOCKED_UNTIL_ELAPSED, 0) - SystemClock.elapsedRealtime())
            .takeIf { it <= MAX_WAIT_SECONDS * 1000 } ?: 0
        val left = maxOf(wallLeft, elapsedLeft)
        // Rounded up: "1 s" is shown until the very last millisecond has passed.
        return if (left <= 0) 0 else (left + 999) / 1000
    }

    /** Called after a successful PIN or fingerprint. */
    fun markUnlocked() {
        unlocked = true
        backgroundSince = null
    }

    /** PBKDF2 with SHA-256 where the phone has it (Android 8+), otherwise SHA-1. */
    private fun bestAlgorithm(): String = try {
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256"); "PBKDF2WithHmacSHA256"
    } catch (e: Exception) {
        "PBKDF2WithHmacSHA1"
    }

    private fun hash(pin: String, salt: ByteArray, algorithm: String): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, 256)
        return try {
            SecretKeyFactory.getInstance(algorithm).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun encode(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun decode(text: String): ByteArray = Base64.decode(text, Base64.NO_WRAP)

    // ---- When to lock -------------------------------------------------------------------

    fun onActivityStarted() {
        startedScreens++
    }

    fun onActivityStopped(activity: Activity) {
        // Always count down: the recreated screen of a rotation counts itself up again in
        // onActivityStarted. (Skipping the count here made the counter grow with every rotation,
        // so the app never looked "in the background" again and never locked.)
        startedScreens = (startedScreens - 1).coerceAtLeast(0)
        // A rotation stops and starts the screen again; that is not "going to the background".
        if (startedScreens == 0 && !activity.isChangingConfigurations) {
            backgroundSince = SystemClock.elapsedRealtime()
        }
    }

    /** Hides the screen in "recent apps" and blocks screenshots while the lock is on. */
    fun onActivityCreated(activity: Activity) = applySecureFlag(activity)

    private fun applySecureFlag(activity: Activity) {
        if (isEnabled(activity)) {
            activity.window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    /**
     * Dialogs and bottom sheets have their own window, which does not inherit FLAG_SECURE from
     * the screen. Call this for every dialog that shows entry data, right after creating it.
     * It also applies [ScreenShareProtection] to the dialog, whether the lock is on or not.
     */
    fun secureDialog(dialog: Dialog) {
        // Screen sharing protection (Android 15+) works independently of the lock.
        ScreenShareProtection.apply(dialog)
        if (isEnabled(dialog.context)) {
            dialog.window?.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    /**
     * Shows the lock screen on top if the app is locked. Also sets or clears FLAG_SECURE every
     * time a screen comes to the front, so screens that were already open when the lock was
     * turned on (or off) follow the setting, not only newly created ones.
     */
    fun onActivityResumed(activity: Activity) {
        applySecureFlag(activity)
        if (activity is LockScreen || !isEnabled(activity)) return
        val since = backgroundSince
        if (unlocked && since != null && SystemClock.elapsedRealtime() - since >= timeoutMillis(activity)) {
            unlocked = false
        }
        backgroundSince = null
        if (!unlocked) {
            activity.startActivity(
                Intent(activity, LockScreen::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        }
    }
}
