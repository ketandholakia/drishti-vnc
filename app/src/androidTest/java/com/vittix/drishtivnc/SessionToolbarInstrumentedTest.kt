package com.vittix.drishtivnc

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vittix.drishtivnc.core.KeySyms
import com.vittix.drishtivnc.input.TouchStyle
import com.vittix.drishtivnc.ui.DrishtiTheme
import com.vittix.drishtivnc.ui.ExtraKeysRow
import com.vittix.drishtivnc.ui.HeldModifiers
import com.vittix.drishtivnc.ui.KeyboardOrder
import com.vittix.drishtivnc.ui.ModifierKey
import com.vittix.drishtivnc.ui.ModifierKeys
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
                    touchStyle = TouchStyle.TOUCHPAD,
                    onKeyboard = { calls += "keyboard" },
                    onExtraKeys = { calls += "extra" },
                    onScroll = { calls += "scroll" },
                    onZoom = { calls += "zoom" },
                    onImmersive = { calls += "immersive" },
                    onTouchStyle = { calls += "style $it" },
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
            "touchStyleButton" to "style TOUCH",
            "cadButton" to "cad",
            "sendClipboardButton" to "clipboard",
        ).forEach { (tag, call) ->
            compose.onNodeWithTag("moreButton").performClick()
            compose.onNodeWithTag(tag).assertHeightIsAtLeast(48.dp).performClick()
            compose.waitForIdle()
            assertEquals(call, calls.last())
            assertTrue("menu must close after $call", !exists("sessionMenu"))
        }
        assertEquals(5, calls.size)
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
        val modifiers = ModifierKeys { keysym, down -> calls += "$keysym $down" }
        modifiers.toggleLock(ModifierKey.CTRL)
        calls.clear()
        compose.setContent { DrishtiTheme { HeldModifiers(modifiers) } }
        assertTrue(!exists("heldModifier-Alt") && !exists("heldModifier-Super"))
        compose.onNodeWithTag("heldModifier-Ctrl").performClick()
        assertEquals(listOf("${KeySyms.CONTROL_L} false"), calls)
    }

    @Test
    fun extraKeysHoldLockRepeatAndKeepTheirSize() {
        val modifiers = ModifierKeys { keysym, down -> calls += "$keysym $down" }
        compose.setContent {
            DrishtiTheme {
                Box(Modifier.requiredWidth(360.dp)) {
                    ExtraKeysRow(
                        modifiers = modifiers,
                        onKey = { calls += "key $it" },
                        onKeyRepeat = { calls += "repeat $it" },
                        onKeyRepeatEnd = { calls += "end" },
                    )
                }
            }
        }
        // Everything up to Page Up / Page Down fits a small phone without scrolling.
        listOf("Esc", "Tab", "Shift", "Home", "End", "PgUp", "Ctrl", "Alt", "Super", "PgDn").forEach {
            compose.onNodeWithTag("extraKey-$it", useUnmergedTree = true).assertIsDisplayed()
        }
        listOf("Left arrow", "Up arrow", "Down arrow", "Right arrow").forEach {
            compose.onNodeWithContentDescription(it)
                .assertIsDisplayed().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        }
        compose.onNodeWithTag("extraKey-Ctrl").performClick()
        assertEquals(setOf(ModifierKey.CTRL), modifiers.held)
        compose.onNodeWithTag("extraKey-Shift").performTouchInput { longClick() }
        assertEquals(setOf(ModifierKey.SHIFT), modifiers.locked)

        calls.clear()
        compose.onNodeWithContentDescription("Left arrow").performClick()
        assertEquals(listOf("key ${KeySyms.LEFT}"), calls)

        calls.clear()
        compose.onNodeWithContentDescription("Left arrow").performTouchInput { longClick(durationMillis = 1_000) }
        compose.waitForIdle()
        assertEquals("end", calls.last())
        assertTrue("too few repeats: $calls", calls.count { it == "repeat ${KeySyms.LEFT}" } >= 3)
        assertTrue("a repeat must not add a click: $calls", calls.none { it.startsWith("key") })

        calls.clear()
        compose.onNodeWithContentDescription("Left arrow").performClick()
        assertEquals(listOf("key ${KeySyms.LEFT}"), calls)
        compose.onNodeWithTag("extraKey-F12").performScrollTo().performClick()
        assertEquals("key ${KeySyms.F_KEYS[11]}", calls.last())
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

    @Test
    fun arrowKeysKeepTheirPlacesInRightToLeftLayouts() {
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                DrishtiTheme {
                    KeyboardOrder {
                        ExtraKeysRow(ModifierKeys { _, _ -> }, onKey = {}, onKeyRepeat = {}, onKeyRepeatEnd = {})
                    }
                }
            }
        }
        val left = compose.onNodeWithContentDescription("Left arrow").getUnclippedBoundsInRoot()
        val right = compose.onNodeWithContentDescription("Right arrow").getUnclippedBoundsInRoot()
        assertTrue("$left before $right", left.right <= right.left)
    }
}
