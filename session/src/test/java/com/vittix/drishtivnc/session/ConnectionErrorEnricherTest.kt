package com.vittix.drishtivnc.session

import com.vittix.drishtivnc.core.SecurityPolicy
import com.vittix.drishtivnc.core.VncErrorKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionErrorEnricherTest {
    @Test
    fun encryptionRequiredAppendsGuidanceAndPreservesRaw() {
        val raw = "security handshake failed"
        val result = enrichConnectionError(VncErrorKind.ENCRYPTION_REQUIRED, raw, SecurityPolicy.PREFER_ENCRYPTED)
        assertTrue(result.startsWith(raw + "\n\n"))
        assertTrue(result.contains("does not offer an encrypted security type"))
    }

    @Test
    fun transportConsentDeniedAppendsGuidance() {
        val result = enrichConnectionError(
            VncErrorKind.TRANSPORT_CONSENT_DENIED,
            "consent denied",
            SecurityPolicy.PREFER_ENCRYPTED,
        )
        assertTrue(result.startsWith("consent denied\n\n"))
        assertTrue(result.contains("The unencrypted connection was cancelled"))
    }

    @Test
    fun tightVncLegacyType16IsDetectedInAllMessageShapes() {
        val raws = listOf(
            "TightVNC security types: 16",
            "server refused type 16",
            "security types offered: 2, 16",
            "unknown authentication scheme: 16",
        )
        for (raw in raws) {
            val result = enrichConnectionError(VncErrorKind.PROTOCOL, raw, SecurityPolicy.PREFER_ENCRYPTED)
            assertTrue("missing TightVNC hint for: $raw", result.contains("legacy security type 16"))
        }
    }

    @Test
    fun encryptedOnlyNegotiationAddsStrictPolicyHint() {
        val result = enrichConnectionError(
            VncErrorKind.PROTOCOL,
            "unknown authentication scheme",
            SecurityPolicy.ENCRYPTED_ONLY,
        )
        assertTrue(result.contains("The server rejected the offered encrypted security types"))
    }

    @Test
    fun preferEncryptedNegotiationAddsGeneralHint() {
        val result = enrichConnectionError(
            VncErrorKind.PROTOCOL,
            "unknown vencrypt",
            SecurityPolicy.PREFER_ENCRYPTED,
        )
        assertTrue(result.contains("If this is RealVNC"))
        assertFalse(result.contains("The server rejected the offered encrypted security types"))
    }

    @Test
    fun allowUnencryptedNegotiationAddsGeneralHint() {
        val result = enrichConnectionError(
            VncErrorKind.PROTOCOL,
            "server refused security types",
            SecurityPolicy.ALLOW_UNENCRYPTED,
        )
        assertTrue(result.contains("If this is RealVNC"))
    }

    @Test
    fun unrelatedErrorIsReturnedUnchanged() {
        assertEquals("Connection refused", enrichConnectionError(VncErrorKind.CONNECTION_REFUSED, "Connection refused", null))
    }

    @Test
    fun negotiationWordsWithNoSecurityKindStillGetHintOnlyWhenMatched() {
        val unrelated = enrichConnectionError(
            VncErrorKind.UNREACHABLE,
            "No route to host",
            SecurityPolicy.PREFER_ENCRYPTED,
        )
        assertEquals("No route to host", unrelated)
    }

    @Test
    fun existingHintIsNotDuplicated() {
        val raw = "security types rejected: 16"
        val first = enrichConnectionError(VncErrorKind.PROTOCOL, raw, SecurityPolicy.PREFER_ENCRYPTED)
        val second = enrichConnectionError(VncErrorKind.PROTOCOL, first, SecurityPolicy.PREFER_ENCRYPTED)
        assertEquals(first, second)
    }

    @Test
    fun negotiationDetectionIsCaseInsensitive() {
        val result = enrichConnectionError(
            VncErrorKind.PROTOCOL,
            "SECURITY TYPES: 16",
            SecurityPolicy.PREFER_ENCRYPTED,
        )
        assertTrue(result.contains("legacy security type 16"))
    }
}
