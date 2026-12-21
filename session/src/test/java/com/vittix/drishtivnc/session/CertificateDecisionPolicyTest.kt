package com.vittix.drishtivnc.session

import com.vittix.drishtivnc.core.VncErrorKind
import com.vittix.drishtivnc.core.ServerCertificate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CertificateDecisionPolicyTest {
    private fun certificate(fingerprint: String) = ServerCertificate(
        certificates = emptyList(),
        subject = "CN=vnc.example",
        issuer = "CN=vnc.example",
        notBefore = 0L,
        notAfter = 0L,
        sha256Fingerprint = fingerprint,
    )

    @Test
    fun expiredCertificateMessage() {
        assertEquals("The server certificate has expired.", invalidCertificateMessage(expired = true))
    }

    @Test
    fun notYetValidCertificateMessage() {
        assertEquals("The server certificate is not valid yet.", invalidCertificateMessage(expired = false))
    }

    @Test
    fun changedCertificateMessageNamesOldAndPresentedFingerprints() {
        val message = changedCertificateMessage("OLD:FP", certificate("NEW:FP"))
        assertTrue(message.contains("OLD:FP"))
        assertTrue(message.contains("NEW:FP"))
        assertTrue(message.contains("man-in-the-middle"))
        assertTrue(message.contains("Only trust the new certificate"))
    }

    @Test
    fun changedCertificateMessageHandlesUnknownOldFingerprint() {
        val message = changedCertificateMessage(null, certificate("NEW:FP"))
        assertTrue(message.contains("Known SHA-256 fingerprint: unknown."))
        assertTrue(message.contains("NEW:FP"))
    }

    @Test
    fun rejectionOfNewUntrustedCertificateUsesRejectedKind() {
        val reject = untrustedCertificateRejection(false, null, certificate("NEW:FP"))
        assertEquals(VncErrorKind.CERTIFICATE_REJECTED, reject.kind)
        assertEquals("The server certificate was not trusted.", reject.message)
    }

    @Test
    fun rejectionOfChangedCertificateUsesChangedKindAndMessage() {
        val reject = untrustedCertificateRejection(true, "OLD:FP", certificate("NEW:FP"))
        assertEquals(VncErrorKind.CERTIFICATE_CHANGED, reject.kind)
        assertEquals(changedCertificateMessage("OLD:FP", certificate("NEW:FP")), reject.message)
    }
}
