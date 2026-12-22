package com.vittix.drishtivnc.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

internal val DrishtiTypography = Typography(
    titleLarge = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleMedium = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyLarge = TextStyle(
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
    ),
    labelSmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
)

internal val LightColorScheme = lightColorScheme(
    primary = Color(LightAppColors.primary),
    onPrimary = Color(LightAppColors.onPrimary),
    primaryContainer = Color(LightAppColors.primaryContainer),
    onPrimaryContainer = Color(LightAppColors.onPrimaryContainer),
    secondary = Color(LightAppColors.secondary),
    onSecondary = Color(LightAppColors.onSecondary),
    secondaryContainer = Color(LightAppColors.secondaryContainer),
    onSecondaryContainer = Color(LightAppColors.onSecondaryContainer),
    background = Color(LightAppColors.background),
    onBackground = Color(LightAppColors.onBackground),
    surface = Color(LightAppColors.surface),
    onSurface = Color(LightAppColors.onSurface),
    surfaceVariant = Color(LightAppColors.surfaceContainer),
    onSurfaceVariant = Color(LightAppColors.onSurfaceContainer),
    surfaceContainer = Color(LightAppColors.surfaceContainer),
    surfaceContainerHigh = Color(LightAppColors.surfaceContainerHigh),
    surfaceContainerHighest = Color(LightAppColors.surfaceContainerHighest),
    surfaceTint = Color(LightAppColors.primary),
    outline = Color(LightAppColors.outline),
    outlineVariant = Color(LightAppColors.divider),
    error = Color(LightAppColors.error),
    onError = Color(LightAppColors.onPrimary),
    errorContainer = Color(LightAppColors.errorContainer),
    onErrorContainer = Color(LightAppColors.onErrorContainer),
)

internal val DarkColorScheme = darkColorScheme(
    primary = Color(DarkAppColors.primary),
    onPrimary = Color(DarkAppColors.onPrimary),
    primaryContainer = Color(DarkAppColors.primaryContainer),
    onPrimaryContainer = Color(DarkAppColors.onPrimaryContainer),
    secondary = Color(DarkAppColors.secondary),
    onSecondary = Color(DarkAppColors.onSecondary),
    secondaryContainer = Color(DarkAppColors.secondaryContainer),
    onSecondaryContainer = Color(DarkAppColors.onSecondaryContainer),
    background = Color(DarkAppColors.background),
    onBackground = Color(DarkAppColors.onBackground),
    surface = Color(DarkAppColors.surface),
    onSurface = Color(DarkAppColors.onSurface),
    surfaceVariant = Color(DarkAppColors.surfaceContainer),
    onSurfaceVariant = Color(DarkAppColors.onSurfaceContainer),
    surfaceContainer = Color(DarkAppColors.surfaceContainer),
    surfaceContainerHigh = Color(DarkAppColors.surfaceContainerHigh),
    surfaceContainerHighest = Color(DarkAppColors.surfaceContainerHighest),
    surfaceTint = Color(DarkAppColors.primary),
    outline = Color(DarkAppColors.outline),
    outlineVariant = Color(DarkAppColors.divider),
    error = Color(DarkAppColors.error),
    onError = Color(DarkAppColors.onPrimary),
    errorContainer = Color(DarkAppColors.errorContainer),
    onErrorContainer = Color(DarkAppColors.onErrorContainer),
)

@Composable
fun DrishtiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val dark = darkTheme
    val colorScheme = if (dark) DarkColorScheme else LightColorScheme
    val sessionColors = if (dark) DarkSessionColors else LightSessionColors
    val appColors = if (dark) DarkAppColors else LightAppColors
    CompositionLocalProvider(
        LocalDrishtiSessionColors provides sessionColors,
        LocalDrishtiAppColors provides appColors,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = DrishtiTypography,
            content = content,
        )
    }
}
