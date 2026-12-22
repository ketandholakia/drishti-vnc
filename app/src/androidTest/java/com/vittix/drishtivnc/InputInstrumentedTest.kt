package com.vittix.drishtivnc

import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.vittix.drishtivnc.input.ExternalMouseController
import com.vittix.drishtivnc.input.HardwareKeyDispatcher
import com.vittix.drishtivnc.input.HardwareKeyMapper
import com.vittix.drishtivnc.input.InputKeyAction
import com.vittix.drishtivnc.input.InputSink
import com.vittix.drishtivnc.input.MouseInputMapper
import com.vittix.drishtivnc.ui.ImmersiveModeController
import com.vittix.drishtivnc.ui.SecureScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** DV-06 CP-8: hardware keyboard, external mouse and immersive fullscreen (DV-RISK-018). */
@RunWith(AndroidJUnit4::class)
class InputInstrumentedTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private class RecordingSink : InputSink {
        val keys = mutableListOf<Pair<Int, Boolean>>()
        val pointers = mutableListOf<Triple<Int, Int, Int>>()

        override fun sendKey(keysym: Int, down: Boolean) {
            keys += keysym to down
        }

        override fun sendPointer(x: Int, y: Int, buttonMask: Int) {
            pointers += Triple(x, y, buttonMask)
        }
    }

    @Test
    fun cp8I01_mapperConstantsMatchAndroidKeyEventValues() {
        assertEquals(KeyEvent.KEYCODE_A, HardwareKeyMapper.KEYCODE_A)
        assertEquals(KeyEvent.KEYCODE_Z, HardwareKeyMapper.KEYCODE_Z)
        assertEquals(KeyEvent.KEYCODE_0, HardwareKeyMapper.KEYCODE_0)
        assertEquals(KeyEvent.KEYCODE_9, HardwareKeyMapper.KEYCODE_9)
        assertEquals(KeyEvent.KEYCODE_SPACE, HardwareKeyMapper.KEYCODE_SPACE)
        assertEquals(KeyEvent.KEYCODE_ENTER, HardwareKeyMapper.KEYCODE_ENTER)
        assertEquals(KeyEvent.KEYCODE_DEL, HardwareKeyMapper.KEYCODE_DEL)
        assertEquals(KeyEvent.KEYCODE_ESCAPE, HardwareKeyMapper.KEYCODE_ESCAPE)
        assertEquals(KeyEvent.KEYCODE_DPAD_UP, HardwareKeyMapper.KEYCODE_DPAD_UP)
        assertEquals(KeyEvent.KEYCODE_MOVE_HOME, HardwareKeyMapper.KEYCODE_MOVE_HOME)
        assertEquals(KeyEvent.KEYCODE_F1, HardwareKeyMapper.KEYCODE_F1)
        assertEquals(KeyEvent.KEYCODE_F12, HardwareKeyMapper.KEYCODE_F12)
        assertEquals(KeyEvent.KEYCODE_SHIFT_LEFT, HardwareKeyMapper.KEYCODE_SHIFT_LEFT)
        assertEquals(KeyEvent.KEYCODE_CTRL_LEFT, HardwareKeyMapper.KEYCODE_CTRL_LEFT)
        assertEquals(KeyEvent.KEYCODE_ALT_LEFT, HardwareKeyMapper.KEYCODE_ALT_LEFT)
        assertEquals(KeyEvent.KEYCODE_META_LEFT, HardwareKeyMapper.KEYCODE_META_LEFT)
        assertEquals(KeyEvent.KEYCODE_CAPS_LOCK, HardwareKeyMapper.KEYCODE_CAPS_LOCK)
        assertEquals(KeyEvent.KEYCODE_NUMPAD_5, HardwareKeyMapper.KEYCODE_NUMPAD_0 + 5)
        assertEquals(KeyEvent.META_SHIFT_ON, HardwareKeyMapper.META_SHIFT_ON)
        assertEquals(KeyEvent.META_CTRL_ON, HardwareKeyMapper.META_CTRL_ON)
        assertEquals(KeyEvent.META_ALT_ON, HardwareKeyMapper.META_ALT_ON)
        assertEquals(KeyEvent.META_META_ON, HardwareKeyMapper.META_META_ON)
    }

    @Test
    fun cp8I02_mapperConstantsMatchAndroidMotionEventButtonValues() {
        assertEquals(MotionEvent.BUTTON_PRIMARY, MouseInputMapper.ANDROID_BUTTON_PRIMARY)
        assertEquals(MotionEvent.BUTTON_SECONDARY, MouseInputMapper.ANDROID_BUTTON_SECONDARY)
        assertEquals(MotionEvent.BUTTON_TERTIARY, MouseInputMapper.ANDROID_BUTTON_TERTIARY)
    }

    @Test
    fun cp8I03_realKeyEventsDispatchWithShiftMetaState() {
        val sink = RecordingSink()
        val dispatcher = HardwareKeyDispatcher { sink }
        val down = KeyEvent(0L, 0L, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_A, 0, KeyEvent.META_SHIFT_ON)
        val up = KeyEvent(0L, 0L, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_A, 0, KeyEvent.META_SHIFT_ON)
        assertTrue(dispatcher.onKeyEvent(down.keyCode, down.metaState, InputKeyAction.DOWN, down.repeatCount))
        sink.keys.clear()
        assertTrue(dispatcher.onKeyEvent(up.keyCode, up.metaState, InputKeyAction.UP, 0))
        assertEquals(listOf(HardwareKeyMapper.keysymFor(KeyEvent.KEYCODE_A) to false), sink.keys)
        dispatcher.releaseAll()
        assertTrue(sink.keys.last() == com.vittix.drishtivnc.core.KeySyms.SHIFT_L to false)
    }

    @Test
    fun cp8I04_dispatchIsNoOpWithoutSession() {
        val dispatcher = HardwareKeyDispatcher { null }
        assertFalse(dispatcher.onKeyEvent(KeyEvent.KEYCODE_A, 0, InputKeyAction.DOWN))
        val mouse = ExternalMouseController({ null })
        assertFalse(mouse.onMouseEvent(10f, 10f, MotionEvent.BUTTON_SECONDARY))
        assertFalse(mouse.onScroll(0f, 1f))
    }

    @Test
    fun cp8I05_mouseButtonsAndWheelReachSink() {
        val sink = RecordingSink()
        val mouse = ExternalMouseController({ sink })
        mouse.setDesktop(1280, 720)
        assertTrue(mouse.onMouseEvent(10f, 20f, MotionEvent.BUTTON_SECONDARY))
        assertEquals(Triple(10, 20, MouseInputMapper.VNC_BUTTON3), sink.pointers.last())
        assertTrue(mouse.onMouseEvent(0f, 0f, 0))
        assertEquals(Triple(10, 20, 0), sink.pointers.last())
        val beforeScroll = sink.pointers.size
        assertTrue(mouse.onScroll(0f, 1f))
        assertEquals(beforeScroll + 2, sink.pointers.size)
        assertEquals(
            Triple(10, 20, MouseInputMapper.VNC_BUTTON4),
            sink.pointers[beforeScroll],
        )
        assertEquals(Triple(10, 20, 0), sink.pointers.last())
    }

    @Test
    fun cp8I06_immersiveModeHidesAndRestoresSystemBars() {
        compose.setContent { Box(Modifier.fillMaxSize()) }
        compose.waitForIdle()
        val controller = ImmersiveModeController(compose.activity.window)
        compose.runOnUiThread {
            controller.enter()
        }
        waitForControlsHidden(hidden = true)
        assertTrue(controller.isImmersive)
        assertTrue(
            "system bars must report hidden while immersive",
            controlsHidden(compose.activity),
        )

        compose.runOnUiThread { controller.exit() }
        waitForControlsHidden(hidden = false)
        assertFalse(controller.isImmersive)
        assertFalse(controlsHidden(compose.activity))
    }

    private fun waitForControlsHidden(hidden: Boolean) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val deadline = SystemClock.uptimeMillis() + 3_000
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.waitForIdleSync()
            if (controlsHidden(compose.activity) == hidden) return
            SystemClock.sleep(50)
        }
        assertEquals(
            "system bars hidden=$hidden",
            hidden,
            controlsHidden(compose.activity),
        )
    }

    private fun controlsHidden(activity: ComponentActivity): Boolean {
        val root = activity.window.decorView
        val insets = root.rootWindowInsets
        if (insets == null) return true
        return !insets.isVisible(WindowInsetsCompat.Type.statusBars()) &&
            !insets.isVisible(WindowInsetsCompat.Type.navigationBars())
    }

    @Test
    fun cp8I07_immersiveLeavesFlagSecureOwnershipIntact() {
        val secure = mutableStateOf(true)
        compose.setContent {
            if (secure.value) SecureScreen()
            Box(Modifier.fillMaxSize())
        }
        compose.waitForIdle()
        val controller = ImmersiveModeController(compose.activity.window)
        compose.runOnUiThread { controller.enter() }
        compose.waitForIdle()
        val secureFlag = WindowManager.LayoutParams.FLAG_SECURE
        assertTrue((compose.activity.window.attributes.flags and secureFlag) != 0)
        compose.runOnUiThread { controller.exit() }
        compose.runOnUiThread { secure.value = false }
        compose.waitForIdle()
        assertFalse((compose.activity.window.attributes.flags and secureFlag) != 0)
    }
}
