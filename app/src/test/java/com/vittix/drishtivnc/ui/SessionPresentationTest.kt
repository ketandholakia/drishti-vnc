package com.vittix.drishtivnc.ui

import com.vittix.drishtivnc.core.VncErrorKind
import org.junit.Assert.assertEquals
import org.junit.Test

class SessionPresentationTest {
    @Test
    fun mappedKindsUseTheirDedicatedTitles() {
        assertEquals("Wrong password", sessionErrorTitle(VncErrorKind.AUTH_FAILED))
        assertEquals("Connection refused", sessionErrorTitle(VncErrorKind.CONNECTION_REFUSED))
        assertEquals("Server not reachable", sessionErrorTitle(VncErrorKind.UNREACHABLE))
        assertEquals("Not a compatible VNC server", sessionErrorTitle(VncErrorKind.PROTOCOL))
        assertEquals("Encryption required", sessionErrorTitle(VncErrorKind.ENCRYPTION_REQUIRED))
        assertEquals("Secure connection failed", sessionErrorTitle(VncErrorKind.TLS_FAILED))
        assertEquals("Certificate not trusted", sessionErrorTitle(VncErrorKind.CERTIFICATE_REJECTED))
        assertEquals("Certificate changed", sessionErrorTitle(VncErrorKind.CERTIFICATE_CHANGED))
        assertEquals("SSH authentication failed", sessionErrorTitle(VncErrorKind.SSH_AUTH_FAILED))
        assertEquals("SSH host key changed", sessionErrorTitle(VncErrorKind.SSH_HOST_KEY_CHANGED))
        assertEquals("SSH port forwarding refused", sessionErrorTitle(VncErrorKind.SSH_FORWARD_REFUSED))
        assertEquals("SSH connection failed", sessionErrorTitle(VncErrorKind.SSH_CONNECTION_FAILED))
        assertEquals("SSH key problem", sessionErrorTitle(VncErrorKind.SSH_KEY_FAILED))
    }

    @Test
    fun unmappedOrMissingKindsUseGenericTitle() {
        assertEquals("Connection failed", sessionErrorTitle(null))
        assertEquals("Connection failed", sessionErrorTitle(VncErrorKind.UNKNOWN))
        assertEquals("Connection failed", sessionErrorTitle(VncErrorKind.TRANSPORT_CONSENT_DENIED))
    }

    @Test
    fun clipboardBlockedMessageReflectsPolicyAndBackgroundPause() {
        assertEquals(
            "Clipboard sharing is paused while the app is in the background",
            clipboardUploadBlockedMessage(uploadEnabledForSession = true),
        )
        assertEquals(
            "Phone-to-remote clipboard sharing is off for this session",
            clipboardUploadBlockedMessage(uploadEnabledForSession = false),
        )
    }
}
