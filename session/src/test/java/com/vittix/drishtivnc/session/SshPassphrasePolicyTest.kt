package com.vittix.drishtivnc.session

import com.vittix.drishtivnc.core.VncErrorKind
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class SshPassphrasePolicyTest {

    private fun thread(block: () -> Unit): Thread =
        Thread(block).apply { isDaemon = true; start() }

    private fun awaitPending(coordinator: PromptCoordinator): PendingPrompt =
        runBlocking { withTimeout(2_000) { coordinator.pending.filterNotNull().first() } }

    private fun alwaysLocked(passphrases: List<String>): SshKeyAuthFlow<Unit> {
        val index = AtomicInteger(0)
        return SshKeyAuthFlow(
            open = { SshKeyAuthResult.Locked() },
            prompt = { SshPassphraseAnswer.Submitted(passphrases[index.getAndIncrement()], false) },
        )
    }

    @Test
    fun dv02S01_correctFirstPassphrase() {
        var prompts = 0
        val flow = SshKeyAuthFlow<Unit>(
            open = { pass -> if (pass == "good") SshKeyAuthResult.Connected(Unit) else SshKeyAuthResult.Locked() },
            prompt = {
                prompts++
                SshPassphraseAnswer.Submitted("good", false)
            },
        )
        val outcome = flow.run(null)
        assertTrue(outcome is SshKeyAuthOutcome.Connected)
        assertEquals(1, prompts)
    }

    @Test
    fun dv02S02_incorrectAttemptFollowedBySuccess() {
        val given = ArrayDeque(listOf("wrong", "good"))
        var prompts = 0
        val flow = SshKeyAuthFlow<Unit>(
            open = { pass -> if (pass == "good") SshKeyAuthResult.Connected(Unit) else SshKeyAuthResult.Locked() },
            prompt = {
                prompts++
                SshPassphraseAnswer.Submitted(given.removeFirst(), false)
            },
        )
        assertTrue(flow.run(null) is SshKeyAuthOutcome.Connected)
        assertEquals(2, prompts)
    }

    @Test
    fun dv02S03_successOnFinalPermittedAttempt() {
        val given = ArrayDeque(listOf("wrong-1", "wrong-2", "good"))
        var prompts = 0
        val flow = SshKeyAuthFlow<Unit>(
            open = { pass -> if (pass == "good") SshKeyAuthResult.Connected(Unit) else SshKeyAuthResult.Locked() },
            prompt = {
                prompts++
                SshPassphraseAnswer.Submitted(given.removeFirst(), false)
            },
        )
        assertTrue(flow.run(null) is SshKeyAuthOutcome.Connected)
        assertEquals(MAX_SSH_PASSPHRASE_ATTEMPTS, prompts)
    }

    @Test
    fun dv02S04_attemptExhaustion() {
        var prompts = 0
        var opens = 0
        val flow = SshKeyAuthFlow<Unit>(
            open = {
                opens++
                SshKeyAuthResult.Locked()
            },
            prompt = {
                prompts++
                SshPassphraseAnswer.Submitted("attempt-$prompts", false)
            },
        )
        val outcome = flow.run(null)
        assertEquals(SshKeyAuthOutcome.Exhausted(MAX_SSH_PASSPHRASE_ATTEMPTS), outcome)
        assertEquals(MAX_SSH_PASSPHRASE_ATTEMPTS, prompts)
        assertEquals(MAX_SSH_PASSPHRASE_ATTEMPTS + 1, opens)
    }

    @Test
    fun dv02S05_noPromptAfterExhaustion() {
        val attempts = mutableListOf<String?>()
        var prompts = 0
        val flow = SshKeyAuthFlow<Unit>(
            open = { pass ->
                attempts.add(pass)
                SshKeyAuthResult.Locked()
            },
            prompt = {
                prompts++
                SshPassphraseAnswer.Submitted("p$prompts", false)
            },
        )
        assertEquals(SshKeyAuthOutcome.Exhausted(3), flow.run(null))
        assertEquals(3, prompts)
        assertEquals(listOf<String?>(null, "p1", "p2", "p3"), attempts)
    }

    @Test
    fun dv02S06_cancellationOnFirstPrompt() {
        var prompts = 0
        val flow = SshKeyAuthFlow<Unit>(
            open = { SshKeyAuthResult.Locked() },
            prompt = {
                prompts++
                SshPassphraseAnswer.Cancelled
            },
        )
        assertEquals(SshKeyAuthOutcome.Cancelled, flow.run(null))
        assertEquals(1, prompts)
    }

    @Test
    fun dv02S07_cancellationAfterFailedAttempt() {
        var prompts = 0
        val flow = SshKeyAuthFlow<Unit>(
            open = { SshKeyAuthResult.Locked() },
            prompt = {
                prompts++
                if (prompts == 1) SshPassphraseAnswer.Submitted("wrong", false) else SshPassphraseAnswer.Cancelled
            },
        )
        assertEquals(SshKeyAuthOutcome.Cancelled, flow.run(null))
        assertEquals(2, prompts)
    }

    @Test
    fun dv02S08_newAuthenticationSequenceResetsCounter() {
        val first = alwaysLocked(listOf("a1", "a2", "a3", "a4"))
        assertEquals(SshKeyAuthOutcome.Exhausted(3), first.run(null))

        var prompts = 0
        val second = SshKeyAuthFlow<Unit>(
            open = { pass -> if (pass == "good") SshKeyAuthResult.Connected(Unit) else SshKeyAuthResult.Locked() },
            prompt = {
                prompts++
                SshPassphraseAnswer.Submitted("good", false)
            },
        )
        assertTrue(second.run(null) is SshKeyAuthOutcome.Connected)
        assertEquals(1, prompts)
    }

    @Test
    fun dv02S09_internalRetryCannotResetCounter() {
        var prompts = 0
        val flow = SshKeyAuthFlow<Unit>(
            open = { SshKeyAuthResult.Locked() },
            prompt = {
                prompts++
                SshPassphraseAnswer.Submitted("retry-$prompts", false)
            },
        )
        assertEquals(SshKeyAuthOutcome.Exhausted(3), flow.run(null))
        assertEquals(3, prompts)
        // Re-entering the same flow (an internal retry) must not reset the counter or prompt again.
        assertEquals(SshKeyAuthOutcome.Exhausted(3), flow.run(null))
        assertEquals(3, prompts)
    }

    @Test
    fun dv02S10_invalidKeyClassification() {
        val invalid = SshKeyClassifier.classify(IllegalArgumentException("invalid key data: corrupted ASN.1"), false)
        assertTrue(invalid is SshKeyLoadResult.Invalid)
        assertTrue((invalid as SshKeyLoadResult.Invalid).message.contains("invalid"))
        val malformed = SshKeyClassifier.classify(IllegalArgumentException("malformed private key"), false)
        assertTrue(malformed is SshKeyLoadResult.Invalid)
    }

    @Test
    fun dv02S11_unsupportedKeyClassification() {
        val unsupported = SshKeyClassifier.classify(
            IllegalArgumentException("unsupported key type: sk-ssh-ed25519@openssh.com"),
            false,
        )
        assertTrue(unsupported is SshKeyLoadResult.Unsupported)
        assertTrue((unsupported as SshKeyLoadResult.Unsupported).message.contains("unsupported"))
    }

    @Test
    fun dv02S12_networkFailureClassification() {
        var prompts = 0
        val flow = SshKeyAuthFlow<Unit>(
            open = {
                SshKeyAuthResult.Failed(VncErrorKind.SSH_CONNECTION_FAILED, "The SSH connection failed: timeout")
            },
            prompt = {
                prompts++
                SshPassphraseAnswer.Submitted("unused", false)
            },
        )
        val outcome = flow.run(null)
        assertTrue(outcome is SshKeyAuthOutcome.Failed)
        assertEquals(VncErrorKind.SSH_CONNECTION_FAILED, (outcome as SshKeyAuthOutcome.Failed).kind)
        assertEquals(0, prompts)
    }

    @Test
    fun dv02S13_disconnectWhileAwaitingResponse() {
        val coordinator = PromptCoordinator()
        val flow = SshKeyAuthFlow<Unit>(
            open = { pass -> if (pass == "good") SshKeyAuthResult.Connected(Unit) else SshKeyAuthResult.Locked() },
            prompt = { notice ->
                val answer = coordinator.ask(SessionPrompt.SshPassphrase(notice, false))
                val input = answer as? SshSecretInput
                if (input == null) SshPassphraseAnswer.Cancelled
                else SshPassphraseAnswer.Submitted(input.value, input.save)
            },
        )
        val done = CountDownLatch(1)
        val outcome = AtomicReference<SshKeyAuthOutcome<Unit>?>(null)
        thread {
            outcome.set(flow.run(null))
            done.countDown()
        }
        val pending = awaitPending(coordinator)
        assertEquals(PromptKind.SSH_PASSPHRASE, pending.kind)
        assertTrue(coordinator.cancelActive())
        assertTrue(done.await(2, TimeUnit.SECONDS))
        assertEquals(SshKeyAuthOutcome.Cancelled, outcome.get())
    }

    @Test
    fun dv02S14_stalePassphraseResponseIgnored() {
        val coordinator = PromptCoordinator()
        fun flow() = SshKeyAuthFlow<Unit>(
            open = { pass -> if (pass == "good") SshKeyAuthResult.Connected(Unit) else SshKeyAuthResult.Locked() },
            prompt = { notice ->
                val answer = coordinator.ask(SessionPrompt.SshPassphrase(notice, false))
                val input = answer as? SshSecretInput
                if (input == null) SshPassphraseAnswer.Cancelled
                else SshPassphraseAnswer.Submitted(input.value, input.save)
            },
        )

        val firstDone = CountDownLatch(1)
        val firstOutcome = AtomicReference<SshKeyAuthOutcome<Unit>?>(null)
        thread {
            firstOutcome.set(flow().run(null))
            firstDone.countDown()
        }
        val stale = awaitPending(coordinator)
        assertTrue(coordinator.cancelActive())
        assertTrue(firstDone.await(2, TimeUnit.SECONDS))
        assertEquals(SshKeyAuthOutcome.Cancelled, firstOutcome.get())

        val secondDone = CountDownLatch(1)
        val secondOutcome = AtomicReference<SshKeyAuthOutcome<Unit>?>(null)
        thread {
            secondOutcome.set(flow().run(null))
            secondDone.countDown()
        }
        val current = awaitPending(coordinator)
        assertNotEquals(stale.id, current.id)
        assertFalse(coordinator.supply(stale.id, stale.kind, SshSecretInput("good", false)))
        assertEquals(current, coordinator.pending.value)
        assertTrue(coordinator.supply(current.id, current.kind, SshSecretInput("good", false)))
        assertTrue(secondDone.await(2, TimeUnit.SECONDS))
        assertTrue(secondOutcome.get() is SshKeyAuthOutcome.Connected)
    }

    @Test
    fun dv02S15_secretFreeDiagnosticOutput() {
        val sentinel = "S3cr3t-Pass!word"
        val notices = mutableListOf<String?>()
        val flow = SshKeyAuthFlow<Unit>(
            open = { SshKeyAuthResult.Locked() },
            prompt = { notice ->
                notices.add(notice)
                SshPassphraseAnswer.Submitted(sentinel, false)
            },
        )
        val outcome = flow.run(null)
        assertEquals(SshKeyAuthOutcome.Exhausted(3), outcome)
        assertFalse(outcome.toString().contains(sentinel))
        assertFalse(SshKeyAuthMessages.exhausted(3).contains(sentinel))
        assertTrue(notices.all { it == null || !it.contains(sentinel) })
        val classified = SshKeyClassifier.classify(IllegalArgumentException("invalid key data"), true)
        assertFalse(classified.toString().contains(sentinel))
    }

    @Test
    fun dv02S16_resourceCleanupAfterExhaustion() {
        val created = AtomicInteger(0)
        val closed = AtomicInteger(0)
        val active = AtomicInteger(0)
        var prompts = 0
        val flow = SshKeyAuthFlow<Unit>(
            open = { candidate ->
                created.incrementAndGet()
                active.incrementAndGet()
                if (candidate == "good") {
                    SshKeyAuthResult.Connected(Unit)
                } else {
                    closed.incrementAndGet()
                    active.decrementAndGet()
                    SshKeyAuthResult.Locked()
                }
            },
            prompt = {
                prompts++
                SshPassphraseAnswer.Submitted("wrong-$prompts", false)
            },
        )
        val outcome = flow.run(null)
        assertEquals(SshKeyAuthOutcome.Exhausted(3), outcome)
        assertEquals(3, prompts)
        assertEquals(4, created.get())
        assertEquals(created.get(), closed.get())
        assertEquals(0, active.get())
    }
}
