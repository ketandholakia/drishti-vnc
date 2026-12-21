package com.vittix.drishtivnc.session

import com.vittix.drishtivnc.data.ConnectionProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Owns the asynchronous teardown ordering for a released VNC session:
 * usage/thumbnail recording first, then the session close, then the SSH
 * tunnel. Extracted verbatim from [SessionViewModel] (formerly the
 * `cleanupScope` field and inline teardown coroutines).
 *
 * Every step is best-effort: a failure recording usage or closing the tunnel
 * must not prevent the remaining teardown. [closeSession] is NOT wrapped —
 * closing the LibVNCClient thread joins and signals the native side, so a
 * failure there is a real session error, matching the previous behaviour.
 */
internal class SessionArchiver(
    private val cleanupScope: CoroutineScope,
    private val recordUsage: suspend (profileId: Long, thumbnail: ByteArray?) -> Unit,
) {
    /**
     * Archives [profile] after a session release. [thumbnail] must already be
     * rendered synchronously by the caller (it reads the live framebuffer).
     */
    fun archive(
        profile: ConnectionProfile?,
        hadFrame: Boolean,
        thumbnail: ByteArray?,
        closeSession: () -> Unit,
        closeTunnel: () -> Unit,
    ) {
        cleanupScope.launch {
            try {
                if (hadFrame && profile != null && profile.id != 0L) {
                    recordUsage(profile.id, thumbnail)
                }
            } catch (_: Throwable) {
            }
            closeSession()
            try {
                closeTunnel()
            } catch (_: Throwable) {
            }
        }
    }

    /** Runs a detached best-effort close (SSH tunnel teardown, secret removal). */
    fun closeAsync(close: suspend () -> Unit) {
        cleanupScope.launch {
            try {
                close()
            } catch (_: Throwable) {
            }
        }
    }
}
