package com.vittix.drishtivnc.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * DV-03 CP-3 guard against regressions in the prompt-state and screen-privacy
 * wiring (DV-RISK-002/004). Compose runtime state cannot be observed from a
 * plain JVM test, so this asserts the source contract; the runtime behaviour is
 * covered by the instrumentation tests and device qualification.
 */
class SessionPromptStateContractTest {

    private fun repoFile(relative: String): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val candidate = File(dir, relative)
            if (candidate.isFile) return candidate
            dir = dir.parentFile
        }
        error("Could not find $relative from ${File("").absolutePath}")
    }

    private fun functionBody(source: String, signature: String): String {
        val start = source.indexOf(signature)
        assertTrue("missing $signature", start >= 0)
        val bodyStart = source.indexOf('{', start)
        var depth = 0
        var index = bodyStart
        while (index < source.length) {
            when (source[index]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return source.substring(bodyStart, index + 1)
                }
            }
            index++
        }
        error("unterminated $signature")
    }

    private fun dialogSource(): String = listOf("SessionScreen.kt", "SessionDialogs.kt").joinToString("\n") {
        repoFile("app/src/main/java/com/vittix/drishtivnc/ui/$it").readText()
    }

    @Test
    fun cp3U01_secretPromptStateIsNotSaveable() {
        val source = dialogSource()
        val secret = functionBody(source, "fun SecretPrompt(")
        assertFalse("secret value must not use rememberSaveable", secret.contains("rememberSaveable"))
        assertTrue(secret.contains("var value by remember(promptId)"))
        assertTrue(secret.contains("DisposableEffect(promptId)"))
        assertTrue(secret.contains("chars.fill("))
        assertTrue(secret.contains("value = \"\""))

        val password = functionBody(source, "fun PasswordPrompt(")
        assertFalse("password must not use rememberSaveable", password.contains("rememberSaveable"))
        assertTrue(password.contains("var password by remember(promptId)"))
        assertTrue(password.contains("DisposableEffect(promptId)"))
        assertTrue(password.contains("chars.fill("))
        assertTrue(password.contains("password = \"\""))
    }

    @Test
    fun cp3U02_secretPromptsSubmitMutableBuffers() {
        val source = dialogSource()
        assertFalse(source.contains("onSubmitPassword: (PromptId, String, Boolean) -> Unit"))
        assertFalse(source.contains("onSshPasswordSubmit: (PromptId, String, Boolean) -> Unit"))
        assertFalse(source.contains("onSshPassphraseSubmit: (PromptId, String, Boolean) -> Unit"))
        assertTrue(source.contains("onSubmitPassword: (PromptId, CharArray, Boolean) -> Unit"))
        assertTrue(source.contains("onSshPasswordSubmit: (PromptId, CharArray, Boolean) -> Unit"))
        assertTrue(source.contains("onSshPassphraseSubmit: (PromptId, CharArray, Boolean) -> Unit"))
    }

    @Test
    fun cp3U03_sensitiveScreensApplySecureScreen() {
        val session = repoFile("app/src/main/java/com/vittix/drishtivnc/ui/SessionScreen.kt").readText()
        assertTrue(functionBody(session, "fun SessionScreen(").contains("SecureScreen()"))

        val profile = repoFile("app/src/main/java/com/vittix/drishtivnc/ui/ProfileEditorScreen.kt").readText()
        val editor = functionBody(profile, "fun ProfileEditorScreen(")
        assertTrue(editor.contains("SecureScreen()"))
        assertTrue(editor.contains("pendingKeyText = null"))
    }

    @Test
    fun cp3U04_sshSecretInputRedactsToString() {
        val source = repoFile("session/src/main/java/com/vittix/drishtivnc/session/SessionPrompt.kt").readText()
        assertTrue(source.contains("class SshSecretInput("))
        assertFalse(source.contains("data class SshSecretInput"))
        assertTrue(source.contains("override fun toString()"))
        assertFalse(source.contains("fun toString(): String = \"SshSecretInput(value="))
    }
}
