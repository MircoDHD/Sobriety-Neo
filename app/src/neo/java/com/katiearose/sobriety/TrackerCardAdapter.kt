package com.katiearose.sobriety

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.os.SystemClock
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.appcompat.widget.PopupMenu
import androidx.core.view.MenuItemCompat
import androidx.core.view.isVisible
import com.google.android.material.color.MaterialColors
import androidx.core.content.res.ResourcesCompat
import androidx.recyclerview.widget.RecyclerView
import com.katiearose.sobriety.databinding.CardTrackerBinding
import com.katiearose.sobriety.shared.Addiction
import com.katiearose.sobriety.shared.CardButtons
import com.katiearose.sobriety.shared.SavingsSummary
import com.katiearose.sobriety.shared.calculateSavings
import com.katiearose.sobriety.utils.Feature
import com.katiearose.sobriety.utils.PRESS_SCALE_BUTTON
import com.katiearose.sobriety.utils.PRESS_SCALE_CARD
import com.katiearose.sobriety.utils.animateCountUp
import com.katiearose.sobriety.utils.animationSpeedFactor
import com.katiearose.sobriety.utils.animationsEnabled
import com.katiearose.sobriety.utils.applyPressFeedback
import com.katiearose.sobriety.utils.cancelPressFeedback
import com.katiearose.sobriety.utils.cancelSpringPop
import com.katiearose.sobriety.utils.cardTimeText
import com.katiearose.sobriety.utils.currentAttemptElapsed
import com.katiearose.sobriety.utils.isFeatureOn
import com.katiearose.sobriety.utils.SavingsBand
import com.katiearose.sobriety.utils.keepNumbersWithUnits
import com.katiearose.sobriety.utils.savingsBand
import com.katiearose.sobriety.utils.scaledForCountUp
import com.katiearose.sobriety.utils.springPop
import com.katiearose.sobriety.utils.streakProgressPerMille

/**
 * Cards of the new UI (one page / tab of the main screen).
 *
 * Unlike the classic adapter it works on its own list (the trackers of one tab, already filtered
 * and sorted) and passes the [Addiction] itself to the callbacks, not a position.
 *
 * The counter is refreshed by the main screen once per second with [PAYLOAD_TICK]; then only the
 * texts and the ring are updated, not the whole card.
 */
