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
        var toggles = 0

        override fun sendPointer(x: Int, y: Int, buttonMask: Int) {
            pointers += Pointer(x, y, buttonMask)
        }

        override fun zoomBy(factor: Float, focusX: Float, focusY: Float) {
            zooms += Triple(factor, focusX, focusY)
        }

        override fun panBy(dx: Float, dy: Float) {
            pans += dx to dy
        }

        override fun toggleZoom() {
            toggles++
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
    fun twoFingerDragSendsWheelNotches() {
        pad.down(1, 100f, 100f, 0)
        pad.down(2, 200f, 100f, 10)
        // Move both fingers up 40 px: two wheel-down notches of 18 px each.
        for (step in 1..4) {
            pad.move(1, 100f, 100f - step * 10f, 20L + step * 20)
            pad.move(2, 200f, 100f - step * 10f, 30L + step * 20)
        }
        val wheels = rec.pointers.count { it.mask == TouchpadController.BUTTON5 }
        assertTrue("expected >= 2 wheel down notches, got $wheels", wheels >= 2)
        assertTrue(rec.pointers.count { it.mask == TouchpadController.BUTTON3 } == 0)
        // Every wheel press is followed by a release at the same position.
        val firstWheel = rec.pointers.indexOfFirst { it.mask == TouchpadController.BUTTON5 }
        assertEquals(0, rec.pointers[firstWheel + 1].mask)
    }

    @Test
    fun pinchZoomsAndTwoFingerDragPans() {
        pad.down(1, 100f, 100f, 0)
        pad.down(2, 300f, 100f, 5)
        pad.move(1, 80f, 100f, 10)
        pad.move(2, 320f, 100f, 20)
        assertTrue(rec.zooms.isNotEmpty())
        assertTrue(rec.zooms.last().first > 1f)
        assertTrue(rec.pans.isNotEmpty())
    }

    @Test
    fun doubleTapTogglesZoomInsteadOfSecondClick() {
        pad.down(1, 100f, 100f, 0)
        pad.up(1, 100f, 100f, 50)
        pad.down(1, 100f, 100f, 150)
        pad.up(1, 100f, 100f, 200)
        assertEquals(1, rec.toggles)
        assertEquals(1, rec.pointers.count { it.mask == TouchpadController.BUTTON1 })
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
