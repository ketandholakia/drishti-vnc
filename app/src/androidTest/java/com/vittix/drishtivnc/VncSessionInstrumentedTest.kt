package com.vittix.drishtivnc

import android.Manifest
import android.os.Build
import android.os.Debug
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.vittix.drishtivnc.core.VncConfig
import com.vittix.drishtivnc.core.VncEvent
import com.vittix.drishtivnc.core.VncSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Collections

/**
 * End-to-end test against a real VNC server. It is skipped unless the runner
 * is given a host, because CI has no display server:
 *
 *   adb shell am instrument -w \
 *     -e vncHost 10.0.2.2 -e vncPort 5900 -e vncPassword secret \
 *     com.vittix.drishtivnc.test/androidx.test.runner.AndroidJUnitRunner
 *
 * Run it on a device or emulator with the TigerVNC/x11vnc test server from
 * scripts/smoke-test.sh (or any server) reachable from the device.
 *
 * Android 17 (API 37) blocks local-network sockets until ACCESS_LOCAL_NETWORK
 * is granted. The app asks for it from the connection screen; the test grants
 * it directly because it drives [VncSession] without the UI.
 */
@RunWith(AndroidJUnit4::class)
class VncSessionInstrumentedTest {

    @get:Rule
    val localNetworkAccess: GrantPermissionRule =
        if (Build.VERSION.SDK_INT >= LOCAL_NETWORK_PERMISSION_SDK) {
            GrantPermissionRule.grant(Manifest.permission.ACCESS_LOCAL_NETWORK)
        } else {
            GrantPermissionRule.grant()
        }

    private val arguments get() = InstrumentationRegistry.getArguments()
    private val host: String? get() = arguments.getString("vncHost")
    private val port: Int get() = arguments.getString("vncPort")?.toIntOrNull() ?: 5900
    private val password: String get() = arguments.getString("vncPassword").orEmpty()

    @Test
    fun connectReceivesFirstFrameClicksAndDisconnects() = runBlocking {
        requireServer()
        val session = newSession()
        val events = Collections.synchronizedList(mutableListOf<VncEvent>())
        val collector = launch(Dispatchers.Default) { session.events.collect { events += it } }
        try {
            session.start()
            withTimeout(TIMEOUT_MS) { session.firstFrameReady.first { it } }
            assertTrue("desktop size must be known", session.width > 0 && session.height > 0)

            // Left press and release at a fixed point; this exercises the
            // Kotlin -> native command queue, not just the receive path.
            session.sendPointer(100, 100, BUTTON1)
            session.sendPointer(100, 100, 0)
            delay(250)

            session.close()
            withTimeout(TIMEOUT_MS) {
                while (true) {
                    val done = synchronized(events) { events.any { it is VncEvent.Disconnected } }
                    if (done) break
                    delay(25)
                }
            }

            val snapshot = synchronized(events) { events.toList() }
            assertTrue("Connected missing", snapshot.any { it is VncEvent.Connected })
            assertTrue("DesktopResized missing", snapshot.any { it is VncEvent.DesktopResized })
            assertTrue(
                "FramebufferUpdated missing",
                snapshot.any { it is VncEvent.FramebufferUpdated },
            )
            assertTrue(
                "unexpected error: ${snapshot.filterIsInstance<VncEvent.Error>()}",
                snapshot.none { it is VncEvent.Error },
            )
        } finally {
            session.close()
            collector.cancelAndJoin()
        }
    }

    @Test
    fun twentyReconnectsDoNotLeakThreadsOrNativeMemory() {
        requireServer()

        // One warm-up cycle so class loading and allocator growth are not
        // counted as a leak.
        cycle()
        settle()

        val threadsBefore = vncThreadCount()
        val allThreadsBefore = Thread.getAllStackTraces().size
        val nativeHeapBefore = Debug.getNativeHeapAllocatedSize()

        repeat(20) { cycle() }
        settle()

        assertEquals("native VNC threads left behind", threadsBefore, vncThreadCount())
        val allThreadsAfter = Thread.getAllStackTraces().size
        assertTrue(
            "JVM thread count grew from $allThreadsBefore to $allThreadsAfter",
            allThreadsAfter <= allThreadsBefore + 2,
        )

        val growth = Debug.getNativeHeapAllocatedSize() - nativeHeapBefore
        // One leaked 1920x1080 framebuffer would be ~8 MB; this catches it
        // while leaving room for allocator bookkeeping.
        assertTrue("native heap grew by $growth bytes", growth < 16L * 1024 * 1024)
    }

    private fun cycle() = runBlocking {
        val session = newSession()
        try {
            session.start()
            withTimeout(TIMEOUT_MS) { session.firstFrameReady.first { it } }
        } finally {
            session.close()
        }
    }

    private fun newSession(): VncSession {
        val chars = password.toCharArray()
        return VncSession(VncConfig(requireNotNull(host), port), { chars })
    }

    private fun requireServer() {
        assumeTrue(
            "Pass -e vncHost <host> [-e vncPort <port>] [-e vncPassword <pw>] to run",
            host != null,
        )
    }

    private fun settle() {
        repeat(3) {
            Runtime.getRuntime().gc()
            Thread.sleep(100)
        }
    }

    private fun vncThreadCount(): Int =
        Thread.getAllStackTraces().keys.count { it.name == "dvnc-rfb" }

    private companion object {
        const val TIMEOUT_MS = 30_000L
        const val BUTTON1 = 1
        const val LOCAL_NETWORK_PERMISSION_SDK = 37
    }
}
