package com.vittix.drishtivnc.session

import com.vittix.drishtivnc.data.ClipboardPolicy
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Owns the session clipboard surface: the consent policy plus the flows the UI
 * observes. Extracted verbatim from [SessionViewModel] so clipboard state has a
 * single owner; the ViewModel delegates every clipboard decision here.
 *
 * The [events] replay cache keeps a ServerCutText that arrives just before the
 * session UI's collector subscribes; the cache is reset on every new
 * connection and whenever download consent is withdrawn.
 */
internal class ClipboardBridge {
    private val policy = ClipboardSessionPolicy()

    private val _mode = MutableStateFlow(ClipboardPolicy.DISABLED)
    val mode: StateFlow<ClipboardPolicy> = _mode.asStateFlow()

    private val _events = MutableSharedFlow<String>(replay = 1, extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    /** Binds the policy to a new connection attempt and resets the event cache. */
    fun onSessionStarted(profileId: Long, attemptId: Long, mode: ClipboardPolicy) {
        _events.resetReplayCache()
        policy.onSessionStarted(profileId, attemptId, mode)
        _mode.value = mode
    }

    /** Places accepted remote text on the shared flow; rejected text is dropped. */
    fun onServerCutText(text: String, attemptId: Long) {
        policy.incoming(text, attemptId)?.let { _events.tryEmit(it) }
    }

    fun canUpload(attemptId: Long): Boolean = policy.canUpload(attemptId)

    fun canDownload(attemptId: Long): Boolean = policy.canDownload(attemptId)

    /** Returns the text to transmit, or null when consent forbids it. */
    fun outgoing(text: String, attemptId: Long): String? =
        policy.outgoing(text, attemptId)

    /** Changes consent for the matching attempt only; stale calls are ignored. */
    fun setPolicy(attemptId: Long, profileId: Long, policy: ClipboardPolicy): Boolean {
        if (!this.policy.setPolicy(attemptId, profileId, policy)) return false
        _mode.value = policy
        if (!policy.download) _events.resetReplayCache()
        return true
    }

    /** Withdraws consent immediately for the active session. Returns whether it matched. */
    fun revoke(attemptId: Long): Boolean {
        val matched = policy.revoke(attemptId)
        if (matched) {
            _mode.value = ClipboardPolicy.DISABLED
        }
        _events.resetReplayCache()
        return matched
    }

    fun onBackgrounded() = policy.onBackground()

    fun onForegrounded() = policy.onForeground()

    fun onDisconnected() {
        policy.onDisconnected()
        _mode.value = ClipboardPolicy.DISABLED
        _events.resetReplayCache()
    }
}
