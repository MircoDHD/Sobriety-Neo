package com.katiearose.sobriety.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.TextPaint
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import com.google.android.material.color.MaterialColors
import kotlin.math.ceil

/**
 * A tall progress bar with a text inside, for the summary of an entry (Sobriety Neo).
 *
 * The text can lie on the filled and on the empty part at the same time, and no single color can be
 * read on both (white on a light purple bar in the dark theme). So it is drawn twice: in the color
 * for text on the accent color where the bar is filled, in the normal text color everywhere else.
 */
class TimeBarView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private fun px(unit: Int, value: Float) = TypedValue.applyDimension(unit, value, resources.displayMetrics)

    private val accent = MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimary)
    private val onAccent = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnPrimary)
    private val normal = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, Color.GRAY)

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = px(TypedValue.COMPLEX_UNIT_SP, 18f)
        isFakeBoldText = true
    }
    private val radius = px(TypedValue.COMPLEX_UNIT_DIP, 10f)
    private val textMargin = px(TypedValue.COMPLEX_UNIT_DIP, 14f)
    private val outline = Path()
    private val area = RectF()

    private var text = ""
    private var fraction = 0f

    /** Shows [text] and a bar that is filled to [fraction] (0 to 1). */
    fun show(text: String, fraction: Float) {
        this.fraction = fraction.coerceIn(0f, 1f)
        if (text != this.text) {
            this.text = text
            contentDescription = text
        }
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // Grows with the font size of the phone.
        val textHeight = textPaint.fontMetrics.run { descent - ascent }
        val wanted = maxOf(px(TypedValue.COMPLEX_UNIT_DIP, 50f), textHeight + textMargin)
        setMeasuredDimension(getDefaultSize(suggestedMinimumWidth, widthMeasureSpec), resolveSize(ceil(wanted).toInt(), heightMeasureSpec))
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        area.set(0f, 0f, w.toFloat(), h.toFloat())
        outline.reset()
        outline.addRoundRect(area, radius, radius, Path.Direction.CW)
    }

    override fun onDraw(canvas: Canvas) {
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        val filled = width * fraction
        val from = if (rtl) width - filled else 0f
        val to = if (rtl) width.toFloat() else filled

        canvas.save()
        canvas.clipPath(outline)
        fill.color = MaterialColors.compositeARGBWithAlpha(accent, TRACK_ALPHA)
        canvas.drawRect(area, fill)
        drawText(canvas, normal, rtl)
        // The filled part covers the text below it and brings its own.
        canvas.clipRect(from, 0f, to, height.toFloat())
        fill.color = accent
        canvas.drawRect(area, fill)
        drawText(canvas, onAccent, rtl)
        canvas.restore()
    }

    private fun drawText(canvas: Canvas, color: Int, rtl: Boolean) {
        textPaint.color = color
        textPaint.textAlign = if (rtl) Paint.Align.RIGHT else Paint.Align.LEFT
        val baseline = height / 2f - (textPaint.ascent() + textPaint.descent()) / 2f
        canvas.drawText(text, if (rtl) width - textMargin else textMargin, baseline, textPaint)
    }

    private companion object {
        /** The empty part: a light tint of the accent color. */
        const val TRACK_ALPHA = 46
    }
}
