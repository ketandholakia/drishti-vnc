package com.vittix.drishtivnc.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class AdaptiveLayoutTest {

    @Test
    fun cp10A01_widthBelow600IsCompact() {
        assertEquals(WindowWidthClass.COMPACT, AdaptiveLayout.classify(0f))
        assertEquals(WindowWidthClass.COMPACT, AdaptiveLayout.classify(320f))
        assertEquals(WindowWidthClass.COMPACT, AdaptiveLayout.classify(599.9f))
    }

    @Test
    fun cp10A02_width600To839IsMedium() {
        assertEquals(WindowWidthClass.MEDIUM, AdaptiveLayout.classify(600f))
        assertEquals(WindowWidthClass.MEDIUM, AdaptiveLayout.classify(720f))
        assertEquals(WindowWidthClass.MEDIUM, AdaptiveLayout.classify(839.9f))
    }

    @Test
    fun cp10A03_width840AndAboveIsExpanded() {
        assertEquals(WindowWidthClass.EXPANDED, AdaptiveLayout.classify(840f))
        assertEquals(WindowWidthClass.EXPANDED, AdaptiveLayout.classify(1280f))
        assertEquals(WindowWidthClass.EXPANDED, AdaptiveLayout.classify(2560f))
    }

    @Test
    fun cp10A04_contentMaxWidthCapsMediumAndExpanded() {
        assertEquals(360f, AdaptiveLayout.contentMaxWidthDp(360f), 0f)
        assertEquals(720f, AdaptiveLayout.contentMaxWidthDp(720f), 0f)
        assertEquals(720f, AdaptiveLayout.contentMaxWidthDp(1024f), 0f)
        assertEquals(720f, AdaptiveLayout.contentMaxWidthDp(1280f), 0f)
    }

    @Test
    fun cp10A05_sessionGutterGrowsWithWidthClass() {
        val compact = AdaptiveLayout.sessionGutterDp(360f)
        val medium = AdaptiveLayout.sessionGutterDp(700f)
        val expanded = AdaptiveLayout.sessionGutterDp(1000f)
        assertEquals(8f, compact, 0f)
        assertEquals(16f, medium, 0f)
        assertEquals(24f, expanded, 0f)
        assertEquals(true, compact < medium && medium < expanded)
    }

    @Test
    fun cp10A06_requiredWidthsAndExactBreakpointsClassifyCorrectly() {
        listOf(320f, 360f, 375f, 390f, 411f, 599f).forEach { width ->
            assertEquals("width $width", WindowWidthClass.COMPACT, AdaptiveLayout.classify(width))
        }
        assertEquals(WindowWidthClass.COMPACT, AdaptiveLayout.classify(599.99f))
        assertEquals(WindowWidthClass.MEDIUM, AdaptiveLayout.classify(600f))
        listOf(600f, 720f, 768f, 839f).forEach { width ->
            assertEquals("width $width", WindowWidthClass.MEDIUM, AdaptiveLayout.classify(width))
        }
        assertEquals(WindowWidthClass.MEDIUM, AdaptiveLayout.classify(839.99f))
        assertEquals(WindowWidthClass.EXPANDED, AdaptiveLayout.classify(840f))
        listOf(840f, 1280f).forEach { width ->
            assertEquals("width $width", WindowWidthClass.EXPANDED, AdaptiveLayout.classify(width))
        }
    }

    @Test
    fun cp10A07_contentMaxWidthAtBreakpointBoundaries() {
        assertEquals(320f, AdaptiveLayout.contentMaxWidthDp(320f), 0f)
        assertEquals(375f, AdaptiveLayout.contentMaxWidthDp(375f), 0f)
        assertEquals(411f, AdaptiveLayout.contentMaxWidthDp(411f), 0f)
        assertEquals(599f, AdaptiveLayout.contentMaxWidthDp(599f), 0f)
        assertEquals(600f, AdaptiveLayout.contentMaxWidthDp(600f), 0f)
        assertEquals(720f, AdaptiveLayout.contentMaxWidthDp(720f), 0f)
        assertEquals(720f, AdaptiveLayout.contentMaxWidthDp(839f), 0f)
        assertEquals(720f, AdaptiveLayout.contentMaxWidthDp(840f), 0f)
        assertEquals(720f, AdaptiveLayout.contentMaxWidthDp(1280f), 0f)
    }

    @Test
    fun cp10A08_contentMaxWidthNeverExceedsWindowOrReadableCap() {
        var previous = 0f
        for (width in 1..2560) {
            val max = AdaptiveLayout.contentMaxWidthDp(width.toFloat())
            assertEquals("max width at $width", true, max > 0f)
            assertEquals("max width fits window at $width", true, max <= width.toFloat())
            if (width >= 600) {
                assertEquals("readable cap at $width", true, max <= 720f)
            }
            assertEquals("monotonic at $width", true, max >= previous)
            previous = max
        }
    }

    @Test
    fun cp10A09_sessionGutterMatchesWidthClassAtBoundaries() {
        assertEquals(8f, AdaptiveLayout.sessionGutterDp(320f), 0f)
        assertEquals(8f, AdaptiveLayout.sessionGutterDp(599f), 0f)
        assertEquals(16f, AdaptiveLayout.sessionGutterDp(600f), 0f)
        assertEquals(16f, AdaptiveLayout.sessionGutterDp(839f), 0f)
        assertEquals(24f, AdaptiveLayout.sessionGutterDp(840f), 0f)
        assertEquals(24f, AdaptiveLayout.sessionGutterDp(1280f), 0f)
    }

    @Test
    fun cp17A02_dashboardGutterCoversRequiredWidths() {
        listOf(320f, 360f, 375f, 390f, 411f, 599f).forEach { width ->
            assertEquals("gutter at $width", 16f, AdaptiveLayout.dashboardGutterDp(width), 0f)
        }
        assertEquals(20f, AdaptiveLayout.dashboardGutterDp(600f), 0f)
        assertEquals(20f, AdaptiveLayout.dashboardGutterDp(839f), 0f)
        listOf(840f, 1280f).forEach { width ->
            assertEquals("gutter at $width", 24f, AdaptiveLayout.dashboardGutterDp(width), 0f)
        }
    }

    @Test
    fun cp17A03_dashboardContentMaxWidthNeverExceedsReadableCap() {
        listOf(320f, 360f, 375f, 390f, 411f, 600f, 840f, 1280f).forEach { width ->
            val max = AdaptiveLayout.dashboardContentMaxWidthDp(width)
            assertEquals("cap at $width", true, max <= 720f)
            assertEquals("fits window at $width", true, max <= width)
        }
        assertEquals(320f, AdaptiveLayout.dashboardContentMaxWidthDp(320f), 0f)
        assertEquals(720f, AdaptiveLayout.dashboardContentMaxWidthDp(840f), 0f)
        assertEquals(720f, AdaptiveLayout.dashboardContentMaxWidthDp(1280f), 0f)
    }

    @Test
    fun twoPaneNeedsExpandedWidthAndRegularHeight() {
        assertEquals(false, AdaptiveLayout.twoPaneDashboard(839.9f, 800f))
        assertEquals(true, AdaptiveLayout.twoPaneDashboard(840f, 480f))
        assertEquals(true, AdaptiveLayout.twoPaneDashboard(1280f, 752f))
        // Phones on their side.
        assertEquals(false, AdaptiveLayout.twoPaneDashboard(914f, 387f))
        assertEquals(false, AdaptiveLayout.twoPaneDashboard(1091f, 467f))
        // A tablet in split screen, and turned upright.
        assertEquals(false, AdaptiveLayout.twoPaneDashboard(640f, 752f))
        assertEquals(false, AdaptiveLayout.twoPaneDashboard(800f, 1232f))
    }

    @Test
    fun listPaneLeavesMostOfTheWindowForTheDetail() {
        for (width in 840..2560) {
            val list = AdaptiveLayout.listPaneWidthDp(width.toFloat())
            assertEquals("list at $width", true, list in 340f..420f && list < width / 2f)
        }
    }

    @Test
    fun addButtonNeverCoversTheListItIsBeside() {
        listOf(360f, 600f, 720f, 840f).forEach {
            assertEquals("at $it", false, AdaptiveLayout.addButtonBesideList(it))
        }
        assertEquals(true, AdaptiveLayout.addButtonBesideList(914f))
        assertEquals(true, AdaptiveLayout.addButtonBesideList(1280f))
    }

    @Test
    fun typingFieldMovesBesideTheToolbarOnlyInShortWideWindows() {
        assertEquals(true, AdaptiveLayout.typingFieldBesideToolbar(914f, 411f))
        assertEquals(true, AdaptiveLayout.typingFieldBesideToolbar(600f, 479f))
        assertEquals(false, AdaptiveLayout.typingFieldBesideToolbar(411f, 914f))
        assertEquals(false, AdaptiveLayout.typingFieldBesideToolbar(599f, 411f))
        assertEquals(false, AdaptiveLayout.typingFieldBesideToolbar(1280f, 800f))
    }
}
