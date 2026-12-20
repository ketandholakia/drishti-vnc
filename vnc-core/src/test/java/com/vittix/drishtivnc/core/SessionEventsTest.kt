package com.vittix.drishtivnc.core

import android.graphics.Rect
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/**
 * Deterministic JVM regression tests for [SessionEvents] (DV01-E01..E24).
 *
 * Scope note: JVM tests verify event delivery, ordering, coalescing, bounds,
 * and shutdown invariants only — they do not prove Android Bitmap rendering.
 */
class SessionEventsTest {

    private fun frame(stamp: Long) = VncEvent.FramebufferUpdated(Rect(), stamp)

    // DV01-E01
    @Test
    fun emptyQueueCompletesOnClose() = runBlocking {
        val route = SessionEvents()
        route.close()
        assertEquals(emptyList<VncEvent>(), route.events.toList())
        assertEquals(0, route.pendingCount())
        assertFalse(route.isFramePending())
    }

    // DV01-E02
    @Test
    fun singleFramebufferUpdateDelivered() = runBlocking {
        val route = SessionEvents()
        assertTrue(route.offer(frame(42L)))
        assertEquals(1, route.pendingCount())
        assertTrue(route.isFramePending())
        route.close()
        val received = route.events.toList()
        assertEquals(1, received.size)
        assertEquals(42L, (received.single() as VncEvent.FramebufferUpdated).receivedNanos)
        assertFalse(route.isFramePending())
    }

    // DV01-E03
    @Test
    fun tenThousandConsecutiveFramesCoalesceToOne() = runBlocking {
        val route = SessionEvents()
        repeat(10_000) { route.offer(frame(it.toLong())) }
        assertEquals(1, route.pendingCount())
        assertTrue(route.isFramePending())
        route.close()
        val received = route.events.toList()
        assertEquals(1, received.size)
        assertFalse(route.isFramePending())
    }

    // DV01-E04
    @Test
    fun hundredThousandConsecutiveFramesCoalesceToOne() = runBlocking {
        val route = SessionEvents()
        repeat(100_000) { route.offer(frame(it.toLong())) }
        assertEquals(1, route.pendingCount())
        route.close()
        val received = route.events.toList()
        assertEquals(1, received.size)
    }

    // DV01-E05
    @Test
    fun frameBurstFollowedByErrorDeliversError() = runBlocking {
        val route = SessionEvents()
        repeat(512) { route.offer(frame(it.toLong())) }
        val error = VncEvent.Error(VncErrorKind.PROTOCOL, "boom")
        assertTrue(route.offer(error))
        route.close()
        val received = route.events.toList()
        assertEquals(error, received.last())
        assertEquals(1, received.count { it is VncEvent.FramebufferUpdated })
    }

    // DV01-E06
    @Test
    fun frameBurstFollowedByDisconnectedDeliversDisconnected() = runBlocking {
        val route = SessionEvents()
        repeat(512) { route.offer(frame(it.toLong())) }
        assertTrue(route.offer(VncEvent.Disconnected))
        route.close()
        val received = route.events.toList()
        assertEquals(VncEvent.Disconnected, received.last())
        assertEquals(1, received.count { it is VncEvent.FramebufferUpdated })
    }

    // DV01-E07
    @Test
    fun frameBurstFollowedBySecurityChangedDeliversSecurityChanged() = runBlocking {
        val route = SessionEvents()
        repeat(512) { route.offer(frame(it.toLong())) }
        val sec = VncEvent.SecurityChanged(VncSecurityState.ENCRYPTED_VERIFIED, false)
        assertTrue(route.offer(sec))
        route.close()
        val received = route.events.toList()
        assertEquals(sec, received.last())
        assertEquals(1, received.count { it is VncEvent.FramebufferUpdated })
    }

    // DV01-E08
    @Test
    fun connectedFollowedByFrameBurstPreservesConnectedFirst() = runBlocking {
        val route = SessionEvents()
        assertTrue(route.offer(VncEvent.Connected))
        repeat(256) { route.offer(frame(it.toLong())) }
        route.close()
        val received = route.events.toList()
        assertEquals(VncEvent.Connected, received.first())
        assertEquals(1, received.count { it is VncEvent.FramebufferUpdated })
    }

