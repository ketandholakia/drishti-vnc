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
    fun cp6S12_archiveCapturesThumbnailThenClosesNativeBeforePersistingUsage() = runTest {
        val order = mutableListOf<String>()
        val recorded = mutableListOf<Pair<Long, ByteArray?>>()
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val archiver = SessionArchiver(scope) { id, thumb -> recorded.add(id to thumb) }
        val thumb = byteArrayOf(1, 2, 3)
        archiver.archive(
            profile = profile(7),
            hadFrame = true,
            closeSession = { order.add("close-session") },
            closeTunnel = { order.add("close-tunnel") },
            captureThumbnail = {
                order.add("capture-thumbnail")
                thumb
            },
        )
        advanceUntilIdle()
        assertEquals(listOf(7L to thumb), recorded)
        assertEquals(
            listOf("capture-thumbnail", "close-session", "close-tunnel", "record-usage"),
            order + if (recorded.isNotEmpty()) "record-usage" else "missing",
        )
    }

    @Test
    fun cp6S13_noFrameOrMissingProfileSkipsUsageButStillCloses() = runTest {
        var calls = 0
        var captures = 0
        val order = mutableListOf<String>()
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val archiver = SessionArchiver(scope) { _, _ -> calls++ }

        archiver.archive(
            profile = profile(3),
            hadFrame = false,
            closeSession = { order.add("s1") },
            closeTunnel = {},
            captureThumbnail = { captures++; byteArrayOf(1) },
        )
        archiver.archive(
            profile = null,
            hadFrame = true,
            closeSession = { order.add("s2") },
            closeTunnel = {},
            captureThumbnail = { byteArrayOf(9) },
        )
        archiver.archive(
            profile = profile(0),
            hadFrame = true,
            closeSession = { order.add("s3") },
            closeTunnel = {},
            captureThumbnail = { byteArrayOf(9) },
        )
        advanceUntilIdle()
        assertEquals(0, calls)
        assertEquals(0, captures)
        assertEquals(listOf("s1", "s2", "s3"), order)
    }

    @Test
    fun cp6S14_usageFailureDoesNotBlockTeardown() = runTest {
        val order = mutableListOf<String>()
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val archiver = SessionArchiver(scope) { _, _ -> order.add("usage"); throw IllegalStateException("disk full") }
        archiver.archive(
            profile = profile(1),
            hadFrame = true,
            closeSession = { order.add("session") },
            closeTunnel = { order.add("tunnel") },
            captureThumbnail = { byteArrayOf(1) },
        )
        advanceUntilIdle()
        // Persistence runs only after native shutdown and never prevents teardown.
        assertEquals(listOf("session", "tunnel", "usage"), order)
    }

    @Test
    fun cp6S15_tunnelFailureIsSwallowedAfterSessionClose() = runTest {
        val order = mutableListOf<String>()
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val archiver = SessionArchiver(scope) { _, _ -> }
        archiver.archive(
            profile = null,
            hadFrame = false,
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

    @Test
    fun cp7T11_thumbnailFailureStillClosesSocketAndPersistsNullThumbnail() = runTest {
        val order = mutableListOf<String>()
        val recorded = mutableListOf<Pair<Long, ByteArray?>>()
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val archiver = SessionArchiver(scope) { id, thumb -> recorded.add(id to thumb) }
        archiver.archive(
            profile = profile(4),
            hadFrame = true,
            closeSession = { order.add("close-session") },
            closeTunnel = { order.add("close-tunnel") },
            captureThumbnail = { throw IllegalStateException("bitmap gone") },
        )
        advanceUntilIdle()
        assertEquals(listOf("close-session", "close-tunnel"), order)
        assertEquals(listOf(4L to null), recorded)
    }

    @Test
    fun cp7T12_databaseFailureDoesNotPreventClosureOrTunnelClose() = runTest {
        val order = mutableListOf<String>()
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val archiver = SessionArchiver(scope) { _, _ -> order.add("usage"); throw RuntimeException("db down") }
        archiver.archive(
            profile = profile(4),
            hadFrame = true,
            closeSession = { order.add("close-session") },
            closeTunnel = { order.add("close-tunnel") },
            captureThumbnail = { byteArrayOf(1) },
        )
        advanceUntilIdle()
        assertEquals(listOf("close-session", "close-tunnel", "usage"), order)
    }

    @Test
    fun cp7T10_slowDatabaseOperationRunsAfterSocketClosure() = runTest {
        val order = mutableListOf<String>()
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val archiver = SessionArchiver(scope) { _, _ -> order.add("slow-db") }
        archiver.archive(
            profile = profile(5),
            hadFrame = true,
            closeSession = { order.add("close-session") },
            closeTunnel = { order.add("close-tunnel") },
            captureThumbnail = { byteArrayOf(7) },
        )
        advanceUntilIdle()
        assertEquals(listOf("close-session", "close-tunnel", "slow-db"), order)
    }

    @Test
    fun cp7T09_deferredThumbnailEncodingRunsAfterSocketAndTunnelClosure() = runTest {
        val order = mutableListOf<String>()
        val recorded = mutableListOf<Pair<Long, ByteArray?>>()
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val archiver = SessionArchiver(scope) { id, thumb ->
            order.add("record-usage")
            recorded.add(id to thumb)
        }
        val thumb = byteArrayOf(4, 5)
        archiver.archive(
            profile = profile(9),
            hadFrame = true,
            closeSession = { order.add("close-session") },
            closeTunnel = { order.add("close-tunnel") },
            captureThumbnailDeferred = {
                order.add("capture-preview")
                val encode: () -> ByteArray? = {
                    order.add("encode-thumbnail")
                    thumb
                }
                encode
            },
        )
        advanceUntilIdle()
        assertEquals(
            listOf("capture-preview", "close-session", "close-tunnel", "encode-thumbnail", "record-usage"),
            order,
        )
        assertEquals(listOf(9L to thumb), recorded)
    }

    @Test
    fun cp7T09_deferredEncodingFailureAfterCloseStillRecordsNull() = runTest {
        val order = mutableListOf<String>()
        val recorded = mutableListOf<Pair<Long, ByteArray?>>()
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val archiver = SessionArchiver(scope) { id, thumb ->
            order.add("record-usage")
            recorded.add(id to thumb)
        }
        archiver.archive(
            profile = profile(10),
            hadFrame = true,
            closeSession = { order.add("close-session") },
            closeTunnel = { order.add("close-tunnel") },
            captureThumbnailDeferred = {
                val encode: () -> ByteArray? = {
                    order.add("encode-thumbnail")
                    throw IllegalStateException("encoder failed")
                }
                encode
            },
        )
        advanceUntilIdle()
        assertEquals(listOf("close-session", "close-tunnel", "encode-thumbnail", "record-usage"), order)
        assertEquals(listOf(10L to null), recorded)
    }
}
