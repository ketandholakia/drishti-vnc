package com.vittix.drishtivnc.ui

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * CP-9 source and token contract tests. Compose semantics cannot run in a plain
 * JVM test, so runtime accessibility behaviour is asserted by the
 * instrumentation suite; these tests guard the design-system foundation.
 */
class SessionUiContractTest {

    private fun repoFile(relative: String): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val candidate = File(dir, relative)
            if (candidate.isFile) return candidate
            dir = dir.parentFile
        }
        error("Could not find $relative from ${File("").absolutePath}")
    }

    // CP-10 split SessionScreen.kt into cohesive files; the contract covers
    // the whole session UI source set, not only one file.
    private fun sessionScreen(): String = listOf(
        "SessionScreen.kt",
        "SessionToolbar.kt",
        "ExtraKeys.kt",
        "SessionDialogs.kt",
        "SessionPlatform.kt",
    ).joinToString("\n") {
        repoFile("app/src/main/java/com/vittix/drishtivnc/ui/$it").readText()
    }

    private fun sessionControl(): String =
        repoFile("app/src/main/java/com/vittix/drishtivnc/ui/SessionControl.kt").readText()

    private fun stringsXml(): String =
        repoFile("app/src/main/res/values/strings.xml").readText()

    private fun styles(typography: Typography): List<Pair<String, TextStyle>> = listOf(
        "titleLarge" to typography.titleLarge,
        "titleMedium" to typography.titleMedium,
        "bodyLarge" to typography.bodyLarge,
        "bodyMedium" to typography.bodyMedium,
        "bodySmall" to typography.bodySmall,
        "labelLarge" to typography.labelLarge,
        "labelMedium" to typography.labelMedium,
        "labelSmall" to typography.labelSmall,
    )

    @Test
    fun cp9A01_typographyNeverDropsBelowTwelveSp() {
        styles(DrishtiTypography).forEach { (name, style) ->
            val size = style.fontSize.value
            assertTrue("$name fontSize $size sp is below 12 sp", size >= 12f)
            val lineHeight = style.lineHeight.value
            assertTrue("$name lineHeight $lineHeight is below fontSize $size", lineHeight >= size)
        }
    }

    @Test
    fun cp9A02_sharedControlMeetsMinimumTouchTarget() {
        assertTrue(SessionControlMinTarget.value >= 48f)
    }

    @Test
    fun cp9A03_sharedControlExposesButtonRoleAndSemantics() {
        val source = sessionControl()
        assertTrue(source.contains("Role.Button"))
        assertTrue(source.contains("contentDescription"))
        assertTrue(source.contains("stateDescription"))
        assertTrue(source.contains("SessionControlMinTarget"))
        assertTrue(source.contains("toggleable") || source.contains("clickable"))
        assertTrue(source.contains("disabledContent"))
        assertTrue(source.contains("focusIndicator"))
    }

    @Test
    fun cp9A04_sessionScreenUsesTokensInsteadOfHardcodedColors() {
        val source = sessionScreen()
        assertFalse(source.contains("Color(0x"))
        assertFalse(Regex("""\bColor\(\d""").containsMatchIn(source))
    }

    @Test
    fun cp9A05_sessionScreenUsesTypographyInsteadOfLiteralSp() {
        val source = sessionScreen()
        assertFalse(
            "SessionScreen must use DrishtiTypography, not literal sp sizes",
            Regex("""\b\d+(\.\d+)?\.sp\b""").containsMatchIn(source),
        )
    }

    @Test
    fun cp9A06_sessionScreenHasNoHardcodedUserFacingLiterals() {
        val source = sessionScreen()
        listOf("text = \"", "label = \"", "contentDescription = \"").forEach { needle ->
            assertFalse("hardcoded UI literal: $needle", source.contains(needle))
        }
    }

    @Test
    fun cp9A07_everyReferencedSessionStringExistsInResources() {
        val xml = stringsXml()
        val defined = Regex("""<string name="([^"]+)"""").findAll(xml).map { it.groupValues[1] }.toSet()
        val referenced = Regex("""R\.string\.([A-Za-z0-9_]+)""")
            .findAll(sessionScreen() + sessionControl())
            .map { it.groupValues[1] }
            .toSet()
        assertTrue("no string references found", referenced.isNotEmpty())
        val missing = referenced - defined
        assertTrue("missing string resources: $missing", missing.isEmpty())
    }

    @Test
    fun cp9A08_errorStateIsAnnouncedThroughALiveRegion() {
        val source = sessionScreen()
        assertTrue(source.contains("liveRegion = LiveRegionMode.Assertive") ||
            source.contains("liveRegion = LiveRegionMode.Polite"))
    }

    @Test
    fun cp9A09_sessionSurfaceProvidesSessionColorTokens() {
        val theme = repoFile("app/src/main/java/com/vittix/drishtivnc/ui/DrishtiTheme.kt").readText()
        assertTrue(theme.contains("LocalDrishtiSessionColors provides"))
        assertTrue(theme.contains("DrishtiTypography"))
        assertTrue(theme.contains("darkColorScheme("))
        assertTrue(theme.contains("lightColorScheme("))
    }

    @Test
    fun cp9A10_sharedControlDefaultsAreAccessible() {
        val source = sessionControl()
        assertTrue(source.contains("clickable"))
        assertTrue(source.contains("LocalIndication"))
        assertTrue(source.contains("border"))
        assertTrue(source.contains("clearAndSetSemantics"))
    }

    @Test
    fun cp9A11_sessionScreenRoutesToolbarAndExtraKeysThroughSharedControl() {
        val source = sessionScreen()
        val uses = Regex("""\bSessionControl\(""").findAll(source).count()
        assertTrue("expected shared control used by toolbar and extra keys, found $uses", uses >= 8)
        assertTrue(source.contains("extraKey-"))
        assertTrue(source.contains("StickyKey("))
    }

    @Test
    fun cp9A12_stringResourcesUsePositionalArgumentsWhereFormatted() {
        val xml = stringsXml()
        Regex("""<string name="([^"]+)"[^>]*>([^<]*)</string>""").findAll(xml).forEach { match ->
            val name = match.groupValues[1]
            val body = match.groupValues[2]
            val hasPlaceholder = body.contains("%s") || body.contains("%d") || body.contains("%1$")
            if (hasPlaceholder && (body.contains("%s") && !body.contains("%1\$s"))) {
                assertTrue("string $name mixes non-positional placeholders", false)
            }
        }
    }
}
