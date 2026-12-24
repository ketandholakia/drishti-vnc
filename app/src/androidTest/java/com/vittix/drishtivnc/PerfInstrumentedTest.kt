package com.vittix.drishtivnc

import android.os.SystemClock
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.vittix.drishtivnc.data.ConnectionProfile
import com.vittix.drishtivnc.data.DrishtiDatabase
import com.vittix.drishtivnc.data.QualityPreset
import com.vittix.drishtivnc.session.SessionViewModel
import com.vittix.drishtivnc.ui.DrishtiTheme
import com.vittix.drishtivnc.ui.RemoteSurfaceView
import com.vittix.drishtivnc.ui.SessionScreen
import java.util.Locale
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters

/**
 * 30-second real-encoding performance baseline: connects to the TigerVNC
 * server showing a busy 1920x1080 slideshow, once forcing Tight and then
 * forcing ZRLE through SessionViewModel's encodings override. The renderer
 * logs `DrishtiPerf frame=<n> update_to_screen=<ms> fps=<fps>`; the test
 * brackets the measured window with `PERF_START`/`PERF_END` markers under the
 * same tag, and scripts/perf-summary.py turns the captured logcat into a
 * median / 95th-percentile / fps summary in the job log.
 *
 * Skipped without vncHost/vncPort; the CI perf server uses None auth.
 */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class PerfInstrumentedTest {

    @get:Rule(order = 0)
    val localNetworkAccess = localNetworkPermissionRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun tight() = runPerf("tight")

    @Test
    fun zrle() = runPerf("zrle")

    private fun runPerf(encoding: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val args = InstrumentationRegistry.getArguments()
        val host = args.getString("vncHost")
        assumeTrue("Pass -e vncHost <host> -e vncPort <port>", host != null)
        val port = args.getString("vncPort")?.toIntOrNull() ?: 5900
        val context = instrumentation.targetContext
        // Balanced is the app's default preset (Tight JPEG quality 6 / zlib 5).
        val viewModel = SessionViewModel(
            DrishtiDatabase.repository(context),
            encodings = encoding,
        )
        val profile = ConnectionProfile(
            name = "Perf $encoding",
            host = host!!,
            port = port,
            quality = QualityPreset.BALANCED.key,
        )
        val activity = compose.activity
        compose.setContent {
            DrishtiTheme {
                SessionScreen(viewModel = viewModel, profile = profile, onBack = {})
            }
        }
        var view: RemoteSurfaceView? = null
        try {
            compose.mainClock.autoAdvance = false
            try {
                // The test server is unencrypted and the profile policy prefers
                // encryption, so the app asks for explicit consent first.
                waitForTagWithManualClock(compose, "transportConsentContinue", 30_000)
                compose.onNodeWithTag("transportConsentContinue").performClick()
                compose.mainClock.advanceTimeBy(100)
                waitForTagWithManualClock(compose, "sessionToolbar", 30_000)
            } finally {
                compose.mainClock.autoAdvance = true
            }
            compose.waitForIdle()
            awaitCondition(5_000) {
                if (view == null) {
                    view = findRemoteSurfaceView(activity.window.decorView)
                }
                val v = view
                v != null && v.width > 0 && v.height > 0 && v.holder.surface.isValid &&
                    v.transformSnapshot().viewWidth > 0
            }
            val surface = view
            assertNotNull("RemoteSurfaceView not found", surface)

            val baselineFrames = surface!!.renderedFrameCount
            val startNanos = System.nanoTime()
            Log.i(TAG, "PERF_START encoding=$encoding")
            try {
                Thread.sleep(PERF_DURATION_MS)
            } finally {
                Log.i(TAG, "PERF_END encoding=$encoding")
            }
            val elapsedSec = (System.nanoTime() - startNanos) / 1_000_000_000.0
            val frames = surface.renderedFrameCount - baselineFrames
            Log.i(
                TAG,
                String.format(
                    Locale.US,
                    "PERF_TEST encoding=%s frames=%d elapsed=%.2fs view=%dx%d",
                    encoding, frames, elapsedSec, surface.width, surface.height,
                ),
            )
            assertTrue(
                "no frames rendered during the $encoding perf window " +
                    "(is the perf server showing a changing slideshow?)",
                frames > 0,
            )
        } finally {
            try {
                compose.mainClock.autoAdvance = false
                compose.runOnUiThread {
                    viewModel.disconnect()
                    activity.finish()
                }
                awaitCondition(5_000) { viewModel.activeSession.value == null }
                Thread.sleep(500)
            } catch (_: Throwable) {
            }
        }
    }

    private fun awaitCondition(timeoutMs: Long, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (!condition()) {
            if (SystemClock.uptimeMillis() >= deadline) return
            Thread.sleep(20)
        }
    }

    private companion object {
        const val TAG = "DrishtiPerf"
        const val PERF_DURATION_MS = 30_000L
    }
}
