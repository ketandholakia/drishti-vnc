package com.vittix.drishtivnc.ui

import androidx.compose.runtime.staticCompositionLocalOf

internal data class DrishtiSessionColors(
    val sessionBackground: Int,
    val toolbarSurface: Int,
    val toolbarContent: Int,
    val toolbarContentMuted: Int,
    val primaryAction: Int,
    val onPrimaryAction: Int,
    val secondaryAction: Int,
    val onSecondaryAction: Int,
    val activeModifier: Int,
    val onActiveModifier: Int,
    val connectionProgress: Int,
    val connectedState: Int,
    val warningState: Int,
    val errorState: Int,
    val destructiveAction: Int,
    val onDestructiveAction: Int,
    val disabledControl: Int,
    val disabledContent: Int,
    val focusIndicator: Int,
    val overlayScrim: Int,
    val overlayContent: Int,
    val overlayContentMuted: Int,
    val securityIndicator: Int,
    val securityWarning: Int,
    val securityPending: Int,
)

internal val LightSessionColors = DrishtiSessionColors(
    sessionBackground = 0xFF000000.toInt(),
    toolbarSurface = 0xFFF7F7F2.toInt(),
    toolbarContent = 0xFF1B1B1F.toInt(),
    toolbarContentMuted = 0xFF45464F.toInt(),
    primaryAction = 0xFF0B57D0.toInt(),
    onPrimaryAction = 0xFFFFFFFF.toInt(),
    secondaryAction = 0xFFE2E2E6.toInt(),
    onSecondaryAction = 0xFF1B1B1F.toInt(),
    activeModifier = 0xFFFFD54F.toInt(),
    onActiveModifier = 0xFF1B1B1F.toInt(),
    connectionProgress = 0xFF0B57D0.toInt(),
    connectedState = 0xFF146C2E.toInt(),
    warningState = 0xFF8F4E00.toInt(),
    errorState = 0xFFB3261E.toInt(),
    destructiveAction = 0xFFB3261E.toInt(),
    onDestructiveAction = 0xFFFFFFFF.toInt(),
    disabledControl = 0xFFE0E0E0.toInt(),
    disabledContent = 0xFF5F6368.toInt(),
    focusIndicator = 0xFF0B57D0.toInt(),
    overlayScrim = 0xFF1B1B1F.toInt(),
    overlayContent = 0xFFFFFFFF.toInt(),
    overlayContentMuted = 0xFFE0E0E0.toInt(),
    securityIndicator = 0xFF69F0AE.toInt(),
    securityWarning = 0xFFFFD54F.toInt(),
    securityPending = 0xFF80D8FF.toInt(),
)

internal val DarkSessionColors = DrishtiSessionColors(
    sessionBackground = 0xFF000000.toInt(),
    toolbarSurface = 0xFF1B1B1F.toInt(),
    toolbarContent = 0xFFF5F5F5.toInt(),
    toolbarContentMuted = 0xFFC7C7CC.toInt(),
    primaryAction = 0xFF0B57D0.toInt(),
    onPrimaryAction = 0xFFFFFFFF.toInt(),
    secondaryAction = 0xFF3A3A3F.toInt(),
    onSecondaryAction = 0xFFF5F5F5.toInt(),
    activeModifier = 0xFFFFD54F.toInt(),
    onActiveModifier = 0xFF1B1B1F.toInt(),
    connectionProgress = 0xFFA8C7FA.toInt(),
    connectedState = 0xFF6DD58C.toInt(),
    warningState = 0xFFFFD54F.toInt(),
    errorState = 0xFFFFB4AB.toInt(),
    destructiveAction = 0xFFB3261E.toInt(),
    onDestructiveAction = 0xFFFFFFFF.toInt(),
    disabledControl = 0xFF2C2C31.toInt(),
    disabledContent = 0xFF9A9AA0.toInt(),
    focusIndicator = 0xFFA8C7FA.toInt(),
    overlayScrim = 0xFF1B1B1F.toInt(),
    overlayContent = 0xFFFFFFFF.toInt(),
    overlayContentMuted = 0xFFE0E0E0.toInt(),
    securityIndicator = 0xFF69F0AE.toInt(),
    securityWarning = 0xFFFFD54F.toInt(),
    securityPending = 0xFF80D8FF.toInt(),
)

internal val LocalDrishtiSessionColors = staticCompositionLocalOf { DarkSessionColors }

internal object Contrast {
    fun luminance(argb: Int): Double {
        val r = linear((argb ushr 16) and 0xFF)
        val g = linear((argb ushr 8) and 0xFF)
        val b = linear(argb and 0xFF)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    fun ratio(first: Int, second: Int): Double {
        val a = luminance(first)
        val b = luminance(second)
        return (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05)
    }

    fun composite(foreground: Int, background: Int): Int {
        val alpha = ((foreground ushr 24) and 0xFF) / 255.0
        val inv = 1.0 - alpha
        val r = (((foreground ushr 16) and 0xFF) * alpha + ((background ushr 16) and 0xFF) * inv).toInt()
        val g = (((foreground ushr 8) and 0xFF) * alpha + ((background ushr 8) and 0xFF) * inv).toInt()
        val b = ((foreground and 0xFF) * alpha + (background and 0xFF) * inv).toInt()
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun isOpaque(argb: Int): Boolean = ((argb ushr 24) and 0xFF) == 0xFF

    private fun linear(channel: Int): Double {
        val s = channel / 255.0
        return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4)
    }
}
