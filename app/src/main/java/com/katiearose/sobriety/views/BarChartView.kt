package com.katiearose.sobriety.views

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import com.google.android.material.color.MaterialColors
import com.katiearose.sobriety.utils.animationSpeedFactor
import kotlin.math.max
import kotlin.math.min

/**
 * A small, dependency-free bar chart for the Statistics screen (Sobriety Neo).
 *
 * Usage: `chart.setData(listOf("Jan" to 2f, "Feb" to 0f, ...))`. Every bar gets its label below
 * and its value above. Colors come from the current theme (colorPrimary / text color), so it
 * works in light, dark and AMOLED mode.
 *
 * `setData(..., animate = true)` lets the bars grow from the bottom one after another (left to
 * right, a short delay between them, a small overshoot at the top); each value fades in once its
 * bar is mostly up. Used when the user switches the chart or the tracker. The whole wave takes at
 * most 0.5 / 0.75 / 1 s (setting Animation speed: short / medium / long). With animations turned
 * off in Android the bars appear at once.
 */
class BarChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var data: List<Pair<String, Float>> = emptyList()
    private var valueFormatter: (Float) -> String = { if (it == it.toInt().toFloat()) it.toInt().toString() else "%.1f".format(it) }

    private fun dp(value: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)

    private fun sp(value: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics)

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = MaterialColors.getColor(this@BarChartView, com.katiearose.sobriety.R.attr.colorPrimary)
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = MaterialColors.getColor(this@BarChartView, android.R.attr.textColorPrimary)
        textSize = sp(11f)
        textAlign = Paint.Align.CENTER
    }
    /** Alpha of the theme's text color (it may be slightly transparent); values fade up to it. */
    private val textAlpha = textPaint.alpha
    private val rect = RectF()

    /** Runs the grow animation; null when none is running. */
    private var animator: ValueAnimator? = null

    /** Milliseconds into the grow animation; null = no animation, every bar at full height. */
    private var elapsedMs: Float? = null

    /** Delay between two neighbouring bars in the running animation. */
    private var staggerMs = 0f

    /** Growth time of one bar in the running animation (depends on the speed setting). */
    private var growMs = GROW_MS

    private val growInterpolator = OvershootInterpolator(GROW_OVERSHOOT)

    /**
     * Sets the bars (label, value) and redraws. [formatter] formats the value above a bar.
     * [animate] lets the bars grow from the bottom one after another (see the class comment).
     */
    fun setData(bars: List<Pair<String, Float>>, formatter: ((Float) -> String)? = null, animate: Boolean = false) {
        data = bars
        if (formatter != null) valueFormatter = formatter
        contentDescription = bars.joinToString(", ") { "${it.first}: ${valueFormatter(it.second)}" }
        animator?.cancel()
        if (animate && bars.isNotEmpty() && ValueAnimator.areAnimatorsEnabled()) startGrow(bars.size)
        invalidate()
    }

    /**
     * Starts the grow animation for [count] bars. The whole wave is kept short: with many bars
     * the delay between two bars gets smaller (at most [MAX_STAGGER_TOTAL_MS] in total). All
     * times are multiplied with the speed setting ([animationSpeedFactor]).
     */
    private fun startGrow(count: Int) {
        val factor = context.animationSpeedFactor()
        growMs = GROW_MS * factor
        staggerMs = if (count > 1) min(STAGGER_MS, MAX_STAGGER_TOTAL_MS / (count - 1)) * factor else 0f
        val total = growMs + staggerMs * (count - 1)
        elapsedMs = 0f
        animator = ValueAnimator.ofFloat(0f, total).apply {
            duration = total.toLong()
            interpolator = LinearInterpolator()
            addUpdateListener {
                elapsedMs = it.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                // Also called on cancel: the bars are then shown at full height.
                override fun onAnimationEnd(animation: Animator) {
                    if (animator === animation) {
                        animator = null
                        elapsedMs = null
                        invalidate()
                    }
                }
            })
            start()
        }
    }

    /** How far bar [index] is in its own part of the animation, 0..1 (1 = done or no animation). */
    private fun barTime(index: Int): Float {
        val elapsed = elapsedMs ?: return 1f
        return ((elapsed - index * staggerMs) / growMs).coerceIn(0f, 1f)
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val height = resolveSize(dp(160f).toInt(), heightMeasureSpec)
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), height)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (data.isEmpty()) return
        val labelHeight = sp(16f)
        val valueHeight = sp(14f)
        val chartTop = paddingTop + valueHeight
        val chartBottom = height - paddingBottom - labelHeight
        val chartHeight = max(chartBottom - chartTop, 1f)
        val slot = (width - paddingLeft - paddingRight).toFloat() / data.size
        val barWidth = slot * 0.6f
        val maxValue = max(data.maxOf { it.second }, 1f)
        // Labels are thinned out when there are too many bars for the width.
        val labelEvery = max(1, (data.size * sp(28f) / width).toInt() + 1)

        data.forEachIndexed { index, (label, value) ->
            val centerX = paddingLeft + slot * index + slot / 2
            val t = barTime(index)
            val barHeight = chartHeight * (value / maxValue) * growInterpolator.getInterpolation(t)
            if (barHeight > 0f) {
                rect.set(centerX - barWidth / 2, chartBottom - barHeight, centerX + barWidth / 2, chartBottom)
                canvas.drawRoundRect(rect, dp(3f), dp(3f), barPaint)
            }
            // The value fades in during the last part of its bar's growth.
            val valueAlpha = ((t - VALUE_FADE_START) / (1f - VALUE_FADE_START)).coerceIn(0f, 1f)
            if (value > 0f && valueAlpha > 0f) {
                textPaint.alpha = (textAlpha * valueAlpha).toInt()
                canvas.drawText(valueFormatter(value), centerX, chartBottom - barHeight - dp(3f), textPaint)
                textPaint.alpha = textAlpha
            }
            if (index % labelEvery == 0) canvas.drawText(label, centerX, height - paddingBottom - dp(3f), textPaint)
        }
    }

    private companion object {
        /** How long one bar takes to grow (speed "medium"). */
        const val GROW_MS = 320f

        /** Delay between two neighbouring bars ("one after another", speed "medium"). */
        const val STAGGER_MS = 40f

        /**
         * Upper limit for the sum of all delays (speed "medium"), so the whole wave never takes
         * longer than GROW_MS + this = 0.75 s, also with 12 or 15 bars.
         */
        const val MAX_STAGGER_TOTAL_MS = 430f

        /** A small overshoot (about 2 %) at the top, so the bars settle softly. */
        const val GROW_OVERSHOOT = 0.8f

        /** Part of a bar's growth after which its value starts to fade in. */
        const val VALUE_FADE_START = 0.6f
    }
}
