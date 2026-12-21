package com.vittix.drishtivnc.input

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Maps Android mouse button flags and scroll axes to RFB pointer masks.
 * RFB buttons: 1 = left, 2 = middle, 3 = right, 4/5 = vertical wheel, 6/7 = horizontal wheel.
 */
object MouseInputMapper {
    // Android MotionEvent.BUTTON_* values (pinned by InputInstrumentedTest).
    const val ANDROID_BUTTON_PRIMARY = 1
    const val ANDROID_BUTTON_SECONDARY = 2
    const val ANDROID_BUTTON_TERTIARY = 4

    const val VNC_BUTTON1 = 1
    const val VNC_BUTTON2 = 2
    const val VNC_BUTTON3 = 4
    const val VNC_BUTTON4 = 8
    const val VNC_BUTTON5 = 16
    const val VNC_BUTTON6 = 32
    const val VNC_BUTTON7 = 64

    fun vncButtonMask(androidButtons: Int): Int {
        var mask = 0
        if (androidButtons and ANDROID_BUTTON_PRIMARY != 0) mask = mask or VNC_BUTTON1
        if (androidButtons and ANDROID_BUTTON_TERTIARY != 0) mask = mask or VNC_BUTTON2
        if (androidButtons and ANDROID_BUTTON_SECONDARY != 0) mask = mask or VNC_BUTTON3
        return mask
    }

    /** Android AXIS_VSCROLL is positive for wheel up (RFB button 4) and negative for down (5). */
    fun verticalWheelButton(axisValue: Float): Int = when {
        axisValue > 0f -> VNC_BUTTON4
        axisValue < 0f -> VNC_BUTTON5
        else -> 0
    }

    /** Android AXIS_HSCROLL is positive for wheel right (RFB button 7) and negative for left (6). */
    fun horizontalWheelButton(axisValue: Float): Int = when {
        axisValue > 0f -> VNC_BUTTON7
        axisValue < 0f -> VNC_BUTTON6
        else -> 0
    }
}

/**
 * Derives relative hover deltas from mouse events. Devices that populate
 * AXIS_RELATIVE_X/Y report movement directly; mice that only report absolute
 * view coordinates produce deltas between consecutive hover positions. The
 * first event after construction or reset only anchors the position.
 */
class HoverDeltaTracker {
    private var lastX = 0f
    private var lastY = 0f
    private var hasLast = false

    fun reset() {
        hasLast = false
    }

    /** Returns (dx, dy), or null when the event only anchored the position. */
    fun deltaFor(x: Float, y: Float, relativeX: Float, relativeY: Float): Pair<Float, Float>? {
        if (relativeX != 0f || relativeY != 0f) {
            lastX = x
            lastY = y
            hasLast = true
            return relativeX to relativeY
        }
        if (!hasLast) {
            lastX = x
            lastY = y
            hasLast = true
            return null
        }
        val dx = x - lastX
        val dy = y - lastY
        lastX = x
        lastY = y
        return dx to dy
    }
}

/**
 * Relative-pointer state for an external mouse: hover movement in view pixels
 * is converted to remote coordinates using the current viewport scale, button
 * state is mirrored into the RFB mask, and wheel axis values are accumulated
 * into discrete press/release notches. No event is sent when nothing changed.
 */
class ExternalMouseController(
    private val sink: () -> PointerSink?,
    private val sensitivity: Float = DEFAULT_SENSITIVITY,
) {
    var remoteWidth = 0
        private set
    var remoteHeight = 0
        private set
    var viewportScale = 1f
    var pointerX = 0
        private set
    var pointerY = 0
        private set
    var buttonMask = 0
        private set

    private var verticalAccum = 0f
    private var horizontalAccum = 0f

    fun setDesktop(width: Int, height: Int) {
        remoteWidth = width.coerceAtLeast(0)
        remoteHeight = height.coerceAtLeast(0)
        pointerX = pointerX.coerceIn(0, maxX)
        pointerY = pointerY.coerceIn(0, maxY)
    }

    /** Handles relative hover movement and button state; returns true when an event was sent. */
    fun onMouseEvent(dx: Float, dy: Float, androidButtons: Int): Boolean {
        val target = sink() ?: return false
        val scale = if (viewportScale > MIN_SCALE) viewportScale else 1f
        val gain = sensitivity / scale
        val nextX = (pointerX + dx * gain).roundToInt().coerceIn(0, maxX)
        val nextY = (pointerY + dy * gain).roundToInt().coerceIn(0, maxY)
        val nextMask = MouseInputMapper.vncButtonMask(androidButtons)
        if (nextX == pointerX && nextY == pointerY && nextMask == buttonMask) return false
        pointerX = nextX
        pointerY = nextY
        buttonMask = nextMask
        target.sendPointer(pointerX, pointerY, buttonMask)
        return true
    }

    /** Handles horizontal/vertical wheel axes; returns true when at least one notch was sent. */
    fun onScroll(horizontal: Float, vertical: Float): Boolean {
        val target = sink() ?: return false
        val h = consume(horizontalAccum, horizontal)
        horizontalAccum = h.first
        val v = consume(verticalAccum, vertical)
        verticalAccum = v.first
        if (h.second == 0 && v.second == 0) return false
        if (h.second != 0) {
            val button = MouseInputMapper.horizontalWheelButton(if (h.second > 0) 1f else -1f)
            repeat(abs(h.second)) { clickWheel(target, button) }
        }
        if (v.second != 0) {
            val button = MouseInputMapper.verticalWheelButton(if (v.second > 0) 1f else -1f)
            repeat(abs(v.second)) { clickWheel(target, button) }
        }
        return true
    }

    /** Clears accumulated state when the session changes; held buttons are not resent. */
    fun reset() {
        buttonMask = 0
        pointerX = 0
        pointerY = 0
        verticalAccum = 0f
        horizontalAccum = 0f
    }

    private fun clickWheel(target: PointerSink, button: Int) {
        target.sendPointer(pointerX, pointerY, buttonMask or button)
        target.sendPointer(pointerX, pointerY, buttonMask)
    }

    private fun consume(accum: Float, delta: Float): Pair<Float, Int> {
        val total = accum + delta
        val notches = total.toInt()
        return (total - notches) to notches
    }

    private val maxX: Int get() = if (remoteWidth > 0) remoteWidth - 1 else 0
    private val maxY: Int get() = if (remoteHeight > 0) remoteHeight - 1 else 0

    companion object {
        const val DEFAULT_SENSITIVITY = 1f
        private const val MIN_SCALE = 0.01f
    }
}
