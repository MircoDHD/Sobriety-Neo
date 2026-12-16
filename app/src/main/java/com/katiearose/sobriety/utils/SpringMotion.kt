package com.katiearose.sobriety.utils

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.graphics.Canvas
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.widget.EdgeEffect
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import androidx.recyclerview.widget.RecyclerView
import java.lang.ref.WeakReference
import java.util.WeakHashMap

/*
 * Physics-based "Flexible Feedback" and "Fluid Motion" helpers (ColorOS-17-inspired) for
 * Sobriety Neo: tactile press feedback, elastic RecyclerView overscroll, spring icon/number pops,
 * and API-21-safe haptics.
 *
 * Every animation respects [animationsEnabled] and snaps straight to its resting state when
 * system animations are disabled. All running springs/animators cancel on view detach and via
 * explicit cleanup calls in onPause / onDestroyView so nothing runs or leaks off-screen.
 */

/** Pressed scale for cards, tiles and list rows (ColorOS 17 measurement). */
const val PRESS_SCALE_CARD = 0.965f

/** Pressed scale for small round buttons, FABs and action buttons (ColorOS 17 measurement). */
const val PRESS_SCALE_BUTTON = 0.92f

/** Quick press-down duration before the release spring takes over. */
private const val PRESS_DOWN_DURATION_MS = 140L

/** Slightly underdamped release spring: subtle ~1.02 overshoot back to resting scale. */
private const val PRESS_RELEASE_DAMPING = 0.5f
private const val PRESS_RELEASE_STIFFNESS = 400f

/** Fraction of vertical overscroll pull translated to the RecyclerView (~30 %). */
private const val OVERSCROLL_RESISTANCE = 0.30f

/** Hard cap on vertical elastic overscroll translation (~100 dp). */
private const val OVERSCROLL_MAX_DP = 100f

/**
 * Maximum fraction of the RecyclerView height used by overscroll so short landscape viewports do
 * not push items halfway off screen; on portrait phones (height ~600-800 dp) 25 % exceeds 100 dp
 * so portrait phone behaviour stays unchanged.
 */
private const val OVERSCROLL_MAX_HEIGHT_FRACTION = 0.25f

/** Critically damped return spring for elastic overscroll (smooth settle, no oscillation). */
private const val OVERSCROLL_SPRING_DAMPING = 1.0f
private const val OVERSCROLL_SPRING_STIFFNESS = 260f

/** Scales fling absorb velocity into a gentle proportional bounce without leaving the screen. */
private const val OVERSCROLL_FLING_VELOCITY_FACTOR = 0.45f
private const val OVERSCROLL_FLING_MAX_VELOCITY_SCALE = 24f

/** Spring parameters for bottom bar icon pops and midnight day-rollover pops. */
const val NAV_POP_DAMPING = 0.45f
const val NAV_POP_STIFFNESS = 500f

/** Initial scale velocity (scale units / s) producing a smooth ~1.15 peak pop from 1.0. */
private const val SPRING_POP_VELOCITY = 6.0f

// Weak references so controllers are owned strictly by the View's own listeners (no leaks, and no
// custom XML tag id required).
private val pressControllers = WeakHashMap<View, WeakReference<PressController>>()
private val activeSpringPops = WeakHashMap<View, WeakReference<SpringPopState>>()

/**
 * Adds tactile press feedback to this view: scales down quickly to [pressedScale] on
 * [MotionEvent.ACTION_DOWN] and springs back to 1.0 on [MotionEvent.ACTION_UP] /
 * [MotionEvent.ACTION_CANCEL].
 *
 * Clicks, long clicks, ripples and parent scrolling stay untouched. Respects [animationsEnabled].
 */
@SuppressLint("ClickableViewAccessibility")
fun View.applyPressFeedback(pressedScale: Float = PRESS_SCALE_CARD) {
    pressControllers.remove(this)?.get()?.detach(this)
    val controller = PressController(pressedScale)
    pressControllers[this] = WeakReference(controller)
    setOnTouchListener(controller)
    addOnAttachStateChangeListener(controller)
}

/**
 * Cancels any running press-down animator or release spring on this view.
 *
 * @param resetScale true to restore neutral 1.0 scale immediately, false when another scale
 *   animation (such as [pop] or [springPop]) is taking over from the current scale.
 */
fun View.cancelPressFeedback(resetScale: Boolean = true) {
    pressControllers[this]?.get()?.cancel(this, resetScale)
}

