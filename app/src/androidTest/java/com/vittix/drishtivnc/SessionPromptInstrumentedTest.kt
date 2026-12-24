package com.vittix.drishtivnc

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vittix.drishtivnc.core.ServerCertificate
import com.vittix.drishtivnc.session.PromptId
import com.vittix.drishtivnc.session.SessionPrompt
import com.vittix.drishtivnc.ui.CertificatePrompt
import com.vittix.drishtivnc.ui.DrishtiTheme
import com.vittix.drishtivnc.ui.SecretPrompt
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** CP-17F: certificate and secret prompts on a 320 dp phone. No server needed. */
@RunWith(AndroidJUnit4::class)
class SessionPromptInstrumentedTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val calls = mutableListOf<String>()

    private fun show(fontScale: Float, content: @Composable () -> Unit) = compose.setContent {
        DrishtiTheme {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                // 320 dp phone minus the sheet's margins.
                Box(Modifier.requiredWidth(264.dp).requiredHeight(460.dp)) { content() }
            }
        }
    }

    private fun certificate(changed: Boolean) = SessionPrompt.Certificate(
        certificate = ServerCertificate(
            certificates = emptyList(),
            subject = "CN=office-workstation.local,O=Example Organization,L=Example City",
            issuer = "CN=office-workstation.local,O=Example Organization,L=Example City",
            notBefore = 0L,
            notAfter = 1L,
            sha256Fingerprint = NEW,
        ),
        changed = changed,
        oldFingerprint = if (changed) OLD else null,
    )

    @Composable
    private fun Certificate(changed: Boolean) = CertificatePrompt(
        prompt = certificate(changed),
        address = "192.168.1.20:5900",
        onTrust = { calls += "trust" },
        onReject = { calls += "reject" },
    )

    @Test
    fun changedCertificateKeepsCancelVisibleAtDoubleFontSize() {
        show(2f) { Certificate(changed = true) }
        compose.onNodeWithTag("rejectCertificate").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithTag("trustNewCertificate").assertIsDisplayed()
        compose.onNodeWithTag("certificateFingerprint").performScrollTo()
            .assertContentDescriptionEquals("New SHA-256 fingerprint, ${NEW.replace(':', ' ')}")
        compose.onNodeWithTag("certificateOldFingerprint").performScrollTo()
            .assertContentDescriptionEquals("Previously trusted SHA-256 fingerprint, ${OLD.replace(':', ' ')}")
        compose.onNodeWithTag("certificateValidity").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("rejectCertificate").assertIsDisplayed().performClick()
        assertEquals(listOf("reject"), calls)
        compose.onNodeWithTag("trustNewCertificate").assertIsNotEnabled()
    }

    @Test
    fun firstCertificateIsAnsweredOnce() {
        show(1f) { Certificate(changed = false) }
        compose.onNodeWithTag("certificateFingerprint").assertIsDisplayed()
        compose.onNodeWithTag("trustCertificate").performClick()
        compose.onNodeWithTag("trustCertificate").assertIsNotEnabled()
        compose.onNodeWithTag("rejectCertificate").assertIsNotEnabled()
        assertEquals(listOf("trust"), calls)
    }

    @Test
    fun secretIsHiddenUntilShownAndTheKeyboardSubmitsIt() {
        var received: CharArray? = null
        var copy: String? = null
        show(1f) {
            Column {
                SecretPrompt(
                    promptId = PromptId(1L),
                    title = "SSH password required",
                    message = "Sign in",
                    notice = null,
                    saveLabel = "Save",
                    defaultSave = false,
                    fieldLabel = "SSH password",
                    fieldTag = "field",
                    saveTag = "save",
                    submitTag = "submit",
                    cancelTag = "cancel",
                    onSubmit = { _, chars, _ ->
                        received = chars
                        copy = String(chars)
                        calls += "submit"
                    },
                    onCancel = { calls += "cancel" },
                )
            }
        }
        fun shownText() = compose.onNodeWithTag("field").fetchSemanticsNode()
            .config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()
        compose.onNodeWithTag("field").performTextInput("throwaway")
        assertFalse("hidden by default", shownText().contains("throwaway"))
        compose.onNodeWithContentDescription("Show SSH password").performClick()
        assertEquals("throwaway", shownText())
        compose.onNodeWithContentDescription("Hide SSH password").performClick()
        assertFalse(shownText().contains("throwaway"))
        compose.onNodeWithTag("field").performImeAction()
        compose.waitForIdle()
        assertEquals("throwaway", copy)
        assertArrayEquals("the buffer is zeroed after submit", CharArray(9), received)
        assertTrue(shownText().isEmpty())
        compose.onNodeWithTag("submit").assertIsNotEnabled()
        assertEquals(listOf("submit"), calls)
    }

    private companion object {
        const val NEW =
            "B8:11:6F:02:DA:57:9C:3E:74:0B:F2:81:CD:49:A6:35:E0:7C:95:22:4D:8B:F1:63:0E:AA:59:C7:30:D2:76:1F"
        const val OLD =
            "7A:2C:91:4E:0F:5B:33:8D:66:1A:C4:9E:20:7F:B1:52:0C:D3:8A:44:E1:9B:5F:72:A0:6D:38:C9:14:BE:55:03"
    }
}
