package com.vittix.drishtivnc.session

import java.util.concurrent.atomic.AtomicLong

/** Immutable identity for one distinct session prompt. Unique for the lifetime of the process. */
@JvmInline
value class PromptId(val value: Long) {
    companion object {
        private val sequence = AtomicLong(0)

        fun next(): PromptId = PromptId(sequence.incrementAndGet())
    }
}

enum class PromptKind {
    CERTIFICATE,
    SSH_PASSWORD,
    SSH_PASSPHRASE,
    UNLOCK_SECRETS,
    VNC_PASSWORD,
    TRANSPORT_CONSENT,
}

/** A published prompt together with the identity an answer must carry. */
data class PendingPrompt(
    val id: PromptId,
    val kind: PromptKind,
    val prompt: SessionPrompt,
)

internal fun SessionPrompt.kind(): PromptKind = when (this) {
    is SessionPrompt.Certificate -> PromptKind.CERTIFICATE
    is SessionPrompt.SshPassword -> PromptKind.SSH_PASSWORD
    is SessionPrompt.SshPassphrase -> PromptKind.SSH_PASSPHRASE
    SessionPrompt.UnlockSecrets -> PromptKind.UNLOCK_SECRETS
    is SessionPrompt.UnencryptedTransport -> PromptKind.TRANSPORT_CONSENT
}
