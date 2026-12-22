package com.vittix.drishtivnc

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vittix.drishtivnc.core.SecurityPolicy
import com.vittix.drishtivnc.data.ConnectionProfile
import com.vittix.drishtivnc.ui.ConnectionListScreen
import com.vittix.drishtivnc.ui.DrishtiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ConnectionDashboardInstrumentedTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun profile(
        id: Long,
        name: String,
        host: String = "192.168.1.20",
        port: Int = 5900,
        username: String = "operator",
        security: SecurityPolicy = SecurityPolicy.PREFER_ENCRYPTED,
        ssh: Boolean = false,
    ) = ConnectionProfile(
        id = id,
        name = name,
        host = host,
        port = port,
        username = username,
        security = security.key,
        sshEnabled = ssh,
    )

    private val samples = listOf(
        profile(1L, "Office Workstation"),
        profile(2L, "Design PC", host = "10.0.0.42", port = 5901, security = SecurityPolicy.ENCRYPTED_ONLY),
        profile(3L, "Development Server", host = "192.168.1.30", port = 5900, ssh = true),
    )

    @Test
    fun dashboardRendersProfilesBadgesAndSelectsConnection() {
        var selected: ConnectionProfile? = null
        compose.setContent {
            DrishtiTheme(darkTheme = false) {
                ConnectionListScreen(
                    profiles = samples,
                    onConnect = { selected = it },
                    onAdd = {},
                    onEdit = {},
                    onDelete = {},
                    onAbout = {},
                )
            }
        }
        compose.onNodeWithText("Connections").assertIsDisplayed()
        compose.onNodeWithText("Office Workstation").assertIsDisplayed()
        compose.onNodeWithText("192.168.1.20:5900").assertIsDisplayed()
        compose.onAllNodesWithText("TLS preferred").assertCountEquals(2)
        compose.onAllNodesWithText("TLS required").assertCountEquals(1)
        compose.onNodeWithText("Unencrypted allowed").assertDoesNotExist()
        compose.onNodeWithTag("addProfile").assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        compose.onNodeWithContentDescription("About Drishti VNC").assertIsDisplayed()

        compose.onNodeWithTag("connectionItem-Office Workstation").performClick()
        assertEquals("Office Workstation", selected?.name)
    }

    @Test
    fun searchFiltersConnectionsAndShowsEmptyAndClearStates() {
        compose.setContent {
            DrishtiTheme(darkTheme = false) {
                ConnectionListScreen(
                    profiles = samples,
                    onConnect = {}, onAdd = {}, onEdit = {}, onDelete = {}, onAbout = {},
                )
            }
        }
        compose.onNodeWithTag("searchField").assert(hasSetTextAction())
        compose.onNodeWithTag("searchField").performTextInput("design")
        compose.onNodeWithText("Design PC").assertIsDisplayed()
        compose.onNodeWithText("Office Workstation").assertDoesNotExist()
        compose.onNodeWithText("Results · 1").assertIsDisplayed()

        compose.onNodeWithTag("searchField").performTextInput("zzz")
        compose.onNodeWithTag("emptySearchState").assertIsDisplayed()
        compose.onNodeWithTag("clearSearch").performClick()
        compose.onNodeWithText("Office Workstation").assertIsDisplayed()
        compose.onNodeWithText("Design PC").assertIsDisplayed()
    }

    @Test
    fun profileActionsMenuEditsAndDeletesWithConfirmation() {
        var edited: Long? = null
        var deleted: Long? = null
        compose.setContent {
            DrishtiTheme(darkTheme = false) {
                ConnectionListScreen(
                    profiles = samples,
                    onConnect = {},
                    onAdd = {},
                    onEdit = { edited = it.id },
                    onDelete = { deleted = it.id },
                    onAbout = {},
                )
            }
        }
        compose.onNodeWithTag("profileMenu-1").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        compose.onNodeWithTag("profileMenu-1").performClick()
        compose.onNodeWithTag("editProfile").assertIsDisplayed().performClick()
        assertEquals(1L, edited)

        compose.onNodeWithTag("profileMenu-1").performClick()
        compose.onNodeWithTag("deleteProfile").assertIsDisplayed().performClick()
        compose.onNodeWithTag("confirmDelete").assertIsDisplayed()
        compose.onNodeWithTag("confirmDelete").performClick()
        assertEquals(1L, deleted)
    }

    @Test
    fun emptyProfilesShowNextStepAndLoadingShowsSkeleton() {
        var added = 0
        compose.setContent {
            DrishtiTheme(darkTheme = true) {
                ConnectionListScreen(
                    profiles = emptyList(),
                    onConnect = {}, onAdd = { added++ }, onEdit = {}, onDelete = {}, onAbout = {},
                )
            }
        }
        compose.onNodeWithTag("emptyState").assertIsDisplayed()
        compose.onNodeWithText("No connections yet").assertIsDisplayed()
        compose.onNodeWithTag("emptyAddProfile").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithTag("emptyAddProfile").performClick()
        assertEquals(1, added)
    }

    @Test
    fun loadingStateIsAnnouncedAndHidesActions() {
        compose.setContent {
            DrishtiTheme(darkTheme = false) {
                ConnectionListScreen(
                    profiles = emptyList(),
                    loading = true,
                    onConnect = {}, onAdd = {}, onEdit = {}, onDelete = {}, onAbout = {},
                )
            }
        }
        compose.onNodeWithContentDescription("Loading connections").assertIsDisplayed()
        compose.onNodeWithTag("addProfile").assertDoesNotExist()
        compose.onNodeWithTag("emptyState").assertDoesNotExist()
    }

    @Test
    fun longNamesHostnamesAndIpv6RenderAt320DpAnd2xFontScale() {
        val longProfiles = listOf(
            profile(10L, "Production Design Workstation 01", host = "workstation.department.example.net", port = 5901),
            profile(11L, "IPv6 Lab", host = "2001:db8::10", port = 5900, security = SecurityPolicy.ALLOW_UNENCRYPTED),
        )
        compose.setContent {
            val density = LocalDensity.current
            DrishtiTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                    Box(Modifier.size(320.dp, 640.dp).testTag("viewport320")) {
                        ConnectionListScreen(
                            profiles = longProfiles,
                            onConnect = {}, onAdd = {}, onEdit = {}, onDelete = {}, onAbout = {},
                        )
                    }
                }
            }
        }
        compose.onNodeWithText("Production Design Workstation 01").assertIsDisplayed()
        compose.onNodeWithText("workstation.department.example.net:5901").assertIsDisplayed()
        compose.onNodeWithText("[2001:db8::10]:5900").assertIsDisplayed()
        compose.onNodeWithText("Unencrypted allowed").assertIsDisplayed()
        val rootWidth = compose.onRoot().fetchSemanticsNode().boundsInRoot.width
        val nameRight = compose.onNodeWithText("Production Design Workstation 01")
            .fetchSemanticsNode().boundsInRoot.right
        assertTrue("name node extends past root", nameRight <= rootWidth + 1f)
        compose.onNodeWithTag("aboutButton").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun compactAndExpandedContainersExpose48DpTargetsAndSemantics() {
        compose.setContent {
            DrishtiTheme(darkTheme = false) {
                Box(Modifier.size(320.dp, 640.dp)) {
                    ConnectionListScreen(
                        profiles = samples,
                        onConnect = {}, onAdd = {}, onEdit = {}, onDelete = {}, onAbout = {},
                    )
                }
            }
        }
        compose.onNodeWithTag("connectButton-1").assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        compose.onNodeWithContentDescription("Connect to Office Workstation").assertIsDisplayed()
        compose.onNodeWithContentDescription("More actions for Office Workstation").assertIsDisplayed()
        compose.onNodeWithContentDescription("Add connection").assertIsDisplayed()
    }

    @Test
    fun expandedTabletWidthKeepsSingleReadableColumnWithTargets() {
        compose.setContent {
            DrishtiTheme(darkTheme = true) {
                Box(Modifier.size(840.dp, 600.dp)) {
                    ConnectionListScreen(
                        profiles = samples,
                        onConnect = {}, onAdd = {}, onEdit = {}, onDelete = {}, onAbout = {},
                    )
                }
            }
        }
        compose.onNodeWithText("Office Workstation").assertIsDisplayed()
        compose.onNodeWithTag("searchField").assertIsDisplayed()
        compose.onNodeWithTag("connectButton-2").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
    }
}
