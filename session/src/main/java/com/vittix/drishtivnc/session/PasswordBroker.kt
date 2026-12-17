package com.vittix.drishtivnc.session

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Connects the native thread blocked in VncSession's password provider with
 * the password the user types in the connecting sheet. The password is only
 * held until the provider consumes it; nothing is written to disk.
 */
class PasswordBroker(private val timeoutSeconds: Long = 120L) {
    private val pending = AtomicReference<CountDownLatch?>(null)
    private val password = AtomicReference<CharArray?>(null)

    /** Called on the native thread; blocks until [supply] or [cancel]. */
    fun request(): CharArray? {
        val latch = CountDownLatch(1)
        pending.set(latch)
        val early = password.getAndSet(null)
        if (early != null) {
            pending.compareAndSet(latch, null)
            return early
        }
        return try {
            if (!latch.await(timeoutSeconds, TimeUnit.SECONDS)) {
                null
            } else {
                password.getAndSet(null)
            }
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            null
        } finally {
            pending.compareAndSet(latch, null)
        }
    }

    fun supply(chars: CharArray) {
        val old = password.getAndSet(chars)
        old?.fill('\u0000')
        pending.get()?.countDown()
    }

    /** Wakes a blocked request with null so the session can abort. */
    fun cancel() {
        password.getAndSet(null)?.fill('\u0000')
        pending.get()?.countDown()
    }
}
