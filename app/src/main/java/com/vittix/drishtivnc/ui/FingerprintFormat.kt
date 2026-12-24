package com.vittix.drishtivnc.ui

/** Splits a SHA-256 fingerprint for reading and for screen readers. */
internal object FingerprintFormat {
    private const val BYTES = 32
    private const val BYTES_PER_LINE = 8
    private val BYTE = Regex("[0-9A-Fa-f]{2}")

    /**
     * Four lines of eight bytes. A value that is not 32 colon-separated bytes
     * comes back whole and unchanged, so nothing is ever hidden.
     */
    fun lines(fingerprint: String): List<String> = bytes(fingerprint)
        ?.chunked(BYTES_PER_LINE) { it.joinToString(":") }
        ?: listOf(fingerprint)

    /** The complete value with separate bytes, as a screen reader should say it. */
    fun spoken(fingerprint: String): String = bytes(fingerprint)?.joinToString(" ") ?: fingerprint

    private fun bytes(fingerprint: String): List<String>? =
        fingerprint.split(':').takeIf { parts -> parts.size == BYTES && parts.all(BYTE::matches) }
}
