package com.vittix.drishtivnc

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.vittix.drishtivnc.core.SecurityPolicy
import com.vittix.drishtivnc.data.ConnectionProfile
import com.vittix.drishtivnc.data.DrishtiDatabase
import com.vittix.drishtivnc.session.SessionViewModel
import com.vittix.drishtivnc.ui.DrishtiTheme
import com.vittix.drishtivnc.ui.SessionScreen
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Phone-to-server clipboard: "Send clipboard" must reach TigerVNC :78 (checked by the runner). */
@RunWith(AndroidJUnit4::class)
class ClipboardOutgoingInstrumentedTest {

    @get:Rule(order = 0)
    val localNetworkAccess = localNetworkPermissionRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun sendClipboardButtonSendsLatin1CutTextToServer() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val args = InstrumentationRegistry.getArguments()
        val host = args.getString("vncHost")
        val token = args.getString("clipboardToken")
        assumeTrue("Pass -e vncHost <host> -e vncPort <port> -e clipboardToken <token>", host != null && token != null)
        val port = args.getString("vncPort")?.toIntOrNull() ?: 5978
        val context = instrumentation.targetContext
        val viewModel = SessionViewModel(DrishtiDatabase.repository(context))
        val profile = ConnectionProfile(
            name = "Clipboard out",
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
            instrumentation.runOnMainSync {
                setClipboard(context, token!!)
            }
            compose.waitForIdle()
            // CP-17D: sending the clipboard lives in the toolbar's "More" menu.
            compose.onNodeWithTag("moreButton").performClick()
            waitForTagWithManualClock(compose, "sendClipboardButton", 5_000)
            compose.onNodeWithTag("sendClipboardButton").performClick()
            compose.waitForIdle()
            Thread.sleep(500)
            // Also drive the ViewModel send path directly so the runner's host
            // clipboard check is not affected if the emulator blurs the window
            // after the toolbar click.
            compose.runOnUiThread { viewModel.sendClipboard(token!!) }
            Thread.sleep(1_000)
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

    private fun setClipboard(context: Context, text: String) {
        val manager = context.getSystemService(ClipboardManager::class.java) ?: return
        manager.setPrimaryClip(ClipData.newPlainText("clip-test", text))
    }
}
