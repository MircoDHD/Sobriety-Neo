package com.katiearose.sobriety.views

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import kotlin.math.absoluteValue

/**
 * Wrapper around the section pager of the new main screen (Sobriety Neo) that adds a dead zone to
 * the left / right swipe between sections.
 *
 * ViewPager2 on its own starts switching the section as soon as the finger has moved a few pixels
 * sideways (the system "touch slop"), no matter how far it moved up or down. So scrolling a list
 * up or down with a slight sideways drift often moved to the next section. This host first decides
 * which way a gesture goes and only then lets the pager take it:
 * - **Vertical** as soon as the finger moved more than the touch slop up or down and at least as
 *   much vertically as sideways. The pager stays out of this gesture until the finger is lifted.
 * - **Horizontal** only after the finger moved [DEAD_ZONE_FACTOR] times the touch slop sideways
 *   and clearly more sideways than up or down ([HORIZONTAL_RATIO], about 34° at most).
 *
 * How: while the gesture is undecided (or vertical), the pager's inner RecyclerView is asked not
 * to intercept touches ([RecyclerView.requestDisallowInterceptTouchEvent]). The flag is cleared by
 * Android on every new touch, so it is set again for each gesture. Once the gesture is horizontal
 * the flag is lifted and the pager starts its swipe from the original touch point, so nothing
 * jumps. No reflection on private fields (those would break with R8 in release builds).
 *
 * Content that scrolls sideways inside a section ([NestedScrollableHost], e.g. the statistics
 * chips) keeps working: when it asked to keep the touch, a horizontal gesture stays with it.
 *
 * The [ViewPager2] must be the only child.
 */
class SectionSwipeHost @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    private enum class Direction { UNDECIDED, VERTICAL, HORIZONTAL }

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val deadZone = touchSlop * DEAD_ZONE_FACTOR
    private var startX = 0f
    private var startY = 0f
    private var direction = Direction.HORIZONTAL

    /** True while a view inside a section asked to keep the touch (e.g. a sideways chip row). */
    private var childKeepsTouch = false

    /** True while this host itself changes the flag, so it is not taken for a child's request. */
    private var settingOwnFlag = false

    /** The RecyclerView inside ViewPager2 that does the actual swiping. */
    private val pagerList: RecyclerView?
        get() = (getChildAt(0) as? ViewPager2)?.getChildAt(0) as? RecyclerView

    override fun requestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {
        // Requests coming up from views inside the sections pass through here.
        if (!settingOwnFlag) childKeepsTouch = disallowIntercept
        super.requestDisallowInterceptTouchEvent(disallowIntercept)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val list = pagerList ?: return super.dispatchTouchEvent(ev)
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = ev.x
                startY = ev.y
                childKeepsTouch = false
                // The pager list notes the start point (and resets its flags) in this dispatch.
                val handled = super.dispatchTouchEvent(ev)
                if (list.scrollState == RecyclerView.SCROLL_STATE_IDLE) {
                    direction = Direction.UNDECIDED
                    blockPager(list, true)
                } else {
                    // The pager is still moving: a touch catches it, as usual.
                    direction = Direction.HORIZONTAL
                }
                return handled
            }
            MotionEvent.ACTION_MOVE -> {
                if (direction == Direction.UNDECIDED) {
                    val dx = (ev.x - startX).absoluteValue
                    val dy = (ev.y - startY).absoluteValue
                    if (dy > touchSlop && dy >= dx) {
                        direction = Direction.VERTICAL
                    } else if (dx > deadZone && dx > dy * HORIZONTAL_RATIO) {
                        direction = Direction.HORIZONTAL
                        if (!childKeepsTouch) blockPager(list, false)
                    }
                }
                // A view inside may have lifted the flag (NestedScrollableHost does that for
                // vertical moves); keep the pager out of undecided and vertical gestures.
                if (direction != Direction.HORIZONTAL) blockPager(list, true)
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun blockPager(list: RecyclerView, block: Boolean) {
        settingOwnFlag = true
        list.requestDisallowInterceptTouchEvent(block)
        settingOwnFlag = false
    }

    private companion object {
        /** Sideways distance before a section swipe starts, in multiples of the touch slop. */
        const val DEAD_ZONE_FACTOR = 3

        /** A section swipe needs this many times more sideways than vertical movement. */
        const val HORIZONTAL_RATIO = 1.5f
    }
}
