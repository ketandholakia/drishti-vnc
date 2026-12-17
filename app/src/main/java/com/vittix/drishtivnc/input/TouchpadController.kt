package com.vittix.drishtivnc.input

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/** What the touchpad gesture logic asks the view/session to do. */
interface TouchpadListener {
    /** Send a pointer event at remote coordinates with the given button mask. */
    fun sendPointer(x: Int, y: Int, buttonMask: Int)

    /** Zoom the local view around a focal point (view pixels). */
    fun zoomBy(factor: Float, focusX: Float, focusY: Float)

    /** Pan the local view (view pixels). */
    fun panBy(dx: Float, dy: Float)

    /** Toggle between fit-to-screen and 100%. */
    fun toggleZoom()
}

/**
 * Pure gesture-to-pointer logic for touchpad mode. Coordinates passed to the
 * down/move/up/cancel methods are view pixels; pointer positions sent to the
 * listener are remote desktop pixels.
 *
 * - one finger drag: relative pointer move
 * - tap: left click; two-finger tap: right click
 * - long press then drag: left button held while moving; release on lift
 * - two-finger drag: pans the local view when zoomed in; at fit-to-screen
 *   (nothing to pan) it sends wheel notches (vertical wheel, or horizontal
 *   buttons 6/7)
 * - pinch: local view zoom
 * - double tap: toggle fit/100%
 *
 * Time is passed in by the caller so the whole state machine is JVM-testable.
 */
