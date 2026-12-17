package com.vittix.drishtivnc.data

import com.vittix.drishtivnc.core.SecurityPolicy
import kotlinx.coroutines.flow.Flow

/**
 * Profile CRUD, validation, search/recent ordering and last-used thumbnails.
 * Pure Kotlin so the JVM tests can drive it with an in-memory store.
 */
class ProfileRepository(
    private val store: ProfileStore,
    private val thumbnails: ThumbnailStore,
    private val secrets: SecretsRepository? = null,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    fun observeAll(): Flow<List<ConnectionProfile>> = store.observeAll()

    suspend fun all(): List<ConnectionProfile> = store.all()

    suspend fun get(id: Long): ConnectionProfile? = store.getById(id)

    /** Returns null if valid, or a user-facing error message. */
    fun validate(profile: ConnectionProfile): String? {
        val name = profile.name.trim()
        val host = profile.host.trim()
        if (name.isEmpty()) return "Enter a name"
        if (host.isEmpty()) return "Enter a host name or address"
        if (host.any { it.isWhitespace() }) return "The host must not contain spaces"
        if (profile.port !in 1..65535) return "Enter a port between 1 and 65535"
        if (QualityPreset.entries.none { it.key == profile.quality }) return "Choose a quality preset"
        if (SecurityPolicy.entries.none { it.key == profile.security }) return "Choose an encryption policy"
        if (profile.sshEnabled) {
            val sshHost = profile.sshHost.trim().ifEmpty { host }
            if (sshHost.any { it.isWhitespace() }) return "The SSH host must not contain spaces"
            if (profile.sshPort !in 1..65535) return "Enter an SSH port between 1 and 65535"
            if (profile.sshUsername.trim().isEmpty()) return "Enter an SSH username"
            if (SshAuthMode.entries.none { it.key == profile.sshAuth }) return "Choose an SSH authentication method"
        }
        return null
    }

    /** Inserts or updates a validated profile; returns its id. */
    suspend fun save(profile: ConnectionProfile): Long {
        val error = validate(profile)
        require(error == null) { error ?: "" }
        val cleanHost = profile.host.trim()
        val cleanSshHost = if (profile.sshEnabled) {
            profile.sshHost.trim().ifEmpty { cleanHost }
        } else {
            profile.sshHost.trim()
        }
        val clean = profile.copy(
            name = profile.name.trim(),
            host = cleanHost,
            username = profile.username.trim(),
            quality = profile.qualityPreset.key,
            security = profile.securityPolicy.key,
            sshHost = cleanSshHost,
            sshUsername = profile.sshUsername.trim(),
            sshAuth = profile.sshAuthMode.key,
            sshKeyName = profile.sshKeyName?.trim()?.takeIf { it.isNotEmpty() },
        )
        return if (clean.id == 0L) {
            store.insert(clean.copy(lastUsedAt = 0L, thumbnailPath = null))
        } else {
            store.update(clean)
            clean.id
        }
    }

    suspend fun setCertificateFingerprint(id: Long, fingerprint: String?): ConnectionProfile? {
        val existing = store.getById(id) ?: return null
        store.setCertificateFingerprint(id, fingerprint)
        return existing.copy(certFingerprint = fingerprint)
    }

    suspend fun setSshHostKeyFingerprint(id: Long, fingerprint: String?): ConnectionProfile? {
        val existing = store.getById(id) ?: return null
        store.setSshHostKeyFingerprint(id, fingerprint)
        return existing.copy(sshHostKeyFingerprint = fingerprint)
    }

    suspend fun delete(id: Long) {
        val existing = store.getById(id)
        store.deleteById(id)
        thumbnails.delete(existing?.thumbnailPath)
        if (existing != null) {
            existing.secretRefs().forEach { ref -> secrets?.remove(ref) }
        }
    }

    /**
     * Records a successful/ended session: stores the new thumbnail (when
     * supplied) and stamps lastUsedAt. Does nothing if the profile vanished.
     */
    suspend fun recordUsage(profileId: Long, thumbnailPng: ByteArray?) {
        val existing = store.getById(profileId) ?: return
        val newPath = thumbnailPng?.let { thumbnails.save(profileId, it) }
        val path = newPath ?: existing.thumbnailPath
        store.setLastUsed(profileId, clock(), path)
        if (newPath != null && existing.thumbnailPath != null && existing.thumbnailPath != newPath) {
            thumbnails.delete(existing.thumbnailPath)
        }
    }

    companion object {
        /** Case-insensitive search over name, host and username. */
        fun filter(profiles: List<ConnectionProfile>, query: String): List<ConnectionProfile> {
            val q = query.trim()
            if (q.isEmpty()) return profiles
            return profiles.filter {
                it.name.contains(q, ignoreCase = true) ||
                    it.host.contains(q, ignoreCase = true) ||
                    it.username.contains(q, ignoreCase = true) ||
                    it.sshUsername.contains(q, ignoreCase = true)
            }
        }

        /** Profiles used before, most recent first. */
        fun recent(profiles: List<ConnectionProfile>, limit: Int = 5): List<ConnectionProfile> =
            profiles.filter { it.lastUsedAt > 0L }
                .sortedByDescending { it.lastUsedAt }
                .take(limit)
    }
}
