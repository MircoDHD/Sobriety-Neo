package com.katiearose.sobriety.utils

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.annotation.RequiresApi
import kotlin.math.roundToInt

/*
 * Gentle tactile haptics for Sobriety Neo (separate from utils/SpringMotion.kt).
 *
 * Used by the breathing exercise on the Help now screen: a soft swell while breathing in and a
 * slow fade while breathing out, with complete stillness during the hold phase. Respects the
 * user's "Vibrate during breathing" setting (on by default) and the system touch-feedback
 * preference (via VibrationAttributes.USAGE_TOUCH on API 33+).
 *
 * Devices that only support coarse on/off buzzing (no envelope support and no amplitude control)
 * stay silent rather than producing a harsh rattle.
 */

/** Preference key for the "Vibrate during breathing" switch in Settings. */
const val PREF_BREATH_VIBRATION = "breath_vibration"

/** Cap on any single breath haptic so it always finishes with a calm pause before the next phase. */
private const val MAX_BREATH_HAPTIC_MS = 4000L

/** Brief soft onset for exhale so the fade starts smoothly instead of with an abrupt click. */
private const val EXHALE_ONSET_MS = 400L

/** Subtle perceptual intensity peak (0..1) for Android 16+ BasicEnvelopeBuilder. */
private const val ENVELOPE_PEAK_INTENSITY = 0.25f

/** Smooth low/moderate sharpness bounds (0..1) so the breathing haptic feels warm, not buzzy. */
private const val ENVELOPE_LOW_SHARPNESS = 0.15f
private const val ENVELOPE_HIGH_SHARPNESS = 0.35f

/** Step length and subtle amplitude range (out of 255) for the pre-API 36 waveform ramp. */
private const val WAVEFORM_STEP_MS = 100L
private const val MIN_WAVEFORM_AMPLITUDE = 10
private const val MAX_WAVEFORM_AMPLITUDE = 56

/** True if breathing haptics are turned on in Settings (on by default). */
fun Context.isBreathVibrationEnabled(): Boolean =
    getSharedPref().getBoolean(PREF_BREATH_VIBRATION, true)

/**
 * Plays a soft breathing vibration that swells during "breathe in" ([inhale] = true) and fades
 * during "breathe out" ([inhale] = false), staying shorter than [durationMs].
 *
 * Priority order:
 * 1. API 36+ `VibrationEffect.BasicEnvelopeBuilder` when [Vibrator.areEnvelopeEffectsSupported]
 *    is true (smooth hardware-rendered intensity/sharpness curve).
 * 2. `VibrationEffect.createWaveform` amplitude ramp on devices with [Vibrator.hasAmplitudeControl].
 * 3. No-op on devices without amplitude control (avoids harsh buzzy fallback).
 *
 * Does nothing if the user disabled [PREF_BREATH_VIBRATION] in Settings.
 */
fun Context.breathVibration(inhale: Boolean, durationMs: Long) {
    if (!isBreathVibrationEnabled() || durationMs <= 0L) return
    val vibrator = systemVibrator() ?: return

    val effect = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA && vibrator.areEnvelopeEffectsSupported() ->
            buildEnvelopeBreathEffect(vibrator, inhale, durationMs)
                ?: if (vibrator.hasAmplitudeControl()) buildWaveformBreathEffect(inhale, durationMs) else null
        vibrator.hasAmplitudeControl() -> buildWaveformBreathEffect(inhale, durationMs)
        else -> null
    } ?: return

    try {
        vibrateWithTouchAttributes(vibrator, effect)
    } catch (_: Exception) {
        // Never let a vibrator service issue interrupt the Help now screen.
    }
}

/** Stops any running breathing vibration immediately. */
fun Context.cancelBreathVibration() {
    try {
        systemVibrator()?.cancel()
    } catch (_: Exception) {
        // Ignore if the vibrator service is unavailable.
    }
}

private fun Context.systemVibrator(): Vibrator? {
    val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }
    return vibrator?.takeIf { it.hasVibrator() }
}

/**
 * Plays [effect] with touch feedback attributes so Android respects the user's system
 * "Touch feedback" / haptic setting.
 */
private fun vibrateWithTouchAttributes(vibrator: Vibrator, effect: VibrationEffect) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        vibrator.vibrate(
            effect,
            VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH)
        )
    } else {
        @Suppress("DEPRECATION")
        vibrator.vibrate(
            effect,
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
    }
}

/**
 * Builds an Android 16+ [VibrationEffect.BasicEnvelopeBuilder] curve that fits inside the
 * hardware limits reported by [Vibrator.getEnvelopeEffectInfo].
 *
 * BasicEnvelopeBuilder implicitly starts at intensity 0.0 and requires the final control point
 * to end at intensity 0.0 (otherwise `build()` throws [IllegalStateException]).
 */
