package com.vittix.drishtivnc.session

import com.vittix.drishtivnc.core.ServerCertificate

/** UI prompts that block connection setup until the user answers. */
sealed interface SessionPrompt {
    data class Certificate(
        val certificate: ServerCertificate,
        val changed: Boolean,
        val oldFingerprint: String?,
    ) : SessionPrompt

    data class SshPassword(
        val notice: String?,
        val defaultSave: Boolean,
    ) : SessionPrompt

    data class SshPassphrase(
        val notice: String?,
        val defaultSave: Boolean,
    ) : SessionPrompt

    object UnlockSecrets : SessionPrompt

    /**
     * Encryption was preferred but the server negotiated an unencrypted
     * transport. Shown before credentials or session data are sent.
     */
    data class UnencryptedTransport(
        val host: String,
        val port: Int,
    ) : SessionPrompt

    companion object {
        const val UNENCRYPTED_TRANSPORT_TITLE = "Unencrypted connection"
        const val UNENCRYPTED_TRANSPORT_MESSAGE =
            "The server did not offer an encrypted VNC connection. " +
                "If you continue, your VNC password, screen contents and clipboard data " +
                "can be read or changed by anyone on the network path. " +
                "Cancel is the safe choice."
    }
}

/**
 * Secret-bearing answer for an SSH prompt, backed by a mutable buffer that can
 * be zeroed after use.
 *
 * Ownership model:
 * - The instance owns its mutable buffer from construction until [clear] or
 *   [takeChars].
 * - [takeChars] transfers ownership of the internal buffer to the caller; the
 *   caller must zero the returned array when done. The instance is left cleared.
 * - [clear] is idempotent and safe to call on every reject path.
 * - The [String]-backed constructor copies immediately. The original String
 *   cannot be erased (JVM Strings are immutable), so callers must not retain it.
 */
class SshSecretInput(chars: CharArray, val save: Boolean) {
    private var secret: CharArray? = chars.copyOf()

    /** Copies [value] into an owned mutable buffer. */
    constructor(value: String, save: Boolean) : this(value.toCharArray(), save)

    /** True once no plaintext remains in this instance. */
    val isCleared: Boolean
        get() = synchronized(this) { secret == null }

    /**
     * Plaintext snapshot for call sites that require a String (persistence,
     * sshj). Every call copies; consume per call and never retain the result.
     */
    val value: String
        get() = String(charsCopy())

    /** Independent copy of the remaining plaintext; never hands out the owned buffer. */
    fun charsCopy(): CharArray = synchronized(this) { secret?.copyOf() ?: CharArray(0) }

    /** Transfers ownership of the internal buffer to the caller and clears this instance. */
    fun takeChars(): CharArray = synchronized(this) {
        val taken = secret
        secret = null
        taken ?: CharArray(0)
    }

    /** Zeroes and releases the owned buffer. Idempotent. */
    fun clear() {
        synchronized(this) {
            secret?.fill('\u0000')
            secret = null
        }
    }

    // Redacted representation: a generated toString would print the secret.
    override fun toString(): String =
        "SshSecretInput(save=$save, chars=${synchronized(this) { secret?.size ?: -1 }})"

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SshSecretInput || other.save != save) return false
        val a = charsCopy()
        val b = other.charsCopy()
        val equal = a.contentEquals(b)
        a.fill('\u0000')
        b.fill('\u0000')
        return equal
    }

    override fun hashCode(): Int {
        val a = charsCopy()
        val hash = 31 * save.hashCode() + a.contentHashCode()
        a.fill('\u0000')
        return hash
    }
}

/**
 * Best-effort zeroing of a secret-bearing answer that was rejected, stale or
 * never delivered. Safe to call on any answer value.
 */
internal fun Any?.clearIfSecret() {
    when (this) {
        is SshSecretInput -> clear()
        is CharArray -> fill('\u0000')
    }
}
