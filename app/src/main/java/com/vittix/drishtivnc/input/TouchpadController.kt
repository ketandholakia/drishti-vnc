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
}

/** How finger gestures map to the remote pointer. */
enum class TouchStyle {
    /** The finger moves a pointer; actions happen at the pointer. */
    TOUCHPAD,

    /** Actions happen where the finger touches. */
    TOUCH,
}

/**
 * Pure gesture-to-pointer logic. Coordinates passed to the down/move/up/cancel
 * methods are view pixels; pointer positions sent to the listener are remote
 * desktop pixels.
 *
 * Both styles:
 * - tap: left click; double tap: double click; two-finger tap: right click
 * - tap, then touch again and drag: left button held while moving
 * - two-finger drag: pans the local view when zoomed in; at fit-to-screen
 *   (nothing to pan) it sends wheel notches (vertical wheel, or horizontal
 *   buttons 6/7)
 * - pinch: local view zoom
 *
 * [TouchStyle.TOUCHPAD]: one-finger drag moves the pointer; long press then
 * drag holds the left button.
 *
 * [TouchStyle.TOUCH]: one-finger drag pans, or scrolls at fit-to-screen; long
 * press is a right click.
 *
 * Time is passed in by the caller so the whole state machine is JVM-testable.
 */
class TouchpadController(
    private val listener: TouchpadListener,
    private val sensitivity: Float = 1f,
    private val tapSlopPx: Float = TAP_SLOP_PX,
    private val doubleTapSlopPx: Float = DOUBLE_TAP_SLOP_PX,
) {
    var style: TouchStyle = TouchStyle.TOUCHPAD
        set(value) {
            if (field != value) cancel()
            field = value
        }

    /** View position of the remote desktop's top-left corner. */
    var viewportOffsetX: Float = 0f
    var viewportOffsetY: Float = 0f

    var remoteWidth: Int = 0
    var remoteHeight: Int = 0
    var viewportScale: Float = 1f

    /** True when the local view is zoomed in enough that panning can move it. */
    var canPan: Boolean = false

    // Kept as fractions: a slow drag moves less than one remote pixel per event.
    private var posX = 0f
    private var posY = 0f
    val pointerX: Int get() = posX.roundToInt()
    val pointerY: Int get() = posY.roundToInt()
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
    private var oneStartPosX = 0f
    private var oneStartPosY = 0f

    /** This touch follows a tap closely enough to be a double tap or tap-drag. */
    private var followsTap = false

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
        setPosition(posX, posY)
    }

    /** Places the pointer without telling the server. */
    fun setPosition(x: Float, y: Float) {
        posX = clamp(x, remoteWidth)
        posY = clamp(y, remoteHeight)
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
            oneStartPosX = posX
            oneStartPosY = posY
            wheelAccumX = 0f
            wheelAccumY = 0f
            followsTap = lastTapTime != Long.MIN_VALUE &&
                (timeMs - lastTapTime) in 0..DOUBLE_TAP_MS &&
                hypot(x - lastTapX, y - lastTapY) <= doubleTapSlopPx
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
                if (style == TouchStyle.TOUCH) placeAt(c.first, c.second) else restoreStartPosition()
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

    fun move(pointerId: Int, x: Float, y: Float, @Suppress("UNUSED_PARAMETER") timeMs: Long) {
        moveInternal(pointerId, x, y, emitPointer = true)
    }

    /**
     * Applies one multi-touch MOVE event atomically. Android reports both
     * fingers of a pinch or two-finger drag in the same MotionEvent; updating
     * them one at a time would momentarily change the span and emit spurious
     * zoom (and scroll) events between the two pointer updates.
     */
    fun moveAll(positions: List<PointerPosition>, @Suppress("UNUSED_PARAMETER") timeMs: Long) {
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
                if (dx != 0f || dy != 0f) primaryMoved(p.x, p.y, dx, dy)
            }
            Mode.TWO -> processTwoFinger()
            Mode.TWO_LIFTED, Mode.IGNORE, Mode.IDLE -> Unit
        }
    }

    private fun moveInternal(pointerId: Int, x: Float, y: Float, emitPointer: Boolean) {
        val p = pointers[pointerId] ?: return
        val dx = x - p.x
        val dy = y - p.y
        p.x = x
        p.y = y
        if (dx == 0f && dy == 0f) return
        when (mode) {
            Mode.ONE, Mode.DRAG -> {
                if (pointerId != primaryId) return
                if (emitPointer) primaryMoved(x, y, dx, dy)
            }
            Mode.TWO -> processTwoFinger()
            Mode.TWO_LIFTED -> Unit
            Mode.IGNORE -> Unit
            Mode.IDLE -> Unit
        }
    }

    private fun primaryMoved(x: Float, y: Float, dx: Float, dy: Float) {
        if (mode == Mode.DRAG) {
            dragTo(x, y, dx, dy)
            return
        }
        oneMoved = maxOf(oneMoved, hypot(x - oneStartX, y - oneStartY))
        val moved = oneMoved > tapSlopPx
        when {
            followsTap -> if (moved) {
                // Tap-drag: press where the tap clicked, then catch up.
                followsTap = false
                restoreStartPosition()
                press()
                dragTo(x, y, x - oneStartX, y - oneStartY)
            }
            style == TouchStyle.TOUCHPAD -> movePointerBy(dx, dy)
            moved && canPan -> listener.panBy(dx, dy)
            moved -> {
                placeAt(oneStartX, oneStartY)
                wheelBy(dx, dy)
            }
        }
    }

    private fun dragTo(x: Float, y: Float, dx: Float, dy: Float) {
        if (style == TouchStyle.TOUCHPAD) {
            movePointerBy(dx, dy)
        } else {
            placeAt(x, y)
            listener.sendPointer(pointerX, pointerY, buttonMask)
        }
    }

    private fun press() {
        mode = Mode.DRAG
        lastTapTime = Long.MIN_VALUE
        buttonMask = BUTTON1
        listener.sendPointer(pointerX, pointerY, buttonMask)
    }

    /** Undoes finger jitter so that a click lands where the pointer rested. */
    private fun restoreStartPosition() = setPosition(oneStartPosX, oneStartPosY)

    /** Moves the pointer under a view position; false when that is outside the desktop. */
    private fun placeAt(viewX: Float, viewY: Float): Boolean {
        val scale = viewportScale.coerceAtLeast(0.01f)
        val x = (viewX - viewportOffsetX) / scale
        val y = (viewY - viewportOffsetY) / scale
        setPosition(x, y)
        return x >= 0f && y >= 0f && x < remoteWidth && y < remoteHeight
    }

    private fun processTwoFinger() {
        if (pointers.size != 2) return
        val c = centroid()
        val dist = distance().coerceAtLeast(1f)
        val panDx = c.first - twoLastCx
        val panDy = c.second - twoLastCy
        val spanChange = abs(dist - twoStartSpan)
        val totalMove = hypot(c.first - twoStartCx, c.second - twoStartCy)
        if (totalMove > tapSlopPx || spanChange > tapSlopPx) twoMoved = true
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
            wheelBy(panDx, panDy)
        }
    }

    private fun wheelBy(dx: Float, dy: Float) {
        val scale = viewportScale.coerceAtLeast(0.01f)
        val step = if (style == TouchStyle.TOUCH) TOUCH_WHEEL_STEP_PX else WHEEL_STEP_PX
        wheelAccumX += dx / scale
        wheelAccumY += dy / scale
        while (wheelAccumY >= step) {
            wheelAccumY -= step
            click(BUTTON4)
        }
        while (wheelAccumY <= -step) {
            wheelAccumY += step
            click(BUTTON5)
        }
        while (wheelAccumX >= step) {
            wheelAccumX -= step
            click(BUTTON6)
        }
        while (wheelAccumX <= -step) {
            wheelAccumX += step
            click(BUTTON7)
        }
    }

    fun up(pointerId: Int, x: Float, y: Float, timeMs: Long) {
        if (!pointers.containsKey(pointerId)) return
        when (mode) {
            Mode.ONE -> {
                oneMoved = maxOf(oneMoved, hypot(x - oneStartX, y - oneStartY))
                if (oneMoved > tapSlopPx) moveInternal(pointerId, x, y, emitPointer = true)
                pointers.remove(pointerId)
                if (mode == Mode.DRAG) {
                    releaseDrag()
                } else {
                    finishOneFinger(x, y, timeMs)
                    mode = Mode.IDLE
                }
            }
            Mode.DRAG -> {
                moveInternal(pointerId, x, y, emitPointer = true)
                pointers.remove(pointerId)
                if (pointerId == primaryId) releaseDrag()
            }
            Mode.TWO -> {
                moveInternal(pointerId, x, y, emitPointer = false)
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

    private fun releaseDrag() {
        buttonMask = 0
        listener.sendPointer(pointerX, pointerY, 0)
        mode = if (pointers.isEmpty()) Mode.IDLE else Mode.IGNORE
        primaryId = -1
    }

    private fun finishOneFinger(x: Float, y: Float, timeMs: Long) {
        // The touch style has no pointer to nudge, so a slow tap is still a tap.
        val maxTime = if (style == TouchStyle.TOUCH) LONG_PRESS_MS else TAP_MAX_MS
        if (oneMoved > tapSlopPx || (timeMs - oneStartTime) !in 0..maxTime) {
            lastTapTime = Long.MIN_VALUE
            return
        }
        val onDesktop = when {
            // Both clicks of a double click must land on the same spot.
            followsTap || style == TouchStyle.TOUCHPAD -> {
                restoreStartPosition()
                true
            }
            else -> placeAt(oneStartX, oneStartY)
        }
        if (!onDesktop) return
        lastTapTime = timeMs
        lastTapX = x
        lastTapY = y
        click(BUTTON1)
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
        followsTap = false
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

    /**
     * Call [LONG_PRESS_MS] after a single-finger down with no second finger.
     * Returns true when the long press did something the user should feel.
     */
    fun onLongPressTimeout(): Boolean {
        if (mode != Mode.ONE || pointers.size != 1) return false
        if (style == TouchStyle.TOUCH) {
            // After a tap the finger may be about to drag.
            if (followsTap || oneMoved > tapSlopPx) return false
            mode = Mode.IGNORE
            lastTapTime = Long.MIN_VALUE
            if (!placeAt(oneStartX, oneStartY)) return false
            click(BUTTON3)
            return true
        }
        // Tighter than a tap: slow, small pointer corrections must not grab.
        if (oneMoved > tapSlopPx * LONG_PRESS_SLOP_FRACTION) return false
        restoreStartPosition()
        press()
        return true
    }

    private fun movePointerBy(viewDx: Float, viewDy: Float) {
        val scale = viewportScale.takeIf { it > 0.01f } ?: 1f
        val beforeX = pointerX
        val beforeY = pointerY
        setPosition(posX + viewDx / scale * sensitivity, posY + viewDy / scale * sensitivity)
        if (pointerX == beforeX && pointerY == beforeY) return
        listener.sendPointer(pointerX, pointerY, buttonMask)
    }

    private fun click(mask: Int) {
        listener.sendPointer(pointerX, pointerY, mask)
        listener.sendPointer(pointerX, pointerY, 0)
    }

    private fun clamp(v: Float, size: Int): Float =
        if (size <= 0) 0f else v.coerceIn(0f, (size - 1).toFloat())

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

        /** About three text lines, so content roughly follows a one-finger swipe. */
        const val TOUCH_WHEEL_STEP_PX = 48f
        const val LONG_PRESS_SLOP_FRACTION = 0.5f

        /**
         * New view offset on one axis that keeps the pointer at least [margin]
         * inside the view, without leaving the desktop's edges.
         */
        fun followOffset(
            offset: Float,
            pointer: Float,
            scale: Float,
            viewSize: Int,
            remoteSize: Int,
            margin: Float,
        ): Float {
            val scaled = remoteSize * scale
            if (scaled <= viewSize) return offset
            val inset = margin.coerceAtMost(viewSize / 3f)
            val position = offset + pointer * scale
            val wanted = when {
                position < inset -> offset + inset - position
                position > viewSize - inset -> offset - (position - (viewSize - inset))
                else -> offset
            }
            return wanted.coerceIn(viewSize - scaled, 0f)
        }
    }
}
