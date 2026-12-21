package com.vittix.drishtivnc.ui

import android.view.Window
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Toggles immersive fullscreen through WindowInsetsControllerCompat. Only
 * system-bar visibility and behaviour are touched; FLAG_SECURE ownership stays
 * with ScreenPrivacy.
 */
class ImmersiveModeController(private val window: Window) {
    private var active = false

    val isImmersive: Boolean get() = active

    fun enter() {
        if (active) return
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        active = true
    }

    fun exit() {
        if (!active) return
        WindowCompat.getInsetsController(window, window.decorView)
            .show(WindowInsetsCompat.Type.systemBars())
        active = false
    }

    fun toggle(): Boolean {
        if (active) exit() else enter()
        return active
    }
}