class TouchpadController(
    private val listener: TouchpadListener,
    private val sensitivity: Float = 1f,
) {
    var remoteWidth: Int = 0
    var remoteHeight: Int = 0
    var viewportScale: Float = 1f

    /** True when the local view is zoomed in enough that panning can move it. */
    var canPan: Boolean = false

    var pointerX: Int = 0
        private set
    var pointerY: Int = 0
        private set
    var buttonMask: Int = 0
        private set

    private data class Ptr(var x: Float, var y: Float)

    private val pointers = LinkedHashMap<Int, Ptr>()
    private var mode = Mode.IDLE
    private var primaryId = -1

    private var oneStartX = 0f
    private var oneStartY = 0f
    private var oneStartTime = 0L
    private var oneMoved = 0f

    private var lastTapTime = Long.MIN_VALUE
    private var lastTapX = 0f
    private var lastTapY = 0f

    private var twoStartTime = 0L
    private var twoMoved = false
    private var twoStartCx = 0f
    private var twoStartCy = 0f
    private var twoLastCx = 0f
    private var twoLastCy = 0f
    private var twoLastDist = 1f
    private var twoStartSpan = 1f
    private var wheelAccumX = 0f
    private var wheelAccumY = 0f

    private enum class Mode { IDLE, ONE, TWO, TWO_LIFTED, DRAG, IGNORE }

    fun setDesktop(width: Int, height: Int) {
        remoteWidth = width
        remoteHeight = height
        pointerX = clampX(pointerX.toFloat())
        pointerY = clampY(pointerY.toFloat())
    }

    fun down(pointerId: Int, x: Float, y: Float, timeMs: Long) {
        if (pointers.size >= 2) return
        pointers[pointerId] = Ptr(x, y)
        if (pointers.size == 1) {
            primaryId = pointerId
            mode = Mode.ONE
            oneStartX = x
            oneStartY = y
            oneStartTime = timeMs
            oneMoved = 0f
            return
        }
        when (mode) {
            Mode.DRAG -> {
                // Second finger during a long-press drag is ignored.
            }
            Mode.ONE -> {
                mode = Mode.TWO
                twoStartTime = timeMs
                twoMoved = false
                val c = centroid()
                twoStartCx = c.first
                twoStartCy = c.second
                twoLastCx = c.first
                twoLastCy = c.second
                twoLastDist = distance().coerceAtLeast(1f)
                twoStartSpan = twoLastDist
                wheelAccumX = 0f
                wheelAccumY = 0f
            }
            else -> mode = Mode.IGNORE
        }
    }

    data class PointerPosition(val id: Int, val x: Float, val y: Float)

    fun move(pointerId: Int, x: Float, y: Float, timeMs: Long) {
        moveInternal(pointerId, x, y, timeMs, emitPointer = true)
    }

    /**
     * Applies one multi-touch MOVE event atomically. Android reports both
     * fingers of a pinch or two-finger drag in the same MotionEvent; updating
     * them one at a time would momentarily change the span and emit spurious
     * zoom (and scroll) events between the two pointer updates.
     */
    fun moveAll(positions: List<PointerPosition>, timeMs: Long) {
        if (positions.isEmpty()) return
        val primaryBeforeX = pointers[primaryId]?.x
        val primaryBeforeY = pointers[primaryId]?.y
        var changed = false
        for (pos in positions) {
            val p = pointers[pos.id] ?: continue
            if (p.x != pos.x || p.y != pos.y) {
                p.x = pos.x
                p.y = pos.y
                changed = true
            }
        }
        if (!changed) return
        when (mode) {
            Mode.ONE, Mode.DRAG -> {
                val p = pointers[primaryId] ?: return
                val dx = p.x - (primaryBeforeX ?: p.x)
                val dy = p.y - (primaryBeforeY ?: p.y)
                if (mode == Mode.ONE) {
                    oneMoved = maxOf(oneMoved, hypot(p.x - oneStartX, p.y - oneStartY))
                }
                if (dx != 0f || dy != 0f) movePointerBy(dx, dy)
            }
            Mode.TWO -> processTwoFinger()
            Mode.TWO_LIFTED, Mode.IGNORE, Mode.IDLE -> Unit
        }
    }

    private fun moveInternal(pointerId: Int, x: Float, y: Float, timeMs: Long, emitPointer: Boolean) {
        val p = pointers[pointerId] ?: return
        val dx = x - p.x
        val dy = y - p.y
        p.x = x
        p.y = y
        if (dx == 0f && dy == 0f) return
        when (mode) {
            Mode.ONE, Mode.DRAG -> {
                if (pointerId != primaryId) return
                if (mode == Mode.ONE) {
                    oneMoved = maxOf(oneMoved, hypot(x - oneStartX, y - oneStartY))
                }
                if (emitPointer) movePointerBy(dx, dy)
            }
            Mode.TWO -> processTwoFinger()
            Mode.TWO_LIFTED -> Unit
            Mode.IGNORE -> Unit
            Mode.IDLE -> Unit
        }
    }

    private fun processTwoFinger() {
        if (pointers.size != 2) return
        val c = centroid()
        val dist = distance().coerceAtLeast(1f)
        val panDx = c.first - twoLastCx
        val panDy = c.second - twoLastCy
        val spanChange = abs(dist - twoStartSpan)
        val totalMove = hypot(c.first - twoStartCx, c.second - twoStartCy)
        if (totalMove > TAP_SLOP_PX || spanChange > TAP_SLOP_PX) twoMoved = true
        val factor = dist / twoLastDist
        twoLastCx = c.first
        twoLastCy = c.second
        twoLastDist = dist
        // Zoom first: a pinch that takes the view past fit-to-screen makes it
        // pannable, and zooming itself never sends scroll.
        if (abs(factor - 1f) > 0.001f) listener.zoomBy(factor, c.first, c.second)
        if (canPan) {
            // Zoomed in: two-finger drag only pans the local view and sends no
            // scroll wheel events.
            if (abs(panDx) > 0.01f || abs(panDy) > 0.01f) listener.panBy(panDx, panDy)
        } else {
            // At fit-to-screen there is nothing to pan, so two-finger drag
            // scrolls the remote desktop: fingers moving down pull the content
            // down (wheel up), moving right pulls it right (wheel left,
            // button 6).
            val scale = viewportScale.coerceAtLeast(0.01f)
            wheelAccumX += panDx / scale
            wheelAccumY += panDy / scale
            while (wheelAccumY >= WHEEL_STEP_PX) {
                wheelAccumY -= WHEEL_STEP_PX
                click(BUTTON4)
            }
            while (wheelAccumY <= -WHEEL_STEP_PX) {
                wheelAccumY += WHEEL_STEP_PX
                click(BUTTON5)
            }
            while (wheelAccumX >= WHEEL_STEP_PX) {
                wheelAccumX -= WHEEL_STEP_PX
                click(BUTTON6)
            }
            while (wheelAccumX <= -WHEEL_STEP_PX) {
                wheelAccumX += WHEEL_STEP_PX
                click(BUTTON7)
            }
        }
    }

    fun up(pointerId: Int, x: Float, y: Float, timeMs: Long) {
        if (!pointers.containsKey(pointerId)) return
        when (mode) {
            Mode.ONE -> {
                val dt = timeMs - oneStartTime
                val finalDistance = hypot(x - oneStartX, y - oneStartY)
                val dragging = finalDistance > TAP_SLOP_PX || oneMoved > TAP_SLOP_PX
                moveInternal(pointerId, x, y, timeMs, emitPointer = dragging)
                pointers.remove(pointerId)
                // moveInternal in ONE mode never changes the mode, so the tap
                // check still sees the final position in oneMoved.
                val doubleTap = dt in 0..TAP_MAX_MS &&
                    oneMoved <= TAP_SLOP_PX &&
                    (timeMs - lastTapTime) in 0..DOUBLE_TAP_MS &&
                    hypot(x - lastTapX, y - lastTapY) <= DOUBLE_TAP_SLOP_PX
                if (doubleTap) {
                    lastTapTime = Long.MIN_VALUE
                    listener.toggleZoom()
                } else if (dt in 0..TAP_MAX_MS && oneMoved <= TAP_SLOP_PX) {
                    lastTapTime = timeMs
                    lastTapX = x
                    lastTapY = y
                    click(BUTTON1)
                } else {
                    lastTapTime = Long.MIN_VALUE
                }
                mode = Mode.IDLE
            }
            Mode.DRAG -> {
                moveInternal(pointerId, x, y, timeMs, emitPointer = true)
                pointers.remove(pointerId)
                if (pointerId == primaryId) {
                    buttonMask = 0
                    listener.sendPointer(pointerX, pointerY, 0)
                    mode = if (pointers.isEmpty()) Mode.IDLE else Mode.IGNORE
                    primaryId = -1
                }
            }
            Mode.TWO -> {
                moveInternal(pointerId, x, y, timeMs, emitPointer = false)
                pointers.remove(pointerId)
                if (pointers.isEmpty()) {
                    finishTwoFinger(timeMs)
                } else {
                    mode = Mode.TWO_LIFTED
                }
            }
            Mode.TWO_LIFTED -> {
                pointers.remove(pointerId)
                if (pointers.isEmpty()) finishTwoFinger(timeMs)
            }
            Mode.IGNORE -> {
                pointers.remove(pointerId)
                if (pointers.isEmpty()) mode = Mode.IDLE
            }
            Mode.IDLE -> pointers.remove(pointerId)
        }
    }

    private fun finishTwoFinger(timeMs: Long) {
        if (!twoMoved && (timeMs - twoStartTime) in 0..TAP_MAX_MS) {
            click(BUTTON3)
        } else {
            lastTapTime = Long.MIN_VALUE
        }
        mode = Mode.IDLE
        primaryId = -1
    }

    fun cancel() {
        if (buttonMask != 0) {
            buttonMask = 0
            listener.sendPointer(pointerX, pointerY, 0)
        }
        pointers.clear()
        mode = Mode.IDLE
        primaryId = -1
        wheelAccumX = 0f
        wheelAccumY = 0f
        lastTapTime = Long.MIN_VALUE
    }

    /**
     * Sends explicit wheel notches for the scroll strip. Positive [dx] scrolls
     * right (button 7), negative left (button 6); positive [dy] scrolls down
     * (button 5), negative up (button 4).
     */
    fun scrollNotches(dx: Int, dy: Int) {
        repeat(abs(dx)) { click(if (dx > 0) BUTTON7 else BUTTON6) }
        repeat(abs(dy)) { click(if (dy > 0) BUTTON5 else BUTTON4) }
    }

    /** Call [LONG_PRESS_MS] after a single-finger down with no second finger. */
    fun onLongPressTimeout() {
        if (mode == Mode.ONE && pointers.size == 1 && oneMoved <= TAP_SLOP_PX) {
            mode = Mode.DRAG
            buttonMask = BUTTON1
            listener.sendPointer(pointerX, pointerY, buttonMask)
        }
    }

    private fun movePointerBy(viewDx: Float, viewDy: Float) {
        val scale = viewportScale.takeIf { it > 0.01f } ?: 1f
        val nextX = pointerX + viewDx / scale * sensitivity
        val nextY = pointerY + viewDy / scale * sensitivity
        val nx = clampX(nextX)
        val ny = clampY(nextY)
        if (nx == pointerX && ny == pointerY) return
        pointerX = nx
        pointerY = ny
        listener.sendPointer(pointerX, pointerY, buttonMask)
    }

    private fun click(mask: Int) {
        listener.sendPointer(pointerX, pointerY, mask)
        listener.sendPointer(pointerX, pointerY, 0)
    }

    private fun clampX(v: Float): Int =
        if (remoteWidth <= 0) 0 else v.roundToInt().coerceIn(0, remoteWidth - 1)

    private fun clampY(v: Float): Int =
        if (remoteHeight <= 0) 0 else v.roundToInt().coerceIn(0, remoteHeight - 1)

    private fun centroid(): Pair<Float, Float> {
        var sx = 0f
        var sy = 0f
        for (p in pointers.values) {
            sx += p.x
            sy += p.y
        }
        val n = pointers.size.coerceAtLeast(1)
        return (sx / n) to (sy / n)
    }

    private fun distance(): Float {
        if (pointers.size < 2) return 1f
        val it = pointers.values.iterator()
        val a = it.next()
        val b = it.next()
        return hypot(a.x - b.x, a.y - b.y)
    }

    companion object {
        const val BUTTON1 = 1
        const val BUTTON3 = 4
        const val BUTTON4 = 8
        const val BUTTON5 = 16
        const val BUTTON6 = 32
        const val BUTTON7 = 64

        const val LONG_PRESS_MS = 500L
        const val TAP_MAX_MS = 300L
        const val DOUBLE_TAP_MS = 300L
        const val TAP_SLOP_PX = 12f
        const val DOUBLE_TAP_SLOP_PX = 32f
        const val WHEEL_STEP_PX = 18f
    }
}