private class PressController(
    private val pressedScale: Float
) : View.OnTouchListener, View.OnAttachStateChangeListener {

    private var downAnimator: ValueAnimator? = null
    private var springX: SpringAnimation? = null
    private var springY: SpringAnimation? = null
    private var pressed = false

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouch(v: View, event: MotionEvent): Boolean {
        if (!v.isEnabled) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!v.context.animationsEnabled()) return false
                pressed = true
                cancelSprings()
                downAnimator?.cancel()
                downAnimator = ValueAnimator.ofFloat(v.scaleX, pressedScale).apply {
                    duration = PRESS_DOWN_DURATION_MS
                    interpolator = FAST_OUT_SLOW_IN
                    addUpdateListener {
                        val s = it.animatedValue as Float
                        v.scaleX = s
                        v.scaleY = s
                    }
                    addListener(object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) {
                            if (downAnimator === animation) downAnimator = null
                        }
                    })
                    start()
                }
                // Clickable/long-clickable views must return false so clicks, long clicks and
                // ripples keep working. Non-clickable decorative cards (tiles, badges, Help cards)
                // need true on ACTION_DOWN only so the parent delivers UP/CANCEL; scrollable
                // parents still intercept drags normally and dispatch ACTION_CANCEL.
                return !v.isClickable && !v.isLongClickable
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val wasPressed = pressed
                pressed = false
                downAnimator?.cancel()
                downAnimator = null
                if (!wasPressed && v.scaleX == 1f && v.scaleY == 1f) return false
                if (!v.context.animationsEnabled()) {
                    cancelSprings()
                    v.scaleX = 1f
                    v.scaleY = 1f
                    return false
                }
                startReleaseSpring(v)
                return false
            }
        }
        return false
    }

    override fun onViewAttachedToWindow(v: View) = Unit

    override fun onViewDetachedFromWindow(v: View) {
        cancel(v, resetScale = true)
    }

    fun cancel(v: View, resetScale: Boolean) {
        pressed = false
        downAnimator?.cancel()
        downAnimator = null
        cancelSprings()
        if (resetScale) {
            v.scaleX = 1f
            v.scaleY = 1f
        }
    }

    fun detach(v: View) {
        cancel(v, resetScale = true)
        v.removeOnAttachStateChangeListener(this)
    }

    private fun startReleaseSpring(v: View) {
        cancelSprings()
        springX = createReleaseSpring(v, DynamicAnimation.SCALE_X, v.scaleX) { springX = null }
        springY = createReleaseSpring(v, DynamicAnimation.SCALE_Y, v.scaleY) { springY = null }
        springX?.start()
        springY?.start()
    }

    private fun createReleaseSpring(
        v: View,
        property: DynamicAnimation.ViewProperty,
        startValue: Float,
        onFinished: () -> Unit
    ): SpringAnimation = SpringAnimation(v, property, 1f).apply {
        spring = SpringForce(1f)
            .setDampingRatio(PRESS_RELEASE_DAMPING)
            .setStiffness(PRESS_RELEASE_STIFFNESS)
        setStartValue(startValue)
        addEndListener { _, _, _, _ -> onFinished() }
    }

    private fun cancelSprings() {
        springX?.cancel()
        springX = null
        springY?.cancel()
        springY = null
    }
}

/**
 * Spring-based "pop" impulse: launches from 1.0 with an initial upward scale velocity and bounces
 * smoothly back to 1.0 using a [SpringAnimation]. Skipped immediately when animations are disabled.
 */
fun View.springPop(
    dampingRatio: Float = NAV_POP_DAMPING,
    stiffness: Float = NAV_POP_STIFFNESS,
    velocity: Float = SPRING_POP_VELOCITY
) {
    cancelSpringPop()
    cancelPressFeedback(resetScale = false)
    animate().withEndAction(null).cancel()
    scaleX = 1f
    scaleY = 1f
    if (!context.animationsEnabled()) return

    val state = SpringPopState(this, dampingRatio, stiffness, velocity)
    activeSpringPops[this] = WeakReference(state)
    state.start(this)
}

/** Cancels a running [springPop] on this view and restores neutral 1.0 scale. */
fun View.cancelSpringPop() {
    activeSpringPops.remove(this)?.get()?.cancel(this)
    scaleX = 1f
    scaleY = 1f
}

