package com.katiearose.sobriety.fragments

import android.animation.Animator
import android.content.Intent
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.StyleSpan
import android.os.Bundle
import android.os.CountDownTimer
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.google.android.material.card.MaterialCardView
import com.katiearose.sobriety.activities.Cravings
import com.katiearose.sobriety.activities.Main
import com.katiearose.sobriety.R
import com.katiearose.sobriety.databinding.ActivityHelpNowBinding
import com.katiearose.sobriety.notifications.WaitTimerNotification
import com.katiearose.sobriety.shared.Addiction
import com.katiearose.sobriety.shared.CacheHandler
import com.katiearose.sobriety.utils.FAST_OUT_SLOW_IN
import com.katiearose.sobriety.utils.Feature
import com.katiearose.sobriety.utils.PRESS_SCALE_BUTTON
import com.katiearose.sobriety.utils.PRESS_SCALE_CARD
import com.katiearose.sobriety.utils.Trackers
import com.katiearose.sobriety.utils.WaitTimerStore
import com.katiearose.sobriety.utils.animateGentlePulse
import com.katiearose.sobriety.utils.animateScaleTo
import com.katiearose.sobriety.utils.applyPressFeedback
import com.katiearose.sobriety.utils.breathVibration
import com.katiearose.sobriety.utils.cancelBreathVibration
import com.katiearose.sobriety.utils.cancelFade
import com.katiearose.sobriety.utils.cancelPressFeedback
import com.katiearose.sobriety.utils.crossFadeText
import com.katiearose.sobriety.utils.fadeIn
import com.katiearose.sobriety.utils.hapticConfirm
import com.katiearose.sobriety.utils.isFeatureOn
import com.katiearose.sobriety.utils.showEditReasonsDialog
import com.katiearose.sobriety.utils.showLogCravingSheet
import com.katiearose.sobriety.utils.withChosenTracker
import com.katiearose.sobriety.utils.write
import kotlin.random.Random

/**
 * "Help now" (Sobriety Neo): support for a moment of strong craving. Shown by the [HelpNow]
 * screen and as a section of the main screen of the new UI.
 *
 * Parts, top to bottom: a 15 minute "wait it out" timer, a slow breathing exercise (in 4 s,
 * hold 4 s, out 6 s), the user's own reasons for quitting, ideas to do something else, and a
 * quick way to log the craving.
 *
 * Shown for one entry (argument [ARG_POSITION], from the summary screen or the relapse sheet) or
 * for all entries (no argument: the main screen). With all entries the
 * reasons of every entry are shown, and logging asks which entry the craving belongs to.
 *
 * Nothing on this screen is sent anywhere. Breathing only runs while the screen is visible; the
 * 15-minute timer survives screen rotations and can stay visible as a neutral ongoing notification
 * (Live Update on Android 16+) while the user leaves the app (see [WaitTimerNotification]).
 */
class HelpNowFragment : Fragment(), SectionPage {

    companion object {
        /** Int argument: position of the entry in [Main.addictions]; missing or -1 = all entries. */
        const val ARG_POSITION = "position"

        /** Help for the entry at [position] (-1 = all entries). */
        fun newInstance(position: Int = -1) = HelpNowFragment().apply {
            arguments = Bundle().apply { putInt(ARG_POSITION, position) }
        }

        private const val STATE_WAIT_DONE = "wait_done"
        private const val STATE_BREATHING = "breathing"
        private const val STATE_IDEA = "idea"

        /** One phase of the breathing cycle (hold pulses gently instead of scaling to a new size). */
        private data class BreathPhase(
            @StringRes val text: Int,
            val durationMs: Long,
            val targetScale: Float,
            val hold: Boolean = false,
            val inhale: Boolean = false
        )

        private const val CIRCLE_MIN_SCALE = 0.5f
        private const val HOLD_PULSE_AMPLITUDE = 0.02f
        private const val STOP_BREATH_DURATION_MS = 300L

        /** Breathing pattern: in 4 s, hold 4 s (gentle ±2 % pulse), out 6 s. */
        private val BREATH_PHASES = listOf(
            BreathPhase(R.string.help_breathe_in, 4000L, 1.0f, inhale = true),
            BreathPhase(R.string.help_breathe_hold, 4000L, 1.0f, hold = true),
            BreathPhase(R.string.help_breathe_out, 6000L, CIRCLE_MIN_SCALE, inhale = false)
        )
    }

