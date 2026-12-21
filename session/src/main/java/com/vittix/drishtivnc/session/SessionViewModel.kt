package com.vittix.drishtivnc.session

import android.graphics.Rect
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.vittix.drishtivnc.core.CertificateAnswer
import com.vittix.drishtivnc.core.CertificateEvaluation
import com.vittix.drishtivnc.core.CertificateTrust
import com.vittix.drishtivnc.core.SecurityPolicy
import com.vittix.drishtivnc.core.ServerCertificate
import com.vittix.drishtivnc.core.VncConfig
import com.vittix.drishtivnc.core.VncErrorKind
import com.vittix.drishtivnc.core.VncEvent
import com.vittix.drishtivnc.core.VncSecurityState
import com.vittix.drishtivnc.core.VncSession
import com.vittix.drishtivnc.data.ClipboardPolicy
import com.vittix.drishtivnc.data.ConnectionProfile
import com.vittix.drishtivnc.data.ProfileRepository
import com.vittix.drishtivnc.data.SecretResult
import com.vittix.drishtivnc.data.SecretsRepository
import com.vittix.drishtivnc.data.SshAuthMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicLong

/**
 * Copies a caller-owned password buffer and zeroes the source before returning, so the
 * UI may clear its scratch array immediately while the private copy keeps the secret.
 */
