package com.vittix.drishtivnc.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DrishtiTokensTest {

    private fun textPairs(colors: DrishtiAppColors): List<Pair<String, Pair<Int, Int>>> = listOf(
        "onPrimary on primary" to (colors.onPrimary to colors.primary),
        "onSecondary on secondary" to (colors.onSecondary to colors.secondary),
        "onBackground on background" to (colors.onBackground to colors.background),
        "onSurface on surface" to (colors.onSurface to colors.surface),
        "onSurfaceContainer on surfaceContainer" to (colors.onSurfaceContainer to colors.surfaceContainer),
        "connected on surface" to (colors.connected to colors.surface),
        "connecting on surface" to (colors.connecting to colors.surface),
        "disconnected on surface" to (colors.disconnected to colors.surface),
        "warning on surface" to (colors.warning to colors.surface),
        "error on surface" to (colors.error to colors.surface),
        "secureConnection on surface" to (colors.secureConnection to colors.surface),
        "unencryptedConnection on surface" to (colors.unencryptedConnection to colors.surface),
        "toolbarContent on toolbarBackground" to (colors.toolbarContent to colors.toolbarBackground),
        "onActiveModifier on activeModifier" to (colors.onActiveModifier to colors.activeModifier),
    )

    @Test
    fun cp10T01_lightAppTextPairsMeetWcagAA() {
        textPairs(LightAppColors).forEach { (name, pair) ->
            val ratio = Contrast.ratio(pair.first, pair.second)
            assertTrue("$name contrast %.2f is below 4.5".format(ratio), ratio >= 4.5)
        }
    }

    @Test
    fun cp10T02_darkAppTextPairsMeetWcagAA() {
        textPairs(DarkAppColors).forEach { (name, pair) ->
            val ratio = Contrast.ratio(pair.first, pair.second)
            assertTrue("$name contrast %.2f is below 4.5".format(ratio), ratio >= 4.5)
        }
    }

    @Test
    fun cp10T03_focusIndicatorsMeetNonTextContrast() {
        listOf(
            LightAppColors.focusIndicator to LightAppColors.surface,
            LightAppColors.focusIndicator to LightAppColors.background,
            DarkAppColors.focusIndicator to DarkAppColors.surface,
            DarkAppColors.focusIndicator to DarkAppColors.background,
        ).forEach { (fg, bg) ->
            val ratio = Contrast.ratio(fg, bg)
            assertTrue("focus indicator contrast %.2f is below 3.0".format(ratio), ratio >= 3.0)
        }
    }

    @Test
    fun cp10T04_spacingAndRadiusScalesMatchSpec() {
        assertEquals(listOf(4, 8, 12, 16, 20, 24, 32), DrishtiSpacing.scale)
        assertEquals(listOf(8, 12, 16, 20), DrishtiRadius.scale)
        assertEquals(4f, DrishtiSpacing.xs.value, 0f)
        assertEquals(8f, DrishtiSpacing.sm.value, 0f)
        assertEquals(12f, DrishtiSpacing.md.value, 0f)
        assertEquals(16f, DrishtiSpacing.lg.value, 0f)
        assertEquals(20f, DrishtiSpacing.xl.value, 0f)
        assertEquals(24f, DrishtiSpacing.xxl.value, 0f)
        assertEquals(32f, DrishtiSpacing.xxxl.value, 0f)
        assertEquals(8f, DrishtiRadius.small.value, 0f)
        assertEquals(12f, DrishtiRadius.standard.value, 0f)
        assertEquals(16f, DrishtiRadius.card.value, 0f)
        assertEquals(20f, DrishtiRadius.prominent.value, 0f)
    }
}
