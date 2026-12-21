package com.vittix.drishtivnc.input

import com.vittix.drishtivnc.core.KeySyms
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HardwareInputTest {

    private data class Key(val keysym: Int, val down: Boolean)

    private class FakeSink : InputSink {
        val keys = mutableListOf<Key>()
        val pointers = mutableListOf<Triple<Int, Int, Int>>()

        override fun sendKey(keysym: Int, down: Boolean) {
            keys += Key(keysym, down)
        }

        override fun sendPointer(x: Int, y: Int, buttonMask: Int) {
            pointers += Triple(x, y, buttonMask)
        }
    }

    // ---- HardwareKeyMapper ---------------------------------------------------

    @Test
    fun cp8K01_mapsPrintableLettersDigitsAndPunctuation() {
        assertEquals('a'.code, HardwareKeyMapper.keysymFor(HardwareKeyMapper.KEYCODE_A))
        assertEquals('z'.code, HardwareKeyMapper.keysymFor(HardwareKeyMapper.KEYCODE_Z))
        assertEquals('0'.code, HardwareKeyMapper.keysymFor(HardwareKeyMapper.KEYCODE_0))
        assertEquals('9'.code, HardwareKeyMapper.keysymFor(HardwareKeyMapper.KEYCODE_9))
        assertEquals(' '.code, HardwareKeyMapper.keysymFor(HardwareKeyMapper.KEYCODE_SPACE))
        assertEquals(';'.code, HardwareKeyMapper.keysymFor(HardwareKeyMapper.KEYCODE_SEMICOLON))
        assertEquals('/'.code, HardwareKeyMapper.keysymFor(HardwareKeyMapper.KEYCODE_SLASH))
        assertEquals('+'.code, HardwareKeyMapper.keysymFor(HardwareKeyMapper.KEYCODE_PLUS))
    }

    @Test
    fun cp8K02_mapsNavigationAndFunctionKeys() {
        assertEquals(KeySyms.RETURN, HardwareKeyMapper.keysymFor(HardwareKeyMapper.KEYCODE_ENTER))
        assertEquals(KeySyms.BACKSPACE, HardwareKeyMapper.keysymFor(HardwareKeyMapper.KEYCODE_DEL))
        assertEquals(KeySyms.DELETE, HardwareKeyMapper.keysymFor(HardwareKeyMapper.KEYCODE_FORWARD_DEL))
        assertEquals(KeySyms.ESCAPE, HardwareKeyMapper.keysymFor(HardwareKeyMapper.KEYCODE_ESCAPE))
        assertEquals(KeySyms.UP, HardwareKeyMapper.keysymFor(HardwareKeyMapper.KEYCODE_DPAD_UP))
        assertEquals(KeySyms.DOWN, HardwareKeyMapper.keysymFor(HardwareKeyMapper.KEYCODE_DPAD_DOWN))
        assertEquals(KeySyms.HOME, HardwareKeyMapper.keysymFor(HardwareKeyMapper.KEYCODE_MOVE_HOME))
        assertEquals(KeySyms.PAGE_DOWN, HardwareKeyMapper.keysymFor(HardwareKeyMapper.KEYCODE_PAGE_DOWN))
        assertEquals(KeySyms.F1, HardwareKeyMapper.keysymFor(HardwareKeyMapper.KEYCODE_F1))
        assertEquals(KeySyms.F12, HardwareKeyMapper.keysymFor(HardwareKeyMapper.KEYCODE_F12))
        assertEquals(HardwareKeyMapper.KP_0 + 5, HardwareKeyMapper.keysymFor(144 + 5))
    }

    @Test
    fun cp8K03_unmappedKeyReturnsZero() {
        assertEquals(0, HardwareKeyMapper.keysymFor(0))
        assertEquals(0, HardwareKeyMapper.keysymFor(3))
        assertEquals(0, HardwareKeyMapper.keysymFor(999))
    }

    @Test
    fun cp8K04_metaStateMapsModifiersInOrder() {
        val meta = HardwareKeyMapper.META_SHIFT_ON or HardwareKeyMapper.META_CTRL_ON or
            HardwareKeyMapper.META_ALT_ON or HardwareKeyMapper.META_META_ON
        assertEquals(
            listOf(KeySyms.SHIFT_L, KeySyms.CONTROL_L, KeySyms.ALT_L, KeySyms.SUPER_L),
            HardwareKeyMapper.modifierKeysyms(meta).toList(),
        )
        assertEquals(0, HardwareKeyMapper.modifierKeysyms(0).size)
    }

    @Test
    fun cp8K05_modifierKeysAreRecognised() {
        assertTrue(HardwareKeyMapper.isModifierKeysym(KeySyms.SHIFT_L))
        assertTrue(HardwareKeyMapper.isModifierKeysym(KeySyms.CONTROL_L))
        assertTrue(HardwareKeyMapper.isModifierKeysym(KeySyms.ALT_L))
        assertTrue(HardwareKeyMapper.isModifierKeysym(KeySyms.SUPER_L))
        assertFalse(HardwareKeyMapper.isModifierKeysym('a'.code))
    }

    // ---- HardwareKeyDispatcher ------------------------------------------------

    @Test
    fun cp8K06_dispatchIsNoOpWithoutActiveSession() {
        var sink: InputSink? = null
        val dispatcher = HardwareKeyDispatcher { sink }
        assertFalse(
            dispatcher.onKeyEvent(HardwareKeyMapper.KEYCODE_A, 0, InputKeyAction.DOWN),
        )
        assertFalse(
            dispatcher.onKeyEvent(HardwareKeyMapper.KEYCODE_A, 0, InputKeyAction.UP),
        )
        assertFalse(dispatcher.hasHeldInput())
    }

    @Test
    fun cp8K07_keyDownAndUpAreForwarded() {
        val fake = FakeSink()
        val dispatcher = HardwareKeyDispatcher { fake }
        assertTrue(dispatcher.onKeyEvent(HardwareKeyMapper.KEYCODE_A, 0, InputKeyAction.DOWN))
        assertTrue(dispatcher.onKeyEvent(HardwareKeyMapper.KEYCODE_A, 0, InputKeyAction.UP))
        assertEquals(
            listOf(Key('a'.code, true), Key('a'.code, false)),
            fake.keys,
        )
        assertFalse(dispatcher.hasHeldInput())
    }

    @Test
    fun cp8K08_metaStatePressesAndReleasesModifiersAroundKey() {
        val fake = FakeSink()
        val dispatcher = HardwareKeyDispatcher { fake }
        val shiftA = HardwareKeyMapper.META_SHIFT_ON
        assertTrue(dispatcher.onKeyEvent(HardwareKeyMapper.KEYCODE_A, shiftA, InputKeyAction.DOWN))
        assertEquals(
            listOf(
                Key(KeySyms.SHIFT_L, true),
                Key('a'.code, true),
            ),
            fake.keys,
        )
        // Key up carries meta state; modifier stays held until its own key-up.
        assertTrue(dispatcher.onKeyEvent(HardwareKeyMapper.KEYCODE_A, shiftA, InputKeyAction.UP))
        assertEquals(Key('a'.code, false), fake.keys.last())
        assertTrue(
            dispatcher.onKeyEvent(HardwareKeyMapper.KEYCODE_SHIFT_LEFT, shiftA, InputKeyAction.UP),
        )
        assertEquals(Key(KeySyms.SHIFT_L, false), fake.keys.last())
        assertFalse(dispatcher.hasHeldInput())
    }

    @Test
    fun cp8K09_modifierKeyDownSentOnceAndSyncReleasesStaleModifier() {
        val fake = FakeSink()
        val dispatcher = HardwareKeyDispatcher { fake }
        val shift = HardwareKeyMapper.META_SHIFT_ON
        assertTrue(
            dispatcher.onKeyEvent(HardwareKeyMapper.KEYCODE_SHIFT_LEFT, shift, InputKeyAction.DOWN),
        )
        // Second key with meta still holding shift does not resend shift down.
        assertTrue(dispatcher.onKeyEvent(HardwareKeyMapper.KEYCODE_B, shift, InputKeyAction.DOWN))
        assertEquals(1, fake.keys.count { it.keysym == KeySyms.SHIFT_L && it.down })
        // A key event whose meta state omits shift releases the stale modifier.
        assertTrue(dispatcher.onKeyEvent(HardwareKeyMapper.KEYCODE_C, 0, InputKeyAction.DOWN))
        assertEquals(Key(KeySyms.SHIFT_L, false), fake.keys[fake.keys.size - 2])
    }

    @Test
    fun cp8K10_keyRepeatSendsReleaseThenPress() {
        val fake = FakeSink()
        val dispatcher = HardwareKeyDispatcher { fake }
        dispatcher.onKeyEvent(HardwareKeyMapper.KEYCODE_SPACE, 0, InputKeyAction.DOWN)
        fake.keys.clear()
        dispatcher.onKeyEvent(HardwareKeyMapper.KEYCODE_SPACE, 0, InputKeyAction.DOWN, repeatCount = 1)
        assertEquals(
            listOf(Key(' '.code, false), Key(' '.code, true)),
            fake.keys,
        )
    }

    @Test
    fun cp8K11_releaseAllReleasesHeldKeyAndModifier() {
        val fake = FakeSink()
        val dispatcher = HardwareKeyDispatcher { fake }
        val ctrl = HardwareKeyMapper.META_CTRL_ON
        dispatcher.onKeyEvent(HardwareKeyMapper.KEYCODE_A, ctrl, InputKeyAction.DOWN)
        fake.keys.clear()
        dispatcher.releaseAll()
        assertEquals(
            listOf(Key('a'.code, false), Key(KeySyms.CONTROL_L, false)),
            fake.keys,
        )
        assertFalse(dispatcher.hasHeldInput())
    }

    @Test
    fun cp8K12_unmappedKeyIsNotConsumedAndModifierUpWithoutDownIsSilent() {
        val fake = FakeSink()
        val dispatcher = HardwareKeyDispatcher { fake }
        assertFalse(dispatcher.onKeyEvent(3, 0, InputKeyAction.DOWN))
        assertTrue(
            dispatcher.onKeyEvent(HardwareKeyMapper.KEYCODE_SHIFT_LEFT, 0, InputKeyAction.UP),
        )
        assertTrue(fake.keys.isEmpty())
    }

    // ---- MouseInputMapper -----------------------------------------------------

    @Test
    fun cp8M01_buttonMaskMapsLeftRightAndMiddle() {
        assertEquals(MouseInputMapper.VNC_BUTTON1, MouseInputMapper.vncButtonMask(1))
        assertEquals(MouseInputMapper.VNC_BUTTON3, MouseInputMapper.vncButtonMask(2))
        assertEquals(MouseInputMapper.VNC_BUTTON2, MouseInputMapper.vncButtonMask(4))
        assertEquals(
            MouseInputMapper.VNC_BUTTON1 or MouseInputMapper.VNC_BUTTON2 or MouseInputMapper.VNC_BUTTON3,
            MouseInputMapper.vncButtonMask(1 or 2 or 4),
        )
        assertEquals(0, MouseInputMapper.vncButtonMask(0))
    }

    @Test
    fun cp8M02_wheelAxisMapsToRfbWheelButtons() {
        assertEquals(MouseInputMapper.VNC_BUTTON4, MouseInputMapper.verticalWheelButton(1f))
        assertEquals(MouseInputMapper.VNC_BUTTON5, MouseInputMapper.verticalWheelButton(-1f))
        assertEquals(0, MouseInputMapper.verticalWheelButton(0f))
        assertEquals(MouseInputMapper.VNC_BUTTON7, MouseInputMapper.horizontalWheelButton(1f))
        assertEquals(MouseInputMapper.VNC_BUTTON6, MouseInputMapper.horizontalWheelButton(-1f))
        assertEquals(0, MouseInputMapper.horizontalWheelButton(0f))
    }

    // ---- ExternalMouseController ------------------------------------------------

    private val fake = FakeSink()
    private val mouse = ExternalMouseController({ fake }).apply {
        setDesktop(1920, 1080)
        viewportScale = 2f
    }

    @Test
    fun cp8M03_hoverMovesPointerRelativeToViewportScale() {
        assertTrue(mouse.onMouseEvent(100f, 60f, 0))
        assertEquals(50, mouse.pointerX)
        assertEquals(30, mouse.pointerY)
        assertEquals(Triple(50, 30, 0), fake.pointers.single())
    }

    @Test
    fun cp8M04_hoverClampsToDesktopBounds() {
        assertTrue(mouse.onMouseEvent(400f, 400f, 0))
        assertTrue(mouse.onMouseEvent(-5000f, -5000f, 0))
        assertEquals(0, mouse.pointerX)
        assertEquals(0, mouse.pointerY)
        assertTrue(mouse.onMouseEvent(100000f, 100000f, 0))
        assertEquals(1919, mouse.pointerX)
        assertEquals(1079, mouse.pointerY)
    }

    @Test
    fun cp8M05_rightAndMiddleButtonsMirrorToMask() {
        assertTrue(mouse.onMouseEvent(0f, 0f, MouseInputMapper.ANDROID_BUTTON_SECONDARY))
        assertEquals(MouseInputMapper.VNC_BUTTON3, mouse.buttonMask)
        assertTrue(mouse.onMouseEvent(0f, 0f, MouseInputMapper.ANDROID_BUTTON_TERTIARY))
        assertEquals(MouseInputMapper.VNC_BUTTON2, mouse.buttonMask)
        assertTrue(mouse.onMouseEvent(0f, 0f, 0))
        assertEquals(0, mouse.buttonMask)
        assertEquals(
            listOf(
                Triple(0, 0, MouseInputMapper.VNC_BUTTON3),
                Triple(0, 0, MouseInputMapper.VNC_BUTTON2),
                Triple(0, 0, 0),
            ),
            fake.pointers,
        )
    }

    @Test
    fun cp8M06_unchangedStateSendsNothing() {
        assertFalse(mouse.onMouseEvent(0f, 0f, 0))
        assertTrue(fake.pointers.isEmpty())
    }

    @Test
    fun cp8M07_noSinkIsNoOp() {
        val detached = ExternalMouseController({ null }).apply { setDesktop(800, 600) }
        assertFalse(detached.onMouseEvent(10f, 10f, 1))
        assertFalse(detached.onScroll(0f, 1f))
        assertEquals(0, detached.buttonMask)
    }

    @Test
    fun cp8M08_scrollSendsDiscretePressReleaseNotches() {
        assertTrue(mouse.onScroll(0f, 1f))
        assertEquals(
            listOf(
                Triple(0, 0, MouseInputMapper.VNC_BUTTON4),
                Triple(0, 0, 0),
            ),
            fake.pointers,
        )
        fake.pointers.clear()
        assertTrue(mouse.onScroll(0f, -2f))
        assertEquals(4, fake.pointers.size)
        assertEquals(MouseInputMapper.VNC_BUTTON5, fake.pointers[0].third)
        assertEquals(MouseInputMapper.VNC_BUTTON5, fake.pointers[2].third)
    }

    @Test
    fun cp8M09_horizontalScrollAndFractionalAccumulation() {
        assertTrue(mouse.onScroll(1f, 0f))
        assertEquals(MouseInputMapper.VNC_BUTTON7, fake.pointers[0].third)
        fake.pointers.clear()
        assertFalse(mouse.onScroll(0f, 0.4f))
        assertTrue(fake.pointers.isEmpty())
        assertFalse(mouse.onScroll(0f, 0.4f))
        assertTrue(mouse.onScroll(0f, 0.4f))
        assertEquals(MouseInputMapper.VNC_BUTTON4, fake.pointers[0].third)
        assertEquals(2, fake.pointers.size)
    }

    @Test
    fun cp8M11_hoverDeltaTrackerUsesRelativeAxesOrPositionDeltas() {
        val tracker = HoverDeltaTracker()
        assertEquals(null, tracker.deltaFor(100f, 50f, 0f, 0f))
        assertEquals(12f to -4f, tracker.deltaFor(112f, 46f, 0f, 0f))
        assertEquals(0f to 0f, tracker.deltaFor(112f, 46f, 0f, 0f))
        assertEquals(3f to 5f, tracker.deltaFor(200f, 200f, 3f, 5f))
        assertEquals(5f to -1f, tracker.deltaFor(205f, 199f, 0f, 0f))
        tracker.reset()
        assertEquals(null, tracker.deltaFor(0f, 0f, 0f, 0f))
    }

    @Test
    fun cp8M10_wheelPreservesHeldButtonAndResetClearsState() {
        mouse.onMouseEvent(20f, 20f, MouseInputMapper.ANDROID_BUTTON_PRIMARY)
        fake.pointers.clear()
        assertTrue(mouse.onScroll(0f, 1f))
        assertEquals(MouseInputMapper.VNC_BUTTON1 or MouseInputMapper.VNC_BUTTON4, fake.pointers[0].third)
        assertEquals(MouseInputMapper.VNC_BUTTON1, fake.pointers[1].third)
        mouse.reset()
        assertEquals(0, mouse.buttonMask)
        assertEquals(0, mouse.pointerX)
    }
}
