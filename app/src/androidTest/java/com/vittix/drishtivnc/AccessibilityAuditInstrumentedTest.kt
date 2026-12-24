package com.vittix.drishtivnc

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.vittix.drishtivnc.core.ServerCertificate
import com.vittix.drishtivnc.data.ConnectionProfile
import com.vittix.drishtivnc.data.DrishtiDatabase
import com.vittix.drishtivnc.input.TouchStyle
import com.vittix.drishtivnc.session.PromptId
import com.vittix.drishtivnc.session.SessionPrompt
import com.vittix.drishtivnc.session.SessionViewModel
import com.vittix.drishtivnc.ui.AboutScreen
import com.vittix.drishtivnc.ui.CertificatePrompt
import com.vittix.drishtivnc.ui.ConnectionListScreen
import com.vittix.drishtivnc.ui.DrishtiTheme
import com.vittix.drishtivnc.ui.ExtraKeysRow
import com.vittix.drishtivnc.ui.HeldModifiers
import com.vittix.drishtivnc.ui.ModifierKey
import com.vittix.drishtivnc.ui.ModifierKeys
import com.vittix.drishtivnc.ui.ProfileEditorScreen
import com.vittix.drishtivnc.ui.ScrollStrip
import com.vittix.drishtivnc.ui.SecretPrompt
import com.vittix.drishtivnc.ui.SessionScreen
import com.vittix.drishtivnc.ui.SessionToolbar
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * CP-17H: every screen at 100 to 200 % text size on a 320 dp phone. Whatever
 * can be tapped needs a name, a role and 48 dp, and no text may be cut off.
 */
@RunWith(AndroidJUnit4::class)
class AccessibilityAuditInstrumentedTest {

    @get:Rule(order = 0)
    val localNetworkAccess = localNetworkPermissionRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val problems = sortedSetOf<String>()
    private var widthDp by mutableStateOf(320f)
    private var fontScale by mutableStateOf(1f)
    private var screen by mutableStateOf<Pair<String, @Composable () -> Unit>>("" to {})

    private fun host() = compose.setContent {
        val window = compose.activity.window.decorView.width
        CompositionLocalProvider(LocalDensity provides Density(window / widthDp, fontScale)) {
            DrishtiTheme { key(screen.first) { screen.second() } }
        }
    }

    private fun audit(where: String) {
        val every = SemanticsMatcher("any node") { true }
        val at = "$where at ${widthDp.toInt()} dp, text x$fontScale"
        compose.onAllNodes(every).fetchSemanticsNodes().forEach { node ->
            val config = node.config
            val field = config.contains(SemanticsActions.SetText)
            if (!config.contains(SemanticsActions.OnClick) && !field) return@forEach
            val name = nameOf(node)
            if (name.isBlank()) problems += "$at: no name on ${tagOf(node)}"
            if (!field && config.getOrNull(SemanticsProperties.Role) == null) {
                problems += "$at: no role on '$name' ${tagOf(node)}"
            }
            // Menus and dialogs are windows with a density of their own.
            val density = node.layoutInfo.density.density
            val touch = node.touchBoundsInRoot
            val width = maxOf(node.size.width.toFloat(), touch.width) / density
            val height = maxOf(node.size.height.toFloat(), touch.height) / density
            if (width < 47.5f || height < 47.5f) {
                problems += "$at: '$name' ${tagOf(node)} is only ${width.toInt()} x ${height.toInt()} dp"
            }
        }
        compose.onAllNodes(every, useUnmergedTree = true).fetchSemanticsNodes().forEach { node ->
            val results = mutableListOf<TextLayoutResult>()
            node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
            val layout = results.firstOrNull() ?: return@forEach
            val text = layout.layoutInput.text.text
            // Not hasVisualOverflow: on a layout read this way it is also true for text that fits.
            val scrolls = node.config.contains(SemanticsProperties.VerticalScrollAxisRange) ||
                node.config.contains(SemanticsActions.SetText)
            val cut = !scrolls && (
                layout.multiParagraph.didExceedMaxLines ||
                    layout.multiParagraph.height > node.size.height + 1.5f ||
                    (0 until layout.lineCount).any {
                        layout.isLineEllipsized(it) ||
                            layout.getLineRight(it) - layout.getLineLeft(it) > node.size.width + 1.5f
                    }
                )
            if (cut) problems += "$at: text cut off: '${text.take(60)}'"
            // A short label split inside a word is as hard to read as a cut one.
            val split = (0 until layout.lineCount - 1).any {
                val end = layout.getLineEnd(it)
                end in 1 until text.length && text[end - 1].isLetter() && text[end].isLetter()
            }
            if (split && text.length < 40 && '.' !in text) problems += "$at: word split: '$text'"
        }
    }

    private fun nameOf(node: SemanticsNode): String =
        (
            node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
                node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
            ).joinToString(" ")

    private fun tagOf(node: SemanticsNode): String {
        fun find(n: SemanticsNode): String? =
            n.config.getOrNull(SemanticsProperties.TestTag) ?: n.children.firstNotNullOfOrNull(::find)
        return "[${find(node) ?: "untagged"}]"
    }

    private fun eachSize(widths: List<Float> = listOf(320f), check: () -> Unit) {
        for (width in widths) {
            for (scale in listOf(1f, 1.3f, 1.5f, 2f)) {
                compose.runOnUiThread {
                    widthDp = width
                    fontScale = scale
                }
                compose.waitForIdle()
                check()
            }
        }
    }

