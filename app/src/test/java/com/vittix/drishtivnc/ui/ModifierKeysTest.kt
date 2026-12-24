package com.vittix.drishtivnc.ui

import com.vittix.drishtivnc.core.KeySyms
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModifierKeysTest {
    private val sent = mutableListOf<Pair<Int, Boolean>>()
    private val keys = ModifierKeys { keysym, down -> sent += keysym to down }

    @Test
    fun tappedModifierIsReleasedAfterOneKey() {
        keys.toggle(ModifierKey.CTRL)
        keys.releaseUnlocked()
        keys.releaseUnlocked()
        assertEquals(listOf(KeySyms.CONTROL_L to true, KeySyms.CONTROL_L to false), sent)
        assertTrue(keys.held.isEmpty())
    }

    @Test
    fun lockedModifierStaysUntilTapped() {
        keys.toggleLock(ModifierKey.SHIFT)
        keys.toggle(ModifierKey.ALT)
        keys.releaseUnlocked()
        assertEquals(setOf(ModifierKey.SHIFT), keys.held)
        keys.toggle(ModifierKey.SHIFT)
        assertEquals(KeySyms.SHIFT_L to false, sent.last())
        assertTrue(keys.held.isEmpty() && keys.locked.isEmpty())
    }

    @Test
    fun lockingAHeldModifierDoesNotPressItAgain() {
        keys.toggle(ModifierKey.SUPER)
        keys.toggleLock(ModifierKey.SUPER)
        assertEquals(1, sent.size)
        keys.toggleLock(ModifierKey.SUPER)
        assertEquals(KeySyms.SUPER_L to false, sent.last())
    }

    @Test
    fun releaseAllAlsoReleasesLockedAndForgetSendsNothing() {
        keys.toggleLock(ModifierKey.CTRL)
        keys.releaseAll()
        assertEquals(2, sent.size)
        keys.toggleLock(ModifierKey.CTRL)
        keys.forget()
        assertEquals(3, sent.size)
        assertTrue(keys.held.isEmpty() && keys.locked.isEmpty())
    }

    @Test
    fun heldShiftCapitalizesTypedLettersOnly() {
        assertEquals('a'.code, keys.shifted('a'.code))
        keys.toggle(ModifierKey.SHIFT)
        assertEquals('Z'.code, keys.shifted('z'.code))
        assertEquals('1'.code, keys.shifted('1'.code))
        assertEquals(KeySyms.LEFT, keys.shifted(KeySyms.LEFT))
    }
}
