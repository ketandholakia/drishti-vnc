package com.vittix.drishtivnc.data

import kotlinx.coroutines.flow.Flow

/**
 * Profile CRUD, validation, search/recent ordering and last-used thumbnails.
 * Pure Kotlin so the JVM tests can drive it with an in-memory store.
 */
class ProfileRepository(
    private val store: ProfileStore,
    private val thumbnails: ThumbnailStore,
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
        return null
    }

    /** Inserts or updates a validated profile; returns its id. */
    suspend fun save(profile: ConnectionProfile): Long {
        val error = validate(profile)
        require(error == null) { error ?: "" }
        val clean = profile.copy(
            name = profile.name.trim(),
            host = profile.host.trim(),
            username = profile.username.trim(),
            quality = profile.qualityPreset.key,
        )
        return if (clean.id == 0L) {
            store.insert(clean.copy(lastUsedAt = 0L, thumbnailPath = null))
        } else {
            store.update(clean)
            clean.id
        }
    }

    suspend fun delete(id: Long) {
        val existing = store.getById(id)
        store.deleteById(id)
        thumbnails.delete(existing?.thumbnailPath)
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
                    it.username.contains(q, ignoreCase = true)
            }
        }

        /** Profiles used before, most recent first. */
        fun recent(profiles: List<ConnectionProfile>, limit: Int = 5): List<ConnectionProfile> =
            profiles.filter { it.lastUsedAt > 0L }
                .sortedByDescending { it.lastUsedAt }
                .take(limit)
    }
}
