package com.vittix.drishtivnc.core

import java.io.ByteArrayInputStream
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import javax.naming.ldap.LdapName
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import kotlin.math.abs

/** Per-profile encryption preference. nativeValue matches the C constants in vnc_jni.c. */
enum class SecurityPolicy(
    val key: String,
    val label: String,
    val nativeValue: Int,
) {
    ALLOW_UNENCRYPTED("allow", "Allow unencrypted", 0),
    PREFER_ENCRYPTED("prefer", "Prefer encrypted", 1),
    ENCRYPTED_ONLY("encrypted_only", "Encrypted only", 2);

    companion object {
        /** Display order used by the profile editor. */
        val ordered: List<SecurityPolicy> = listOf(ENCRYPTED_ONLY, PREFER_ENCRYPTED, ALLOW_UNENCRYPTED)

        fun fromKey(key: String?): SecurityPolicy =
            entries.firstOrNull { it.key == key } ?: PREFER_ENCRYPTED
    }
}

/** What the VNC transport actually negotiated on the wire. */
enum class VncSecurityState(val label: String) {
    NOT_ENCRYPTED("Not encrypted"),
    ENCRYPTED_NOT_VERIFIED("Encrypted, server not verified"),
    ENCRYPTED_VERIFIED("Encrypted and verified");

    companion object {
        fun fromOrdinal(ordinal: Int): VncSecurityState =
            entries.getOrElse(ordinal) { NOT_ENCRYPTED }
    }
}

/** Parsed server certificate details shown before first-use trust. */
class ServerCertificate(
    val certificates: List<X509Certificate>,
    val subject: String,
    val issuer: String,
    val notBefore: Long,
    val notAfter: Long,
    val sha256Fingerprint: String,
) {
    val leaf: X509Certificate get() = certificates.first()

    companion object {
        fun parse(leafDer: ByteArray, chainDer: Array<ByteArray>): ServerCertificate? {
            return try {
                val factory = CertificateFactory.getInstance("X.509")
                val ders = if (chainDer.isNotEmpty()) chainDer.toList() else listOf(leafDer)
                val certs = ders.map { der ->
                    factory.generateCertificate(ByteArrayInputStream(der)) as X509Certificate
                }
                val leaf = factory.generateCertificate(ByteArrayInputStream(leafDer)) as X509Certificate
                val all = if (certs.isEmpty() || !certs.first().encoded.contentEquals(leaf.encoded)) {
                    listOf(leaf) + certs
                } else {
                    certs
                }
                ServerCertificate(
                    certificates = all,
                    subject = leaf.subjectX500Principal.name,
                    issuer = leaf.issuerX500Principal.name,
                    notBefore = leaf.notBefore.time,
                    notAfter = leaf.notAfter.time,
                    sha256Fingerprint = fingerprint(leaf.encoded),
                )
            } catch (_: Throwable) {
                null
            }
        }

        fun fingerprint(der: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(der)
            return digest.joinToString(":") { "%02X".format(it) }
        }
    }
}

sealed interface CertificateEvaluation {
    data object VerifiedPinned : CertificateEvaluation
    data object VerifiedSystemCa : CertificateEvaluation
    data class FirstUse(val certificate: ServerCertificate) : CertificateEvaluation
    data class Changed(val oldFingerprint: String, val certificate: ServerCertificate) : CertificateEvaluation
}

sealed interface CertificateAnswer {
    data object Accept : CertificateAnswer
    data class Reject(val kind: VncErrorKind, val message: String) : CertificateAnswer
}

/**
 * Pinning and system-CA trust policy. Stored fingerprints always win; an
 * untrusted certificate without a stored pin can still connect silently when
 * Android's system trust store validates the chain and the hostname matches.
 */
