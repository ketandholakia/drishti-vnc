package com.vittix.drishtivnc.session

import com.vittix.drishtivnc.core.ServerCertificate

/** UI prompts that block connection setup until the user answers. */
sealed interface SessionPrompt {
    data class Certificate(
        val certificate: ServerCertificate,
        val changed: Boolean,
        val oldFingerprint: String?,
    ) : SessionPrompt

    data class SshPassword(
        val notice: String?,
        val defaultSave: Boolean,
    ) : SessionPrompt

    data class SshPassphrase(
        val notice: String?,
        val defaultSave: Boolean,
    ) : SessionPrompt

    data object UnlockSecrets : SessionPrompt
}

data class SshSecretInput(val value: String, val save: Boolean)