internal fun takePasswordBuffer(chars: CharArray): CharArray {
    val owned = chars.copyOf()
    chars.fill('\u0000')
    return owned
}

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
    private val secrets: SecretsRepository? = null,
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

    /** Blocking prompt shown over the connecting sheet (cert, SSH, unlock). */
    private val _prompt = MutableStateFlow<SessionPrompt?>(null)
    val prompt: StateFlow<SessionPrompt?> = _prompt.asStateFlow()

    private val promptCoordinator = PromptCoordinator { pending -> _prompt.value = pending?.prompt }

    /** Active prompt together with the immutable identity UI answers must carry. */
    val pendingPrompt: StateFlow<PendingPrompt?> = promptCoordinator.pending

    /** Identity of the VNC password request for the current connection attempt. */
    private val _passwordPromptId = MutableStateFlow<PromptId?>(null)
    val passwordPromptId: StateFlow<PromptId?> = _passwordPromptId.asStateFlow()

    /** Plain explanation when a saved secret could not be used. */
    private val _secretNotice = MutableStateFlow<String?>(null)
    val secretNotice: StateFlow<String?> = _secretNotice.asStateFlow()

    /** Progress text for tunnel setup / connecting. */
    private val _status = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status.asStateFlow()

    private val _securityState = MutableStateFlow<VncSecurityState?>(null)
    val securityState: StateFlow<VncSecurityState?> = _securityState.asStateFlow()

    private val _ardSession = MutableStateFlow(false)
    val ardSession: StateFlow<Boolean> = _ardSession.asStateFlow()

    // replay=1 keeps a ServerCutText that arrives just before the session UI's
    // collector subscribes; the cache is reset on every new connection.
    private val _clipboardEvents = MutableSharedFlow<String>(replay = 1, extraBufferCapacity = 8)
    val clipboardEvents: SharedFlow<String> = _clipboardEvents.asSharedFlow()

    private val clipboardPolicy = ClipboardSessionPolicy()
    private val _clipboardMode = MutableStateFlow(ClipboardPolicy.DISABLED)
    val clipboardMode: StateFlow<ClipboardPolicy> = _clipboardMode.asStateFlow()

    private var jobs: List<Job> = emptyList()
    private var passwordBroker: PasswordBroker? = null
    private var backgroundJob: Job? = null
    private var connectJob: Job? = null
    private var inBackground = false
    private var sessionHadFrame = false

    private val attempt = AtomicLong(0)
    private val tunnelLock = Any()
    private var activeTunnel: SshTunnel? = null

    /**
     * close() joins the LibVNCClient thread and records the thumbnail, so it
     * must never run on the main thread.
     */
    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private class ConnectFailure(val kind: VncErrorKind, message: String) : Exception(message)

    private data class TunnelOutcome(val profile: ConnectionProfile, val tunnel: SshTunnel)

    /** Starts a connection attempt for a saved profile. */
    fun connect(profile: ConnectionProfile) {
        if (state.value !is SessionState.Closed) return
        if (profile.host.isBlank() || profile.port !in 1..65535) {
            machine.invalidInput("Enter a host and a port between 1 and 65535")
            return
        }
        val validation = repository.validate(profile)
        if (validation != null) {
            machine.invalidInput(validation)
            return
        }
        val id = attempt.incrementAndGet()
        connectJob?.cancel()
        prepareConnectState(profile)
        machine.connect()
        connectJob = viewModelScope.launch(Dispatchers.IO) {
            var tunnel: SshTunnel? = null
            var handedOff = false
            try {
                runConnect(id, profile) { opened ->
                    tunnel = opened
                }.also { handedOff = true }
            } catch (c: CancellationException) {
                if (id == attempt.get() && state.value !is SessionState.Closed) {
                    machine.disconnected()
                }
                throw c
            } catch (e: ConnectFailure) {
                if (id == attempt.get()) {
                    closeTunnelIfOwned(tunnel, force = true)
                    failConnect(id, e.kind, e.message ?: "Connection failed")
                }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                if (id == attempt.get()) {
                    closeTunnelIfOwned(tunnel, force = true)
                    failConnect(id, VncErrorKind.UNKNOWN, "Connection failed: ${t.message ?: t.javaClass.simpleName}")
                }
            } finally {
                if (!handedOff && id == attempt.get() && tunnel != null) {
                    closeTunnelIfOwned(tunnel, force = true)
                }
            }
        }
    }

    /** Legacy entry point kept for the old test screen; the new UI uses profiles. */
    fun connect(host: String, port: Int, password: String) {
        if (state.value !is SessionState.Closed) return
        val trimmed = host.trim()
        if (trimmed.isEmpty() || port !in 1..65535) {
            machine.invalidInput("Enter a host and a port between 1 and 65535")
            return
        }
        attempt.incrementAndGet()
        connectJob?.cancel()
        val profile = ConnectionProfile(name = trimmed, host = trimmed, port = port)
        prepareConnectState(profile)
        val chars = password.toCharArray()
        machine.connect()
        startVncSessionFor(
            profile = profile,
            connectHost = trimmed,
            connectPort = port,
            providerOverride = { chars },
            cancelOverride = { chars.fill('\u0000') },
        )
    }

    private fun prepareConnectState(profile: ConnectionProfile) {
        _clipboardEvents.resetReplayCache()
        clipboardPolicy.onSessionStarted(profile.id, attempt.get(), profile.clipboardMode)
        _clipboardMode.value = profile.clipboardMode
        _profile.value = profile
        _connectionLost.value = false
        _closedInBackground.value = false
        _invalidation.value = null
        promptCoordinator.cancelActive()
        _prompt.value = null
        _passwordPromptId.value = null
        _secretNotice.value = null
        _status.value = null
        _securityState.value = null
        _ardSession.value = false
        sessionHadFrame = false
    }

    private fun ensureAttempt(id: Long) {
        if (attempt.get() != id || state.value is SessionState.Closed) {
            throw CancellationException("connection attempt superseded")
        }
    }

    private suspend fun runConnect(id: Long, initial: ConnectionProfile, onTunnel: (SshTunnel) -> Unit) {
        var profile = initial
        var tunnel: SshTunnel? = null
        if (profile.sshEnabled) {
            val sshHost = profile.sshHost.ifBlank { profile.host }
            _status.value = "Opening SSH tunnel to $sshHost:${profile.sshPort}..."
            val outcome = openSshTunnel(id, profile)
            profile = outcome.profile
            tunnel = outcome.tunnel
            try {
                ensureAttempt(id)
            } catch (c: CancellationException) {
                closeTunnelIfOwned(tunnel, force = true)
                throw c
            }
            synchronized(tunnelLock) { activeTunnel = tunnel }
            onTunnel(tunnel)
            _profile.value = profile
            _status.value = "Connected through SSH tunnel; connecting to VNC..."
        }
        ensureAttempt(id)
        val targetHost = if (tunnel != null) "127.0.0.1" else profile.host
        val targetPort = if (tunnel != null) tunnel.localPort else profile.port
        _status.value = null
        startVncSessionFor(profile, targetHost, targetPort, tunnelActive = tunnel != null)
    }

    private fun failConnect(id: Long, kind: VncErrorKind, message: String) {
        if (id != attempt.get()) return
        if (state.value is SessionState.Closed) return
        _connectionLost.value = true
        _status.value = null
        promptCoordinator.cancelActive()
        _prompt.value = null
        _passwordPromptId.value = null
        machine.fail(message, kind)
    }

    private suspend fun openSshTunnel(id: Long, initial: ConnectionProfile): TunnelOutcome {
        var profile = initial
        val needsUnlock = profile.requireBiometric && secrets != null && (
            (profile.sshAuthMode == SshAuthMode.PASSWORD && profile.sshPasswordRef != null) ||
                (profile.sshAuthMode == SshAuthMode.KEY && profile.sshKeyRef != null)
            )
        var savedAllowed = true
        if (needsUnlock) {
            val answer = askPrompt(SessionPrompt.UnlockSecrets)
            ensureAttempt(id)
            savedAllowed = answer == true
        }
        var notice: String? = if (!savedAllowed) {
            "Saved secrets were not unlocked. Enter the password to continue."
        } else {
            null
        }

        if (profile.sshAuthMode == SshAuthMode.PASSWORD) {
            var password: String? = null
            val savedPasswordRef = profile.sshPasswordRef
            if (savedAllowed && savedPasswordRef != null && secrets != null) {
                when (val result = secrets.get(savedPasswordRef)) {
                    is SecretResult.Value -> password = result.value
                    SecretResult.Missing, is SecretResult.Unavailable -> {
                        notice = SecretsRepository.UNAVAILABLE_MESSAGE
                        profile = clearSshPassword(profile)
                        _profile.value = profile
                    }
                }
            }
            if (password == null) {
                _secretNotice.value = notice
                val answer = askPrompt(SessionPrompt.SshPassword(notice, profile.sshSavePassword))
                ensureAttempt(id)
                val input = answer as? SshSecretInput
                    ?: throw ConnectFailure(VncErrorKind.SSH_AUTH_FAILED, "SSH password entry was cancelled")
                try {
                    password = input.value
                    profile = applySshPasswordSave(profile, input)
                    _profile.value = profile
                } finally {
                    input.clear()
                }
            }
            _secretNotice.value = null
            val sshHost = profile.sshHost.ifBlank { profile.host }
            val tunnel = try {
                SshTunnelManager.open(
                    SshTunnelRequest(
                        sshHost = sshHost,
                        sshPort = profile.sshPort,
                        sshUsername = profile.sshUsername,
                        password = password,
                        keyText = null,
                        passphrase = null,
                        vncHost = profile.host,
                        vncPort = profile.port,
                        storedHostKeyFingerprint = profile.sshHostKeyFingerprint,
                    ),
                )
            } catch (e: SshTunnelException) {
                throw ConnectFailure(e.kind, e.message ?: "SSH tunnel failed")
            }
            profile = persistHostKey(profile, tunnel.hostKeyFingerprint)
            _profile.value = profile
            return TunnelOutcome(profile, tunnel)
        }

        // Private-key authentication.
        if (!savedAllowed) {
            throw ConnectFailure(
                VncErrorKind.SSH_KEY_FAILED,
                "The saved SSH private key is locked. Unlock saved secrets and try again.",
            )
        }
        val keyRef = profile.sshKeyRef
        if (keyRef.isNullOrBlank() || secrets == null) {
            throw ConnectFailure(
                VncErrorKind.SSH_KEY_FAILED,
                "No SSH private key is stored for this profile. Import a key in the profile editor.",
            )
        }
        val keyText = when (val result = secrets.get(keyRef)) {
            is SecretResult.Value -> result.value
            SecretResult.Missing, is SecretResult.Unavailable ->
                throw ConnectFailure(
                    VncErrorKind.SSH_KEY_FAILED,
                    SecretsRepository.UNAVAILABLE_MESSAGE + " Import the SSH private key again in the profile editor.",
                )
        }
        var passphrase: String? = null
        var passNotice: String? = notice
        val savedPassphraseRef = profile.sshKeyPassphraseRef
        if (savedPassphraseRef != null) {
            when (val result = secrets.get(savedPassphraseRef)) {
                is SecretResult.Value -> passphrase = result.value
                SecretResult.Missing, is SecretResult.Unavailable -> {
                    passNotice = SecretsRepository.UNAVAILABLE_MESSAGE
                    profile = clearSshPassphrase(profile)
                    _profile.value = profile
                }
            }
        }
        val sshHost = profile.sshHost.ifBlank { profile.host }
        val flow = SshKeyAuthFlow<SshTunnel>(
            maxPassphraseAttempts = MAX_SSH_PASSPHRASE_ATTEMPTS,
            open = { candidate ->
                ensureAttempt(id)
                try {
                    val tunnel = SshTunnelManager.open(
                        SshTunnelRequest(
                            sshHost = sshHost,
                            sshPort = profile.sshPort,
                            sshUsername = profile.sshUsername,
                            password = null,
                            keyText = keyText,
                            passphrase = candidate,
                            vncHost = profile.host,
                            vncPort = profile.port,
                            storedHostKeyFingerprint = profile.sshHostKeyFingerprint,
                        ),
                    )
                    SshKeyAuthResult.Connected(tunnel)
                } catch (e: SshKeyLockedException) {
                    SshKeyAuthResult.Locked(e.message)
                } catch (e: SshTunnelException) {
                    SshKeyAuthResult.Failed(e.kind, e.message ?: "SSH tunnel failed")
                }
            },
            prompt = { promptNotice ->
                ensureAttempt(id)
                val shown = promptNotice ?: passNotice
                _secretNotice.value = shown
                val answer = askPrompt(SessionPrompt.SshPassphrase(shown, profile.sshSavePassphrase))
                ensureAttempt(id)
                val input = answer as? SshSecretInput
                if (input == null) {
                    SshPassphraseAnswer.Cancelled
                } else {
                    try {
                        profile = runBlocking { applySshPassphraseSave(profile, input) }
                        _profile.value = profile
                        passNotice = null
                        SshPassphraseAnswer.Submitted(input.value, input.save)
                    } finally {
                        input.clear()
                    }
                }
            },
        )
        return when (val outcome = flow.run(passphrase)) {
            is SshKeyAuthOutcome.Connected -> {
                _secretNotice.value = null
                profile = persistHostKey(profile, outcome.value.hostKeyFingerprint)
                _profile.value = profile
                TunnelOutcome(profile, outcome.value)
            }
            SshKeyAuthOutcome.Cancelled ->
                throw ConnectFailure(VncErrorKind.SSH_KEY_FAILED, SshKeyAuthMessages.CANCELLED)
            is SshKeyAuthOutcome.Exhausted -> {
                _secretNotice.value = null
                throw ConnectFailure(VncErrorKind.SSH_KEY_FAILED, SshKeyAuthMessages.exhausted(outcome.attempts))
            }
            is SshKeyAuthOutcome.Failed ->
                throw ConnectFailure(outcome.kind, outcome.message)
        }
    }

    private suspend fun clearSshPassword(profile: ConnectionProfile): ConnectionProfile {
        val old = profile.sshPasswordRef
        if (old != null) secrets?.remove(old)
        return persistProfile(profile.copy(sshSavePassword = false, sshPasswordRef = null))
    }

    private suspend fun clearSshPassphrase(profile: ConnectionProfile): ConnectionProfile {
        val old = profile.sshKeyPassphraseRef
        if (old != null) secrets?.remove(old)
        return persistProfile(profile.copy(sshSavePassphrase = false, sshKeyPassphraseRef = null))
    }

    private suspend fun applySshPasswordSave(profile: ConnectionProfile, input: SshSecretInput): ConnectionProfile {
        if (profile.id == 0L || secrets == null) return profile
        return if (input.save) {
            val ref = SecretsRepository.sshPasswordKey(profile.id)
            if (secrets.put(ref, input.value)) {
                persistProfile(profile.copy(sshSavePassword = true, sshPasswordRef = ref))
            } else {
                _secretNotice.value = "The SSH password could not be saved in encrypted storage."
                profile
            }
        } else {
            val old = profile.sshPasswordRef
            if (old != null) secrets.remove(old)
            persistProfile(profile.copy(sshSavePassword = false, sshPasswordRef = null))
        }
    }

    private suspend fun applySshPassphraseSave(profile: ConnectionProfile, input: SshSecretInput): ConnectionProfile {
        if (profile.id == 0L || secrets == null) return profile
        return if (input.save) {
            val ref = SecretsRepository.sshPassphraseKey(profile.id)
            if (secrets.put(ref, input.value)) {
                persistProfile(profile.copy(sshSavePassphrase = true, sshKeyPassphraseRef = ref))
            } else {
                _secretNotice.value = "The SSH key passphrase could not be saved in encrypted storage."
                profile
            }
        } else {
            val old = profile.sshKeyPassphraseRef
            if (old != null) secrets.remove(old)
            persistProfile(profile.copy(sshSavePassphrase = false, sshKeyPassphraseRef = null))
        }
    }

    private suspend fun persistHostKey(profile: ConnectionProfile, fingerprint: String?): ConnectionProfile {
        if (profile.sshHostKeyFingerprint != null || fingerprint == null) return profile
        if (profile.id == 0L) return profile.copy(sshHostKeyFingerprint = fingerprint)
        return try {
            repository.setSshHostKeyFingerprint(profile.id, fingerprint) ?: profile.copy(sshHostKeyFingerprint = fingerprint)
        } catch (_: Throwable) {
            profile.copy(sshHostKeyFingerprint = fingerprint)
        }
    }

    private suspend fun persistProfile(profile: ConnectionProfile): ConnectionProfile {
        if (profile.id == 0L) return profile
        return try {
            repository.save(profile)
            repository.get(profile.id) ?: profile
        } catch (_: Throwable) {
            profile
        }
    }

    private fun createPasswordProvider(profile: ConnectionProfile, broker: PasswordBroker): () -> CharArray? {
        return provider@{
            var notice: String? = null
            val savedRef = profile.vncPasswordRef
            if (profile.saveVncPassword && savedRef != null && secrets != null) {
                var allowed = true
                if (profile.requireBiometric) {
                    val answer = askPrompt(SessionPrompt.UnlockSecrets)
                    allowed = answer == true
                    if (!allowed) notice = "Saved password was not unlocked. Enter it again."
                }
                if (allowed) {
                    when (val result = runBlocking { secrets.get(savedRef) }) {
                        is SecretResult.Value -> {
                            _secretNotice.value = null
                            return@provider result.value.toCharArray()
                        }
                        SecretResult.Missing, is SecretResult.Unavailable -> {
                            notice = SecretsRepository.UNAVAILABLE_MESSAGE
                            runBlocking { clearVncPassword(profile) }
                        }
                    }
                }
            }
            _secretNotice.value = notice
            val chars = broker.request()
            if (chars != null && chars.isEmpty()) {
                chars.fill('\u0000')
                null
            } else {
                chars
            }
        }
    }

    private suspend fun clearVncPassword(profile: ConnectionProfile) {
        val old = profile.vncPasswordRef
        if (old != null) secrets?.remove(old)
        val updated = persistProfile(profile.copy(saveVncPassword = false, vncPasswordRef = null))
        if (_profile.value?.id == updated.id) _profile.value = updated
    }

    private fun startVncSessionFor(
        profile: ConnectionProfile,
        connectHost: String,
        connectPort: Int,
        providerOverride: (() -> CharArray?)? = null,
        cancelOverride: (() -> Unit)? = null,
        tunnelActive: Boolean = false,
    ) {
        val preset = profile.qualityPreset
        val broker = if (providerOverride == null) PasswordBroker() else null
        if (broker != null) {
            passwordBroker = broker
            _passwordPromptId.value = broker.id
        }
        val provider = providerOverride ?: createPasswordProvider(profile, broker!!)
        val onCancel: () -> Unit = cancelOverride ?: {
            if (broker != null) broker.cancel()
        }
        val session = VncSession(
            config = VncConfig(
                host = connectHost,
                port = connectPort,
                jpegQuality = preset.jpegQuality,
                compressLevel = preset.compressLevel,
                encodings = encodings,
                securityPolicy = profile.securityPolicy,
                username = profile.username,
                tlsHost = profile.host,
            ),
            passwordProvider = provider,
            onAuthenticationRequired = { machine.authenticationRequired() },
            onCancel = onCancel,
            unencryptedTransportConsent = { request ->
                when {
                    // An inner plain VNC stream carried through an established,
                    // host-key-verified SSH tunnel is not exposed plaintext.
                    tunnelActive -> true
                    profile.securityPolicy == SecurityPolicy.ALLOW_UNENCRYPTED -> true
                    profile.securityPolicy == SecurityPolicy.ENCRYPTED_ONLY -> false
                    else -> askPrompt(
                        SessionPrompt.UnencryptedTransport(
                            host = profile.host.ifBlank { request.host },
                            port = profile.port,
                        ),
                    ) == true
                }
            },
            certificateVerifier = { certificate ->
                verifyServerCertificate(profile, certificate)
            },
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

    private fun verifyServerCertificate(profile: ConnectionProfile, certificate: ServerCertificate): CertificateAnswer {
        val current = _profile.value ?: profile
        val stored = current.certFingerprint ?: profile.certFingerprint
        val evaluation = CertificateTrust(current.host.ifBlank { profile.host }).evaluate(stored, certificate)
        return when (evaluation) {
            CertificateEvaluation.VerifiedPinned,
            CertificateEvaluation.VerifiedSystemCa,
            -> CertificateAnswer.Accept

            is CertificateEvaluation.FirstUse ->
                decideCertificate(current, certificate, changed = false, oldFingerprint = null)

            is CertificateEvaluation.Changed ->
                decideCertificate(current, certificate, changed = true, oldFingerprint = evaluation.oldFingerprint)

            is CertificateEvaluation.Invalid -> CertificateAnswer.Reject(
                VncErrorKind.CERTIFICATE_REJECTED,
                when {
                    evaluation.expired -> "The server certificate has expired."
                    else -> "The server certificate is not valid yet."
                },
            )
        }
    }

    private fun decideCertificate(
        profile: ConnectionProfile,
        certificate: ServerCertificate,
        changed: Boolean,
        oldFingerprint: String?,
    ): CertificateAnswer {
        val answer = askPrompt(
            SessionPrompt.Certificate(certificate, changed, oldFingerprint),
        ) as? CertificateAnswer
        if (answer is CertificateAnswer.Accept) {
            if (profile.id != 0L) {
                val updated = runBlocking { repository.setCertificateFingerprint(profile.id, certificate.sha256Fingerprint) }
                if (updated != null) _profile.value = updated
            } else {
                _profile.value = profile.copy(certFingerprint = certificate.sha256Fingerprint)
            }
            return CertificateAnswer.Accept
        }
        if (answer is CertificateAnswer.Reject) return answer
        return if (changed) {
            CertificateAnswer.Reject(
                VncErrorKind.CERTIFICATE_CHANGED,
                changedCertificateMessage(oldFingerprint, certificate),
            )
        } else {
            CertificateAnswer.Reject(VncErrorKind.CERTIFICATE_REJECTED, "The server certificate was not trusted.")
        }
    }

    private fun changedCertificateMessage(oldFingerprint: String?, certificate: ServerCertificate): String {
        return "The server certificate changed. The connection was blocked to protect against a man-in-the-middle attack. " +
            "Known SHA-256 fingerprint: ${oldFingerprint ?: "unknown"}. " +
            "Presented SHA-256 fingerprint: ${certificate.sha256Fingerprint}. " +
            "Only trust the new certificate if you know the server was updated."
    }

    private fun askPrompt(prompt: SessionPrompt): Any? = promptCoordinator.ask(prompt)

    private fun cancelAllBrokers() {
        passwordBroker?.cancel()
        _passwordPromptId.value = null
        promptCoordinator.cancelActive()
        _prompt.value = null
    }

    private fun handleEvent(session: VncSession, event: VncEvent) {
        if (session !== _activeSession.value) return
        when (event) {
            VncEvent.Connected -> Unit
            is VncEvent.SecurityChanged -> {
                _securityState.value = event.state
                _ardSession.value = event.ard
            }
            is VncEvent.ServerCutText -> {
                val accepted = clipboardPolicy.incoming(event.text, attempt.get())
                if (accepted != null) _clipboardEvents.tryEmit(accepted)
            }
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
                var message = enrichError(event.kind, event.message, _profile.value)
                var kind = event.kind
                val currentProfile = _profile.value
                if (kind == VncErrorKind.AUTH_FAILED && currentProfile?.vncPasswordRef != null) {
                    val ref = currentProfile.vncPasswordRef
                    val updated = currentProfile.copy(saveVncPassword = false, vncPasswordRef = null)
                    _profile.value = updated
                    cleanupScope.launch {
                        try {
                            if (ref != null) secrets?.remove(ref)
                            repository.save(updated)
                        } catch (_: Throwable) {
                        }
                    }
                    message += "\n\nThe saved password was rejected and has been removed. Enter it again."
                }
                if (kind == VncErrorKind.AUTH_FAILED && currentProfile?.sshPasswordRef != null) {
                    val ref = currentProfile.sshPasswordRef
                    val updated = currentProfile.copy(sshSavePassword = false, sshPasswordRef = null)
                    _profile.value = updated
                    cleanupScope.launch {
                        try {
                            if (ref != null) secrets?.remove(ref)
                            repository.save(updated)
                        } catch (_: Throwable) {
                        }
                    }
                }
                machine.fail(message, kind)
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

    private fun enrichError(kind: VncErrorKind, raw: String, profile: ConnectionProfile?): String {
        val lower = raw.lowercase()
        val policy = profile?.securityPolicy
        val looksLikeSecurityNegotiation =
            lower.contains("security types") ||
                lower.contains("unknown authentication scheme") ||
                lower.contains("unknown vencrypt") ||
                lower.contains("server refused") ||
                lower.contains("encryption is required")
        val hint = when {
            kind == VncErrorKind.ENCRYPTION_REQUIRED ->
                "The server does not offer an encrypted security type. Set encryption to \"Prefer on\" or " +
                    "\"Allow unencrypted\" in the profile. If this is RealVNC, set its encryption to \"Prefer on\" " +
                    "and allow legacy VNC viewers."

            kind == VncErrorKind.TRANSPORT_CONSENT_DENIED ->
                "The unencrypted connection was cancelled. Enable encryption on the server, use an SSH tunnel, " +
                    "or choose \"Allow unencrypted\" in the profile if plaintext is acceptable."
            looksLikeSecurityNegotiation && (lower.contains("tightvnc") || lower.contains(" 16") ||
                lower.contains(", 16") || lower.contains(": 16")) ->
                "The server appears to offer TightVNC's legacy security type 16, which LibVNCClient does not support. " +
                    "Enable standard VNC password or None authentication on the server, or use an SSH tunnel."

            looksLikeSecurityNegotiation && policy == SecurityPolicy.ENCRYPTED_ONLY ->
                "The server rejected the offered encrypted security types. Set encryption to \"Prefer on\" and, on " +
                    "RealVNC, enable legacy VNC viewers. For TightVNC or macOS Screen Sharing without encryption, " +
                    "use an SSH tunnel."

            looksLikeSecurityNegotiation ->
                "If this is RealVNC, set its encryption to \"Prefer on\" and allow legacy VNC viewers; in Drishti VNC " +
                    "set encryption to \"Prefer on\" or \"Allow unencrypted\". TightVNC and macOS Screen Sharing without " +
                    "encryption should be reached through an SSH tunnel."

            else -> null
        }
        return if (hint == null || raw.contains(hint)) raw else "$raw\n\n$hint"
    }

    private fun closeTunnelIfOwned(tunnel: SshTunnel?, force: Boolean) {
        if (tunnel == null) return
        val shouldClose = synchronized(tunnelLock) {
            if (activeTunnel === tunnel) {
                activeTunnel = null
                true
            } else {
                force
            }
        }
        if (shouldClose) {
            try {
                tunnel.close()
            } catch (_: Throwable) {
            }
        }
    }

    /** Called by the connecting sheet when the user substitutes the VNC password. */
    fun submitPassword(password: String) = submitPassword(password, false)

    fun submitPassword(password: String, save: Boolean) {
        val id = _passwordPromptId.value ?: return
        val chars = password.toCharArray()
        if (!submitPassword(id, chars, save)) chars.fill('\u0000')
    }

    /**
     * Submits [chars] for the active password prompt. Copies the buffer before
     * returning and always zeroes the caller's array, so the UI may clear its scratch
     * buffer immediately. On acceptance the private copy is handed to the
     * [PasswordBroker] (its waiter then owns it); rejected copies are zeroed.
     */
    fun submitPassword(promptId: PromptId, chars: CharArray, save: Boolean): Boolean {
        val profile = _profile.value
        val broker = passwordBroker
        if (broker == null || broker.id != promptId || !broker.acceptsAnswer()) {
            chars.fill('\u0000')
            return false
        }
        val owned = takePasswordBuffer(chars)
        _passwordPromptId.value = null
        if (profile != null && profile.id != 0L && secrets != null) {
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    var updated = profile
                    if (save) {
                        val ref = SecretsRepository.vncPasswordKey(profile.id)
                        if (secrets.put(ref, String(owned))) {
                            updated = profile.copy(saveVncPassword = true, vncPasswordRef = ref)
                        } else {
                            _secretNotice.value = "The password could not be saved in encrypted storage."
                        }
                    } else {
                        val old = profile.vncPasswordRef
                        if (old != null) secrets.remove(old)
                        updated = profile.copy(saveVncPassword = false, vncPasswordRef = null)
                    }
                    if (updated != profile) {
                        val persisted = persistProfile(updated)
                        if (_profile.value?.id == persisted.id) _profile.value = persisted
                    }
                } catch (_: Throwable) {
                } finally {
                    // Ownership transfers to the broker; it zeroes rejected buffers.
                    broker.supply(owned)
                }
            }
        } else {
            broker.supply(owned)
        }
        return true
    }

    fun cancelPasswordPrompt(promptId: PromptId) {
        val broker = passwordBroker ?: return
        if (broker.id != promptId) return
        broker.cancel()
        _passwordPromptId.value = null
    }

    // ---- Prompts -------------------------------------------------------------

    fun trustCertificate(promptId: PromptId) {
        promptCoordinator.supply(promptId, PromptKind.CERTIFICATE, CertificateAnswer.Accept)
    }

    fun trustCertificate() {
        promptCoordinator.pending.value
            ?.takeIf { it.kind == PromptKind.CERTIFICATE }
            ?.let { trustCertificate(it.id) }
    }

    fun rejectCertificate(promptId: PromptId) {
        val pending = promptCoordinator.pending.value ?: return
        if (pending.id != promptId) return
        val prompt = pending.prompt as? SessionPrompt.Certificate ?: return
        val answer = if (prompt.changed) {
            CertificateAnswer.Reject(
                VncErrorKind.CERTIFICATE_CHANGED,
                changedCertificateMessage(prompt.oldFingerprint, prompt.certificate),
            )
        } else {
            CertificateAnswer.Reject(VncErrorKind.CERTIFICATE_REJECTED, "The server certificate was not trusted.")
        }
        promptCoordinator.supply(promptId, PromptKind.CERTIFICATE, answer)
    }

    fun rejectCertificate() {
        promptCoordinator.pending.value
            ?.takeIf { it.kind == PromptKind.CERTIFICATE }
            ?.let { rejectCertificate(it.id) }
    }

    fun submitSshPassword(promptId: PromptId, password: String, save: Boolean) {
        promptCoordinator.supply(promptId, PromptKind.SSH_PASSWORD, SshSecretInput(password, save))
    }

    /** Takes ownership of [password]; the coordinator zeroes it when rejected or stale. */
    fun submitSshPassword(promptId: PromptId, password: CharArray, save: Boolean) {
        promptCoordinator.supply(promptId, PromptKind.SSH_PASSWORD, SshSecretInput(password, save))
    }

    fun submitSshPassword(password: String, save: Boolean) {
        promptCoordinator.pending.value
            ?.takeIf { it.kind == PromptKind.SSH_PASSWORD }
            ?.let { submitSshPassword(it.id, password, save) }
    }

    fun submitSshPassphrase(promptId: PromptId, passphrase: String, save: Boolean) {
        promptCoordinator.supply(promptId, PromptKind.SSH_PASSPHRASE, SshSecretInput(passphrase, save))
    }

    /** Takes ownership of [passphrase]; the coordinator zeroes it when rejected or stale. */
    fun submitSshPassphrase(promptId: PromptId, passphrase: CharArray, save: Boolean) {
        promptCoordinator.supply(promptId, PromptKind.SSH_PASSPHRASE, SshSecretInput(passphrase, save))
    }

    fun submitSshPassphrase(passphrase: String, save: Boolean) {
        promptCoordinator.pending.value
            ?.takeIf { it.kind == PromptKind.SSH_PASSPHRASE }
            ?.let { submitSshPassphrase(it.id, passphrase, save) }
    }

    fun approveSecretUnlock(promptId: PromptId) {
        promptCoordinator.supply(promptId, PromptKind.UNLOCK_SECRETS, true)
    }

    fun approveSecretUnlock() {
        promptCoordinator.pending.value
            ?.takeIf { it.kind == PromptKind.UNLOCK_SECRETS }
            ?.let { approveSecretUnlock(it.id) }
    }

    fun denySecretUnlock(promptId: PromptId) {
        promptCoordinator.supply(promptId, PromptKind.UNLOCK_SECRETS, false)
    }

    fun denySecretUnlock() {
        promptCoordinator.pending.value
            ?.takeIf { it.kind == PromptKind.UNLOCK_SECRETS }
            ?.let { denySecretUnlock(it.id) }
    }

    /** Explicitly allows this one connection attempt to continue over plaintext. */
    fun approveTransportConsent(promptId: PromptId) {
        promptCoordinator.supply(promptId, PromptKind.TRANSPORT_CONSENT, true)
    }

    /** Rejects the unencrypted fallback; also the default when no answer arrives. */
    fun denyTransportConsent(promptId: PromptId) {
        promptCoordinator.supply(promptId, PromptKind.TRANSPORT_CONSENT, false)
    }

    /** Answer used when the confirmation is dismissed without a choice. */
    fun cancelTransportConsent(promptId: PromptId) {
        promptCoordinator.supply(promptId, PromptKind.TRANSPORT_CONSENT, false)
    }

    fun approveTransportConsent() {
        promptCoordinator.pending.value
            ?.takeIf { it.kind == PromptKind.TRANSPORT_CONSENT }
            ?.let { approveTransportConsent(it.id) }
    }

    fun denyTransportConsent() {
        promptCoordinator.pending.value
            ?.takeIf { it.kind == PromptKind.TRANSPORT_CONSENT }
            ?.let { denyTransportConsent(it.id) }
    }

    /** Cancels only the matching active prompt; a stale id has no effect. */
    fun cancelPrompt(promptId: PromptId): Boolean = promptCoordinator.cancel(promptId)

    // ---- Clipboard -----------------------------------------------------------

    /** True when this session currently allows phone-to-remote clipboard text. */
    fun canUploadClipboard(): Boolean =
        state.value is SessionState.Running && clipboardPolicy.canUpload(attempt.get())

    /** True when this session currently allows remote-to-phone clipboard text. */
    fun canDownloadClipboard(): Boolean =
        state.value is SessionState.Running && clipboardPolicy.canDownload(attempt.get())

    /**
     * Sends text to the server only when the session is running and session
     * clipboard consent permits upload. Oversized text and echoes are dropped.
     */
    fun sendClipboard(text: String): Boolean {
        if (state.value !is SessionState.Running) return false
        val accepted = clipboardPolicy.outgoing(text, attempt.get()) ?: return false
        _activeSession.value?.sendCutText(accepted) ?: return false
        return true
    }

    /** Changes clipboard consent for the current session only (not persisted). */
    fun setClipboardMode(policy: ClipboardPolicy): Boolean {
        val profile = _profile.value ?: return false
        if (!clipboardPolicy.setPolicy(attempt.get(), profile.id, policy)) return false
        _clipboardMode.value = policy
        if (!policy.download) _clipboardEvents.resetReplayCache()
        return true
    }

    /** Withdraws clipboard consent immediately for the active session. */
    fun revokeClipboardConsent() {
        if (clipboardPolicy.revoke(attempt.get())) {
            _clipboardMode.value = ClipboardPolicy.DISABLED
        }
        _clipboardEvents.resetReplayCache()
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
        clipboardPolicy.onBackground()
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
        clipboardPolicy.onForeground()
        backgroundJob?.cancel()
        backgroundJob = null
    }

    /** User closed the session screen: stop and forget the profile. */
    fun disconnect() {
        attempt.incrementAndGet()
        connectJob?.cancel()
        connectJob = null
        backgroundJob?.cancel()
        backgroundJob = null
        cancelAllBrokers()
        val session = _activeSession.value
        machine.disconnected()
        releaseSession(session)
        if (session == null) {
            val tunnel = synchronized(tunnelLock) { activeTunnel.also { activeTunnel = null } }
            if (tunnel != null) {
                cleanupScope.launch {
                    try {
                        tunnel.close()
                    } catch (_: Throwable) {
                    }
                }
            }
        }
        _connectionLost.value = false
        _closedInBackground.value = false
        _profile.value = null
        clipboardPolicy.onDisconnected()
        _clipboardMode.value = ClipboardPolicy.DISABLED
        _clipboardEvents.resetReplayCache()
        _securityState.value = null
        _ardSession.value = false
        _status.value = null
        _prompt.value = null
        _passwordPromptId.value = null
        _secretNotice.value = null
        // Release the obsolete broker so a reconnect gets a fresh, isolated latch.
        passwordBroker = null
    }

    override fun onCleared() {
        attempt.incrementAndGet()
        connectJob?.cancel()
        backgroundJob?.cancel()
        passwordBroker?.close()
        passwordBroker = null
        promptCoordinator.close()
        _passwordPromptId.value = null
        releaseSession(_activeSession.value)
        val tunnel = synchronized(tunnelLock) { activeTunnel.also { activeTunnel = null } }
        if (tunnel != null) {
            cleanupScope.launch {
                try {
                    tunnel.close()
                } catch (_: Throwable) {
                }
            }
        }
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
                broker.cancel()
            }
            _passwordPromptId.value = null
            promptCoordinator.cancelActive()
            _prompt.value = null
            clipboardPolicy.onDisconnected()
            _clipboardMode.value = ClipboardPolicy.DISABLED
            _clipboardEvents.resetReplayCache()
            val tunnel = synchronized(tunnelLock) { activeTunnel.also { activeTunnel = null } }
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
                try {
                    tunnel?.close()
                } catch (_: Throwable) {
                }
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

    class Factory(
        private val repository: ProfileRepository,
        private val secrets: SecretsRepository? = null,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(SessionViewModel::class.java)) {
                "Unknown ViewModel class: ${modelClass.name}"
            }
            return SessionViewModel(repository, secrets = secrets) as T
        }
    }

    companion object {
        const val GRACE_PERIOD_MS = 30_000L
    }
}
