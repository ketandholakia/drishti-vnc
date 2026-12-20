package com.vittix.drishtivnc.session

import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

class PromptIdentityTest {

    private fun startAsk(
        coordinator: PromptCoordinator,
        prompt: SessionPrompt,
        kind: PromptKind? = null,
    ): AskHandle {
        val done = CountDownLatch(1)
        val result = AtomicReference<Any?>(null)
        Thread {
            result.set(if (kind == null) coordinator.ask(prompt) else coordinator.ask(prompt, kind))
            done.countDown()
        }.apply { isDaemon = true }.start()
        return AskHandle(done, result)
    }

    private fun thread(block: () -> Unit): Thread =
        Thread(block).apply { isDaemon = true; start() }

    private fun awaitPending(coordinator: PromptCoordinator): PendingPrompt =
        runBlocking { withTimeout(2_000) { coordinator.pending.filterNotNull().first() } }

    private fun awaitReplacement(coordinator: PromptCoordinator, oldId: PromptId): PendingPrompt =
        runBlocking {
            withTimeout(2_000) {
                coordinator.pending.filterNotNull().filter { it.id != oldId }.first()
            }
        }

    private class AskHandle(val done: CountDownLatch, val result: AtomicReference<Any?>) {
        fun awaitDone(): Boolean = done.await(2, TimeUnit.SECONDS)
    }

    @Test
    fun dv02P01_correctResponseAccepted() {
        val coordinator = PromptCoordinator()
        val ask = startAsk(coordinator, SessionPrompt.UnlockSecrets)
        val pending = awaitPending(coordinator)
        assertTrue(coordinator.supply(pending.id, pending.kind, "approved"))
        assertTrue(ask.awaitDone())
        assertEquals("approved", ask.result.get())
        assertNull(coordinator.pending.value)
    }

    @Test
    fun dv02P02_incorrectIdentityRejected() {
        val coordinator = PromptCoordinator()
        val ask = startAsk(coordinator, SessionPrompt.UnlockSecrets)
        val pending = awaitPending(coordinator)
        val wrong = PromptId(pending.id.value + 1_000_000)
        assertFalse(coordinator.supply(wrong, pending.kind, "intruder"))
        assertEquals(1L, ask.done.count)
        assertEquals(pending, coordinator.pending.value)
        assertTrue(coordinator.supply(pending.id, pending.kind, "approved"))
        assertTrue(ask.awaitDone())
        assertEquals("approved", ask.result.get())
    }

    @Test
    fun dv02P03_duplicateResponseIgnored() {
        val coordinator = PromptCoordinator()
        val ask = startAsk(coordinator, SessionPrompt.UnlockSecrets)
        val pending = awaitPending(coordinator)
        assertTrue(coordinator.supply(pending.id, pending.kind, "first"))
        assertFalse(coordinator.supply(pending.id, pending.kind, "second"))
        assertTrue(ask.awaitDone())
        assertEquals("first", ask.result.get())
    }

    @Test
    fun dv02P04_responseAfterCancellationIgnored() {
        val coordinator = PromptCoordinator()
        val ask = startAsk(coordinator, SessionPrompt.UnlockSecrets)
        val pending = awaitPending(coordinator)
        assertTrue(coordinator.cancel(pending.id))
        assertTrue(ask.awaitDone())
        assertNull(ask.result.get())
        assertFalse(coordinator.supply(pending.id, pending.kind, "late"))
        assertNull(coordinator.pending.value)
    }

    @Test
    fun dv02P05_responseFromPreviousAttemptIgnored() {
        val coordinator = PromptCoordinator()
        val first = startAsk(coordinator, SessionPrompt.SshPassword(null, false))
        val firstPending = awaitPending(coordinator)
        assertTrue(coordinator.cancelActive())
        assertTrue(first.awaitDone())
        assertNull(first.result.get())

        val second = startAsk(coordinator, SessionPrompt.SshPassword(null, false))
        val secondPending = awaitPending(coordinator)
        assertNotEquals(firstPending.id, secondPending.id)
        assertFalse(coordinator.supply(firstPending.id, firstPending.kind, SshSecretInput("old", false)))
        assertEquals(1L, second.done.count)
        assertTrue(coordinator.supply(secondPending.id, secondPending.kind, SshSecretInput("new", false)))
        assertTrue(second.awaitDone())
        assertEquals(SshSecretInput("new", false), second.result.get())
    }

