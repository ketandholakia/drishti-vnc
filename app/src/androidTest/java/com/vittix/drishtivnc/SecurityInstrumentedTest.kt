package com.vittix.drishtivnc

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.vittix.drishtivnc.core.SecurityPolicy
import com.vittix.drishtivnc.core.VncErrorKind
import com.vittix.drishtivnc.core.VncSecurityState
import com.vittix.drishtivnc.data.ConnectionProfile
import com.vittix.drishtivnc.data.DrishtiDatabase
import com.vittix.drishtivnc.session.SessionPrompt
import com.vittix.drishtivnc.session.SessionViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Real TLS/VeNCrypt tests against TigerVNC X509Vnc (cert A and cert B) and
 * TLSVnc servers started by scripts/start-vnc-servers.sh.
 */
@RunWith(AndroidJUnit4::class)
class SecurityInstrumentedTest {

    @get:Rule
    val localNetworkAccess: GrantPermissionRule = localNetworkPermissionRule()

    private val args get() = InstrumentationRegistry.getArguments()
    private val host: String? get() = args.getString("vncHost")
    private val portX509: Int get() = args.getString("vncPort")?.toIntOrNull() ?: 5975
    private val portChanged: Int get() = args.getString("vncChangedCertPort")?.toIntOrNull() ?: 5977
    private val portTls: Int get() = args.getString("vncTlsVncPort")?.toIntOrNull() ?: 5976
    private val portPlain: Int get() = args.getString("vncPlainPort")?.toIntOrNull() ?: 5971
    private val password: String get() = args.getString("vncPassword").orEmpty()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val viewModels = mutableListOf<SessionViewModel>()

    @After
    fun cleanup() {
        viewModels.forEach { vm ->
            try {
                vm.disconnect()
            } catch (_: Throwable) {
            }
        }
        Thread.sleep(400)
    }

    private fun newVm(): SessionViewModel =
        SessionViewModel(DrishtiDatabase.repository(context)).also { viewModels += it }

    @Test
    fun x509FirstUseTrustStoredFingerprintAndTlsVnc() {
        requireArgs()
        val repo = DrishtiDatabase.repository(context)
        val id = repoSave(repo, "x509-${System.nanoTime() % 100000}", portX509, SecurityPolicy.PREFER_ENCRYPTED)
        val profile = profileById(repo, id)
        val vm = newVm()
        var certPrompt: SessionPrompt.Certificate? = null
        val first = driveSession(vm, profile, password, onCertificate = {
            certPrompt = it
            true
        })
        assertTrue("first X509 connect failed: ${first.error}", first.running)
        assertNotNull("expected first-use certificate prompt", certPrompt)
        val prompt = certPrompt!!
        assertFalse(prompt.changed)
        assertTrue(prompt.certificate.subject.isNotBlank())
        assertTrue(prompt.certificate.issuer.isNotBlank())
        assertTrue(prompt.certificate.notAfter > prompt.certificate.notBefore)
        assertTrue(prompt.certificate.sha256Fingerprint.contains(":"))
        assertTrue(waitUntil(2_000) { vm.securityState.value == VncSecurityState.ENCRYPTED_VERIFIED })
        assertEquals(VncSecurityState.ENCRYPTED_VERIFIED, vm.securityState.value)
        assertFalse(vm.ardSession.value)
        val pinned = profileById(repo, id)
        assertEquals(prompt.certificate.sha256Fingerprint, pinned.certFingerprint)
        vm.disconnect()
        waitUntil(5_000) { vm.activeSession.value == null }

        // Stored fingerprint connects without any prompt.
        val secondVm = newVm()
        var promptedAgain = false
        val second = driveSession(secondVm, pinned, password, onCertificate = {
            promptedAgain = true
            true
        })
        assertTrue("stored-pin connect failed: ${second.error}", second.running)
        assertFalse("stored fingerprint must not prompt", promptedAgain)
        assertTrue(waitUntil(2_000) { secondVm.securityState.value == VncSecurityState.ENCRYPTED_VERIFIED })
        assertEquals(VncSecurityState.ENCRYPTED_VERIFIED, secondVm.securityState.value)
        secondVm.disconnect()
        waitUntil(5_000) { secondVm.activeSession.value == null }

        // Anonymous TLS (VeNCrypt TLSVnc) is encrypted but not verified.
        val tlsId = repoSave(repo, "tlsvnc-${System.nanoTime() % 100000}", portTls, SecurityPolicy.ENCRYPTED_ONLY)
        val tlsVm = newVm()
        var tlsCertPrompt = false
        val tls = driveSession(tlsVm, profileById(repo, tlsId), password, onCertificate = {
            tlsCertPrompt = true
            true
        })
        assertTrue("TLSVnc connect failed: ${tls.error}", tls.running)
        assertFalse("TLSVnc must not invoke certificate verification", tlsCertPrompt)
        assertTrue(waitUntil(2_000) { tlsVm.securityState.value == VncSecurityState.ENCRYPTED_NOT_VERIFIED })
        assertEquals(VncSecurityState.ENCRYPTED_NOT_VERIFIED, tlsVm.securityState.value)
        tlsVm.disconnect()
    }

