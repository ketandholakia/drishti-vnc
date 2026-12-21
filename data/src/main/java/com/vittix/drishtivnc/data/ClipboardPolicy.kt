package com.vittix.drishtivnc.data

/**
 * Per-profile clipboard sharing direction. Sharing is off by default; each
 * direction must be granted explicitly. A connection snapshot of this policy
 * is held in memory only and can be revoked for the active session.
 */
enum class ClipboardPolicy(
    val key: String,
    val label: String,
    val upload: Boolean,
    val download: Boolean,
) {
    DISABLED("disabled", "Clipboard sharing off", upload = false, download = false),
    UPLOAD_ONLY("upload", "Phone to remote only", upload = true, download = false),
    DOWNLOAD_ONLY("download", "Remote to phone only", upload = false, download = true),
    BIDIRECTIONAL("both", "Both directions", upload = true, download = true);

    companion object {
        fun fromKey(key: String?): ClipboardPolicy =
            entries.firstOrNull { it.key == key } ?: DISABLED

        /** Legacy profiles stored only clipboardEnabled; true maps to two-way sharing. */
        fun fromLegacy(enabled: Boolean): ClipboardPolicy =
            if (enabled) BIDIRECTIONAL else DISABLED
    }
}
