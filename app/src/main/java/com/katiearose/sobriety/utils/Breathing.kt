package com.katiearose.sobriety.utils

import android.content.Context
import androidx.annotation.StringRes
import androidx.core.content.edit
import com.katiearose.sobriety.R
import kotlin.math.PI
import kotlin.math.cos

/*
 * The breathing exercise of Help now (Sobriety Neo): rhythms, settings and the pure timing
 * model. The drawing is in views/BreathingView.kt, the loop in HelpNowFragment.
 *
 * Choice of rhythms (research notes outside the repository, 2026-12): paced, slow breathing
 * lowers craving a little but consistently (meta-analysis of 12 studies, Addiction 2026); a
 * longer exhale calms; resonance breathing at about 6 breaths a minute has the best evidence;
 * 4-7-8 and box breathing are widely known; cyclic sighing did well in a study of daily practice.
 * Short sessions of 1 to 5 minutes fit a craving, which usually passes within minutes.
 */

/** What the user does in one phase. Each kind has its own color in [com.katiearose.sobriety.views.BreathingView]. */
enum class BreathKind(@StringRes val label: Int) {
    IN(R.string.help_breathe_in),
    /** Second, short inhale on top of the first one (cyclic sighing). */
    IN_MORE(R.string.help_breathe_in_more),
    HOLD(R.string.help_breathe_hold),
    OUT(R.string.help_breathe_out),
    /** Hold with empty lungs after breathing out (box breathing). */
    PAUSE(R.string.help_breathe_pause);

    val isInhale get() = this == IN || this == IN_MORE
}

data class BreathPhase(val kind: BreathKind, val seconds: Int)

/**
 * The rhythms offered as chips. [key] is stored in the settings and must never change. The
 * first one is the default (the rhythm of earlier versions).
 */
enum class BreathPattern(val key: String, @StringRes val title: Int, val phases: List<BreathPhase>) {
    CALM("calm", R.string.breath_pattern_calm, listOf(
        BreathPhase(BreathKind.IN, 4), BreathPhase(BreathKind.HOLD, 4), BreathPhase(BreathKind.OUT, 6))),
    COHERENT("coherent", R.string.breath_pattern_coherent, listOf(
        BreathPhase(BreathKind.IN, 5), BreathPhase(BreathKind.OUT, 5))),
    FOUR_SEVEN_EIGHT("478", R.string.breath_pattern_478, listOf(
        BreathPhase(BreathKind.IN, 4), BreathPhase(BreathKind.HOLD, 7), BreathPhase(BreathKind.OUT, 8))),
    BOX("box", R.string.breath_pattern_box, listOf(
        BreathPhase(BreathKind.IN, 4), BreathPhase(BreathKind.HOLD, 4),
        BreathPhase(BreathKind.OUT, 4), BreathPhase(BreathKind.PAUSE, 4))),
    // Timings of cyclic sighing are a guide; the second inhale is 2 s (1 s felt too short).
    SIGH("sigh", R.string.breath_pattern_sigh, listOf(
        BreathPhase(BreathKind.IN, 3), BreathPhase(BreathKind.IN_MORE, 2), BreathPhase(BreathKind.OUT, 7)));

    val cycleMs: Long get() = phases.sumOf { it.seconds } * 1000L

    companion object {
        fun fromKey(key: String?): BreathPattern = entries.firstOrNull { it.key == key } ?: CALM
    }
}

/** Shape of the exercise (Settings → Entries and views → Help now). */
enum class BreathStyle(val key: String) {
    RING("ring"), SQUARE("square");

    companion object {
        fun fromKey(key: String?): BreathStyle = entries.firstOrNull { it.key == key } ?: RING
    }
}

/** Smallest size of the shape (lungs empty) relative to its full size. */
const val BREATH_MIN_SCALE = 0.45f

/**
 * Where the exercise is at a moment: the phase, how far into it (0..1), how far into the whole
 * cycle (0..1, used by the square), the size of the shape and the whole seconds left in the phase.
 */
