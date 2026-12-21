package com.vittix.drishtivnc.session

import com.vittix.drishtivnc.core.SecurityPolicy
import com.vittix.drishtivnc.core.VncErrorKind

/**
 * Appends a plain-language hint to a raw native error message when the error
 * looks like a security-negotiation mismatch or an explicit policy refusal.
 * The raw message is always preserved, and an already-present hint is not
 * appended twice.
 */
internal fun enrichConnectionError(kind: VncErrorKind, raw: String, policy: SecurityPolicy?): String {
    val lower = raw.lowercase()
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