    private lateinit var binding: ActivityHelpNowBinding

    /** The entry this screen was opened for, or null for "all entries". */
    private var addiction: Addiction? = null

    // --- 15 minute timer -----------------------------------------------------------------------
    /**
     * End of the timer in [SystemClock.elapsedRealtime] (not changed by the user's clock), 0 = off.
     * A copy of [WaitTimerStore], which every Help now screen shares; read again in [onResume].
     */
    private var waitEndElapsed = 0L
    private var waitDone = false
    private var countDown: CountDownTimer? = null

    // --- Breathing -----------------------------------------------------------------------------
    private var breathing = false
    private var phaseIndex = 0
    private var breathAnimator: Animator? = null
    private val breathHandler = Handler(Looper.getMainLooper())
    private val nextPhase = object : Runnable {
        override fun run() {
            val phase = BREATH_PHASES[phaseIndex]
            binding.breathPhase.crossFadeText(getString(phase.text))
            if (phase.hold) {
                // Hold stays completely still (no vibration or tick) so the pause between
                // inhale and exhale feels calm and turning breathing vibration off stays silent.
                requireContext().cancelBreathVibration()
            } else {
                requireContext().breathVibration(inhale = phase.inhale, durationMs = phase.durationMs)
            }
            breathAnimator?.cancel()
            breathAnimator = if (phase.hold) {
                binding.breathCircle.animateGentlePulse(phase.targetScale, HOLD_PULSE_AMPLITUDE, phase.durationMs)
            } else {
                binding.breathCircle.animateScaleTo(phase.targetScale, phase.durationMs)
            }
            phaseIndex = (phaseIndex + 1) % BREATH_PHASES.size
            breathHandler.postDelayed(this, phase.durationMs)
        }
    }

    // --- Distraction ideas ---------------------------------------------------------------------
    private lateinit var ideas: Array<String>
    private var ideaIndex = 0

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        binding = ActivityHelpNowBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // The list may be empty if Android restarted only this screen; load it from disk then.
        if (Trackers.ensureLoaded(requireContext())) CacheHandler(requireContext()).write()
        val position = arguments?.getInt(ARG_POSITION, -1) ?: -1
        addiction = Main.addictions.getOrNull(position)

        ideas = resources.getStringArray(R.array.help_distraction_ideas)
        ideaIndex = savedInstanceState?.getInt(STATE_IDEA, -1)?.takeIf { it in ideas.indices }
            ?: Random.nextInt(ideas.size)
        showIdea()
        binding.btnAnotherIdea.setOnClickListener {
            // Always a different idea than the one shown.
            ideaIndex = (ideaIndex + 1 + Random.nextInt(ideas.size - 1)) % ideas.size
            showIdea()
        }

        // The timer itself lives in WaitTimerStore (shared with the other Help now screen and
        // kept across rotations and process restarts); only "done" is part of this screen's state.
        waitEndElapsed = WaitTimerStore.endElapsed(requireContext())
        waitDone = savedInstanceState?.getBoolean(STATE_WAIT_DONE) ?: false
        checkRestoredWait()
        binding.btnWait.setOnClickListener {
            if (waitEndElapsed > 0L) stopWait(done = false)
            else {
                waitEndElapsed = WaitTimerStore.start(requireContext())
                waitDone = false
                startWaitTicker(animateAppear = true)
            }
        }
        showWaitState(animateAppear = false)

        breathing = savedInstanceState?.getBoolean(STATE_BREATHING) ?: false
        binding.btnBreathe.setOnClickListener {
            breathing = !breathing
            if (breathing) startBreathing() else stopBreathing()
        }

