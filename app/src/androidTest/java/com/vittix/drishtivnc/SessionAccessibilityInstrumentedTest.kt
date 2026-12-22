package com.vittix.drishtivnc

import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.vittix.drishtivnc.ui.DrishtiTheme
import com.vittix.drishtivnc.ui.SessionControl
import org.junit.Rule
import org.junit.Test

/**
 * CP-9 runtime accessibility checks for the shared session control. These run
 * on a device or emulator (DV-10); they compile as part of host verification.
 */
class SessionAccessibilityInstrumentedTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun hasRole(expected: Role) =
        SemanticsMatcher.expectValue(SemanticsProperties.Role, expected)

    @Test
    fun sharedControlExposesButtonRoleAndTouchTarget() {
        composeRule.setContent {
            DrishtiTheme {
                SessionControl(
                    onClick = {},
                    label = "Connect",
                    contentDescription = "Connect to server",
                    testTag = "ctl",
                )
            }
        }
        composeRule.onNodeWithTag("ctl")
            .assert(hasRole(Role.Button))
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun sharedControlAnnouncesContentDescription() {
        composeRule.setContent {
            DrishtiTheme {
                SessionControl(
                    onClick = {},
                    label = "Connect",
                    contentDescription = "Connect to server",
                    testTag = "ctl",
                )
            }
        }
        val node = composeRule.onNodeWithTag("ctl").fetchSemanticsNode()
        val description = node.config.getOrNull(SemanticsProperties.ContentDescription)
        org.junit.Assert.assertEquals(listOf("Connect to server"), description)
    }

    @Test
    fun toggleControlExposesToggleStateAndAction() {
        composeRule.setContent {
            DrishtiTheme {
                SessionControl(
                    onClick = {},
                    selected = false,
                    label = "Ctrl",
                    stateDescription = "Ctrl released",
                    testTag = "sticky",
                )
            }
        }
        val node = composeRule.onNodeWithTag("sticky").fetchSemanticsNode()
        org.junit.Assert.assertNotNull(node.config.getOrNull(SemanticsActions.OnClick))
        val state = node.config.getOrNull(SemanticsProperties.StateDescription)
        org.junit.Assert.assertEquals("Ctrl released", state)
    }

    @Test
    fun disabledControlDoesNotExposeClickAction() {
        composeRule.setContent {
            DrishtiTheme {
                SessionControl(
                    onClick = {},
                    enabled = false,
                    label = "Connect",
                    contentDescription = "Connect to server",
                    testTag = "ctl",
                )
            }
        }
        val node = composeRule.onNodeWithTag("ctl").fetchSemanticsNode()
        org.junit.Assert.assertNull(node.config.getOrNull(SemanticsActions.OnClick))
    }
}
