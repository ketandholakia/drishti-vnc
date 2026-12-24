package com.vittix.drishtivnc.ui

import android.annotation.SuppressLint
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * CP-10 window width classes, derived from the available window width in dp
 * (not device type or orientation), matching Material window size classes.
 */
internal enum class WindowWidthClass {
    COMPACT,
    MEDIUM,
    EXPANDED,
}

internal object AdaptiveLayout {
    const val MEDIUM_MIN_WIDTH_DP = 600
    const val EXPANDED_MIN_WIDTH_DP = 840
    const val READABLE_MAX_WIDTH_DP = 720
    const val COMPACT_HEIGHT_MAX_DP = 480

    fun classify(widthDp: Float): WindowWidthClass = when {
        widthDp < MEDIUM_MIN_WIDTH_DP -> WindowWidthClass.COMPACT
        widthDp < EXPANDED_MIN_WIDTH_DP -> WindowWidthClass.MEDIUM
        else -> WindowWidthClass.EXPANDED
    }

    /** Maximum content width for single-column screens so forms do not stretch. */
    fun contentMaxWidthDp(windowWidthDp: Float): Float = when (classify(windowWidthDp)) {
        WindowWidthClass.COMPACT -> windowWidthDp
        WindowWidthClass.MEDIUM -> minOf(windowWidthDp, READABLE_MAX_WIDTH_DP.toFloat())
        WindowWidthClass.EXPANDED -> READABLE_MAX_WIDTH_DP.toFloat()
    }

    /** Horizontal gutter for the session chrome; wider windows leave more room. */
    fun sessionGutterDp(windowWidthDp: Float): Float = when (classify(windowWidthDp)) {
        WindowWidthClass.COMPACT -> 8f
        WindowWidthClass.MEDIUM -> 16f
        WindowWidthClass.EXPANDED -> 24f
    }

    /**
     * Short, wide windows (phone landscape) put the typing field next to the
     * toolbar: above the on-screen keyboard there is no height for both. Uses
     * the window size, which the keyboard does not change, so the field never
     * moves while it has the input focus.
     */
    fun typingFieldBesideToolbar(windowWidthDp: Float, windowHeightDp: Float): Boolean =
        classify(windowWidthDp) != WindowWidthClass.COMPACT && windowHeightDp < COMPACT_HEIGHT_MAX_DP

    /** Horizontal gutter for the connection dashboard and other list surfaces. */
    fun dashboardGutterDp(windowWidthDp: Float): Float = when (classify(windowWidthDp)) {
        WindowWidthClass.COMPACT -> 16f
        WindowWidthClass.MEDIUM -> 20f
        WindowWidthClass.EXPANDED -> 24f
    }

    /** Maximum width of one connection card; wider windows keep one readable column. */
    fun dashboardContentMaxWidthDp(windowWidthDp: Float): Float =
        contentMaxWidthDp(windowWidthDp)
}

@SuppressLint("ConfigurationScreenWidthHeight")
@Composable
internal fun rememberWindowWidthDp(): Float {
    val containerSize = LocalWindowInfo.current.containerSize
    if (containerSize.width > 0) {
        return with(LocalDensity.current) { containerSize.width.toDp().value }
    }
    return LocalConfiguration.current.screenWidthDp.toFloat()
}

@SuppressLint("ConfigurationScreenWidthHeight")
@Composable
internal fun rememberWindowHeightDp(): Float {
    val containerSize = LocalWindowInfo.current.containerSize
    if (containerSize.height > 0) {
        return with(LocalDensity.current) { containerSize.height.toDp().value }
    }
    return LocalConfiguration.current.screenHeightDp.toFloat()
}

@Composable
internal fun rememberWindowWidthClass(): WindowWidthClass =
    AdaptiveLayout.classify(rememberWindowWidthDp())

@Composable
internal fun rememberAdaptiveContentMaxWidth(): Dp {
    val width = rememberWindowWidthDp()
    return if (width <= 0f) Dp.Unspecified else AdaptiveLayout.contentMaxWidthDp(width).dp
}