data class BreathState(
    val phaseIndex: Int,
    val phase: BreathPhase,
    val phaseFraction: Float,
    val cycleFraction: Float,
    val cycle: Int,
    val scale: Float,
    val secondsLeft: Int
)

/** The state of [pattern] [elapsedMs] after the start (the cycles repeat). */
fun BreathPattern.stateAt(elapsedMs: Long): BreathState {
    val cycle = (elapsedMs / cycleMs).toInt()
    var inCycle = elapsedMs % cycleMs
    val cycleFraction = inCycle.toFloat() / cycleMs
    var index = 0
    while (inCycle >= phases[index].seconds * 1000L) {
        inCycle -= phases[index].seconds * 1000L
        index++
    }
    val phase = phases[index]
    val phaseMs = phase.seconds * 1000L
    val f = inCycle.toFloat() / phaseMs
    // Gentle start and end of every movement (cosine), like real breathing.
    val eased = (0.5 - 0.5 * cos(PI * f)).toFloat()
    // The sigh's first inhale fills the lungs to about 85 %, the second one to the top.
    val sighFirst = phases.any { it.kind == BreathKind.IN_MORE }
    val scale = when (phase.kind) {
        BreathKind.IN -> {
            val top = if (sighFirst) 0.85f else 1f
            BREATH_MIN_SCALE + (top - BREATH_MIN_SCALE) * eased
        }
        BreathKind.IN_MORE -> 0.85f + 0.15f * eased
        BreathKind.HOLD -> 1f
        BreathKind.OUT -> 1f - (1f - BREATH_MIN_SCALE) * eased
        BreathKind.PAUSE -> BREATH_MIN_SCALE
    }
    val secondsLeft = ((phaseMs - inCycle + 999) / 1000).toInt()
    return BreathState(index, phase, f, cycleFraction, cycle, scale, secondsLeft)
}

/**
 * When a session of [sessionMs] ends: at the end of the cycle that is running when the time is
 * up, so the exercise always ends after breathing out (or the pause after it).
 */
fun BreathPattern.sessionEndMs(sessionMs: Long): Long = ((sessionMs + cycleMs - 1) / cycleMs) * cycleMs

/** Short description of the rhythm, e.g. "In 4 s · hold 4 s · out 6 s". */
fun Context.breathPatternDescription(pattern: BreathPattern): String =
    pattern.phases.joinToString(" · ") { phase ->
        getString(
            when (phase.kind) {
                BreathKind.IN -> R.string.breath_desc_in
                BreathKind.IN_MORE -> R.string.breath_desc_in_more
                BreathKind.HOLD -> R.string.breath_desc_hold
                BreathKind.OUT -> R.string.breath_desc_out
                BreathKind.PAUSE -> R.string.breath_desc_pause
            }, phase.seconds
        )
    }.replaceFirstChar { it.titlecase(resources.configuration.locales[0]) }

// --- Settings ------------------------------------------------------------------------------------

private const val PREF_BREATH_PATTERN = "breath_pattern"
const val PREF_BREATH_MINUTES = "breath_minutes"
const val PREF_BREATH_STYLE = "breath_style"

fun Context.breathPattern(): BreathPattern = BreathPattern.fromKey(getSharedPref().getString(PREF_BREATH_PATTERN, null))

fun Context.setBreathPattern(pattern: BreathPattern) {
    getSharedPref().edit { putString(PREF_BREATH_PATTERN, pattern.key) }
}

/** Length of one session in milliseconds (setting in minutes, 1 by default). */
fun Context.breathSessionMs(): Long =
    (getSharedPref().getString(PREF_BREATH_MINUTES, "1")?.toLongOrNull() ?: 1L).coerceIn(1L, 10L) * 60_000L

fun Context.breathStyle(): BreathStyle = BreathStyle.fromKey(getSharedPref().getString(PREF_BREATH_STYLE, null))
