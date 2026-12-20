package com.vittix.drishtivnc.session

import java.util.concurrent.TimeUnit

/**
 * One-shot request/response latch for a single session prompt.
 *
 * A broker accepts exactly one answer, only after [arm] and before the waiter finishes,
 * is cancelled, or times out. Answers that arrive after any of those points are rejected,
 * so a late or duplicate response can never leak into a later request.
 */
class PromptBroker(
    private val timeoutSeconds: Long = DEFAULT_TIMEOUT_SECONDS,
    val id: PromptId = PromptId.next(),
    val kind: PromptKind? = null,
) {
    private val lock = Object()
    private var armed = false
    private var resolved = false
    private var cancelled = false
    private var closed = false
    private var answer: Any? = null

    /** Registers the waiter before the prompt is published to the UI. */
    fun arm(): Boolean = synchronized(lock) {
        if (armed || resolved || cancelled || closed) return false
        armed = true
        true
    }

    fun request(): Any? = if (arm()) await() else null

    /** Blocks until answered, cancelled, closed or timed out. Must be called after [arm]. */
    fun await(): Any? = synchronized(lock) {
        if (!armed) return null
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSeconds)
        try {
            while (!resolved && !cancelled && !closed) {
                val remaining = deadline - System.nanoTime()
                if (remaining <= 0L) {
                    cancelled = true
                    answer = null
                    break
                }
                lock.wait(remaining / 1_000_000L, (remaining % 1_000_000L).toInt())
            }
            if (resolved && !cancelled && !closed) answer else null
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            cancelled = true
            null
        } finally {
            answer = null
            if (!resolved) cancelled = true
            armed = false
        }
    }

    /** Accepts one answer for the live waiter. Returns false for stale or duplicate answers. */
    fun supply(value: Any?): Boolean = synchronized(lock) {
        if (!armed || resolved || cancelled || closed) return false
        answer = value
        resolved = true
        lock.notifyAll()
        true
    }

    /** Cancels the request. Returns false when already resolved, cancelled or closed. */
    fun cancel(): Boolean = synchronized(lock) {
        if (resolved || cancelled || closed) return false
        cancelled = true
        answer = null
        lock.notifyAll()
        true
    }

    fun close() {
        synchronized(lock) {
            if (!resolved) cancelled = true
            closed = true
            answer = null
            lock.notifyAll()
        }
    }

    companion object {
        const val DEFAULT_TIMEOUT_SECONDS = 120L
    }
}
