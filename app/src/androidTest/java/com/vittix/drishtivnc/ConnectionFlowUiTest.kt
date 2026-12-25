package com.vittix.drishtivnc

import android.util.Log
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Compose UI smoke test: add a profile, connect to the TigerVNC server from
 * the instrumentation arguments, wait for the first frame (the session
 * toolbar only exists in the Running state), type a few keys through the IME
 * field, try the extra-keys row and disconnect. Skipped without vncHost.
 */
@RunWith(AndroidJUnit4::class)
class ConnectionFlowUiTest {

    @get:Rule(order = 0)
    val localNetworkAccess = localNetworkPermissionRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun addProfileConnectTypeKeysAndDisconnect() {
        val args = InstrumentationRegistry.getArguments()
        val host = args.getString("vncHost")
        assumeTrue("Pass -e vncHost <host> -e vncPort <port> -e vncPassword <pw>", host != null)
        val port = args.getString("vncPort")?.toIntOrNull() ?: 5900
        val password = args.getString("vncPassword").orEmpty()
        val profileName = "UI Test ${System.currentTimeMillis() % 100000}"

        compose.onNodeWithTag("addProfile").performClick()
        compose.onNodeWithTag("profileName").performTextInput(profileName)
        compose.onNodeWithTag("profileHost").performTextInput(host!!)
        compose.onNodeWithTag("profilePort").performTextClearance()
        compose.onNodeWithTag("profilePort").performTextInput(port.toString())
        compose.onNodeWithTag("saveProfile").performClick()

        // The list is lazy and sorted by name, so with other saved profiles the
        // new row may not be composed until it is scrolled into view.
        compose.waitUntil(10_000) {
            runCatching {
                compose.onNodeWithTag("connectionList")
                    .performScrollToNode(hasTestTag("connectionItem-$profileName"))
            }.isSuccess
        }
        // The connecting sheet shows an indeterminate progress indicator.
        // Turn off auto-advance so Compose's idle wait does not chase that
        // infinite animation; advance frames by hand while the sheet is shown.
        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithTag("connectionItem-$profileName").performClick()

            // The test server is unencrypted and the profile policy prefers
            // encryption, so the app asks for explicit consent first.
            waitForTagWithManualClock(compose, "transportConsentContinue", 30_000)
            compose.onNodeWithTag("transportConsentContinue").performClick()
            compose.mainClock.advanceTimeBy(100)

            // TigerVNC uses VncAuth, so the connecting sheet asks for the password.
            waitForTagWithManualClock(compose, "passwordField", 30_000)
            compose.onNodeWithTag("passwordField").performTextInput(password)
            // Let the text field recompose with the password before clicking.
            compose.mainClock.advanceTimeBy(100)
            // The keyboard may still be sliding in and moving the sheet, so a tap
            // can miss the button. Tap again only while it is still enabled; an
            // accepted tap disables it.
            var taps = 0
            compose.waitUntil(10_000) {
                val pending = compose
                    .onAllNodes(hasTestTag("passwordSubmit") and isEnabled())
                    .fetchSemanticsNodes().isNotEmpty()
                if (pending) {
                    runCatching { compose.onNodeWithTag("passwordSubmit").performClick() }
                    taps++
                    compose.mainClock.advanceTimeBy(200)
                }
                !pending
            }
            Log.i("ConnectionFlowUiTest", "password submit taps=$taps")

            // Running means the first full frame arrived and the toolbar appeared.
            waitForTagWithManualClock(compose, "sessionToolbar", 30_000)
        } finally {
            compose.mainClock.autoAdvance = true
        }
        compose.waitForIdle()
        compose.onNodeWithTag("unencryptedNotice").assertIsDisplayed()

        compose.onNodeWithTag("keyboardButton").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("imeField").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("imeField").performClick()
        compose.onNodeWithTag("imeField").performTextInput("abc1")
        compose.waitForIdle()

        compose.onNodeWithTag("extraKeysButton").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("extraKeysRow").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("extraKey-Esc").assertIsDisplayed()

        // Ctrl for one key, then a held arrow, then a capital typed with Shift.
        // The host's key log shows what the server received.
        compose.onNodeWithTag("extraKey-Ctrl").performClick()
        compose.onNodeWithContentDescription("Left arrow").performClick()
        compose.onNodeWithContentDescription("Right arrow")
            .performTouchInput { longClick(durationMillis = 900) }
        compose.onNodeWithTag("extraKey-Shift").performClick()
        compose.onNodeWithTag("imeField").performTextInput("z")
        compose.waitForIdle()

        // The scroll toggle is in the toolbar, or in its menu on a narrow screen.
        tapScrollButton()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("scrollStrip").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("scrollDown").assertIsDisplayed()
        tapScrollButton()

        // Give the native thread a moment to flush the queued keys.
        Thread.sleep(500)

        // Both ways out ask first, and staying keeps the session.
        compose.onNodeWithTag("disconnectButton").performClick()
        compose.onNodeWithTag("stayConnected").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("confirmDisconnect").fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithTag("sessionToolbar").assertIsDisplayed()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("confirmDisconnect").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("confirmDisconnect").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("addProfile").fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun tapScrollButton() {
        if (compose.onAllNodesWithTag("scrollButton").fetchSemanticsNodes().isEmpty()) {
            compose.onNodeWithTag("moreButton").performClick()
        }
        compose.onNodeWithTag("scrollButton").performClick()
        compose.waitForIdle()
    }
}