    // DV01-E09
    @Test
    fun errorFollowedByDisconnectedPreservesOrder() = runBlocking {
        val route = SessionEvents()
        val error = VncEvent.Error(VncErrorKind.TLS_FAILED, "handshake failed")
        assertTrue(route.offer(error))
        assertTrue(route.offer(VncEvent.Disconnected))
        route.close()
        assertEquals(listOf(error, VncEvent.Disconnected), route.events.toList())
    }

    // DV01-E10
    @Test
    fun resizeDuringFrameBurstKeepsPostResizeFrameAndBoundsRepeatedResizes() = runBlocking {
        val route = SessionEvents()
        repeat(100) { route.offer(frame(it.toLong())) }
        val resize = VncEvent.DesktopResized(1920, 1080)
        assertTrue(route.offer(resize))
        assertTrue(route.offer(frame(1000L)))
        assertEquals(3, route.pendingCount())
        route.close()
        val received = route.events.toList()
        assertEquals(1, received.indexOf(resize))
        assertEquals(1000L, (received.last() as VncEvent.FramebufferUpdated).receivedNanos)

        // Repeated resize/frame alternation stays bounded.
        val flood = SessionEvents()
        repeat(5_000) {
            flood.offer(VncEvent.DesktopResized(100 + it, 100 + it))
            flood.offer(frame(it.toLong()))
        }
        assertTrue("Expected bounded queue under resize flood, got ${flood.pendingCount()}", flood.pendingCount() <= 2)
        flood.close()
        val drained = flood.events.toList()
        assertEquals(VncEvent.DesktopResized(5099, 5099), drained.first { it is VncEvent.DesktopResized })
        assertEquals(4999L, (drained.last() as VncEvent.FramebufferUpdated).receivedNanos)
    }

    // DV01-E11
    @Test
    fun interleavedLifecycleAndFrameEventsPreserveOrder() = runBlocking {
        val route = SessionEvents()
        val sec = VncEvent.SecurityChanged(VncSecurityState.ENCRYPTED_NOT_VERIFIED, false)
        val resize = VncEvent.DesktopResized(1280, 720)
        val cut = VncEvent.ServerCutText("clip")
        val err = VncEvent.Error(VncErrorKind.AUTH_FAILED, "bad password")
        route.offer(sec)
        route.offer(VncEvent.Connected)
        route.offer(frame(1L))
        route.offer(resize)
        route.offer(frame(2L))
        route.offer(cut)
        route.offer(err)
        route.offer(VncEvent.Disconnected)
        route.close()
        val received = route.events.toList()
        assertEquals(
            listOf(sec, VncEvent.Connected, resize, cut, err, VncEvent.Disconnected),
            received.filterNot { it is VncEvent.FramebufferUpdated },
        )
        assertEquals(2, received.count { it is VncEvent.FramebufferUpdated })
        assertTrue(received.indexOfFirst { it is VncEvent.FramebufferUpdated } < received.indexOf(resize))
        assertTrue(received.indexOfLast { it is VncEvent.FramebufferUpdated } > received.indexOf(resize))
    }

    // DV01-E12 & DV01-E13 & DV01-E20
    @Test
    fun frameArrivingDuringConsumptionTriggersFollowUpNotification() = runBlocking {
        val route = SessionEvents()
        val firstEntered = CompletableDeferred<Unit>()
        val releaseFirst = CompletableDeferred<Unit>()
        val receivedStamps = mutableListOf<Long>()

        val collector = launch(Dispatchers.Default) {
            route.events.collect { event ->
                if (event is VncEvent.FramebufferUpdated) {
                    receivedStamps += event.receivedNanos
                    if (event.receivedNanos == 1L) {
                        firstEntered.complete(Unit)
                        releaseFirst.await()
                    }
                }
            }
        }

        assertTrue(route.offer(frame(1L)))
        firstEntered.await()
        // Frame 1 has been polled (flag reset), so Frame 2 must be queued while Frame 1 is consumed.
        assertFalse(route.isFramePending())
        assertTrue(route.offer(frame(2L)))
        // Frame 3 coalesces behind Frame 2 while Frame 1 is still executing.
        assertFalse(route.offer(frame(3L)))
        assertEquals(1, route.pendingCount())
        releaseFirst.complete(Unit)
        route.close()
        collector.join()

        assertEquals(listOf(1L, 2L), receivedStamps)
        assertFalse(route.isFramePending())
    }

