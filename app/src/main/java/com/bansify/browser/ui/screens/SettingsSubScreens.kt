package com.bansify.browser.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import com.bansify.browser.browser.DeveloperModeTools
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.bansify.browser.BuildConfig
import com.bansify.browser.R
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.CredentialEntity
import com.bansify.browser.data.SettingsSubScreen
import com.bansify.browser.data.SitePermissionDecision
import com.bansify.browser.feedback.stepScrollSound
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.ExpressivePastelHeroHeader
import com.bansify.browser.ui.components.ExpressiveTopHeader
import com.bansify.browser.ui.components.LocalExpressiveSurfacePastel
import com.bansify.browser.ui.components.buildScallop12Path
import com.bansify.browser.ui.components.drawAmbientSettingsCanvas
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.screens.settings.SoundVibrationSettingsSection
import com.bansify.browser.ui.screens.settings.TvSettingsSection
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.draw.clip
import com.bansify.browser.ui.components.expressiveCanvasColor
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.LocalIsSimpleTheme
import com.bansify.browser.ui.theme.resolveDeviceFormFactor
import com.bansify.browser.updater.UpdateState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSubScreenContent(
    subScreen: SettingsSubScreen,
    settings: BrowserSettings,
    onBack: () -> Unit,
    onNavigateSubScreen: (SettingsSubScreen) -> Unit,
    onOpenDeleteBrowsingData: () -> Unit,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    adBlockedCount: Long = 0,
    sitePermissionDecisions: List<SitePermissionDecision> = emptyList(),
    onResetAdBlockCount: () -> Unit = {},
    onForgetSitePermission: (String) -> Unit = {},
    onForgetAllSitePermissions: () -> Unit = {},
    adBlockAllowlist: Set<String> = emptySet(),
    onDisallowAds: (String) -> Unit = {},
    onClearAdsAllowlist: () -> Unit = {},
    updateState: UpdateState = UpdateState.Idle,
    autoCheckUpdates: Boolean = true,
    showUpdatePopup: Boolean = true,
    onCheckForUpdates: () -> Unit = {},
    onDownloadUpdate: () -> Unit = {},
    onInstallUpdate: () -> Unit = {},
    onOpenPlayListing: () -> Unit = {},
    onSetAutoCheckUpdates: (Boolean) -> Unit = {},
    onSetShowUpdatePopup: (Boolean) -> Unit = {},
    onCancelUpdateDownload: () -> Unit = {},
    onOpenUpdateSheet: () -> Unit = {},
    credentials: List<CredentialEntity> = emptyList(),
    onSaveCredential: (id: Long, origin: String, username: String, plainPassword: String) -> Unit = { _, _, _, _ -> },
    onDeleteCredential: (Long) -> Unit = {},
    onDeleteAllCredentials: () -> Unit = {},
    onApplicationVersionClick: () -> Unit = {},
    onOpenGeckoDiagnostics: () -> Unit = {},
    activeWebView: android.webkit.WebView? = null,
    onShowSnackbar: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val tokens = BansifyTokens
    val isDarkTokens = LocalIsDarkBrowserTheme.current
    val isSimpleTheme = LocalIsSimpleTheme.current
    val pageCanvas = expressiveCanvasColor()

    val siteSettingsAllowedCount = remember(settings) {
        listOf(
            settings.javascriptEnabled,
            settings.cookiesEnabled,
            settings.popupsAllowed,
            settings.loadImagesEnabled,
            settings.defaultDesktopSite,
            settings.mediaAutoplayEnabled
        ).count { it }
    }
    val siteSettingsBlockedCount = 6 - siteSettingsAllowedCount

    val config = LocalConfiguration.current
    val resolvedFormFactor = resolveDeviceFormFactor(settings.deviceFormFactor, context, config)

    val heroSpec: SubScreenHeroSpec? = resolveSubScreenHeroSpec(
        subScreen = subScreen,
        settings = settings,
        resolvedFormFactor = resolvedFormFactor,
        siteSettingsAllowedCount = siteSettingsAllowedCount,
        siteSettingsBlockedCount = siteSettingsBlockedCount,
        adBlockedCount = adBlockedCount,
        credentialsCount = credentials.size
    )

    val webViewPkg = remember {
        DeveloperModeTools.getCurrentWebViewPackageCompat(context)
    }
    val defaultWebViewLabel = stringResource(R.string.about_default_webview)
    val webViewEngineDisplay = webViewPkg?.let { "${it.packageName} (${it.versionName})" } ?: defaultWebViewLabel

    val activePastel = heroSpec?.pastel ?: BansifyPastelPalette.Peach

    CompositionLocalProvider(LocalExpressiveSurfacePastel provides activePastel) {
        Scaffold(
            containerColor = pageCanvas,
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(pageCanvas)
                    .drawBehind {
                        drawAmbientSettingsCanvas(
                            isDark = isDarkTokens,
                            primaryPastel = activePastel,
                            includeTopGradientWash = true
                        )
                    }
                    .stepScrollSound()
                    .padding(innerPadding)
                    .statusBarsPadding()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                item(key = "subscreen_header") {
                    if (subScreen == SettingsSubScreen.ABOUT) {
                        val copyFill = if (isDarkTokens) tokens.DarkContainerHighest else tokens.CardBlue.copy(alpha = 0.78f)
                        val copyStroke = if (isDarkTokens) tokens.CardBlue.copy(alpha = 0.28f) else tokens.OnCardBlue.copy(alpha = 0.14f)
                        val copyTint = if (isSimpleTheme) MaterialTheme.colorScheme.onSurfaceVariant else if (isDarkTokens) tokens.CardBlue else tokens.OnCardBlue
                        ExpressiveTopHeader(
                            title = stringResource(R.string.about_bansify_title),
                            badgeText = "v${BuildConfig.VERSION_NAME}",
                            onBack = onBack,
                            inScrollableList = true,
                            actions = {
                                Box(
                                    modifier = Modifier
                                        .size(if (isSimpleTheme) 48.dp else 52.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            val summary = buildString {
                                                appendLine("Bansify Browser ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                                                appendLine("Package: ${BuildConfig.APPLICATION_ID}")
                                                appendLine("WebView: $webViewEngineDisplay")
                                                appendLine("OS: Android ${Build.VERSION.RELEASE}; ${Build.MODEL}")
                                            }
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            cm?.setPrimaryClip(ClipData.newPlainText("About Bansify", summary))
                                            Toast.makeText(context, "Build info copied", Toast.LENGTH_SHORT).show()
                                        }
                                        .testTag("about_copy_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!isSimpleTheme) {
                                        Canvas(modifier = Modifier.fillMaxSize()) {
                                            val flowerPath = buildScallop12Path(size)
                                            drawPath(path = flowerPath, color = copyFill)
                                            drawPath(path = flowerPath, color = copyStroke, style = Stroke(width = 1.2.dp.toPx()))
                                        }
                                    }
                                    Icon(
                                        imageVector = Icons.Outlined.ContentCopy,
                                        contentDescription = "Copy build info",
                                        tint = copyTint,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        )
                    } else if (heroSpec != null) {
                        ExpressivePastelHeroHeader(
                            title = heroSpec.title,
                            subtitle = heroSpec.subtitle,
                            icon = heroSpec.icon,
                            pastel = heroSpec.pastel,
                            badgeText = heroSpec.badgeText,
                            onBack = onBack,
                            onHelpClick = { onNavigateSubScreen(SettingsSubScreen.HELP_SUPPORT) },
                            inScrollableList = true
                        )
                    }
                }

                when (subScreen) {
                    SettingsSubScreen.BROWSER_ENGINE -> {
                        item(key = "browser_engine_content") {
                            com.bansify.browser.ui.screens.settings.BrowserEngineSettingsSection(
                                settings = settings,
                                onUpdateSettings = onUpdateSettings,
                                onOpenGeckoDiagnostics = onOpenGeckoDiagnostics,
                                onOpenExtensions = { onNavigateSubScreen(SettingsSubScreen.EXTENSIONS) }
                            )
                        }
                    }

                    SettingsSubScreen.DEVICE_DISPLAY -> {
                        item(key = "device_display_content") {
                            DeviceDisplaySettingsSection(
                                settings = settings,
                                onUpdateSettings = onUpdateSettings,
                                onOpenTvSettings = { onNavigateSubScreen(SettingsSubScreen.TV_SETTINGS) }
                            )
                        }
                    }

                    SettingsSubScreen.TV_SETTINGS -> {
                        item(key = "tv_settings_content") {
                            TvSettingsSection(
                                settings = settings,
                                onUpdateSettings = onUpdateSettings
                            )
                        }
                    }

                    SettingsSubScreen.SOUND_VIBRATION -> {
                        item(key = "sound_vibration_content") {
                            SoundVibrationSettingsSection(
                                settings = settings,
                                onUpdateSettings = onUpdateSettings
                            )
                        }
                    }

                    SettingsSubScreen.SEARCH_ENGINE -> {
                        settingsSearchEngineItems(settings, onUpdateSettings)
                    }

                    SettingsSubScreen.ADDRESS_BAR -> {
                        settingsAddressBarItems(settings, onUpdateSettings)
                    }

                    SettingsSubScreen.SAFETY_CHECK -> {
                        settingsSafetyCheckItems(settings, onNavigateSubScreen)
                    }

                    SettingsSubScreen.DEFAULT_BROWSER -> {
                        settingsDefaultBrowserItems(context)
                    }

                    SettingsSubScreen.AUTOFILL -> {
                        settingsAutofillItems(
                            settings = settings,
                            credentials = credentials,
                            onUpdateSettings = onUpdateSettings,
                            onSaveCredential = onSaveCredential,
                            onDeleteCredential = onDeleteCredential,
                            onDeleteAllCredentials = onDeleteAllCredentials,
                            activeWebView = activeWebView,
                            onShowSnackbar = onShowSnackbar
                        )
                    }

                    SettingsSubScreen.APPEARANCE -> {
                        settingsAppearanceItems(
                            settings = settings,
                            onNavigateSubScreen = onNavigateSubScreen,
                            onUpdateSettings = onUpdateSettings
                        )
                    }

                    SettingsSubScreen.THEME -> {
                        settingsThemeItems(settings, onUpdateSettings)
                    }

                    SettingsSubScreen.TOOLBAR_SHORTCUT -> {
                        settingsToolbarShortcutItems(settings, onUpdateSettings)
                    }

                    SettingsSubScreen.HOMEPAGE -> {
                        settingsHomepageItems(settings, onUpdateSettings)
                    }

                    SettingsSubScreen.TABS -> {
                        settingsTabsItems(settings, onUpdateSettings)
                    }

                    SettingsSubScreen.NOTIFICATIONS -> {
                        settingsNotificationsItems(settings, onUpdateSettings)
                    }

                    SettingsSubScreen.LANGUAGES -> {
                        settingsLanguagesItems(settings, onUpdateSettings)
                    }

                    SettingsSubScreen.BLOCKING_PERMISSIONS -> {
                        settingsBlockingPermissionsItems(
                            settings = settings,
                            adBlockedCount = adBlockedCount,
                            sitePermissionDecisions = sitePermissionDecisions,
                            adBlockAllowlist = adBlockAllowlist,
                            onUpdateSettings = onUpdateSettings,
                            onResetAdBlockCount = onResetAdBlockCount,
                            onForgetSitePermission = onForgetSitePermission,
                            onForgetAllSitePermissions = onForgetAllSitePermissions,
                            onDisallowAds = onDisallowAds,
                            onClearAdsAllowlist = onClearAdsAllowlist
                        )
                    }

                    SettingsSubScreen.PRIVACY_SECURITY -> {
                        settingsPrivacySecurityItems(
                            settings = settings,
                            onOpenDeleteBrowsingData = onOpenDeleteBrowsingData,
                            onNavigateSubScreen = onNavigateSubScreen,
                            onUpdateSettings = onUpdateSettings
                        )
                    }

                    SettingsSubScreen.SAFE_BROWSING -> {
                        settingsSafeBrowsingItems(settings, onUpdateSettings)
                    }

                    SettingsSubScreen.THIRD_PARTY_COOKIES -> {
                        settingsThirdPartyCookiesItems(settings, onUpdateSettings)
                    }

                    SettingsSubScreen.SITE_SETTINGS -> {
                        settingsSiteSettingsItems(settings, onUpdateSettings)
                    }

                    SettingsSubScreen.ACCESSIBILITY -> {
                        settingsAccessibilityItems(settings, onUpdateSettings)
                    }

                    SettingsSubScreen.DOWNLOADS_SETTINGS -> {
                        settingsDownloadsItems(settings, onUpdateSettings)
                    }

                    SettingsSubScreen.ABOUT -> {
                        settingsAboutItems(
                            webViewPkg = webViewPkg,
                            webViewEngineDisplay = webViewEngineDisplay,
                            updateState = updateState,
                            autoCheckUpdates = autoCheckUpdates,
                            showUpdatePopup = showUpdatePopup,
                            onCheckForUpdates = onCheckForUpdates,
                            onDownloadUpdate = onDownloadUpdate,
                            onInstallUpdate = onInstallUpdate,
                            onOpenPlayListing = onOpenPlayListing,
                            onSetAutoCheckUpdates = onSetAutoCheckUpdates,
                            onSetShowUpdatePopup = onSetShowUpdatePopup,
                            onApplicationVersionClick = onApplicationVersionClick,
                            onNavigateSubScreen = onNavigateSubScreen,
                            onReplayOnboarding = {
                                onUpdateSettings { it.copy(onboardingCompleted = false) }
                            },
                            onCancelUpdateDownload = onCancelUpdateDownload,
                            onOpenUpdateSheet = onOpenUpdateSheet
                        )
                    }

                    SettingsSubScreen.MAIN,
                    SettingsSubScreen.EXTENSIONS,
                    SettingsSubScreen.BANSIFY_ACCOUNT,
                    SettingsSubScreen.BANSIFY_SERVICES,
                    SettingsSubScreen.HELP_SUPPORT,
                    SettingsSubScreen.FEEDBACK,
                    SettingsSubScreen.BUG_REPORT,
                    SettingsSubScreen.DEVELOPER_OPTIONS,
                    SettingsSubScreen.DEV_REMOTE_DEBUGGING,
                    SettingsSubScreen.DEV_JS_CONSOLE,
                    SettingsSubScreen.DEV_PAGE_SOURCE,
                    SettingsSubScreen.DEV_DEVICE_WEBVIEW_INFO,
                    SettingsSubScreen.DEV_USER_AGENT,
                    SettingsSubScreen.DEV_SITE_DATA,
                    SettingsSubScreen.DEV_ERROR_LOG,
                    SettingsSubScreen.APP_CRASH_LOGS -> Unit
                }

                item { Spacer(modifier = Modifier.height(28.dp)) }
            }
        }
    }
}
