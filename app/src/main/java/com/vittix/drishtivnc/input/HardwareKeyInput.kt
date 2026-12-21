package com.vittix.drishtivnc.input

import com.vittix.drishtivnc.core.KeySyms

/** Minimal pointer sink so mouse/scroll mapping is testable without a native session. */
interface PointerSink {
    fun sendPointer(x: Int, y: Int, buttonMask: Int)
}

/** Sink for forwarded input; implemented over the active VNC session by the view. */
interface InputSink : PointerSink {
    fun sendKey(keysym: Int, down: Boolean)
}

enum class InputKeyAction { DOWN, UP }

/**
 * Maps Android hardware key codes and meta state to X11 keysyms for
 * LibVNCClient SendKeyEvent. Pure Kotlin so it runs on the host JVM; the
 * Android constant values are cross-checked in InputInstrumentedTest.
 */
object HardwareKeyMapper {
    const val KEYCODE_0 = 7
    const val KEYCODE_9 = 16
    const val KEYCODE_STAR = 17
    const val KEYCODE_POUND = 18
    const val KEYCODE_DPAD_UP = 19
    const val KEYCODE_DPAD_DOWN = 20
    const val KEYCODE_DPAD_LEFT = 21
    const val KEYCODE_DPAD_RIGHT = 22
    const val KEYCODE_A = 29
    const val KEYCODE_B = 30
    const val KEYCODE_C = 31
    const val KEYCODE_Z = 54
    const val KEYCODE_COMMA = 55
    const val KEYCODE_PERIOD = 56
    const val KEYCODE_ALT_LEFT = 57
    const val KEYCODE_ALT_RIGHT = 58
    const val KEYCODE_SHIFT_LEFT = 59
    const val KEYCODE_SHIFT_RIGHT = 60
    const val KEYCODE_TAB = 61
    const val KEYCODE_SPACE = 62
    const val KEYCODE_ENTER = 66
    const val KEYCODE_DEL = 67
    const val KEYCODE_GRAVE = 68
    const val KEYCODE_MINUS = 69
    const val KEYCODE_EQUALS = 70
    const val KEYCODE_LEFT_BRACKET = 71
    const val KEYCODE_RIGHT_BRACKET = 72
    const val KEYCODE_BACKSLASH = 73
    const val KEYCODE_SEMICOLON = 74
    const val KEYCODE_APOSTROPHE = 75
    const val KEYCODE_SLASH = 76
    const val KEYCODE_AT = 77
    const val KEYCODE_PLUS = 81
    const val KEYCODE_PAGE_UP = 92
    const val KEYCODE_PAGE_DOWN = 93
    const val KEYCODE_ESCAPE = 111
    const val KEYCODE_FORWARD_DEL = 112
    const val KEYCODE_CTRL_LEFT = 113
    const val KEYCODE_CTRL_RIGHT = 114
    const val KEYCODE_CAPS_LOCK = 115
    const val KEYCODE_META_LEFT = 117
    const val KEYCODE_META_RIGHT = 118
    const val KEYCODE_MOVE_HOME = 122
    const val KEYCODE_MOVE_END = 123
    const val KEYCODE_INSERT = 124
    const val KEYCODE_F1 = 131
    const val KEYCODE_F12 = 142
    const val KEYCODE_NUM_LOCK = 143
    const val KEYCODE_NUMPAD_0 = 144
    const val KEYCODE_NUMPAD_9 = 153
    const val KEYCODE_NUMPAD_DIVIDE = 154
    const val KEYCODE_NUMPAD_MULTIPLY = 155
    const val KEYCODE_NUMPAD_SUBTRACT = 156
    const val KEYCODE_NUMPAD_ADD = 157
    const val KEYCODE_NUMPAD_DOT = 158
    const val KEYCODE_NUMPAD_ENTER = 160

    // Android KeyEvent.META_* values (pinned by InputInstrumentedTest).
    const val META_SHIFT_ON = 0x1
    const val META_ALT_ON = 0x2
    const val META_CTRL_ON = 0x1000
    const val META_META_ON = 0x10000

    const val CAPS_LOCK = 0xffe5
    const val NUM_LOCK = 0xff7f
    const val KP_ENTER = 0xff8d
    const val KP_MULTIPLY = 0xffaa
    const val KP_ADD = 0xffab
    const val KP_SUBTRACT = 0xffad
    const val KP_DECIMAL = 0xffae
    const val KP_DIVIDE = 0xffaf
    const val KP_0 = 0xffb0
    const val KP_9 = 0xffb9

