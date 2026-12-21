package com.vittix.drishtivnc.session

import com.vittix.drishtivnc.core.SecurityPolicy
import org.junit.Assert.assertEquals
import org.junit.Test

class TransportConsentPolicyTest {
    @Test
    fun sshTunnelAllowsPlainInnerStreamUnderEncryptedOnlyPolicy() {
        assertEquals(
            TransportConsentDecision.ALLOW,
            transportConsentDecision(tunnelActive = true, policy = SecurityPolicy.ENCRYPTED_ONLY),
        )
    }

    @Test
    fun sshTunnelAllowsPlainInnerStreamUnderPreferPolicy() {
        assertEquals(
            TransportConsentDecision.ALLOW,
            transportConsentDecision(tunnelActive = true, policy = SecurityPolicy.PREFER_ENCRYPTED),
        )
    }

    @Test
    fun allowUnencryptedPolicyAllowsWithoutPrompt() {
        assertEquals(
            TransportConsentDecision.ALLOW,
            transportConsentDecision(tunnelActive = false, policy = SecurityPolicy.ALLOW_UNENCRYPTED),
        )
    }

    @Test
    fun encryptedOnlyPolicyDeniesWithoutPrompt() {
        assertEquals(
            TransportConsentDecision.DENY,
            transportConsentDecision(tunnelActive = false, policy = SecurityPolicy.ENCRYPTED_ONLY),
        )
    }

    @Test
    fun preferEncryptedPolicyPromptsBeforeFallback() {
        assertEquals(
            TransportConsentDecision.PROMPT,
            transportConsentDecision(tunnelActive = false, policy = SecurityPolicy.PREFER_ENCRYPTED),
        )
    }
}
