package com.vittix.drishtivnc.session

import android.graphics.Rect
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.vittix.drishtivnc.core.VncConfig
import com.vittix.drishtivnc.core.VncErrorKind
import com.vittix.drishtivnc.core.VncEvent
import com.vittix.drishtivnc.core.VncSession
import com.vittix.drishtivnc.data.ConnectionProfile
import com.vittix.drishtivnc.data.ProfileRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** One redraw request for the renderer; [receivedNanos] stamps the server update. */
data class FrameInvalidation(
    val rect: Rect,
    val receivedNanos: Long,
    val desktopChanged: Boolean,
)

class SessionViewModel(
    private val repository: ProfileRepository,
    /** Override for diagnostics/performance runs; defaults to the app's encoding order. */
    private val encodings: String = VncConfig.DEFAULT_ENCODINGS,
) : ViewModel() {

    private val machine = SessionStateMachine()
    val state: StateFlow<SessionState> = machine.state

    private val _activeSession = MutableStateFlow<VncSession?>(null)
    val activeSession: StateFlow<VncSession?> = _activeSession.asStateFlow()

    private val _invalidation = MutableStateFlow<FrameInvalidation?>(null)
    val invalidation: StateFlow<FrameInvalidation?> = _invalidation.asStateFlow()

    /** The profile of the current or last connection attempt. */
    private val _profile = MutableStateFlow<ConnectionProfile?>(null)
    val profile: StateFlow<ConnectionProfile?> = _profile.asStateFlow()

    /** True when the last attempt ended unexpectedly (error or dropped network). */
    private val _connectionLost = MutableStateFlow(false)
    val connectionLost: StateFlow<Boolean> = _connectionLost.asStateFlow()

    /** True when the session was closed by the background grace period. */
    private val _closedInBackground = MutableStateFlow(false)
    val closedInBackground: StateFlow<Boolean> = _closedInBackground.asStateFlow()

    private var jobs: List<Job> = emptyList()
    private var passwordBroker: PasswordBroker? = null
    private var backgroundJob: Job? = null
    private var inBackground = false
    private var sessionHadFrame = false

    /**
     * close() joins the LibVNCClient thread and records the thumbnail, so it
     * must never run on the main thread.
     */
    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Starts a connection attempt for a saved profile; the password is asked for on demand. */
    fun connect(profile: ConnectionProfile) {
        if (state.value !is SessionState.Closed) return
        if (profile.host.isBlank() || profile.port !in 1..65535) {
            machine.invalidInput("Enter a host and a port between 1 and 65535")
            return
        }
        val broker = PasswordBroker()
        passwordBroker = broker
        startSession(profile, { broker.request() }, { broker.cancel() })
    }

    /** Legacy entry point kept for the old test screen; the new UI uses profiles. */
    fun connect(host: String, port: Int, password: String) {
        if (state.value !is SessionState.Closed) return
        val trimmed = host.trim()
        if (trimmed.isEmpty() || port !in 1..65535) {
            machine.invalidInput("Enter a host and a port between 1 and 65535")
            return
        }
        val chars = password.toCharArray()
        startSession(
            ConnectionProfile(name = trimmed, host = trimmed, port = port),
            { chars },
            { chars.fill('\u0000') },
        )
    }

    private fun startSession(
        profile: ConnectionProfile,
        provider: () -> CharArray?,
        onCancel: () -> Unit,
    ) {
        _profile.value = profile
        _connectionLost.value = false
        _closedInBackground.value = false
        _invalidation.value = null
        sessionHadFrame = false
        machine.connect()
        val preset = profile.qualityPreset
        val session = VncSession(
            config = VncConfig(
                profile.host,
                profile.port,
                preset.jpegQuality,
                preset.compressLevel,
                encodings,
            ),
            passwordProvider = provider,
            onAuthenticationRequired = { machine.authenticationRequired() },
            onCancel = onCancel,
        )
        _activeSession.value = session

        val eventJob = viewModelScope.launch {
            session.events.collect { event -> handleEvent(session, event) }
        }
        val firstFrameJob = viewModelScope.launch {
            session.firstFrameReady.collect { ready ->
                if (ready) {
                    sessionHadFrame = true
                    machine.firstFrame()
                }
            }
        }
        jobs = listOf(eventJob, firstFrameJob)
        session.start()
    }

    private fun handleEvent(session: VncSession, event: VncEvent) {
        if (session !== _activeSession.value) return
        when (event) {
            VncEvent.Connected -> Unit
            is VncEvent.DesktopResized -> {
                _invalidation.value = FrameInvalidation(
                    rect = Rect(0, 0, event.width, event.height),
                    receivedNanos = System.nanoTime(),
                    desktopChanged = true,
                )
            }
            is VncEvent.FramebufferUpdated -> addInvalidation(event)
            is VncEvent.Error -> {
                _connectionLost.value = true
                machine.fail(event.message, event.kind)
                releaseSession(session)
            }
            VncEvent.Disconnected -> {
                if (state.value !is SessionState.Closed) {
                    _connectionLost.value = true
                    machine.disconnected()
                }
                releaseSession(session)
            }
        }
    }

    /** Called by the connecting sheet when the user submits the password. */
    fun submitPassword(password: String) {
        passwordBroker?.supply(password.toCharArray())
    }

    /** User closed the session screen: stop and forget the profile. */
    fun disconnect() {
        backgroundJob?.cancel()
        backgroundJob = null
        passwordBroker?.cancel()
        val session = _activeSession.value
        machine.disconnected()
        releaseSession(session)
        _connectionLost.value = false
        _closedInBackground.value = false
        _profile.value = null
    }

    /** Reports a problem found before any connection is attempted. */
    fun reportInputError(message: String) {
        if (state.value is SessionState.Closed) machine.invalidInput(message)
    }

    /** Called by the view after it has painted [value]. */
    fun consumeInvalidation(value: FrameInvalidation) {
        _invalidation.compareAndSet(value, null)
    }

    // ---- Lifecycle -----------------------------------------------------------

    /** Activity went to the background: disconnect after a grace period. */
    fun onAppBackgrounded() {
        inBackground = true
        if (_activeSession.value == null) return
        backgroundJob?.cancel()
        backgroundJob = viewModelScope.launch {
            delay(GRACE_PERIOD_MS)
            if (inBackground && _activeSession.value != null && state.value !is SessionState.Closed) {
                val session = _activeSession.value
                machine.disconnected()
                releaseSession(session)
                _connectionLost.value = true
                _closedInBackground.value = true
            }
        }
    }

    fun onAppForegrounded() {
        inBackground = false
        backgroundJob?.cancel()
        backgroundJob = null
    }

    override fun onCleared() {
        backgroundJob?.cancel()
        passwordBroker?.cancel()
        releaseSession(_activeSession.value)
        super.onCleared()
    }

    private fun releaseSession(session: VncSession?) {
        jobs.forEach { it.cancel() }
        jobs = emptyList()
        if (session != null && session === _activeSession.value) {
            _activeSession.value = null
            _invalidation.value = null
            passwordBroker?.let { broker ->
                passwordBroker = null
                // The session's onCancel already cancels the broker on close;
                // wake it now so the join in close() cannot block on a prompt.
                broker.cancel()
            }
            val profile = _profile.value
            val hadFrame = sessionHadFrame
            val thumb = if (hadFrame) session.makeThumbnailPng() else null
            cleanupScope.launch {
                try {
                    if (hadFrame && profile != null && profile.id != 0L) {
                        repository.recordUsage(profile.id, thumb)
                    }
                } catch (_: Throwable) {
                }
                session.close()
            }
        }
    }

    private fun addInvalidation(event: VncEvent.FramebufferUpdated) {
        while (true) {
            val current = _invalidation.value
            val next = if (current == null) {
                FrameInvalidation(Rect(event.rect), event.receivedNanos, desktopChanged = false)
            } else {
                FrameInvalidation(
                    rect = Rect(current.rect).apply { union(event.rect) },
                    receivedNanos = event.receivedNanos,
                    desktopChanged = current.desktopChanged,
                )
            }
            if (_invalidation.compareAndSet(current, next)) return
        }
    }

    class Factory(private val repository: ProfileRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(SessionViewModel::class.java)) {
                "Unknown ViewModel class: ${modelClass.name}"
            }
            return SessionViewModel(repository) as T
        }
    }

    companion object {
        const val GRACE_PERIOD_MS = 30_000L
    }
}
