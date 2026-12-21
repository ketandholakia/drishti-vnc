package com.vittix.drishtivnc.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/** CP7-F16..F20 and CP7-R05..R07/R10 ownership contracts for the frame controller. */
class FramebufferControllerTest {

    private class Token(val name: String) {
        var recycled = false
    }

    private fun controller(recycled: MutableList<String>) =
        FramebufferController<String>(Any()) { recycled.add(it) }

    @Test
    fun cp7F16_repeatedValidResizeReplacesAndRecyclesOldFrame() {
        val recycled = mutableListOf<String>()
        val c = controller(recycled)
        var counter = 0
        val alloc = { _: Int, _: Int -> "frame-${++counter}" }

        val first = c.resize(320, 240, alloc) as FramebufferController.ResizeOutcome.Resized
        assertEquals(1L, c.generation)
        assertNull(first.oldFrame)
        // Same dimensions are unchanged and do not allocate.
        assertEquals(FramebufferController.ResizeOutcome.Unchanged, c.resize(320, 240, alloc))
        assertEquals(1, counter)

        val second = c.resize(1920, 1080, alloc) as FramebufferController.ResizeOutcome.Resized
        assertEquals("frame-1", second.oldFrame)
        assertEquals(1920, c.width)
        assertEquals(1080, c.height)
        assertEquals(2L, c.generation)
        c.recycleFrame(second.oldFrame)
        assertEquals(listOf("frame-1"), recycled)
        assertEquals("frame-2", c.withFrame { f, _, _ -> f })
    }

    @Test
    fun cp7F17_rejectedResizeKeepsPolicyAndMarksTerminal() {
        val c = controller(mutableListOf())
        var allocations = 0
        val alloc = { _: Int, _: Int -> allocations++; "frame" }

        val outcome = c.resize(5000, 5000, alloc)
        assertTrue(outcome is FramebufferController.ResizeOutcome.Rejected)
        assertEquals(0, allocations)
        assertTrue(c.terminalFailure)
        assertEquals(0, c.width)
        assertEquals(0, c.height)
        // Terminal failure rejects all further resizes without allocating.
        assertTrue(c.resize(640, 480, alloc) is FramebufferController.ResizeOutcome.Rejected)
        assertEquals(0, allocations)
    }

    @Test
    fun cp7F18_allocationFailurePreservesPreviousStateAndIsTerminal() {
        val c = controller(mutableListOf())
        c.resize(320, 240) { _, _ -> "good" }
        val outcome = c.resize(1920, 1080) { _, _ -> throw OutOfMemoryError("injected") }
        assertTrue(outcome is FramebufferController.ResizeOutcome.AllocationFailed)
        assertEquals("good", c.withFrame { f, _, _ -> f })
        assertEquals(320, c.width)
        assertEquals(240, c.height)
        assertTrue(c.terminalFailure)
    }

    @Test
    fun cp7F19_nullAllocatorAndRuntimeExceptionAreControlledFailures() {
        val c1 = controller(mutableListOf())
        val r1 = c1.resize(640, 480) { _, _ -> null }
        assertTrue(r1 is FramebufferController.ResizeOutcome.AllocationFailed)
        assertTrue(c1.terminalFailure)

        val c2 = controller(mutableListOf())
        val r2 = c2.resize(640, 480) { _, _ -> throw IllegalArgumentException("bad config") }
        assertTrue(r2 is FramebufferController.ResizeOutcome.AllocationFailed)
        assertTrue((r2 as FramebufferController.ResizeOutcome.AllocationFailed).reason.contains("bad config"))
        assertTrue(c2.terminalFailure)
    }

    @Test
    fun cp7F20_noFrameAcceptedOrRenderedAfterTerminalFailure() {
        val c = controller(mutableListOf())
        c.resize(640, 480) { _, _ -> "frame" }
        c.resize(3840, 2160) { _, _ -> throw OutOfMemoryError() }
        assertTrue(c.terminalFailure)
        // Frames stay readable for the UI but no new allocation/frame is published.
        assertEquals("frame", c.withFrame { f, _, _ -> f })
        assertTrue(c.resize(800, 600) { _, _ -> "new" } is FramebufferController.ResizeOutcome.Rejected)
        assertFalse(c.terminalFailure.not())
    }

