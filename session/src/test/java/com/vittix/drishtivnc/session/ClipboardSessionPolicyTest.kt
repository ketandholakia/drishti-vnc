package com.vittix.drishtivnc.session

import com.vittix.drishtivnc.data.ClipboardPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipboardSessionPolicyTest {

    @Test
    fun cp4S01_disabledByDefaultBeforeSessionStarts() {
        val policy = ClipboardSessionPolicy()
        assertEquals(ClipboardPolicy.DISABLED, policy.activePolicy())
        assertFalse(policy.canUpload())
        assertFalse(policy.canDownload())
        assertNull(policy.outgoing("text"))
        assertNull(policy.incoming("text"))
    }

    @Test
    fun cp4S02_directionIsEnforcedPerSession() {
        val upload = ClipboardSessionPolicy()
        upload.onSessionStarted(profileId = 1, attemptId = 10, configured = ClipboardPolicy.UPLOAD_ONLY)
        assertEquals("hello", upload.outgoing("hello", 10))
        assertNull(upload.incoming("remote", 10))

        val download = ClipboardSessionPolicy()
        download.onSessionStarted(profileId = 1, attemptId = 11, configured = ClipboardPolicy.DOWNLOAD_ONLY)
        assertNull(download.outgoing("hello", 11))
        assertEquals("remote", download.incoming("remote", 11))
    }

    @Test
    fun cp4S03_staleAttemptCannotChangeOrUsePolicy() {
        val policy = ClipboardSessionPolicy()
        policy.onSessionStarted(profileId = 1, attemptId = 2, configured = ClipboardPolicy.BIDIRECTIONAL)
        assertFalse(policy.setPolicy(attemptId = 1, profileId = 1, newPolicy = ClipboardPolicy.DISABLED))
        assertFalse(policy.revoke(attemptId = 1))
        assertEquals(ClipboardPolicy.BIDIRECTIONAL, policy.activePolicy())
        assertNull(policy.outgoing("old", attemptId = 1))
        assertNull(policy.incoming("old", attemptId = 1))
    }

    @Test
    fun cp4S04_revokeStopsBothDirections() {
        val policy = ClipboardSessionPolicy()
        policy.onSessionStarted(profileId = 1, attemptId = 5, configured = ClipboardPolicy.BIDIRECTIONAL)
        assertTrue(policy.revoke(attemptId = 5))
        assertEquals(ClipboardPolicy.DISABLED, policy.activePolicy())
        assertFalse(policy.canUpload(5))
        assertFalse(policy.canDownload(5))
        assertTrue(policy.revoke(attemptId = 5))
    }

    @Test
    fun cp4S05_backgroundPausesTransfersUntilForeground() {
        val policy = ClipboardSessionPolicy()
        policy.onSessionStarted(profileId = 1, attemptId = 7, configured = ClipboardPolicy.BIDIRECTIONAL)
        policy.onBackground()
        assertNull(policy.outgoing("phone", 7))
        assertNull(policy.incoming("remote", 7))
        policy.onForeground()
        assertEquals("phone", policy.outgoing("phone", 7))
        assertEquals("remote", policy.incoming("remote", 7))
    }

    @Test
    fun cp4S06_echoSuppressionAndOversizedText() {
        val policy = ClipboardSessionPolicy(maxTextChars = 8)
        policy.onSessionStarted(profileId = 1, attemptId = 3, configured = ClipboardPolicy.BIDIRECTIONAL)
        assertEquals("remote", policy.incoming("remote", 3))
        assertNull(policy.outgoing("remote", 3))
        assertEquals("phone", policy.outgoing("phone", 3))
        assertNull(policy.incoming("phone", 3))
        assertNull(policy.outgoing("too long text", 3))
        assertNull(policy.incoming("", 3))
    }

    @Test
    fun cp4S07_disconnectClearsSessionState() {
        val policy = ClipboardSessionPolicy()
        policy.onSessionStarted(profileId = 1, attemptId = 4, configured = ClipboardPolicy.BIDIRECTIONAL)
        policy.onDisconnected(attemptId = 99)
        assertEquals(ClipboardPolicy.BIDIRECTIONAL, policy.activePolicy())
        policy.onDisconnected(attemptId = 4)
        assertEquals(ClipboardPolicy.DISABLED, policy.activePolicy())
        assertEquals(null, policy.activeAttemptId())
        assertNull(policy.outgoing("phone"))
        assertNull(policy.incoming("remote"))
    }

    @Test
    fun cp4S08_newSessionReplacesPreviousAttemptState() {
        val policy = ClipboardSessionPolicy()
        policy.onSessionStarted(profileId = 1, attemptId = 1, configured = ClipboardPolicy.BIDIRECTIONAL)
        assertEquals("secret", policy.incoming("secret", 1))
        policy.onSessionStarted(profileId = 2, attemptId = 2, configured = ClipboardPolicy.DOWNLOAD_ONLY)
        assertEquals("fresh", policy.incoming("fresh", 2))
        assertFalse(policy.setPolicy(attemptId = 1, profileId = 1, newPolicy = ClipboardPolicy.DISABLED))
        assertEquals(ClipboardPolicy.DOWNLOAD_ONLY, policy.activePolicy())
    }
}
