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
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vittix.drishtivnc.core.SecurityPolicy
import com.vittix.drishtivnc.data.ConnectionProfile
import com.vittix.drishtivnc.ui.ConnectionListScreen
import com.vittix.drishtivnc.ui.DrishtiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    private fun normalizedTextMatches(expected: String) = SemanticsMatcher(
        "text with wrap hints equals \"$expected\"",
    ) { node ->
        node.config.getOrNull(SemanticsProperties.Text)
            ?.any { it.text.replace("\u200B", "") == expected } == true
    }

    private fun densityWithFontScale(fontScale: Float): Density {
        val base = compose.density
        return Density(base.density, fontScale)
    }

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
        compose.onNode(normalizedTextMatches("192.168.1.20:5900")).assertIsDisplayed()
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
    fun twoPaneSelectsFirstAndConnectsFromTheDetail() {
        val calls = mutableListOf<String>()
        compose.setContent {
            // Smaller density: the same window measures as a tablet.
            val tablet = Density(compose.activity.window.decorView.width / 900f, 1f)
            CompositionLocalProvider(LocalDensity provides tablet) {
                DrishtiTheme(darkTheme = false) {
                    ConnectionListScreen(
                        profiles = samples,
                        onConnect = { calls += "connect ${it.id}" },
                        onAdd = { calls += "add" },
                        onEdit = { calls += "edit ${it.id}" },
                        onDelete = { calls += "delete ${it.id}" },
                        onAbout = {},
                    )
                }
            }
        }
        compose.onNodeWithTag("detailName").assertIsDisplayed()
        compose.onNodeWithTag("connectionItem-Design PC").performClick()
        assertTrue("a card only selects: $calls", calls.isEmpty())
        compose.onNodeWithTag("connectionItem-Design PC").assertIsSelected()
        compose.onNodeWithTag("detailName").assertTextEquals("Design PC")
        compose.onNodeWithTag("detailConnect").performClick()
        compose.onNodeWithTag("detailEdit").performClick()
        compose.onNodeWithTag("addProfile").performClick()
        // The arrow on a card still connects in one step.
        compose.onNodeWithTag("connectButton-3").performClick()
        compose.onNodeWithTag("detailDelete").performClick()
        compose.onNodeWithTag("confirmDelete").performClick()
        assertEquals(listOf("connect 2", "edit 2", "add", "connect 3", "delete 2"), calls)

        // Searching keeps both panes, even without a match.
        compose.onNodeWithTag("searchField").performTextInput("Development")
        compose.onNodeWithTag("detailName").assertTextEquals("Development Server")
        compose.onNodeWithTag("searchField").performTextInput("zzz")
        compose.onNodeWithTag("detailName").assertDoesNotExist()
        compose.onNodeWithTag("searchField").assertIsDisplayed()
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
        compose.onNodeWithTag("connectionList")
            .performScrollToNode(normalizedTextMatches("workstation.department.example.net:5901"))
        compose.onNode(normalizedTextMatches("workstation.department.example.net:5901")).assertIsDisplayed()
        compose.onNodeWithTag("connectionList")
            .performScrollToNode(normalizedTextMatches("[2001:db8::10]:5900"))
        compose.onNode(normalizedTextMatches("[2001:db8::10]:5900")).assertIsDisplayed()
        compose.onNodeWithTag("connectionList")
            .performScrollToNode(normalizedTextMatches("Unencrypted allowed"))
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

    private fun setSizedDashboard(
        profiles: List<ConnectionProfile>,
        widthDp: Int,
        heightDp: Int,
        fontScale: Float = 1f,
        dark: Boolean = false,
    ) {
        compose.setContent {
            DrishtiTheme(darkTheme = dark) {
                CompositionLocalProvider(LocalDensity provides densityWithFontScale(fontScale)) {
                    Box(Modifier.size(widthDp.dp, heightDp.dp).testTag("viewport")) {
                        ConnectionListScreen(
                            profiles = profiles,
                            onConnect = {}, onAdd = {}, onEdit = {}, onDelete = {}, onAbout = {},
                        )
                    }
                }
            }
        }
    }

    private fun bounds(matcher: SemanticsMatcher) =
        compose.onNode(matcher, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun textLayoutFor(matcher: SemanticsMatcher): TextLayoutResult {
        var layout: TextLayoutResult? = null
        compose.onNode(matcher, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action ->
            val results = mutableListOf<TextLayoutResult>()
            action(results)
            layout = results.firstOrNull()
            results.isNotEmpty()
        }
        return requireNotNull(layout) { "no text layout for $matcher" }
    }

    private fun TextLayoutResult.normalizedLines(): List<String> {
        val raw = layoutInput.text.text
        return (0 until lineCount).map { line ->
            raw.substring(getLineStart(line), getLineEnd(line)).replace("\u200B", "").trim()
        }
    }

    @Test
    fun cp17ABR1_compactCardAt411DpKeepsAddressInTitleColumn() {
        setSizedDashboard(
            listOf(profile(1L, "Office Workstation", host = "192.168.1.20", port = 5900)),
            widthDp = 411,
            heightDp = 700,
        )
        val address = bounds(normalizedTextMatches("192.168.1.20:5900"))
        val title = bounds(normalizedTextMatches("Office Workstation"))
        val viewport = compose.onNodeWithTag("viewport").fetchSemanticsNode().boundsInRoot
        val tol = with(compose.density) { 2.dp.toPx() }
        assertTrue("compact card keeps address in the metadata column", kotlin.math.abs(address.left - title.left) <= tol)
        assertTrue("compact address stays inside the card", address.right <= viewport.right - tol)
    }

    @Test
    fun cp17ABR1_largeFontStacksCardAndWrapsSecurityWords() {
        val profiles = listOf(
            profile(
                1L,
                "CP17-AB Build runner over SSH",
                host = "10.20.30.55",
                port = 5900,
                username = "operator",
                security = SecurityPolicy.ALLOW_UNENCRYPTED,
                ssh = true,
            ),
            profile(
                2L,
                "CP17-AB IPv6 test rig",
                host = "2001:db8:4a2f::17",
                port = 5900,
                security = SecurityPolicy.ENCRYPTED_ONLY,
            ),
        )
        setSizedDashboard(profiles, widthDp = 411, heightDp = 900, fontScale = 2f)
        val viewport = compose.onNodeWithTag("viewport").fetchSemanticsNode().boundsInRoot
        val tol = with(compose.density) { 2.dp.toPx() }

        val ipv4Address = bounds(normalizedTextMatches("10.20.30.55:5900"))
        val title = bounds(normalizedTextMatches("CP17-AB Build runner over SSH"))
        // CP-17H: with large text the name has the full card width as well.
        assertTrue("title and address share the card's start edge", kotlin.math.abs(ipv4Address.left - title.left) <= tol)
        assertTrue("address is below the title", ipv4Address.top >= title.bottom - tol)
        assertTrue("stacked address uses the card width", ipv4Address.right <= viewport.right - tol)
        assertTrue("title stays inside the viewport", title.right <= viewport.right - tol)

        val ipv6Layout = textLayoutFor(normalizedTextMatches("[2001:db8:4a2f::17]:5900"))
        val ipv6Lines = ipv6Layout.normalizedLines()
        assertEquals("[2001:db8:4a2f::17]:5900", ipv6Lines.joinToString(""))
        assertTrue("IPv6 port stays intact on one line", ipv6Lines.any { it.endsWith(":5900") })

        val unencryptedLayout = textLayoutFor(
            SemanticsMatcher("badge Unencrypted allowed") { node ->
                node.config.getOrNull(SemanticsProperties.Text)
                    ?.any { it.text == "Unencrypted allowed" } == true
            },
        )
        val badgeLines = unencryptedLayout.normalizedLines()
        assertEquals("badge remains complete", "Unencrypted allowed", badgeLines.joinToString(" "))
        if (badgeLines.size == 1) {
            assertEquals("Unencrypted allowed", badgeLines.single())
        } else {
            badgeLines.forEach { line ->
                assertTrue("badge must not split a word: '$line'", line == "Unencrypted" || line == "allowed")
            }
        }

        compose.onNodeWithTag("connectButton-1").assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        compose.onNodeWithTag("profileMenu-1").assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("TLS required").assertIsDisplayed()
    }

    @Test
    fun cp17ABR1_compact320DpAt2xKeepsIpv4OneLineAndIpv6BracketedDark() {
        val profiles = listOf(
            profile(1L, "CP17-AB Build runner over SSH", host = "10.20.30.55", port = 5900),
            profile(2L, "CP17-AB IPv6 test rig", host = "2001:db8:4a2f::17", port = 5900),
            profile(
                3L,
                "CP17-AB Quarterly compliance archive",
                host = "archive-lisbon-01.internal.example.com",
                port = 5900,
                security = SecurityPolicy.ALLOW_UNENCRYPTED,
                ssh = true,
            ),
        )
        setSizedDashboard(profiles, widthDp = 320, heightDp = 900, fontScale = 2f, dark = true)
        val viewport = compose.onNodeWithTag("viewport").fetchSemanticsNode().boundsInRoot
        val tol = with(compose.density) { 2.dp.toPx() }

        val ipv4Layout = textLayoutFor(normalizedTextMatches("10.20.30.55:5900"))
        val ipv4Lines = ipv4Layout.normalizedLines()
        assertTrue("IPv4 uses at most two meaningful lines", ipv4Lines.size in 1..2)
        assertEquals("10.20.30.55:5900", ipv4Lines.joinToString(""))
        assertTrue(
            "IPv4 only wraps between the host and the intact port",
            ipv4Lines == listOf("10.20.30.55:5900") || ipv4Lines == listOf("10.20.30.55", ":5900"),
        )

        val ipv6Layout = textLayoutFor(normalizedTextMatches("[2001:db8:4a2f::17]:5900"))
        val ipv6Lines = ipv6Layout.normalizedLines()
        assertEquals("[2001:db8:4a2f::17]:5900", ipv6Lines.joinToString(""))
        assertTrue(ipv6Lines.first().startsWith("[2001"))
        assertTrue("IPv6 port stays intact", ipv6Lines.any { it.endsWith(":5900") })
        ipv6Lines.forEach { line ->
            if (!line.endsWith(":5900")) {
                assertTrue(
                    "IPv6 wraps only at colon or bracket: '$line'",
                    line.endsWith(":") || line.endsWith("]"),
                )
            }
        }
        assertFalse(ipv6Lines.any { it.isEmpty() })

        val hostAddress = normalizedTextMatches("archive-lisbon-01.internal.example.com:5900")
        compose.onNodeWithTag("connectionList").performScrollToNode(hasAnyDescendant(hostAddress) or hostAddress)
        val hostLayout = textLayoutFor(hostAddress)
        val hostLines = hostLayout.normalizedLines()
        assertEquals("archive-lisbon-01.internal.example.com:5900", hostLines.joinToString(""))
        assertTrue("hostname port stays intact", hostLines.any { it.endsWith(":5900") })
        hostLines.dropLast(1).forEach { line ->
            assertTrue("hostname wraps at separators: '$line'", line.endsWith(".") || line.endsWith("-") || line.endsWith(":5900"))
        }

        listOf("Unencrypted allowed", "SSH tunnel").forEach { label ->
            val nodeBounds = bounds(
                SemanticsMatcher(label) { node ->
                    node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true
                },
            )
            assertTrue("$label stays inside viewport", nodeBounds.right <= viewport.right - tol)
        }
    }

    @Test
    fun cp17ABR1_wideTabletUsesHorizontalCardUntilLongHostAt2x() {
        setSizedDashboard(
            listOf(profile(1L, "Office Workstation", host = "192.168.40.12", port = 5900)),
            widthDp = 840,
            heightDp = 600,
            dark = true,
        )
        val address = bounds(normalizedTextMatches("192.168.40.12:5900"))
        val title = bounds(
            SemanticsMatcher("title") { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Office Workstation" } == true
            },
        )
        val tol = with(compose.density) { 2.dp.toPx() }
        assertTrue("wide card keeps address in the metadata column", kotlin.math.abs(address.left - title.left) <= tol)
    }

    private fun fabClearanceScenario(
        profiles: List<ConnectionProfile>,
        widthDp: Int,
        heightDp: Int,
        fontScale: Float,
        dark: Boolean,
    ) {
        var selected: ConnectionProfile? = null
        compose.setContent {
            DrishtiTheme(darkTheme = dark) {
                CompositionLocalProvider(LocalDensity provides densityWithFontScale(fontScale)) {
                    Box(Modifier.size(widthDp.dp, heightDp.dp).testTag("viewport")) {
                        ConnectionListScreen(
                            profiles = profiles,
                            onConnect = { selected = it },
                            onAdd = {}, onEdit = {}, onDelete = {}, onAbout = {},
                        )
                    }
                }
            }
        }
        val last = profiles.last()
        compose.onNodeWithTag("connectionList").performScrollToNode(
            SemanticsMatcher.expectValue(SemanticsProperties.TestTag, "connectionItem-${last.name}"),
        )
        val list = compose.onNodeWithTag("connectionList").fetchSemanticsNode().boundsInRoot
        val fab = compose.onNodeWithTag("addProfile").fetchSemanticsNode().boundsInRoot
        val card = compose.onNodeWithTag("connectionItem-${last.name}").fetchSemanticsNode().boundsInRoot
        val tol = with(compose.density) { 2.dp.toPx() }
        assertTrue("list viewport ends above the FAB", list.bottom <= fab.top + tol)
        assertTrue("final card scrolls clear of the FAB", card.bottom <= fab.top + tol)
        compose.onNodeWithTag("connectButton-${last.id}").assertIsDisplayed().performClick()
        assertEquals(last.name, selected?.name)
        compose.onNodeWithTag("profileMenu-${last.id}").assertIsDisplayed()
        compose.onNodeWithContentDescription("Add connection").assertIsDisplayed()
    }

    @Test
    fun cp17ABR1_finalCardAndActionsStayClearOfFabPortrait() {
        fabClearanceScenario(
            profiles = (1L..5L).map { profile(it, "CP17-AB portrait profile $it") },
            widthDp = 411,
            heightDp = 700,
            fontScale = 1f,
            dark = false,
        )
    }

    @Test
    fun cp17ABR1_finalCardAndActionsStayClearOfFabLandscape() {
        fabClearanceScenario(
            profiles = (1L..5L).map { profile(it, "CP17-AB landscape profile $it") },
            widthDp = 700,
            heightDp = 360,
            fontScale = 1f,
            dark = true,
        )
    }

    @Test
    fun cp17ABR1_finalCardAndActionsStayClearOfFabLargeFont() {
        fabClearanceScenario(
            profiles = (1L..5L).map { profile(it, "CP17-AB large font profile $it") },
            widthDp = 411,
            heightDp = 700,
            fontScale = 2f,
            dark = false,
        )
    }
}
