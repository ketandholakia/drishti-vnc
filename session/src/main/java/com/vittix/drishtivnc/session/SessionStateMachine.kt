package com.vittix.drishtivnc.session

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Pure state machine for one connection attempt.  It is deliberately free of
 * Android and coroutine-scope dependencies so it can be tested on the JVM.
 *
 * Native callbacks arrive on the LibVNCClient thread, so every transition uses
 * compare-and-set rather than read/modify/write.
 */
class SessionStateMachine {

    private val _state = MutableStateFlow<SessionState>(SessionState.Closed())
    val state: StateFlow<SessionState> = _state.asStateFlow()

    fun connect() {
        while (true) {
            val current = _state.value
            if (current !is SessionState.Closed) return
            if (_state.compareAndSet(current, SessionState.Connecting)) return
        }
    }

    /**
     * Reports invalid input while no session is running. Unlike [fail], this
     * may replace an already-closed state, because it happens before
     * [connect] and there is no connection whose error could be overwritten.
     */
    fun invalidInput(message: String) {
        _state.value = SessionState.Closed(message)
    }

    fun authenticationRequired() {
        while (true) {
            val current = _state.value
            if (current !is SessionState.Connecting) return
            if (_state.compareAndSet(current, SessionState.Authenticating)) return
        }
    }

    fun firstFrame() {
        while (true) {
            val current = _state.value
            if (current !is SessionState.Connecting && current !is SessionState.Authenticating) return
            if (_state.compareAndSet(current, SessionState.Running)) return
        }
    }

    fun fail(message: String, kind: com.vittix.drishtivnc.core.VncErrorKind? = null) {
        while (true) {
            val current = _state.value
            if (current is SessionState.Closed) return
            if (_state.compareAndSet(current, SessionState.Closed(message, kind))) return
        }
    }

    fun disconnected() {
        while (true) {
            val current = _state.value
            if (current is SessionState.Closed) return
            if (_state.compareAndSet(current, SessionState.Closed())) return
        }
    }
}
