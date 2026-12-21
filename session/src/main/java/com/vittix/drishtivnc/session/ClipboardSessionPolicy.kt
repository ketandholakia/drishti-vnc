package com.vittix.drishtivnc.session

import com.vittix.drishtivnc.data.ClipboardPolicy

/**
 * Session-scoped clipboard consent and transfer guard.
 *
 * The policy snapshot starts from the profile's configured direction when a
 * connection attempt begins, is bound to that attempt identity, and is cleared
 * on disconnect. Nothing here persists clipboard contents or logs them.
 */
class ClipboardSessionPolicy(
    private val maxTextChars: Int = MAX_TEXT_CHARS,
) {
    private var profileId: Long? = null
    private var attemptId: Long? = null
    private var policy: ClipboardPolicy = ClipboardPolicy.DISABLED
    private var foreground = true
    private var lastSent: String? = null
    private var lastReceived: String? = null

    @Synchronized
    fun onSessionStarted(profileId: Long, attemptId: Long, configured: ClipboardPolicy) {
        this.profileId = profileId
        this.attemptId = attemptId
        this.policy = configured
        foreground = true
        lastSent = null
        lastReceived = null
    }

    @Synchronized
    fun onDisconnected(attemptId: Long? = null) {
        if (attemptId != null && attemptId != this.attemptId) return
        profileId = null
        this.attemptId = null
        policy = ClipboardPolicy.DISABLED
        foreground = true
        lastSent = null
        lastReceived = null
    }

    /** Changes consent only for the matching active attempt; stale calls are ignored. */
    @Synchronized
    fun setPolicy(attemptId: Long, profileId: Long, newPolicy: ClipboardPolicy): Boolean {
        if (this.attemptId != attemptId || this.profileId != profileId) return false
        policy = newPolicy
        if (!newPolicy.upload) lastSent = null
        if (!newPolicy.download) lastReceived = null
        return true
    }

    /** Withdraws all clipboard consent for the active session. */
    @Synchronized
    fun revoke(attemptId: Long? = null): Boolean {
        if (attemptId != null && attemptId != this.attemptId) return false
        if (this.attemptId == null) return false
        policy = ClipboardPolicy.DISABLED
        lastSent = null
        lastReceived = null
        return true
    }

    @Synchronized
    fun onBackground() {
        foreground = false
    }

    @Synchronized
    fun onForeground() {
        foreground = true
    }

    @Synchronized
    fun activePolicy(): ClipboardPolicy = if (attemptId == null) ClipboardPolicy.DISABLED else policy

    @Synchronized
    fun activeAttemptId(): Long? = attemptId

    @Synchronized
    fun canUpload(attemptId: Long? = null): Boolean =
        active(attemptId) && foreground && policy.upload

    @Synchronized
    fun canDownload(attemptId: Long? = null): Boolean =
        active(attemptId) && foreground && policy.download

    /**
     * Returns the text to transmit, or null when sharing is not permitted,
     * the text is empty or oversized, or it is an echo of remote text.
     */
    @Synchronized
    fun outgoing(text: String?, attemptId: Long? = null): String? {
        if (!canUpload(attemptId)) return null
        if (text.isNullOrEmpty()) return null
        if (text.length > maxTextChars) return null
        if (text == lastReceived) return null
        lastSent = text
        return text
    }

    /**
     * Returns the text to place on the Android clipboard, or null when sharing
     * is not permitted, the text is empty or oversized, or it is an echo of
     * local text / a repeat of the last accepted remote text.
     */
    @Synchronized
    fun incoming(text: String?, attemptId: Long? = null): String? {
        if (!canDownload(attemptId)) return null
        if (text.isNullOrEmpty()) return null
        if (text.length > maxTextChars) return null
        if (text == lastSent) return null
        if (text == lastReceived) return null
        lastReceived = text
        return text
    }

    private fun active(attemptId: Long?): Boolean =
        this.attemptId != null && (attemptId == null || attemptId == this.attemptId)

    companion object {
        /** Maximum clipboard text accepted in either direction (characters). */
        const val MAX_TEXT_CHARS = 65_536
    }
}
