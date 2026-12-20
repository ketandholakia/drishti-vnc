package com.vittix.drishtivnc.session

import com.vittix.drishtivnc.core.VncErrorKind
import com.hierynomus.sshj.common.KeyDecryptionFailedException

const val MAX_SSH_PASSPHRASE_ATTEMPTS = 3

sealed interface SshKeyAuthResult<out T> {
    data class Connected<T>(val value: T) : SshKeyAuthResult<T>
    data class Locked(val notice: String? = null) : SshKeyAuthResult<Nothing>
    data class Failed(val kind: VncErrorKind, val message: String) : SshKeyAuthResult<Nothing>
}

sealed interface SshPassphraseAnswer {
    data class Submitted(val passphrase: String, val save: Boolean) : SshPassphraseAnswer
    data object Cancelled : SshPassphraseAnswer
}

sealed interface SshKeyAuthOutcome<out T> {
    data class Connected<T>(val value: T) : SshKeyAuthOutcome<T>
    data object Cancelled : SshKeyAuthOutcome<Nothing>
    data class Exhausted(val attempts: Int) : SshKeyAuthOutcome<Nothing>
    data class Failed(val kind: VncErrorKind, val message: String) : SshKeyAuthOutcome<Nothing>
}

object SshKeyAuthMessages {
    const val CANCELLED = "SSH key passphrase entry was cancelled"
    const val NO_KEY = "No SSH private key is stored for this profile."

    fun exhausted(attempts: Int): String =
        "The SSH key passphrase was rejected $attempts times. Check the passphrase or import an unencrypted key."

    fun invalid(detail: String): String =
        "The SSH private key is invalid or damaged: $detail"

    fun unsupported(detail: String): String =
        "The SSH private key uses an unsupported format or algorithm (only OpenSSH, PKCS#8 and PuTTY keys are supported): $detail"

    fun locked(): String =
        "The SSH private key could not be unlocked. Check the passphrase."
}

sealed interface SshKeyLoadResult {
    data class Locked(val message: String?) : SshKeyLoadResult
    data class Unsupported(val message: String) : SshKeyLoadResult
    data class Invalid(val message: String) : SshKeyLoadResult
}

internal object SshKeyClassifier {
    fun classify(e: Throwable, hadPassphrase: Boolean): SshKeyLoadResult {
        if (isKeyDecryptionFailure(e)) return SshKeyLoadResult.Locked(null)
        val said = safeMessage(e)
        if (isUnsupported(e)) return SshKeyLoadResult.Unsupported(SshKeyAuthMessages.unsupported(said))
        if (isInvalid(e)) return SshKeyLoadResult.Invalid(SshKeyAuthMessages.invalid(said))
        if (hadPassphrase) {
            // Some key providers report a wrong passphrase as a generic
            // IOException/AEADBadTagException.
            return SshKeyLoadResult.Locked(SshKeyAuthMessages.locked())
        }
        return SshKeyLoadResult.Invalid(SshKeyAuthMessages.invalid(said))
    }

    fun isKeyDecryptionFailure(e: Throwable): Boolean {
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

    private fun isUnsupported(e: Throwable): Boolean {
        var current: Throwable? = e
        var depth = 0
        while (current != null && depth++ < 10) {
            val message = current.message?.lowercase().orEmpty()
            if (message.contains("unsupported") || message.contains("not supported") ||
                message.contains("unknown key type") || message.contains("unknown key format") ||
                message.contains("unrecognized key") || message.contains("unrecognised key") ||
                message.contains("unknown algorithm") || message.contains("cannot decode key type"))
                return true
            current = current.cause
        }
        return false
    }

    private fun isInvalid(e: Throwable): Boolean {
        var current: Throwable? = e
        var depth = 0
        while (current != null && depth++ < 10) {
            val message = current.message?.lowercase().orEmpty()
            if (message.contains("invalid key") || message.contains("malformed") ||
                message.contains("corrupt") || message.contains("not a private key") ||
                message.contains("cannot parse") || message.contains("failed to parse"))
                return true
            current = current.cause
        }
        return false
    }

    private fun safeMessage(e: Throwable): String =
        (e.message ?: e.javaClass.simpleName).replace('\n', ' ').take(240)
}

/**
 * Runs one SSH key authentication sequence.
 *
 * At most [maxPassphraseAttempts] user-submitted passphrases are accepted. The optional initial
 * passphrase (for example a saved one) is tried without consuming a submitted attempt. A new
 * instance is created for each genuinely new authentication sequence, so internal retries and
 * recomposition cannot reset the counter.
 */
class SshKeyAuthFlow<T>(
    private val maxPassphraseAttempts: Int = MAX_SSH_PASSPHRASE_ATTEMPTS,
    private val open: (passphrase: String?) -> SshKeyAuthResult<T>,
    private val prompt: (notice: String?) -> SshPassphraseAnswer,
) {
    private var submittedAttempts = 0

    init {
        require(maxPassphraseAttempts > 0) { "maxPassphraseAttempts must be positive" }
    }

    @Synchronized
    fun run(initialPassphrase: String?): SshKeyAuthOutcome<T> {
        var passphrase = initialPassphrase
        var notice: String? = null
        while (true) {
            when (val result = open(passphrase)) {
                is SshKeyAuthResult.Connected -> return SshKeyAuthOutcome.Connected(result.value)
                is SshKeyAuthResult.Failed -> return SshKeyAuthOutcome.Failed(result.kind, result.message)
                is SshKeyAuthResult.Locked -> {
                    if (submittedAttempts >= maxPassphraseAttempts) {
                        return SshKeyAuthOutcome.Exhausted(maxPassphraseAttempts)
                    }
                    when (val answer = prompt(notice ?: result.notice)) {
                        SshPassphraseAnswer.Cancelled -> return SshKeyAuthOutcome.Cancelled
                        is SshPassphraseAnswer.Submitted -> {
                            submittedAttempts += 1
                            passphrase = answer.passphrase
                            notice = null
                        }
                    }
                }
            }
        }
    }
}
