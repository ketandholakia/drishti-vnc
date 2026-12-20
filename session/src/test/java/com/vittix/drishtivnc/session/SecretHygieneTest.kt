package com.vittix.drishtivnc.session

import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** DV-03 CP-3 secret lifetime and buffer ownership regression tests (DV-RISK-002/016). */
class SecretHygieneTest {

    private class AskHandle(val done: CountDownLatch, val result: AtomicReference<Any?>) {
        fun awaitDone(): Boolean = done.await(2, TimeUnit.SECONDS)
    }

    private fun startAsk(coordinator: PromptCoordinator, prompt: SessionPrompt): AskHandle {
        val done = CountDownLatch(1)
        val result = AtomicReference<Any?>(null)
        Thread {
            result.set(coordinator.ask(prompt))
            done.countDown()
        }.apply { isDaemon = true }.start()
        return AskHandle(done, result)
    }

    private fun awaitPending(coordinator: PromptCoordinator): PendingPrompt =
        runBlocking { withTimeout(2_000) { coordinator.pending.filterNotNull().first() } }

    private fun assertZeroed(chars: CharArray) {
        assertTrue("buffer should be zeroed: ${chars.contentToString()}", chars.all { it == '\u0000' })
    }

    // ---- SshSecretInput representation and buffer ownership ------------------

    @Test
    fun cp3S01_toStringRedactsSecret() {
        val input = SshSecretInput("synthetic-passphrase-123", true)
        val text = input.toString()
        assertFalse(text.contains("synthetic"))
        assertFalse(text.contains("passphrase"))
        assertFalse(text.contains("123"))
        assertTrue(text.contains("redacted==false") || text.contains("save=true"))
        input.clear()
        assertFalse(input.toString().contains("synthetic"))
    }

    @Test
    fun cp3S02_clearZeroesOwnedBufferAndIsIdempotent() {
        val input = SshSecretInput("synthetic-secret", false)
        assertEquals("synthetic-secret", input.value)
        input.clear()
        assertTrue(input.isCleared)
        assertEquals("", input.value)
        assertTrue(input.takeChars().isEmpty())
        input.clear()
        assertTrue(input.isCleared)
    }

    @Test
    fun cp3S03_takeCharsTransfersOwnership() {
        val input = SshSecretInput("synthetic-transfer", true)
        val taken = input.takeChars()
        assertTrue(input.isCleared)
        assertEquals("synthetic-transfer", String(taken))
        assertTrue(input.takeChars().isEmpty())
        taken.fill('\u0000')
        assertZeroed(taken)
    }

    @Test
    fun cp3S04_constructorCopiesCallerBuffer() {
        val caller = "synthetic-copy".toCharArray()
        val input = SshSecretInput(caller, false)
        caller.fill('\u0000')
        assertEquals("synthetic-copy", input.value)
        input.clear()
    }

    @Test
    fun cp3S05_equalsUsesContentWithoutExposingSecretInToString() {
        assertEquals(SshSecretInput("same", true), SshSecretInput("same", true))
        assertNotEquals(SshSecretInput("same", true), SshSecretInput("same", false))
        assertNotEquals(SshSecretInput("one", false), SshSecretInput("two", false))
    }

    // ---- PromptCoordinator rejection paths clear secrets ---------------------

    @Test
    fun cp3S06_staleIdentitySupplyClearsSecret() {
        val coordinator = PromptCoordinator()
        val ask = startAsk(coordinator, SessionPrompt.SshPassphrase(null, false))
        val pending = awaitPending(coordinator)
        val stale = SshSecretInput("synthetic-stale", false)
        val wrongId = PromptId(pending.id.value + 1_000_000)
        assertFalse(coordinator.supply(wrongId, pending.kind, stale))
        assertTrue(stale.isCleared)
        assertEquals("", stale.value)

        val valid = SshSecretInput("synthetic-good", false)
        assertTrue(coordinator.supply(pending.id, pending.kind, valid))
        assertTrue(ask.awaitDone())
        assertSame(valid, ask.result.get())
        valid.clear()
    }

