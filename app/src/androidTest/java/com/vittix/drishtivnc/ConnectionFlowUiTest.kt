package com.vittix.drishtivnc

import android.Manifest
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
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
    val localNetworkAccess: GrantPermissionRule =
        if (Build.VERSION.SDK_INT >= LOCAL_NETWORK_PERMISSION_SDK) {
            GrantPermissionRule.grant(Manifest.permission.ACCESS_LOCAL_NETWORK)
        } else {
            GrantPermissionRule.grant()
        }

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
        compose.onNodeWithTag("saveProfile").performScrollTo().performClick()

        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("connectionItem-$profileName").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("connectionItem-$profileName").performClick()

        // TigerVNC uses VncAuth, so the connecting sheet asks for the password.
        compose.waitUntil(30_000) {
            compose.onAllNodesWithTag("passwordField").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("passwordField").performTextInput(password)
        compose.onNodeWithTag("passwordSubmit").performClick()

        // Running means the first full frame arrived and the toolbar appeared.
        compose.waitUntil(30_000) {
            compose.onAllNodesWithTag("sessionToolbar").fetchSemanticsNodes().isNotEmpty()
        }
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

        // Give the native thread a moment to flush the queued keys.
        Thread.sleep(500)

        compose.onNodeWithTag("disconnectButton").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("addProfile").fetchSemanticsNodes().isNotEmpty()
        }
    }

    private companion object {
        const val LOCAL_NETWORK_PERMISSION_SDK = 37
    }
}
