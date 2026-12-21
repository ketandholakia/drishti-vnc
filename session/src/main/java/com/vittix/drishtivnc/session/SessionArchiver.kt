package com.vittix.drishtivnc.session

import com.vittix.drishtivnc.data.ConnectionProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.concurrent.Semaphore

/**
 * Owns the asynchronous teardown ordering for a released VNC session
 * (DV-05 CP-7, DV-RISK-006 / DV-RISK-017):
 *
 * 1. capture the release thumbnail off the Main thread while the live
 *    framebuffer still has a valid owner (the session is not closed yet);
 * 2. close the native session, which joins the LibVNCClient thread and closes
 *    the remote socket;
 * 3. close the SSH tunnel (best-effort, after the session);
 * 4. persist profile usage and thumbnail only after native shutdown completed.
 *
 * Every step after thumbnail capture is best-effort except [closeSession]:
 * a failed thumbnail or database write must never prevent socket closure, and
 * a slow database must never keep the remote socket open. Jobs are bounded by
 * [maxConcurrentJobs] so teardown cannot grow an unbounded background queue.
 */
internal class SessionArchiver(
    private val cleanupScope: CoroutineScope,
    private val maxConcurrentJobs: Int = MAX_CONCURRENT_JOBS,
    private val recordUsage: suspend (profileId: Long, thumbnail: ByteArray?) -> Unit,
) {
    private val permits = Semaphore(maxConcurrentJobs.coerceAtLeast(1), true)

    /** Runs one archive job. Returns the launched [Job] for tests and callers. */
    fun archive(
        profile: ConnectionProfile?,
        hadFrame: Boolean,
        closeSession: () -> Unit,
        closeTunnel: () -> Unit,
        captureThumbnail: () -> ByteArray? = { null },
        captureThumbnailDeferred: (() -> (() -> ByteArray?)?)? = null,
    ): Job = cleanupScope.launch {
        permits.acquire()
        try {
            val encode: (() -> ByteArray?)? = if (hadFrame) {
                try {
                    if (captureThumbnailDeferred != null) {
                        captureThumbnailDeferred()
                    } else {
                        captureThumbnail()?.let { bytes -> { bytes } }
                    }
                } catch (_: Throwable) {
                    null
                }
            } else {
                null
            }
            var closed = false
            try {
                closeSession()
                closed = true
            } finally {
                try {
                    closeTunnel()
                } catch (_: Throwable) {
                }
            }
            val thumbnail = try {
                encode?.invoke()
            } catch (_: Throwable) {
                null
            }
            if (closed && hadFrame && profile != null && profile.id != 0L) {
                try {
                    recordUsage(profile.id, thumbnail)
                } catch (_: Throwable) {
                }
            }
        } finally {
            permits.release()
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

    companion object {
        const val MAX_CONCURRENT_JOBS = 4
    }
}
