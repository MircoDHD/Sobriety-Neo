package com.katiearose.sobriety.views

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.absoluteValue

/**
 * Wrapper for a view that scrolls sideways (for example a row of chips) inside a page of a
 * ViewPager2 (Sobriety Neo, sections of the new main screen).
 *
 * Without it a sideways swipe on the row always switches the page. With it, the row scrolls as
 * long as it can still scroll in that direction; at its end the swipe goes to the pager again.
 * The wrapped view must be the only child.
 */
class NestedScrollableHost @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var startX = 0f
    private var startY = 0f

    private val child: View? get() = if (childCount > 0) getChildAt(0) else null

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        handle(e)
        return super.onInterceptTouchEvent(e)
    }

    private fun handle(e: MotionEvent) {
        val child = child ?: return
        when (e.action) {
            MotionEvent.ACTION_DOWN -> {
                startX = e.x
                startY = e.y
                // Keep the touch until it is clear which way it goes.
                parent.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.x - startX
                val dy = e.y - startY
                if (dx.absoluteValue < touchSlop && dy.absoluteValue < touchSlop) return
                if (dy.absoluteValue > dx.absoluteValue) {
                    // Vertical: let the page scroll up and down.
                    parent.requestDisallowInterceptTouchEvent(false)
                } else {
                    // Sideways: the row scrolls if it can still move that way, else the pager.
                    // A finger moving left (dx < 0) scrolls the content to the right.
                    parent.requestDisallowInterceptTouchEvent(child.canScrollHorizontally(if (dx < 0) 1 else -1))
                }
            }
        }
    }
}