    /** Returns 0 for keys that have no remote mapping. */
    fun keysymFor(keyCode: Int): Int = when {
        keyCode in KEYCODE_0..KEYCODE_9 -> '0'.code + (keyCode - KEYCODE_0)
        keyCode in KEYCODE_A..KEYCODE_Z -> 'a'.code + (keyCode - KEYCODE_A)
        keyCode in KEYCODE_F1..KEYCODE_F12 -> KeySyms.F1 + (keyCode - KEYCODE_F1)
        keyCode in KEYCODE_NUMPAD_0..KEYCODE_NUMPAD_9 -> KP_0 + (keyCode - KEYCODE_NUMPAD_0)
        else -> when (keyCode) {
            KEYCODE_SPACE -> ' '.code
            KEYCODE_TAB -> KeySyms.TAB
            KEYCODE_ENTER -> KeySyms.RETURN
            KEYCODE_DEL -> KeySyms.BACKSPACE
            KEYCODE_FORWARD_DEL -> KeySyms.DELETE
            KEYCODE_ESCAPE -> KeySyms.ESCAPE
            KEYCODE_DPAD_UP -> KeySyms.UP
            KEYCODE_DPAD_DOWN -> KeySyms.DOWN
            KEYCODE_DPAD_LEFT -> KeySyms.LEFT
            KEYCODE_DPAD_RIGHT -> KeySyms.RIGHT
            KEYCODE_MOVE_HOME -> KeySyms.HOME
            KEYCODE_MOVE_END -> KeySyms.END
            KEYCODE_PAGE_UP -> KeySyms.PAGE_UP
            KEYCODE_PAGE_DOWN -> KeySyms.PAGE_DOWN
            KEYCODE_INSERT -> KeySyms.INSERT
            KEYCODE_GRAVE -> '`'.code
            KEYCODE_MINUS -> '-'.code
            KEYCODE_EQUALS -> '='.code
            KEYCODE_LEFT_BRACKET -> '['.code
            KEYCODE_RIGHT_BRACKET -> ']'.code
            KEYCODE_BACKSLASH -> '\\'.code
            KEYCODE_SEMICOLON -> ';'.code
            KEYCODE_APOSTROPHE -> '\''.code
            KEYCODE_COMMA -> ','.code
            KEYCODE_PERIOD -> '.'.code
            KEYCODE_SLASH -> '/'.code
            KEYCODE_AT -> '@'.code
            KEYCODE_STAR -> '*'.code
            KEYCODE_POUND -> '#'.code
            KEYCODE_PLUS -> '+'.code
            KEYCODE_SHIFT_LEFT, KEYCODE_SHIFT_RIGHT -> KeySyms.SHIFT_L
            KEYCODE_CTRL_LEFT, KEYCODE_CTRL_RIGHT -> KeySyms.CONTROL_L
            KEYCODE_ALT_LEFT, KEYCODE_ALT_RIGHT -> KeySyms.ALT_L
            KEYCODE_META_LEFT, KEYCODE_META_RIGHT -> KeySyms.SUPER_L
            KEYCODE_CAPS_LOCK -> CAPS_LOCK
            KEYCODE_NUM_LOCK -> NUM_LOCK
            KEYCODE_NUMPAD_DIVIDE -> KP_DIVIDE
            KEYCODE_NUMPAD_MULTIPLY -> KP_MULTIPLY
            KEYCODE_NUMPAD_SUBTRACT -> KP_SUBTRACT
            KEYCODE_NUMPAD_ADD -> KP_ADD
            KEYCODE_NUMPAD_DOT -> KP_DECIMAL
            KEYCODE_NUMPAD_ENTER -> KP_ENTER
            else -> 0
        }
    }

    /** Modifier keysyms implied by an Android meta state, in deterministic order. */
    fun modifierKeysyms(metaState: Int): IntArray {
        var count = 0
        val out = IntArray(4)
        if (metaState and META_SHIFT_ON != 0) out[count++] = KeySyms.SHIFT_L
        if (metaState and META_CTRL_ON != 0) out[count++] = KeySyms.CONTROL_L
        if (metaState and META_ALT_ON != 0) out[count++] = KeySyms.ALT_L
        if (metaState and META_META_ON != 0) out[count++] = KeySyms.SUPER_L
        return out.copyOf(count)
    }

    fun isModifierKeysym(keysym: Int): Boolean =
        keysym == KeySyms.SHIFT_L ||
            keysym == KeySyms.CONTROL_L ||
            keysym == KeySyms.ALT_L ||
            keysym == KeySyms.SUPER_L
}

/**
 * Forwards hardware key down/up/repeat events to the active session and keeps
 * modifier state in sync. When no session is active the event is ignored and
 * not consumed.
 */
class HardwareKeyDispatcher(private val sink: () -> InputSink?) {
    private val heldKeys = LinkedHashSet<Int>()
    private val activeModifiers = LinkedHashSet<Int>()

    fun onKeyEvent(
        keyCode: Int,
        metaState: Int,
        action: InputKeyAction,
        repeatCount: Int = 0,
    ): Boolean {
        val target = sink() ?: return false
        val keysym = HardwareKeyMapper.keysymFor(keyCode)
        if (keysym == 0) return false
        val modifierKey = HardwareKeyMapper.isModifierKeysym(keysym)
        if (action == InputKeyAction.UP) {
            if (modifierKey) {
                if (activeModifiers.remove(keysym)) target.sendKey(keysym, false)
            } else {
                heldKeys.remove(keysym)
                target.sendKey(keysym, false)
            }
            return true
        }
        if (modifierKey) {
            if (activeModifiers.add(keysym)) target.sendKey(keysym, true)
            return true
        }
        syncModifiers(target, metaState)
        if (repeatCount > 0 && heldKeys.contains(keysym)) {
            target.sendKey(keysym, false)
        } else {
            heldKeys.add(keysym)
        }
        target.sendKey(keysym, true)
        return true
    }

    private fun syncModifiers(target: InputSink, metaState: Int) {
        val desired = HardwareKeyMapper.modifierKeysyms(metaState)
        val iterator = activeModifiers.iterator()
        while (iterator.hasNext()) {
            val modifier = iterator.next()
            if (!desired.contains(modifier)) {
                iterator.remove()
                target.sendKey(modifier, false)
            }
        }
        for (modifier in desired) {
            if (activeModifiers.add(modifier)) target.sendKey(modifier, true)
        }
    }

    /** Releases all keys/modifiers currently held so nothing sticks after session change or detach. */
    fun releaseAll() {
        val target = sink()
        if (target == null) {
            heldKeys.clear()
            activeModifiers.clear()
            return
        }
        for (keysym in heldKeys.toList()) target.sendKey(keysym, false)
        for (modifier in activeModifiers.toList()) target.sendKey(modifier, false)
        heldKeys.clear()
        activeModifiers.clear()
    }

    fun hasHeldInput(): Boolean = heldKeys.isNotEmpty() || activeModifiers.isNotEmpty()
}