@RequiresApi(Build.VERSION_CODES.BAKLAVA)
private fun buildEnvelopeBreathEffect(
    vibrator: Vibrator,
    inhale: Boolean,
    durationMs: Long
): VibrationEffect? {
    val info = vibrator.envelopeEffectInfo
    val minPt = info.minControlPointDurationMillis.coerceAtLeast(1L)
    val maxPt = info.maxControlPointDurationMillis.takeIf { it > 0L } ?: Long.MAX_VALUE
    val maxTotal = info.maxDurationMillis.takeIf { it > 0L } ?: Long.MAX_VALUE
    val maxPoints = info.maxSize.takeIf { it > 0 } ?: Int.MAX_VALUE
    if (maxPoints < 2 || minPt > maxPt || maxTotal < minPt * 2L) return null

    // Stay shorter than the phase so there is a brief quiet rest before the next phase begins.
    val targetMs = minOf((durationMs * 4L) / 5L, MAX_BREATH_HAPTIC_MS, maxTotal)
    // Too short for a curve (also keeps the divisions below away from 0).
    if (targetMs < minPt * 2L) return null
    val cappedMaxPt = maxPt.coerceAtMost(targetMs)
    val pointCapacityMs = if (maxPoints.toLong() >= targetMs / cappedMaxPt + 1L) {
        targetMs
    } else {
        maxPoints.toLong() * cappedMaxPt
    }
    val totalMs = minOf(targetMs, pointCapacityMs)
    if (totalMs < minPt * 2L) return null

    val riseMs: Long
    var fallMs: Long
    if (inhale) {
        // Inhale: slow gentle swell across most of the effect, then a soft release to 0.
        riseMs = ((totalMs * 85L) / 100L).coerceIn(minPt, totalMs - minPt)
        fallMs = totalMs - riseMs
    } else {
        // Exhale: brief soft onset from 0 (avoids a click), then a long calm fade down to 0.
        riseMs = minOf((totalMs * 15L) / 100L, EXHALE_ONSET_MS).coerceIn(minPt, totalMs - minPt)
        fallMs = totalMs - riseMs
    }

    val riseCount = ((riseMs + maxPt - 1L) / maxPt).toInt().coerceAtLeast(1)
    var fallCount = ((fallMs + maxPt - 1L) / maxPt).toInt().coerceAtLeast(1)
    if (riseCount + fallCount > maxPoints) {
        fallCount = maxPoints - riseCount
        if (fallCount < 1) return null
        fallMs = minOf(fallMs, fallCount.toLong() * cappedMaxPt)
        if (fallMs < minPt) return null
    }

    val builder = VibrationEffect.BasicEnvelopeBuilder()
        .setInitialSharpness(if (inhale) ENVELOPE_LOW_SHARPNESS else ENVELOPE_HIGH_SHARPNESS)

    // Rising portion: 0 -> ENVELOPE_PEAK_INTENSITY
    val riseStartSharpness = if (inhale) ENVELOPE_LOW_SHARPNESS else ENVELOPE_HIGH_SHARPNESS
    val riseBase = riseMs / riseCount
    val riseRem = (riseMs % riseCount).toInt()
    for (i in 1..riseCount) {
        val stepDur = riseBase + if (i <= riseRem) 1L else 0L
        if (stepDur !in minPt..maxPt) return null
        val t = i.toFloat() / riseCount.toFloat()
        val intensity = ENVELOPE_PEAK_INTENSITY * t
        val sharpness = riseStartSharpness + (ENVELOPE_HIGH_SHARPNESS - riseStartSharpness) * t
        builder.addControlPoint(intensity, sharpness, stepDur)
    }

    // Falling portion: ENVELOPE_PEAK_INTENSITY -> 0 (final point is explicitly 0f)
    val fallBase = fallMs / fallCount
    val fallRem = (fallMs % fallCount).toInt()
    for (i in 1..fallCount) {
        val stepDur = fallBase + if (i <= fallRem) 1L else 0L
        if (stepDur !in minPt..maxPt) return null
        val t = i.toFloat() / fallCount.toFloat()
        val intensity = if (i == fallCount) 0f else ENVELOPE_PEAK_INTENSITY * (1f - t)
        val sharpness = ENVELOPE_HIGH_SHARPNESS + (ENVELOPE_LOW_SHARPNESS - ENVELOPE_HIGH_SHARPNESS) * t
        builder.addControlPoint(intensity, sharpness, stepDur)
    }

    return try {
        builder.build()
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: IllegalStateException) {
        null
    }
}

/**
 * Builds a subtle amplitude-ramped waveform for devices with [Vibrator.hasAmplitudeControl]
 * (API 26+). Amplitudes stay low (at most [MAX_WAVEFORM_AMPLITUDE] out of 255) and always
 * return cleanly to 0 at the end.
 */
private fun buildWaveformBreathEffect(inhale: Boolean, durationMs: Long): VibrationEffect? {
    val totalMs = minOf((durationMs * 4L) / 5L, MAX_BREATH_HAPTIC_MS)
    if (totalMs < WAVEFORM_STEP_MS * 4L) return null

    val steps = (totalMs / WAVEFORM_STEP_MS).toInt().coerceIn(4, 40)
    val stepMs = totalMs / steps
    val timings = LongArray(steps) { stepMs }
    val amplitudes = IntArray(steps)

    val peakIndex = if (inhale) {
        // Swell across ~85% of the waveform, then soften gently to 0.
        ((steps - 1) * 0.85f).roundToInt().coerceIn(1, steps - 2)
    } else {
        // Brief soft onset, then fade slowly across ~90% of the waveform.
        ((steps - 1) * 0.10f).roundToInt().coerceIn(1, steps - 2)
    }

    for (i in 0..peakIndex) {
        val t = (i + 1).toFloat() / (peakIndex + 1).toFloat()
        amplitudes[i] = lerpAmplitude(MIN_WAVEFORM_AMPLITUDE, MAX_WAVEFORM_AMPLITUDE, t)
    }
    val tailSteps = steps - 1 - peakIndex
    for (i in (peakIndex + 1) until steps) {
        amplitudes[i] = if (i == steps - 1) {
            0
        } else {
            val t = (i - peakIndex).toFloat() / tailSteps.toFloat()
            lerpAmplitude(MAX_WAVEFORM_AMPLITUDE, MIN_WAVEFORM_AMPLITUDE, t)
        }
    }

    return VibrationEffect.createWaveform(timings, amplitudes, -1)
}

private fun lerpAmplitude(from: Int, to: Int, fraction: Float): Int =
    (from + (to - from) * fraction).roundToInt().coerceIn(0, 255)
