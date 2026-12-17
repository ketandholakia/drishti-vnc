package com.vittix.drishtivnc.session

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Blocks a background/native thread until the UI supplies an answer (certificate
 * trust decision, SSH password/passphrase, unlock confirmation) or cancels.
 */
class PromptBroker(private val timeoutSeconds: Long = 120L) {
    private val pending = AtomicReference<CountDownLatch?>(null)
    private val value = AtomicReference<Any?>(null)

    fun request(): Any? {
        val latch = CountDownLatch(1)
        pending.set(latch)
        val early = value.getAndSet(null)
        if (early != null) {
            pending.compareAndSet(latch, null)
            return early
        }
        return try {
            if (!latch.await(timeoutSeconds, TimeUnit.SECONDS)) null else value.getAndSet(null)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            null
        } finally {
            pending.compareAndSet(latch, null)
        }
    }

    fun supply(answer: Any?) {
        value.set(answer)
        pending.get()?.countDown()
    }

    fun cancel() {
        value.set(null)
        pending.get()?.countDown()
    }
}
