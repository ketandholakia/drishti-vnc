package com.vittix.drishtivnc.session

import com.vittix.drishtivnc.core.VncErrorKind
import kotlinx.coroutines.CancellationException
import net.schmizz.sshj.SSHClient
import com.hierynomus.sshj.common.KeyDecryptionFailedException
import net.schmizz.sshj.common.SSHException
import net.schmizz.sshj.common.SecurityUtils
import net.schmizz.sshj.connection.ConnectionException
import net.schmizz.sshj.connection.channel.OpenFailException
import net.schmizz.sshj.connection.channel.direct.LocalPortForwarder
import net.schmizz.sshj.connection.channel.direct.Parameters
import net.schmizz.sshj.transport.TransportException
import net.schmizz.sshj.transport.verification.HostKeyVerifier
import net.schmizz.sshj.userauth.UserAuthException
import net.schmizz.sshj.userauth.keyprovider.KeyProvider
import net.schmizz.sshj.userauth.password.PasswordFinder
import net.schmizz.sshj.userauth.password.Resource
import org.bouncycastle.jce.provider.BouncyCastleProvider
import java.io.Closeable
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.security.MessageDigest
import java.security.PublicKey
import java.security.Security
import java.util.Base64
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

class SshTunnelException(
    val kind: VncErrorKind,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

/** SSH connected, but the private key needs a (different) passphrase. */
class SshKeyLockedException(message: String = "Enter the passphrase for the SSH private key.") : Exception(message)

data class SshTunnelRequest(
    val sshHost: String,
    val sshPort: Int,
    val sshUsername: String,
    val password: String?,
    val keyText: String?,
    val passphrase: String?,
    val vncHost: String,
    val vncPort: Int,
    val storedHostKeyFingerprint: String?,
)

class SshTunnel internal constructor(
    private val ssh: SSHClient,
    private val forwarder: LocalPortForwarder,
    private val serverSocket: ServerSocket,
    private val thread: Thread,
    val localPort: Int,
    val hostKeyFingerprint: String?,
) : Closeable {
    private val closed = AtomicBoolean(false)
    @Volatile
    var forwarderError: Throwable? = null
        internal set

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        try {
            forwarder.close()
        } catch (_: Throwable) {
        }
        try {
            serverSocket.close()
        } catch (_: Throwable) {
        }
        try {
            ssh.disconnect()
        } catch (_: Throwable) {
        }
        thread.interrupt()
    }
}

/**
 * Opens an sshj connection/authentication and a loopback-only local port
 * forwarder to the VNC server as seen from the SSH host. No native libssh2 is
 * involved. All exceptions map to distinct VNC/tunnel error kinds and never
 * include password or key material in messages.
 */
object SshTunnelManager {
    private val providerReady = AtomicBoolean(false)

