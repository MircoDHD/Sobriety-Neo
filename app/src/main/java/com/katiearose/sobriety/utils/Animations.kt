package com.katiearose.sobriety.utils

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.core.view.OneShotPreDrawListener
import androidx.core.view.doOnPreDraw
import androidx.core.view.isVisible
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import com.katiearose.sobriety.R
import kotlin.math.abs
import kotlin.math.sin

/*
 * Reusable UI animations for Sobriety Neo.
 *
 * Every helper checks [animationsEnabled] first and jumps straight to the final state when the
 * user has disabled animations in Android's system or accessibility settings. Durations stay short
 * (150-400 ms, breathing excepted), easing follows Material motion, and callers cancel active
 * animations in onPause / onDestroyView so nothing runs or leaks off-screen.
 */

/** Material standard easing for entrances, fades and layout transitions. */
val FAST_OUT_SLOW_IN: TimeInterpolator = FastOutSlowInInterpolator()

/** Gentle overshoot used only for small tactile "pop" effects. */
private val OVERSHOOT: TimeInterpolator = OvershootInterpolator(2.0f)

/** Smooth easing for the slow breathing circle. */
private val ACCELERATE_DECELERATE: TimeInterpolator = AccelerateDecelerateInterpolator()

private val LINEAR: TimeInterpolator = LinearInterpolator()

/** Cap on stagger steps so long lists or wide grids finish entering promptly. */
const val MAX_STAGGER_STEPS = 8

private const val SECTION_MIN_SCALE = 0.965f
private const val SECTION_PARALLAX = 0.06f
private const val POP_UP_DURATION_MS = 110L
private const val POP_SETTLE_DURATION_MS = 180L
private const val CROSSFADE_OUT_MS = 90L
private const val CROSSFADE_IN_MS = 160L
private const val HIGHLIGHT_RISE_MS = 120L
private const val HIGHLIGHT_FALL_MS = 280L
private const val HIGHLIGHT_TINT_RATIO = 0.25f

/**
 * Whether animations should play: false when the user turned animations off in Android
 * (animator duration scale 0, e.g. Accessibility -> Remove animations).
 */
fun Context.animationsEnabled(): Boolean = ValueAnimator.areAnimatorsEnabled()

/** Key of the setting Appearance → Animation speed ("short", "medium" or "long"). */
const val PREF_ANIMATION_SPEED = "animation_speed"

/**
 * Factor for the durations of the animations that follow the setting Appearance → Animation
 * speed (growing chart bars, gliding and sliding highlights, numbers that count up, the ring
 * after a relapse, …): short 2/3, medium 1 (default), long 4/3. Android's own animation scale
 * still applies on top of it. Older, very short effects (press feedback, pops) keep their timing.
 */
fun Context.animationSpeedFactor(): Float = when (getSharedPref().getString(PREF_ANIMATION_SPEED, "medium")) {
    "short" -> 2f / 3f
    "long" -> 4f / 3f
    else -> 1f
}

/**
 * Subtle section transition for the main [ViewPager2]: the incoming page softens in along a
 * gentle quadratic curve from 0.965 to 1.0 with slight opposing parallax. Resets immediately
 * when animations are disabled.
 */
fun sectionPageTransformer(): ViewPager2.PageTransformer = ViewPager2.PageTransformer { page, position ->
    if (!page.context.animationsEnabled()) {
        page.alpha = 1f
        page.scaleX = 1f
        page.scaleY = 1f
        page.translationX = 0f
        return@PageTransformer
    }
    if (position <= -1f || position >= 1f) {
        page.alpha = 0f
        page.scaleX = 1f
        page.scaleY = 1f
        page.translationX = 0f
    } else {
        val absPos = abs(position)
        // Ease-out curve keeps the page bright and calm near center and softens fade at the edges.
        val smooth = (1f - absPos * absPos).coerceIn(0f, 1f)
        val scale = SECTION_MIN_SCALE + (1f - SECTION_MIN_SCALE) * smooth
        page.scaleX = scale
        page.scaleY = scale
        page.alpha = smooth
        // Slight opposing horizontal drift creates gentle depth without harsh overlap.
        val direction = if (page.layoutDirection == View.LAYOUT_DIRECTION_RTL) -1f else 1f
        page.translationX = -position * page.width * SECTION_PARALLAX * direction
    }
}

/**
 * Short tactile pop: scales up to [peakScale] and settles back to 1.0 with slight overshoot.
 * Skipped immediately when animations are disabled.
 */
