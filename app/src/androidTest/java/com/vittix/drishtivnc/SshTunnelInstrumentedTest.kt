package com.vittix.drishtivnc

import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.vittix.drishtivnc.core.SecurityPolicy
import com.vittix.drishtivnc.core.VncErrorKind
import com.vittix.drishtivnc.core.VncSecurityState
import com.vittix.drishtivnc.data.ConnectionProfile
import com.vittix.drishtivnc.data.DrishtiDatabase
import com.vittix.drishtivnc.data.SecretResult
import com.vittix.drishtivnc.data.SecretsRepository
import com.vittix.drishtivnc.data.SshAuthMode
import com.vittix.drishtivnc.session.SessionPrompt
import com.vittix.drishtivnc.session.SessionViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Real SSH tunnel tests against the runner's OpenSSH server (ports 2222 and
 * 2223 with different host keys) and the localhost-only TigerVNC :71 server.
 */
@RunWith(AndroidJUnit4::class)
class SshTunnelInstrumentedTest {

    @get:Rule
    val localNetworkAccess: GrantPermissionRule = localNetworkPermissionRule()

    private val args get() = InstrumentationRegistry.getArguments()
    private val sshHost: String? get() = args.getString("sshHost")
    private val sshPort: Int get() = args.getString("sshPort")?.toIntOrNull() ?: 2222
    private val sshChangedPort: Int get() = args.getString("sshChangedPort")?.toIntOrNull() ?: 2223
    private val sshUserPassword: String get() = args.getString("sshUserPassword") ?: "dvncpw"
    private val sshUserKey: String get() = args.getString("sshUserKey") ?: "dvnckey"
    private val sshPassword: String get() = args.getString("sshPassword").orEmpty()
    private val sshKeyPassphrase: String get() = args.getString("sshKeyPassphrase").orEmpty()
    private val sshKeyPath: String get() = args.getString("sshKeyPath") ?: "/data/local/tmp/dvnc_ed25519"
    private val vncHost: String get() = args.getString("vncHostTunnel") ?: "127.0.0.1"
    private val vncPort: Int get() = args.getString("vncPort")?.toIntOrNull() ?: 5971
    private val vncPassword: String get() = args.getString("vncPassword").orEmpty()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val secrets by lazy { SecretsRepository.create(context) }
    private val repo by lazy { DrishtiDatabase.repository(context, secrets) }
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
        SessionViewModel(repo, secrets = secrets).also { viewModels += it }

    @Test
    fun passwordTunnelSavesTokensToFingerprintBlocksHostKeyChange() {
        requireArgs()
        val name = "ssh-pw-${System.nanoTime() % 100000}"
        val id = runBlocking {
            repo.save(
                ConnectionProfile(
                    name = name,
                    host = vncHost,
                    port = vncPort,
                    security = SecurityPolicy.PREFER_ENCRYPTED.key,
                    sshEnabled = true,
                    sshHost = requireNotNull(sshHost),
                    sshPort = sshPort,
                    sshUsername = sshUserPassword,
                    sshAuth = SshAuthMode.PASSWORD.key,
                    sshSavePassword = true,
                ),
            )
        }
        val vm = newVm()
        val first = driveSession(vm, profileById(repo, id), vncPassword, sshPassword = sshPassword, saveSsh = true)
        assertTrue("SSH password tunnel failed: ${first.error}", first.running)
        assertTrue(first.prompts.any { it is SessionPrompt.SshPassword })
        assertTrue(waitUntil(2_000) { vm.securityState.value == VncSecurityState.NOT_ENCRYPTED })
        assertEquals(VncSecurityState.NOT_ENCRYPTED, vm.securityState.value)
        val saved = profileById(repo, id)
        val hostKeyA = saved.sshHostKeyFingerprint
        assertNotNull("first-use SSH host key must be recorded", hostKeyA)
        assertTrue(hostKeyA!!.startsWith("SHA256:"))
        val passRef = saved.sshPasswordRef
        assertNotNull(passRef)
        assertEquals(SecretResult.Value(sshPassword), runBlocking { secrets.get(passRef!!) })
        vm.disconnect()
        waitUntil(5_000) { vm.activeSession.value == null }

        // Saved SSH password and pinned host key reconnect without SSH prompts.
        val secondVm = newVm()
        val second = driveSession(secondVm, profileById(repo, id), vncPassword)
        assertTrue("saved SSH reconnect failed: ${second.error}", second.running)
        assertFalse("saved SSH password must not prompt", second.prompts.any { it is SessionPrompt.SshPassword })
        secondVm.disconnect()
        waitUntil(5_000) { secondVm.activeSession.value == null }

        // Different sshd host key on port 2223 must block the tunnel.
        val changedVm = newVm()
        val changed = driveSession(changedVm, profileById(repo, id).copy(sshPort = sshChangedPort), vncPassword)
        assertFalse("changed SSH host key must block", changed.running)
        assertEquals(VncErrorKind.SSH_HOST_KEY_CHANGED, changed.errorKind)
        val message = changed.error.orEmpty()
        assertTrue(message.contains(hostKeyA))
        assertTrue(message.contains("changed", ignoreCase = true))
        assertTrue("VNC must never start after host key block", changed.prompts.none { it !is SessionPrompt.SshPassword })
        assertEquals(hostKeyA, profileById(repo, id).sshHostKeyFingerprint)
    }

