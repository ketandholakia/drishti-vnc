package com.vittix.drishtivnc.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchpadControllerTest {

    private data class Pointer(val x: Int, val y: Int, val mask: Int)

    private class Recorder : TouchpadListener {
        val pointers = mutableListOf<Pointer>()
        val zooms = mutableListOf<Triple<Float, Float, Float>>()
        val pans = mutableListOf<Pair<Float, Float>>()

        override fun sendPointer(x: Int, y: Int, buttonMask: Int) {
            pointers += Pointer(x, y, buttonMask)
        }

        override fun zoomBy(factor: Float, focusX: Float, focusY: Float) {
            zooms += Triple(factor, focusX, focusY)
        }

        override fun panBy(dx: Float, dy: Float) {
            pans += dx to dy
        }
    }

    private val rec = Recorder()
    private val pad = TouchpadController(rec).apply { setDesktop(1920, 1080) }

    @Test
    fun oneFingerDragMovesPointerRelativeToViewportScale() {
        pad.viewportScale = 2f
        pad.down(1, 100f, 100f, 0)
        pad.move(1, 150f, 120f, 10)
        pad.up(1, 150f, 120f, 20)
        // 50 view px / scale 2 = 25 remote px, 20 / 2 = 10.
        assertEquals(25, rec.pointers.first().x)
        assertEquals(10, rec.pointers.first().y)
        assertTrue(rec.pointers.all { it.mask == 0 })
    }

    @Test
    fun tapSendsLeftClickPressAndRelease() {
        pad.down(1, 100f, 100f, 1000)
        pad.up(1, 102f, 101f, 1080)
        assertEquals(listOf(Pointer(0, 0, 1), Pointer(0, 0, 0)), rec.pointers)
    }

    @Test
    fun movingFingerIsNotATap() {
        pad.down(1, 100f, 100f, 1000)
        pad.move(1, 130f, 100f, 1050)
        pad.up(1, 130f, 100f, 1100)
        assertTrue(rec.pointers.isNotEmpty())
        assertTrue(rec.pointers.all { it.mask == 0 })
    }

    @Test
    fun longPressStartsDragAndReleasesOnLift() {
        pad.down(1, 100f, 100f, 0)
        pad.onLongPressTimeout()
        assertEquals(Pointer(0, 0, 1), rec.pointers.last())
        pad.move(1, 140f, 100f, 600)
        assertEquals(Pointer(40, 0, 1), rec.pointers.last())
        pad.up(1, 140f, 100f, 700)
        assertEquals(Pointer(40, 0, 0), rec.pointers.last())
    }

    @Test
    fun longPressDoesNotStartAfterMovement() {
        pad.down(1, 100f, 100f, 0)
        pad.move(1, 125f, 100f, 100)
        rec.pointers.clear()
        pad.onLongPressTimeout()
        assertTrue(rec.pointers.none { it.mask == 1 })
    }

    @Test
    fun twoFingerTapSendsRightClick() {
        pad.down(1, 100f, 100f, 0)
        pad.down(2, 200f, 100f, 10)
        pad.up(1, 101f, 100f, 80)
        pad.up(2, 200f, 101f, 90)
        assertEquals(
            listOf(Pointer(0, 0, TouchpadController.BUTTON3), Pointer(0, 0, 0)),
            rec.pointers,
        )
    }

    @Test
    fun twoFingerDragAtFitSendsNoPanAndVerticalWheelNotches() {
        pad.canPan = false
        pad.down(1, 100f, 100f, 0)
        pad.down(2, 200f, 100f, 10)
        // Move both fingers down 40 px in one MOVE per step: two wheel-up
        // notches of 18 px each, with no transient zoom from updating one
        // finger at a time.
        for (step in 1..4) {
            val dy = step * 10f
            pad.moveAll(
                listOf(
                    TouchpadController.PointerPosition(1, 100f, 100f + dy),
                    TouchpadController.PointerPosition(2, 200f, 100f + dy),
                ),
                20L + step * 20,
            )
        }
        val wheels = rec.pointers.count { it.mask == TouchpadController.BUTTON4 }
        assertTrue("expected >= 2 wheel up notches, got $wheels", wheels >= 2)
        assertEquals(0, rec.pointers.count { it.mask == TouchpadController.BUTTON5 })
        assertEquals(0, rec.pointers.count { it.mask == TouchpadController.BUTTON6 || it.mask == TouchpadController.BUTTON7 })
        assertTrue(rec.pans.isEmpty())
        assertTrue(rec.zooms.isEmpty())
        // Every wheel press is followed by a release at the same position.
        val firstWheel = rec.pointers.indexOfFirst { it.mask == TouchpadController.BUTTON4 }
        assertEquals(0, rec.pointers[firstWheel + 1].mask)
    }

    @Test
    fun twoFingerDragAtFitSendsHorizontalWheelButtons() {
        pad.canPan = false
        // Fingers moving right pull the content right: wheel left (button 6).
        pad.down(1, 100f, 100f, 0)
        pad.down(2, 100f, 200f, 10)
        for (step in 1..3) {
            val dx = step * 10f
            pad.moveAll(
                listOf(
                    TouchpadController.PointerPosition(1, 100f + dx, 100f),
                    TouchpadController.PointerPosition(2, 100f + dx, 200f),
                ),
                20L + step * 20,
            )
        }
        pad.up(1, 130f, 100f, 200)
        pad.up(2, 130f, 200f, 210)
        assertTrue(rec.pointers.any { it.mask == TouchpadController.BUTTON6 })
        assertTrue(rec.pointers.none { it.mask == TouchpadController.BUTTON4 || it.mask == TouchpadController.BUTTON5 })
        assertTrue(rec.pans.isEmpty())
        assertTrue(rec.zooms.isEmpty())
        // And the opposite direction: fingers moving left -> wheel right (7).
        rec.pointers.clear()
        pad.down(1, 300f, 100f, 1000)
        pad.down(2, 300f, 200f, 1010)
        for (step in 1..3) {
            val dx = -step * 10f
            pad.moveAll(
                listOf(
                    TouchpadController.PointerPosition(1, 300f + dx, 100f),
                    TouchpadController.PointerPosition(2, 300f + dx, 200f),
                ),
                1020L + step * 20,
            )
        }
        pad.up(1, 270f, 100f, 1200)
        pad.up(2, 270f, 200f, 1210)
        assertTrue(rec.pointers.any { it.mask == TouchpadController.BUTTON7 })
        assertTrue(rec.pointers.none { it.mask == TouchpadController.BUTTON6 })
        assertTrue(rec.pans.isEmpty())
        assertTrue(rec.zooms.isEmpty())
    }

    @Test
    fun twoFingerDragWhenZoomedOnlyPansWithoutScroll() {
        pad.canPan = true
        pad.viewportScale = 2f
        pad.down(1, 100f, 100f, 0)
        pad.down(2, 200f, 100f, 10)
        for (step in 1..4) {
            val dy = -step * 10f
            pad.moveAll(
                listOf(
                    TouchpadController.PointerPosition(1, 100f, 100f + dy),
                    TouchpadController.PointerPosition(2, 200f, 100f + dy),
                ),
                20L + step * 20,
            )
        }
        pad.up(1, 100f, 60f, 200)
        pad.up(2, 200f, 60f, 210)
        assertTrue(rec.pans.isNotEmpty())
        assertTrue(
            "zoomed two-finger drag must not send scroll buttons: ${rec.pointers}",
            rec.pointers.isEmpty(),
        )
        assertTrue(rec.zooms.isEmpty())
    }

    @Test
    fun pinchZoomsAndTwoFingerDragPans() {
        pad.canPan = true
        pad.down(1, 100f, 100f, 0)
        pad.down(2, 300f, 100f, 5)
        // Fingers spread apart while the centroid drifts right.
        pad.moveAll(
            listOf(
                TouchpadController.PointerPosition(1, 90f, 100f),
                TouchpadController.PointerPosition(2, 330f, 100f),
            ),
            10,
        )
        pad.moveAll(
            listOf(
                TouchpadController.PointerPosition(1, 60f, 100f),
                TouchpadController.PointerPosition(2, 360f, 100f),
            ),
            20,
        )
        assertTrue(rec.zooms.isNotEmpty())
        assertTrue(rec.zooms.last().first > 1f)
        assertTrue(rec.pans.isNotEmpty())
        assertTrue(rec.pointers.isEmpty())
    }

    @Test
    fun pinchAtFitZoomsWithoutScrollWhenCentroidStaysStill() {
        pad.canPan = false
        pad.viewportScale = 1f
        pad.down(1, 100f, 100f, 0)
        pad.down(2, 300f, 100f, 5)
        for (step in 1..4) {
            val spread = step * 20f
            pad.moveAll(
                listOf(
                    TouchpadController.PointerPosition(1, 100f - spread, 100f),
                    TouchpadController.PointerPosition(2, 300f + spread, 100f),
                ),
                10L + step * 10,
            )
        }
        pad.up(1, 20f, 100f, 100)
        pad.up(2, 380f, 100f, 110)
        assertTrue("expected pinch zoom, got ${rec.zooms}", rec.zooms.isNotEmpty())
        assertTrue(rec.zooms.last().first > 1f)
        assertTrue("pinch must not pan at fit", rec.pans.isEmpty())
        assertTrue("pinch must not scroll: ${rec.pointers}", rec.pointers.isEmpty())
    }

    @Test
    fun scrollStripSendsExplicitWheelClicks() {
        pad.scrollNotches(dx = 0, dy = -1)
        pad.scrollNotches(dx = 1, dy = 1)
        pad.scrollNotches(dx = -1, dy = 0)
        assertEquals(
            listOf(
                TouchpadController.BUTTON4, 0,
                TouchpadController.BUTTON7, 0,
                TouchpadController.BUTTON5, 0,
                TouchpadController.BUTTON6, 0,
            ),
            rec.pointers.map { it.mask },
        )
    }

    @Test
    fun doubleTapSendsTwoClicksAtTheSameSpot() {
        pad.setPosition(500f, 400f)
        pad.down(1, 100f, 100f, 0)
        pad.move(1, 104f, 103f, 20)
        pad.up(1, 104f, 103f, 50)
        pad.down(1, 108f, 98f, 150)
        pad.move(1, 111f, 98f, 170)
        pad.up(1, 111f, 98f, 200)
        val presses = rec.pointers.filter { it.mask == TouchpadController.BUTTON1 }
        assertEquals(listOf(Pointer(500, 400, 1), Pointer(500, 400, 1)), presses)
        assertEquals(500, pad.pointerX)
    }

    @Test
    fun slowDragKeepsFractionsOfARemotePixel() {
        pad.viewportScale = 4f
        pad.down(1, 100f, 100f, 0)
        for (i in 1..40) pad.move(1, 100f + i, 100f, 10L * i)
        // 40 view px / scale 4: each step alone is a quarter of a remote pixel.
        assertEquals(10, pad.pointerX)
    }

    @Test
    fun tapThenDragHoldsTheLeftButton() {
        pad.down(1, 100f, 100f, 0)
        pad.up(1, 100f, 100f, 50)
        rec.pointers.clear()
        pad.down(1, 100f, 100f, 150)
        pad.move(1, 160f, 100f, 200)
        pad.up(1, 180f, 100f, 260)
        assertEquals(
            listOf(Pointer(0, 0, 1), Pointer(60, 0, 1), Pointer(80, 0, 1), Pointer(80, 0, 0)),
            rec.pointers,
        )
    }

    @Test
    fun smallCorrectionDoesNotBecomeALongPressDrag() {
        pad.down(1, 100f, 100f, 0)
        pad.move(1, 108f, 100f, 300)
        assertEquals(false, pad.onLongPressTimeout())
        assertTrue(rec.pointers.none { it.mask != 0 })
    }

    private fun touchStyle(canPan: Boolean = false) {
        pad.style = TouchStyle.TOUCH
        pad.viewportScale = 0.5f
        pad.viewportOffsetX = 0f
        pad.viewportOffsetY = 200f
        pad.canPan = canPan
    }

    @Test
    fun touchStyleTapClicksUnderTheFinger() {
        touchStyle()
        pad.down(1, 100f, 300f, 0)
        pad.up(1, 103f, 302f, 400)
        assertEquals(listOf(Pointer(200, 200, 1), Pointer(200, 200, 0)), rec.pointers)
    }

    @Test
    fun touchStyleIgnoresTapsOutsideTheDesktop() {
        touchStyle()
        pad.down(1, 100f, 50f, 0)
        pad.up(1, 100f, 50f, 60)
        pad.down(1, 100f, 50f, 2000)
        assertEquals(false, pad.onLongPressTimeout())
        pad.up(1, 100f, 50f, 2600)
        assertTrue(rec.pointers.isEmpty())
    }

    @Test
    fun touchStyleLongPressRightClicksOnce() {
        touchStyle()
        pad.down(1, 100f, 300f, 0)
        assertTrue(pad.onLongPressTimeout())
        pad.move(1, 200f, 300f, 700)
        pad.up(1, 200f, 300f, 800)
        assertEquals(
            listOf(Pointer(200, 200, TouchpadController.BUTTON3), Pointer(200, 200, 0)),
            rec.pointers,
        )
    }

    @Test
    fun touchStyleDragScrollsAtFitAndPansWhenZoomed() {
        touchStyle()
        pad.down(1, 100f, 300f, 0)
        for (i in 1..10) pad.move(1, 100f, 300f + 10 * i, 10L * i)
        pad.up(1, 100f, 400f, 120)
        assertTrue(rec.pointers.any { it.mask == TouchpadController.BUTTON4 })
        assertTrue(rec.pointers.all { it.x == 200 && it.y == 200 })
        assertTrue(rec.pans.isEmpty())
        rec.pointers.clear()
        touchStyle(canPan = true)
        pad.down(1, 100f, 300f, 1000)
        pad.move(1, 100f, 340f, 1010)
        pad.up(1, 100f, 340f, 1020)
        assertTrue(rec.pointers.isEmpty())
        assertEquals(listOf(0f to 40f), rec.pans)
    }

    @Test
    fun touchStyleTapDragFollowsTheFinger() {
        touchStyle()
        pad.down(1, 100f, 300f, 0)
        pad.up(1, 100f, 300f, 50)
        rec.pointers.clear()
        pad.down(1, 102f, 300f, 150)
        pad.move(1, 150f, 350f, 200)
        pad.up(1, 150f, 350f, 250)
        assertEquals(
            listOf(Pointer(200, 200, 1), Pointer(300, 300, 1), Pointer(300, 300, 0)),
            rec.pointers,
        )
    }

    @Test
    fun followOffsetKeepsThePointerVisibleInsideTheDesktop() {
        fun follow(offset: Float, pointer: Float) =
            TouchpadController.followOffset(offset, pointer, 2f, 1000, 1920, 100f)
        assertEquals(-500f, follow(-500f, 500f), 0f)
        assertEquals(-1300f, follow(-500f, 1100f), 0f)
        assertEquals(-2840f, follow(-500f, 1919f), 0f)
        assertEquals(0f, follow(-500f, 0f), 0f)
        assertEquals(30f, TouchpadController.followOffset(30f, 5f, 0.4f, 1000, 1920, 100f), 0f)
    }

    @Test
    fun pointerIsClampedToDesktop() {
        pad.viewportScale = 1f
        pad.down(1, 0f, 0f, 0)
        pad.move(1, 5000f, 5000f, 10)
        pad.up(1, 5000f, 5000f, 20)
        val moved = rec.pointers.first()
        assertEquals(1919, moved.x)
        assertEquals(1079, moved.y)
        pad.down(1, 0f, 0f, 1000)
        pad.move(1, -9000f, -9000f, 1010)
        pad.up(1, -9000f, -9000f, 1020)
        val back = rec.pointers.last { it.mask == 0 }
        assertEquals(0, back.x)
        assertEquals(0, back.y)
    }

    @Test
    fun cancelReleasesHeldLeftButton() {
        pad.down(1, 100f, 100f, 0)
        pad.onLongPressTimeout()
        pad.cancel()
        assertEquals(Pointer(0, 0, 0), rec.pointers.last())
    }
}
