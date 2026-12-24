package com.vittix.drishtivnc.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * CP-17-A/B source contracts. Compose runtime semantics are covered by
 * ConnectionDashboardInstrumentedTest; these guard the design-system and
 * dashboard rules that can be checked without a device.
 */
class DashboardUiContractTest {

    private fun repoFile(relative: String): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val candidate = File(dir, relative)
            if (candidate.isFile) return candidate
            dir = dir.parentFile
        }
        error("Could not find $relative from ${File("").absolutePath}")
    }

    private fun ui(name: String): String =
        repoFile("app/src/main/java/com/vittix/drishtivnc/ui/$name").readText()

    private fun dashboard(): String = ui("ConnectionListScreen.kt")
    private fun components(): String = ui("DrishtiComponents.kt")
    private fun tokens(): String = ui("DrishtiTokens.kt")
    private fun theme(): String = ui("DrishtiTheme.kt")
    private fun strings(): String = repoFile("app/src/main/res/values/strings.xml").readText()

    @Test
    fun cp17A10_designSystemComponentsExist() {
        val source = components()
        listOf(
            "fun DrishtiIconButton",
            "fun DrishtiPrimaryButton",
            "fun DrishtiSecondaryButton",
            "fun DrishtiSwitch",
            "fun DrishtiBadge",
            "fun ConnectionThumbnail",
            "fun DrishtiSearchField",
            "fun DrishtiSectionHeader",
            "fun DrishtiEmptyState",
            "fun DrishtiLoadingState",
            "fun DrishtiErrorBanner",
        ).forEach { assertTrue("missing $it", source.contains(it)) }
        listOf("Add", "Search", "Close", "More", "Edit", "Delete", "Server", "Shield", "Lock", "Warn").forEach {
            assertTrue("missing icon $it", ui("DrishtiIcons.kt").contains("val $it:"))
        }
    }

    @Test
    fun cp17A11_interactiveComponentsKeep48dpTargets() {
        val source = components()
        assertTrue("icon button must be 48 dp", source.contains("size(48.dp)"))
        assertTrue("buttons need min 48 dp height", source.contains("heightIn(min = 48.dp)"))
        assertTrue("switch row must be 48 dp tall", source.contains("heightIn(min = 48.dp)"))
        assertTrue("switch keeps approved track width", source.contains("widthIn(min = 52.dp)"))
        // Every icon button takes a required contentDescription parameter.
        assertTrue(source.contains("contentDescription: String,"))
    }

    @Test
    fun cp17A12_themeExposesContainerRolesAndNoOneOffHexInComponents() {
        val themeSource = theme()
        listOf(
            "primaryContainer = Color(LightAppColors.primaryContainer)",
            "onPrimaryContainer = Color(LightAppColors.onPrimaryContainer)",
            "secondaryContainer = Color(DarkAppColors.secondaryContainer)",
            "onSecondaryContainer = Color(DarkAppColors.onSecondaryContainer)",
            "surfaceContainerHigh = Color(LightAppColors.surfaceContainerHigh)",
            "surfaceContainerHighest = Color(DarkAppColors.surfaceContainerHighest)",
            "outlineVariant = Color(LightAppColors.divider)",
            "errorContainer = Color(LightAppColors.errorContainer)",
            "onErrorContainer = Color(DarkAppColors.onErrorContainer)",
        ).forEach { assertTrue("theme missing $it", themeSource.contains(it)) }
        val hex = Regex("0x[0-9A-Fa-f]{8}")
        assertFalse("components must not hardcode colours", hex.containsMatchIn(components()))
        assertFalse("dashboard must not hardcode colours", hex.containsMatchIn(dashboard()))
        val tokenSource = tokens()
        listOf(
            "val primaryContainer: Int",
            "val onPrimaryContainer: Int",
            "val secondaryContainer: Int",
            "val onSecondaryContainer: Int",
            "val surfaceContainerHigh: Int",
            "val surfaceContainerHighest: Int",
            "val muted: Int",
            "val divider: Int",
            "val errorContainer: Int",
            "val onErrorContainer: Int",
            "val connectedContainer: Int",
            "val onConnectedContainer: Int",
            "val warningContainer: Int",
            "val onWarningContainer: Int",
            "object DrishtiElevation",
        ).forEach { assertTrue("token missing $it", tokenSource.contains(it)) }
    }

    @Test
    fun cp17B09_dashboardUsesStringResourcesForUserFacingText() {
        listOf(dashboard(), components()).forEach { source ->
            val literalText = Regex("""Text\(\s*"[^"]+""")
            assertFalse("hardcoded Text literal found", literalText.containsMatchIn(source))
            val literalContentDescription = Regex("""contentDescription\s*=\s*"[^"]+""")
            assertFalse("hardcoded contentDescription found", literalContentDescription.containsMatchIn(source))
        }
        listOf(
            "connection_title", "connection_search_placeholder", "connection_empty_title",
            "connection_empty_search_title", "connection_section_all", "connection_section_results",
            "connection_delete_title", "connection_delete_confirm", "connection_edit",
            "connection_delete", "connection_badge_tls_required", "connection_badge_unencrypted",
        ).forEach { name -> assertTrue("missing string $name", strings().contains("name=\"$name\"")) }
    }

    @Test
    fun cp17B10_dashboardPreservesNavigationAndActionTestTags() {
        val source = dashboard()
        listOf(
            "\"aboutButton\"",
            "\"searchField\"",
            "\"searchClear\"",
            "\"addProfile\"",
            "\"emptyState\"",
            "\"emptySearchState\"",
            "\"connectionList\"",
            "\"connectionItem-",
            "\"confirmDelete\"",
            "\"profileMenu-",
            "\"editProfile\"",
            "\"deleteProfile\"",
        ).forEach { tag -> assertTrue("missing test tag $tag", source.contains(tag)) }
        assertTrue("lazy keys keep both sections stable", source.contains("key = { \"recent-\${it.id}\" }"))
        assertTrue(source.contains("key = { \"all-\${it.id}\" }"))
    }

    @Test
    fun cp17B11_prototypeOnlyFeaturesAreNotImplemented() {
        listOf(dashboard(), components(), ui("ConnectionPresentation.kt")).forEach { source ->
            listOf("Favorite", "favorite", "DrishtiIcons.Star", "isFavorite", "toggleView", "viewMode", "GridIcon", "observeRecent")
                .forEach { token ->
                    assertFalse("prototype-only token $token must stay deferred", source.contains(token))
                }
        }
        // No nonfunctional controls: no filter button, no grid/list switch.
        assertFalse(dashboard().contains("Filter connections"))
        assertFalse(dashboard().contains("GridView"))
    }

    @Test
    fun cp17B12_noWebViewOrHtmlEmbedding() {
        listOf(dashboard(), components(), ui("DrishtiIcons.kt"), ui("ConnectionPresentation.kt")).forEach { source ->
            assertFalse(source.contains("WebView"))
            assertFalse(source.contains("android.webkit"))
            assertFalse(source.contains("webview"))
        }
    }

    @Test
    fun cp17B13_longHostnamesAndNamesAreNotEllipsized() {
        val source = dashboard()
        // Profile name may occupy two lines, four with large text; host address must never be capped or ellipsized.
        assertTrue(source.contains("maxLines = if (LocalDensity.current.fontScale > 1.15f) 4 else 2"))
        val addressBlock = Regex("""Text\(\s*text = ConnectionPresentation\.addressDisplay\(profile\),[\s\S]{0,400}?\)""")
            .find(source)?.value
        assertTrue("addressDisplay Text not found", addressBlock != null)
        assertFalse("address must wrap fully", addressBlock!!.contains("maxLines"))
        assertFalse("address must not ellipsize", addressBlock.contains("Ellipsis"))
        assertTrue("address uses monospace", addressBlock.contains("Monospace"))
    }

    @Test
    fun cp17B14_adaptiveContainerBehaviourIsUsed() {
        val source = dashboard()
        assertTrue(source.contains("BoxWithConstraints"))
        assertTrue(source.contains("ConnectionPresentation.cardLayout("))
        assertTrue(source.contains("fontScale = fontScale"))
        assertTrue(source.contains("addressLength = ConnectionPresentation.addressLine(profile).length"))
        assertTrue(source.contains("widthIn(min = 0.dp)"))
        assertTrue(source.contains("weight(1f)"))
        assertTrue(source.contains("WindowInsets.safeDrawing"))
        assertTrue(source.contains("imePadding()"))
        assertTrue(source.contains("dashboardGutterDp"))
        assertTrue(source.contains("rememberAdaptiveContentMaxWidth"))
    }

    @Test
    fun cp17ABR1_searchFieldCentersTypedTextInside48DpTarget() {
        val source = components()
        val field = Regex("""fun DrishtiSearchField\([\s\S]*?\n\}""").find(source)?.value
        assertTrue("DrishtiSearchField not found", field != null)
        assertTrue(
            "typed text must be centered via decorationBox within a 48 dp target",
            field!!.contains("decorationBox = { innerTextField ->") &&
                field.contains("contentAlignment = Alignment.CenterStart") &&
                field.contains("heightIn(min = 48.dp)"),
        )
    }

    @Test
    fun cp17ABR1_stackedCardKeepsConnectTargetBesideMetadata() {
        val source = dashboard()
        val stacked = Regex("""layout == ConnectionCardLayout\.STACKED[\s\S]*?else \{""")
            .find(source)?.value
        assertTrue("stacked card branch not found", stacked != null)
        assertTrue(
            "stacked address takes full width and the chevron shares only the short quality row",
            stacked!!.contains("ProfileAddress(profile, Modifier.fillMaxWidth())") &&
                stacked.contains("secondaryLine(profile)") &&
                stacked.contains("weight(1f)") &&
                !stacked.contains("horizontalArrangement = Arrangement.End"),
        )
        assertTrue(
            "list reserves FAB clearance unless the button sits beside it",
            Regex(
                """if \(!twoPane && AdaptiveLayout\.addButtonBesideList\(windowWidthDp\)\) \{\s*0\.dp\s*""" +
                    """\} else \{\s*ConnectionPresentation\.FAB_CLEARANCE_DP\.dp""",
            ).containsMatchIn(source),
        )
    }

    @Test
    fun cp17B15_loadingEmptyAndErrorStatesExist() {
        val source = dashboard()
        assertTrue(source.contains("DashboardBodyState.LOADING"))
        assertTrue(source.contains("DashboardBodyState.EMPTY"))
        assertTrue(source.contains("DashboardBodyState.EMPTY_SEARCH"))
        assertTrue(source.contains("DrishtiEmptyState("))
        assertTrue(source.contains("DrishtiLoadingState("))
        val componentsSource = components()
        assertTrue(componentsSource.contains("fun DrishtiErrorBanner("))
        assertTrue(componentsSource.contains("liveRegion = LiveRegionMode.Polite"))
        assertTrue(componentsSource.contains("onErrorContainer"))
    }
}
