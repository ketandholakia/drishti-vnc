package com.vittix.drishtivnc.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.vittix.drishtivnc.core.SecurityPolicy

/**
 * View quality presets mapped to LibVNCClient's Tight JPEG quality (0..9) and
 * zlib compression level (0..9). Lower is faster and smaller on the wire from
 * the server's point of view; higher is sharper / better compressed.
 */
enum class QualityPreset(
    val key: String,
    val label: String,
    val jpegQuality: Int,
    val compressLevel: Int,
) {
    FAST("fast", "Fast", 3, 1),
    BALANCED("balanced", "Balanced", 6, 5),
    BEST("best", "Best", 9, 9);

    companion object {
        fun fromKey(key: String?): QualityPreset =
            entries.firstOrNull { it.key == key } ?: BALANCED
    }
}

enum class SshAuthMode(val key: String, val label: String) {
    PASSWORD("password", "SSH password"),
    KEY("key", "Private key");

    companion object {
        fun fromKey(key: String?): SshAuthMode =
            entries.firstOrNull { it.key == key } ?: PASSWORD
    }
}

/**
 * Room stores only references to saved secrets (the deterministic keys passed
 * to SecretsRepository); secret values live encrypted in DataStore via Tink.
 */
@Entity(tableName = "profiles")
data class ConnectionProfile(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String = "",
    val host: String = "",
    val port: Int = DEFAULT_PORT,
    val username: String = "",
    val quality: String = QualityPreset.BALANCED.key,
    val lastUsedAt: Long = 0L,
    val thumbnailPath: String? = null,
    // Phase 3: transport security, saved-secret references and per-profile pinning.
    val security: String = SecurityPolicy.PREFER_ENCRYPTED.key,
    val clipboardEnabled: Boolean = false,
    val clipboardPolicy: String = ClipboardPolicy.DISABLED.key,
    val saveVncPassword: Boolean = false,
    val vncPasswordRef: String? = null,
    val certFingerprint: String? = null,
    val requireBiometric: Boolean = false,
    // Phase 3: SSH tunnel settings.
    val sshEnabled: Boolean = false,
    val sshHost: String = "",
    val sshPort: Int = DEFAULT_SSH_PORT,
    val sshUsername: String = "",
    val sshAuth: String = SshAuthMode.PASSWORD.key,
    val sshSavePassword: Boolean = false,
    val sshPasswordRef: String? = null,
    val sshKeyRef: String? = null,
    val sshKeyName: String? = null,
    val sshSavePassphrase: Boolean = false,
    val sshKeyPassphraseRef: String? = null,
    val sshHostKeyFingerprint: String? = null,
) {
    val qualityPreset: QualityPreset get() = QualityPreset.fromKey(quality)
    val securityPolicy: SecurityPolicy get() = SecurityPolicy.fromKey(security)
    val sshAuthMode: SshAuthMode get() = SshAuthMode.fromKey(sshAuth)
    /**
     * Effective clipboard direction. Profiles saved before the four-mode policy
     * existed only carried [clipboardEnabled], so a legacy true value without a
     * stored policy still means two-way sharing.
     */
    val clipboardMode: ClipboardPolicy
        get() = if (clipboardPolicy == ClipboardPolicy.DISABLED.key && clipboardEnabled) {
            ClipboardPolicy.BIDIRECTIONAL
        } else {
            ClipboardPolicy.fromKey(clipboardPolicy)
        }

    /** Every secret reference Room points at for this profile. */
    fun secretRefs(): List<String> = listOfNotNull(
        vncPasswordRef,
        sshPasswordRef,
        sshKeyRef,
        sshKeyPassphraseRef,
    )

    companion object {
        const val DEFAULT_PORT = 5900
        const val DEFAULT_SSH_PORT = 22
    }
}
