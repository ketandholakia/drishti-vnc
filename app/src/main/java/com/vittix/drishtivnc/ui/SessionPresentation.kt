package com.vittix.drishtivnc.ui

import com.vittix.drishtivnc.core.VncErrorKind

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

internal fun clipboardUploadBlockedMessage(uploadEnabledForSession: Boolean): String =
    if (uploadEnabledForSession) {
        "Clipboard sharing is paused while the app is in the background"
    } else {
        "Phone-to-remote clipboard sharing is off for this session"
    }