    @Test
    fun dv02P06_responseAfterDisconnectIgnored() {
        val coordinator = PromptCoordinator()
        val ask = startAsk(coordinator, SessionPrompt.SshPassphrase(null, false))
        val pending = awaitPending(coordinator)
        // Disconnect releases outstanding waiters through cancelActive().
        assertTrue(coordinator.cancelActive())
        assertTrue(ask.awaitDone())
        assertNull(ask.result.get())
        assertFalse(coordinator.supply(pending.id, pending.kind, SshSecretInput("late", false)))
        assertNull(coordinator.pending.value)
    }

    @Test
    fun dv02P07_replacementPromptRemainsUnaffected() {
        val coordinator = PromptCoordinator()
        val first = startAsk(coordinator, SessionPrompt.SshPassphrase(null, false))
        val firstPending = awaitPending(coordinator)
        val second = startAsk(coordinator, SessionPrompt.SshPassphrase(null, false))
        val secondPending = awaitReplacement(coordinator, firstPending.id)
        assertTrue(first.awaitDone())
        assertNull(first.result.get())
        assertFalse(coordinator.supply(firstPending.id, firstPending.kind, SshSecretInput("stale", false)))
        assertEquals(secondPending, coordinator.pending.value)
        assertTrue(coordinator.supply(secondPending.id, secondPending.kind, SshSecretInput("fresh", false)))
        assertTrue(second.awaitDone())
        assertEquals(SshSecretInput("fresh", false), second.result.get())
        assertNull(coordinator.pending.value)
    }

    @Test
    fun dv02P08_differentPromptTypesIsolated() {
        val coordinator = PromptCoordinator()
        val ask = startAsk(coordinator, SessionPrompt.UnlockSecrets)
        val pending = awaitPending(coordinator)
        assertFalse(coordinator.supply(pending.id, PromptKind.SSH_PASSWORD, "wrong-kind"))
        assertFalse(coordinator.supply(pending.id, PromptKind.SSH_PASSPHRASE, "wrong-kind"))
        assertEquals(1L, ask.done.count)
        assertTrue(coordinator.supply(pending.id, PromptKind.UNLOCK_SECRETS, true))
        assertTrue(ask.awaitDone())
        assertEquals(true, ask.result.get())
    }

    @Test
    fun dv02P09_concurrentAnswerAndCancellation() {
        repeat(50) {
            val coordinator = PromptCoordinator()
            val ask = startAsk(coordinator, SessionPrompt.UnlockSecrets)
            val pending = awaitPending(coordinator)
            val barrier = CyclicBarrier(2)
            val supplyWon = AtomicBoolean(false)
            val cancelWon = AtomicBoolean(false)
            val supplyThread = thread {
                barrier.await()
                supplyWon.set(coordinator.supply(pending.id, pending.kind, "answer"))
            }
            val cancelThread = thread {
                barrier.await()
                cancelWon.set(coordinator.cancel(pending.id))
            }
            supplyThread.join(2_000)
            cancelThread.join(2_000)
            assertTrue(supplyWon.get() != cancelWon.get())
            assertTrue(ask.awaitDone())
            if (supplyWon.get()) assertEquals("answer", ask.result.get()) else assertNull(ask.result.get())
            assertFalse(coordinator.supply(pending.id, pending.kind, "duplicate"))
        }
    }

    @Test
    fun dv02P10_multipleCancellationRequests() {
        val coordinator = PromptCoordinator()
        val ask = startAsk(coordinator, SessionPrompt.UnlockSecrets)
        val pending = awaitPending(coordinator)
        assertTrue(coordinator.cancel(pending.id))
        assertFalse(coordinator.cancel(pending.id))
        assertFalse(coordinator.cancelActive())
        assertTrue(ask.awaitDone())
        assertNull(ask.result.get())
    }

    @Test
    fun dv02P11_activePromptDuringReconnect() {
        val coordinator = PromptCoordinator()
        val first = startAsk(coordinator, SessionPrompt.SshPassword(null, false))
        val firstPending = awaitPending(coordinator)
        assertTrue(coordinator.cancelActive())
        val second = startAsk(coordinator, SessionPrompt.SshPassword(null, false))
        val secondPending = awaitPending(coordinator)
        assertNotEquals(firstPending.id, secondPending.id)
        assertFalse(coordinator.supply(firstPending.id, firstPending.kind, SshSecretInput("stale", false)))
        assertEquals(secondPending, coordinator.pending.value)
        assertTrue(coordinator.supply(secondPending.id, secondPending.kind, SshSecretInput("current", false)))
        assertTrue(first.awaitDone())
        assertTrue(second.awaitDone())
        assertNull(first.result.get())
        assertEquals(SshSecretInput("current", false), second.result.get())
    }

