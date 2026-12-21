package com.vittix.drishtivnc.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeSourceScannerTest {

    @Test
    fun cp6r1S01_activeDefinitionsAreParsed() {
        val source = """
            #define DVNC_ERR_UNKNOWN 0
            #define DVNC_ERR_AUTH_FAILED 1
              #define DVNC_ERR_TLS_FAILED 2
        """.trimIndent()
        val stripped = NativeSourceScanner.stripCComments(source)
        assertEquals(
            listOf("UNKNOWN" to 0, "AUTH_FAILED" to 1, "TLS_FAILED" to 2),
            NativeSourceScanner.defines(stripped, "DVNC_ERR_"),
        )
    }

    @Test
    fun cp6r1S02_commentedOutDefinitionsAreIgnored() {
        val source = """
            // #define DVNC_ERR_AUTH_FAILED 1
            #define DVNC_ERR_UNKNOWN 0 // #define DVNC_ERR_TLS_FAILED 2
            /* #define DVNC_ERR_PROTOCOL_FAILED 3 */
        """.trimIndent()
        val stripped = NativeSourceScanner.stripCComments(source)
        assertEquals(listOf("UNKNOWN" to 0), NativeSourceScanner.defines(stripped, "DVNC_ERR_"))
        assertEquals(source.count { it == '\n' }, stripped.count { it == '\n' })
    }

    @Test
    fun cp6r1S03_blockCommentedMultilineDefinitionsAreIgnored() {
        val source = """
            /*
             * #define DVNC_ERR_AUTH_FAILED 1
             #define DVNC_ERR_TLS_FAILED 2
             */
            #define DVNC_ERR_UNKNOWN 0
        """.trimIndent()
        val stripped = NativeSourceScanner.stripCComments(source)
        assertEquals(listOf("UNKNOWN" to 0), NativeSourceScanner.defines(stripped, "DVNC_ERR_"))
        assertEquals(5, stripped.lines().size)
    }

    @Test
    fun cp6r1S04_commentMarkersInsideStringLiteralsArePreserved() {
        val source = """
            static const char *a = "// not a comment";
            static const char *b = "/* also not a comment */";
            static const char *c = "#define DVNC_ERR_FAKE 9";
            (*env)->GetMethodID(env, cls, "onFrame", "(I)V");
        """.trimIndent()
        val stripped = NativeSourceScanner.stripCComments(source)
        assertTrue(stripped.contains("\"// not a comment\""))
        assertTrue(stripped.contains("\"/* also not a comment */\""))
        assertTrue(stripped.contains("\"#define DVNC_ERR_FAKE 9\""))
        assertEquals(emptyList<Pair<String, Int>>(), NativeSourceScanner.defines(stripped, "DVNC_ERR_"))
        assertEquals(listOf("onFrame" to "(I)V"), NativeSourceScanner.getMethodIds(stripped))
        assertEquals(1, NativeSourceScanner.getMethodIdCallCount(stripped))
    }

    @Test
    fun cp6r1S05_escapedQuotesAndCharLiteralsAreHandled() {
        val source = """
            static const char *q = "say \"// hi\" /* there */";
            static const char slash = '/';
            static const char quote = '"';
            static const char star = '*';
            /* comment */ (*env)->GetMethodID(env, cls, "onKey", "(II)V");
            static const char *tail = "ok";
        """.trimIndent()
        val stripped = NativeSourceScanner.stripCComments(source)
        assertTrue(stripped.contains("\"say \\\"// hi\\\" /* there */\""))
        assertTrue(stripped.contains("'\"'"))
        assertEquals(listOf("onKey" to "(II)V"), NativeSourceScanner.getMethodIds(stripped))
        // No literal content leaks into later lines.
        assertTrue(stripped.contains("static const char *tail = \"ok\";"))
    }

    @Test
    fun cp6r1S06_commentedOutCallbackDeclarationsDoNotCount() {
        val source = """
            // (*env)->GetMethodID(env, cls, "old", "()V");
            /*
            (*env)->GetMethodID(env, cls, "old2", "()V");
            */
            (*env)->GetMethodID(env, cls, "current", "()V");
        """.trimIndent()
        val stripped = NativeSourceScanner.stripCComments(source)
        assertEquals(listOf("current" to "()V"), NativeSourceScanner.getMethodIds(stripped))
        assertEquals(1, NativeSourceScanner.getMethodIdCallCount(stripped))
    }

    @Test
    fun cp6r1S07_commentedOutExportsAndMissingDefinitionsFail() {
        val source = """
            // JNIEXPORT void JNICALL Java_com_vittix_drishtivnc_core_NativeVnc_create(JNIEnv *env) {}
            /* JNIEXPORT void JNICALL Java_com_vittix_drishtivnc_core_NativeVnc_close(JNIEnv *env) {} */
            JNIEXPORT void JNICALL Java_com_vittix_drishtivnc_core_NativeVnc_start(JNIEnv *env) {}
        """.trimIndent()
        val stripped = NativeSourceScanner.stripCComments(source)
        assertEquals(setOf("start"), NativeSourceScanner.nativeVncExports(stripped))
        // A required prefix that is only present in comments yields no definitions.
        assertTrue(NativeSourceScanner.defines(stripped, "DVNC_SECURITY_").isEmpty())
    }

    @Test
    fun cp6r1S08_duplicateConflictingDefinitionsAreDetectable() {
        val source = """
            #define DVNC_ERR_UNKNOWN 0
            #define DVNC_ERR_UNKNOWN 7
            #define DVNC_ERR_TLS_FAILED 2
            #define DVNC_ERR_PROTOCOL 2
        """.trimIndent()
        val stripped = NativeSourceScanner.stripCComments(source)
        val defines = NativeSourceScanner.defines(stripped, "DVNC_ERR_")
        assertEquals(4, defines.size)
        assertNotEquals("Duplicate DVNC_ERR_* names", defines.size, defines.map { it.first }.toSet().size)
        assertNotEquals("Duplicate DVNC_ERR_* values", defines.size, defines.map { it.second }.toSet().size)
    }
}
