package com.vittix.drishtivnc.data

import android.content.Context
import java.io.File

/** Where the small last-frame thumbnails live. */
interface ThumbnailStore {
    /** Stores [png] for [profileId] and returns the path to save on the profile, or null. */
    fun save(profileId: Long, png: ByteArray): String?

    fun delete(path: String?)
}

/** Stores one PNG per profile under filesDir/thumbnails. */
class FileThumbnailStore(context: Context) : ThumbnailStore {
    private val dir = File(context.filesDir, "thumbnails")

    override fun save(profileId: Long, png: ByteArray): String? {
        return try {
            dir.mkdirs()
            val target = File(dir, "profile-$profileId.png")
            val tmp = File(dir, "profile-$profileId.png.tmp")
            tmp.writeBytes(png)
            if (!tmp.renameTo(target)) {
                target.delete()
                if (!tmp.renameTo(target)) {
                    tmp.delete()
                    return null
                }
            }
            target.absolutePath
        } catch (_: Throwable) {
            null
        }
    }

    override fun delete(path: String?) {
        if (path.isNullOrEmpty()) return
        try {
            val file = File(path)
            if (file.parentFile?.canonicalPath == dir.canonicalPath) file.delete()
        } catch (_: Throwable) {
        }
    }
}
