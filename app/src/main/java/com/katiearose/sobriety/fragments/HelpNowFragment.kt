package com.katiearose.sobriety.fragments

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
import android.view.Choreographer
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.katiearose.sobriety.activities.Cravings
import com.katiearose.sobriety.activities.Main
import com.katiearose.sobriety.R
import com.katiearose.sobriety.databinding.ActivityHelpNowBinding
import com.katiearose.sobriety.databinding.ItemBreathChipBinding
import com.katiearose.sobriety.databinding.ItemHelpHabitBinding
import com.katiearose.sobriety.notifications.WaitTimerNotification
import com.katiearose.sobriety.shared.Addiction
import com.katiearose.sobriety.shared.CacheHandler
import com.katiearose.sobriety.shared.Habit
import com.katiearose.sobriety.shared.entryId
import com.katiearose.sobriety.shared.habitsForCraving
import com.katiearose.sobriety.shared.withDone
import com.katiearose.sobriety.utils.AppLock
import com.katiearose.sobriety.utils.FactTopic
import com.katiearose.sobriety.utils.Feature
import com.katiearose.sobriety.utils.HabitStore
import com.katiearose.sobriety.utils.HelpCard
import com.katiearose.sobriety.utils.currentHabitDay
import com.katiearose.sobriety.utils.markHabit
import com.katiearose.sobriety.utils.showHabitAmountDialog
import com.katiearose.sobriety.utils.showRateHabitDialog
import com.katiearose.sobriety.utils.HelpFact
import com.katiearose.sobriety.utils.PRESS_SCALE_BUTTON
import com.katiearose.sobriety.utils.PRESS_SCALE_CARD
import com.katiearose.sobriety.utils.Trackers
import com.katiearose.sobriety.utils.WaitTimerStore
import com.katiearose.sobriety.utils.applyPressFeedback
import com.katiearose.sobriety.utils.breathVibration
import com.katiearose.sobriety.utils.cancelBreathVibration
import com.katiearose.sobriety.utils.BreathKind
import com.katiearose.sobriety.utils.BreathPattern
import com.katiearose.sobriety.utils.breathPattern
import com.katiearose.sobriety.utils.breathPatternDescription
import com.katiearose.sobriety.utils.breathSessionMs
import com.katiearose.sobriety.utils.breathStyle
import com.katiearose.sobriety.utils.setBreathPattern
import com.katiearose.sobriety.utils.sessionEndMs
import com.katiearose.sobriety.utils.stateAt
import com.katiearose.sobriety.utils.cancelEnter
import com.katiearose.sobriety.utils.cancelFade
import com.katiearose.sobriety.utils.staggerEnterViews
import com.katiearose.sobriety.utils.cancelPressFeedback
import com.katiearose.sobriety.utils.chosenFactTopics
import com.katiearose.sobriety.utils.crossFadeText
import com.katiearose.sobriety.utils.fadeIn
import com.katiearose.sobriety.utils.hapticConfirm
import com.katiearose.sobriety.utils.helpCardOrder
import com.katiearose.sobriety.utils.helpFactPool
import com.katiearose.sobriety.utils.hiddenHelpCards
import com.katiearose.sobriety.utils.isFeatureOn
import com.katiearose.sobriety.utils.setChosenFactTopics
import com.katiearose.sobriety.utils.showArrangeHelpCardsDialog
import com.katiearose.sobriety.utils.showEditReasonsDialog
import com.katiearose.sobriety.utils.showLogCravingSheet
import com.katiearose.sobriety.utils.withChosenTracker
import com.katiearose.sobriety.utils.write
import kotlin.random.Random

