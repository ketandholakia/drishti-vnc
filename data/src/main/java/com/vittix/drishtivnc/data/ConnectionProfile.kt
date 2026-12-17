package com.vittix.drishtivnc.data

import androidx.room.Entity
import androidx.room.PrimaryKey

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

/** Passwords are never stored in phase 2; they are asked for on each connect. */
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
) {
    val qualityPreset: QualityPreset get() = QualityPreset.fromKey(quality)

    companion object {
        const val DEFAULT_PORT = 5900
    }
}