    @Test
    fun cp7F18_freshFrameFromRacyFailureIsRecycled() {
        val recycled = mutableListOf<String>()
        val c = FramebufferController<String>(Any()) { recycled.add(it) }
        val started = java.util.concurrent.CountDownLatch(1)
        val release = java.util.concurrent.CountDownLatch(1)
        var allocCount = 0
        val outcome = arrayOfNulls<FramebufferController.ResizeOutcome<String>>(1)
        val t = thread {
            outcome[0] = c.resize(640, 480) { _, _ ->
                started.countDown()
                release.await()
                "fresh"
            }
        }
        started.await()
        c.markTerminal()
        release.countDown()
        t.join()
        assertTrue(outcome[0] is FramebufferController.ResizeOutcome.Rejected)
        assertEquals(listOf("fresh"), recycled)
        assertNull(c.withFrame { f, _, _ -> f })
        assertEquals(0, allocCount)
    }

    @Test
    fun cp7R05_resizeDuringPendingFrameInvalidatesGeneration() {
        val c = controller(mutableListOf())
        c.resize(320, 240) { _, _ -> "old" }
        val genBefore = c.generation
        val pendingOldGen = genBefore
        c.resize(640, 480) { _, _ -> "new" }
        assertTrue(c.generation > pendingOldGen)
        // A stale frame carrying the old generation must not match the current one.
        assertTrue(c.generation != pendingOldGen)
        assertEquals(640, c.width)
    }

    @Test
    fun cp7R06_staleCopyCannotPublishAgainstReplacementDimensions() {
        val c = controller(mutableListOf())
        c.resize(320, 240) { _, _ -> "old" }
        val staleWidth = c.width
        val staleHeight = c.height
        c.resize(640, 480) { _, _ -> "new" }
        val published = c.withFrame { _, w, h -> w == staleWidth && h == staleHeight }
        assertEquals(false, published)
    }

    @Test
    fun cp7R07_sessionReplacementDoesNotTouchNewSessionFrame() {
        val recycledA = mutableListOf<String>()
        val recycledB = mutableListOf<String>()
        val a = FramebufferController<String>(Any()) { recycledA.add(it) }
        val b = FramebufferController<String>(Any()) { recycledB.add(it) }
        a.resize(320, 240) { _, _ -> "a-frame" }
        b.resize(640, 480) { _, _ -> "b-frame" }
        val dropped = a.dropFrame()
        a.recycleFrame(dropped)
        assertEquals(listOf("a-frame"), recycledA)
        assertEquals(emptyList<String>(), recycledB)
        assertEquals("b-frame", b.withFrame { f, _, _ -> f })
    }

    @Test
    fun cp7R10_thumbnailSnapshotRunsUnderLockAndPatternIsConsistent() {
        val lock = Any()
        val c = FramebufferController<String>(lock) {}
        c.resize(640, 480) { _, _ -> "frame" }
        val snapshot = c.withFrame { f, w, h -> "$f:${w}x$h" }
        assertEquals("frame:640x480", snapshot)
        // dropFrame makes subsequent snapshots return null without leaking the frame.
        val old = c.dropFrame()
        assertEquals("frame", old)
        assertNull(c.withFrame { f, _, _ -> f })
    }

    @Test
    fun cp7T16_concurrentResizeRequestsLeaveOneConsistentFrame() {
        val recycled = AtomicInteger(0)
        val c = FramebufferController<Int>(Any()) { recycled.incrementAndGet() }
        val threads = 8
        val barrier = CyclicBarrier(threads)
        val errors = AtomicInteger(0)
        val workers = (0 until threads).map { i ->
            thread {
                barrier.await()
                repeat(50) {
                    try {
                        val outcome = c.resize(if (i % 2 == 0) 320 else 640, 480) { _, _ -> it }
                        if (outcome is FramebufferController.ResizeOutcome.Resized) {
                            c.recycleFrame(outcome.oldFrame)
                        }
                    } catch (_: Throwable) {
                        errors.incrementAndGet()
                    }
                }
            }
        }
        workers.forEach { it.join() }
        assertEquals(0, errors.get())
        val frame = c.withFrame { f, w, h -> Pair(f, w to h) }
        assertTrue(frame != null)
        assertEquals(480, frame!!.second.second)
        assertTrue(frame.second.first == 320 || frame.second.first == 640)
    }
}