    fun open(request: SshTunnelRequest): SshTunnel {
        ensureBouncyCastle()
        val client = SSHClient()
        client.connectTimeout = 10_000
        client.timeout = 30_000

        val hostKeyChanged = AtomicReference<Pair<String, String>?>(null)
        val seenFingerprint = AtomicReference<String?>(null)
        val verifier = object : HostKeyVerifier {
            override fun verify(hostname: String, port: Int, key: PublicKey): Boolean {
                val fingerprint = hostKeyFingerprint(key)
                val expected = request.storedHostKeyFingerprint?.trim()?.takeIf { it.isNotEmpty() }
                if (expected != null) {
                    if (!expected.equals(fingerprint, ignoreCase = true)) {
                        hostKeyChanged.set(expected to fingerprint)
                        return false
                    }
                    seenFingerprint.set(expected)
                    return true
                }
                seenFingerprint.set(fingerprint)
                return true
            }

            override fun findExistingAlgorithms(hostname: String, port: Int): List<String> = emptyList()
        }
        client.addHostKeyVerifier(verifier)

        var forwarder: LocalPortForwarder? = null
        var serverSocket: ServerSocket? = null
        try {
            val keyProvider = if (request.keyText != null) {
                loadKeyProvider(client, request.keyText, request.passphrase)
            } else {
                null
            }

            try {
                client.connect(request.sshHost, request.sshPort)
            } catch (e: Throwable) {
                hostKeyChanged.get()?.let { (old, new) ->
                    throw SshTunnelException(
                        VncErrorKind.SSH_HOST_KEY_CHANGED,
                        "The SSH host key changed. The tunnel was blocked to protect against a man-in-the-middle attack. " +
                            "Known fingerprint: $old. Presented fingerprint: $new. If you trust the new server, " +
                            "forget the saved SSH host key in the profile editor and try again.",
                        e,
                    )
                }
                throw SshTunnelException(
                    VncErrorKind.SSH_CONNECTION_FAILED,
                    "Could not connect to the SSH server ${request.sshHost}:${request.sshPort}: ${safeMessage(e)}",
                    e,
                )
            }

            try {
                if (keyProvider != null) {
                    client.authPublickey(request.sshUsername, keyProvider)
                } else {
                    client.authPassword(request.sshUsername, (request.password ?: "").toCharArray())
                }
            } catch (e: UserAuthException) {
                throw SshTunnelException(
                    VncErrorKind.SSH_AUTH_FAILED,
                    "SSH authentication failed for user ${request.sshUsername} on ${request.sshHost}:${request.sshPort}.",
                    e,
                )
            } catch (e: TransportException) {
                hostKeyChanged.get()?.let { (old, new) ->
                    throw SshTunnelException(
                        VncErrorKind.SSH_HOST_KEY_CHANGED,
                        "The SSH host key changed. The tunnel was blocked to protect against a man-in-the-middle attack. " +
                            "Known fingerprint: $old. Presented fingerprint: $new. If you trust the new server, " +
                            "forget the saved SSH host key in the profile editor and try again.",
                        e,
                    )
                }
                throw SshTunnelException(
                    VncErrorKind.SSH_CONNECTION_FAILED,
                    "The SSH connection failed: ${safeMessage(e)}",
                    e,
                )
            } catch (e: IOException) {
                throw SshTunnelException(
                    VncErrorKind.SSH_KEY_FAILED,
                    "The SSH private key could not be used. ${safeMessage(e)}",
                    e,
                )
            }

            // Probe the forwarding target before handing the local port to the
            // VNC client so "forward refused" is reported as an SSH tunnel
            // error rather than as a VNC protocol error.
            try {
                val direct = client.newDirectConnection(request.vncHost, request.vncPort)
                direct.close()
            } catch (e: OpenFailException) {
                throw SshTunnelException(
                    VncErrorKind.SSH_FORWARD_REFUSED,
                    "The SSH server refused to forward to ${request.vncHost}:${request.vncPort} (${e.reason}).",
                    e,
                )
            } catch (e: ConnectionException) {
                throw SshTunnelException(
                    VncErrorKind.SSH_FORWARD_REFUSED,
                    "The SSH server could not forward to ${request.vncHost}:${request.vncPort}: ${safeMessage(e)}",
                    e,
                )
            } catch (e: IOException) {
                throw SshTunnelException(
                    VncErrorKind.SSH_FORWARD_REFUSED,
                    "The SSH server could not forward to ${request.vncHost}:${request.vncPort}: ${safeMessage(e)}",
                    e,
                )
            }

            val socket = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
            serverSocket = socket
            val localPort = socket.localPort
            val parameters = Parameters("127.0.0.1", localPort, request.vncHost, request.vncPort)
            val localForwarder = client.newLocalPortForwarder(parameters, socket)
            forwarder = localForwarder
            val holder = AtomicReference<SshTunnel?>()
            val thread = Thread({
                try {
                    localForwarder.listen()
                } catch (t: Throwable) {
                    holder.get()?.forwarderError = t
                }
            }, "dvnc-ssh-fwd").apply { isDaemon = true }
            val tunnel = SshTunnel(
                ssh = client,
                forwarder = localForwarder,
                serverSocket = socket,
                thread = thread,
                localPort = localPort,
                hostKeyFingerprint = seenFingerprint.get(),
            )
            holder.set(tunnel)
            thread.start()
            return tunnel
        } catch (e: SshKeyLockedException) {
            closeQuietly(forwarder, serverSocket, client)
            throw e
        } catch (e: SshTunnelException) {
            closeQuietly(forwarder, serverSocket, client)
            throw e
        } catch (e: Throwable) {
            closeQuietly(forwarder, serverSocket, client)
            if (e is CancellationException) throw e
            hostKeyChanged.get()?.let { (old, new) ->
                throw SshTunnelException(
                    VncErrorKind.SSH_HOST_KEY_CHANGED,
                    "The SSH host key changed. The tunnel was blocked. Known fingerprint: $old. " +
                        "Presented fingerprint: $new. Forget the saved SSH host key in the profile editor if you trust the new server.",
                    e,
                )
            }
            throw SshTunnelException(
                VncErrorKind.SSH_CONNECTION_FAILED,
                "Could not open the SSH tunnel: ${safeMessage(e)}",
                e,
            )
        }
    }

