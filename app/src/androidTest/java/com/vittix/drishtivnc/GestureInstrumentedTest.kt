package com.vittix.drishtivnc

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.vittix.drishtivnc.data.ConnectionProfile
import com.vittix.drishtivnc.data.DrishtiDatabase
import com.vittix.drishtivnc.input.TouchStyle
import com.vittix.drishtivnc.input.TouchpadController
import com.vittix.drishtivnc.session.SessionViewModel
import com.vittix.drishtivnc.ui.DrishtiTheme
import com.vittix.drishtivnc.ui.RemoteSurfaceView
import com.vittix.drishtivnc.ui.SessionScreen
import com.vittix.drishtivnc.ui.TouchStylePreference
import kotlin.math.abs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Drives real MotionEvent sequences into the session's RemoteSurfaceView
 * against an embedded None-auth Raw RFB server on loopback. Checks both the
 * local Matrix geometry and the pointer events the server actually receives:
 *
 * - two-finger drag at fit sends scroll wheel notches (4/up, 6/left) and does
 *   not pan the local view
 * - pinch zooms the local view and makes it pannable without scrolling
 * - two-finger drag while zoomed pans the local view and sends no pointer
 *   or scroll events
 * - double tap sends two clicks and does not zoom
 * - the zoomed view follows the pointer
 * - touch mode clicks and right-clicks under the finger
 */
@RunWith(AndroidJUnit4::class)
class GestureInstrumentedTest {

    @get:Rule(order = 0)
    val localNetworkAccess = localNetworkPermissionRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var server: RfbTestServer
    private lateinit var view: RemoteSurfaceView

    @Before
    fun setUp() {
        server = RfbTestServer(width = 512, height = 512)
        server.start()
    }

    @After
    fun tearDown() {
        server.stop()
    }

