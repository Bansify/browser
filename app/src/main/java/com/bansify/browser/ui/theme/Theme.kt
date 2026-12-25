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
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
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
import com.bansify.browser.data.AppFontStyle
import com.bansify.browser.data.BrowserThemeStyle
import com.bansify.browser.data.DeviceFormFactor
import com.bansify.browser.data.ThemeMode

val LocalIsDarkBrowserTheme = staticCompositionLocalOf { false }
val LocalThemeStyle = staticCompositionLocalOf { BrowserThemeStyle.EXPRESSIVE }
val LocalAppFontStyle = staticCompositionLocalOf { AppFontStyle.BANSIFY_EXPRESSIVE }
val LocalAccentPalette = staticCompositionLocalOf { AccentPalette.INDIGO }
val LocalCompactDensity = staticCompositionLocalOf { false }
val LocalExpressivePastelCards = staticCompositionLocalOf { true }
val LocalIsSimpleTheme = staticCompositionLocalOf { false }
val LocalDeviceFormFactor = staticCompositionLocalOf { DeviceFormFactor.PHONE }

/**
 * Lightweight DrawScope-readable mirror of [LocalIsSimpleTheme] and active Simple accent colors
 * so non-composable Canvas/DrawScope helpers immediately adapt ambient glow & dot-matrix tint
 * and suppress floral artwork when Bansify Simple is active.
 */
