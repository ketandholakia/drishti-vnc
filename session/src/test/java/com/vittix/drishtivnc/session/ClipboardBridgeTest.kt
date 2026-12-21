package com.vittix.drishtivnc.session

import com.vittix.drishtivnc.data.ClipboardPolicy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipboardBridgeTest {

    @Test
    fun cp6S01_sessionStartBindsPolicyAndMode() {
        val bridge = ClipboardBridge()
        assertEquals(ClipboardPolicy.DISABLED, bridge.mode.value)
        bridge.onSessionStarted(profileId = 1, attemptId = 10, mode = ClipboardPolicy.UPLOAD_ONLY)
        assertEquals(ClipboardPolicy.UPLOAD_ONLY, bridge.mode.value)
        assertTrue(bridge.canUpload(10))
        assertFalse(bridge.canDownload(10))
        assertNull(bridge.outgoing("phone", 99))
    }

    @Test
    fun cp6S02_incomingTextIsEmittedOnlyWhenConsentAllows() = runTest {
        val bridge = ClipboardBridge()
        bridge.onSessionStarted(profileId = 1, attemptId = 3, mode = ClipboardPolicy.DOWNLOAD_ONLY)
        assertNull(bridge.outgoing("phone", 3))
        val received = mutableListOf<String>()
        val job = launch { bridge.events.collect { received.add(it) } }
        advanceUntilIdle()
        bridge.onServerCutText("remote", 3)
        advanceUntilIdle()
        assertEquals(listOf("remote"), received)
        // Echo suppression: the same text is not uploaded back, and a new
        // connection resets the cached event.
        val next = mutableListOf<String>()
        bridge.onSessionStarted(profileId = 1, attemptId = 4, mode = ClipboardPolicy.DOWNLOAD_ONLY)
        val job2 = launch { bridge.events.collect { next.add(it) } }
        advanceUntilIdle()
        assertTrue(next.isEmpty())
        job.cancel()
        job2.cancel()
    }

    @Test
    fun cp6S03_staleAttemptCannotChangePolicyOrRevoke() {
        val bridge = ClipboardBridge()
        bridge.onSessionStarted(profileId = 1, attemptId = 5, mode = ClipboardPolicy.BIDIRECTIONAL)
        assertFalse(bridge.setPolicy(attemptId = 4, profileId = 1, policy = ClipboardPolicy.DISABLED))
        assertEquals(ClipboardPolicy.BIDIRECTIONAL, bridge.mode.value)
        assertFalse(bridge.revoke(attemptId = 4))
        assertEquals(ClipboardPolicy.BIDIRECTIONAL, bridge.mode.value)
        assertTrue(bridge.revoke(attemptId = 5))
        assertEquals(ClipboardPolicy.DISABLED, bridge.mode.value)
        assertFalse(bridge.canUpload(5))
        assertFalse(bridge.canDownload(5))
    }

    @Test
    fun cp6S04_withdrawingDownloadConsentClearsCachedText() = runTest {
        val bridge = ClipboardBridge()
        bridge.onSessionStarted(profileId = 1, attemptId = 2, mode = ClipboardPolicy.BIDIRECTIONAL)
        bridge.onServerCutText("secret", 2)
        assertEquals("secret", bridge.events.first())
        assertTrue(bridge.setPolicy(2, 1, ClipboardPolicy.UPLOAD_ONLY))
        assertEquals(ClipboardPolicy.UPLOAD_ONLY, bridge.mode.value)
        bridge.onServerCutText("blocked", 2)
        val next = mutableListOf<String>()
        val job = launch { bridge.events.collect { next.add(it) } }
        advanceUntilIdle()
        assertTrue(next.isEmpty())
        job.cancel()
    }

    @Test
    fun cp6S05_backgroundPausesAndDisconnectResetsMode() {
        val bridge = ClipboardBridge()
        bridge.onSessionStarted(profileId = 1, attemptId = 8, mode = ClipboardPolicy.BIDIRECTIONAL)
        bridge.onBackgrounded()
        assertNull(bridge.outgoing("phone", 8))
        bridge.onForegrounded()
        assertEquals("phone", bridge.outgoing("phone", 8))
        bridge.onDisconnected()
        assertEquals(ClipboardPolicy.DISABLED, bridge.mode.value)
        assertFalse(bridge.canUpload(8))
        assertFalse(bridge.canDownload(8))
        assertNull(bridge.outgoing("phone", 8))
    }
}
