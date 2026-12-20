package com.vittix.drishtivnc.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Looper
import android.view.View
import android.view.ViewParent
import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.SecureFlagPolicy
import java.util.WeakHashMap

/**
 * Window-level FLAG_SECURE policy (DV-RISK-004).
 *
 * One shared activity/dialog window can host several protected surfaces at
 * once (for example the session screen and a credential prompt). Each surface
 * acquires a unique token, so closing one surface never removes protection
 * still required by another, and a flag owned by some other component before
 * we touched the window is preserved.
 *
 * The registry is keyed weakly by [Window]; the stored [WindowState] holds only
 * ownership bookkeeping, never a reference to the key or an Activity.
 */
object ScreenPrivacy {
    private class WindowState(val owners: SecureFlagOwners)

    // Guards registry access; window flag mutations run on the main thread.
    private val states = WeakHashMap<Window, WindowState>()

    /** Acquires protection for the window hosting [view]; safe to repeat. */
    fun acquire(view: View, token: Any) = update(view, token, acquire = true)

    /** Releases [token]; clears the flag only when we added it and no owner remains. */
    fun release(view: View, token: Any) = update(view, token, acquire = false)

    private fun update(view: View, token: Any, acquire: Boolean) {
        val window = windowOf(view) ?: return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            apply(window, token, acquire)
        } else {
            // Window flag operations must run on the UI thread; View.post keeps
            // ordering with the view lifecycle and defers until attach if needed.
            view.post { apply(window, token, acquire) }
        }
    }

    private fun apply(window: Window, token: Any, acquire: Boolean) {
        synchronized(states) {
            val existing = states[window]
            val state = when {
                existing != null -> existing
                acquire -> WindowState(SecureFlagOwners(isFlagSecure(window))).also { states[window] = it }
                else -> return
            }
            val action = if (acquire) state.owners.acquire(token) else state.owners.release(token)
            when (action) {
                SecureFlagOwners.Action.SET_FLAG ->
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                SecureFlagOwners.Action.CLEAR_FLAG ->
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                SecureFlagOwners.Action.NONE -> Unit
            }
            if (!state.owners.isProtected) {
                // Drops the weak entry; a later acquire re-reads the window's real flags.
                states.remove(window)
            }
        }
    }

    private fun isFlagSecure(window: Window): Boolean =
        (window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0

    private fun windowOf(view: View): Window? {
        var parent: ViewParent? = view.parent
        while (parent != null) {
            if (parent is DialogWindowProvider) return parent.window
            parent = parent.parent
        }
        var context: Context? = view.context
        while (context is ContextWrapper) {
            if (context is Activity) return context.window
            context = context.baseContext
        }
        return null
    }
}

/**
 * Marks the current surface's window secure (FLAG_SECURE) for as long as this
 * composable stays in the composition. Acquires in the first effect pass, which
 * runs before the frame is drawn; the token is unique per composition instance
 * and released on disposal, rotation, or lifecycle destruction.
 */
@Composable
fun SecureScreen() {
    val view = LocalView.current
    val token = remember { Any() }
    DisposableEffect(view, token) {
        ScreenPrivacy.acquire(view, token)
        onDispose { ScreenPrivacy.release(view, token) }
    }
}

/**
 * Supported Compose configuration for a sensitive dialog: marks the dialog's
 * own window secure before it is shown and inherits the host window's policy.
 */
fun secureDialogProperties(): DialogProperties =
    DialogProperties(securePolicy = SecureFlagPolicy.SecureOn)
