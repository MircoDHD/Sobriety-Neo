package com.katiearose.sobriety.views

import android.animation.ArgbEvaluator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import androidx.core.graphics.ColorUtils
import com.google.android.material.color.MaterialColors
import com.katiearose.sobriety.utils.BREATH_MIN_SCALE
import com.katiearose.sobriety.utils.BreathKind
import com.katiearose.sobriety.utils.BreathState
import com.katiearose.sobriety.utils.BreathStyle
import kotlin.math.min

/**
 * The moving shape of the breathing exercise on Help now (Sobriety Neo).
 *
 * Two shapes (Settings → Help now → shape):
 * - [BreathStyle.RING]: a filled circle that grows while breathing in and shrinks while
 *   breathing out, inside a thin ring that fills up during each phase; the seconds left in the
 *   phase are in the middle.
 * - [BreathStyle.SQUARE]: a rounded square outline with a dot that travels around it once per
 *   cycle (up the left side while breathing in, along the top while holding, down the right side
 *   while breathing out, along the bottom in the pause; rhythms without these phases share the
 *   way in proportion to their length), and a filled square that grows and shrinks.
 *
 * Each phase has its own color (in, hold, out, pause), taken from the theme so it fits light,
 * dark, AMOLED and Material You; the color changes smoothly at the start of a phase. The
 * fragment calls [show] on every frame; null shows the resting state (small, no ring).
 */
class BreathingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var style: BreathStyle = BreathStyle.RING
        set(value) {
            field = value
            invalidate()
        }

    private var state: BreathState? = null
    private var previousKind: BreathKind? = null

    private fun dp(value: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)

    // Phase colors from the theme: in = primary, hold = tertiary, out = a calm teal harmonized
    // with the theme, pause = a muted outline color. Noticeable, but not loud.
    private val colorIn = MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimary)
    private val colorHold = MaterialColors.getColor(this, com.google.android.material.R.attr.colorTertiary, colorIn)
    private val colorOut = MaterialColors.harmonizeWithPrimary(context, Color.rgb(0x7F, 0xCF, 0xC4))
    private val colorPause = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutline, Color.GRAY)
    private val colorTrack = ColorUtils.setAlphaComponent(
        MaterialColors.getColor(this, android.R.attr.textColorPrimary), 0x30
    )
    private val colorText = MaterialColors.getColor(this, android.R.attr.textColorPrimary)
    private val argb = ArgbEvaluator()

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val rect = RectF()
    private val path = Path()
    private val measure = PathMeasure()
    private val point = FloatArray(2)

    /** Shows [newState] (null = resting). */
    fun show(newState: BreathState?) {
        if (newState?.phase?.kind != state?.phase?.kind) previousKind = state?.phase?.kind
        state = newState
        invalidate()
    }

    private fun colorOf(kind: BreathKind?): Int = when (kind) {
        BreathKind.IN, BreathKind.IN_MORE, null -> colorIn
        BreathKind.HOLD -> colorHold
        BreathKind.OUT -> colorOut
        BreathKind.PAUSE -> colorPause
    }

    /** The phase color, blended from the previous phase's color during the first quarter. */
    private fun currentColor(s: BreathState?): Int {
        if (s == null) return colorIn
        val target = colorOf(s.phase.kind)
        val from = previousKind ?: return target
        val t = (s.phaseFraction / COLOR_BLEND_PART).coerceIn(0f, 1f)
        return argb.evaluate(t, colorOf(from), target) as Int
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val size = dp(DEFAULT_SIZE_DP).toInt()
        setMeasuredDimension(resolveSize(MeasureSpec.getSize(widthMeasureSpec), widthMeasureSpec), resolveSize(size, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val s = state
        val cx = width / 2f
        val cy = height / 2f
        val half = min(width, height) / 2f - dp(6f)
        val color = currentColor(s)
        val scale = s?.scale ?: BREATH_MIN_SCALE
        strokePaint.strokeWidth = dp(4f)
        when (style) {
            BreathStyle.RING -> drawRing(canvas, cx, cy, half, color, scale, s)
            BreathStyle.SQUARE -> drawSquare(canvas, cx, cy, half, color, scale, s)
        }
        // Seconds left in the phase, in the middle.
        if (s != null) {
            textPaint.color = colorText
            textPaint.textSize = half * 0.42f
            val y = cy - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(s.secondsLeft.toString(), cx, y, textPaint)
        }
    }

    private fun drawRing(canvas: Canvas, cx: Float, cy: Float, half: Float, color: Int, scale: Float, s: BreathState?) {
        val ringRadius = half
        val maxFill = half - dp(12f)
        // Track and the part of the phase that is done.
        strokePaint.color = colorTrack
        canvas.drawCircle(cx, cy, ringRadius, strokePaint)
        if (s != null) {
            strokePaint.color = color
            rect.set(cx - ringRadius, cy - ringRadius, cx + ringRadius, cy + ringRadius)
            canvas.drawArc(rect, -90f, 360f * s.phaseFraction, false, strokePaint)
        }
        fillPaint.color = ColorUtils.setAlphaComponent(color, FILL_ALPHA)
        canvas.drawCircle(cx, cy, maxFill * scale, fillPaint)
    }

    private fun drawSquare(canvas: Canvas, cx: Float, cy: Float, half: Float, color: Int, scale: Float, s: BreathState?) {
        val side = half * 2f - dp(12f)
        val left = cx - side / 2f
        val top = cy - side / 2f
        val corner = side * 0.12f
        rect.set(left, top, left + side, top + side)
        strokePaint.color = colorTrack
        canvas.drawRoundRect(rect, corner, corner, strokePaint)

        // Filled square that grows and shrinks.
        val inner = (side - dp(36f)) * scale
        fillPaint.color = ColorUtils.setAlphaComponent(color, FILL_ALPHA)
        rect.set(cx - inner / 2f, cy - inner / 2f, cx + inner / 2f, cy + inner / 2f)
        canvas.drawRoundRect(rect, corner * scale, corner * scale, fillPaint)

        if (s == null) return
        // The way follows the rounded outline. It starts in the middle of the bottom left corner
        // and goes up first, so each quarter of it is one side with half a corner on each end
        // (box breathing: one side per phase).
        val right = left + side
        val bottom = top + side
        val d = corner * 2f
        path.reset()
        path.arcTo(RectF(left, bottom - d, left + d, bottom), 135f, 45f, true)
        path.lineTo(left, top + corner)
        path.arcTo(RectF(left, top, left + d, top + d), 180f, 90f, false)
        path.lineTo(right - corner, top)
        path.arcTo(RectF(right - d, top, right, top + d), 270f, 90f, false)
        path.lineTo(right, bottom - corner)
        path.arcTo(RectF(right - d, bottom - d, right, bottom), 0f, 90f, false)
        path.lineTo(left + corner, bottom)
        path.arcTo(RectF(left, bottom - d, left + d, bottom), 90f, 45f, false)
        measure.setPath(path, false)
        val distance = measure.length * s.cycleFraction
        // The done part of the way in the phase color, then the dot.
        val done = Path()
        measure.getSegment(0f, distance, done, true)
        strokePaint.color = color
        canvas.drawPath(done, strokePaint)
        measure.getPosTan(distance, point, null)
        fillPaint.color = color
        canvas.drawCircle(point[0], point[1], dp(8f), fillPaint)
    }

    private companion object {
        const val DEFAULT_SIZE_DP = 190f
        /** Part of a phase during which the color changes from the previous phase's color. */
        const val COLOR_BLEND_PART = 0.25f
        /** The filled shape is see-through, so the seconds stay readable on it. */
        const val FILL_ALPHA = 0x66
    }
}
