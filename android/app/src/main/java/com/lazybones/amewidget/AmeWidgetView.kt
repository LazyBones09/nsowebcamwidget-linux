package com.lazybones.amewidget

import android.content.Context
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.ImageView
import kotlin.math.hypot

/**
 * The floating Ame window's content. Touch handling:
 *  - quick tap            -> [Listener.onTap] (headpat)
 *  - drag with one finger -> move the widget
 *  - pinch with two       -> resize the widget
 */
class AmeWidgetView(context: Context, private val listener: Listener) : FrameLayout(context) {

    interface Listener {
        /** [fx], [fy] are the tap position as a 0..1 fraction of the widget. */
        fun onTap(fx: Float, fy: Float)
        fun onMove(dx: Int, dy: Int)
        fun onMoveEnd()
        fun onScaleBy(factor: Float)
        fun onScaleEnd()
    }

    val image = ImageView(context).apply { scaleType = ImageView.ScaleType.FIT_CENTER }

    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var dragging = false
    private var multiTouch = false

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                listener.onScaleBy(detector.scaleFactor)
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                listener.onScaleEnd()
            }
        }
    )

    init {
        addView(image, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.rawX
                downY = e.rawY
                lastX = e.rawX
                lastY = e.rawY
                dragging = false
                multiTouch = false
            }
            MotionEvent.ACTION_POINTER_DOWN -> multiTouch = true
            MotionEvent.ACTION_MOVE -> {
                if (!multiTouch && e.pointerCount == 1) {
                    if (!dragging && hypot(e.rawX - downX, e.rawY - downY) > slop) dragging = true
                    if (dragging) {
                        val dx = (e.rawX - lastX).toInt()
                        val dy = (e.rawY - lastY).toInt()
                        if (dx != 0 || dy != 0) {
                            listener.onMove(dx, dy)
                            lastX += dx
                            lastY += dy
                        }
                    }
                }
            }
            MotionEvent.ACTION_UP -> {
                if (dragging) {
                    listener.onMoveEnd()
                } else if (!multiTouch && width > 0 && height > 0) {
                    listener.onTap(e.x / width, e.y / height)
                }
                dragging = false
            }
            MotionEvent.ACTION_CANCEL -> {
                if (dragging) listener.onMoveEnd()
                dragging = false
            }
        }
        return true
    }
}