private class SpringPopState(
    view: View,
    dampingRatio: Float,
    stiffness: Float,
    velocity: Float
) : View.OnAttachStateChangeListener {

    private var remaining = 2
    private var cancelled = false

    private val springX = SpringAnimation(view, DynamicAnimation.SCALE_X, 1f).apply {
        spring = SpringForce(1f).setDampingRatio(dampingRatio).setStiffness(stiffness)
        setStartValue(1f)
        setStartVelocity(velocity)
        addEndListener { _, _, _, _ -> onOneEnded(view) }
    }

    private val springY = SpringAnimation(view, DynamicAnimation.SCALE_Y, 1f).apply {
        spring = SpringForce(1f).setDampingRatio(dampingRatio).setStiffness(stiffness)
        setStartValue(1f)
        setStartVelocity(velocity)
        addEndListener { _, _, _, _ -> onOneEnded(view) }
    }

    fun start(view: View) {
        view.addOnAttachStateChangeListener(this)
        springX.start()
        springY.start()
    }

    fun cancel(view: View) {
        if (cancelled) return
        cancelled = true
        view.removeOnAttachStateChangeListener(this)
        springX.cancel()
        springY.cancel()
        view.scaleX = 1f
        view.scaleY = 1f
    }

    override fun onViewAttachedToWindow(v: View) = Unit

    override fun onViewDetachedFromWindow(v: View) {
        activeSpringPops.remove(v)
        cancel(v)
    }

    private fun onOneEnded(view: View) {
        remaining--
        if (remaining <= 0 && !cancelled) {
            cancelled = true
            view.removeOnAttachStateChangeListener(this)
            if (activeSpringPops[view]?.get() === this) activeSpringPops.remove(view)
        }
    }
}

/**
 * Installs [ElasticEdgeEffectFactory] on this [RecyclerView] so pulling or flinging past the top
 * or bottom moves the items elastically instead of drawing the platform glow / stretch.
 */
fun RecyclerView.applyElasticOverscroll(): ElasticEdgeEffectFactory {
    (edgeEffectFactory as? ElasticEdgeEffectFactory)?.let { return it }
    val factory = ElasticEdgeEffectFactory(this)
    edgeEffectFactory = factory
    return factory
}

/**
 * True while the items are moved by the elastic overscroll (pulled or springing back). Lists that
 * update their items regularly (the counters, every second) skip that update meanwhile: the
 * RecyclerView item animator would otherwise animate the moved items back to 0 during the pull.
 */
fun RecyclerView.isElasticallyStretched(): Boolean =
    (edgeEffectFactory as? ElasticEdgeEffectFactory)?.isStretched == true

/** Stops a running elastic overscroll and puts the items back in place immediately. */
fun RecyclerView.resetElasticOverscroll() {
    (edgeEffectFactory as? ElasticEdgeEffectFactory)?.reset()
}

/**
 * [RecyclerView.EdgeEffectFactory] with ColorOS-17-style elastic overscroll: pulling past an end
 * moves the ITEMS (their translationY) at ~30 % resistance, capped at ~100 dp; on release they
 * settle back with a critically damped spring; a fling into an end gives a small bounce.
 *
 * Why the items and not the RecyclerView itself: moving the RecyclerView shifts the coordinates
 * of the next touch events, which RecyclerView does not expect; holding the finger still then
 * made the list jitter. The items do not take part in touch handling.
 *
 * LayoutManager-agnostic: translates all attached child views directly (via childCount /
 * getChildAt and attach/detach listeners) rather than assuming a single-column LinearLayoutManager,
 * so multi-column GridLayoutManager rows move together cleanly.
 *
 * One signed offset is shared by both ends (positive = items moved down after pulling at the
 * top), so a pull that turns around passes smoothly through 0; each [EdgeEffect] only reports
 * itself as active while the offset is on its side.
 */
class ElasticEdgeEffectFactory(private val recyclerView: RecyclerView) : RecyclerView.EdgeEffectFactory() {

    /** Current elastic offset in px (positive: items moved down). */
    private var offset = 0f

    private val springValue = FloatValueHolder()
    private val spring = SpringAnimation(springValue).apply {
        spring = SpringForce(0f)
            .setDampingRatio(OVERSCROLL_SPRING_DAMPING)
            .setStiffness(OVERSCROLL_SPRING_STIFFNESS)
        addUpdateListener { _, value, _ -> setOffset(value) }
        addEndListener { _, _, _, _ -> setOffset(0f) }
    }

    init {
        // Items that appear while the list is stretched (or are reused) get the current offset.
        recyclerView.addOnChildAttachStateChangeListener(object : RecyclerView.OnChildAttachStateChangeListener {
            override fun onChildViewAttachedToWindow(view: View) {
                if (offset != 0f) view.translationY = offset
            }
            override fun onChildViewDetachedFromWindow(view: View) {
                if (offset != 0f) view.translationY = 0f
            }
        })
    }

    /** True while the items are moved (pulled, or the spring is bringing them back). */
    val isStretched: Boolean get() = offset != 0f || spring.isRunning

    private fun maxPx(): Float {
        val capPx = OVERSCROLL_MAX_DP * recyclerView.resources.displayMetrics.density
        val heightCap = recyclerView.height * OVERSCROLL_MAX_HEIGHT_FRACTION
        return if (heightCap > 0f) minOf(capPx, heightCap) else capPx
    }

