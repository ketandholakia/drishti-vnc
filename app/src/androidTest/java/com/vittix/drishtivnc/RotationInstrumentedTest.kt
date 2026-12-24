package com.vittix.drishtivnc

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.SystemClock
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.vittix.drishtivnc.core.KeySyms
import com.vittix.drishtivnc.data.ConnectionProfile
import com.vittix.drishtivnc.data.DrishtiDatabase
import com.vittix.drishtivnc.session.SessionViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Turning the phone keeps the running session and unsaved edits (embedded RFB server). */
@RunWith(AndroidJUnit4::class)
class RotationInstrumentedTest {

    @get:Rule(order = 0)
    val localNetworkAccess = localNetworkPermissionRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val repository =
        DrishtiDatabase.repository(InstrumentationRegistry.getInstrumentation().targetContext)
    private val name = "Rotation ${System.currentTimeMillis() % 100000}"
    private lateinit var server: RfbTestServer
    private var profileId = 0L

    @Before
    fun setUp() {
        server = RfbTestServer(width = 512, height = 512)
        server.start()
        profileId = runBlocking {
            repository.save(ConnectionProfile(name = name, host = "127.0.0.1", port = server.port))
        }
    }

    @After
    fun tearDown() {
        runBlocking { repository.delete(profileId) }
        server.stop()
    }

    private fun rotate(orientation: Int, expected: Int) {
        compose.activityRule.scenario.onActivity { it.requestedOrientation = orientation }
        val deadline = SystemClock.uptimeMillis() + 10_000
        var current = 0
        while (current != expected && SystemClock.uptimeMillis() < deadline) {
            Thread.sleep(100)
            compose.activityRule.scenario.onActivity { current = it.resources.configuration.orientation }
        }
        check(current == expected) { "the window did not rotate" }
    }

    private fun landscape() =
        rotate(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE, Configuration.ORIENTATION_LANDSCAPE)

    private fun portrait() =
        rotate(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, Configuration.ORIENTATION_PORTRAIT)

    private fun session() = run {
        var model: SessionViewModel? = null
        compose.activityRule.scenario.onActivity { model = ViewModelProvider(it)[SessionViewModel::class.java] }
        model!!.activeSession.value
    }

    private fun scrollToProfile() = compose.waitUntil(10_000) {
        runCatching {
            compose.onNodeWithTag("connectionList").performScrollToNode(hasTestTag("connectionItem-$name"))
        }.isSuccess
    }

    private fun connect() {
        scrollToProfile()
        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithTag("connectionItem-$name").performClick()
            waitForTagWithManualClock(compose, "transportConsentContinue", 30_000)
            compose.onNodeWithTag("transportConsentContinue").performClick()
            compose.mainClock.advanceTimeBy(100)
            waitForTagWithManualClock(compose, "sessionToolbar", 30_000)
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    private fun barsVisible(): Boolean {
        var visible = false
        compose.activityRule.scenario.onActivity {
            visible = ViewCompat.getRootWindowInsets(it.window.decorView)
                ?.isVisible(WindowInsetsCompat.Type.statusBars()) == true
        }
        return visible
    }

    @Test
    fun fullscreenIsKeptAndHeldKeyIsReleasedOnRotation() {
        connect()
        compose.onNodeWithTag("extraKeysButton", useUnmergedTree = true).performClick()
        compose.onNodeWithTag("extraKey-Ctrl", useUnmergedTree = true).performClick()
        compose.waitUntil(5_000) { RfbTestServer.KeyEvent(KeySyms.CONTROL_L, true) in server.keyEvents() }
        compose.onNodeWithTag("immersiveButton", useUnmergedTree = true).performClick()
        compose.waitUntil(5_000) { !barsVisible() }
        assertEquals("still held", RfbTestServer.KeyEvent(KeySyms.CONTROL_L, true), server.keyEvents().last())
        landscape()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("exitFullscreenButton", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitUntil(5_000) { !barsVisible() }
        compose.waitUntil(5_000) { server.keyEvents().last() == RfbTestServer.KeyEvent(KeySyms.CONTROL_L, false) }
        compose.onNodeWithTag("exitFullscreenButton", useUnmergedTree = true).performClick()
        compose.waitUntil(5_000) { barsVisible() }
    }

    @Test
    fun runningSessionSurvivesRotation() {
        connect()
        val before = session()
        assertNotNull(before)
        for (turn in listOf(::landscape, ::portrait)) {
            turn()
            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("sessionToolbar").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("disconnectButton", useUnmergedTree = true).assertIsDisplayed()
            assertSame("the same connection goes on", before, session())
        }
        compose.onNodeWithTag("disconnectButton").performClick()
        compose.onNodeWithTag("confirmDisconnect").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("addProfile").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun unsavedEditsOfAnExistingProfileSurviveRotation() {
        scrollToProfile()
        compose.onNodeWithTag("profileMenu-$profileId").performClick()
        compose.onNodeWithTag("editProfile").performClick()
        compose.onNodeWithTag("profileName").performTextInput("edited ")
        landscape()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("profileName").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("profileName").assertTextContains("edited ", substring = true)
        compose.onNodeWithTag("saveProfile").assertIsDisplayed()
        portrait()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("profileName").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("profileName").assertTextContains("edited ", substring = true)
        compose.onNodeWithTag("profileBack").performClick()
    }
}
