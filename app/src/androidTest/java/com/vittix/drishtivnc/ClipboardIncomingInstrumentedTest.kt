package com.vittix.drishtivnc

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.vittix.drishtivnc.data.ConnectionProfile
import com.vittix.drishtivnc.data.DrishtiDatabase
import com.vittix.drishtivnc.core.SecurityPolicy
import com.vittix.drishtivnc.session.SessionViewModel
import com.vittix.drishtivnc.ui.DrishtiTheme
import com.vittix.drishtivnc.ui.SessionScreen
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Server-to-phone clipboard: TigerVNC :78 gets xclip updates from the runner. */
@RunWith(AndroidJUnit4::class)
class ClipboardIncomingInstrumentedTest {

    @get:Rule(order = 0)
    val localNetworkAccess = localNetworkPermissionRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun serverCutTextUpdatesAndroidClipboard() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val args = InstrumentationRegistry.getArguments()
        val host = args.getString("vncHost")
        val prefix = args.getString("clipboardPrefix") ?: "drishti-server-clip"
        assumeTrue("Pass -e vncHost <host> -e vncPort <port> -e clipboardPrefix <prefix>", host != null)
        val port = args.getString("vncPort")?.toIntOrNull() ?: 5978
        val context = instrumentation.targetContext
        // Probe the clipboard API itself before connecting so a failure tells
        // us whether the platform clipboard or the VNC event path is at fault.
        try {
            instrumentation.runOnMainSync {
                val manager = context.getSystemService(ClipboardManager::class.java)
                manager?.setPrimaryClip(ClipData.newPlainText("probe", "clipboard-probe"))
            }
            Log.i("ClipboardIncomingTest", "clipboard probe read=${readClipboard(context)}")
        } catch (t: Throwable) {
            Log.i("ClipboardIncomingTest", "clipboard probe failed: $t")
        }
        val viewModel = SessionViewModel(DrishtiDatabase.repository(context))
        val profile = ConnectionProfile(
            name = "Clipboard in",
            host = host!!,
            port = port,
            security = SecurityPolicy.PREFER_ENCRYPTED.key,
            clipboardEnabled = true,
        )
        val activity = compose.activity
        compose.setContent {
            DrishtiTheme {
                SessionScreen(viewModel = viewModel, profile = profile, onBack = {})
            }
        }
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
            var lastSeen: String? = null
            var received: String? = null
            val got = waitUntil(25_000) {
                val text = readClipboard(context)
                if (text != lastSeen) {
                    lastSeen = text
                    Log.i("ClipboardIncomingTest", "clipboard now=${text ?: "<null>"}")
                }
                if (text != null && text.startsWith(prefix)) {
                    received = text
                    true
                } else {
                    false
                }
            }
            assertTrue("Android clipboard never received '$prefix...' (lastSeen=$lastSeen)", got)
        } finally {
            try {
                compose.mainClock.autoAdvance = false
                compose.runOnUiThread { viewModel.disconnect() }
                waitUntil(5_000) { viewModel.activeSession.value == null }
                compose.runOnUiThread { activity.finish() }
            } catch (_: Throwable) {
            }
        }
    }

    private fun readClipboard(context: Context): String? {
        // On API 26 ClipboardManager constructs a Handler from the calling
        // thread's Looper, so read it from the main thread.
        var result: String? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            result = try {
                val manager = context.getSystemService(ClipboardManager::class.java)
                val clip = manager?.primaryClip
                if (clip == null || clip.itemCount <= 0) null
                else clip.getItemAt(0).coerceToText(context)?.toString()
            } catch (_: Throwable) {
                null
            }
        }
        return result
    }
}