    @Test
    fun ed25519KeyWithPassphraseIsStoredEncryptedAndOpensTunnel() {
        requireArgs()
        val keyText = readDeviceFile(sshKeyPath)
        assertTrue(
            "Could not read the encrypted test key from $sshKeyPath (got ${keyText.length} chars)",
            keyText.contains("PRIVATE KEY"),
        )
        val name = "ssh-key-${System.nanoTime() % 100000}"
        val id = runBlocking {
            repo.save(
                ConnectionProfile(
                    name = name,
                    host = vncHost,
                    port = vncPort,
                    security = SecurityPolicy.PREFER_ENCRYPTED.key,
                    sshEnabled = true,
                    sshHost = requireNotNull(sshHost),
                    sshPort = sshPort,
                    sshUsername = sshUserKey,
                    sshAuth = SshAuthMode.KEY.key,
                    sshSavePassphrase = true,
                ),
            )
        }
        val keyRef = SecretsRepository.sshKeyKey(id)
        assertTrue("key must be encrypted into DataStore", runBlocking { secrets.put(keyRef, keyText) })
        val withKey = profileById(repo, id).copy(sshKeyRef = keyRef, sshKeyName = "dvnc_ed25519")
        runBlocking { repo.save(withKey) }

        // The plaintext private key must not exist anywhere under app files.
        val plainMarker = "OPENSSH PRIVATE KEY"
        context.filesDir.walkTopDown().filter { it.isFile }.forEach { file ->
            val bytes = try {
                file.readBytes()
            } catch (_: Throwable) {
                ByteArray(0)
            }
            assertFalse(
                "plaintext key leaked into ${file.absolutePath}",
                String(bytes, Charsets.UTF_8).contains(plainMarker),
            )
        }

        val vm = newVm()
        val outcome = driveSession(
            viewModel = vm,
            profile = profileById(repo, id),
            vncPassword = vncPassword,
            sshPassphrase = sshKeyPassphrase,
            saveSsh = true,
        )
        assertTrue("SSH Ed25519 key tunnel failed: ${outcome.error}", outcome.running)
        assertTrue("passphrase prompt expected", outcome.prompts.any { it is SessionPrompt.SshPassphrase })
        val saved = profileById(repo, id)
        assertNotNull(saved.sshHostKeyFingerprint)
        val passRef = saved.sshKeyPassphraseRef
        assertNotNull("passphrase should be saved", passRef)
        assertEquals(SecretResult.Value(sshKeyPassphrase), runBlocking { secrets.get(passRef!!) })
        vm.disconnect()
    }

    @Test
    fun wrongSshPasswordAndRefusedForwardHaveDistinctErrors() {
        requireArgs()
        val namePrefix = "ssh-err-${System.nanoTime() % 100000}"
        val baseId = runBlocking {
            repo.save(
                ConnectionProfile(
                    name = "$namePrefix-auth",
                    host = vncHost,
                    port = vncPort,
                    security = SecurityPolicy.PREFER_ENCRYPTED.key,
                    sshEnabled = true,
                    sshHost = requireNotNull(sshHost),
                    sshPort = sshPort,
                    sshUsername = sshUserPassword,
                    sshAuth = SshAuthMode.PASSWORD.key,
                ),
            )
        }
        val authVm = newVm()
        val authFailed = driveSession(authVm, profileById(repo, baseId), vncPassword, sshPassword = "definitely-wrong")
        assertFalse("wrong SSH password must fail", authFailed.running)
        assertEquals(VncErrorKind.SSH_AUTH_FAILED, authFailed.errorKind)
        assertTrue("SSH auth error must be distinct from VNC auth", authFailed.prompts.none { it is SessionPrompt.Certificate })
        assertFalse("VNC must not start after SSH auth failure", authVm.securityState.value != null)

        // Forward to a closed port on the SSH host is refused.
        val forwardVm = newVm()
        val forward = driveSession(
            forwardVm,
            profileById(repo, baseId).copy(name = "$namePrefix-forward", port = 5999),
            vncPassword,
            sshPassword = sshPassword,
        )
        assertFalse("refused forward must fail", forward.running)
        // Need a fresh profile id for the copied name; validate allows save with id existing? use copy retains id.
        assertEquals(VncErrorKind.SSH_FORWARD_REFUSED, forward.errorKind)
        assertTrue(forward.error.orEmpty().contains("5999"))
    }

    private fun readDeviceFile(path: String): String {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        // UiAutomation.executeShellCommand tokenizes the command directly (no
        // shell), so do not quote the path.
        val pfd: ParcelFileDescriptor =
            instrumentation.uiAutomation.executeShellCommand("cat $path")
        return ParcelFileDescriptor.AutoCloseInputStream(pfd).bufferedReader().use { it.readText() }
    }

    private fun requireArgs() {
        assumeTrue(
            "Pass -e sshHost <host> -e sshPassword <pw> -e sshKeyPassphrase <pw>",
            sshHost != null && sshPassword.isNotEmpty() && sshKeyPassphrase.isNotEmpty(),
        )
    }
}