object BansifySimpleThemeMode {
    @Volatile
    var isActive: Boolean = false
    @Volatile
    var primaryGlowColor: Color = Color(0xFF1D63DC)
    @Volatile
    var secondaryGlowColor: Color = Color(0xFF38BDF8)
    @Volatile
    var dotColor: Color = Color(0xFF1E3A8A)
    @Volatile
    var reducedAmbientEffects: Boolean = false
}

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

    val isDesktopPc = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 &&
        pm.hasSystemFeature(PackageManager.FEATURE_PC)) ||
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
    themeStyle: BrowserThemeStyle = BrowserThemeStyle.EXPRESSIVE,
    fontStyle: AppFontStyle = AppFontStyle.BANSIFY_EXPRESSIVE,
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
    val isSimpleTheme = themeStyle == BrowserThemeStyle.SIMPLE && !isIncognito

    val context = LocalContext.current
    val baseScheme = when {
        isIncognito -> ChromeIncognitoColorScheme
        useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        useDark -> ChromeDarkColorScheme
        else -> ChromeLightColorScheme
    }

    val colorScheme = if (isIncognito) {
        baseScheme
    } else if (isSimpleTheme) {
        val useWallpaperAccent = useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        val simpleAccent = when {
            useWallpaperAccent -> SimpleAccentSpec(
                primary = baseScheme.primary,
                onPrimary = baseScheme.onPrimary,
                primaryContainer = baseScheme.primaryContainer,
                onPrimaryContainer = baseScheme.onPrimaryContainer,
                tertiary = baseScheme.tertiary,
                darkTint = baseScheme.primary,
                lightTint = baseScheme.primary
            )
            useDark -> simpleDarkAccentFor(accentPalette)
            else -> simpleLightAccentFor(accentPalette)
        }
        if (useDark) {
            baseScheme.copy(
                primary = simpleAccent.primary,
                onPrimary = simpleAccent.onPrimary,
                primaryContainer = simpleAccent.primaryContainer,
                onPrimaryContainer = simpleAccent.onPrimaryContainer,
                secondary = Color(0xFF94A3B8),
                onSecondary = Color(0xFF0F172A),
                secondaryContainer = Color(0xFF1E293B),
                onSecondaryContainer = Color(0xFFE2E8F0),
                tertiary = simpleAccent.tertiary,
                background = Color(0xFF0B0E14),
                onBackground = Color(0xFFF3F6FB),
                surface = Color(0xFF10141C),
                onSurface = Color(0xFFF3F6FB),
                surfaceVariant = Color(0xFF1B2230),
                onSurfaceVariant = Color(0xFF9AA7BA),
                surfaceContainerLowest = Color(0xFF080A0F),
                surfaceContainerLow = Color(0xFF131822),
                surfaceContainer = Color(0xFF171D29),
                surfaceContainerHigh = Color(0xFF1F2736),
                surfaceContainerHighest = Color(0xFF283244),
                outline = Color(0xFF475569),
                outlineVariant = Color(0xFF293345)
            )
        } else {
            baseScheme.copy(
                primary = simpleAccent.primary,
                onPrimary = simpleAccent.onPrimary,
                primaryContainer = simpleAccent.primaryContainer,
                onPrimaryContainer = simpleAccent.onPrimaryContainer,
                secondary = Color(0xFF475569),
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFE9EEF6),
                onSecondaryContainer = Color(0xFF1E293B),
                tertiary = simpleAccent.tertiary,
                background = Color(0xFFF1F4F9),
                onBackground = Color(0xFF111827),
                surface = Color(0xFFFFFFFF),
                onSurface = Color(0xFF111827),
                surfaceVariant = Color(0xFFE9EEF6),
                onSurfaceVariant = Color(0xFF526071),
                surfaceContainerLowest = Color(0xFFFFFFFF),
                surfaceContainerLow = Color(0xFFF6F8FC),
                surfaceContainer = Color(0xFFFFFFFF),
                surfaceContainerHigh = Color(0xFFEBF0F7),
                surfaceContainerHighest = Color(0xFFDEE6F2),
                outline = Color(0xFF64748B),
                outlineVariant = Color(0xFFD6DEEA)
            )
        }
    } else if (useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        baseScheme
    } else if (useDark) {
        when (accentPalette) {
            AccentPalette.INDIGO -> baseScheme
            AccentPalette.CHROME -> baseScheme.copy(
                primary = Color(0xFF8AB4F8),
                onPrimary = Color(0xFF002F6C),
                primaryContainer = Color(0xFF174EA6),
                onPrimaryContainer = Color(0xFFD2E3FC),
                secondary = Color(0xFF81C995),
                secondaryContainer = Color(0xFF28292C),
                background = Color(0xFF202124),
                surface = Color(0xFF202124),
                surfaceContainerLowest = Color(0xFF171717),
                surfaceContainerLow = Color(0xFF242629),
                surfaceContainer = Color(0xFF292A2D),
                surfaceContainerHigh = Color(0xFF35363A),
                surfaceContainerHighest = Color(0xFF3C4043)
            )
            AccentPalette.FIREFOX -> baseScheme.copy(
                primary = Color(0xFFFF9400),
                onPrimary = Color(0xFF3A1800),
                primaryContainer = Color(0xFF7A2E00),
                onPrimaryContainer = Color(0xFFFFDCC2),
                secondary = Color(0xFFC689FF),
                secondaryContainer = Color(0xFF38294A),
                background = Color(0xFF1C1B22),
                surface = Color(0xFF1C1B22),
                surfaceContainerLowest = Color(0xFF15141A),
                surfaceContainerLow = Color(0xFF23222B),
                surfaceContainer = Color(0xFF2B2A33),
                surfaceContainerHigh = Color(0xFF383744),
                surfaceContainerHighest = Color(0xFF42414D)
            )
            AccentPalette.INDIAN -> baseScheme.copy(
                primary = Color(0xFFFF9933),
                onPrimary = Color(0xFF421C00),
                primaryContainer = Color(0xFF7A3800),
                onPrimaryContainer = Color(0xFFFFE0C4),
                secondary = Color(0xFF5CE07A),
                secondaryContainer = Color(0xFF113F20),
                background = Color(0xFF111520),
                surface = Color(0xFF111520),
                surfaceContainerLowest = Color(0xFF0B0E17),
                surfaceContainerLow = Color(0xFF171C2B),
                surfaceContainer = Color(0xFF1E2436),
                surfaceContainerHigh = Color(0xFF283046),
                surfaceContainerHighest = Color(0xFF323C57)
            )
            AccentPalette.OCEAN -> baseScheme.copy(
                primary = Color(0xFF55D6F4),
                onPrimary = Color(0xFF003642),
                primaryContainer = Color(0xFF004E5F),
                onPrimaryContainer = Color(0xFFB5EBFF),
                background = Color(0xFF0E161B),
                surface = Color(0xFF0E161B),
                surfaceContainerLow = Color(0xFF152028),
                surfaceContainer = Color(0xFF1B2832),
                surfaceContainerHigh = Color(0xFF243440),
                surfaceContainerHighest = Color(0xFF2E4250)
            )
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
        }
    } else {
        when (accentPalette) {
            AccentPalette.INDIGO -> baseScheme
            AccentPalette.CHROME -> baseScheme.copy(
                primary = Color(0xFF1A73E8),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFD2E3FC),
                onPrimaryContainer = Color(0xFF0842A0),
                secondary = Color(0xFF1E8E3E),
                secondaryContainer = Color(0xFFE8EAED),
                background = Color(0xFFF8F9FA),
                surface = Color(0xFFFFFFFF),
                surfaceContainerLowest = Color(0xFFFFFFFF),
                surfaceContainerLow = Color(0xFFF1F3F4),
                surfaceContainer = Color(0xFFE8EAED),
                surfaceContainerHigh = Color(0xFFDADCE0),
                surfaceContainerHighest = Color(0xFFCFD2D6)
            )
            AccentPalette.FIREFOX -> baseScheme.copy(
                primary = Color(0xFFE66000),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFFFDEC7),
                onPrimaryContainer = Color(0xFF571E00),
                secondary = Color(0xFF7542E5),
                secondaryContainer = Color(0xFFEDE2FF),
                background = Color(0xFFF9F6FC),
                surface = Color(0xFFF9F6FC),
                surfaceContainerLow = Color(0xFFF3EDF9),
                surfaceContainer = Color(0xFFECE4F5),
                surfaceContainerHigh = Color(0xFFE3D8F0),
                surfaceContainerHighest = Color(0xFFD8CAEA)
            )
            AccentPalette.INDIAN -> baseScheme.copy(
                primary = Color(0xFFE65100),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFFFE0B2),
                onPrimaryContainer = Color(0xFF5C1D00),
                secondary = Color(0xFF138808),
                secondaryContainer = Color(0xFFD4F5D0),
                background = Color(0xFFFAF7F2),
                surface = Color(0xFFFAF7F2),
                surfaceContainerLow = Color(0xFFF4EFE6),
                surfaceContainer = Color(0xFFEDE6DA),
                surfaceContainerHigh = Color(0xFFE5DCCD),
                surfaceContainerHighest = Color(0xFFDBD0BE)
            )
            AccentPalette.OCEAN -> baseScheme.copy(
                primary = Color(0xFF00687B),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFC2EFF8),
                onPrimaryContainer = Color(0xFF003642),
                background = Color(0xFFF2F8FA),
                surface = Color(0xFFF2F8FA),
                surfaceContainerLow = Color(0xFFEAF3F6),
                surfaceContainer = Color(0xFFE0EDF2),
                surfaceContainerHigh = Color(0xFFD4E5EC),
                surfaceContainerHighest = Color(0xFFC7DCE5)
            )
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
                    window.decorView.isForceDarkAllowed = false
                    view.rootView.isForceDarkAllowed = false
                    view.isForceDarkAllowed = false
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

    BansifySimpleThemeMode.isActive = isSimpleTheme
    if (isSimpleTheme) {
        BansifySimpleThemeMode.primaryGlowColor = colorScheme.primary
        BansifySimpleThemeMode.secondaryGlowColor = colorScheme.tertiary
        BansifySimpleThemeMode.dotColor = if (useDark) colorScheme.primary else colorScheme.onPrimaryContainer
    }
    val resolvedTypography = remember(fontStyle) { buildBansifyTypography(fontStyle) }

    CompositionLocalProvider(
        LocalIsDarkBrowserTheme provides useDark,
        LocalThemeStyle provides themeStyle,
        LocalAppFontStyle provides fontStyle,
        LocalAccentPalette provides accentPalette,
        LocalCompactDensity provides compactDensity,
        LocalExpressivePastelCards provides (expressivePastelCards && !isSimpleTheme),
        LocalIsSimpleTheme provides isSimpleTheme,
        LocalDeviceFormFactor provides deviceFormFactor,
        LocalDensity provides effectiveDensity
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = resolvedTypography,
            content = content
        )
    }
}