    // DV01-E14
    @Test
    fun slowCollectorNeverCausesUnboundedQueueGrowth() = runBlocking {
        val route = SessionEvents()
        val gate = CompletableDeferred<Unit>()
        val firstSeen = CompletableDeferred<Unit>()
        val collected = mutableListOf<VncEvent>()

        val collector = launch(Dispatchers.Default) {
            route.events.collect { event ->
                collected += event
                if (collected.size == 1) {
                    firstSeen.complete(Unit)
                    gate.await()
                }
            }
        }

        route.offer(VncEvent.Connected)
        firstSeen.await()
        repeat(10_000) { route.offer(frame(it.toLong())) }
        repeat(100) { route.offer(VncEvent.ServerCutText("clip-$it")) }
        repeat(100) { route.offer(VncEvent.DesktopResized(800 + it, 600)) }
        repeat(100) { route.offer(VncEvent.Error(VncErrorKind.UNKNOWN, "err-$it")) }
        route.offer(VncEvent.Disconnected)

        // 1 Connected + 1 Disconnected + 1 SecurityChanged + 1 ServerCutText + 1 DesktopResized
        // + 2 FramebufferUpdated (one on each side of a resize) + MAX_QUEUED_ERRORS errors.
        val maxExpected = 1 + 1 + 1 + 1 + 1 + 2 + SessionEvents.MAX_QUEUED_ERRORS
        assertTrue("Queue exceeded bound: ${route.pendingCount()} > $maxExpected", route.pendingCount() <= maxExpected)
        gate.complete(Unit)
        route.close()
        collector.join()

        assertEquals(VncEvent.Connected, collected.first())
        assertEquals(VncEvent.Disconnected, collected.last())
        assertEquals(VncEvent.ServerCutText("clip-99"), collected.filterIsInstance<VncEvent.ServerCutText>().single())
        assertEquals(VncEvent.DesktopResized(899, 600), collected.filterIsInstance<VncEvent.DesktopResized>().single())
        val errors = collected.filterIsInstance<VncEvent.Error>()
        assertEquals(SessionEvents.MAX_QUEUED_ERRORS, errors.size)
        assertEquals("err-0", errors.first().message)
        assertEquals("err-99", errors.last().message)
    }

    // DV01-E15
    @Test
    fun collectorCancellationLeavesQueueStateConsistent() = runBlocking {
        val route = SessionEvents()
        val firstSeen = CompletableDeferred<Unit>()
        val collector = launch(Dispatchers.Default) {
            route.events.collect { event ->
                if (event is VncEvent.FramebufferUpdated) {
                    firstSeen.complete(Unit)
                    CompletableDeferred<Unit>().await()
                }
            }
        }
        route.offer(frame(1L))
        firstSeen.await()
        collector.cancel()
        collector.join()

        // After cancellation, framePending must not be stuck true with an empty queue.
        assertFalse(route.isFramePending())
        assertTrue(route.offer(frame(2L)))
        route.close()
        val remaining = route.events.toList()
        assertEquals(1, remaining.size)
        assertEquals(2L, (remaining.single() as VncEvent.FramebufferUpdated).receivedNanos)
    }

    // DV01-E16
    @Test
    fun closeWithPendingEventsDrainsBufferedEvents() = runBlocking {
        val route = SessionEvents()
        route.offer(VncEvent.Connected)
        route.offer(frame(7L))
        route.offer(VncEvent.Disconnected)
        route.close()
        val drained = route.events.toList()
        assertEquals(3, drained.size)
        assertEquals(VncEvent.Connected, drained[0])
        assertEquals(7L, (drained[1] as VncEvent.FramebufferUpdated).receivedNanos)
        assertEquals(VncEvent.Disconnected, drained[2])
    }

    // DV01-E17
    @Test
    fun offerAfterCloseReturnsFalseAndDoesNotMutateState() = runBlocking {
        val route = SessionEvents()
        route.close()
        assertFalse(route.offer(frame(1L)))
        assertFalse(route.offer(VncEvent.Connected))
        assertFalse(route.offer(VncEvent.Error(VncErrorKind.PROTOCOL, "late")))
        assertFalse(route.offer(VncEvent.Disconnected))
        assertFalse(route.isFramePending())
        assertEquals(0, route.pendingCount())
        assertEquals(emptyList<VncEvent>(), route.events.toList())
    }

