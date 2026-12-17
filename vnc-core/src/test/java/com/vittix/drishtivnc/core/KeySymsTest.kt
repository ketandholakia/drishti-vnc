package com.vittix.drishtivnc.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeySymsTest {

    @Test
    fun asciiPrintableUsesCodePoint() {
        assertEquals('a'.code, KeySyms.keysymForChar('a'.code))
        assertEquals('A'.code, KeySyms.keysymForChar('A'.code))
        assertEquals('1'.code, KeySyms.keysymForChar('1'.code))
        assertEquals(' '.code, KeySyms.keysymForChar(' '.code))
        assertEquals('~'.code, KeySyms.keysymForChar('~'.code))
    }

    @Test
    fun controlCharactersMapToX11Keysyms() {
        assertEquals(KeySyms.RETURN, KeySyms.keysymForChar('\n'.code))
        assertEquals(KeySyms.RETURN, KeySyms.keysymForChar('\r'.code))
        assertEquals(KeySyms.TAB, KeySyms.keysymForChar('\t'.code))
        assertEquals(KeySyms.BACKSPACE, KeySyms.keysymForChar('\b'.code))
        assertEquals(KeySyms.ESCAPE, KeySyms.keysymForChar(0x1b))
        assertEquals(0, KeySyms.keysymForChar(0x01))
    }

    @Test
    fun latin1KeepsItsCodePoint() {
        assertEquals(0xe9, KeySyms.keysymForChar('é'.code))
        assertEquals(0xdf, KeySyms.keysymForChar('ß'.code))
        assertEquals(0xa0, KeySyms.keysymForChar(0xa0))
    }

    @Test
    fun nonLatinUsesUnicodeKeysymForm() {
        assertEquals(0x010020ac, KeySyms.keysymForChar('€'.code))
        assertEquals(0x01004e2d, KeySyms.keysymForChar(0x4e2d))
        assertEquals(0x0101f600, KeySyms.keysymForChar(0x1f600))
    }

    @Test
    fun keysymsForTextHandlesSurrogatePairs() {
        assertEquals(
            listOf('h'.code, 'i'.code, 0x0101f600, KeySyms.RETURN),
            KeySyms.keysymsForText("hi\uD83D\uDE00\n"),
        )
        assertTrue(KeySyms.keysymsForText("").isEmpty())
    }

    @Test
    fun specialKeysHaveStandardValues() {
        assertEquals(0xffbe, KeySyms.F1)
        assertEquals(0xffc9, KeySyms.F12)
        assertEquals(12, KeySyms.F_KEYS.size)
        assertEquals(0xffff, KeySyms.DELETE)
        assertEquals(0xff51, KeySyms.LEFT)
        assertEquals(0xff54, KeySyms.DOWN)
        assertEquals(0xffeb, KeySyms.SUPER_L)
        assertEquals(0xffe3, KeySyms.CONTROL_L)
        assertEquals(0xffe9, KeySyms.ALT_L)
    }
}
