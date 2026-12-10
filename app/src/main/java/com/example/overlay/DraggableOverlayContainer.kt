package com.example.overlay

import android.content.Context
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Pure geometry and gesture threshold helpers for overlay dragging, edge snapping,
 * and fling-to-collapse detection.
 */
object OverlayDragBoundsHelper {

    fun clampPosition(
        x: Int,
        y: Int,
        viewWidth: Int,
        viewHeight: Int,
        screenWidth: Int,
        screenHeight: Int
    ): Pair<Int, Int> {
        val safeW = viewWidth.coerceAtLeast(48)
        val safeH = viewHeight.coerceAtLeast(48)
        val maxX = (screenWidth - safeW).coerceAtLeast(0)
        val maxY = (screenHeight - safeH).coerceAtLeast(0)
        return x.coerceIn(0, maxX) to y.coerceIn(0, maxY)
    }

    fun snapToNearestEdge(
        x: Int,
        y: Int,
        viewWidth: Int,
        viewHeight: Int,
        screenWidth: Int,
        screenHeight: Int,
        velocityX: Float = 0f,
        edgeMarginPx: Int = 24
    ): Pair<Int, Int> {
        val safeW = viewWidth.coerceAtLeast(48)
        val safeH = viewHeight.coerceAtLeast(48)
        val maxX = (screenWidth - safeW - edgeMarginPx).coerceAtLeast(edgeMarginPx)
        val maxY = (screenHeight - safeH - edgeMarginPx).coerceAtLeast(edgeMarginPx)

        val snapLeft = when {
            velocityX < -600f -> true
            velocityX > 600f -> false
            else -> (x + safeW / 2) < (screenWidth / 2)
        }

        val targetX = if (snapLeft) edgeMarginPx.coerceAtMost(maxX) else maxX
        val targetY = y.coerceIn(edgeMarginPx, maxY)
        return targetX to targetY
    }

    fun shouldCollapseOnFling(
        dx: Float,
        dy: Float,
        velocityX: Float,
        velocityY: Float
    ): Boolean {
        val isDownwardFling = velocityY > 750f && dy > 45f && abs(velocityY) >= abs(velocityX) * 0.75f
        return isDownwardFling
    }
}

/**
 * Dedicated touch & gesture-detector container for the floating overlay bubble/panel.
 *
 * Uses screen-space coordinates (`rawX`, `rawY`) with Android's [GestureDetector] so:
 * - Taps pass cleanly to Compose child buttons when movement is under touch slop.
 * - Drags past touch slop intercept the gesture and smoothly reposition the WindowManager overlay.
 * - Downward flings and long-press gestures trigger collapse to the minimized bubble state.
 */
class DraggableOverlayContainer(context: Context) : FrameLayout(context) {

    var isDragEnabled: Boolean = true
    var dragSlopMultiplier: Float = 1.0f

    var onDragStart: (() -> Unit)? = null
    var onDragMove: ((dx: Int, dy: Int) -> Unit)? = null
    var onDragEnd: ((wasFling: Boolean, velocityX: Float, velocityY: Float) -> Unit)? = null
    var onCollapseGesture: ((reason: String) -> Unit)? = null
    var onLongPressGesture: (() -> Unit)? = null
    var onBackKeyPressed: (() -> Boolean)? = null

    private var downRawX = 0f
    private var downRawY = 0f
    private var isDragging = false
    private var flingDetected = false
    private var lastVelocityX = 0f
    private var lastVelocityY = 0f

    private val baseTouchSlop = ViewConfiguration.get(context).scaledTouchSlop.coerceAtLeast(10)

    private val gestureListener = object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean = true

        override fun onLongPress(e: MotionEvent) {
            if (!isDragEnabled || isDragging) return
            try {
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            } catch (_: Exception) {}
            onLongPressGesture?.invoke()
        }

        override fun onFling(
            e1: MotionEvent?,
            e2: MotionEvent,
            velocityX: Float,
            velocityY: Float
        ): Boolean {
            flingDetected = true
            lastVelocityX = velocityX
            lastVelocityY = velocityY

            val startX = e1?.x ?: downRawX
            val startY = e1?.y ?: downRawY
            val dx = e2.x - startX
            val dy = e2.y - startY

            if (OverlayDragBoundsHelper.shouldCollapseOnFling(dx, dy, velocityX, velocityY)) {
                onCollapseGesture?.invoke("FLING_DOWN")
            }
            return true
        }
    }

    private val gestureDetector = GestureDetector(context, gestureListener).apply {
        setIsLongpressEnabled(true)
    }

    private fun forwardToGestureDetector(ev: MotionEvent) {
        val screenEvent = MotionEvent.obtain(ev)
        try {
            screenEvent.setLocation(ev.rawX, ev.rawY)
            gestureDetector.onTouchEvent(screenEvent)
        } finally {
            screenEvent.recycle()
        }
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (!isDragEnabled) return false

        forwardToGestureDetector(ev)

        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = ev.rawX
                downRawY = ev.rawY
                isDragging = false
                flingDetected = false
                lastVelocityX = 0f
                lastVelocityY = 0f
                // Never intercept ACTION_DOWN so child Compose buttons receive normal clicks
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = ev.rawX - downRawX
                val dy = ev.rawY - downRawY
                val effectiveSlop = baseTouchSlop * dragSlopMultiplier.coerceAtLeast(1.0f)
                if (hypot(dx.toDouble(), dy.toDouble()) > effectiveSlop) {
                    isDragging = true
                    onDragStart?.invoke()
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isDragging = false
            }
        }
        return false
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (!isDragEnabled) return super.onTouchEvent(ev)

        forwardToGestureDetector(ev)

        when (ev.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                if (isDragging) {
                    val dx = (ev.rawX - downRawX).toInt()
                    val dy = (ev.rawY - downRawY).toInt()
                    onDragMove?.invoke(dx, dy)
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (isDragging) {
                    isDragging = false
                    onDragEnd?.invoke(flingDetected, lastVelocityX, lastVelocityY)
                    return true
                }
            }
        }
        return super.onTouchEvent(ev)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if ((event.keyCode == KeyEvent.KEYCODE_BACK || event.keyCode == KeyEvent.KEYCODE_ESCAPE) &&
            event.action == KeyEvent.ACTION_UP &&
            !event.isCanceled
        ) {
            if (onBackKeyPressed?.invoke() == true) {
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }
}
