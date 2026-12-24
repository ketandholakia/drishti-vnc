package com.vittix.drishtivnc.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Mirrors the fingerprint fixtures of `validate-v2.1.html`. */
class FingerprintFormatTest {
    private val unique =
        "B8:11:6F:02:DA:57:9C:3E:74:0B:F2:81:CD:49:A6:35:E0:7C:95:22:4D:8B:F1:63:0E:AA:59:C7:30:D2:76:1F"

    @Test
    fun validValuesBecomeFourLinesThatRebuildTheValue() {
        val zeros = List(32) { "00" }.joinToString(":")
        val repeated = List(16) { "AB:CD" }.joinToString(":")
        listOf(unique, zeros, repeated, unique.lowercase()).forEach { value ->
            val lines = FingerprintFormat.lines(value)
            assertEquals(4, lines.size)
            assertTrue(lines.all { it.length == 23 })
            assertEquals(value, lines.joinToString(":"))
            assertEquals(value.replace(':', ' '), FingerprintFormat.spoken(value))
        }
    }

    @Test
    fun malformedValuesAreShownWholeAndUnchanged() {
        listOf(
            "", "AA:BB", unique.dropLast(3), "$unique:00", unique.replace("B8", "G8"),
            unique.replace("B8", "B"), unique.replace(":", ""), unique.replace("B8:11", "B811:"),
        ).forEach { value ->
            assertEquals(listOf(value), FingerprintFormat.lines(value))
            assertEquals(value, FingerprintFormat.spoken(value))
        }
    }

    @Test
    fun certificatePromptNeverShortensOrStrikesAFingerprint() {
        val path = "src/main/java/com/vittix/drishtivnc/ui/SessionDialogs.kt"
        val source = listOf(File(path), File("app/$path")).first { it.isFile }.readText()
        listOf("maxLines", "TextOverflow", "ellipsis", "LineThrough", "horizontalScroll").forEach {
            assertFalse("$it in the prompts", source.contains(it))
        }
        assertTrue(source.contains("FingerprintFormat.lines("))
        assertTrue(source.contains("FingerprintFormat.spoken("))
    }
}