    private fun loadKeyProvider(client: SSHClient, keyText: String, passphrase: String?): KeyProvider {
        val finder = passphrase?.let { value ->
            object : PasswordFinder {
                override fun reqPassword(resource: Resource<*>?): CharArray = value.toCharArray()
                override fun shouldRetry(resource: Resource<*>?): Boolean = false
            }
        }
        val provider = try {
            client.loadKeys(keyText, null, finder)
        } catch (e: Throwable) {
            throw classifyKeyFailure(e, passphrase != null)
        }
        try {
            // Force parsing/decryption now so a wrong passphrase is reported
            // before any network activity.
            provider.getPublic()
            provider.getPrivate()
        } catch (e: Throwable) {
            throw classifyKeyFailure(e, passphrase != null)
        }
        return provider
    }

    private fun classifyKeyFailure(e: Throwable, hadPassphrase: Boolean): Throwable {
        if (isKeyDecryptionFailure(e)) {
            return SshKeyLockedException()
        }
        if (hadPassphrase) {
            // Some key providers report a wrong passphrase as a generic
            // IOException/AEADBadTagException.
            return SshKeyLockedException("The SSH private key could not be unlocked. Check the passphrase.")
        }
        return SshTunnelException(
            VncErrorKind.SSH_KEY_FAILED,
            "Could not read the SSH private key (only OpenSSH, PKCS#8 and PuTTY formats are supported): ${safeMessage(e)}",
            e,
        )
    }

    private fun isKeyDecryptionFailure(e: Throwable): Boolean {
        var current: Throwable? = e
        var depth = 0
        while (current != null && depth++ < 10) {
            if (current is KeyDecryptionFailedException) return true
            val message = current.message?.lowercase().orEmpty()
            if (message.contains("decryption") || message.contains("passphrase") ||
                message.contains("decrypt") || message.contains("bad tag") ||
                message.contains("mac check") || message.contains("encrypted") ||
                message.contains("invalid cipher") || message.contains("cipher"))
                return true
            current = current.cause
        }
        return false
    }

    fun hostKeyFingerprint(key: PublicKey): String {
        val encoded = try {
            net.schmizz.sshj.common.Buffer.PlainBuffer().putPublicKey(key).getCompactData()
        } catch (_: Throwable) {
            key.encoded
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(encoded)
        return "SHA256:" + Base64.getEncoder().withoutPadding().encodeToString(digest)
    }

    private fun ensureBouncyCastle() {
        if (!providerReady.compareAndSet(false, true)) return
        try {
            val provider = BouncyCastleProvider()
            val existing = Security.getProvider("BC")
            if (existing == null || existing.javaClass.name != provider.javaClass.name) {
                Security.removeProvider("BC")
                Security.insertProviderAt(provider, 1)
            }
            SecurityUtils.setSecurityProvider("BC")
            SecurityUtils.setRegisterBouncyCastle(true)
        } catch (_: Throwable) {
        }
    }

    private fun safeMessage(e: Throwable): String {
        return (e.message ?: e.javaClass.simpleName).replace('\n', ' ').take(240)
    }

    private fun closeQuietly(forwarder: LocalPortForwarder?, socket: ServerSocket?, client: SSHClient) {
        try {
            forwarder?.close()
        } catch (_: Throwable) {
        }
        try {
            socket?.close()
        } catch (_: Throwable) {
        }
        try {
            client.disconnect()
        } catch (_: Throwable) {
        }
    }
}