/**
 * "Help now" (Sobriety Neo): support for a moment of strong craving. Shown by the [HelpNow]
 * screen and as a section of the main screen of the new UI.
 *
 * Parts, top to bottom: "Good to know" (rotating encouraging facts about quitting, for the
 * topics the user picked, see HelpFacts.kt), a 15 minute "wait it out" timer, a slow breathing
 * exercise (five rhythms, ring or square, 1 to 5 minutes, see Breathing.kt and BreathingView),
 * the user's own reasons for quitting, ideas to do something else, the user's healthy habits
 * (the most helpful first), and a quick way to log the craving. The user can reorder and hide
 * the cards (HelpCards.kt).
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
        private const val STATE_FACT = "fact"

        /** A new fact appears this often while the section is visible (not with a screen reader). */
        private const val FACT_ROTATE_MS = 15_000L

        /** Most healthy habits shown as ideas. */
        private const val MAX_HABITS = 5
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
    private var breathPattern = BreathPattern.CALM
    /** Start of the running session in [SystemClock.elapsedRealtime]. */
    private var breathStartMs = 0L
    /** Length of the session, rounded up to whole cycles (it ends after breathing out). */
    private var breathEndMs = 0L
    /** Cycle and phase of the last frame, to react once when a new phase begins. */
    private var lastBreathPhaseKey = -1
    private var lastBreathSecondsLeft = -1L
    private val breathFrame = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!breathing || view == null) return
            onBreathFrame()
            if (breathing) Choreographer.getInstance().postFrameCallback(this)
        }
    }

    // --- Distraction ideas ---------------------------------------------------------------------
    private lateinit var ideas: Array<String>
    private var ideaIndex = 0

    // --- Good to know (facts) ------------------------------------------------------------------
    /** The facts that can be shown (general ones plus the picked topics). */
    private var facts: List<HelpFact> = emptyList()
    private var factIndex = -1
    /** Facts not shown yet in this round (shuffled), so every fact comes once before repeats. */
    private val factBag = ArrayDeque<Int>()
    private val factHandler = Handler(Looper.getMainLooper())
    private val rotateFact = object : Runnable {
        override fun run() {
            // Not while breathing: a new fact could change the card's height and move the
            // exercise on the screen.
            if (!breathing) showNextFact(animate = true)
            factHandler.postDelayed(this, FACT_ROTATE_MS)
        }
    }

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

        facts = requireContext().helpFactPool()
        factIndex = savedInstanceState?.getInt(STATE_FACT, -1)?.takeIf { it in facts.indices } ?: -1
        if (factIndex >= 0) showFact(animate = false) else showNextFact(animate = false)
        binding.btnNextFact.setOnClickListener {
            showNextFact(animate = true)
            restartFactRotation()
        }
        binding.btnFactTopics.setOnClickListener { chooseFactTopics() }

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
            if (breathing) stopBreathing() else startBreathing()
        }
        setUpBreathPatterns()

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
        binding.btnArrangeCards.setOnClickListener {
            requireContext().showArrangeHelpCardsDialog {
                arrangeCards()
                restartFactRotation()
            }
        }
        helpCards().forEach { it.applyPressFeedback(PRESS_SCALE_CARD) }
        helpButtons().forEach { it.applyPressFeedback(PRESS_SCALE_BUTTON) }
        arrangeCards()
        showReasons()
    }

    /**
     * Puts the cards in the user's order and hides the ones they turned off (see HelpCards.kt).
     * The craving card is also hidden while the craving log is turned off (Settings → Features),
     * the habits card while healthy habits are turned off or there are none.
     */
    private fun arrangeCards() {
        val content = binding.helpContent
        val hidden = requireContext().hiddenHelpCards()
        val cravingsOn = requireContext().isFeatureOn(Feature.CRAVINGS)
        val habitsOn = requireContext().isFeatureOn(Feature.HABITS) &&
            HabitStore.load(requireContext()).habits.any { !it.archived }
        val ordered = requireContext().helpCardOrder().mapNotNull { card ->
            content.findViewById<View>(card.viewId)?.let { it to card }
        }
        // The cards come first, in order; the emergency note and the button stay below them.
        ordered.forEach { (view, _) -> content.removeView(view) }
        ordered.forEachIndexed { index, (view, card) ->
            content.addView(view, index)
            val show = card !in hidden && when (card) {
                HelpCard.CRAVING -> cravingsOn
                HelpCard.HABITS -> habitsOn
                else -> true
            }
            view.visibility = if (show) View.VISIBLE else View.GONE
        }
    }

    /**
     * The user's healthy habits as buttons, the most helpful ones first (`habitsForCraving` in the
     * shared module). Few on purpose: a long list is no help in a hard moment.
     */
    private fun showHabits(animate: Boolean = false) {
        if (view == null) return
        val before = binding.helpHabitButtons.children.map { it.tag }.toList()
        binding.helpHabitButtons.removeAllViews()
        val data = HabitStore.load(requireContext())
        val entry = addiction?.let { data.entryId(it.name) }
        for (habit in data.habitsForCraving(entry).take(MAX_HABITS)) {
            val button = ItemHelpHabitBinding.inflate(layoutInflater, binding.helpHabitButtons, true).root
            button.text = "${habit.symbol} ${habit.name}"
            button.tag = habit.id
            button.setOnClickListener { useHabit(habit) }
            button.applyPressFeedback(PRESS_SCALE_BUTTON)
        }
        // A rating can change the order: the buttons then come in again one after another.
        val buttons = binding.helpHabitButtons.children.toList()
        if (animate && buttons.map { it.tag } != before) staggerEnterViews(buttons)
    }

    /** Encourages to do [habit] now; "Done" marks it for today and asks how well it helped. */
    private fun useHabit(habit: Habit) {
        val context = requireContext()
        fun rate() = context.showRateHabitDialog(habit.id, inCraving = true, preset = addiction) { showHabits(animate = true) }
        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle("${habit.symbol} ${habit.name}")
            .setMessage(R.string.help_habit_message)
            .setPositiveButton(R.string.habit_done) { _, _ ->
                val today = context.currentHabitDay()
                val done = HabitStore.load(context).habit(habit.id)?.isDone(today) == true
                when {
                    done -> rate()
                    habit.isMeasured -> context.showHabitAmountDialog(habit, today) {
                        // Also a part of the target may have helped; skipped or nothing did not.
                        val day = HabitStore.load(context).habit(habit.id)?.days?.get(today)
                        if (day != null && !day.skipped) rate()
                    }
                    else -> {
                        context.markHabit(habit.id) { it.withDone(today) }
                        rate()
                    }
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        AppLock.secureDialog(dialog)
        dialog.show()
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
        // The shape may have been changed in the settings meanwhile.
        else binding.breathView.style = requireContext().breathStyle()
        restartFactRotation()
    }

    /** Reasons or feature switches may have been changed on another screen. */
    override fun refreshContent() {
        if (view == null) return
        // Order, hidden cards and the craving log switch (Settings → Features) may have changed.
        arrangeCards()
        showReasons()
        showHabits()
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
        factHandler.removeCallbacks(rotateFact)
        binding.factText.cancelFade()
        binding.factSource.cancelFade()
        Choreographer.getInstance().removeFrameCallback(breathFrame)
        context?.cancelBreathVibration()
        binding.root.keepScreenOn = false
        binding.breathPhase.cancelFade()
        binding.waitStatus.cancelFade()
        helpCards().forEach { it.cancelPressFeedback() }
        helpButtons().forEach { it.cancelPressFeedback() }
        binding.helpHabitButtons.children.forEach { it.cancelEnter() }
    }

    /** Every card inside the Help screen's vertical container. */
    private fun helpCards(): List<MaterialCardView> =
        (0 until binding.helpContent.childCount).mapNotNull { binding.helpContent.getChildAt(it) as? MaterialCardView }

    private fun helpButtons(): List<View> = listOf(
        binding.btnNextFact,
        binding.btnFactTopics,
        binding.btnArrangeCards,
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
        outState.putInt(STATE_FACT, factIndex)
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

    /** The rhythm chips; the chosen rhythm is remembered and used from the next start on. */
    private fun setUpBreathPatterns() {
        // Show the chosen shape (Settings) also before the exercise starts.
        binding.breathView.style = requireContext().breathStyle()
        val chosen = requireContext().breathPattern()
        for (pattern in BreathPattern.entries) {
            val chip = ItemBreathChipBinding.inflate(layoutInflater, binding.breathPatterns, false).root
            chip.id = View.generateViewId()
            chip.setText(pattern.title)
            chip.tag = pattern
            binding.breathPatterns.addView(chip)
            if (pattern == chosen) binding.breathPatterns.check(chip.id)
        }
        binding.breathPatternDesc.text = requireContext().breathPatternDescription(chosen)
        binding.breathPatterns.setOnCheckedStateChangeListener { group, ids ->
            val pattern = group.findViewById<View>(ids.firstOrNull() ?: return@setOnCheckedStateChangeListener)?.tag as? BreathPattern
                ?: return@setOnCheckedStateChangeListener
            requireContext().setBreathPattern(pattern)
            binding.breathPatternDesc.text = requireContext().breathPatternDescription(pattern)
            // A running exercise starts again with the new rhythm.
            if (breathing) startBreathing()
        }
    }

    /**
     * Starts a session with the chosen rhythm, shape and length (Settings → Help now). It always
     * begins with breathing in; the screen stays on while it runs.
     */
    private fun startBreathing() {
        val context = requireContext()
        breathing = true
        breathPattern = context.breathPattern()
        binding.breathView.style = context.breathStyle()
        breathStartMs = SystemClock.elapsedRealtime()
        breathEndMs = breathPattern.sessionEndMs(context.breathSessionMs())
        lastBreathPhaseKey = -1
        lastBreathSecondsLeft = -1L
        binding.root.keepScreenOn = true
        binding.btnBreathe.setText(R.string.help_breathe_stop)
        Choreographer.getInstance().removeFrameCallback(breathFrame)
        Choreographer.getInstance().postFrameCallback(breathFrame)
    }

    /** One frame: shape, phase text and vibration when a phase begins, time left. */
    private fun onBreathFrame() {
        val elapsed = SystemClock.elapsedRealtime() - breathStartMs
        if (elapsed >= breathEndMs) {
            finishBreathing()
            return
        }
        val state = breathPattern.stateAt(elapsed)
        binding.breathView.show(state)
        val key = state.cycle * 100 + state.phaseIndex
        if (key != lastBreathPhaseKey) {
            lastBreathPhaseKey = key
            binding.breathPhase.crossFadeText(getString(state.phase.kind.label))
            val phaseMs = state.phase.seconds * 1000L
            when {
                state.phase.kind.isInhale -> requireContext().breathVibration(inhale = true, durationMs = phaseMs)
                state.phase.kind == BreathKind.OUT -> requireContext().breathVibration(inhale = false, durationMs = phaseMs)
                // Holds stay completely still (no vibration), so they feel calm.
                else -> requireContext().cancelBreathVibration()
            }
        }
        val secondsLeft = (breathEndMs - elapsed + 999) / 1000
        if (secondsLeft != lastBreathSecondsLeft) {
            lastBreathSecondsLeft = secondsLeft
            binding.breathMeta.text = getString(
                R.string.help_breathe_meta, state.cycle + 1, "%d:%02d".format(secondsLeft / 60, secondsLeft % 60)
            )
        }
    }

    /** The session is over: a calm closing message and a question about the craving. */
    private fun finishBreathing() {
        endBreathing()
        binding.breathPhase.crossFadeText(getString(R.string.help_breathe_done))
        binding.btnBreathe.setText(R.string.help_breathe_again)
        binding.breathPhase.hapticConfirm()
    }

    /** Stopped by the user. */
    private fun stopBreathing() {
        endBreathing()
        binding.breathPhase.crossFadeText(getString(R.string.help_breathe_ready))
        binding.btnBreathe.setText(R.string.help_breathe_start)
    }

    private fun endBreathing() {
        breathing = false
        Choreographer.getInstance().removeFrameCallback(breathFrame)
        context?.cancelBreathVibration()
        binding.root.keepScreenOn = false
        binding.breathView.show(null)
        binding.breathMeta.text = ""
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

    // --- Good to know (facts) ------------------------------------------------------------------

    /**
     * Starts (again) the automatic change of facts, e.g. after the user tapped "Next fact", so a
     * fact never changes right after the tap. Not while a screen reader is on: text that changes
     * by itself would interrupt it; the button still works.
     */
    private fun restartFactRotation() {
        factHandler.removeCallbacks(rotateFact)
        val a11y = requireContext().getSystemService(AccessibilityManager::class.java)
        if (isResumed && facts.size > 1 && binding.factCard.isVisible &&
            a11y?.isTouchExplorationEnabled != true) {
            factHandler.postDelayed(rotateFact, FACT_ROTATE_MS)
        }
    }

    /** Shows the next fact: every fact once in random order, then a new round. */
    private fun showNextFact(animate: Boolean) {
        if (facts.isEmpty()) return
        if (factBag.isEmpty()) {
            // A new round; it does not start with the fact that is shown right now.
            factBag.addAll(facts.indices.shuffled().filter { it != factIndex || facts.size == 1 })
        }
        factIndex = factBag.removeFirst()
        showFact(animate)
    }

    private fun showFact(animate: Boolean) {
        val fact = facts.getOrNull(factIndex) ?: return
        val source = if (fact.source.isBlank()) "" else getString(R.string.help_facts_source, fact.source)
        if (animate) {
            binding.factText.crossFadeText(fact.text)
            binding.factSource.crossFadeText(source)
        } else {
            binding.factText.text = fact.text
            binding.factSource.text = source
        }
        binding.factSource.visibility = if (source.isEmpty()) View.GONE else View.VISIBLE
    }

    /** Lets the user pick the topics (what they want to quit); general facts are always shown. */
    private fun chooseFactTopics() {
        val topics = FactTopic.entries
        val chosen = requireContext().chosenFactTopics()
        val checked = BooleanArray(topics.size) { topics[it] in chosen }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.help_facts_topics_title)
            .setMultiChoiceItems(topics.map { getString(it.title) }.toTypedArray(), checked) { _, which, isChecked ->
                checked[which] = isChecked
            }
            .setPositiveButton(android.R.string.ok) { _, _ ->
                requireContext().setChosenFactTopics(topics.filterIndexed { i, _ -> checked[i] }.toSet())
                facts = requireContext().helpFactPool()
                factBag.clear()
                // Start with a fact of a picked topic, so the choice shows at once.
                factIndex = facts.indices.filter { facts[it].topic != null }.randomOrNull() ?: -1
                if (factIndex >= 0) showFact(animate = true) else showNextFact(animate = true)
                restartFactRotation()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
