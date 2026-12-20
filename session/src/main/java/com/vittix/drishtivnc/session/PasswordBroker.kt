package com.vittix.drishtivnc.session

import java.util.concurrent.TimeUnit

/**
 * One-shot VNC password latch for a single connection attempt.
 *
 * One password is accepted per broker. A duplicate answer, an answer after cancellation,
 * or an answer after the request timed out is discarded and its characters are cleared.
 * An earlier answer is kept only for the first request that consumes this broker.
 */
class PasswordBroker(
    private val timeoutSeconds: Long = PromptBroker.DEFAULT_TIMEOUT_SECONDS,
    val id: PromptId = PromptId.next(),
) {
    private val lock = Object()
    private var waiting = false
    private var answered = false
    private var cancelled = false
    private var closed = false
    private var consumed = false
    private var password: CharArray? = null

    fun acceptsAnswer(): Boolean = synchronized(lock) {
        !answered && !cancelled && !closed && !consumed
    }

    fun supply(chars: CharArray): Boolean = synchronized(lock) {
        if (answered || cancelled || closed || consumed) {
            chars.fill('\u0000')
            return false
        }
        password = chars
        answered = true
        lock.notifyAll()
        true
    }

    fun request(): CharArray? = synchronized(lock) {
        if (cancelled || closed || consumed || waiting) return null
        if (answered) {
            val result = password
            password = null
            answered = false
            consumed = true
            closed = true
            return result
        }
        waiting = true
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSeconds)
        try {
            while (!answered && !cancelled && !closed) {
                val remaining = deadline - System.nanoTime()
                if (remaining <= 0L) break
                lock.wait(remaining / 1_000_000L, (remaining % 1_000_000L).toInt())
            }
            if (answered && !cancelled && !closed) password else null
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            null
        } finally {
            password = null
            answered = false
            waiting = false
            closed = true
        }
    }

    fun cancel() {
        synchronized(lock) {
            if (closed || cancelled) return
            password?.fill('\u0000')
            password = null
            answered = false
            cancelled = true
            lock.notifyAll()
        }
    }

    fun close() {
        synchronized(lock) {
            password?.fill('\u0000')
            password = null
            answered = false
            cancelled = true
            closed = true
            lock.notifyAll()
        }
    }
}
