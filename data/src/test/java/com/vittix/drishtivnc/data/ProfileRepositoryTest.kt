package com.vittix.drishtivnc.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileRepositoryTest {

    private class FakeStore : ProfileStore {
        private val items = MutableStateFlow<List<ConnectionProfile>>(emptyList())
        private var nextId = 1L

        override fun observeAll(): Flow<List<ConnectionProfile>> =
            items.map { list -> list.sortedBy { it.name.lowercase() } }

        override suspend fun all(): List<ConnectionProfile> =
            items.value.sortedBy { it.name.lowercase() }

        override suspend fun getById(id: Long): ConnectionProfile? = items.value.firstOrNull { it.id == id }

        override suspend fun insert(profile: ConnectionProfile): Long {
            val id = nextId++
            items.value = items.value + profile.copy(id = id)
            return id
        }

        override suspend fun update(profile: ConnectionProfile) {
            items.value = items.value.map { if (it.id == profile.id) profile else it }
        }

        override suspend fun deleteById(id: Long) {
            items.value = items.value.filterNot { it.id == id }
        }

        override suspend fun setLastUsed(id: Long, lastUsedAt: Long, thumbnailPath: String?) {
            items.value = items.value.map {
                if (it.id == id) it.copy(lastUsedAt = lastUsedAt, thumbnailPath = thumbnailPath) else it
            }
        }

        override suspend fun setCertificateFingerprint(id: Long, fingerprint: String?) {
            items.value = items.value.map {
                if (it.id == id) it.copy(certFingerprint = fingerprint) else it
            }
        }

        override suspend fun setSshHostKeyFingerprint(id: Long, fingerprint: String?) {
            items.value = items.value.map {
                if (it.id == id) it.copy(sshHostKeyFingerprint = fingerprint) else it
            }
        }

        fun raw(): List<ConnectionProfile> = items.value
    }

    private class FakeThumbnails : ThumbnailStore {
        val saved = mutableMapOf<Long, ByteArray>()
        val deleted = mutableListOf<String?>()

        override fun save(profileId: Long, png: ByteArray): String? {
            saved[profileId] = png
            return "thumb://$profileId"
        }

        override fun delete(path: String?) {
            deleted += path
        }
    }

    private val store = FakeStore()
    private val thumbnails = FakeThumbnails()
    private var now = 1_000L
    private val repo = ProfileRepository(store, thumbnails) { now }

    @Test
    fun validatesRequiredFieldsAndPort() {
        assertNotNull(repo.validate(ConnectionProfile(name = "", host = "h")))
        assertNotNull(repo.validate(ConnectionProfile(name = "n", host = " ")))
        assertNotNull(repo.validate(ConnectionProfile(name = "n", host = "a b")))
        assertNotNull(repo.validate(ConnectionProfile(name = "n", host = "h", port = 0)))
        assertNotNull(repo.validate(ConnectionProfile(name = "n", host = "h", port = 70000)))
        assertNotNull(repo.validate(ConnectionProfile(name = "n", host = "h", quality = "nope")))
        assertNull(repo.validate(ConnectionProfile(name = "Home", host = "192.168.1.2")))
    }

    @Test
    fun saveTrimsInsertAndKeepsDefaultPort() = runBlocking {
        val id = repo.save(ConnectionProfile(name = "  Home  ", host = " pc.local ", username = " me "))
        val saved = repo.get(id)!!
        assertEquals("Home", saved.name)
        assertEquals("pc.local", saved.host)
        assertEquals("me", saved.username)
        assertEquals(5900, saved.port)
        assertEquals(QualityPreset.BALANCED.key, saved.quality)
        assertEquals(0L, saved.lastUsedAt)
    }

    @Test
    fun invalidSaveThrows() = runBlocking {
        val failed = try {
            repo.save(ConnectionProfile(name = "", host = "h"))
            false
        } catch (_: IllegalArgumentException) {
            true
        }
        assertTrue(failed)
    }

    @Test
    fun updateChangesFieldsWithoutTouchingLastUsed() = runBlocking {
        val id = repo.save(ConnectionProfile(name = "Work", host = "w", quality = "fast"))
        repo.recordUsage(id, byteArrayOf(1, 2, 3))
        val existing = repo.get(id)!!
        repo.save(existing.copy(host = "w2", quality = "best"))
        val updated = repo.get(id)!!
        assertEquals("w2", updated.host)
        assertEquals(QualityPreset.BEST, updated.qualityPreset)
        assertEquals(1_000L, updated.lastUsedAt)
        assertEquals("thumb://$id", updated.thumbnailPath)
    }

    @Test
    fun recordUsageStoresTimestampAndThumbnail() = runBlocking {
        val id = repo.save(ConnectionProfile(name = "Laptop", host = "laptop.local"))
        repo.recordUsage(id, byteArrayOf(9, 8))
        val used = repo.get(id)!!
        assertEquals(1_000L, used.lastUsedAt)
        assertEquals("thumb://$id", used.thumbnailPath)
        assertEquals(2, thumbnails.saved[id]!!.size)

        now = 2_000L
        repo.recordUsage(id, null)
        val again = repo.get(id)!!
        assertEquals(2_000L, again.lastUsedAt)
        assertEquals("thumb://$id", again.thumbnailPath)
        assertTrue(thumbnails.deleted.isEmpty())
    }

    @Test
    fun recordUsageIgnoresMissingProfile() = runBlocking {
        repo.recordUsage(42L, byteArrayOf(1))
        assertTrue(store.raw().isEmpty())
        assertTrue(thumbnails.saved.isEmpty())
    }

    @Test
    fun deleteRemovesProfileAndThumbnail() = runBlocking {
        val id = repo.save(ConnectionProfile(name = "Old", host = "old"))
        repo.recordUsage(id, byteArrayOf(1))
        repo.delete(id)
        assertNull(repo.get(id))
        assertTrue(thumbnails.deleted.contains("thumb://$id"))
    }

    @Test
    fun filterMatchesNameHostAndUsername() = runBlocking {
        repo.save(ConnectionProfile(name = "Desktop", host = "192.168.0.10", username = "ketan"))
        repo.save(ConnectionProfile(name = "Media", host = "media.lan"))
        val all = repo.all()
        assertEquals(listOf("Desktop"), ProfileRepository.filter(all, "desk").map { it.name })
        assertEquals(listOf("Desktop"), ProfileRepository.filter(all, "168.0").map { it.name })
        assertEquals(listOf("Desktop"), ProfileRepository.filter(all, "KET").map { it.name })
        assertEquals(listOf("Desktop", "Media"), ProfileRepository.filter(all, " ").map { it.name })
        assertTrue(ProfileRepository.filter(all, "zzz").isEmpty())
    }

    @Test
    fun recentIsSortedByLastUsedAndLimited() = runBlocking {
        val a = repo.save(ConnectionProfile(name = "A", host = "a"))
        val b = repo.save(ConnectionProfile(name = "B", host = "b"))
        val c = repo.save(ConnectionProfile(name = "C", host = "c"))
        repo.save(ConnectionProfile(name = "Never", host = "n"))
        now = 10; repo.recordUsage(a, null)
        now = 30; repo.recordUsage(c, null)
        now = 20; repo.recordUsage(b, null)
        val recent = ProfileRepository.recent(repo.all())
        assertEquals(listOf("C", "B", "A"), recent.map { it.name })
        assertEquals(listOf("C", "B"), ProfileRepository.recent(repo.all(), limit = 2).map { it.name })
    }

    @Test
    fun validatesSecurityAndSshSettings() {
        assertNotNull(repo.validate(ConnectionProfile(name = "n", host = "h", security = "bogus")))
        assertNull(repo.validate(ConnectionProfile(name = "n", host = "h", security = "encrypted_only")))
        assertNotNull(repo.validate(ConnectionProfile(name = "n", host = "h", sshEnabled = true)))
        val ssh = ConnectionProfile(
            name = "n",
            host = "h",
            sshEnabled = true,
            sshHost = "bastion",
            sshPort = 2222,
            sshUsername = "me",
            sshAuth = "key",
        )
        assertNull(repo.validate(ssh))
        assertNotNull(repo.validate(ssh.copy(sshPort = 0)))
        assertNotNull(repo.validate(ssh.copy(sshUsername = " ")))
        assertNotNull(repo.validate(ssh.copy(sshAuth = "bogus")))
    }

    @Test
    fun saveDefaultsBlankSshHostToVncHostAndTrims() = runBlocking {
        val id = repo.save(
            ConnectionProfile(
                name = "tunnel",
                host = " 127.0.0.1 ",
                sshEnabled = true,
                sshHost = " ",
                sshUsername = " user ",
            ),
        )
        val saved = repo.get(id)!!
        assertEquals("127.0.0.1", saved.sshHost)
        assertEquals("user", saved.sshUsername)
    }

    @Test
    fun certificateAndHostKeyFingerprintsPersistWithoutTouchingUsage() = runBlocking {
        val id = repo.save(ConnectionProfile(name = "pinned", host = "h"))
        repo.recordUsage(id, byteArrayOf(1))
        val certUpdated = repo.setCertificateFingerprint(id, "AA:BB")!!
        assertEquals("AA:BB", certUpdated.certFingerprint)
        val hostUpdated = repo.setSshHostKeyFingerprint(id, "SHA256:xyz")!!
        assertEquals("SHA256:xyz", hostUpdated.sshHostKeyFingerprint)
        val stored = repo.get(id)!!
        assertEquals("AA:BB", stored.certFingerprint)
        assertEquals("SHA256:xyz", stored.sshHostKeyFingerprint)
        assertEquals(1_000L, stored.lastUsedAt)
    }

    @Test
    fun qualityPresetsMapToTightSettings() {
        assertEquals(3, QualityPreset.FAST.jpegQuality)
        assertEquals(1, QualityPreset.FAST.compressLevel)
        assertEquals(6, QualityPreset.BALANCED.jpegQuality)
        assertEquals(5, QualityPreset.BALANCED.compressLevel)
        assertEquals(9, QualityPreset.BEST.jpegQuality)
        assertEquals(9, QualityPreset.BEST.compressLevel)
        assertEquals(QualityPreset.BALANCED, QualityPreset.fromKey("garbage"))
        assertEquals(QualityPreset.FAST, QualityPreset.fromKey("fast"))
    }
}