fun View.pop(peakScale: Float = 1.15f, startDelay: Long = 0L) {
    cancelPressFeedback(resetScale = false)
    animate().withEndAction(null).cancel()
    scaleX = 1f
    scaleY = 1f
    if (!context.animationsEnabled()) return
    animate()
        .scaleX(peakScale)
        .scaleY(peakScale)
        .setStartDelay(startDelay)
        .setDuration(POP_UP_DURATION_MS)
        .setInterpolator(FAST_OUT_SLOW_IN)
        .withEndAction {
            if (!isAttachedToWindow) {
                scaleX = 1f
                scaleY = 1f
                return@withEndAction
            }
            animate()
                .scaleX(1f)
                .scaleY(1f)
                .setStartDelay(0L)
                .setDuration(POP_SETTLE_DURATION_MS)
                .setInterpolator(OVERSHOOT)
                .withEndAction(null)
                .start()
        }
        .start()
}

/** Cancels a running [pop] and restores neutral scale without touching alpha. */
fun View.cancelPop() {
    cancelPressFeedback(resetScale = false)
    animate().withEndAction(null).cancel()
    scaleX = 1f
    scaleY = 1f
}

/**
 * Spring-pops the icon of the bottom navigation item at [index] by walking the menu view's children.
 */
fun BottomNavigationView.popItemIcon(index: Int) {
    val menuView = getChildAt(0) as? ViewGroup ?: return
    val itemView = menuView.getChildAt(index) ?: return
    val icon = itemView.findViewById<View>(com.google.android.material.R.id.navigation_bar_item_icon_view) ?: itemView
    icon.springPop(dampingRatio = NAV_POP_DAMPING, stiffness = NAV_POP_STIFFNESS)
}

/** Cancels any running spring pop animation on the bottom navigation item icons. */
fun BottomNavigationView.cancelItemAnimations() {
    val menuView = getChildAt(0) as? ViewGroup ?: return
    for (i in 0 until menuView.childCount) {
        val itemView = menuView.getChildAt(i) ?: continue
        val icon = itemView.findViewById<View>(com.google.android.material.R.id.navigation_bar_item_icon_view) ?: itemView
        icon.cancelSpringPop()
    }
}

/**
 * Staggers a list of views into view with a fade and optional upward slide / subtle scale.
 * Jumps straight to the resting state when animations are disabled.
 */
fun staggerEnterViews(
    views: List<View>,
    slideOffsetDp: Float = 18f,
    startScale: Float = 1f,
    durationMs: Long = 240L,
    staggerMs: Long = 35L
) {
    if (views.isEmpty()) return
    val context = views.first().context
    if (!context.animationsEnabled()) {
        views.forEach { it.cancelEnter() }
        return
    }
    val offsetPx = slideOffsetDp * context.resources.displayMetrics.density
    views.forEachIndexed { index, view ->
        view.cancelEnterAnimator()
        view.alpha = 0f
        view.translationY = offsetPx
        view.scaleX = startScale
        view.scaleY = startScale
        // Own ValueAnimator instead of view.animate(): RecyclerView's item animator cancels
        // view.animate() whenever an item changes (the counters change every second), which
        // froze the cards half transparent. This animator is not touched by it.
        val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            startDelay = minOf(index, MAX_STAGGER_STEPS) * staggerMs
            duration = durationMs
            interpolator = FAST_OUT_SLOW_IN
            addUpdateListener {
                val f = it.animatedValue as Float
                view.alpha = f
                view.translationY = offsetPx * (1f - f)
                val sc = startScale + (1f - startScale) * f
                view.scaleX = sc
                view.scaleY = sc
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (view.getTag(R.id.tag_enter_animator) === animation) view.setTag(R.id.tag_enter_animator, null)
                }
            })
        }
        view.setTag(R.id.tag_enter_animator, animator)
        animator.start()
    }
}

/** Cancels the enter animator of [staggerEnterViews] on this view (leaves the values as they are). */
private fun View.cancelEnterAnimator() {
    (getTag(R.id.tag_enter_animator) as? Animator)?.cancel()
    setTag(R.id.tag_enter_animator, null)
    animate().withEndAction(null).cancel()
}

/** Cancels a running enter animation on this view and restores its resting alpha, offset and scale. */
fun View.cancelEnter() {
    cancelPressFeedback(resetScale = false)
    cancelSpringPop()
    cancelEnterAnimator()
    alpha = 1f
    translationY = 0f
    scaleX = 1f
    scaleY = 1f
}

