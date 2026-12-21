package com.vittix.drishtivnc.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** CP7-F01..CP7-F15: framebuffer limit policy and native/Kotlin parity. */
class FramebufferLimitsTest {

    private fun valid(width: Int, height: Int) =
        FramebufferLimits.validate(width, height) as? FramebufferLimits.DimensionCheck.Valid
            ?: error("expected valid ${width}x$height")

    private fun rejected(width: Int, height: Int): String =
        (FramebufferLimits.validate(width, height) as? FramebufferLimits.DimensionCheck.Rejected)
            ?.reason ?: error("expected rejection for ${width}x$height")

    @Test
    fun cp7F01_validSmallFramebuffer() {
        val v = valid(320, 240)
        assertEquals(76_800L, v.pixels)
        assertEquals(307_200L, v.bytes)
    }

    @Test
    fun cp7F02_valid1080pFramebuffer() {
        val v = valid(1920, 1080)
        assertEquals(2_073_600L, v.pixels)
        assertEquals(8_294_400L, v.bytes)
    }

    @Test
    fun cp7F03_valid4KUnderApprovedPolicy() {
        val v = valid(3840, 2160)
        assertEquals(8_294_400L, v.pixels)
        assertEquals(33_177_600L, v.bytes)
        assertEquals(FramebufferLimits.MAX_NATIVE_BYTES, v.bytes)
        assertEquals(FramebufferLimits.MAX_BITMAP_BYTES, v.bytes)
    }

    @Test
    fun cp7F04_zeroWidthRejected() {
        assertTrue(rejected(0, 1080).contains("invalid width"))
    }

    @Test
    fun cp7F05_zeroHeightRejected() {
        assertTrue(rejected(1080, 0).contains("invalid height"))
    }

    @Test
    fun cp7F06_negativeDimensionsRejected() {
        assertTrue(rejected(-1, 100).contains("invalid width"))
        assertTrue(rejected(100, -1).contains("invalid height"))
        assertTrue(rejected(Int.MIN_VALUE, Int.MIN_VALUE).contains("invalid"))
    }

    @Test
    fun cp7F07_maximumSupportedWidthAcceptedWithinPixelBudget() {
        val v = valid(FramebufferLimits.MAX_DIMENSION, 2025)
        assertTrue(v.pixels <= FramebufferLimits.MAX_PIXELS)
    }

    @Test
    fun cp7F08_maximumSupportedHeightAcceptedWithinPixelBudget() {
        val v = valid(2025, FramebufferLimits.MAX_DIMENSION)
        assertTrue(v.pixels <= FramebufferLimits.MAX_PIXELS)
    }

    @Test
    fun cp7F09_widthAboveMaximumRejected() {
        assertTrue(rejected(FramebufferLimits.MAX_DIMENSION + 1, 1080).contains("exceeds maximum"))
    }

    @Test
    fun cp7F10_heightAboveMaximumRejected() {
        assertTrue(rejected(1920, FramebufferLimits.MAX_DIMENSION + 1).contains("exceeds maximum"))
    }

    @Test
    fun cp7F11_combinedPixelLimitExceededRejected() {
        // 4096x2160: DCI 4K exceeds the 4K UHD pixel budget even though each axis fits.
        assertTrue(rejected(4096, 2160).contains("pixel count"))
        assertTrue(rejected(3000, 3000).contains("pixel count"))
    }

    @Test
    fun cp7F12_byteBudgetMatchesPixelLimit() {
        assertEquals(
            FramebufferLimits.MAX_PIXELS * FramebufferLimits.BYTES_PER_PIXEL,
            FramebufferLimits.MAX_NATIVE_BYTES,
        )
        assertTrue(rejected(FramebufferLimits.MAX_DIMENSION, FramebufferLimits.MAX_DIMENSION).contains("pixel count"))
    }

    @Test
    fun cp7F13_checkedArithmeticBoundary() {
        // Huge Int dimensions must not overflow Long multiplication or wrap negative.
        assertTrue(rejected(Int.MAX_VALUE, Int.MAX_VALUE).contains("exceeds maximum"))
        assertEquals(null, FramebufferLimits.strideBytes(0))
        assertEquals(null, FramebufferLimits.strideBytes(FramebufferLimits.MAX_DIMENSION + 1))
        assertEquals(3840L * 4, FramebufferLimits.strideBytes(3840))
    }

