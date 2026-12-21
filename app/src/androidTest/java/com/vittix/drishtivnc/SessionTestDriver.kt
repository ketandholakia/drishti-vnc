package com.vittix.drishtivnc

import android.os.SystemClock
import com.vittix.drishtivnc.core.VncErrorKind
import com.vittix.drishtivnc.data.ConnectionProfile
import com.vittix.drishtivnc.session.SessionPrompt
import com.vittix.drishtivnc.session.SessionState
import com.vittix.drishtivnc.session.SessionViewModel
import com.vittix.drishtivnc.data.ProfileRepository
import kotlinx.coroutines.runBlocking

fun profileById(repo: ProfileRepository, id: Long): ConnectionProfile =
    runBlocking { requireNotNull(repo.get(id)) }

data class ConnectOutcome(
    val running: Boolean,
    val errorKind: VncErrorKind?,
    val error: String?,
    val timedOut: Boolean,
    val prompts: List<SessionPrompt>,
)

/**
 * Drives SessionViewModel directly from an instrumentation test: answers
 * certificate/SSH prompts and submits the VNC password when Authenticating.
 */
fun driveSession(
    viewModel: SessionViewModel,
    profile: ConnectionProfile,
    vncPassword: String,
    sshPassword: String? = null,
    sshPassphrase: String? = null,
    saveVnc: Boolean = false,
    saveSsh: Boolean = false,
    onUnencryptedTransport: (SessionPrompt.UnencryptedTransport) -> Boolean = { false },
    onCertificate: (SessionPrompt.Certificate) -> Boolean = { false },
    timeoutMs: Long = 45_000L,
): ConnectOutcome {
    val prompts = mutableListOf<SessionPrompt>()
    var lastPrompt: SessionPrompt? = null
    var vncSubmitted = false
    viewModel.connect(profile)
    val deadline = SystemClock.uptimeMillis() + timeoutMs
    while (SystemClock.uptimeMillis() < deadline) {
        val prompt = viewModel.prompt.value
        if (prompt != null && prompt !== lastPrompt) {
            lastPrompt = prompt
            prompts += prompt
            when (prompt) {
                is SessionPrompt.Certificate ->
                    if (onCertificate(prompt)) viewModel.trustCertificate() else viewModel.rejectCertificate()
                is SessionPrompt.SshPassword ->
                    viewModel.submitSshPassword(sshPassword ?: "", saveSsh)
                is SessionPrompt.SshPassphrase ->
                    viewModel.submitSshPassphrase(sshPassphrase ?: "", saveSsh)
                is SessionPrompt.UnencryptedTransport ->
                    if (onUnencryptedTransport(prompt)) viewModel.approveTransportConsent() else viewModel.denyTransportConsent()
                SessionPrompt.UnlockSecrets -> viewModel.denySecretUnlock()
            }
        }
        when (val state = viewModel.state.value) {
            is SessionState.Running ->
                return ConnectOutcome(true, null, null, false, prompts.toList())
            is SessionState.Authenticating -> if (!vncSubmitted) {
                vncSubmitted = true
                viewModel.submitPassword(vncPassword, saveVnc)
            }
            is SessionState.Closed -> if (state.error != null) {
                return ConnectOutcome(false, state.errorKind, state.error, false, prompts.toList())
            }
            else -> Unit
        }
        SystemClock.sleep(20)
    }
    return ConnectOutcome(false, null, null, true, prompts.toList())
}

fun waitUntil(timeoutMs: Long, condition: () -> Boolean): Boolean {
    val deadline = SystemClock.uptimeMillis() + timeoutMs
    while (SystemClock.uptimeMillis() < deadline) {
        if (condition()) return true
        SystemClock.sleep(20)
    }
    return condition()
}
