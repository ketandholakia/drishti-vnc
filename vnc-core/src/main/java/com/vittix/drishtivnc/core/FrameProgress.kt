package com.vittix.drishtivnc.core

/**
 * Tracks how much of the desktop has actually been delivered.  The first
 * framebuffer update from some servers (TigerVNC in particular) can contain
 * only pseudo-encodings, so "got a callback" is not the same as "got a frame".
 *
 * Only used from the native callback thread.
 */
internal class FrameProgress(
    private var width: Int = 0,
    private var height: Int = 0,
) {
    private var received = 0L
    private var complete = false

    val receivedArea: Long get() = received
    val isComplete: Boolean get() = complete

    fun reset(newWidth: Int, newHeight: Int) {
        width = newWidth
        height = newHeight
        received = 0L
        complete = false
    }

    /**
     * Adds the clipped rectangle to the received area.  Returns true on the
     * call that completes the first full frame, and false afterwards.
     */
    fun onRect(x: Int, y: Int, w: Int, h: Int): Boolean {
        if (complete || width <= 0 || height <= 0 || w <= 0 || h <= 0) return false

        val left = x.coerceIn(0, width)
        val top = y.coerceIn(0, height)
        val right = (x + w).coerceIn(left, width)
        val bottom = (y + h).coerceIn(top, height)
        val area = (right - left).toLong() * (bottom - top).toLong()
        if (area <= 0L) return false

        received += area
        if (received >= width.toLong() * height.toLong()) {
            complete = true
            return true
        }
        return false
    }
}
