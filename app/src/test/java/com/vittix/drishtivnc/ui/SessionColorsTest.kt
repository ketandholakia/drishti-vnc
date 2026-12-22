package com.vittix.drishtivnc.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * CP-9 contract tests for the shared session color tokens.
 *
 * Every token pair that renders text or an icon must reach WCAG 2.2 AA
 * contrast (>= 4.5:1 for normal text, >= 3:1 for non-text indicators).
 */
class SessionColorsTest {

    private fun pairs(colors: DrishtiSessionColors): List<Pair<String, Pair<Int, Int>>> = listOf(
        "toolbarContent on toolbarSurface" to (colors.toolbarContent to colors.toolbarSurface),
        "toolbarContentMuted on toolbarSurface" to (colors.toolbarContentMuted to colors.toolbarSurface),
        "onPrimaryAction on primaryAction" to (colors.onPrimaryAction to colors.primaryAction),
        "onSecondaryAction on secondaryAction" to (colors.onSecondaryAction to colors.secondaryAction),
        "onActiveModifier on activeModifier" to (colors.onActiveModifier to colors.activeModifier),
        "onDestructiveAction on destructiveAction" to (colors.onDestructiveAction to colors.destructiveAction),
        "connectionProgress on toolbarSurface" to (colors.connectionProgress to colors.toolbarSurface),
        "connectedState on toolbarSurface" to (colors.connectedState to colors.toolbarSurface),
        "warningState on toolbarSurface" to (colors.warningState to colors.toolbarSurface),
        "errorState on toolbarSurface" to (colors.errorState to colors.toolbarSurface),
        "disabledContent on disabledControl" to (colors.disabledContent to colors.disabledControl),
    )

    private fun overlayPairs(colors: DrishtiSessionColors): List<Pair<String, Pair<Int, Int>>> = listOf(
        "overlayContent on overlayScrim" to (colors.overlayContent to colors.overlayScrim),
        "overlayContentMuted on overlayScrim" to (colors.overlayContentMuted to colors.overlayScrim),
        "securityIndicator on overlayScrim" to (colors.securityIndicator to colors.overlayScrim),
        "securityWarning on overlayScrim" to (colors.securityWarning to colors.overlayScrim),
        "securityPending on overlayScrim" to (colors.securityPending to colors.overlayScrim),
    )

    private fun assertAccessible(pairs: List<Pair<String, Pair<Int, Int>>>, minimum: Double) {
        pairs.forEach { (name, colors) ->
            val (fg, bg) = colors
            val ratio = Contrast.ratio(fg, bg)
            assertTrue(
                "$name contrast %.2f is below %.2f".format(ratio, minimum),
                ratio >= minimum,
            )
        }
    }

    private fun assertReadable(pairs: List<Pair<String, Pair<Int, Int>>>) {
        pairs.forEach { (_, colors) ->
            val (fg, bg) = colors
            assertTrue("foreground must be opaque", Contrast.isOpaque(fg))
            assertTrue("background must be opaque", Contrast.isOpaque(bg))
            assertEquals("alpha compositing must not change opaque pairs", fg, Contrast.composite(fg, bg))
        }
    }

    @Test
    fun cp9S01_lightThemeTextPairsMeetWcagAA() {
        assertAccessible(pairs(LightSessionColors), 4.5)
    }

    @Test
    fun cp9S02_darkThemeTextPairsMeetWcagAA() {
        assertAccessible(pairs(DarkSessionColors), 4.5)
    }

    @Test
    fun cp9S03_lightThemeOverlayPairsMeetWcagAA() {
        assertAccessible(overlayPairs(LightSessionColors), 4.5)
    }

    @Test
    fun cp9S04_darkThemeOverlayPairsMeetWcagAA() {
        assertAccessible(overlayPairs(DarkSessionColors), 4.5)
    }

    @Test
    fun cp9S05_lightThemePairsAreOpaqueAndSelfComposited() {
        assertReadable(pairs(LightSessionColors) + overlayPairs(LightSessionColors))
    }

    @Test
    fun cp9S06_darkThemePairsAreOpaqueAndSelfComposited() {
        assertReadable(pairs(DarkSessionColors) + overlayPairs(DarkSessionColors))
    }

    @Test
    fun cp9S07_focusIndicatorMeetsNonTextContrast() {
        listOf(LightSessionColors, DarkSessionColors).forEach { colors ->
            val ratio = Contrast.ratio(colors.focusIndicator, colors.toolbarSurface)
            assertTrue(
                "focus indicator contrast %.2f is below 3.0".format(ratio),
                ratio >= 3.0,
            )
        }
    }

    @Test
    fun cp9S08_themesDifferSoDarkModeIsNotLight() {
        assertTrue(LightSessionColors.toolbarSurface != DarkSessionColors.toolbarSurface)
        assertTrue(LightSessionColors.toolbarContent != DarkSessionColors.toolbarContent)
        assertTrue(Contrast.luminance(LightSessionColors.toolbarSurface) >
            Contrast.luminance(DarkSessionColors.toolbarSurface))
    }

    @Test
    fun cp9S09_luminanceIsBoundedAndMonotonic() {
        assertTrue(Contrast.luminance(0xFF000000.toInt()) >= 0.0)
        assertTrue(Contrast.luminance(0xFFFFFFFF.toInt()) <= 1.0)
        assertTrue(Contrast.luminance(0xFF808080.toInt()) > Contrast.luminance(0xFF404040.toInt()))
        assertEquals(1.0, Contrast.ratio(0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt()), 1e-9)
    }
}
