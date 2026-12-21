package com.vittix.drishtivnc.core

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

/** CP7-F17/F19/F20/R06/R07: VncSession allocation failure and terminal state. */
class VncSessionFramebufferTest {

    private fun session(allocator: (Int, Int) -> android.graphics.Bitmap?) = VncSession(
        config = VncConfig(host = "192.0.2.10", port = 5900),
        passwordProvider = { null },
        frameAllocator = allocator,
    )

    @Test
    fun cp7F17_policyRejectedResizeReportsErrorWithoutAllocating() = runBlocking {
        val allocations = AtomicInteger(0)
        val s = session { _, _ -> allocations.incrementAndGet(); null }
        s.onDesktopResized(5000, 5000)
        assertEquals(0, allocations.get())
        val error = s.events.first() as VncEvent.Error
        assertEquals(VncErrorKind.PROTOCOL, error.kind)
        assertTrue(error.message.contains("Rejected framebuffer"))
        assertEquals(0, s.width)
        assertEquals(0, s.height)
    }

    @Test
    fun cp7F19_injectedOutOfMemoryReportsSessionErrorAndTerminates() = runBlocking {
        val allocations = AtomicInteger(0)
        val s = session { _, _ ->
            allocations.incrementAndGet()
            throw OutOfMemoryError("injected")
        }
        s.onDesktopResized(1920, 1080)
        val error = s.events.first() as VncEvent.Error
        assertEquals(VncErrorKind.UNKNOWN, error.kind)
        assertTrue(error.message.contains("out of memory"))
        // Terminal failure: further resize attempts never allocate again.
        s.onDesktopResized(640, 480)
        assertEquals(1, allocations.get())
    }

    @Test
    fun cp7F20_nullBitmapOrInvalidSizeFailsClosedAndStopsFrameAcceptance() = runBlocking {
        val s = session { _, _ -> null }
        s.onDesktopResized(640, 480)
        val error = s.events.first() as VncEvent.Error
        assertTrue(error.message.contains("allocation failed") || error.message.contains("allocator returned null"))
        // Frames are rejected without closing state; no bitmap exists.
        s.onFramebufferUpdated(0, 0, 10, 10)
        assertEquals(0, s.width)
        assertEquals(0, s.height)

        val bad = session { _, _ -> null }
        bad.onDesktopResized(0, 480)
        val badError = bad.events.first() as VncEvent.Error
        assertTrue(badError.message.contains("invalid dimensions"))
        bad.onDesktopResized(-5, 480)
        assertEquals(0, bad.width)
    }

    @Test
    fun cp7R03_outOfBoundsFramesAreDroppedBeforeLock() {
        val s = session { _, _ -> null }
        // No frame is ever published for invalid rectangles.
        s.onFramebufferUpdated(Int.MAX_VALUE, 0, 10, 10)
        s.onFramebufferUpdated(0, 0, 0, 10)
        assertFalse(s.firstFrameReady.value)
    }
}
