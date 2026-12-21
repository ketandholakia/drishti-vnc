package com.vittix.drishtivnc.session

import com.vittix.drishtivnc.data.ConnectionProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class SessionArchiverTest {

    private fun profile(id: Long) = ConnectionProfile(
        id = id,
        name = "Lab",
        host = "192.0.2.10",
        port = 5900,
    )

    @Test
    fun cp6S12_archiveRecordsUsageBeforeClosingSessionAndTunnel() = runTest {
        val order = mutableListOf<String>()
        val recorded = mutableListOf<Pair<Long, ByteArray?>>()
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val archiver = SessionArchiver(scope) { id, thumb -> recorded.add(id to thumb) }
        val thumb = byteArrayOf(1, 2, 3)
        archiver.archive(
            profile = profile(7),
            hadFrame = true,
            thumbnail = thumb,
            closeSession = { order.add("close-session") },
            closeTunnel = { order.add("close-tunnel") },
        )
        advanceUntilIdle()
        assertEquals(listOf(7L to thumb), recorded)
        assertEquals(listOf("close-session", "close-tunnel"), order)
    }

    @Test
    fun cp6S13_noFrameOrMissingProfileSkipsUsageButStillCloses() = runTest {
        var calls = 0
        val order = mutableListOf<String>()
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val archiver = SessionArchiver(scope) { _, _ -> calls++ }

        archiver.archive(
            profile = profile(3),
            hadFrame = false,
            thumbnail = null,
            closeSession = { order.add("s1") },
            closeTunnel = {},
        )
        archiver.archive(
            profile = null,
            hadFrame = true,
            thumbnail = byteArrayOf(9),
            closeSession = { order.add("s2") },
            closeTunnel = {},
        )
        archiver.archive(
            profile = profile(0),
            hadFrame = true,
            thumbnail = byteArrayOf(9),
            closeSession = { order.add("s3") },
            closeTunnel = {},
        )
        advanceUntilIdle()
        assertEquals(0, calls)
        assertEquals(listOf("s1", "s2", "s3"), order)
    }

    @Test
    fun cp6S14_usageFailureDoesNotBlockTeardown() = runTest {
        val order = mutableListOf<String>()
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val archiver = SessionArchiver(scope) { _, _ -> throw IllegalStateException("disk full") }
        archiver.archive(
            profile = profile(1),
            hadFrame = true,
            thumbnail = byteArrayOf(1),
            closeSession = { order.add("session") },
            closeTunnel = { order.add("tunnel") },
        )
        advanceUntilIdle()
        assertEquals(listOf("session", "tunnel"), order)
    }

    @Test
    fun cp6S15_tunnelFailureIsSwallowedAfterSessionClose() = runTest {
        val order = mutableListOf<String>()
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val archiver = SessionArchiver(scope) { _, _ -> }
        archiver.archive(
            profile = null,
            hadFrame = false,
            thumbnail = null,
            closeSession = { order.add("session") },
            closeTunnel = { throw IllegalStateException("tunnel gone") },
        )
        archiver.closeAsync { order.add("next") }
        advanceUntilIdle()
        assertEquals(listOf("session", "next"), order)
    }

    @Test
    fun cp6S16_closeAsyncSwallowsFailureAndKeepsScopeAlive() = runTest {
        val order = mutableListOf<String>()
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val archiver = SessionArchiver(scope) { _, _ -> }
        archiver.closeAsync { throw IllegalStateException("boom") }
        archiver.closeAsync { order.add("after") }
        advanceUntilIdle()
        assertEquals(listOf("after"), order)
    }
}
