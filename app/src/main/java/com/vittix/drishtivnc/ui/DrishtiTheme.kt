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
    secondary = Color(LightAppColors.secondary),
    onSecondary = Color(LightAppColors.onSecondary),
    background = Color(LightAppColors.background),
    onBackground = Color(LightAppColors.onBackground),
    surface = Color(LightAppColors.surface),
    onSurface = Color(LightAppColors.onSurface),
    surfaceVariant = Color(LightAppColors.surfaceContainer),
    onSurfaceVariant = Color(LightAppColors.onSurfaceContainer),
    outline = Color(LightAppColors.outline),
    error = Color(LightAppColors.error),
    onError = Color(LightAppColors.onPrimary),
)

internal val DarkColorScheme = darkColorScheme(
    primary = Color(DarkAppColors.primary),
    onPrimary = Color(DarkAppColors.onPrimary),
    secondary = Color(DarkAppColors.secondary),
    onSecondary = Color(DarkAppColors.onSecondary),
    background = Color(DarkAppColors.background),
    onBackground = Color(DarkAppColors.onBackground),
    surface = Color(DarkAppColors.surface),
    onSurface = Color(DarkAppColors.onSurface),
    surfaceVariant = Color(DarkAppColors.surfaceContainer),
    onSurfaceVariant = Color(DarkAppColors.onSurfaceContainer),
    outline = Color(DarkAppColors.outline),
    error = Color(DarkAppColors.error),
    onError = Color(DarkAppColors.onPrimary),
)

@Composable
fun DrishtiTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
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
