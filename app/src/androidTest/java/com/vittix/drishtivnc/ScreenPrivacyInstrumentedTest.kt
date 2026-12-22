package com.vittix.drishtivnc

import android.view.View
import android.view.ViewParent
import android.view.Window
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogWindowProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vittix.drishtivnc.ui.ScreenPrivacy
import com.vittix.drishtivnc.ui.SecureScreen
import com.vittix.drishtivnc.ui.secureDialogProperties
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicReference

/** DV-03 CP-3: FLAG_SECURE application, nesting, preservation and lifecycle (DV-RISK-004). */
@RunWith(AndroidJUnit4::class)
class ScreenPrivacyInstrumentedTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun Window.isSecure(): Boolean =
        (attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0

    private fun windowOfComposeView(view: View): Window {
        var parent: ViewParent? = view.parent
        while (parent != null) {
            if (parent is DialogWindowProvider) return parent.window
            parent = parent.parent
        }
        error("Compose view is not hosted in a DialogWindowProvider")
    }

    @Test
    fun cp3I01_secureScreenSetsFlagAndReleasesOnDispose() {
        val visible = mutableStateOf(true)
        compose.setContent {
            if (visible.value) SecureScreen()
            Box(Modifier.fillMaxSize())
        }
        compose.waitForIdle()
        assertTrue(compose.activity.window.isSecure())

        compose.runOnUiThread { visible.value = false }
        compose.waitForIdle()
        assertFalse(compose.activity.window.isSecure())
    }

    @Test
    fun cp3I02_preexistingSecureFlagIsPreserved() {
        compose.runOnUiThread { compose.activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) }
        val visible = mutableStateOf(true)
        compose.setContent {
            if (visible.value) SecureScreen()
            Box(Modifier.fillMaxSize())
        }
        compose.waitForIdle()
        compose.runOnUiThread { visible.value = false }
        compose.waitForIdle()
        assertTrue("pre-existing FLAG_SECURE must survive release", compose.activity.window.isSecure())
    }

    @Test
    fun cp3I03_nestedSecureScreensKeepProtectionUntilLastReleases() {
        val firstVisible = mutableStateOf(true)
        compose.setContent {
            if (firstVisible.value) SecureScreen()
            SecureScreen()
            Box(Modifier.fillMaxSize())
        }
        compose.waitForIdle()
        assertTrue(compose.activity.window.isSecure())

        compose.runOnUiThread { firstVisible.value = false }
        compose.waitForIdle()
        assertTrue("outer SecureScreen still owns the flag", compose.activity.window.isSecure())
    }

    @Test
    fun cp3I04_rotationRetainsProtection() {
        compose.setContent {
            SecureScreen()
            Box(Modifier.fillMaxSize())
        }
        compose.waitForIdle()
        assertTrue(compose.activity.window.isSecure())
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
        compose.setContent {
            SecureScreen()
            Box(Modifier.fillMaxSize())
        }
        compose.waitForIdle()
        assertTrue("recreated activity must be protected again", compose.activity.window.isSecure())
    }

    @Test
    fun cp3I05_repeatedAcquireReleaseIsIdempotent() {
        compose.setContent { Box(Modifier.fillMaxSize()) }
        compose.waitForIdle()
        val view = compose.activity.findViewById<View>(android.R.id.content)
        val token = Any()
        compose.runOnUiThread {
            ScreenPrivacy.acquire(view, token)
            ScreenPrivacy.acquire(view, token)
        }
        compose.waitForIdle()
        assertTrue(compose.activity.window.isSecure())
        compose.runOnUiThread {
            ScreenPrivacy.release(view, token)
            ScreenPrivacy.release(view, token)
        }
        compose.waitForIdle()
        assertFalse(compose.activity.window.isSecure())
    }

    @Test
    fun cp3I06_secureDialogWindowReceivesFlag() {
        val dialogView = AtomicReference<View?>(null)
        compose.setContent {
            Dialog(onDismissRequest = {}, properties = secureDialogProperties()) {
                val view = LocalView.current
                SideEffect { dialogView.set(view) }
                Box(Modifier.size(80.dp))
            }
        }
        compose.waitForIdle()
        val view = dialogView.get()
        assertNotNull("dialog content should be composed", view)
        val window = windowOfComposeView(view!!)
        assertTrue("dialog window must have FLAG_SECURE", window.isSecure())
    }
}
