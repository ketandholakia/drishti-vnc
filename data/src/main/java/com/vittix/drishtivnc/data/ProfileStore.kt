package com.vittix.drishtivnc.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** Storage operations the repository needs; a fake implements this in JVM tests. */
interface ProfileStore {
    fun observeAll(): Flow<List<ConnectionProfile>>
    suspend fun all(): List<ConnectionProfile>
    suspend fun getById(id: Long): ConnectionProfile?
    suspend fun insert(profile: ConnectionProfile): Long
    suspend fun update(profile: ConnectionProfile)
    suspend fun deleteById(id: Long)
    suspend fun setLastUsed(id: Long, lastUsedAt: Long, thumbnailPath: String?)
    suspend fun setCertificateFingerprint(id: Long, fingerprint: String?)
    suspend fun setSshHostKeyFingerprint(id: Long, fingerprint: String?)
}

@Dao
interface ProfileDao : ProfileStore {
    @Query("SELECT * FROM profiles ORDER BY name COLLATE NOCASE ASC, id ASC")
    override fun observeAll(): Flow<List<ConnectionProfile>>

    @Query("SELECT * FROM profiles ORDER BY name COLLATE NOCASE ASC, id ASC")
    override suspend fun all(): List<ConnectionProfile>

    @Query("SELECT * FROM profiles WHERE id = :id")
    override suspend fun getById(id: Long): ConnectionProfile?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    override suspend fun insert(profile: ConnectionProfile): Long

    @Update
    override suspend fun update(profile: ConnectionProfile)

    @Query("DELETE FROM profiles WHERE id = :id")
    override suspend fun deleteById(id: Long)

    @Query("UPDATE profiles SET lastUsedAt = :lastUsedAt, thumbnailPath = :thumbnailPath WHERE id = :id")
    override suspend fun setLastUsed(id: Long, lastUsedAt: Long, thumbnailPath: String?)

    @Query("UPDATE profiles SET certFingerprint = :fingerprint WHERE id = :id")
    override suspend fun setCertificateFingerprint(id: Long, fingerprint: String?)

    @Query("UPDATE profiles SET sshHostKeyFingerprint = :fingerprint WHERE id = :id")
    override suspend fun setSshHostKeyFingerprint(id: Long, fingerprint: String?)
}