private data class SimpleAccentSpec(
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val tertiary: Color,
    val darkTint: Color,
    val lightTint: Color
)

private fun simpleLightAccentFor(palette: AccentPalette): SimpleAccentSpec = when (palette) {
    AccentPalette.CHROME -> SimpleAccentSpec(
        primary = Color(0xFF1A73E8),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFE3EEFD),
        onPrimaryContainer = Color(0xFF0A47A3),
        tertiary = Color(0xFF0284C7),
        darkTint = Color(0xFF60A5FA),
        lightTint = Color(0xFF1A73E8)
    )
    AccentPalette.FIREFOX -> SimpleAccentSpec(
        primary = Color(0xFFD95800),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFFFE8D6),
        onPrimaryContainer = Color(0xFF6B2800),
        tertiary = Color(0xFF7542E5),
        darkTint = Color(0xFFFF9400),
        lightTint = Color(0xFFD95800)
    )
    AccentPalette.INDIAN -> SimpleAccentSpec(
        primary = Color(0xFFDF5C00),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFFFE8D4),
        onPrimaryContainer = Color(0xFF6A2900),
        tertiary = Color(0xFF138808),
        darkTint = Color(0xFFFF9933),
        lightTint = Color(0xFFDF5C00)
    )
    AccentPalette.OCEAN -> SimpleAccentSpec(
        primary = Color(0xFF006D7E),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFD7F3F8),
        onPrimaryContainer = Color(0xFF003B45),
        tertiary = Color(0xFF0284C7),
        darkTint = Color(0xFF55D6F4),
        lightTint = Color(0xFF006D7E)
    )
    AccentPalette.LAVENDER -> SimpleAccentSpec(
        primary = Color(0xFF6B3FA0),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFEDE0FC),
        onPrimaryContainer = Color(0xFF431E73),
        tertiary = Color(0xFF9333EA),
        darkTint = Color(0xFFC4A1FF),
        lightTint = Color(0xFF6B3FA0)
    )
    AccentPalette.MINT -> SimpleAccentSpec(
        primary = Color(0xFF16794B),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFD7F2E3),
        onPrimaryContainer = Color(0xFF0B462A),
        tertiary = Color(0xFF0D9488),
        darkTint = Color(0xFF6EE7A8),
        lightTint = Color(0xFF16794B)
    )
    AccentPalette.INDIGO -> SimpleAccentSpec(
        primary = Color(0xFF3E4CC6),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFE6E9FD),
        onPrimaryContainer = Color(0xFF1D277A),
        tertiary = Color(0xFF0284C7),
        darkTint = Color(0xFF8FA0FF),
        lightTint = Color(0xFF3E4CC6)
    )
}