/**
 * Schedules a staggered slide-up + fade-in for the currently laid-out children of this
 * [RecyclerView] right before the next frame is drawn. Works generically with any
 * [RecyclerView.LayoutManager] (linear, grid, staggered grid) by sorting laid-out children in
 * visual reading order (top to bottom, start to end respecting RTL). Returns the pre-draw
 * listener so the caller can cancel it in onPause / onDestroyView if layout has not drawn yet.
 */
fun RecyclerView.runStaggeredEnter(
    slideOffsetDp: Float = 18f,
    durationMs: Long = 240L,
    staggerMs: Long = 35L
): OneShotPreDrawListener? {
    if (!context.animationsEnabled()) return null
    return doOnPreDraw {
        if (!isAttachedToWindow) return@doOnPreDraw
        val isRtl = layoutDirection == View.LAYOUT_DIRECTION_RTL
        // Sort visually (row by row, start to end) rather than relying on RecyclerView's raw child
        // index order, which can differ from visual order in grids or after recycling.
        val children = (0 until childCount)
            .mapNotNull { getChildAt(it) }
            .sortedWith(compareBy<View> { it.top }.thenBy { if (isRtl) -it.right else it.left })
        staggerEnterViews(children, slideOffsetDp = slideOffsetDp, durationMs = durationMs, staggerMs = staggerMs)
    }
}

/** Cancels a pending or running staggered enter on this [RecyclerView] and resets its visible children. */
fun RecyclerView.cancelStaggeredEnter(pending: OneShotPreDrawListener? = null) {
    pending?.removeListener()
    for (i in 0 until childCount) {
        getChildAt(i)?.cancelEnter()
    }
}

/**
 * Ensures recycled [RecyclerView] item views never enter the pool with a mid-animation alpha,
 * offset or scale if the user scrolls while an enter animation is still running.
 */
fun RecyclerView.resetAnimationsOnChildDetach(): RecyclerView.OnChildAttachStateChangeListener {
    val listener = object : RecyclerView.OnChildAttachStateChangeListener {
        override fun onChildViewAttachedToWindow(view: View) = Unit
        override fun onChildViewDetachedFromWindow(view: View) {
            if (view.alpha != 1f || view.translationY != 0f || view.scaleX != 1f || view.scaleY != 1f) {
                view.cancelEnter()
            }
        }
    }
    addOnChildAttachStateChangeListener(listener)
    return listener
}

/**
 * Shrinks [fab] when scrolling down and extends it when scrolling up (or at the top of the list).
 * Skips the shrink/extend animation when animations are disabled.
 */
fun RecyclerView.bindShrinkOnScroll(fab: ExtendedFloatingActionButton): RecyclerView.OnScrollListener {
    // Small dead zone prevents accidental jitter from tiny finger movements.
    val threshold = (4 * resources.displayMetrics.density).toInt().coerceAtLeast(1)
    val listener = object : RecyclerView.OnScrollListener() {
        override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
            if (dy > threshold && fab.isExtended) {
                if (fab.context.animationsEnabled()) fab.shrink() else fab.isExtended = false
            } else if ((dy < -threshold || !recyclerView.canScrollVertically(-1)) && !fab.isExtended) {
                if (fab.context.animationsEnabled()) fab.extend() else fab.isExtended = true
            }
        }
    }
    addOnScrollListener(listener)
    return listener
}

/** Extends this FAB if currently shrunk, respecting [animationsEnabled]. */
fun ExtendedFloatingActionButton.extendIfNeeded() {
    if (isExtended) return
    if (context.animationsEnabled()) extend() else isExtended = true
}

/**
 * Cross-fades this [TextView] to [newText]. Does nothing if the text is unchanged; sets the text
 * immediately when animations are disabled.
 */
fun TextView.crossFadeText(newText: CharSequence) {
    if (text.toString() == newText.toString()) {
        cancelFade()
        return
    }
    animate().withEndAction(null).cancel()
    if (!context.animationsEnabled()) {
        alpha = 1f
        text = newText
        return
    }
    animate()
        .alpha(0f)
        .setStartDelay(0L)
        .setDuration(CROSSFADE_OUT_MS)
        .setInterpolator(FAST_OUT_SLOW_IN)
        .withEndAction {
            text = newText
            if (!isAttachedToWindow) {
                alpha = 1f
                return@withEndAction
            }
            animate()
                .alpha(1f)
                .setStartDelay(0L)
                .setDuration(CROSSFADE_IN_MS)
                .setInterpolator(FAST_OUT_SLOW_IN)
                .withEndAction(null)
                .start()
        }
        .start()
}

