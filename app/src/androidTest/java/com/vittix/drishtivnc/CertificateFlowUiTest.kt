package com.vittix.drishtivnc

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.vittix.drishtivnc.data.ConnectionProfile
import com.vittix.drishtivnc.data.DrishtiDatabase
import com.vittix.drishtivnc.session.SessionViewModel
import com.vittix.drishtivnc.ui.DrishtiTheme
import com.vittix.drishtivnc.ui.SessionScreen
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Certificate prompt against a self-signed X509Vnc server: the fingerprint on
 * screen is the server's, Cancel does not connect, and trusting continues to
 * the password prompt and the session. Skipped without vncHost.
 */
@RunWith(AndroidJUnit4::class)
class CertificateFlowUiTest {

    @get:Rule(order = 0)
    val localNetworkAccess = localNetworkPermissionRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun rejectThenTrustTheServerCertificate() {
        val args = InstrumentationRegistry.getArguments()
        val host = args.getString("vncHost")
        val fingerprint = args.getString("certFingerprint")
        assumeTrue("Pass -e vncHost <host> -e certFingerprint <AA:BB:..>", host != null && fingerprint != null)
        val profile = ConnectionProfile(
            name = "Certificate test",
            host = host!!,
            port = args.getString("vncPort")?.toIntOrNull() ?: 5975,
        )
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val viewModel = SessionViewModel(DrishtiDatabase.repository(context))
        compose.setContent {
            DrishtiTheme { SessionScreen(viewModel = viewModel, profile = profile, onBack = {}) }
        }
        compose.mainClock.autoAdvance = false
        try {
            waitForTagWithManualClock(compose, "certificatePrompt", 30_000)
            compose.onNodeWithTag("certificateFingerprint").assertContentDescriptionEquals(
                "SHA-256 fingerprint, ${fingerprint!!.replace(':', ' ')}",
            )
            compose.onNodeWithTag("rejectCertificate").performClick()
            waitForTagWithManualClock(compose, "connectionError", 30_000)

            compose.onNodeWithTag("retryButton").performClick()
            waitForTagWithManualClock(compose, "trustCertificate", 30_000)
            compose.onNodeWithTag("trustCertificate").performClick()
            waitForTagWithManualClock(compose, "passwordField", 30_000)
            compose.onNodeWithTag("passwordField").performTextInput(args.getString("vncPassword").orEmpty())
            compose.mainClock.advanceTimeBy(100)
            compose.onNodeWithTag("passwordField").performImeAction()
            waitForTagWithManualClock(compose, "sessionToolbar", 30_000)
        } finally {
            compose.runOnUiThread { viewModel.disconnect() }
            compose.mainClock.autoAdvance = true
        }
    }
}