    @Test
    fun changedFingerprintBlocksAndExplicitTrustNewUpdatesPin() {
        requireArgs()
        val repo = DrishtiDatabase.repository(context)
        val id = repoSave(repo, "certswap-${System.nanoTime() % 100000}", portX509, SecurityPolicy.ENCRYPTED_ONLY)
        val firstVm = newVm()
        var fpA: String? = null
        val first = driveSession(firstVm, profileById(repo, id), password, onCertificate = {
            fpA = it.certificate.sha256Fingerprint
            true
        })
        assertTrue("initial cert A connect failed: ${first.error}", first.running)
        val oldFingerprint = profileById(repo, id).certFingerprint
        assertEquals(fpA, oldFingerprint)
        firstVm.disconnect()
        waitUntil(5_000) { firstVm.activeSession.value == null }

        val changedProfile = profileById(repo, id).copy(port = portChanged)
        val blockedVm = newVm()
        var changedPrompt: SessionPrompt.Certificate? = null
        val blocked = driveSession(blockedVm, changedProfile, password, onCertificate = {
            changedPrompt = it
            false
        })
        assertFalse("certificate change must block", blocked.running)
        assertEquals(VncErrorKind.CERTIFICATE_CHANGED, blocked.errorKind)
        val cp = changedPrompt
        assertNotNull("expected changed-cert prompt", cp)
        assertTrue(cp!!.changed)
        assertEquals(oldFingerprint, cp.oldFingerprint)
        assertNotEquals(oldFingerprint, cp.certificate.sha256Fingerprint)
        assertTrue("warning should explain the block", blocked.error.orEmpty().contains("blocked", ignoreCase = true))
        assertTrue("warning should show old fingerprint", blocked.error.orEmpty().contains(oldFingerprint.orEmpty()))
        assertTrue("warning should show new fingerprint", blocked.error.orEmpty().contains(cp.certificate.sha256Fingerprint))
        assertEquals("pin must stay unchanged after rejecting", oldFingerprint, profileById(repo, id).certFingerprint)
        blockedVm.disconnect()
        waitUntil(5_000) { blockedVm.activeSession.value == null }

        // Explicit trust-new updates the stored fingerprint.
        val newFingerprint = cp.certificate.sha256Fingerprint
        val trustedVm = newVm()
        val trusted = driveSession(trustedVm, profileById(repo, id).copy(port = portChanged), password, onCertificate = {
            assertTrue(it.changed)
            true
        })
        assertTrue("trusting new certificate failed: ${trusted.error}", trusted.running)
        assertEquals(newFingerprint, profileById(repo, id).certFingerprint)
        assertTrue(waitUntil(2_000) { trustedVm.securityState.value == VncSecurityState.ENCRYPTED_VERIFIED })
        assertEquals(VncSecurityState.ENCRYPTED_VERIFIED, trustedVm.securityState.value)
        trustedVm.disconnect()
    }

    @Test
    fun encryptedOnlyRejectsPlainServerWithActionableHint() {
        requireArgs()
        val repo = DrishtiDatabase.repository(context)
        val id = repoSave(repo, "encrypted-only-${System.nanoTime() % 100000}", portPlain, SecurityPolicy.ENCRYPTED_ONLY)
        val vm = newVm()
        val outcome = driveSession(vm, profileById(repo, id), password)
        assertFalse("encrypted-only must reject a plain server", outcome.running)
        assertTrue(
            "expected ENCRYPTION_REQUIRED, got ${outcome.errorKind}: ${outcome.error}",
            outcome.errorKind == VncErrorKind.ENCRYPTION_REQUIRED ||
                outcome.errorKind == VncErrorKind.PROTOCOL,
        )
        val message = outcome.error.orEmpty()
        assertTrue(message.contains("Prefer on", ignoreCase = true))
        assertTrue(message.contains("legacy", ignoreCase = true) || message.contains("RealVNC", ignoreCase = true))
    }

    private fun repoSave(
        repo: com.vittix.drishtivnc.data.ProfileRepository,
        name: String,
        port: Int,
        policy: SecurityPolicy,
    ): Long = kotlinx.coroutines.runBlocking {
        repo.save(
            ConnectionProfile(
                name = name,
                host = requireNotNull(host),
                port = port,
                security = policy.key,
            ),
        )
    }

    private fun requireArgs() {
        assumeTrue("Pass -e vncHost <host> -e vncPassword <pw>", host != null && password.isNotEmpty())
    }
}


