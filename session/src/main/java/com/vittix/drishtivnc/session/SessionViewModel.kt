package com.vittix.drishtivnc.session

import android.graphics.Rect
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.vittix.drishtivnc.core.VncConfig
import com.vittix.drishtivnc.core.VncEvent
import com.vittix.drishtivnc.core.VncSession
import com.vittix.drishtivnc.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SessionViewModel(private val settings: SettingsStore) : ViewModel() {

    private val machine = SessionStateMachine()
    val state: StateFlow<SessionState> = machine.state

    val initialHost: String = settings.loadHost()
    val initialPort: Int = settings.loadPort()

    private val _activeSession = MutableStateFlow<VncSession?>(null)
    val activeSession: StateFlow<VncSession?> = _activeSession.asStateFlow()

    /** Union of the dirty rectangles since the UI last consumed them. */
    private val _dirty = MutableStateFlow<Rect?>(null)
    val dirty: StateFlow<Rect?> = _dirty.asStateFlow()

    private var jobs: List<Job> = emptyList()
    private var password: CharArray? = null

    /**
     * close() joins the LibVNCClient thread.  A dead host can make that take a
     * while, so it must never run on the main thread.
     */
    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun connect(host: String, port: Int, password: String) {
        if (state.value !is SessionState.Closed) return
        val trimmed = host.trim()
        if (trimmed.isEmpty() || port !in 1..65535) {
            machine.invalidInput("Enter a host and a port between 1 and 65535")
            return
        }

        settings.save(trimmed, port)
        val chars = password.toCharArray()
        this.password?.fill('\u0000')
        this.password = chars

        machine.connect()
        val session = VncSession(
            config = VncConfig(trimmed, port),
            passwordProvider = { chars },
            onAuthenticationRequired = { machine.authenticationRequired() },
        )
        _activeSession.value = session
        _dirty.value = null

        val eventJob = viewModelScope.launch {
            session.events.collect { event ->
                when (event) {
                    VncEvent.Connected -> Unit
                    is VncEvent.DesktopResized -> {
                        _dirty.value = Rect(0, 0, event.width, event.height)
                    }
                    is VncEvent.FramebufferUpdated -> addDirty(event.rect)
                    is VncEvent.Error -> {
                        machine.fail(event.message)
                        releaseSession()
                    }
                    VncEvent.Disconnected -> {
                        machine.disconnected()
                        releaseSession()
                    }
                }
            }
        }
        val firstFrameJob = viewModelScope.launch {
            session.firstFrameReady.collect { ready ->
                if (ready) machine.firstFrame()
            }
        }
        jobs = listOf(eventJob, firstFrameJob)
        session.start()
    }

    /** Reports a problem found before any connection is attempted. */
    fun reportInputError(message: String) {
        if (state.value is SessionState.Closed) machine.invalidInput(message)
    }

    fun disconnect() {
        machine.disconnected()
        releaseSession()
    }

    /** Called by the view after it has painted [rect]. */
    fun consumeDirty(rect: Rect) {
        _dirty.compareAndSet(rect, null)
    }

    override fun onCleared() {
        releaseSession()
        super.onCleared()
    }

    private fun releaseSession() {
        jobs.forEach { it.cancel() }
        jobs = emptyList()
        val session = _activeSession.value
        _activeSession.value = null
        _dirty.value = null
        password?.fill('\u0000')
        password = null
        if (session != null) {
            cleanupScope.launch { session.close() }
        }
    }

    private fun addDirty(rect: Rect) {
        while (true) {
            val current = _dirty.value
            val next = if (current == null) Rect(rect) else Rect(current).apply { union(rect) }
            if (_dirty.compareAndSet(current, next)) return
        }
    }

    class Factory(private val settings: SettingsStore) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(SessionViewModel::class.java)) {
                "Unknown ViewModel class: ${modelClass.name}"
            }
            return SessionViewModel(settings) as T
        }
    }
}
