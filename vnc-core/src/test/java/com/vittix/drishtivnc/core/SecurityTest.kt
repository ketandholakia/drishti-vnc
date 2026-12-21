package com.vittix.drishtivnc.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class SecurityTest {

    private val certPem = """
        -----BEGIN CERTIFICATE-----
        MIIDSzCCAjOgAwIBAgIUahRry4izP2N2dqlguHZP+kumGBowDQYJKoZIhvcNAQEL
        BQAwMjEZMBcGA1UEAwwQdm5jLmV4YW1wbGUudGVzdDEVMBMGA1UECgwMRHJpc2h0
        aSBUZXN0MB4XDTI2MTIxNzA3MDMzOFoXDTM2MTIxNDA3MDMzOFowMjEZMBcGA1UE
        AwwQdm5jLmV4YW1wbGUudGVzdDEVMBMGA1UECgwMRHJpc2h0aSBUZXN0MIIBIjAN
        BgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEAhwz7gxarzSG//B2x0OAIz9slbFhH
        1y+ADOiOVxn1qOqQi2dnvIv1fHSQb2Bg5X3ra2UsSm9PsrbDbqrvqAUuN11JPm9m
        xzYw5034VisjXTIAPZ5mITGRKhfcy+FkSIpAY7stvAE/AuYUg54tOK2UvdwadMAt
        5UdJOtAZNrmhuSGqO0MFgCEycpAnGxC+JjKDcSOqX6tcf9GnHHQIrvhhdpqR/ias
        mDCkkJnGXl/Sm5s9wQcspDEwfUtDezNH0ae53kdRXlxZMNnSDI1UYKOGlfs/VyX+
        NYSpNT0+K9YBg1394Dsgdhc5sbS9em5ywHYzJJmOJloYrUpCbwtpcROvvwIDAQAB
        o1kwVzA2BgNVHREELzAtghB2bmMuZXhhbXBsZS50ZXN0ghMqLndpbGQuZXhhbXBs
        ZS50ZXN0hwR/AAABMB0GA1UdDgQWBBTzahDFL8zDvppXqQuz3oSkO2jWczANBgkq
        hkiG9w0BAQsFAAOCAQEAQSInH+FflH5cNMhuyIH3004x7763qrrZWsMTF26RZaIR
        Q6Q5h7QsCwvksoTFfu0CIP153HSLodSGYWP0KsXwhuwV3/BGAUE4fn34SjnM4eCF
        IJqrmztBoDdUx2WV1E1+YLXSEYgtdc1aeyGuf71FxNjB8zMqy/ovp+Al6HssoKz8
        mXveWjHApSsQ9m6JzAGKnEDLb5WX+HEGqmINUkJ0p9QsZ7LkZmWJs9WaKOlDbFSk
        ZK2+P9wlX+BmhettJ2fuyTAlL2/6bT5gc5mh4RCgSGQkA/a5UflqZD7vk+bGpKpS
        M0w97+YJcnrhwUoJG1wrynz7AWYgMG/vtVC/PFbYvQ==
        -----END CERTIFICATE-----
    """.trimIndent()

    private fun certDer(): ByteArray {
        val body = certPem.lines().filterNot { it.startsWith("-----") }.joinToString("")
        return Base64.getDecoder().decode(body)
    }

    private fun serverCert(): ServerCertificate {
        val parsed = ServerCertificate.parse(certDer(), emptyArray())
        assertNotNull(parsed)
        return parsed!!
    }

    @Test
    fun parsesCertificateDetailsAndSha256Fingerprint() {
        val cert = serverCert()
        assertTrue(cert.subject.contains("vnc.example.test"))
        assertTrue(cert.issuer.contains("Drishti Test"))
        assertTrue(cert.notAfter > cert.notBefore)
        assertTrue(Regex("([0-9A-F]{2}:){31}[0-9A-F]{2}").matches(cert.sha256Fingerprint))
    }

    @Test
    fun hostnameMatchingHandlesSanWildcardAndIp() {
        val leaf = serverCert().leaf
        assertTrue(CertificateTrust.hostnameMatches("vnc.example.test", leaf))
        assertTrue(CertificateTrust.hostnameMatches("VNC.EXAMPLE.TEST.", leaf))
        assertFalse(CertificateTrust.hostnameMatches("other.example.test", leaf))
        assertTrue(CertificateTrust.hostnameMatches("a.wild.example.test", leaf))
        assertFalse(CertificateTrust.hostnameMatches("a.b.wild.example.test", leaf))
        assertFalse(CertificateTrust.hostnameMatches("wild.example.test", leaf))
        assertTrue(CertificateTrust.hostnameMatches("127.0.0.1", leaf))
        assertFalse(CertificateTrust.hostnameMatches("127.0.0.2", leaf))
    }

    @Test
    fun trustPolicyPinsSystemCaAndDetectsChanges() {
        val cert = serverCert()
        val untrusted = CertificateTrust("vnc.example.test") { false }
        assertTrue(untrusted.evaluate(null, cert) is CertificateEvaluation.FirstUse)
        assertTrue(untrusted.evaluate(cert.sha256Fingerprint, cert) is CertificateEvaluation.VerifiedPinned)
        val changed = untrusted.evaluate("00:11:22", cert)
        assertTrue(changed is CertificateEvaluation.Changed)
        assertEquals("00:11:22", (changed as CertificateEvaluation.Changed).oldFingerprint)

        val systemTrusted = CertificateTrust("vnc.example.test") { true }
        assertTrue(systemTrusted.evaluate(null, cert) is CertificateEvaluation.VerifiedSystemCa)
        val wrongHost = CertificateTrust("other.example.test") { true }
        assertTrue(wrongHost.evaluate(null, cert) is CertificateEvaluation.FirstUse)
    }

    @Test
    fun latin1ClipboardReplacesNonLatin1Characters() {
        val encoded = ClipboardText.toLatin1("café 中文 😀")
        val decoded = ClipboardText.fromLatin1(encoded)
        assertEquals("café ?? ?", decoded)
        assertEquals(0xE9.toByte(), encoded[3])
        assertEquals('?'.code.toByte(), encoded[5])
        assertEquals('?'.code.toByte(), encoded[6])
        assertEquals('?'.code.toByte(), encoded[8])
    }

    @Test
    fun nativeErrorOrdinalsStayStable() {
        assertEquals(VncErrorKind.ENCRYPTION_REQUIRED, VncErrorKind.fromOrdinal(5))
        assertEquals(VncErrorKind.TLS_FAILED, VncErrorKind.fromOrdinal(6))
        assertEquals(VncErrorKind.CERTIFICATE_REJECTED, VncErrorKind.fromOrdinal(7))
        assertEquals(VncErrorKind.UNKNOWN, VncErrorKind.fromOrdinal(999))
    }

    @Test
    fun cp4T01_certificateValidityIsCheckedBeforeTrustAndPins() {
        val cert = serverCert()
        val trust = CertificateTrust("vnc.example.test") { true }
        val expired = trust.evaluate(cert.sha256Fingerprint, cert, nowMillis = cert.notAfter + 1)
        assertTrue(expired is CertificateEvaluation.Invalid)
        assertTrue((expired as CertificateEvaluation.Invalid).expired)
        assertFalse(expired.notYetValid)

        val early = trust.evaluate(null, cert, nowMillis = cert.notBefore - 1)
        assertTrue(early is CertificateEvaluation.Invalid)
        assertTrue((early as CertificateEvaluation.Invalid).notYetValid)
        assertFalse(early.expired)

        val valid = trust.evaluate(null, cert, nowMillis = cert.notBefore + 1)
        assertTrue(valid is CertificateEvaluation.VerifiedSystemCa)
    }

    @Test
    fun cp4T02_hostnameIdentityEdgeCases() {
        val leaf = serverCert().leaf
        assertTrue(CertificateTrust.hostnameMatches("[127.0.0.1]", leaf))
        assertTrue(CertificateTrust.hostnameMatches("a.wild.example.test.", leaf))
        assertFalse(CertificateTrust.hostnameMatches("xn--a.wild.example.test", leaf))
        assertFalse(CertificateTrust.hostnameMatches("*.wild.example.test", leaf))
        assertFalse(CertificateTrust.hostnameMatches("wild.example.test", leaf))
        assertFalse(CertificateTrust.hostnameMatches("a.b.wild.example.test", leaf))
        assertFalse(CertificateTrust.hostnameMatches("vnc.example.test.evil", leaf))
        assertFalse(CertificateTrust.hostnameMatches("", leaf))
        assertTrue(CertificateTrust.hostnameMatches("VNC.EXAMPLE.TEST", leaf))
    }
}
