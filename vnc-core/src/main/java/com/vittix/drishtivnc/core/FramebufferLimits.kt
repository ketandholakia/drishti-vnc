package com.vittix.drishtivnc.core

/**
 * Pure framebuffer resource policy. The numeric limits are duplicated in
 * native/src/vnc_limits.h and a parity test verifies both stay identical.
 *
 * Limit rationale (DV-RISK-005): a 3840x2160 (4K UHD) desktop needs
 * 8_294_400 pixels = 33_177_600 bytes at 4 bytes per pixel. Wider/taller
 * desktops up to 4096 on either axis are accepted only while the total pixel
 * budget holds, so a 4096x2160 DCI 4K desktop (8_847_360 pixels) is rejected
 * because it exceeds the 4K UHD budget. The resize peak allows the old native
 * framebuffer, the replacement native framebuffer and the Android Bitmap to
 * coexist during a resize (3 x 33_177_600 = 99_532_800 bytes).
 */
object FramebufferLimits {
    const val MAX_DIMENSION = 4096
    const val MAX_PIXELS = 8_294_400L
    const val BYTES_PER_PIXEL = 4
    const val MAX_NATIVE_BYTES = MAX_PIXELS * BYTES_PER_PIXEL
    const val MAX_BITMAP_BYTES = MAX_PIXELS * BYTES_PER_PIXEL
    const val MAX_COMBINED_BYTES = MAX_NATIVE_BYTES + MAX_BITMAP_BYTES
    const val MAX_RESIZE_PEAK_BYTES = MAX_NATIVE_BYTES * 3L

    sealed interface DimensionCheck {
        data class Valid(val pixels: Long, val bytes: Long) : DimensionCheck
        data class Rejected(val reason: String) : DimensionCheck
    }

    /** Format check: only 32-bit pixels with 4 bytes per pixel are supported. */
    fun checkFormat(bitsPerPixel: Int, bytesPerPixel: Int): String? = when {
        bitsPerPixel != 32 -> "unsupported pixel format: $bitsPerPixel bits per pixel"
        bytesPerPixel != BYTES_PER_PIXEL -> "unsupported pixel format: $bytesPerPixel bytes per pixel"
        else -> null
    }

    /** Validates dimensions using checked Long arithmetic, before any allocation. */
    fun validate(width: Int, height: Int): DimensionCheck {
        if (width <= 0) return DimensionCheck.Rejected("invalid width: $width")
        if (height <= 0) return DimensionCheck.Rejected("invalid height: $height")
        if (width > MAX_DIMENSION) {
            return DimensionCheck.Rejected("width $width exceeds maximum $MAX_DIMENSION")
        }
        if (height > MAX_DIMENSION) {
            return DimensionCheck.Rejected("height $height exceeds maximum $MAX_DIMENSION")
        }
        val pixels = width.toLong() * height.toLong()
        if (pixels > MAX_PIXELS) {
            return DimensionCheck.Rejected("pixel count $pixels exceeds maximum $MAX_PIXELS")
        }
        val bytes = pixels * BYTES_PER_PIXEL.toLong()
        if (bytes > MAX_NATIVE_BYTES || bytes > MAX_BITMAP_BYTES) {
            return DimensionCheck.Rejected("byte budget $bytes exceeds maximum $MAX_NATIVE_BYTES")
        }
        return DimensionCheck.Valid(pixels, bytes)
    }

    /** Row stride in bytes for a validated width, checked against overflow. */
    fun strideBytes(width: Int): Long? {
        if (width <= 0 || width > MAX_DIMENSION) return null
        val row = width.toLong() * BYTES_PER_PIXEL.toLong()
        if (row > MAX_NATIVE_BYTES) return null
        return row
    }

    /**
     * Validates a dirty rectangle against the framebuffer bounds with checked
     * arithmetic. Returns null when the rectangle is invalid or out of bounds.
     */
    fun validateRect(fbWidth: Int, fbHeight: Int, x: Int, y: Int, w: Int, h: Int): IntRect? {
        if (fbWidth <= 0 || fbHeight <= 0) return null
        if (x < 0 || y < 0 || w <= 0 || h <= 0) return null
        val left = x.toLong()
        val top = y.toLong()
        val right = left + w.toLong()
        val bottom = top + h.toLong()
        if (right > fbWidth.toLong() || bottom > fbHeight.toLong()) return null
        val end = (bottom - 1L) * fbWidth.toLong() + (right - 1L)
        if (end < 0L || end >= fbWidth.toLong() * fbHeight.toLong()) return null
        return IntRect(x, y, w, h)
    }

    data class IntRect(val x: Int, val y: Int, val width: Int, val height: Int)
}
