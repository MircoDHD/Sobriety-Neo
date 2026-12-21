package com.katiearose.sobriety.views

import android.animation.ValueAnimator
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import androidx.core.graphics.drawable.toDrawable
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.shape.MaterialShapeDrawable
import com.google.android.material.shape.ShapeAppearanceModel
import com.katiearose.sobriety.utils.animationSpeedFactor
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * The highlight ("pill") behind the selected item of the bottom bar, drawn by us instead of by
 * Material, so that it can glide from one item to the next instead of jumping:
 *
 * - A tap on an item lets it glide there with a small overshoot ([animateTo]).
 * - While a finger swipes between the sections, it follows the pager exactly ([jumpTo] with a
 *   fractional position: 1.4 means 40 % of the way from item 1 to item 2).
 *
 * How it works: Material's own indicator stays switched on but is made transparent. That keeps
 * the item layout, the label positions and the indicator-shaped touch ripple exactly as they
 * were. Our pill copies the size, shape and color of Material's indicator and is painted as the
 * last layer of the bar's background, i.e. behind the icons. The bar's own background (the
 * rounded "pill" bar with its contour) is kept and drawn first.
 *
 * The glide follows the setting Appearance → Animation speed. With animations turned off in
 * Android, [animateTo] jumps straight to the target.
 */
class SlidingNavIndicator(private val nav: BottomNavigationView) {

    /** The moving highlight; its bounds are set in [update]. */
    private val pill = MaterialShapeDrawable(
        nav.itemActiveIndicatorShapeAppearance
            ?: ShapeAppearanceModel.builder().setAllCornerSizes(ShapeAppearanceModel.PILL).build()
    ).apply {
        fillColor = nav.itemActiveIndicatorColor
    }

    private val background = PillBackground(nav.background ?: Color.TRANSPARENT.toDrawable(), pill)

    /** Where the pill is, in item indices; fractional while it moves between two items. */
    private var position = 0f

    private var animator: ValueAnimator? = null

    private val tmpRect = Rect()

    init {
        // Material keeps drawing its own (now invisible) indicator, including its touch ripple.
        nav.itemActiveIndicatorColor = ColorStateList.valueOf(Color.TRANSPARENT)
        nav.background = background
        // Items are (re)laid out after the menu changes, a rotation or a size change: place the
        // pill again on the item centers of the new layout.
        nav.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> update() }
    }

    /** True while a tap-started glide is running. */
    val isAnimating: Boolean get() = animator?.isRunning == true

    /** Puts the pill at [newPosition] (may be fractional) without animation. */
    fun jumpTo(newPosition: Float) {
        animator?.cancel()
        position = newPosition
        update()
    }

    /** Glides the pill from where it is now to item [index] (a short spring-like overshoot). */
    fun animateTo(index: Int) {
        animator?.cancel()
        val target = index.toFloat()
        if (!ValueAnimator.areAnimatorsEnabled() || position == target || !nav.isLaidOut) {
            jumpTo(target)
            return
        }
        animator = ValueAnimator.ofFloat(position, target).apply {
            duration = (GLIDE_MS * nav.context.animationSpeedFactor()).toLong()
            interpolator = OvershootInterpolator(GLIDE_OVERSHOOT)
            addUpdateListener {
                position = it.animatedValue as Float
                update()
            }
            start()
        }
    }

    /** Stops a running glide where it is (e.g. when the finger takes over). */
    fun cancel() {
        animator?.cancel()
    }

    /**
     * Places the pill for the current [position]: between the icon centers of the two items
     * around it. Positions slightly outside the item range (the overshoot at the first or last
     * item) are extrapolated from the nearest pair of items.
     */
    private fun update() {
        val menuView = nav.getChildAt(0) as? ViewGroup
        val count = menuView?.childCount ?: 0
        if (menuView == null || count == 0 || !nav.isLaidOut) {
            pill.setBounds(0, 0, 0, 0)
            background.invalidateSelf()
            return
        }
        val first = floor(position).toInt().coerceIn(0, (count - 2).coerceAtLeast(0))
        val fraction = position - first
        val (ax, ay) = iconCenter(menuView.getChildAt(first))
        val (bx, by) = if (count > 1) iconCenter(menuView.getChildAt(first + 1)) else ax to ay
        val cx = ax + (bx - ax) * fraction
        val cy = ay + (by - ay) * fraction
        val halfWidth = nav.itemActiveIndicatorWidth / 2f
        val halfHeight = nav.itemActiveIndicatorHeight / 2f
        pill.setBounds(
            (cx - halfWidth).roundToInt(), (cy - halfHeight).roundToInt(),
            (cx + halfWidth).roundToInt(), (cy + halfHeight).roundToInt()
        )
        background.invalidateSelf()
    }

    /**
     * Center of the icon of an item, in the coordinates of the bar. Material centers its
     * indicator on the icon, so the pill does the same. Layout positions only: the little
     * "pop" scale animation of the icon does not move the pill.
     */
    private fun iconCenter(item: View): Pair<Float, Float> {
        val icon = item.findViewById<View>(com.google.android.material.R.id.navigation_bar_item_icon_view) ?: item
        tmpRect.set(0, 0, icon.width, icon.height)
        nav.offsetDescendantRectToMyCoords(icon, tmpRect)
        return tmpRect.exactCenterX() to tmpRect.exactCenterY()
    }

    /**
     * The bar's background: its original drawable plus the pill on top. The outline (used for
     * the shadow and the rounded clipping of the bar) comes from the original drawable.
     */
    private class PillBackground(private val base: Drawable, private val pill: Drawable) : Drawable() {
        override fun draw(canvas: Canvas) {
            base.draw(canvas)
            pill.draw(canvas)
        }

        override fun onBoundsChange(bounds: Rect) {
            base.bounds = bounds
        }

        override fun getOutline(outline: Outline) = base.getOutline(outline)

        override fun getPadding(padding: Rect): Boolean = base.getPadding(padding)

        override fun setAlpha(alpha: Int) {
            base.alpha = alpha
            pill.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            base.colorFilter = colorFilter
            pill.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private companion object {
        /** Length of a tap-started glide (speed "medium"; 200 / 400 ms for short / long). */
        const val GLIDE_MS = 300L

        /** How far the pill swings past the target before it settles (a few percent). */
        const val GLIDE_OVERSHOOT = 1.4f
    }
}
