package com.vittix.drishtivnc.ui

import androidx.annotation.StringRes
import com.vittix.drishtivnc.R
import com.vittix.drishtivnc.core.VncErrorKind
import com.vittix.drishtivnc.core.VncSecurityState
import com.vittix.drishtivnc.data.ClipboardPolicy

internal fun sessionErrorTitle(kind: VncErrorKind?): String = when (kind) {
    VncErrorKind.AUTH_FAILED -> "Wrong password"
    VncErrorKind.CONNECTION_REFUSED -> "Connection refused"
    VncErrorKind.UNREACHABLE -> "Server not reachable"
    VncErrorKind.PROTOCOL -> "Not a compatible VNC server"
    VncErrorKind.ENCRYPTION_REQUIRED -> "Encryption required"
    VncErrorKind.TLS_FAILED -> "Secure connection failed"
    VncErrorKind.CERTIFICATE_REJECTED -> "Certificate not trusted"
    VncErrorKind.CERTIFICATE_CHANGED -> "Certificate changed"
    VncErrorKind.SSH_AUTH_FAILED -> "SSH authentication failed"
    VncErrorKind.SSH_HOST_KEY_CHANGED -> "SSH host key changed"
    VncErrorKind.SSH_FORWARD_REFUSED -> "SSH port forwarding refused"
    VncErrorKind.SSH_CONNECTION_FAILED -> "SSH connection failed"
    VncErrorKind.SSH_KEY_FAILED -> "SSH key problem"
    else -> "Connection failed"
}

@StringRes
internal fun sessionErrorTitleRes(kind: VncErrorKind?): Int = when (kind) {
    VncErrorKind.AUTH_FAILED -> R.string.session_error_auth_failed
    VncErrorKind.CONNECTION_REFUSED -> R.string.session_error_connection_refused
    VncErrorKind.UNREACHABLE -> R.string.session_error_unreachable
    VncErrorKind.PROTOCOL -> R.string.session_error_protocol
    VncErrorKind.ENCRYPTION_REQUIRED -> R.string.session_error_encryption_required
    VncErrorKind.TLS_FAILED -> R.string.session_error_tls_failed
    VncErrorKind.CERTIFICATE_REJECTED -> R.string.session_error_certificate_rejected
    VncErrorKind.CERTIFICATE_CHANGED -> R.string.session_error_certificate_changed
    VncErrorKind.SSH_AUTH_FAILED -> R.string.session_error_ssh_auth_failed
    VncErrorKind.SSH_HOST_KEY_CHANGED -> R.string.session_error_ssh_host_key_changed
    VncErrorKind.SSH_FORWARD_REFUSED -> R.string.session_error_ssh_forward_refused
    VncErrorKind.SSH_CONNECTION_FAILED -> R.string.session_error_ssh_connection_failed
    VncErrorKind.SSH_KEY_FAILED -> R.string.session_error_ssh_key_failed
    else -> R.string.session_error_generic
}

internal fun clipboardUploadBlockedMessage(uploadEnabledForSession: Boolean): String =
    if (!uploadEnabledForSession) {
        "Phone-to-remote clipboard sharing is off for this session"
    } else {
        "Clipboard sharing is paused while the app is in the background"
    }

@StringRes
internal fun clipboardUploadBlockedMessageRes(uploadEnabledForSession: Boolean): Int =
    if (!uploadEnabledForSession) {
        R.string.session_clipboard_upload_off
    } else {
        R.string.session_clipboard_paused_background
    }

@StringRes
internal fun clipboardModeLabelRes(mode: ClipboardPolicy): Int = when (mode) {
    ClipboardPolicy.DISABLED -> R.string.session_clipboard_mode_disabled
    ClipboardPolicy.UPLOAD_ONLY -> R.string.session_clipboard_mode_upload
    ClipboardPolicy.DOWNLOAD_ONLY -> R.string.session_clipboard_mode_download
    ClipboardPolicy.BIDIRECTIONAL -> R.string.session_clipboard_mode_both
}

@StringRes
internal fun securityStateLabelRes(state: VncSecurityState): Int = when (state) {
    VncSecurityState.NOT_ENCRYPTED -> R.string.session_security_not_encrypted
    VncSecurityState.ENCRYPTED_NOT_VERIFIED -> R.string.session_security_encrypted_not_verified
    VncSecurityState.ENCRYPTED_VERIFIED -> R.string.session_security_encrypted_verified
}