class CertificateTrust(
    private val host: String,
    private val systemTrust: (List<X509Certificate>) -> Boolean = ::defaultSystemTrust,
) {
    fun evaluate(storedFingerprint: String?, certificate: ServerCertificate): CertificateEvaluation {
        val stored = storedFingerprint?.trim()?.takeIf { it.isNotEmpty() }
        if (stored != null) {
            return if (stored.equals(certificate.sha256Fingerprint, ignoreCase = true)) {
                CertificateEvaluation.VerifiedPinned
            } else {
                CertificateEvaluation.Changed(stored, certificate)
            }
        }
        return if (systemTrust(certificate.certificates) && hostnameMatches(host, certificate.leaf)) {
            CertificateEvaluation.VerifiedSystemCa
        } else {
            CertificateEvaluation.FirstUse(certificate)
        }
    }

    companion object {
        private fun defaultSystemTrust(chain: List<X509Certificate>): Boolean {
            if (chain.isEmpty()) return false
            return try {
                val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
                factory.init(null as java.security.KeyStore?)
                val managers = factory.trustManagers.filterIsInstance<X509TrustManager>()
                if (managers.isEmpty()) return false
                val authType = when (chain.first().publicKey.algorithm.uppercase()) {
                    "EC" -> "ECDSA"
                    "DSA" -> "DSA"
                    else -> "RSA"
                }
                managers.first().checkServerTrusted(chain.toTypedArray(), authType)
                true
            } catch (_: Throwable) {
                false
            }
        }

        fun hostnameMatches(host: String, certificate: X509Certificate): Boolean {
            val wanted = host.trim().trimEnd('.').lowercase()
            if (wanted.isEmpty()) return false
            val isIp = isIpLiteral(wanted)
            val sans = try {
                certificate.subjectAlternativeNames.orEmpty()
            } catch (_: Throwable) {
                emptyList()
            }
            val dnsNames = mutableListOf<String>()
            val ipNames = mutableListOf<String>()
            for (entry in sans) {
                if (entry.size < 2) continue
                val type = (entry[0] as? Number)?.toInt() ?: continue
                val value = entry[1]?.toString() ?: continue
                when (type) {
                    2 -> dnsNames += value.lowercase()
                    7 -> ipNames += value.lowercase()
                }
            }
            if (isIp) {
                if (ipNames.any { normalizeIp(it) == normalizeIp(wanted) }) return true
                if (ipNames.isEmpty() && dnsNames.isEmpty()) {
                    return commonName(certificate)?.lowercase() == wanted
                }
                return false
            }
            if (dnsNames.isNotEmpty()) return dnsNames.any { matchesDnsPattern(wanted, it) }
            if (ipNames.isNotEmpty()) return false
            // RFC 6125 fallback only when there are no subjectAltNames.
            return commonName(certificate)?.lowercase()?.let { matchesDnsPattern(wanted, it) } ?: false
        }

        private fun commonName(certificate: X509Certificate): String? {
            return try {
                LdapName(certificate.subjectX500Principal.name)
                    .rdns
                    .firstOrNull { it.type.equals("CN", ignoreCase = true) }
                    ?.value
                    ?.toString()
            } catch (_: Throwable) {
                null
            }
        }

        private fun matchesDnsPattern(host: String, pattern: String): Boolean {
            val normalized = pattern.trimEnd('.')
            if (normalized.isEmpty()) return false
            if (!normalized.startsWith("*.")) return host == normalized
            if (!normalized.contains('*') || normalized.indexOf('*') != 0) return false
            val suffix = normalized.substring(1) // ".example.com"
            if (!host.endsWith(suffix)) return false
            val label = host.substring(0, host.length - suffix.length)
            return label.isNotEmpty() && !label.contains('.')
        }

        private fun isIpLiteral(value: String): Boolean {
            if (value.contains(':')) return true
            val parts = value.split('.')
            return parts.size == 4 && parts.all { p ->
                p.isNotEmpty() && p.all(Char::isDigit) && (p.toIntOrNull() ?: -1) in 0..255
            }
        }

        private fun normalizeIp(value: String): String {
            return try {
                java.net.InetAddress.getByName(value).hostAddress?.lowercase() ?: value
            } catch (_: Throwable) {
                value
            }
        }
    }
}

/** Basic Latin-1 clipboard conversion for RFB ClientCutText. */
object ClipboardText {
    fun toLatin1(text: String): ByteArray {
        val out = ArrayList<Byte>(text.length)
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            if (cp <= 0xFF) out.add(cp.toByte()) else out.add('?'.code.toByte())
            i += Character.charCount(cp)
        }
        return out.toByteArray()
    }

    fun fromLatin1(bytes: ByteArray): String = String(bytes, Charsets.ISO_8859_1)
}
