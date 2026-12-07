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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.util.DisplayMetrics
import androidx.core.view.WindowCompat
import com.bansify.browser.data.AccentPalette
import com.bansify.browser.data.DeviceFormFactor
import com.bansify.browser.data.ThemeMode

val LocalIsDarkBrowserTheme = staticCompositionLocalOf { false }
val LocalAccentPalette = staticCompositionLocalOf { AccentPalette.INDIGO }
val LocalCompactDensity = staticCompositionLocalOf { false }
val LocalExpressivePastelCards = staticCompositionLocalOf { true }
val LocalDeviceFormFactor = staticCompositionLocalOf { DeviceFormFactor.PHONE }

fun detectAutoDeviceFormFactor(context: Context, config: Configuration): DeviceFormFactor {
    val uiModeType = config.uiMode and Configuration.UI_MODE_TYPE_MASK
    val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
    val pm = context.packageManager
    val hasTouch = pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
    val isDpadOnly = !hasTouch && (
        config.navigation == Configuration.NAVIGATION_DPAD ||
            config.navigation == Configuration.NAVIGATION_TRACKBALL
        )
    @Suppress("DEPRECATION")
    val isTv = uiModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
        uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
        pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
        pm.hasSystemFeature("android.software.leanback_only") ||
        pm.hasSystemFeature(PackageManager.FEATURE_TELEVISION) ||
        isDpadOnly
    if (isTv) return DeviceFormFactor.ANDROID_TV

    val isDesktopPc = pm.hasSystemFeature(PackageManager.FEATURE_PC) ||
        (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            pm.hasSystemFeature("android.hardware.type.pc"))
    if (isDesktopPc || config.screenWidthDp >= 960) return DeviceFormFactor.DESKTOP

    if (config.smallestScreenWidthDp >= 600 || config.screenWidthDp >= 600) {
        return DeviceFormFactor.TABLET
    }
    return DeviceFormFactor.PHONE
}

fun resolveDeviceFormFactor(
    preferred: DeviceFormFactor,
    context: Context,
    config: Configuration
): DeviceFormFactor {
    return if (preferred == DeviceFormFactor.AUTO) {
        detectAutoDeviceFormFactor(context, config)
    } else {
        preferred
    }
}

fun readDeviceDefaultDpi(context: Context, config: Configuration): Int {
    val stable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        DisplayMetrics.DENSITY_DEVICE_STABLE
    } else {
        context.resources.displayMetrics.densityDpi
    }
    return if (stable > 0) stable else config.densityDpi.coerceAtLeast(160)
}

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
    deviceFormFactor: DeviceFormFactor = DeviceFormFactor.PHONE,
    followDeviceDpi: Boolean = true,
    customDpi: Int = 0,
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
                @Suppress("DEPRECATION")
                window.statusBarColor = android.graphics.Color.TRANSPARENT
                @Suppress("DEPRECATION")
                window.navigationBarColor = android.graphics.Color.TRANSPARENT
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    window.isStatusBarContrastEnforced = false
                    window.isNavigationBarContrastEnforced = false
                }
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !useDark
                controller.isAppearanceLightNavigationBars = !useDark
            }
        }
    }

    val baseDensity = LocalDensity.current
    val effectiveDensity = if (followDeviceDpi || customDpi !in 160..640) {
        baseDensity
    } else {
        Density(
            density = customDpi / 160f,
            fontScale = baseDensity.fontScale
        )
    }

    CompositionLocalProvider(
        LocalIsDarkBrowserTheme provides useDark,
        LocalAccentPalette provides accentPalette,
        LocalCompactDensity provides compactDensity,
        LocalExpressivePastelCards provides expressivePastelCards,
        LocalDeviceFormFactor provides deviceFormFactor,
        LocalDensity provides effectiveDensity
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