    private fun show(name: String, content: @Composable () -> Unit) {
        compose.runOnUiThread { screen = name to content }
        compose.waitForIdle()
    }

    private fun assertClean() = assertTrue(problems.joinToString("\n", "${problems.size} problems\n"), problems.isEmpty())

    private val profiles = listOf(
        ConnectionProfile(id = 1, name = "Office Workstation", host = "192.168.1.20", username = "operator", lastUsedAt = 5L),
        ConnectionProfile(id = 2, name = "Development Server", host = "dev.example.net", port = 5901, sshEnabled = true),
        ConnectionProfile(id = 3, name = "Mac", host = "10.0.0.42"),
    )

    @Test
    fun dashboard() {
        host()
        show("list") { ConnectionListScreen(profiles, {}, {}, {}, {}, {}) }
        eachSize(listOf(320f, 411f, 900f)) {
            audit("list")
            val lists = compose.onAllNodes(hasScrollToIndexAction()).fetchSemanticsNodes().size
            if (lists == 1) {
                compose.onNode(hasScrollToIndexAction()).performScrollToIndex(5)
                audit("list end")
                compose.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
            }
        }
        compose.runOnUiThread { widthDp = 320f }
        compose.onNodeWithTag("profileMenu-1").performClick()
        audit("connection menu")
        compose.onNodeWithTag("deleteProfile").performClick()
        audit("delete question")
        compose.onNodeWithTag("cancelDelete").performClick()
        show("empty") { ConnectionListScreen(emptyList(), {}, {}, {}, {}, {}) }
        eachSize { audit("empty list") }
        assertClean()
    }

    @Test
    fun editorAndAbout() {
        host()
        val repository = DrishtiDatabase.repository(context)
        show("editor") { ProfileEditorScreen(initial = profiles[1], repository = repository, onDone = {}) }
        eachSize { audit("editor") }
        show("new") { ProfileEditorScreen(initial = null, repository = repository, onDone = {}) }
        eachSize { audit("new connection") }
        show("about") { AboutScreen(onBack = {}) }
        eachSize { audit("about") }
        assertClean()
    }

    @Test
    fun sessionControls() {
        host()
        val keys = ModifierKeys { _, _ -> }
        compose.runOnUiThread { ModifierKey.entries.forEach { keys.toggle(it) } }
        show("controls") {
            Column(Modifier.padding(8.dp)) {
                HeldModifiers(keys)
                ScrollStrip({}, {}, {}, {})
                ExtraKeysRow(keys, onKey = {}, onKeyRepeat = {}, onKeyRepeatEnd = {})
                SessionToolbar(
                    fitMode = true, keyboardVisible = false, extraKeysVisible = true, scrollVisible = true,
                    immersive = false, touchStyle = TouchStyle.TOUCHPAD,
                    onKeyboard = {}, onExtraKeys = {}, onScroll = {}, onZoom = {}, onImmersive = {},
                    onTouchStyle = {}, onCtrlAltDel = {}, onSendClipboard = {}, onDisconnect = {},
                )
            }
        }
        eachSize { audit("session controls") }
        compose.onNodeWithTag("moreButton").performClick()
        eachSize { audit("session menu") }
        assertClean()
    }

    @Test
    fun prompts() {
        host()
        val certificate = ServerCertificate(
            certificates = emptyList(), subject = "CN=office.local", issuer = "CN=office.local",
            notBefore = 0L, notAfter = 1L, sha256Fingerprint = List(32) { "AB" }.joinToString(":"),
        )
        for (changed in listOf(false, true)) {
            show("certificate $changed") {
                CertificatePrompt(
                    prompt = SessionPrompt.Certificate(certificate, changed, certificate.sha256Fingerprint.takeIf { changed }),
                    address = "192.168.1.20:5900", onTrust = {}, onReject = {},
                )
            }
            eachSize { audit("certificate changed=$changed") }
        }
        show("secret") {
            Column {
                SecretPrompt(
                    promptId = PromptId(1L), title = "Password required", message = "Sign in", notice = null,
                    saveLabel = "Save password", defaultSave = false, fieldLabel = "Password", fieldTag = "field",
                    saveTag = "save", submitTag = "submit", cancelTag = "cancel", onSubmit = { _, _, _ -> }, onCancel = {},
                )
            }
        }
        eachSize { audit("password") }
        assertClean()
    }

    @Test
    fun connectingAndRunningSession() {
        val server = RfbTestServer(width = 512, height = 512)
        server.start()
        val viewModel = SessionViewModel(DrishtiDatabase.repository(context))
        try {
            host()
            compose.mainClock.autoAdvance = false
            compose.runOnUiThread {
                fontScale = 2f
                screen = "session" to {
                    SessionScreen(viewModel, ConnectionProfile(name = "Office", host = "127.0.0.1", port = server.port), {})
                }
            }
            waitForTagWithManualClock(compose, "transportConsentContinue", 30_000)
            audit("unencrypted question")
            compose.onNodeWithTag("transportConsentContinue").performClick()
            compose.mainClock.advanceTimeBy(100)
            waitForTagWithManualClock(compose, "sessionToolbar", 30_000)
            compose.mainClock.autoAdvance = true
            compose.waitForIdle()
            audit("running session")
            compose.onNodeWithTag("disconnectButton").performClick()
            compose.waitForIdle()
            audit("disconnect question")
        } finally {
            compose.mainClock.autoAdvance = true
            compose.runOnUiThread { viewModel.disconnect() }
            server.stop()
        }
        assertClean()
    }
}
