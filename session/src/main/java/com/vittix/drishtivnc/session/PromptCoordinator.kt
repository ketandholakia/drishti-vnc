package com.vittix.drishtivnc.session

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Owns the single active blocking prompt for a session view model.
 *
 * Every prompt gets a fresh immutable [PromptId] and a [PromptKind]. Answers are accepted only
 * when both match the active prompt, so a response from a replaced prompt, a previous connection
 * attempt, another prompt type, a cancelled prompt or another session cannot resolve this one.
 */
class PromptCoordinator(
    private val timeoutSeconds: Long = PromptBroker.DEFAULT_TIMEOUT_SECONDS,
    private val onPendingChanged: ((PendingPrompt?) -> Unit)? = null,
) {
    private val lock = Any()
    private var active: PromptBroker? = null
    private var closed = false
    private val _pending = MutableStateFlow<PendingPrompt?>(null)
    val pending: StateFlow<PendingPrompt?> = _pending.asStateFlow()

    /** Publishes a prompt and blocks the calling thread until it is answered, cancelled or times out. */
    fun ask(prompt: SessionPrompt, kind: PromptKind = prompt.kind()): Any? {
        val broker = PromptBroker(timeoutSeconds, PromptId.next(), kind)
        broker.arm()
        val previous = synchronized(lock) {
            if (closed) {
                broker.close()
                return null
            }
            val prev = active
            active = broker
            publish(PendingPrompt(broker.id, kind, prompt))
            prev
        }
        previous?.cancel()
        return try {
            broker.await()
        } finally {
            synchronized(lock) {
                if (active === broker) {
                    active = null
                    publish(null)
                }
            }
        }
    }

    /** Resolves the prompt only when both identity and kind match the active prompt. */
    fun supply(id: PromptId, kind: PromptKind, value: Any?): Boolean {
        val broker = synchronized(lock) {
            val current = active ?: run { value.clearIfSecret(); return false }
            if (current.id != id || current.kind != kind) {
                // Stale or mismatched answer: never deliver it; zero secret payloads.
                value.clearIfSecret()
                return false
            }
            active = null
            publish(null)
            current
        }
        val accepted = broker.supply(value)
        if (!accepted) value.clearIfSecret()
        return accepted
    }

    /** Cancels only the prompt with the matching identity. */
    fun cancel(id: PromptId): Boolean {
        val broker = synchronized(lock) {
            val current = active ?: return false
            if (current.id != id) return false
            active = null
            publish(null)
            current
        }
        return broker.cancel()
    }

    /** Cancels whichever prompt is active, releasing its waiter. */
    fun cancelActive(): Boolean {
        val broker = synchronized(lock) {
            val current = active ?: return false
            active = null
            publish(null)
            current
        }
        return broker.cancel()
    }

    /** Terminal close: releases the active waiter and rejects later prompts and answers. */
    fun close() {
        val broker = synchronized(lock) {
            closed = true
            val current = active
            active = null
            publish(null)
            current
        }
        broker?.close()
    }

    private fun publish(value: PendingPrompt?) {
        _pending.value = value
        onPendingChanged?.invoke(value)
    }
}