    /** Moves all visible items to [value]; only touches them while there is (or was) an offset. */
    private fun setOffset(value: Float) {
        if (value == offset && value == 0f) return
        offset = value
        for (i in 0 until recyclerView.childCount) recyclerView.getChildAt(i)?.translationY = value
    }

    /** Stops a running spring and puts the items back in place immediately. */
    fun reset() {
        if (spring.isRunning) spring.cancel()
        setOffset(0f)
    }

    /** Lets the offset spring back to 0, starting with [velocity] (px / s). */
    private fun springBack(velocity: Float) {
        if (!recyclerView.context.animationsEnabled()) return reset()
        if (spring.isRunning) spring.cancel()
        springValue.value = offset
        spring.setStartValue(offset)
        spring.setStartVelocity(velocity)
        spring.start()
    }

    override fun createEdgeEffect(view: RecyclerView, direction: Int): EdgeEffect {
        val sign = when (direction) {
            DIRECTION_TOP -> 1f
            DIRECTION_BOTTOM -> -1f
            else -> return super.createEdgeEffect(view, direction)
        }
        return ElasticEdgeEffect(sign)
    }

    private inner class ElasticEdgeEffect(private val sign: Float) : EdgeEffect(recyclerView.context) {

        /** Applies a pull of [deltaDistance] (fraction of the height, > 0 = into this edge). */
        private fun pull(deltaDistance: Float): Float {
            if (!recyclerView.context.animationsEnabled() || recyclerView.height <= 0) {
                reset()
                return 0f
            }
            if (spring.isRunning) spring.cancel()
            // Cancel any in-flight staggered enter animations so they do not overwrite translationY
            // while the user is actively pulling the list.
            if (offset == 0f) recyclerView.cancelStaggeredEnter()
            val resistanceHeight = recyclerView.height * OVERSCROLL_RESISTANCE
            val before = offset
            // Signed and continuous: turning around passes through 0 without a jump.
            val after = (offset + sign * deltaDistance * resistanceHeight).coerceIn(-maxPx(), maxPx())
            setOffset(after)
            return if (resistanceHeight > 0f) sign * (after - before) / resistanceHeight else 0f
        }

        override fun onPull(deltaDistance: Float) {
            pull(deltaDistance)
        }

        override fun onPull(deltaDistance: Float, displacement: Float) {
            pull(deltaDistance)
        }

        // API 31+: RecyclerView 1.3 asks how much of a pull was used, so pulling back first
        // unwinds the stretch before the list scrolls. Never calls super: no platform stretch.
        override fun onPullDistance(deltaDistance: Float, displacement: Float): Float {
            if (deltaDistance < 0f) {
                // Pulling back: only as far as the stretch on this side goes.
                val onThisSide = (sign * offset).coerceAtLeast(0f)
                val resistanceHeight = recyclerView.height * OVERSCROLL_RESISTANCE
                if (onThisSide <= 0f || resistanceHeight <= 0f) return 0f
                val limited = deltaDistance.coerceAtLeast(-onThisSide / resistanceHeight)
                return pull(limited)
            }
            return pull(deltaDistance)
        }

        override fun getDistance(): Float {
            val max = maxPx()
            return if (max <= 0f) 0f else ((sign * offset) / max).coerceIn(0f, 1f)
        }

        override fun onRelease() {
            // Called on every move while not finished: do not restart a spring that is already
            // bringing the items back, and ignore an offset on the other side.
            if (sign * offset <= 0f || spring.isRunning) return
            springBack(0f)
        }

        override fun onAbsorb(velocity: Int) {
            val maxVelocity = maxPx() * OVERSCROLL_FLING_MAX_VELOCITY_SCALE
            springBack(sign * (velocity * OVERSCROLL_FLING_VELOCITY_FACTOR).coerceAtMost(maxVelocity))
        }

        override fun draw(canvas: Canvas): Boolean = false

        /** Only this side counts: a stretch at the other end does not keep this edge busy. */
        override fun isFinished(): Boolean = sign * offset <= 0f

        override fun finish() {
            if (sign * offset > 0f) reset()
        }
    }
}

/** Light tactile tick (API 21+ [HapticFeedbackConstants.CLOCK_TICK]). */
fun View.hapticTick() {
    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
}

/** Confirmation haptic: [HapticFeedbackConstants.CONFIRM] on API 30+, [HapticFeedbackConstants.VIRTUAL_KEY] below. */
fun View.hapticConfirm() {
    val feedback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        HapticFeedbackConstants.CONFIRM
    } else {
        HapticFeedbackConstants.VIRTUAL_KEY
    }
    performHapticFeedback(feedback)
}
