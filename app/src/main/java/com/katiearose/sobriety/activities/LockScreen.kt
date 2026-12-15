package com.katiearose.sobriety.activities

import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import com.katiearose.sobriety.R
import com.katiearose.sobriety.databinding.ActivityLockBinding
import com.katiearose.sobriety.utils.AppLock
import com.katiearose.sobriety.utils.DiagnosticsLog
import com.katiearose.sobriety.utils.applyThemes

/**
 * The lock screen of the app lock (Sobriety Neo, see [AppLock]). It is shown on top of whatever
 * screen was opened, and closes after the right PIN or fingerprint.
 *
 * "Back" does not go around it: it sends the whole app to the background instead.
 * Nothing about the attempts goes into the diagnostics log except "unlocked" / "wrong PIN".
 */
class LockScreen : AppCompatActivity() {

    private lateinit var binding: ActivityLockBinding
    private val handler = Handler(Looper.getMainLooper())

    /** Updates the "try again in N s" message once per second while PIN entry is blocked. */
    private val countdown = object : Runnable {
        override fun run() {
            val seconds = AppLock.secondsBlocked(this@LockScreen)
            val blocked = seconds > 0
            binding.btnUnlock.isEnabled = !blocked
            binding.pinInput.isEnabled = !blocked
            binding.pinLayout.error = if (blocked) getString(R.string.lock_wait, seconds) else null
            if (blocked) handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        applyThemes()
        super.onCreate(savedInstanceState)
        binding = ActivityLockBinding.inflate(layoutInflater)
        setContentView(binding.root)
        supportActionBar?.hide()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Leave the app instead of revealing the screen below.
                moveTaskToBack(true)
            }
        })

        // Password input switches to a monospace font; keep the normal one.
        binding.pinInput.typeface = Typeface.DEFAULT
        binding.btnUnlock.setOnClickListener { tryPin() }
        binding.pinInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) { tryPin(); true } else false
        }

        if (AppLock.isBiometricEnabled(this)) {
            // Created in every onCreate (also after a rotation): the library then hands the result
            // of a prompt that is still open to this new screen instead of the destroyed one.
            biometricPrompt = createBiometricPrompt()
            binding.btnBiometric.visibility = View.VISIBLE
            binding.btnBiometric.setOnClickListener { showBiometricPrompt() }
            // Offer the fingerprint right away, but only once (not again after a rotation).
            if (savedInstanceState == null) showBiometricPrompt()
        }
    }

    override fun onResume() {
        super.onResume()
        handler.post(countdown)
    }

    override fun onPause() {
        // The countdown only runs while the screen is visible (and never keeps the screen alive).
        handler.removeCallbacks(countdown)
        super.onPause()
    }

    private fun tryPin() {
        if (AppLock.secondsBlocked(this) > 0) return
        val pin = binding.pinInput.text?.toString().orEmpty()
        if (AppLock.checkPin(this, pin)) {
            DiagnosticsLog.event("app_unlocked", "method" to "pin")
            finish()
        } else {
            DiagnosticsLog.event("app_unlock_failed")
            binding.pinInput.setText("")
            binding.pinLayout.error = getString(R.string.lock_wrong_pin)
            handler.removeCallbacks(countdown)
            handler.post(countdown)
        }
    }

    private var biometricPrompt: BiometricPrompt? = null

    private fun createBiometricPrompt() = BiometricPrompt(this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    AppLock.markUnlocked()
                    DiagnosticsLog.event("app_unlocked", "method" to "biometric")
                    finish()
                }
                // Errors and cancels: the PIN field stays available, nothing else to do.
            })

    private fun showBiometricPrompt() {
        val prompt = biometricPrompt ?: return
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(getString(R.string.lock_title))
                .setNegativeButtonText(getString(R.string.lock_use_pin))
                .setAllowedAuthenticators(androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK)
                .build()
        )
    }
}