    // DV01-E18
    @Test
    fun repeatedCloseIsIdempotent() = runBlocking {
        val route = SessionEvents()
        route.offer(VncEvent.Disconnected)
        repeat(10) { route.close() }
        assertEquals(listOf<VncEvent>(VncEvent.Disconnected), route.events.toList())
    }

    // DV01-E19 & DV01-E24
    @Test
    fun concurrentProducersAndCloseMaintainInvariants() = runBlocking {
        val route = SessionEvents()
        val threads = 4
        val perThread = 2_000
        val barrier = CyclicBarrier(threads)
        val done = CountDownLatch(threads)
        val errors = AtomicInteger(0)

        val collected = mutableListOf<VncEvent>()
        val collector = launch(Dispatchers.Default) {
            route.events.collect { collected += it }
        }

        val workers = (0 until threads).map { id ->
            thread(start = true) {
                try {
                    barrier.await(5, TimeUnit.SECONDS)
                    repeat(perThread) { i ->
                        if (i % 500 == 0) route.offer(VncEvent.ServerCutText("t$id-$i"))
                        route.offer(frame((id * perThread + i).toLong()))
                    }
                    if (id == 0) {
                        route.offer(VncEvent.Error(VncErrorKind.PROTOCOL, "concurrent-err"))
                        route.offer(VncEvent.Disconnected)
                        route.close()
                    }
                } catch (_: Throwable) {
                    errors.incrementAndGet()
                } finally {
                    done.countDown()
                }
            }
        }

        assertTrue(done.await(10, TimeUnit.SECONDS))
        workers.forEach { it.join() }
        route.close()
        collector.join()

        assertEquals(0, errors.get())
        assertFalse(route.isFramePending())
        assertEquals(0, route.pendingCount())
    }

    // DV01-E22
    @Test
    fun repeatedClipboardEventsCoalesceToLatest() = runBlocking {
        val route = SessionEvents()
        repeat(1_000) { route.offer(VncEvent.ServerCutText("payload-$it")) }
        route.offer(VncEvent.Disconnected)
        assertEquals(2, route.pendingCount())
        route.close()
        val received = route.events.toList()
        assertEquals(
            listOf(VncEvent.ServerCutText("payload-999"), VncEvent.Disconnected),
            received,
        )
    }

    // DV01-R2-E01
    @Test
    fun hundredThousandResizeEventsStayBounded() = runBlocking {
        val route = SessionEvents()
        repeat(100_000) { route.offer(VncEvent.DesktopResized(640 + it, 480)) }
        assertEquals(1, route.pendingCount())
        route.close()
        val received = route.events.toList()
        assertEquals(listOf<VncEvent>(VncEvent.DesktopResized(640 + 99_999, 480)), received)
        assertFalse(route.isFramePending())
    }

    // DV01-R2-E02
    @Test
    fun errorSaturationPreservesRootCauseAndLatestError() = runBlocking {
        val route = SessionEvents()
        repeat(20) { route.offer(VncEvent.Error(VncErrorKind.UNKNOWN, "err-$it")) }
        assertEquals(SessionEvents.MAX_QUEUED_ERRORS, route.pendingCount())
        route.close()
        val errors = route.events.toList().filterIsInstance<VncEvent.Error>()
        assertEquals(SessionEvents.MAX_QUEUED_ERRORS, errors.size)
        assertEquals("err-0", errors.first().message)
        assertEquals("err-1", errors[1].message)
        assertEquals("err-14", errors[SessionEvents.MAX_QUEUED_ERRORS - 2].message)
        assertEquals("err-19", errors.last().message)
    }

    // DV01-R2-E03
    @Test
    fun errorsSaturatedThenDisconnectedPreservesTerminalOrder() = runBlocking {
        val route = SessionEvents()
        repeat(32) { route.offer(VncEvent.Error(VncErrorKind.PROTOCOL, "e-$it")) }
        assertTrue(route.offer(VncEvent.Disconnected))
        route.close()
        val received = route.events.toList()
        assertEquals(SessionEvents.MAX_QUEUED_ERRORS + 1, received.size)
        val errors = received.dropLast(1).filterIsInstance<VncEvent.Error>()
        assertEquals("e-0", errors.first().message)
        assertEquals("e-31", errors.last().message)
        assertEquals(VncEvent.Disconnected, received.last())
    }