/** Makes this view visible with a short fade-in (or immediately when animations are disabled). */
fun View.fadeIn(durationMs: Long = 220L) {
    animate().withEndAction(null).cancel()
    visibility = View.VISIBLE
    if (!context.animationsEnabled()) {
        alpha = 1f
        return
    }
    alpha = 0f
    animate()
        .alpha(1f)
        .setStartDelay(0L)
        .setDuration(durationMs)
        .setInterpolator(FAST_OUT_SLOW_IN)
        .withEndAction(null)
        .start()
}

/** Fades this view out and sets it to [View.GONE] (or hides immediately when animations are disabled). */
fun View.fadeOutToGone(durationMs: Long = 160L) {
    animate().withEndAction(null).cancel()
    if (visibility == View.GONE) return
    if (!context.animationsEnabled()) {
        alpha = 1f
        visibility = View.GONE
        return
    }
    animate()
        .alpha(0f)
        .setStartDelay(0L)
        .setDuration(durationMs)
        .setInterpolator(FAST_OUT_SLOW_IN)
        .withEndAction {
            visibility = View.GONE
            alpha = 1f
        }
        .start()
}

/** Cancels a running fade or cross-fade on this view and restores full alpha. */
fun View.cancelFade() {
    animate().withEndAction(null).cancel()
    alpha = 1f
}

/**
 * Briefly tints this card towards the theme's primary color and fades back to its original
 * background [android.content.res.ColorStateList]. Restores the original background on end or
 * cancel. Returns null when animations are disabled.
 */
fun MaterialCardView.highlightBriefly(): Animator? {
    if (!context.animationsEnabled()) return null
    val originalColors = cardBackgroundColor
    val baseColor = originalColors.defaultColor
    val accentColor = MaterialColors.getColor(this, R.attr.colorPrimary, baseColor)
    if (accentColor == baseColor) return null

    fun applyTint(ratio: Float) {
        setCardBackgroundColor(ColorUtils.blendARGB(baseColor, accentColor, ratio))
    }

    val rise = ValueAnimator.ofFloat(0f, HIGHLIGHT_TINT_RATIO).apply {
        duration = HIGHLIGHT_RISE_MS
        interpolator = FAST_OUT_SLOW_IN
        addUpdateListener { applyTint(it.animatedValue as Float) }
    }
    val fall = ValueAnimator.ofFloat(HIGHLIGHT_TINT_RATIO, 0f).apply {
        duration = HIGHLIGHT_FALL_MS
        interpolator = FAST_OUT_SLOW_IN
        addUpdateListener { applyTint(it.animatedValue as Float) }
    }
    var restored = false
    fun restore() {
        if (!restored) {
            restored = true
            setCardBackgroundColor(originalColors)
        }
    }
    return AnimatorSet().apply {
        playSequentially(rise, fall)
        addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) = restore()
            override fun onAnimationCancel(animation: Animator) = restore()
        })
        start()
    }
}

/**
 * Smoothly scales this view from its current scale to [targetScale] over [durationMs].
 * Jumps straight to [targetScale] and returns null when animations are disabled.
 */
fun View.animateScaleTo(
    targetScale: Float,
    durationMs: Long,
    interpolator: TimeInterpolator = ACCELERATE_DECELERATE
): Animator? {
    if (!context.animationsEnabled()) {
        scaleX = targetScale
        scaleY = targetScale
        return null
    }
    return ValueAnimator.ofFloat(scaleX, targetScale).apply {
        duration = durationMs
        this.interpolator = interpolator
        addUpdateListener {
            val s = it.animatedValue as Float
            scaleX = s
            scaleY = s
        }
        start()
    }
}

/**
 * Gently pulses this view around [baseScale] by ±[amplitude] (one full sine cycle over
 * [durationMs]) so it starts and ends seamlessly at [baseScale]. Jumps straight to [baseScale]
 * and returns null when animations are disabled.
 */
