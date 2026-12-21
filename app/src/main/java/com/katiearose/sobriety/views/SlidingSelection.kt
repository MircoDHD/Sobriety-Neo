package com.katiearose.sobriety.views

import android.animation.ValueAnimator
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import androidx.annotation.ColorInt
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.isVisible
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.color.MaterialColors
import com.katiearose.sobriety.utils.animationSpeedFactor

/**
 * A selection highlight that slides from one item of a row to the next instead of jumping, for
 * the chips "All / entry …" ([forChips]) and the chart toggle "Per month | Attempts"
 * ([forToggle]) on the statistics screen.
 *
 * How it works: the items themselves get a transparent background, and the row draws them as
 * part of its own background (behind the texts): first a plain shape behind every item (chips
 * only), then the highlight. While moving, the highlight's position, width and corner radii are
 * blended between the old and the new item, so it also fits items of different widths and the
 * different outer corners of the first and last toggle button. The colors are taken from the
 * items before they are made transparent, so the result looks like before when it rests.
 *
 * The slide follows the setting Appearance → Animation speed; with animations turned off in
 * Android the highlight jumps.
 */
class SlidingSelection private constructor(
    private val container: ViewGroup,
    @ColorInt private val highlightColor: Int,
    /** Shape drawn behind every item (null = none). */
    @ColorInt private val itemColor: Int?,
    /** Visible rectangle of an item, in the item's own coordinates. */
    private val visibleRect: (View, RectF) -> Unit,
    /** Corner radii of an item (8 values, like [Path.addRoundRect]), for its visible rectangle. */
    private val cornerRadii: (View, RectF) -> FloatArray
) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val rect = RectF()
    private val background = Background(container.background ?: Color.TRANSPARENT.toDrawable())

    /** The selected item; null = no highlight. */
    private var selected: View? = null

    /** Where the highlight started when it began to move (null = not moving). */
    private var fromRect: RectF? = null
    private var fromRadii: FloatArray? = null
    private var fraction = 1f
    private var animator: ValueAnimator? = null

    init {
        container.background = background
        // Items are added, removed and resized (chips are rebuilt on every refresh).
        container.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> background.invalidateSelf() }
    }

    /**
     * Highlights [item] (a child of the row; null = none). With [animate] the highlight slides
     * there from where it is now.
     */
    fun select(item: View?, animate: Boolean) {
        animator?.cancel()
        val start = selected?.takeIf { animate && it.isLaidOut && it.parent === container }
        if (start == null || item == null || item === start || !ValueAnimator.areAnimatorsEnabled()) {
            selected = item
            fromRect = null
            fromRadii = null
            fraction = 1f
            background.invalidateSelf()
            return
        }
        // Start from the current (maybe still moving) position, so a quick second tap is smooth.
        val startRect = RectF()
        val startRadii = currentShape(startRect) ?: run {
            selected = item
            background.invalidateSelf()
            return
        }
        selected = item
        fromRect = startRect
        fromRadii = startRadii
        fraction = 0f
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = (SLIDE_MS * container.context.animationSpeedFactor()).toLong()
            interpolator = FastOutSlowInInterpolator()
            addUpdateListener {
                fraction = it.animatedValue as Float
                background.invalidateSelf()
            }
            start()
        }
    }

    /** Stops a running slide; the highlight rests on the selected item. */
    fun cancel() {
        animator?.cancel()
        fraction = 1f
        fromRect = null
        fromRadii = null
        background.invalidateSelf()
    }

    /** Visible rectangle of [item] in the row's coordinates; its radii are returned. */
    private fun shapeOf(item: View, out: RectF): FloatArray {
        visibleRect(item, out)
        val radii = cornerRadii(item, out)
        out.offset(item.left.toFloat(), item.top.toFloat())
        return radii
    }

    /** The highlight as it is drawn right now (blended while moving); null if there is none. */
    private fun currentShape(out: RectF): FloatArray? {
        val item = selected?.takeIf { it.parent === container && it.isVisible } ?: return null
        val radii = shapeOf(item, out)
        val from = fromRect
        val fromR = fromRadii
        if (from == null || fromR == null || fraction >= 1f) return radii
        out.set(
            lerp(from.left, out.left), lerp(from.top, out.top),
            lerp(from.right, out.right), lerp(from.bottom, out.bottom)
        )
        return FloatArray(8) { lerp(fromR[it], radii[it]) }
    }

    private fun lerp(a: Float, b: Float) = a + (b - a) * fraction

    private fun drawShapes(canvas: Canvas) {
        itemColor?.let { color ->
            paint.color = color
            for (i in 0 until container.childCount) {
                val child = container.getChildAt(i)
                if (!child.isVisible || child.width == 0) continue
                val radii = shapeOf(child, rect)
                path.reset()
                path.addRoundRect(rect, radii, Path.Direction.CW)
                canvas.drawPath(path, paint)
            }
        }
        val radii = currentShape(rect) ?: return
        paint.color = highlightColor
        path.reset()
        path.addRoundRect(rect, radii, Path.Direction.CW)
        canvas.drawPath(path, paint)
    }

    /** The row's own background plus the item shapes and the highlight on top of it. */
    private inner class Background(private val base: Drawable) : Drawable() {
        override fun draw(canvas: Canvas) {
            base.draw(canvas)
            drawShapes(canvas)
        }

        override fun onBoundsChange(bounds: Rect) {
            base.bounds = bounds
        }

        override fun getOutline(outline: Outline) = base.getOutline(outline)

        override fun getPadding(padding: Rect): Boolean = base.getPadding(padding)

        override fun setAlpha(alpha: Int) {
            base.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            base.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    companion object {
        /** Length of one slide at speed "medium". */
        private const val SLIDE_MS = 280L

        private val CHECKED = intArrayOf(android.R.attr.state_enabled, android.R.attr.state_checked)
        private val UNCHECKED = intArrayOf(android.R.attr.state_enabled)

        /**
         * For a row of choice chips. Call [prepareChip] for every chip that is added, then
         * [select] the checked one.
         */
        fun forChips(group: ChipGroup, template: Chip): SlidingSelection {
            // Material's choice chip draws an opaque "surface" layer (colorSurface) under its
            // see-through background color. Our chip style leaves the surface out; the row draws
            // both blended into one color, so the chips look like before.
            val surface = MaterialColors.getColor(group, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT)
            val colors = template.chipBackgroundColor
            fun blended(state: IntArray): Int {
                val color = colors?.getColorForState(state, colors.defaultColor) ?: Color.TRANSPARENT
                return ColorUtils.compositeColors(color, surface)
            }
            return SlidingSelection(
                group,
                highlightColor = blended(CHECKED),
                itemColor = blended(UNCHECKED),
                visibleRect = { item, out ->
                    // The chip's shape is only chipMinHeight tall, centered in the view (the view
                    // is taller to give a 48 dp touch target).
                    val shapeHeight = ((item as? Chip)?.chipMinHeight ?: item.height.toFloat()).coerceAtMost(item.height.toFloat())
                    val top = (item.height - shapeHeight) / 2f
                    out.set(0f, top, item.width.toFloat(), top + shapeHeight)
                },
                cornerRadii = { item, out ->
                    val bounds = RectF(0f, 0f, out.width(), out.height())
                    val r = ((item as? Chip)?.shapeAppearanceModel?.topLeftCornerSize?.getCornerSize(bounds)
                        ?: (out.height() / 2f)).coerceAtMost(out.height() / 2f)
                    FloatArray(8) { r }
                }
            )
        }

        /**
         * Makes a chip see-through, so the row can draw its shape and the sliding highlight.
         * The chip must use the style Widget.Sobriety.StatisticsChip (no surface layer).
         */
        fun prepareChip(chip: Chip) {
            chip.chipBackgroundColor = ColorStateList.valueOf(Color.TRANSPARENT)
        }

        /**
         * For a [MaterialButtonToggleGroup] with single selection. The buttons keep their
         * outline; only their checked fill is drawn by the row. Call [select] with the checked
         * button.
         */
        fun forToggle(group: MaterialButtonToggleGroup, @ColorInt fallbackColor: Int): SlidingSelection {
            val first = group.getChildAt(0) as MaterialButton
            val tint = first.backgroundTintList
            val checkedColor = tint?.getColorForState(CHECKED, Color.TRANSPARENT) ?: Color.TRANSPARENT
            val uncheckedColor = tint?.getColorForState(UNCHECKED, Color.TRANSPARENT) ?: Color.TRANSPARENT
            // Use the theme's fallback if the style has no own fill for the checked state.
            val highlight = if (checkedColor == uncheckedColor || Color.alpha(checkedColor) == 0) fallbackColor else checkedColor
            for (i in 0 until group.childCount) {
                (group.getChildAt(i) as? MaterialButton)?.backgroundTintList = ColorStateList.valueOf(uncheckedColor)
            }
            return SlidingSelection(
                group,
                highlightColor = highlight,
                itemColor = null,
                visibleRect = { item, out ->
                    val button = item as? MaterialButton
                    out.set(0f, (button?.insetTop ?: 0).toFloat(), item.width.toFloat(), (item.height - (button?.insetBottom ?: 0)).toFloat())
                },
                cornerRadii = { item, out ->
                    val shape = (item as? MaterialButton)?.shapeAppearanceModel
                    if (shape == null) FloatArray(8) { out.height() / 2f }
                    else {
                        // The group gives the outer buttons round outer corners and the inner
                        // corners a small radius; the highlight copies that per corner.
                        val bounds = RectF(0f, 0f, out.width(), out.height())
                        val tl = shape.topLeftCornerSize.getCornerSize(bounds)
                        val tr = shape.topRightCornerSize.getCornerSize(bounds)
                        val br = shape.bottomRightCornerSize.getCornerSize(bounds)
                        val bl = shape.bottomLeftCornerSize.getCornerSize(bounds)
                        floatArrayOf(tl, tl, tr, tr, br, br, bl, bl)
                    }
                }
            )
        }
    }
}