    @Test
    fun cp7F14_nativeAndKotlinPolicyParity() {
        val macros = parseNativeLimits()
        assertEquals(FramebufferLimits.MAX_DIMENSION.toLong(), macros["DVNC_FB_MAX_DIMENSION"])
        assertEquals(FramebufferLimits.MAX_PIXELS, macros["DVNC_FB_MAX_PIXELS"])
        assertEquals(FramebufferLimits.BYTES_PER_PIXEL.toLong(), macros["DVNC_FB_BYTES_PER_PIXEL"])
        assertEquals(FramebufferLimits.MAX_NATIVE_BYTES, macros["DVNC_FB_MAX_NATIVE_BYTES"])
        assertEquals(FramebufferLimits.MAX_BITMAP_BYTES, macros["DVNC_FB_MAX_BITMAP_BYTES"])
        assertEquals(FramebufferLimits.MAX_COMBINED_BYTES, macros["DVNC_FB_MAX_COMBINED_BYTES"])
        assertEquals(FramebufferLimits.MAX_RESIZE_PEAK_BYTES, macros["DVNC_FB_MAX_RESIZE_PEAK_BYTES"])
    }

    @Test
    fun cp7F15_unsupportedPixelFormatRejected() {
        assertNull(FramebufferLimits.checkFormat(32, 4))
        assertTrue(FramebufferLimits.checkFormat(16, 2) != null)
        assertTrue(FramebufferLimits.checkFormat(24, 3) != null)
        assertTrue(FramebufferLimits.checkFormat(32, 3) != null)
    }

    @Test
    fun cp7R01_R03_rectValidationBoundsAndOverflow() {
        assertEquals(FramebufferLimits.IntRect(0, 0, 100, 50), FramebufferLimits.validateRect(100, 50, 0, 0, 100, 50))
        assertEquals(FramebufferLimits.IntRect(99, 49, 1, 1), FramebufferLimits.validateRect(100, 50, 99, 49, 1, 1))
        assertNull(FramebufferLimits.validateRect(100, 50, 100, 0, 1, 1))
        assertNull(FramebufferLimits.validateRect(100, 50, 0, 50, 1, 1))
        assertNull(FramebufferLimits.validateRect(100, 50, -1, 0, 1, 1))
        assertNull(FramebufferLimits.validateRect(100, 50, 0, -1, 1, 1))
        assertNull(FramebufferLimits.validateRect(100, 50, 0, 0, 0, 1))
        assertNull(FramebufferLimits.validateRect(100, 50, 0, 0, 1, 0))
        assertNull(FramebufferLimits.validateRect(100, 50, Int.MAX_VALUE, 0, 1, 1))
        assertNull(FramebufferLimits.validateRect(100, 50, 10, 10, Int.MAX_VALUE, Int.MAX_VALUE))
        assertNull(FramebufferLimits.validateRect(0, 0, 0, 0, 1, 1))
    }

    private fun parseNativeLimits(): Map<String, Long> {
        var dir: File? = File("").absoluteFile
        var header: File? = null
        while (dir != null) {
            val candidate = File(dir, "native/src/vnc_limits.h")
            if (candidate.isFile) {
                header = candidate
                break
            }
            dir = dir.parentFile
        }
        val text = header?.readText() ?: error("native/src/vnc_limits.h not found")
        val defs = text.lineSequence()
            .map { it.trim() }
            .filter { it.startsWith("#define DVNC_FB_") }
            .associate { line ->
                val rest = line.removePrefix("#define ").trim().split(Regex("\\s+"), limit = 2)
                rest[0] to rest[1].substringBefore("/*").trim()
            }
        val resolved = mutableMapOf<String, Long>()
        fun eval(expr: String): Long {
            val sanitized = expr.replace("LL", "").replace("ll", "")
            val tokens = Regex("""\d+|[A-Za-z_]\w*|[()+*]""").findAll(sanitized).map { it.value }.toList()
            var pos = 0
            lateinit var exprRef: () -> Long
            fun factor(): Long {
                val tok = tokens[pos++]
                return when {
                    tok == "(" -> exprRef().also { require(tokens[pos++] == ")") }
                    tok.all { it.isDigit() } -> tok.toLong()
                    else -> resolved[tok] ?: eval(defs.getValue(tok))
                }
            }
            fun term(): Long {
                var v = factor()
                while (pos < tokens.size && tokens[pos] == "*") {
                    pos++
                    v *= factor()
                }
                return v
            }
            fun expr(): Long {
                var v = term()
                while (pos < tokens.size && tokens[pos] == "+") {
                    pos++
                    v += term()
                }
                return v
            }
            exprRef = ::expr
            return expr()
        }
        for (name in defs.keys) {
            resolved[name] = eval(defs.getValue(name))
        }
        return resolved
    }
}
