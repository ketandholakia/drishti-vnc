package com.vittix.drishtivnc.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** CP-17D: toolbar geometry, mirroring the V2.1-R2 browser sweep (230-360 px). */
class SessionToolbarPolicyTest {

    private fun variant(width: Int) = SessionToolbarPolicy.layoutFor(width).variant

    @Test
    fun intrinsicWidthsMatchTheApprovedDesign() {
        assertEquals(258, SessionToolbarPolicy.intrinsicWidth(5, divider = false))
        assertEquals(315, SessionToolbarPolicy.intrinsicWidth(6, divider = true))
        assertEquals(365, SessionToolbarPolicy.intrinsicWidth(7, divider = true))
    }

    @Test
    fun boundariesSelectTheDocumentedVariant() {
        assertEquals(SessionToolbarVariant.WRAPPED, variant(257))
        assertEquals(SessionToolbarVariant.COMPACT, variant(258))
        assertEquals(SessionToolbarVariant.COMPACT, variant(314))
        assertEquals(SessionToolbarVariant.FULL, variant(315))
        assertEquals(SessionToolbarVariant.FULL, variant(364))
        assertEquals(SessionToolbarVariant.WIDE, variant(365))
    }

    @Test
    fun sweepNeverLosesAControlOrOverflowsTheContainer() {
        for (width in 230..420) {
            val layout = SessionToolbarPolicy.layoutFor(width)
            assertEquals(
                "width $width must offer every control exactly once",
                SessionToolbarItem.entries.sorted(),
                (layout.direct + layout.overflow).sorted(),
            )
            assertTrue("width $width: menu", SessionToolbarItem.MORE in layout.direct)
            assertTrue("width $width: disconnect", SessionToolbarItem.DISCONNECT in layout.direct)
            assertTrue("width $width: keyboard", SessionToolbarItem.KEYBOARD in layout.direct)
            if (layout.variant != SessionToolbarVariant.WRAPPED) {
                val needed = SessionToolbarPolicy.intrinsicWidth(layout.direct.size, layout.divider)
                assertTrue("width $width needs $needed", needed <= width)
            }
        }
    }

    @Test
    fun fullscreenIsDirectFromTheFullVariantUp() {
        assertTrue(SessionToolbarItem.FULLSCREEN in SessionToolbarPolicy.layoutFor(314).overflow)
        assertTrue(SessionToolbarItem.FULLSCREEN in SessionToolbarPolicy.layoutFor(315).direct)
    }

    @Test
    fun controlsKeepTheMinimumTouchTarget() {
        assertTrue(SessionToolbarPolicy.CONTROL_DP >= 48)
        assertEquals(SessionControlMinTarget.value, SessionToolbarPolicy.CONTROL_DP.toFloat(), 0f)
        assertFalse(SessionToolbarPolicy.layoutFor(200).direct.isEmpty())
    }

    @Test
    fun singleRowVariantsFitAfterPixelRoundingAtCommonDensities() {
        for (density in listOf(1.5f, 2f, 2.625f, 2.75f, 3f, 3.5f)) {
            val toPx = { dp: Int -> Math.round(dp * density) }
            for (width in toPx(230)..toPx(420)) {
                val layout = SessionToolbarPolicy.layoutFor(width, toPx)
                if (layout.variant == SessionToolbarVariant.WRAPPED) continue
                val needed = SessionToolbarPolicy.intrinsicWidth(layout.direct.size, layout.divider, toPx)
                assertTrue("density $density, $width px needs $needed", needed <= width)
            }
        }
    }
}