    @Test
    fun pinchTwoFingerDragAndDoubleTapDriveMatrixAndServerEvents() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val viewModel = SessionViewModel(DrishtiDatabase.repository(context), encodings = "raw")
        val profile = ConnectionProfile(
            name = "Gesture test",
            host = "127.0.0.1",
            port = server.port,
        )
        val activity = compose.activity
        val preference = TouchStylePreference(context)
        val savedStyle = preference.style
        preference.style = TouchStyle.TOUCHPAD
        compose.setContent {
            DrishtiTheme {
                SessionScreen(viewModel = viewModel, profile = profile, onBack = {})
            }
        }
        val finish = {
            try {
                compose.mainClock.autoAdvance = false
                compose.runOnUiThread {
                    viewModel.disconnect()
                    activity.finish()
                }
                awaitCondition(5_000) { viewModel.activeSession.value == null }
                Thread.sleep(400)
            } catch (_: Throwable) {
            }
        }
        try {
            compose.mainClock.autoAdvance = false
            try {
                // Loopback RFB is unencrypted and the default profile policy asks
                // for explicit consent before connecting.
                waitForTagWithManualClock(compose, "transportConsentContinue", 30_000)
                compose.onNodeWithTag("transportConsentContinue").performClick()
                compose.mainClock.advanceTimeBy(100)
                waitForTagWithManualClock(compose, "sessionToolbar", 30_000)
            } finally {
                compose.mainClock.autoAdvance = true
            }
            compose.waitForIdle()
            view = waitForReadySurface()

            val initial = view.transformSnapshot()
            assertTrue("session starts in fit mode: $initial", initial.fitMode)
            assertFalse("nothing to pan at fit: $initial", initial.canPan)
            assertEquals(initial.viewWidth, view.width)
            assertEquals(initial.viewHeight, view.height)

            val cx = initial.viewWidth / 2f
            val cy = initial.viewHeight / 2f

            // 1. Two-finger drag at fit: fingers move down -> wheel up (button
            // 4) notches, local view stays put.
            val baseVertical = server.pointerEvents().size
            twoFingerDrag(
                x1 = cx - 40f, y1 = cy - 30f,
                x2 = cx + 40f, y2 = cy - 30f,
                dxPerStep = 0f, dyPerStep = 24f, steps = 4,
            )
            assertTrue(
                "expected wheel-up notches at fit",
                server.waitForNewPointerEvent(baseVertical, 3_000) {
                    it.mask == TouchpadController.BUTTON4
                },
            )
            Thread.sleep(200)
            val verticalMasks = server.pointerEvents().drop(baseVertical).map { it.mask }
            assertTrue("no wheel-up in $verticalMasks", verticalMasks.any { it == TouchpadController.BUTTON4 })
            assertTrue(
                "at-fit vertical drag sent unexpected buttons: $verticalMasks",
                verticalMasks.all {
                    it == 0 || it == TouchpadController.BUTTON4
                },
            )
            assertFitUnchanged(view.transformSnapshot(), initial, "vertical two-finger drag")

            // 2. Horizontal two-finger drag at fit: fingers move right -> wheel
            // left (button 6) notches.
            val baseHorizontal = server.pointerEvents().size
            twoFingerDrag(
                x1 = cx - 30f, y1 = cy - 40f,
                x2 = cx - 30f, y2 = cy + 40f,
                dxPerStep = 24f, dyPerStep = 0f, steps = 4,
            )
            assertTrue(
                "expected wheel-left notches at fit",
                server.waitForNewPointerEvent(baseHorizontal, 3_000) {
                    it.mask == TouchpadController.BUTTON6
                },
            )
            Thread.sleep(200)
            val horizontalMasks = server.pointerEvents().drop(baseHorizontal).map { it.mask }
            assertTrue("no wheel-left in $horizontalMasks", horizontalMasks.any { it == TouchpadController.BUTTON6 })
            assertTrue(
                "at-fit horizontal drag sent unexpected buttons: $horizontalMasks",
                horizontalMasks.all {
                    it == 0 || it == TouchpadController.BUTTON6
                },
            )
            assertFitUnchanged(view.transformSnapshot(), initial, "horizontal two-finger drag")

            // 3. Pinch out to 4x span: zooms the local view past fit, makes it
            // pannable, and sends no pointer or scroll events.
            val basePinch = server.pointerEvents().size
            pinch(atX = cx, atY = cy, startHalfSpan = 30f, endHalfSpan = 120f, steps = 6)
            val zoomed = view.transformSnapshot()
            assertFalse("pinch leaves fit mode: $zoomed", zoomed.fitMode)
            assertTrue(
                "pinch did not zoom enough: initial=${initial.scale} zoomed=${zoomed.scale}",
                zoomed.scale > initial.scale * 2f,
            )
            assertTrue("zoomed view should be pannable: $zoomed", zoomed.canPan)
            Thread.sleep(200)
            assertEquals(
                "pinch must not send pointer events: ${server.pointerEvents().drop(basePinch)}",
                basePinch,
                server.pointerEvents().size,
            )

            // 4. Two-finger drag while zoomed: only pans the local view, no
            // scroll or pointer events at the server.
            val baseZoomedDrag = server.pointerEvents().size
            twoFingerDrag(
                x1 = cx - 40f, y1 = cy,
                x2 = cx + 40f, y2 = cy,
                dxPerStep = 0f, dyPerStep = -24f, steps = 4,
            )
            val panned = view.transformSnapshot()
            assertEquals("zoomed drag must not change scale", zoomed.scale, panned.scale, 0.001f)
            assertFalse("zoomed drag stays out of fit mode", panned.fitMode)
            assertTrue(
                "zoomed two-finger drag did not pan: before=$zoomed after=$panned",
                panned.offsetY < zoomed.offsetY - 20f,
            )
            Thread.sleep(200)
            assertEquals(
                "zoomed drag must not send scroll/pointer events: ${server.pointerEvents().drop(baseZoomedDrag)}",
                baseZoomedDrag,
                server.pointerEvents().size,
            )

            // 5. Double tap is a remote double click and leaves the zoom alone.
            val baseDoubleTap = server.pointerEvents().size
            doubleTap(cx, cy)
            val afterDoubleTap = view.transformSnapshot()
            assertEquals("double tap must not zoom", panned.scale, afterDoubleTap.scale, 0.001f)
            val doubleClick = newEvents(baseDoubleTap, 4)
            assertEquals("double click: $doubleClick", listOf(1, 0, 1, 0), doubleClick.map { it.mask })
            assertEquals("both clicks at one spot: $doubleClick", 1, doubleClick.map { it.x to it.y }.toSet().size)

            // 6. The zoomed view follows the pointer into the corner.
            repeat(12) { oneFingerSwipe(cx - 200f, cy - 200f, 400f, 400f) }
            val followed = view.transformSnapshot()
            val corner = server.pointerEvents().last()
            assertEquals("pointer reaches the corner", 511 to 511, corner.x to corner.y)
            val cornerX = followed.offsetX + corner.x * followed.scale
            val cornerY = followed.offsetY + corner.y * followed.scale
            assertTrue("pointer left the view: $cornerX,$cornerY in $followed",
                cornerX in 0f..followed.viewWidth.toFloat() && cornerY in 0f..followed.viewHeight.toFloat())

            // 7. Touch mode, chosen in the menu: act where the finger is.
            compose.onNodeWithTag("zoomButton").performClick()
            compose.onNodeWithTag("moreButton").performClick()
            compose.onNodeWithTag("touchStyleButton").performClick()
            compose.waitForIdle()
            val fit = view.transformSnapshot()
            assertTrue("zoom button returns to fit: $fit", fit.fitMode)
            val tapX = fit.offsetX + 100 * fit.scale
            val tapY = fit.offsetY + 300 * fit.scale
            val baseTouch = server.pointerEvents().size
            singleTap(tapX, tapY, holdMs = 60)
            val touchClick = newEvents(baseTouch, 2)
            assertEquals(listOf(1, 0), touchClick.map { it.mask })
            assertTrue("click lands under the finger: $touchClick",
                touchClick.all { abs(it.x - 100) <= 1 && abs(it.y - 300) <= 1 })
            Thread.sleep(500)
            val baseHold = server.pointerEvents().size
            singleTap(tapX, tapY, holdMs = TouchpadController.LONG_PRESS_MS + 300)
            val rightClick = newEvents(baseHold, 2)
            assertEquals("long press right-clicks: $rightClick",
                listOf(TouchpadController.BUTTON3, 0), rightClick.map { it.mask })
        } finally {
            preference.style = savedStyle
            finish()
        }
    }

    /** Waits for [count] new events, then a little longer for unexpected ones. */
    private fun newEvents(baseline: Int, count: Int): List<RfbTestServer.PointerEvent> {
        awaitCondition(3_000) { server.pointerEvents().size >= baseline + count }
        Thread.sleep(250)
        return server.pointerEvents().drop(baseline)
    }

    private fun singleTap(x: Float, y: Float, holdMs: Long) {
        val down = SystemClock.uptimeMillis()
        singleTouch(MotionEvent.ACTION_DOWN, x, y, down, down)
        Thread.sleep(holdMs)
        singleTouch(MotionEvent.ACTION_UP, x, y, down, SystemClock.uptimeMillis())
    }

    private fun oneFingerSwipe(x: Float, y: Float, dx: Float, dy: Float) {
        val down = SystemClock.uptimeMillis()
        singleTouch(MotionEvent.ACTION_DOWN, x, y, down, down)
        for (i in 1..4) singleTouch(MotionEvent.ACTION_MOVE, x + dx * i / 4, y + dy * i / 4, down, down + 16L * i)
        singleTouch(MotionEvent.ACTION_UP, x + dx, y + dy, down, down + 80)
        // Keep the next swipe from counting as a tap-drag.
        Thread.sleep(50)
    }

    private fun waitForReadySurface(): RemoteSurfaceView {
        var found: RemoteSurfaceView? = null
        awaitCondition(5_000) {
            if (found == null) {
                found = findRemoteSurfaceView(compose.activity.window.decorView)
            }
            val v = found
            v != null && v.width > 0 && v.height > 0 && v.holder.surface.isValid &&
                v.transformSnapshot().let { it.viewWidth == v.width && it.viewHeight == v.height && it.viewWidth > 0 }
        }
        val surface = found
        assertNotNull("RemoteSurfaceView not found in the session screen", surface)
        assertTrue("surface was not ready", surface!!.width > 0 && surface.height > 0)
        return surface
    }

    private fun assertFitUnchanged(after: RemoteSurfaceView.TransformSnapshot, before: RemoteSurfaceView.TransformSnapshot, what: String) {
        assertTrue("$what must not leave fit mode", after.fitMode)
        assertFalse("$what must not make view pannable", after.canPan)
        assertEquals("$what must not zoom", before.scale, after.scale, 0.001f)
        assertEquals("$what must not pan X", before.offsetX, after.offsetX, 0.01f)
        assertEquals("$what must not pan Y", before.offsetY, after.offsetY, 0.01f)
    }

    // ---- Synthetic touch dispatch --------------------------------------------

    private fun singleTouch(
        action: Int,
        x: Float,
        y: Float,
        downTime: Long,
        eventTime: Long,
    ): Boolean {
        val event = MotionEvent.obtain(downTime, eventTime, action, x, y, 0)
        try {
            return compose.runOnUiThread { view.dispatchTouchEvent(event) }
        } finally {
            event.recycle()
        }
    }

    private fun multiTouch(
        action: Int,
        xs: FloatArray,
        ys: FloatArray,
        downTime: Long,
        eventTime: Long,
    ): Boolean {
        val ids = IntArray(xs.size) { it }
        return multiTouch(action, ids, xs, ys, downTime, eventTime)
    }

    private fun multiTouch(
        action: Int,
        ids: IntArray,
        xs: FloatArray,
        ys: FloatArray,
        downTime: Long,
        eventTime: Long,
    ): Boolean {
        val props = Array(ids.size) {
            MotionEvent.PointerProperties().apply {
                id = ids[it]
                toolType = MotionEvent.TOOL_TYPE_FINGER
            }
        }
        val coords = Array(ids.size) {
            MotionEvent.PointerCoords().apply {
                x = xs[it]
                y = ys[it]
                pressure = 1f
                size = 1f
            }
        }
        val event = MotionEvent.obtain(
            downTime, eventTime, action, ids.size, props, coords,
            0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0,
        )
        try {
            return compose.runOnUiThread { view.dispatchTouchEvent(event) }
        } finally {
            event.recycle()
        }
    }

    private fun twoFingerDrag(
        x1: Float, y1: Float,
        x2: Float, y2: Float,
        dxPerStep: Float, dyPerStep: Float,
        steps: Int,
    ) {
        val t0 = SystemClock.uptimeMillis()
        val downTime = t0
        assertTrue(
            "DOWN not consumed",
            singleTouch(MotionEvent.ACTION_DOWN, x1, y1, downTime, t0),
        )
        assertTrue(
            "POINTER_DOWN not consumed",
            multiTouch(
                MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                floatArrayOf(x1, x2),
                floatArrayOf(y1, y2),
                downTime,
                t0 + 10,
            ),
        )
        var ax1 = x1
        var ay1 = y1
        var ax2 = x2
        var ay2 = y2
        for (step in 1..steps) {
            ax1 += dxPerStep
            ay1 += dyPerStep
            ax2 += dxPerStep
            ay2 += dyPerStep
            assertTrue(
                "MOVE not consumed",
                multiTouch(
                    MotionEvent.ACTION_MOVE,
                    floatArrayOf(ax1, ax2),
                    floatArrayOf(ay1, ay2),
                    downTime,
                    t0 + 10 + step * 10,
                ),
            )
        }
        val liftTime = t0 + 10 + (steps + 1) * 10
        assertTrue(
            "POINTER_UP not consumed",
            multiTouch(
                MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                floatArrayOf(ax1, ax2),
                floatArrayOf(ay1, ay2),
                downTime,
                liftTime,
            ),
        )
        assertTrue(
            "UP not consumed",
            singleTouch(MotionEvent.ACTION_UP, ax1, ay1, downTime, liftTime + 10),
        )
    }

    private fun pinch(
        atX: Float, atY: Float,
        startHalfSpan: Float,
        endHalfSpan: Float,
        steps: Int,
    ) {
        val t0 = SystemClock.uptimeMillis()
        val downTime = t0
        assertTrue(
            "pinch DOWN not consumed",
            singleTouch(MotionEvent.ACTION_DOWN, atX - startHalfSpan, atY, downTime, t0),
        )
        assertTrue(
            "pinch POINTER_DOWN not consumed",
            multiTouch(
                MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                floatArrayOf(atX - startHalfSpan, atX + startHalfSpan),
                floatArrayOf(atY, atY),
                downTime,
                t0 + 10,
            ),
        )
        val delta = (endHalfSpan - startHalfSpan) / steps
        var half = startHalfSpan
        for (step in 1..steps) {
            half += delta
            assertTrue(
                "pinch MOVE not consumed",
                multiTouch(
                    MotionEvent.ACTION_MOVE,
                    floatArrayOf(atX - half, atX + half),
                    floatArrayOf(atY, atY),
                    downTime,
                    t0 + 10 + step * 10,
                ),
            )
        }
        val liftTime = t0 + 10 + (steps + 1) * 10
        assertTrue(
            "pinch POINTER_UP not consumed",
            multiTouch(
                MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                floatArrayOf(atX - half, atX + half),
                floatArrayOf(atY, atY),
                downTime,
                liftTime,
            ),
        )
        assertTrue(
            "pinch UP not consumed",
            singleTouch(MotionEvent.ACTION_UP, atX - half, atY, downTime, liftTime + 10),
        )
    }

    private fun doubleTap(x: Float, y: Float) {
        val t0 = SystemClock.uptimeMillis()
        for ((index, start) in listOf(0L, 130L).withIndex()) {
            val down = t0 + start
            val up = down + 40
            assertTrue(
                "tap $index DOWN not consumed",
                singleTouch(MotionEvent.ACTION_DOWN, x, y, down, down),
            )
            assertTrue(
                "tap $index UP not consumed",
                singleTouch(MotionEvent.ACTION_UP, x, y, down, up),
            )
        }
    }

    private fun awaitCondition(timeoutMs: Long, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (!condition()) {
            if (SystemClock.uptimeMillis() >= deadline) return
            Thread.sleep(20)
        }
    }
}