private fun simpleDarkAccentFor(palette: AccentPalette): SimpleAccentSpec = when (palette) {
    AccentPalette.CHROME -> SimpleAccentSpec(
        primary = Color(0xFF8AB4F8),
        onPrimary = Color(0xFF062E6F),
        primaryContainer = Color(0xFF19355D),
        onPrimaryContainer = Color(0xFFD4E5FF),
        tertiary = Color(0xFF38BDF8),
        darkTint = Color(0xFF8AB4F8),
        lightTint = Color(0xFF1A73E8)
    )
    AccentPalette.FIREFOX -> SimpleAccentSpec(
        primary = Color(0xFFFFA04A),
        onPrimary = Color(0xFF431B00),
        primaryContainer = Color(0xFF4F2811),
        onPrimaryContainer = Color(0xFFFFDEC2),
        tertiary = Color(0xFFC4A1FF),
        darkTint = Color(0xFFFFA04A),
        lightTint = Color(0xFFD95800)
    )
    AccentPalette.INDIAN -> SimpleAccentSpec(
        primary = Color(0xFFFFA44A),
        onPrimary = Color(0xFF421C00),
        primaryContainer = Color(0xFF4A2A10),
        onPrimaryContainer = Color(0xFFFFE1C4),
        tertiary = Color(0xFF5CE07A),
        darkTint = Color(0xFFFFA44A),
        lightTint = Color(0xFFDF5C00)
    )
    AccentPalette.OCEAN -> SimpleAccentSpec(
        primary = Color(0xFF5ED7F2),
        onPrimary = Color(0xFF003540),
        primaryContainer = Color(0xFF103843),
        onPrimaryContainer = Color(0xFFC3F1FC),
        tertiary = Color(0xFF38BDF8),
        darkTint = Color(0xFF5ED7F2),
        lightTint = Color(0xFF006D7E)
    )
    AccentPalette.LAVENDER -> SimpleAccentSpec(
        primary = Color(0xFFD0B2FF),
        onPrimary = Color(0xFF341064),
        primaryContainer = Color(0xFF34224F),
        onPrimaryContainer = Color(0xFFECDDFF),
        tertiary = Color(0xFFF472B6),
        darkTint = Color(0xFFD0B2FF),
        lightTint = Color(0xFF6B3FA0)
    )
    AccentPalette.MINT -> SimpleAccentSpec(
        primary = Color(0xFF7CE2AD),
        onPrimary = Color(0xFF053B1E),
        primaryContainer = Color(0xFF133A29),
        onPrimaryContainer = Color(0xFFC7F5DD),
        tertiary = Color(0xFF2DD4BF),
        darkTint = Color(0xFF7CE2AD),
        lightTint = Color(0xFF16794B)
    )
    AccentPalette.INDIGO -> SimpleAccentSpec(
        primary = Color(0xFF9FB0FF),
        onPrimary = Color(0xFF131D66),
        primaryContainer = Color(0xFF1F2A56),
        onPrimaryContainer = Color(0xFFDFE4FF),
        tertiary = Color(0xFF38BDF8),
        darkTint = Color(0xFF9FB0FF),
        lightTint = Color(0xFF3E4CC6)
    )
}
