package com.vittix.drishtivnc.ui

import com.vittix.drishtivnc.core.SecurityPolicy
import com.vittix.drishtivnc.data.ClipboardPolicy
import com.vittix.drishtivnc.data.ConnectionProfile
import com.vittix.drishtivnc.data.QualityPreset
import com.vittix.drishtivnc.data.SshAuthMode

/** Form fields that can receive inline validation and first-error focus. */
internal enum class ProfileEditorField {
    NAME,
    HOST,
    PORT,
    SSH_HOST,
    SSH_PORT,
    SSH_USERNAME,
    SSH_KEY,
}

/** Logical, grouped order of the profile editor sections. */
internal enum class ProfileEditorSection {
    CONNECTION,
    AUTHENTICATION,
    SECURITY,
    SSH,
    DISPLAY,
    ADVANCED,
}

/**
 * Non-secret form state. Every member may live in `rememberSaveable`; credentials
 * and private-key text never enter this model.
 */
internal data class ProfileEditorDraft(
    val name: String = "",
    val host: String = "",
    val port: String = ConnectionProfile.DEFAULT_PORT.toString(),
    val username: String = "",
    val qualityKey: String = QualityPreset.BALANCED.key,
    val securityKey: String = SecurityPolicy.PREFER_ENCRYPTED.key,
    val clipboardPolicyKey: String = ClipboardPolicy.DISABLED.key,
    val saveVncPassword: Boolean = false,
    val requireBiometric: Boolean = false,
    val sshEnabled: Boolean = false,
    val sshHost: String = "",
    val sshPort: String = ConnectionProfile.DEFAULT_SSH_PORT.toString(),
    val sshUsername: String = "",
    val sshAuthKey: String = SshAuthMode.PASSWORD.key,
    val sshSavePassword: Boolean = false,
    val sshSavePassphrase: Boolean = false,
) {
    val parsedPort: Int get() = port.toIntOrNull() ?: 0
    val parsedSshPort: Int get() = sshPort.toIntOrNull() ?: 0
    val parsedClipboardPolicy: ClipboardPolicy get() = ClipboardPolicy.fromKey(clipboardPolicyKey)
    val parsedQuality: QualityPreset get() = QualityPreset.fromKey(qualityKey)
    val parsedSecurity: SecurityPolicy get() = SecurityPolicy.fromKey(securityKey)
    val parsedSshAuth: SshAuthMode get() = SshAuthMode.fromKey(sshAuthKey)

    companion object {
        fun from(profile: ConnectionProfile?): ProfileEditorDraft = if (profile == null) {
            ProfileEditorDraft()
        } else {
            ProfileEditorDraft(
                name = profile.name,
                host = profile.host,
                port = profile.port.toString(),
                username = profile.username,
                qualityKey = profile.quality ?: QualityPreset.BALANCED.key,
                securityKey = profile.security ?: SecurityPolicy.PREFER_ENCRYPTED.key,
                clipboardPolicyKey = profile.clipboardPolicy ?: ClipboardPolicy.DISABLED.key,
                saveVncPassword = profile.saveVncPassword,
                requireBiometric = profile.requireBiometric,
                sshEnabled = profile.sshEnabled,
                sshHost = profile.sshHost,
                sshPort = profile.sshPort.toString(),
                sshUsername = profile.sshUsername,
                sshAuthKey = profile.sshAuth ?: SshAuthMode.PASSWORD.key,
                sshSavePassword = profile.sshSavePassword,
                sshSavePassphrase = profile.sshSavePassphrase,
            )
        }
    }
}

