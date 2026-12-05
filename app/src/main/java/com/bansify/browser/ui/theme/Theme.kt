package com.bansify.browser.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.bansify.browser.data.AccentPalette
import com.bansify.browser.data.ThemeMode

val LocalIsDarkBrowserTheme = staticCompositionLocalOf { false }
val LocalAccentPalette = staticCompositionLocalOf { AccentPalette.INDIGO }
val LocalCompactDensity = staticCompositionLocalOf { false }
val LocalExpressivePastelCards = staticCompositionLocalOf { true }

private val ChromeLightColorScheme = lightColorScheme(
    primary = ChromeBluePrimary,
    onPrimary = ChromeBlueOnPrimary,
    primaryContainer = ChromeBluePrimaryContainer,
    onPrimaryContainer = ChromeBlueOnPrimaryContainer,
    secondary = ChromeBluePrimary,
    onSecondary = ChromeBlueOnPrimary,
    secondaryContainer = ChromeLightSurfaceContainerHigh,
    onSecondaryContainer = ChromeLightOnSurface,
    background = ChromeLightBackground,
    onBackground = ChromeLightOnSurface,
    surface = ChromeLightSurface,
    onSurface = ChromeLightOnSurface,
    surfaceVariant = ChromeLightSurfaceContainer,
    onSurfaceVariant = ChromeLightOnSurfaceVariant,
    surfaceContainerLowest = ChromeLightSettingsCanvas,
    surfaceContainerLow = ChromeLightSurfaceContainerLow,
    surfaceContainer = ChromeLightSurfaceContainer,
    surfaceContainerHigh = ChromeLightSurfaceContainerHigh,
    surfaceContainerHighest = ChromeLightSurfaceContainerHighest,
    outline = ChromeLightOutline,
    outlineVariant = ChromeLightOutlineVariant,
    error = DangerRed
)

private val ChromeDarkColorScheme = darkColorScheme(
    primary = ChromeDarkPrimary,
    onPrimary = ChromeDarkOnPrimary,
    primaryContainer = ChromeDarkPrimaryContainer,
    onPrimaryContainer = ChromeDarkOnPrimaryContainer,
    secondary = ChromeDarkPrimary,
    onSecondary = ChromeDarkOnPrimary,
    secondaryContainer = ChromeDarkSurfaceContainerHigh,
    onSecondaryContainer = ChromeDarkOnSurface,
    background = ChromeDarkBackground,
    onBackground = ChromeDarkOnSurface,
    surface = ChromeDarkSurface,
    onSurface = ChromeDarkOnSurface,
    surfaceVariant = ChromeDarkSurfaceContainer,
    onSurfaceVariant = ChromeDarkOnSurfaceVariant,
    surfaceContainerLowest = ChromeDarkSettingsCanvas,
    surfaceContainerLow = ChromeDarkSurfaceContainerLow,
    surfaceContainer = ChromeDarkSurfaceContainer,
    surfaceContainerHigh = ChromeDarkSurfaceContainerHigh,
    surfaceContainerHighest = ChromeDarkSurfaceContainerHighest,
    outline = ChromeDarkOutline,
    outlineVariant = ChromeDarkOutlineVariant,
    error = DangerRedDark
)

private val ChromeIncognitoColorScheme = darkColorScheme(
    primary = IncognitoPrimary,
    onPrimary = ChromeDarkOnPrimary,
    primaryContainer = IncognitoSurfaceContainerHigh,
    onPrimaryContainer = IncognitoOnSurface,
    secondary = IncognitoPrimary,
    onSecondary = ChromeDarkOnPrimary,
    secondaryContainer = IncognitoOmnibox,
    onSecondaryContainer = IncognitoOnSurface,
    background = IncognitoBackground,
    onBackground = IncognitoOnSurface,
    surface = IncognitoSurface,
    onSurface = IncognitoOnSurface,
    surfaceVariant = IncognitoOmnibox,
    onSurfaceVariant = IncognitoOnSurfaceVariant,
    surfaceContainerLowest = IncognitoBackground,
    surfaceContainerLow = IncognitoSurfaceContainer,
    surfaceContainer = IncognitoOmnibox,
    surfaceContainerHigh = IncognitoSurfaceContainerHigh,
    surfaceContainerHighest = IncognitoSurfaceContainerHigh,
    outline = ChromeDarkOutline,
    outlineVariant = ChromeDarkOutlineVariant,
    error = DangerRedDark
)

@Composable
fun BansifyBrowserTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    accentPalette: AccentPalette = AccentPalette.INDIGO,
    expressivePastelCards: Boolean = true,
    compactDensity: Boolean = false,
    useDynamicColor: Boolean = true,
    isIncognito: Boolean = false,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when {
        isIncognito -> true
        themeMode == ThemeMode.DARK -> true
        themeMode == ThemeMode.LIGHT -> false
        else -> systemDark
    }

    val baseScheme = when {
        isIncognito -> ChromeIncognitoColorScheme
        useDark -> ChromeDarkColorScheme
        else -> ChromeLightColorScheme
    }

    val colorScheme = if (isIncognito) {
        baseScheme
    } else if (useDark) {
        when (accentPalette) {
            AccentPalette.INDIGO -> baseScheme
            AccentPalette.LAVENDER -> baseScheme.copy(
                primary = Color(0xFFD9B8FF),
                onPrimary = Color(0xFF3E106E),
                primaryContainer = Color(0xFF56238A),
                onPrimaryContainer = Color(0xFFF3E5FF)
            )
            AccentPalette.MINT -> baseScheme.copy(
                primary = Color(0xFF8CE5B1),
                onPrimary = Color(0xFF063D1B),
                primaryContainer = Color(0xFF115C2D),
                onPrimaryContainer = Color(0xFFCDEFD8)
            )
            AccentPalette.ROSE -> baseScheme.copy(
                primary = Color(0xFFFFB1D0),
                onPrimary = Color(0xFF5C1034),
                primaryContainer = Color(0xFF741945),
                onPrimaryContainer = Color(0xFFF6D4E3)
            )
        }
    } else {
        when (accentPalette) {
            AccentPalette.INDIGO -> baseScheme
            AccentPalette.LAVENDER -> baseScheme.copy(
                primary = Color(0xFF6B3FA0),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFE8D5FC),
                onPrimaryContainer = Color(0xFF4B1C80)
            )
            AccentPalette.MINT -> baseScheme.copy(
                primary = Color(0xFF1A7F42),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFCDEFD8),
                onPrimaryContainer = Color(0xFF115C2D)
            )
            AccentPalette.ROSE -> baseScheme.copy(
                primary = Color(0xFF9C2760),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFF6D4E3),
                onPrimaryContainer = Color(0xFF741945)
            )
        }
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    window.isNavigationBarContrastEnforced = false
                }
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !useDark
                controller.isAppearanceLightNavigationBars = !useDark
            }
        }
    }

    CompositionLocalProvider(
        LocalIsDarkBrowserTheme provides useDark,
        LocalAccentPalette provides accentPalette,
        LocalCompactDensity provides compactDensity,
        LocalExpressivePastelCards provides expressivePastelCards
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
