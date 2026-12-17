package com.vittix.drishtivnc

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.core.content.ContextCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import com.vittix.drishtivnc.data.ConnectionProfile
import com.vittix.drishtivnc.data.DrishtiDatabase
import com.vittix.drishtivnc.session.SessionViewModel
import com.vittix.drishtivnc.ui.DrishtiTheme
import com.vittix.drishtivnc.ui.SessionScreen
import java.util.regex.Pattern
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * API 37+ local-network permission denial flow. The runner script revokes
 * ACCESS_LOCAL_NETWORK from the installed app with `adb shell pm revoke`
 * before this pass (an app cannot revoke its own runtime permission without
 * killing the instrumentation process), then runs only this class with
 * `-e expectLocalNetworkDenied true`. Pressing "Continue" opens the system
 * permission dialog; UiAutomator presses "Don't allow", after which the
 * screen must show the denied explanation and the "Open settings" button.
 */
@RunWith(AndroidJUnit4::class)
class LocalNetworkPermissionUiTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun denyingLocalNetworkPermissionShowsErrorAndOpenSettingsButton() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(
            "Only Android 17+ (API $LOCAL_NETWORK_PERMISSION_SDK+) has ACCESS_LOCAL_NETWORK",
            Build.VERSION.SDK_INT >= LOCAL_NETWORK_PERMISSION_SDK,
        )
        assumeTrue(
            "Pass -e expectLocalNetworkDenied true after revoking ACCESS_LOCAL_NETWORK",
            args.getString("expectLocalNetworkDenied") == "true",
        )
        val context = instrumentation.targetContext
        assertEquals(
            "ACCESS_LOCAL_NETWORK must be revoked before this pass",
            PackageManager.PERMISSION_DENIED,
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_LOCAL_NETWORK),
        )

        val viewModel = SessionViewModel(DrishtiDatabase.repository(context))
        val profile = ConnectionProfile(name = "Permission test", host = "10.0.2.2", port = 5971)
        compose.setContent {
            DrishtiTheme {
                SessionScreen(viewModel = viewModel, profile = profile, onBack = {})
            }
        }

        // The first screen explains why local network access is needed.
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("allowLocalNetwork").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("allowLocalNetwork").performClick()

        // Press "Don't allow" in the system permission dialog.
        val device = UiDevice.getInstance(instrumentation)
        val deny = waitForDenyButton(device, 15_000)
        assertNotNull("system permission dialog did not show a Deny button", deny)
        deny!!.click()

        compose.waitUntil(15_000) {
            compose.onAllNodesWithTag("permissionDeniedText").fetchSemanticsNodes().isNotEmpty() &&
                compose.onAllNodesWithTag("openSettings").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("permissionDeniedText").assertIsDisplayed()
        compose.onNodeWithTag("openSettings").assertIsDisplayed()
        assertEquals(
            PackageManager.PERMISSION_DENIED,
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_LOCAL_NETWORK),
        )
    }

    private fun waitForDenyButton(device: UiDevice, timeoutMs: Long): UiObject2? {
        val denyByText = By.text(DENY_TEXT)
        val denyByResource = By.res(PATTERN_DENY_RESOURCE)
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < deadline) {
            val candidates = device.findObjects(denyByResource) + device.findObjects(denyByText)
            candidates.firstOrNull { it.isEnabled }?.let { return it }
            if (candidates.isNotEmpty()) return candidates.first()
            Thread.sleep(100)
        }
        return null
    }

    private companion object {
        val DENY_TEXT: Pattern =
            Pattern.compile("(?i).*((don['\u2019]?t|do not) allow|deny).*")
        val PATTERN_DENY_RESOURCE: Pattern =
            Pattern.compile(".*permission_deny_button.*")
    }
}
