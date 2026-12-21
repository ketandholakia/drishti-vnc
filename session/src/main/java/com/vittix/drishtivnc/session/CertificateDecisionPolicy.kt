package com.vittix.drishtivnc.session

import com.vittix.drishtivnc.core.CertificateAnswer
import com.vittix.drishtivnc.core.ServerCertificate
import com.vittix.drishtivnc.core.VncErrorKind

internal fun invalidCertificateMessage(expired: Boolean): String =
    if (expired) "The server certificate has expired." else "The server certificate is not valid yet."

internal fun changedCertificateMessage(oldFingerprint: String?, certificate: ServerCertificate): String {
    return "The server certificate changed. The connection was blocked to protect against a man-in-the-middle attack. " +
        "Known SHA-256 fingerprint: ${oldFingerprint ?: "unknown"}. " +
        "Presented SHA-256 fingerprint: ${certificate.sha256Fingerprint}. " +
        "Only trust the new certificate if you know the server was updated."
}

/**
 * Rejection returned when the user declines an untrusted certificate prompt or
 * dismisses it without an answer.
 */
internal fun untrustedCertificateRejection(
    changed: Boolean,
    oldFingerprint: String?,
    certificate: ServerCertificate,
): CertificateAnswer.Reject =
    if (changed) {
        CertificateAnswer.Reject(
            VncErrorKind.CERTIFICATE_CHANGED,
            changedCertificateMessage(oldFingerprint, certificate),
        )
    } else {
        CertificateAnswer.Reject(VncErrorKind.CERTIFICATE_REJECTED, "The server certificate was not trusted.")
    }