/** Builds the persistable profile from the non-secret draft and preserved references. */
internal fun ProfileEditorDraft.toProfile(
    id: Long,
    lastUsedAt: Long = 0L,
    thumbnailPath: String? = null,
    certFingerprint: String? = null,
    vncPasswordRef: String? = null,
    sshPasswordRef: String? = null,
    sshKeyRef: String? = null,
    sshKeyName: String? = null,
    sshKeyPassphraseRef: String? = null,
    sshHostKeyFingerprint: String? = null,
): ConnectionProfile = ConnectionProfile(
    id = id,
    name = name,
    host = host,
    port = parsedPort,
    username = username,
    quality = qualityKey,
    lastUsedAt = lastUsedAt,
    thumbnailPath = thumbnailPath,
    security = securityKey,
    clipboardPolicy = clipboardPolicyKey,
    clipboardEnabled = parsedClipboardPolicy == ClipboardPolicy.BIDIRECTIONAL,
    saveVncPassword = saveVncPassword,
    vncPasswordRef = vncPasswordRef,
    certFingerprint = certFingerprint,
    requireBiometric = requireBiometric,
    sshEnabled = sshEnabled,
    sshHost = sshHost,
    sshPort = parsedSshPort,
    sshUsername = sshUsername,
    sshAuth = sshAuthKey,
    sshSavePassword = sshSavePassword,
    sshPasswordRef = sshPasswordRef,
    sshKeyRef = sshKeyRef,
    sshKeyName = sshKeyName,
    sshSavePassphrase = sshSavePassphrase,
    sshKeyPassphraseRef = sshKeyPassphraseRef,
    sshHostKeyFingerprint = sshHostKeyFingerprint,
)

/** Maps a repository validation message to the field that should show it. */
internal fun profileFieldForError(message: String?): ProfileEditorField? = when (message) {
    "Enter a name" -> ProfileEditorField.NAME
    "Enter a host name or address",
    "The host must not contain spaces",
    -> ProfileEditorField.HOST
    "Enter a port between 1 and 65535" -> ProfileEditorField.PORT
    "The SSH host must not contain spaces" -> ProfileEditorField.SSH_HOST
    "Enter an SSH port between 1 and 65535" -> ProfileEditorField.SSH_PORT
    "Enter an SSH username" -> ProfileEditorField.SSH_USERNAME
    "Import an SSH private key for this profile" -> ProfileEditorField.SSH_KEY
    else -> null
}

/** Host and port share one row only when the width and font scale leave room. */
internal fun profileHostPortSideBySide(contentWidthDp: Float, fontScale: Float): Boolean =
    fontScale <= 1.0f && contentWidthDp >= 320f

/** Identity of the stored VNC password presented to the user while editing. */
internal enum class VncCredentialState { NONE, WILL_SAVE, KEPT, WILL_REMOVE }

internal fun vncCredentialState(hasSavedCredential: Boolean, saveVncPassword: Boolean): VncCredentialState =
    when {
        hasSavedCredential && saveVncPassword -> VncCredentialState.KEPT
        hasSavedCredential && !saveVncPassword -> VncCredentialState.WILL_REMOVE
        !hasSavedCredential && saveVncPassword -> VncCredentialState.WILL_SAVE
        else -> VncCredentialState.NONE
    }

/** Identity of the SSH private key presented to the user while editing. */
internal enum class SshKeyCredentialState { NONE, SAVED, REPLACEMENT, REMOVED }

internal fun sshKeyCredentialState(
    hasSavedKey: Boolean,
    hasPendingKey: Boolean,
    keyRemoved: Boolean,
): SshKeyCredentialState = when {
    hasPendingKey -> SshKeyCredentialState.REPLACEMENT
    hasSavedKey && keyRemoved -> SshKeyCredentialState.REMOVED
    hasSavedKey -> SshKeyCredentialState.SAVED
    else -> SshKeyCredentialState.NONE
}

/** Advanced options start collapsed for new profiles and open for profiles that use them. */
internal fun advancedSectionExpandedByDefault(profile: ConnectionProfile?): Boolean {
    if (profile == null) return false
    val clip = profile.clipboardPolicy ?: ClipboardPolicy.DISABLED.key
    return clip != ClipboardPolicy.DISABLED.key ||
        profile.saveVncPassword ||
        profile.requireBiometric ||
        profile.vncPasswordRef != null ||
        profile.sshSavePassword ||
        profile.sshSavePassphrase
}

/** First-time save attempt switches inline validation on; later edits keep it live. */
internal fun shouldShowValidation(attemptedSave: Boolean, error: String?): Boolean =
    attemptedSave && error != null

/** Maximum readable content width for the editor, matching the dashboard cap. */
internal const val PROFILE_EDITOR_MAX_WIDTH_DP: Float = 720f
