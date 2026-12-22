package com.vittix.drishtivnc.ui

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

/** CP-10 spacing scale. Every padding and gap in new UI code comes from here. */
internal object DrishtiSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val xxxl = 32.dp

    val scale = listOf(4, 8, 12, 16, 20, 24, 32)
}

/** CP-10 corner scale. */
internal object DrishtiRadius {
    val small = 8.dp
    val standard = 12.dp
    val card = 16.dp
    val prominent = 20.dp

    val scale = listOf(8, 12, 16, 20)
}

/**
 * CP-10 application semantic colour tokens. Session surfaces keep using
 * [DrishtiSessionColors]; these cover the list, profile, settings and dialog
 * surfaces. All text pairs are contrast-tested in [DrishtiTokensTest].
 */
internal data class DrishtiAppColors(
    val primary: Int,
    val onPrimary: Int,
    val secondary: Int,
    val onSecondary: Int,
    val background: Int,
    val onBackground: Int,
    val surface: Int,
    val onSurface: Int,
    val surfaceContainer: Int,
    val onSurfaceContainer: Int,
    val outline: Int,
    val connected: Int,
    val connecting: Int,
    val disconnected: Int,
    val warning: Int,
    val error: Int,
    val secureConnection: Int,
    val unencryptedConnection: Int,
    val toolbarBackground: Int,
    val toolbarContent: Int,
    val activeModifier: Int,
    val onActiveModifier: Int,
    val focusIndicator: Int,
    val primaryContainer: Int,
    val onPrimaryContainer: Int,
    val secondaryContainer: Int,
    val onSecondaryContainer: Int,
    val surfaceContainerHigh: Int,
    val surfaceContainerHighest: Int,
    val muted: Int,
    val divider: Int,
    val errorContainer: Int,
    val onErrorContainer: Int,
    val connectedContainer: Int,
    val onConnectedContainer: Int,
    val warningContainer: Int,
    val onWarningContainer: Int,
)

/** CP-17 elevation scale (two levels, matching the approved design system). */
internal object DrishtiElevation {
    val level1 = 1.dp
    val level2 = 6.dp

    val scale = listOf(1, 6)
}

internal val LightAppColors = DrishtiAppColors(
    primary = 0xFF3949AB.toInt(),
    onPrimary = 0xFFFFFFFF.toInt(),
    secondary = 0xFF00796B.toInt(),
    onSecondary = 0xFFFFFFFF.toInt(),
    background = 0xFFF7F8FC.toInt(),
    onBackground = 0xFF111318.toInt(),
    surface = 0xFFFFFFFF.toInt(),
    onSurface = 0xFF111318.toInt(),
    surfaceContainer = 0xFFEEF0F8.toInt(),
    onSurfaceContainer = 0xFF111318.toInt(),
    outline = 0xFF74777F.toInt(),
    connected = 0xFF146C2E.toInt(),
    connecting = 0xFF0B57D0.toInt(),
    disconnected = 0xFF5F6368.toInt(),
    warning = 0xFF8F4E00.toInt(),
    error = 0xFFB3261E.toInt(),
    secureConnection = 0xFF146C2E.toInt(),
    unencryptedConnection = 0xFF8F4E00.toInt(),
    toolbarBackground = 0xFFF7F7F2.toInt(),
    toolbarContent = 0xFF1B1B1F.toInt(),
    activeModifier = 0xFFFFD54F.toInt(),
    onActiveModifier = 0xFF1B1B1F.toInt(),
    focusIndicator = 0xFF0B57D0.toInt(),
    primaryContainer = 0xFFDEE0FF.toInt(),
    onPrimaryContainer = 0xFF0B1A66.toInt(),
    secondaryContainer = 0xFFB2DFDB.toInt(),
    onSecondaryContainer = 0xFF003731.toInt(),
    surfaceContainerHigh = 0xFFE3E6F0.toInt(),
    surfaceContainerHighest = 0xFFE3E6F0.toInt(),
    muted = 0xFF545A66.toInt(),
    divider = 0xFFD5D9E3.toInt(),
    errorContainer = 0xFFFFDAD6.toInt(),
    onErrorContainer = 0xFF410002.toInt(),
    connectedContainer = 0xFFD3F1DC.toInt(),
    onConnectedContainer = 0xFF146C2E.toInt(),
    warningContainer = 0xFFFFE2BF.toInt(),
    onWarningContainer = 0xFF8F4E00.toInt(),
)

internal val DarkAppColors = DrishtiAppColors(
    primary = 0xFFB4BAFF.toInt(),
    onPrimary = 0xFF0B1A66.toInt(),
    secondary = 0xFF4DB6AC.toInt(),
    onSecondary = 0xFF003731.toInt(),
    background = 0xFF111318.toInt(),
    onBackground = 0xFFE6E8EF.toInt(),
    surface = 0xFF171A21.toInt(),
    onSurface = 0xFFE6E8EF.toInt(),
    surfaceContainer = 0xFF1F232C.toInt(),
    onSurfaceContainer = 0xFFE6E8EF.toInt(),
    outline = 0xFF8E9199.toInt(),
    connected = 0xFF6DD58C.toInt(),
    connecting = 0xFFA8C7FA.toInt(),
    disconnected = 0xFF9A9AA0.toInt(),
    warning = 0xFFFFD54F.toInt(),
    error = 0xFFFFB4AB.toInt(),
    secureConnection = 0xFF6DD58C.toInt(),
    unencryptedConnection = 0xFFFFD54F.toInt(),
    toolbarBackground = 0xFF1B1B1F.toInt(),
    toolbarContent = 0xFFF5F5F5.toInt(),
    activeModifier = 0xFFFFD54F.toInt(),
    onActiveModifier = 0xFF1B1B1F.toInt(),
    focusIndicator = 0xFFA8C7FA.toInt(),
    primaryContainer = 0xFF2A3796.toInt(),
    onPrimaryContainer = 0xFFDEE0FF.toInt(),
    secondaryContainer = 0xFF00504A.toInt(),
    onSecondaryContainer = 0xFFB2DFDB.toInt(),
    surfaceContainerHigh = 0xFF292E38.toInt(),
    surfaceContainerHighest = 0xFF343A46.toInt(),
    muted = 0xFFA9AFBD.toInt(),
    divider = 0xFF363C48.toInt(),
    errorContainer = 0xFF5C1A16.toInt(),
    onErrorContainer = 0xFFFFDAD6.toInt(),
    connectedContainer = 0xFF1E3F2A.toInt(),
    onConnectedContainer = 0xFF6DD58C.toInt(),
    warningContainer = 0xFF4A3312.toInt(),
    onWarningContainer = 0xFFFFD54F.toInt(),
)

internal val LocalDrishtiAppColors = staticCompositionLocalOf { DarkAppColors }