    @Test
    fun cp3S07_mismatchedKindSupplyClearsSecret() {
        val coordinator = PromptCoordinator()
        val ask = startAsk(coordinator, SessionPrompt.SshPassword(null, false))
        val pending = awaitPending(coordinator)
        val rejected = SshSecretInput("synthetic-wrong-kind", false)
        assertFalse(coordinator.supply(pending.id, PromptKind.SSH_PASSPHRASE, rejected))
        assertTrue(rejected.isCleared)
        assertEquals(pending, coordinator.pending.value)
        assertTrue(coordinator.cancelActive())
        assertTrue(ask.awaitDone())
        assertNull(ask.result.get())
    }

    @Test
    fun cp3S08_duplicateSupplyClearsSecondSecret() {
        val coordinator = PromptCoordinator()
        val ask = startAsk(coordinator, SessionPrompt.SshPassword(null, false))
        val pending = awaitPending(coordinator)
        val first = SshSecretInput("synthetic-first", false)
        assertTrue(coordinator.supply(pending.id, pending.kind, first))
        val second = SshSecretInput("synthetic-second", false)
        assertFalse(coordinator.supply(pending.id, pending.kind, second))
        assertTrue(second.isCleared)
        assertTrue(ask.awaitDone())
        first.clear()
    }

    @Test
    fun cp3S09_cancelledPromptRejectsAndClearsSecret() {
        val coordinator = PromptCoordinator()
        val ask = startAsk(coordinator, SessionPrompt.SshPassword(null, false))
        val pending = awaitPending(coordinator)
        assertTrue(coordinator.cancelActive())
        assertTrue(ask.awaitDone())
        assertNull(ask.result.get())
        val late = SshSecretInput("synthetic-late", false)
        assertFalse(coordinator.supply(pending.id, pending.kind, late))
        assertTrue(late.isCleared)
    }

    @Test
    fun cp3S10_timedOutPromptRejectsAndClearsSecret() {
        val coordinator = PromptCoordinator(timeoutSeconds = 0)
        val ask = startAsk(coordinator, SessionPrompt.SshPassword(null, false))
        assertTrue(ask.awaitDone())
        assertNull(ask.result.get())
        val pending = PendingPrompt(PromptId.next(), PromptKind.SSH_PASSWORD, SessionPrompt.SshPassword(null, false))
        val late = SshSecretInput("synthetic-after-timeout", false)
        assertFalse(coordinator.supply(pending.id, pending.kind, late))
        assertTrue(late.isCleared)
    }

    @Test
    fun cp3S11_replacedPromptRejectsOldPromptSecret() {
        val coordinator = PromptCoordinator()
        val first = startAsk(coordinator, SessionPrompt.SshPassword(null, false))
        val firstPending = awaitPending(coordinator)
        val second = startAsk(coordinator, SessionPrompt.SshPassphrase(null, false))
        val secondPending = runBlocking {
            withTimeout(2_000) {
                coordinator.pending.filterNotNull().first { it.id != firstPending.id }
            }
        }
        assertTrue(first.awaitDone())
        assertNull(first.result.get())
        val old = SshSecretInput("synthetic-old", false)
        assertFalse(coordinator.supply(firstPending.id, firstPending.kind, old))
        assertTrue(old.isCleared)
        val current = SshSecretInput("synthetic-current", false)
        assertTrue(coordinator.supply(secondPending.id, secondPending.kind, current))
        assertTrue(second.awaitDone())
        assertSame(current, second.result.get())
        current.clear()
    }

    @Test
    fun cp3S12_closedCoordinatorRejectsAndClearsSecret() {
        val coordinator = PromptCoordinator()
        coordinator.close()
        val answer = SshSecretInput("synthetic-closed", false)
        assertFalse(coordinator.supply(PromptId.next(), PromptKind.SSH_PASSWORD, answer))
        assertTrue(answer.isCleared)
    }

    // ---- PasswordBroker ownership lifecycle ----------------------------------

    @Test
    fun cp3S13_passwordBrokerTimeoutRejectsAndZeroesLateSupply() {
        val broker = PasswordBroker(timeoutSeconds = 0)
        assertNull(broker.request())
        val late = "synthetic-late".toCharArray()
        assertFalse(broker.supply(late))
        assertZeroed(late)
        assertFalse(broker.acceptsAnswer())
    }

    @Test
    fun cp3S14_passwordBrokerCancelZeroesStoredSecret() {
        val broker = PasswordBroker(timeoutSeconds = 5)
        val stored = "synthetic-stored".toCharArray()
        assertTrue(broker.supply(stored))
        broker.cancel()
        assertZeroed(stored)
        assertNull(broker.request())
        assertFalse(broker.acceptsAnswer())
    }