fun View.animateGentlePulse(baseScale: Float, amplitude: Float, durationMs: Long): Animator? {
    if (!context.animationsEnabled()) {
        scaleX = baseScale
        scaleY = baseScale
        return null
    }
    return ValueAnimator.ofFloat(0f, (2.0 * Math.PI).toFloat()).apply {
        duration = durationMs
        interpolator = LINEAR
        addUpdateListener {
            val angle = (it.animatedValue as Float).toDouble()
            val s = baseScale * (1f + amplitude * sin(angle).toFloat())
            scaleX = s
            scaleY = s
        }
        addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                scaleX = baseScale
                scaleY = baseScale
            }
            override fun onAnimationCancel(animation: Animator) {
                scaleX = baseScale
                scaleY = baseScale
            }
        })
        start()
    }
}

/** Length of a count-up (numbers in the statistics tiles, savings, check-in streak) at speed "medium". */
const val COUNT_UP_MS = 600L

private val COUNT_UP_INTERPOLATOR: TimeInterpolator = DecelerateInterpolator(1.6f)

/**
 * Counts a value up: calls [onFrame] with a fraction from 0 to 1 over [durationMs] (times the
 * setting Animation speed), fast at first and slowing down at the end. The caller turns the
 * fraction into its text, e.g. `(target * f).roundToInt()`.
 *
 * Cancelling the returned animator jumps to the end: [onFrame] is always called with 1 at the
 * end, also on cancel. When animations are turned off, [onFrame] is called with 1 right away and
 * null is returned.
 */
fun Context.animateCountUp(durationMs: Long = COUNT_UP_MS, startDelay: Long = 0L, onFrame: (Float) -> Unit): ValueAnimator? {
    if (!animationsEnabled()) {
        onFrame(1f)
        return null
    }
    onFrame(0f)
    return ValueAnimator.ofFloat(0f, 1f).apply {
        duration = (durationMs * animationSpeedFactor()).toLong()
        this.startDelay = (startDelay * animationSpeedFactor()).toLong()
        interpolator = COUNT_UP_INTERPOLATOR
        addUpdateListener { onFrame(it.animatedValue as Float) }
        addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) = onFrame(1f)
        })
        start()
    }
}

/** Distance and length (speed "medium") of [slideInFrom]. */
private const val SLIDE_IN_DP = 28f
private const val SLIDE_IN_MS = 240L

/**
 * Lets this view, which already has its new content, slide in a short way with a fade: the next
 * page of something (e.g. a month of a calendar) with [forward] = true from the end side, the
 * previous one from the start side. Shows it right away when animations are turned off.
 */
fun View.slideInFrom(forward: Boolean) {
    cancelSlideIn()
    if (!context.animationsEnabled()) return
    val towardsEnd = forward == (layoutDirection != View.LAYOUT_DIRECTION_RTL)
    translationX = SLIDE_IN_DP * resources.displayMetrics.density * if (towardsEnd) 1f else -1f
    alpha = 0f
    animate()
        .translationX(0f)
        .alpha(1f)
        .setStartDelay(0L)
        .setDuration((SLIDE_IN_MS * context.animationSpeedFactor()).toLong())
        .setInterpolator(FAST_OUT_SLOW_IN)
        .withEndAction(null)
        .start()
}

/** Cancels a running [slideInFrom] and puts the view in place. */
fun View.cancelSlideIn() {
    animate().withEndAction(null).cancel()
    translationX = 0f
    alpha = 1f
}

private const val GENTLE_FLOAT_PERIOD_MS = 3600L
private const val GENTLE_FLOAT_DP = 4f

/**
 * Lets an empty-state hint ("No entries yet" and the like) float up and down very slightly, so
 * the page does not look frozen. Turn it on only while the page is visible (onResume) and off
 * again in onPause: it runs until it is turned off. [on] = false stops it and puts the view back
 * in place. Does nothing when animations are turned off in Android.
 */
fun View.setGentleFloat(on: Boolean) {
    val running = getTag(R.id.tag_gentle_float) as? Animator
    if (on && isVisible && running == null && context.animationsEnabled()) {
        val amplitude = GENTLE_FLOAT_DP * resources.displayMetrics.density
        val animator = ValueAnimator.ofFloat(0f, (2.0 * Math.PI).toFloat()).apply {
            duration = GENTLE_FLOAT_PERIOD_MS
            interpolator = LINEAR
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener { translationY = -amplitude * sin((it.animatedValue as Float).toDouble()).toFloat() }
        }
        setTag(R.id.tag_gentle_float, animator)
        animator.start()
    } else if ((!on || !isVisible) && running != null) {
        setTag(R.id.tag_gentle_float, null)
        running.cancel()
        translationY = 0f
    }
}