    // DV01-R2-E04
    @Test
    fun duplicateErrorCallbacksStayBounded() = runBlocking {
        val route = SessionEvents()
        val duplicate = VncEvent.Error(VncErrorKind.UNKNOWN, "same")
        val accepted = (0 until 100).count { route.offer(duplicate) }
        assertEquals(SessionEvents.MAX_QUEUED_ERRORS, route.pendingCount())
        assertTrue(accepted >= SessionEvents.MAX_QUEUED_ERRORS)
        route.close()
        val errors = route.events.toList()
        assertEquals(SessionEvents.MAX_QUEUED_ERRORS, errors.size)
        assertTrue(errors.all { it == duplicate })
    }

    // DV01-R2-E05
    @Test
    fun resizeReplacementKeepsPostResizeFrameDeliverable() = runBlocking {
        val route = SessionEvents()
        assertTrue(route.offer(VncEvent.Connected))
        assertTrue(route.offer(frame(1L)))
        assertTrue(route.offer(VncEvent.DesktopResized(800, 600)))
        assertTrue(route.offer(frame(2L)))
        assertTrue(route.offer(VncEvent.DesktopResized(1024, 768)))
        assertTrue(route.offer(frame(3L)))
        assertEquals(3, route.pendingCount())
        assertTrue(route.isFramePending())
        route.close()
        val received = route.events.toList()
        assertEquals(3, received.size)
        assertEquals(VncEvent.Connected, received[0])
        assertEquals(VncEvent.DesktopResized(1024, 768), received[1])
        assertEquals(3L, (received[2] as VncEvent.FramebufferUpdated).receivedNanos)
        assertFalse(route.isFramePending())
    }

    // DV01-R2-E06
    @Test
    fun producerDoesNotBlockWhenCollectorIsCancelled() = runBlocking {
        val route = SessionEvents()
        val firstSeen = CompletableDeferred<Unit>()
        val collector = launch(Dispatchers.Default) {
            route.events.collect { event ->
                if (event is VncEvent.FramebufferUpdated) {
                    firstSeen.complete(Unit)
                    CompletableDeferred<Unit>().await()
                }
            }
        }
        assertTrue(route.offer(frame(1L)))
        firstSeen.await()
        collector.cancel()
        collector.join()

        val producerDone = CountDownLatch(1)
        val producerFailure = AtomicInteger(0)
        thread(start = true) {
            try {
                repeat(100_000) { route.offer(frame(it.toLong())) }
                route.offer(VncEvent.Error(VncErrorKind.PROTOCOL, "terminal"))
                route.offer(VncEvent.Disconnected)
            } catch (_: Throwable) {
                producerFailure.incrementAndGet()
            } finally {
                producerDone.countDown()
            }
        }
        assertTrue("Producer blocked after collector cancellation", producerDone.await(10, TimeUnit.SECONDS))
        assertEquals(0, producerFailure.get())
        route.close()
        val received = route.events.toList()
        assertEquals(1, received.count { it is VncEvent.FramebufferUpdated })
        assertTrue(received.any { it is VncEvent.Error && it.message == "terminal" })
        assertEquals(VncEvent.Disconnected, received.last())
    }

    // DV01-E23
    @Test
    fun separateSessionEventsInstancesAreIsolated() = runBlocking {
        val first = SessionEvents()
        val second = SessionEvents()
        first.offer(VncEvent.Error(VncErrorKind.AUTH_FAILED, "first"))
        first.offer(VncEvent.Disconnected)
        second.offer(VncEvent.Connected)
        second.offer(frame(99L))
        first.close()
        second.close()
        assertEquals(
            listOf(VncEvent.Error(VncErrorKind.AUTH_FAILED, "first"), VncEvent.Disconnected),
            first.events.toList(),
        )
        val secondEvents = second.events.toList()
        assertEquals(VncEvent.Connected, secondEvents[0])
        assertEquals(99L, (secondEvents[1] as VncEvent.FramebufferUpdated).receivedNanos)
    }
}