    @Test
    fun dv02P12_brokerClosureReleasesWaiter() {
        val coordinator = PromptCoordinator()
        val ask = startAsk(coordinator, SessionPrompt.UnlockSecrets)
        val pending = awaitPending(coordinator)
        coordinator.close()
        assertTrue(ask.awaitDone())
        assertNull(ask.result.get())
        assertNull(coordinator.pending.value)
        assertFalse(coordinator.supply(pending.id, pending.kind, "after-close"))
        assertNull(coordinator.ask(SessionPrompt.UnlockSecrets))
    }

    @Test
    fun dv02P13_lateResponseAfterTimeout() {
        val published = AtomicReference<PendingPrompt?>(null)
        val publishedLatch = CountDownLatch(1)
        val coordinator = PromptCoordinator(
            timeoutSeconds = 0,
            onPendingChanged = { pending ->
                if (pending != null) {
                    published.set(pending)
                    publishedLatch.countDown()
                }
            },
        )
        val ask = startAsk(coordinator, SessionPrompt.UnlockSecrets)
        assertTrue(publishedLatch.await(2, TimeUnit.SECONDS))
        assertTrue(ask.awaitDone())
        assertNull(ask.result.get())
        val pending = published.get()!!
        assertFalse(coordinator.supply(pending.id, pending.kind, "late"))
        assertNull(coordinator.pending.value)
    }

    @Test
    fun dv02P14_repeatedPromptCreation() {
        val coordinator = PromptCoordinator()
        val ids = mutableSetOf<PromptId>()
        repeat(50) { index ->
            val ask = startAsk(coordinator, SessionPrompt.UnlockSecrets)
            val pending = awaitPending(coordinator)
            assertTrue(ids.add(pending.id))
            assertTrue(coordinator.supply(pending.id, pending.kind, "r$index"))
            assertTrue(ask.awaitDone())
            assertEquals("r$index", ask.result.get())
            assertNull(coordinator.pending.value)
        }
        assertEquals(50, ids.size)
    }

    @Test
    fun dv02P15_sessionIsolation() {
        val sessionA = PromptCoordinator()
        val sessionB = PromptCoordinator()
        val askA = startAsk(sessionA, SessionPrompt.SshPassword(null, false))
        val askB = startAsk(sessionB, SessionPrompt.SshPassword(null, false))
        val pendingA = awaitPending(sessionA)
        val pendingB = awaitPending(sessionB)
        assertNotEquals(pendingA.id, pendingB.id)
        assertFalse(sessionB.supply(pendingA.id, pendingA.kind, SshSecretInput("wrong-session", false)))
        assertEquals(pendingB, sessionB.pending.value)
        assertTrue(sessionB.supply(pendingB.id, pendingB.kind, SshSecretInput("b", false)))
        assertTrue(askB.awaitDone())
        assertEquals(SshSecretInput("b", false), askB.result.get())
        assertEquals(1L, askA.done.count)
        assertTrue(sessionA.supply(pendingA.id, pendingA.kind, SshSecretInput("a", false)))
        assertTrue(askA.awaitDone())
        assertEquals(SshSecretInput("a", false), askA.result.get())
    }

    @Test
    fun dv02P16_invalidResponseCausesNoStateMutation() {
        val coordinator = PromptCoordinator()
        val ask = startAsk(coordinator, SessionPrompt.UnlockSecrets)
        val pending = awaitPending(coordinator)
        assertFalse(coordinator.supply(PromptId(pending.id.value + 1_000_000), pending.kind, "bad-id"))
        assertFalse(coordinator.supply(pending.id, PromptKind.VNC_PASSWORD, "bad-kind"))
        assertFalse(coordinator.cancel(PromptId(pending.id.value + 1_000_000)))
        assertEquals(1L, ask.done.count)
        assertEquals(pending, coordinator.pending.value)
        assertTrue(coordinator.cancel(pending.id))
        assertTrue(ask.awaitDone())
        assertNull(ask.result.get())
    }
}