        binding.btnEditReasons.setOnClickListener {
            requireContext().withChosenTracker(addiction) { requireContext().showEditReasonsDialog(it) { showReasons() } }
        }
        binding.btnLogCraving.setOnClickListener {
            requireContext().withChosenTracker(addiction) { (requireActivity() as AppCompatActivity).showLogCravingSheet(it) }
        }
        binding.btnOpenCravings.setOnClickListener {
            requireContext().withChosenTracker(addiction) { chosen ->
                val index = Main.addictions.indexOfFirst { it === chosen }
                if (index >= 0) startActivity(
                    Intent(requireContext(), Cravings::class.java).putExtra(Main.EXTRA_ADDICTION_POSITION, index)
                )
            }
        }
        helpCards().forEach { it.applyPressFeedback(PRESS_SCALE_CARD) }
        helpButtons().forEach { it.applyPressFeedback(PRESS_SCALE_BUTTON) }
        showReasons()
    }

    override fun onStart() {
        super.onStart()
        // Filled when started, so the section is ready while the user swipes towards it.
        refreshContent()
    }

    override fun onResume() {
        super.onResume()
        syncWaitWithStore()
        if (waitEndElapsed > 0L) startWaitTicker()
        if (breathing) startBreathing()
    }

    /** Reasons or feature switches may have been changed on another screen. */
    override fun refreshContent() {
        if (view == null) return
        // The craving log can be turned off (Settings → Features).
        binding.cravingCard.visibility = if (requireContext().isFeatureOn(Feature.CRAVINGS)) View.VISIBLE else View.GONE
        showReasons()
    }

    override fun onPause() {
        cancelRunningAnimations()
        super.onPause()
    }

    override fun onDestroyView() {
        cancelRunningAnimations()
        super.onDestroyView()
    }

    /**
     * Stops the UI countdown ticker, breathing loop, breathing vibration and active view
     * animators while off-screen. Deliberately keeps [WaitTimerNotification] alive if the wait
     * timer is running so the user can leave the app and still follow the countdown.
     */
    private fun cancelRunningAnimations() {
        countDown?.cancel()
        countDown = null
        breathHandler.removeCallbacks(nextPhase)
        context?.cancelBreathVibration()
        breathAnimator?.cancel()
        breathAnimator = null
        binding.breathPhase.cancelFade()
        if (!breathing) {
            // A "stop" animation may have been cut off: never leave the circle enlarged.
            binding.breathCircle.scaleX = CIRCLE_MIN_SCALE
            binding.breathCircle.scaleY = CIRCLE_MIN_SCALE
            binding.breathPhase.setText(R.string.help_breathe_ready)
        }
        binding.waitStatus.cancelFade()
        helpCards().forEach { it.cancelPressFeedback() }
        helpButtons().forEach { it.cancelPressFeedback() }
    }

    /** Every card inside the Help screen's vertical container. */
    private fun helpCards(): List<MaterialCardView> =
        (0 until binding.helpContent.childCount).mapNotNull { binding.helpContent.getChildAt(it) as? MaterialCardView }

    private fun helpButtons(): List<View> = listOf(
        binding.btnWait,
        binding.btnBreathe,
        binding.btnEditReasons,
        binding.btnAnotherIdea,
        binding.btnLogCraving,
        binding.btnOpenCravings
    )

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_WAIT_DONE, waitDone)
        outState.putBoolean(STATE_BREATHING, breathing)
        outState.putInt(STATE_IDEA, ideaIndex)
    }

    // --- Timer ---------------------------------------------------------------------------------

    private fun startWaitTicker(animateAppear: Boolean = false) {
        countDown?.cancel()
        val left = waitEndElapsed - SystemClock.elapsedRealtime()
        if (left <= 0L) return stopWait(done = true)
        WaitTimerNotification.show(requireContext(), System.currentTimeMillis() + left)
        countDown = object : CountDownTimer(left, 1000L) {
            override fun onTick(millisUntilFinished: Long) = showWaitState(animateAppear = false)
            override fun onFinish() = stopWait(done = true)
        }.start()
        showWaitState(animateAppear = animateAppear)
    }

    private fun stopWait(done: Boolean) {
        val wasRunning = waitEndElapsed > 0L
        countDown?.cancel()
        countDown = null
        waitEndElapsed = 0L
        waitDone = done
        WaitTimerStore.clear(requireContext())
        WaitTimerNotification.cancel(requireContext())
        showWaitState()
        // The countdown text is not a live region (it would be read every second); say only
        // once that the time is over.
        if (done && wasRunning) {
            binding.waitStatus.hapticConfirm()
            binding.waitStatus.announceForAccessibility(getString(R.string.help_wait_done))
        }
    }

    /**
     * Checks a timer taken over from [WaitTimerStore] (after a rotation, a process restart or from
     * the other Help now screen): one that ended meanwhile is shown as done; a still-running timer
     * refreshes its ongoing notification with the right end time. Timers from before a reboot are
     * already dropped by the store.
     */
    private fun checkRestoredWait() {
        if (waitEndElapsed <= 0L) return
        val left = waitEndElapsed - SystemClock.elapsedRealtime()
        if (left <= 0L) stopWait(done = true)
        else WaitTimerNotification.show(requireContext(), System.currentTimeMillis() + left)
    }

    /**
     * Takes over changes made on the other Help now screen while this one was in the background:
     * a timer started there now runs here too; one stopped there (or ended) is shown as stopped
     * (or done) here.
     */
    private fun syncWaitWithStore() {
        val stored = WaitTimerStore.endElapsed(requireContext())
        if (stored == waitEndElapsed) return
        if (stored > 0L) {
            waitEndElapsed = stored
            waitDone = false
            checkRestoredWait()
        } else {
            // Stopped elsewhere: "done" only if its time was really over.
            val ended = waitEndElapsed <= SystemClock.elapsedRealtime()
            waitEndElapsed = 0L
            waitDone = ended
        }
        showWaitState()
    }

    private fun showWaitState(animateAppear: Boolean = false) {
        val running = waitEndElapsed > 0L
        val show = running || waitDone
        val appearing = show && binding.waitStatus.visibility != View.VISIBLE
        binding.btnWait.setText(if (running) R.string.help_wait_stop else R.string.help_wait_start)
        if (running) {
            // Round up, so the display never shows 0:00 while time is left.
            val seconds = ((waitEndElapsed - SystemClock.elapsedRealtime()).coerceAtLeast(0L) + 999L) / 1000L
            binding.waitStatus.text = getString(R.string.help_wait_left, "%d:%02d".format(seconds / 60, seconds % 60))
        } else if (waitDone) {
            binding.waitStatus.setText(R.string.help_wait_done)
        }
        if (show) {
            if (appearing && animateAppear) {
                binding.waitStatus.fadeIn()
            } else {
                binding.waitStatus.cancelFade()
                binding.waitStatus.visibility = View.VISIBLE
            }
        } else {
            binding.waitStatus.cancelFade()
            binding.waitStatus.visibility = View.GONE
        }
    }

    // --- Breathing -----------------------------------------------------------------------------

    private fun startBreathing() {
        breathHandler.removeCallbacks(nextPhase)
        binding.btnBreathe.setText(R.string.help_breathe_stop)
        // Always start with "breathe in" from the small circle.
        phaseIndex = 0
        breathAnimator?.cancel()
        breathAnimator = null
        binding.breathCircle.scaleX = CIRCLE_MIN_SCALE
        binding.breathCircle.scaleY = CIRCLE_MIN_SCALE
        breathHandler.post(nextPhase)
    }

    private fun stopBreathing() {
        breathHandler.removeCallbacks(nextPhase)
        context?.cancelBreathVibration()
        breathAnimator?.cancel()
        breathAnimator = binding.breathCircle.animateScaleTo(
            CIRCLE_MIN_SCALE,
            STOP_BREATH_DURATION_MS,
            FAST_OUT_SLOW_IN
        )
        binding.breathPhase.crossFadeText(getString(R.string.help_breathe_ready))
        binding.btnBreathe.setText(R.string.help_breathe_start)
    }

    // --- Reasons and ideas ---------------------------------------------------------------------

    /**
     * Shows the reasons as a bulleted list. For all entries, each entry with reasons gets its own
     * heading; entries without reasons are left out.
     */
    private fun showReasons() {
        val single = addiction
        val text = SpannableStringBuilder()
        fun bullets(reasons: List<String>) = reasons.filter { it.isNotBlank() }.joinToString("\n") { "• $it" }
        if (single != null) {
            text.append(bullets(single.reasons))
        } else {
            for (entry in Main.addictions.filter { e -> e.reasons.any { it.isNotBlank() } }) {
                if (text.isNotEmpty()) text.append("\n\n")
                // The entry's name as a bold heading above its reasons.
                text.append(entry.name, StyleSpan(Typeface.BOLD), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                text.append("\n").append(bullets(entry.reasons))
            }
        }
        binding.reasonsText.text = if (text.isEmpty()) getString(R.string.help_reasons_empty) else text
    }

    private fun showIdea() {
        binding.ideaText.text = ideas[ideaIndex]
    }
}
