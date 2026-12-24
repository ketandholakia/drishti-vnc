package com.vittix.drishtivnc.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.vittix.drishtivnc.R
import com.vittix.drishtivnc.core.KeySyms

internal enum class ModifierKey(
    val keysym: Int,
    val tag: String,
    @StringRes val label: Int,
    @StringRes val pressed: Int,
    @StringRes val locked: Int,
    @StringRes val released: Int,
) {
    CTRL(
        KeySyms.CONTROL_L, "Ctrl", R.string.session_key_ctrl, R.string.session_modifier_ctrl_pressed,
        R.string.session_modifier_ctrl_locked, R.string.session_modifier_ctrl_released,
    ),
    ALT(
        KeySyms.ALT_L, "Alt", R.string.session_key_alt, R.string.session_modifier_alt_pressed,
        R.string.session_modifier_alt_locked, R.string.session_modifier_alt_released,
    ),
    SHIFT(
        KeySyms.SHIFT_L, "Shift", R.string.session_key_shift, R.string.session_modifier_shift_pressed,
        R.string.session_modifier_shift_locked, R.string.session_modifier_shift_released,
    ),
    SUPER(
        KeySyms.SUPER_L, "Super", R.string.session_key_super, R.string.session_modifier_super_pressed,
        R.string.session_modifier_super_locked, R.string.session_modifier_super_released,
    ),
}

/**
 * Sticky modifiers of the session. A tap holds a modifier for the next key;
 * a long press locks it until it is tapped again. [send] gets (keysym, down).
 */
internal class ModifierKeys(private val send: (Int, Boolean) -> Unit) {
    var held by mutableStateOf(emptySet<ModifierKey>())
        private set
    var locked by mutableStateOf(emptySet<ModifierKey>())
        private set

    fun toggle(key: ModifierKey) = if (key in held) release(key) else hold(key)

    fun toggleLock(key: ModifierKey) {
        if (key in locked) {
            release(key)
        } else {
            if (key !in held) hold(key)
            locked = locked + key
        }
    }

    /** After a normal key: only locked modifiers stay down. */
    fun releaseUnlocked() = (held - locked).forEach(::release)

    fun releaseAll() = held.forEach(::release)

    /** The connection is gone, and the server released the keys with it. */
    fun forget() {
        held = emptySet()
        locked = emptySet()
    }

    /** The phone keyboard does not know Shift is held here, so it types "a" for "A". */
    fun shifted(keysym: Int): Int =
        if (ModifierKey.SHIFT in held && keysym in 'a'.code..'z'.code) keysym - ('a' - 'A') else keysym

    private fun hold(key: ModifierKey) {
        send(key.keysym, true)
        held = held + key
    }

    private fun release(key: ModifierKey) {
        send(key.keysym, false)
        held = held - key
        locked = locked - key
    }
}