    @Test
    fun cp3S15_passwordBrokerDuplicateSupplyZeroesSecondSecret() {
        val broker = PasswordBroker(timeoutSeconds = 5)
        val first = "synthetic-first".toCharArray()
        assertTrue(broker.supply(first))
        val second = "synthetic-second".toCharArray()
        assertFalse(broker.supply(second))
        assertZeroed(second)
        val out = broker.request()
        assertSame(first, out)
        out!!.fill('\u0000')
    }

    @Test
    fun cp3S16_passwordBrokerRequestTransfersOwnershipOnce() {
        val broker = PasswordBroker(timeoutSeconds = 5)
        val supplied = "synthetic-auth".toCharArray()
        assertTrue(broker.supply(supplied))
        val consumed = broker.request()
        assertSame(supplied, consumed)
        assertNull(broker.request())
        val more = "synthetic-more".toCharArray()
        assertFalse(broker.supply(more))
        assertZeroed(more)
        consumed!!.fill('\u0000')
        assertZeroed(supplied)
    }

    @Test
    fun cp3S17_disconnectReconnectIsolationBetweenBrokers() {
        val oldBroker = PasswordBroker(timeoutSeconds = 5)
        oldBroker.cancel()

        val newBroker = PasswordBroker(timeoutSeconds = 5)
        val stale = "synthetic-old-session".toCharArray()
        assertFalse(oldBroker.supply(stale))
        assertZeroed(stale)

        val fresh = "synthetic-new-session".toCharArray()
        assertTrue(newBroker.supply(fresh))
        assertNotEquals(oldBroker.id, newBroker.id)
        val consumed = newBroker.request()
        assertEquals("synthetic-new-session", String(consumed!!))
        consumed.fill('\u0000')
    }

    @Test
    fun cp3S18_exceptionPathClearsOwnedBuffer() {
        val input = SshSecretInput("synthetic-exception", false)
        // Mirrors SessionViewModel consumption: the buffer is cleared in finally
        // even when the consumer throws after reading it.
        try {
            val password = input.value
            check(password.isNotEmpty())
            throw IllegalStateException("consumer failed")
        } catch (_: IllegalStateException) {
        } finally {
            input.clear()
        }
        assertTrue(input.isCleared)
        assertEquals("", input.value)
    }

    @Test
    fun cp3S19_concurrentStaleSuppliesOnlyOneWinsAndLosersAreZeroed() {
        val coordinator = PromptCoordinator()
        val ask = startAsk(coordinator, SessionPrompt.SshPassphrase(null, false))
        val pending = awaitPending(coordinator)
        val inputs = List(8) { SshSecretInput("synthetic-race-$it", false) }
        val results = arrayOfNulls<Boolean>(inputs.size)
        val threads = inputs.mapIndexed { index, input ->
            Thread {
                results[index] = coordinator.supply(pending.id, pending.kind, input)
            }.apply { isDaemon = true; start() }
        }
        threads.forEach { it.join(3_000) }
        assertEquals(1, results.count { it == true })
        assertTrue(ask.awaitDone())
        val winner = ask.result.get() as SshSecretInput
        winner.clear()
        // Every winner or loser is either accepted (returned to the caller, then
        // cleared above) or cleared by the coordinator on rejection.
        inputs.forEach { assertTrue(it.isCleared) }
    }

    @Test
    fun cp3S20_submitPasswordBufferCopySurvivesImmediateUiZeroing() {
        val broker = PasswordBroker(timeoutSeconds = 5)
        val caller = "synthetic-vnc-password".toCharArray()
        val owned = takePasswordBuffer(caller)
        assertZeroed(caller)
        // The UI clears its scratch buffer right after onSubmitPassword returns.
        caller.fill('\u0000')
        assertTrue(broker.supply(owned))
        val consumed = broker.request()
        assertEquals("synthetic-vnc-password", String(consumed!!))
        consumed.fill('\u0000')
    }

    @Test
    fun cp3S21_takePasswordBufferReturnsIndependentCopy() {
        val caller = "synthetic-copy-check".toCharArray()
        val owned = takePasswordBuffer(caller)
        assertNotEquals(caller, owned)
        assertEquals("synthetic-copy-check", String(owned))
        owned[0] = 'X'
        assertEquals('X', owned[0])
        assertZeroed(caller)
        owned.fill('\u0000')
    }
}
