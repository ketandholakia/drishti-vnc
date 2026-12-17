package com.vittix.drishtivnc.core

/**
 * X11 keysyms used with LibVNCClient's SendKeyEvent.
 *
 * Printable Latin-1 characters use their own code point; everything above
 * U+00FF (e.g. "€", CJK, emoji) uses the X11 Unicode keysym form
 * 0x01000000 | codePoint, which servers map back to Unicode input.
 */
object KeySyms {
    const val BACKSPACE = 0xff08
    const val TAB = 0xff09
    const val RETURN = 0xff0d
    const val ESCAPE = 0xff1b
    const val HOME = 0xff50
    const val LEFT = 0xff51
    const val UP = 0xff52
    const val RIGHT = 0xff53
    const val DOWN = 0xff54
    const val PAGE_UP = 0xff55
    const val PAGE_DOWN = 0xff56
    const val END = 0xff57
    const val INSERT = 0xff63
    const val DELETE = 0xffff

    const val F1 = 0xffbe
    const val F2 = 0xffbf
    const val F3 = 0xffc0
    const val F4 = 0xffc1
    const val F5 = 0xffc2
    const val F6 = 0xffc3
    const val F7 = 0xffc4
    const val F8 = 0xffc5
    const val F9 = 0xffc6
    const val F10 = 0xffc7
    const val F11 = 0xffc8
    const val F12 = 0xffc9

    const val SHIFT_L = 0xffe1
    const val CONTROL_L = 0xffe3
    const val ALT_L = 0xffe9
    const val SUPER_L = 0xffeb

    val F_KEYS: List<Int> = (F1..F12).toList()

    /** Returns 0 for control characters without an X11 equivalent. */
    fun keysymForChar(codePoint: Int): Int = when {
        codePoint == '\n'.code || codePoint == '\r'.code -> RETURN
        codePoint == '\t'.code -> TAB
        codePoint == '\b'.code -> BACKSPACE
        codePoint == 0x1b -> ESCAPE
        codePoint == 0x7f -> DELETE
        codePoint in 0x20..0x7e -> codePoint
        codePoint in 0xa0..0xff -> codePoint
        codePoint in 0x100..0x10ffff -> 0x01000000 or codePoint
        else -> 0
    }

    /** Maps committed IME text to keysyms, skipping characters that have none. */
    fun keysymsForText(text: String): List<Int> {
        val result = ArrayList<Int>(text.length)
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            i += Character.charCount(cp)
            val ks = keysymForChar(cp)
            if (ks != 0) result += ks
        }
        return result
    }
}
