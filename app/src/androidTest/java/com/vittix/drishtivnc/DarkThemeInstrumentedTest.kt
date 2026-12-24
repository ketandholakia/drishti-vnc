package com.vittix.drishtivnc

import android.app.UiModeManager
import android.content.res.Configuration
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The whole window is dark in dark mode, and icons without a color of their own are visible. */
@RunWith(AndroidJUnit4::class)
class DarkThemeInstrumentedTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun darkMode(on: Boolean) {
        compose.activityRule.scenario.onActivity {
            it.getSystemService(UiModeManager::class.java).setApplicationNightMode(
                if (on) UiModeManager.MODE_NIGHT_YES else UiModeManager.MODE_NIGHT_AUTO,
            )
        }
    }

    private fun ImageBitmap.luminances(): List<Float> = toPixelMap().let { map ->
        (0 until height step 3).flatMap { y -> (0 until width step 3).map { x -> map[x, y].luminance() } }
    }

    private fun check(screen: String, button: String) {
        compose.waitForIdle()
        val window = compose.onNode(isRoot()).captureToImage()
        val map = window.toPixelMap()
        // Top and bottom edge: behind the system bars.
        for (y in listOf(1, window.height - 2)) {
            assertTrue("$screen: light strip at $y", map[2, y].luminance() < 0.1f)
        }
        val icon = compose.onNodeWithTag(button).captureToImage().luminances()
        assertTrue("$screen: icon not visible", icon.max() > 0.5f && icon.min() < 0.1f)
    }

    @Test
    fun aboutAndEditorAreDark() {
        assumeTrue("needs an app-level night mode", Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
        try {
            darkMode(true)
            compose.waitUntil(10_000) {
                var night = 0
                compose.activityRule.scenario.onActivity {
                    night = it.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                }
                night == Configuration.UI_MODE_NIGHT_YES &&
                    compose.onAllNodesWithTag("addProfile").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithContentDescription("About Drishti VNC").performClick()
            check("about", "aboutBack")
            compose.onNodeWithTag("aboutBack").performClick()
            compose.onNodeWithTag("addProfile").performClick()
            check("editor", "profileBack")
        } finally {
            darkMode(false)
        }
    }
}
