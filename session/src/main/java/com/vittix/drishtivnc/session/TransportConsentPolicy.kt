package com.vittix.drishtivnc.session

import com.vittix.drishtivnc.core.SecurityPolicy

internal enum class TransportConsentDecision { ALLOW, DENY, PROMPT }

/**
 * Decides how an unencrypted VNC fallback is handled for a connection attempt.
 * An inner plain stream carried through an established, host-key-verified SSH
 * tunnel is not exposed plaintext and needs no prompt.
 */
internal fun transportConsentDecision(
    tunnelActive: Boolean,
    policy: SecurityPolicy,
): TransportConsentDecision = when {
    tunnelActive -> TransportConsentDecision.ALLOW
    policy == SecurityPolicy.ALLOW_UNENCRYPTED -> TransportConsentDecision.ALLOW
    policy == SecurityPolicy.ENCRYPTED_ONLY -> TransportConsentDecision.DENY
    else -> TransportConsentDecision.PROMPT
}