class TrackerCardAdapter(
    private val context: Context,
    private val actions: Actions
) : RecyclerView.Adapter<TrackerCardAdapter.CardViewHolder>() {

    /** What happens when something on a card is tapped. Implemented by the main screen. */
    interface Actions {
        fun open(addiction: Addiction)
        fun options(addiction: Addiction)
        fun priority(addiction: Addiction)
        fun relapse(addiction: Addiction)
        fun stop(addiction: Addiction)
        fun delete(addiction: Addiction)
        fun timeline(addiction: Addiction)
        fun notes(addiction: Addiction)
        fun savings(addiction: Addiction)
        fun milestones(addiction: Addiction)
    }

    companion object {
        const val PAYLOAD_TICK = "tick"
        private const val DAY_COUNT_UP_DURATION_MS = 600L
        private val DAY_COUNT_UP_INTERPOLATOR = DecelerateInterpolator()

        /** After a relapse: the ring runs back and the day number counts down (speed "medium"). */
        private const val RESTART_DURATION_MS = 700L

        /** The feature group a card button belongs to (null = core, always available). */
        fun featureOf(button: String): Feature? = when (button) {
            CardButtons.NOTES -> Feature.CHECK_IN
            CardButtons.SAVINGS -> Feature.SAVINGS
            CardButtons.MILESTONES -> Feature.MILESTONES
            else -> null
        }

        /** Name of a card action (menu entry, quick-access chip, display options). */
        @StringRes
        fun labelOf(action: String): Int = when (action) {
            CardButtons.TIMELINE -> R.string.timeline
            CardButtons.NOTES -> R.string.daily_notes
            CardButtons.SAVINGS -> R.string.savings
            CardButtons.MILESTONES -> R.string.milestones
            CardButtons.OPTIONS -> R.string.display_options
            CardButtons.STOP -> R.string.stop
            else -> R.string.delete
        }

        /** Symbol of a card action. */
        @DrawableRes
        fun iconOf(action: String): Int = when (action) {
            CardButtons.TIMELINE -> R.drawable.view_timeline_24
            CardButtons.NOTES -> R.drawable.edit_note_24px
            CardButtons.SAVINGS -> R.drawable.credit_card
            CardButtons.MILESTONES -> R.drawable.emoji_flags
            CardButtons.OPTIONS -> R.drawable.tune_24px
            CardButtons.STOP -> R.drawable.ic_baseline_stop_24
            else -> R.drawable.ic_baseline_delete_24
        }

        /** Order of the entries in the "More" menu (display options are always there). */
        private val MENU_ORDER = listOf(
            CardButtons.TIMELINE, CardButtons.NOTES, CardButtons.SAVINGS, CardButtons.MILESTONES,
            CardButtons.OPTIONS, CardButtons.STOP, CardButtons.DELETE
        )
    }

    /** Runs the card action with the key [action] for [addiction]. */
    private fun run(action: String, addiction: Addiction) = when (action) {
        CardButtons.TIMELINE -> actions.timeline(addiction)
        CardButtons.NOTES -> actions.notes(addiction)
        CardButtons.SAVINGS -> actions.savings(addiction)
        CardButtons.MILESTONES -> actions.milestones(addiction)
        CardButtons.OPTIONS -> actions.options(addiction)
        CardButtons.STOP -> actions.stop(addiction)
        CardButtons.DELETE -> actions.delete(addiction)
        else -> Unit
    }

    /** Whether [action] can be used at all (its feature group is on). */
    private fun available(action: String): Boolean =
        featureOf(action)?.let { context.isFeatureOn(it) } ?: true

    /**
     * The "More" menu of a card: every action the user has not hidden for this tracker (display
     * options can not be hidden), with symbols.
     */
    private fun showMoreMenu(anchor: View, addiction: Addiction) {
        val menu = PopupMenu(context, anchor)
        menu.setForceShowIcon(true)
        val tint = ColorStateList.valueOf(MaterialColors.getColor(anchor, com.google.android.material.R.attr.colorOnSurface))
        val shown = MENU_ORDER.filter { action ->
            available(action) && (action == CardButtons.OPTIONS || action !in addiction.display.hiddenButtons)
        }
        shown.forEachIndexed { index, action ->
            menu.menu.add(0, index, index, labelOf(action)).apply {
                setIcon(iconOf(action))
                MenuItemCompat.setIconTintList(this, tint)
            }
        }
        menu.setOnMenuItemClickListener { item ->
            shown.getOrNull(item.itemId)?.let { run(it, addiction) }
            true
        }
        menu.show()
    }

    private var items: List<Addiction> = emptyList()

    /** Trackers that have already played their first-show ring and day count-up animation. */
    private val animatedTrackers = HashSet<String>()

    /**
     * Day number and ring progress last shown per tracker (by name, because after a relapse the
     * card may be bound to another view holder or move to another place). When the day number
     * goes down (a relapse, or an earlier start was corrected), the card runs back calmly
     * instead of jumping.
     */
    private val lastShown = HashMap<String, Pair<Int, Int>>()

    @SuppressLint("NotifyDataSetChanged")
    fun submit(list: List<Addiction>) {
        items = list
        notifyDataSetChanged()
    }

    /** Refreshes the counters of all cards (called once per second). */
    fun tick() {
        if (items.isNotEmpty()) notifyItemRangeChanged(0, items.size, PAYLOAD_TICK)
    }

    /** Cancels active ring count-ups, spring pops and press feedback on all attached cards. */
    fun cancelRunningAnimations(recyclerView: RecyclerView) {
        for (i in 0 until recyclerView.childCount) {
            val child = recyclerView.getChildAt(i) ?: continue
            (recyclerView.getChildViewHolder(child) as? CardViewHolder)?.cancelAnimations(snapToFinal = true)
        }
    }

    override fun getItemCount() = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CardViewHolder =
        CardViewHolder(CardTrackerBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: CardViewHolder, position: Int) = holder.bind(items[position])

    override fun onBindViewHolder(holder: CardViewHolder, position: Int, payloads: MutableList<Any>) {
        if (payloads.contains(PAYLOAD_TICK)) holder.refresh(items[position])
        else holder.bind(items[position])
    }

    override fun onViewRecycled(holder: CardViewHolder) {
        holder.cancelAnimations(snapToFinal = false)
        super.onViewRecycled(holder)
    }

    override fun onViewDetachedFromWindow(holder: CardViewHolder) {
        // Snap to the final values: a card that comes back from the cache is not bound again.
        holder.cancelAnimations(snapToFinal = true)
        super.onViewDetachedFromWindow(holder)
    }

    inner class CardViewHolder(private val b: CardTrackerBinding) : RecyclerView.ViewHolder(b.root) {

        private var boundName: String? = null
        private var lastDays: Int = -1
        private var countUpAnimator: ValueAnimator? = null
        private var revealEndElapsedMs: Long = 0L
        private var revealTargetProgress: Int = 0
        /** Counts the savings up on the first show; null when not running. */
        private var savingsCountUp: Animator? = null
        /** The newest savings (updated every second, also while they count up). */
        private var latestSavings: SavingsSummary? = null

        private fun current(): Addiction? =
            adapterPosition.takeIf { it != RecyclerView.NO_POSITION }?.let { items.getOrNull(it) }

        init {
            fun click(view: View, action: (Addiction) -> Unit) =
                view.setOnClickListener { current()?.let(action) }
            click(b.card) { actions.open(it) }
            b.card.setOnLongClickListener { current()?.let { actions.options(it) }; true }
            b.card.applyPressFeedback(PRESS_SCALE_CARD)
            click(b.priority) { actions.priority(it) }
            click(b.btnRelapse) { actions.relapse(it) }
            b.btnRelapse.applyPressFeedback(PRESS_SCALE_BUTTON)
            b.btnMore.setOnClickListener { current()?.let { showMoreMenu(b.btnMore, it) } }
            b.btnQuick.setOnClickListener { view ->
                val addiction = current() ?: return@setOnClickListener
                (view.tag as? String)?.let { run(it, addiction) }
            }
        }

        /** Full bind: everything that does not change every second, then [refresh]. */
        fun bind(addiction: Addiction) {
            cancelAnimations(snapToFinal = false)
            boundName = null
            lastDays = -1

            b.name.text = addiction.name
            val (label, color) = when (addiction.priority) {
                Addiction.Priority.HIGH -> R.string.high to R.color.red
                Addiction.Priority.MEDIUM -> R.string.medium to R.color.orange
                Addiction.Priority.LOW -> R.string.low to R.color.green
            }
            b.priority.text = context.getString(R.string.priority_dot, context.getString(label))
            b.priority.setTextColor(ResourcesCompat.getColor(context.resources, color, context.theme))

            // Quick access: one action chosen in the display options, between "More" and
            // "Relapse" (also in the menu). Not shown while its feature group is turned off.
            val quick = addiction.display.quickAction?.takeIf { it in CardButtons.QUICK && available(it) }
            b.btnQuick.isVisible = quick != null
            b.btnQuick.tag = quick
            if (quick != null) {
                b.btnQuick.setText(labelOf(quick))
                b.btnQuick.setIconResource(iconOf(quick))
            }
            // A stopped or waiting tracker is started again with the same button.
            b.btnRelapse.setText(
                if (addiction.status == Addiction.Status.Ongoing) R.string.relapse else R.string.track_now
            )
            val firstShow = animatedTrackers.add(addiction.name)
            refresh(addiction, isFirstReveal = firstShow)
        }

        /** Updates the parts that change over time: ring, counter, savings. */
        fun refresh(addiction: Addiction, isFirstReveal: Boolean = false) {
            val now = System.currentTimeMillis()
            b.time.text = context.cardTimeText(addiction, now).keepNumbersWithUnits()

            val summary = if (!context.isFeatureOn(Feature.SAVINGS)) null else addiction.calculateSavings(now)
            val band = summary?.let { context.savingsBand(it) }
            latestSavings = summary
            b.savingsBand.isVisible = band != null
            // A running count-up writes the text itself (and ends with the newest value).
            if (savingsCountUp == null) showBand(band)
            if (isFirstReveal && band != null && context.animationsEnabled()) {
                savingsCountUp = context.animateCountUp(DAY_COUNT_UP_DURATION_MS) { f ->
                    val current = latestSavings ?: return@animateCountUp
                    showBand(context.savingsBand(if (f >= 1f) current else current.scaledForCountUp(f.toDouble())))
                    if (f >= 1f) savingsCountUp = null
                }
            }

            // Ring: number of whole days; it fills up towards the next milestone, or (without
            // milestones) through the current month. Same helpers as the home screen widget.
            val days = addiction.currentAttemptElapsed(now).totalDays.toInt()
            val progress = addiction.streakProgressPerMille(now)
            val dayChangedOnTick = !isFirstReveal && boundName == addiction.name && lastDays >= 0 && days != lastDays
            val previous = lastShown.put(addiction.name, days to progress)
            // Fewer days than shown before, outside a live tick: the attempt started again.
            val restarted = !isFirstReveal && !dayChangedOnTick && previous != null && days < previous.first

            boundName = addiction.name
            lastDays = days
            b.ringLabel.text = context.resources.getQuantityString(R.plurals.days_label, days)

            when {
                restarted && previous != null && context.animationsEnabled() -> {
                    // Calm restart, nothing punishing: the ring runs back to the new value and
                    // the day number counts down, without a pop.
                    countUpAnimator?.cancel()
                    val duration = (RESTART_DURATION_MS * context.animationSpeedFactor()).toLong()
                    revealTargetProgress = progress
                    revealEndElapsedMs = SystemClock.elapsedRealtime() + duration
                    b.ring.setProgressCompat(previous.second, false)
                    b.ring.setProgressCompat(progress, true)
                    b.ringNumber.text = previous.first.toString()
                    countUpAnimator = ValueAnimator.ofInt(previous.first, days).apply {
                        this.duration = duration
                        interpolator = DAY_COUNT_UP_INTERPOLATOR
                        addUpdateListener { b.ringNumber.text = (it.animatedValue as Int).toString() }
                        addListener(object : AnimatorListenerAdapter() {
                            override fun onAnimationEnd(animation: Animator) {
                                if (countUpAnimator === animation) countUpAnimator = null
                            }
                        })
                        start()
                    }
                }
                dayChangedOnTick -> {
                    countUpAnimator?.cancel()
                    countUpAnimator = null
                    revealEndElapsedMs = 0L
                    b.ringNumber.text = days.toString()
                    b.ring.setProgressCompat(progress, false)
                    // Midnight rollover during a live tick: short spring pop on the new day count.
                    b.ringNumber.springPop()
                }
                isFirstReveal && context.animationsEnabled() && (days > 0 || progress > 0) -> {
                    revealTargetProgress = progress
                    val duration = (DAY_COUNT_UP_DURATION_MS * context.animationSpeedFactor()).toLong()
                    revealEndElapsedMs = SystemClock.elapsedRealtime() + duration
                    b.ring.setProgressCompat(0, false)
                    b.ring.setProgressCompat(progress, true)
                    if (days > 0) {
                        b.ringNumber.text = "0"
                        countUpAnimator = ValueAnimator.ofInt(0, days).apply {
                            this.duration = duration
                            interpolator = DAY_COUNT_UP_INTERPOLATOR
                            addUpdateListener { b.ringNumber.text = (it.animatedValue as Int).toString() }
                            addListener(object : AnimatorListenerAdapter() {
                                override fun onAnimationEnd(animation: Animator) {
                                    if (countUpAnimator === animation) countUpAnimator = null
                                }
                            })
                            start()
                        }
                    } else {
                        b.ringNumber.text = "0"
                    }
                }
                else -> {
                    // Preserve an in-flight first-show count-up / ring fill if a 1-second tick arrives early.
                    if (countUpAnimator?.isRunning != true) {
                        b.ringNumber.text = days.toString()
                    }
                    if (SystemClock.elapsedRealtime() < revealEndElapsedMs && context.animationsEnabled()) {
                        if (progress != revealTargetProgress) {
                            revealTargetProgress = progress
                            b.ring.setProgressCompat(progress, true)
                        }
                    } else {
                        b.ring.setProgressCompat(progress, false)
                    }
                }
            }
        }

        private fun showBand(band: SavingsBand?) {
            if (band == null) return
            b.savingsIcon.text = band.icon
            b.savingsMain.text = band.main
            b.savingsDetail.text = band.detail
            b.savingsDetail.isVisible = band.detail != null
        }

        /** Cancels active animations on this card and optionally snaps the day count to its final value. */
        fun cancelAnimations(snapToFinal: Boolean) {
            countUpAnimator?.cancel()
            countUpAnimator = null
            // Ends with the newest savings text (see refresh).
            savingsCountUp?.cancel()
            savingsCountUp = null
            if (snapToFinal && lastDays >= 0) {
                b.ringNumber.text = lastDays.toString()
            }
            // The ring may still be filling up from 0: show its final value right away.
            if (snapToFinal && revealEndElapsedMs > 0L) b.ring.setProgressCompat(revealTargetProgress, false)
            revealEndElapsedMs = 0L
            b.ringNumber.cancelSpringPop()
            b.card.cancelPressFeedback()
            b.btnRelapse.cancelPressFeedback()
        }
    }
}
