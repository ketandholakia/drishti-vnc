package com.vittix.drishtivnc

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vittix.drishtivnc.ui.DrishtiTheme
import com.vittix.drishtivnc.ui.HeldModifiers
import com.vittix.drishtivnc.ui.SessionToolbar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** CP-17D: toolbar variants, touch targets, containment and menu actions. No server needed. */
@RunWith(AndroidJUnit4::class)
class SessionToolbarInstrumentedTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val calls = mutableListOf<String>()
    private var width by mutableStateOf(380)

    private fun show() = compose.setContent {
        DrishtiTheme {
            Box(Modifier.requiredWidth(width.dp).testTag("container")) {
                SessionToolbar(
                    fitMode = true,
                    keyboardVisible = false,
                    extraKeysVisible = false,
                    scrollVisible = false,
                    immersive = false,
                    onKeyboard = { calls += "keyboard" },
                    onExtraKeys = { calls += "extra" },
                    onScroll = { calls += "scroll" },
                    onZoom = { calls += "zoom" },
                    onImmersive = { calls += "immersive" },
                    onCtrlAltDel = { calls += "cad" },
                    onSendClipboard = { calls += "clipboard" },
                    onDisconnect = { calls += "disconnect" },
                )
            }
        }
    }

    private fun exists(tag: String) =
        compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun controlsKeepTheirSizeAndStayInsideTheContainer() {
        show()
        for (w in listOf(200, 240, 255, 261, 312, 318, 362, 368, 380)) {
            compose.runOnUiThread { width = w }
            compose.waitForIdle()
            assertEquals("scroll direct at $w", w >= 365, exists("scrollButton"))
            assertEquals("fullscreen direct at $w", w >= 315, exists("immersiveButton"))
            val container = compose.onNodeWithTag("container").getUnclippedBoundsInRoot()
            DESCRIPTIONS.filter { (tag, _) -> exists(tag) }.forEach { (tag, description) ->
                val node = compose.onNodeWithContentDescription(description)
                node.assertIsDisplayed().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
                val bounds = node.getUnclippedBoundsInRoot()
                assertTrue(
                    "$tag outside the container at $w: $bounds in $container",
                    bounds.left >= container.left && bounds.right <= container.right,
                )
            }
        }
    }

    @Test
    fun narrowToolbarOffersEveryMissingActionInTheMenu() {
        show()
        compose.runOnUiThread { width = 280 }
        listOf(
            "immersiveButton" to "immersive",
            "scrollButton" to "scroll",
            "cadButton" to "cad",
            "sendClipboardButton" to "clipboard",
        ).forEach { (tag, call) ->
            compose.onNodeWithTag("moreButton").performClick()
            compose.onNodeWithTag(tag).assertHeightIsAtLeast(48.dp).performClick()
            compose.waitForIdle()
            assertEquals(call, calls.last())
            assertTrue("menu must close after $call", !exists("sessionMenu"))
        }
        assertEquals(4, calls.size)
    }

    @Test
    fun wideToolbarButtonsCallTheirActions() {
        show()
        DESCRIPTIONS.filter { it.first != "moreButton" }.forEach { (_, description) ->
            compose.onNodeWithContentDescription(description).performClick()
        }
        assertEquals(
            listOf("keyboard", "extra", "scroll", "zoom", "immersive", "disconnect"),
            calls,
        )
    }

    @Test
    fun onlyHeldModifiersAreShownAndTappingReleases() {
        compose.setContent {
            DrishtiTheme {
                HeldModifiers(
                    ctrlHeld = true,
                    altHeld = false,
                    superHeld = false,
                    onCtrl = { calls += "ctrl" },
                    onAlt = {},
                    onSuper = {},
                )
            }
        }
        assertTrue(!exists("heldModifier-Alt") && !exists("heldModifier-Super"))
        compose.onNodeWithTag("heldModifier-Ctrl").performClick()
        assertEquals(listOf("ctrl"), calls)
    }

    private companion object {
        val DESCRIPTIONS = listOf(
            "keyboardButton" to "Keyboard",
            "extraKeysButton" to "Extra keys",
            "scrollButton" to "Scroll controls",
            "zoomButton" to "Zoom to 100%",
            "immersiveButton" to "Enter fullscreen",
            "moreButton" to "More controls",
            "disconnectButton" to "Disconnect session",
        )
    }
}
