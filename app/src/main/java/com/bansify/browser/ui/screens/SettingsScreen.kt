package com.bansify.browser.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.BuildConfig
import com.bansify.browser.browser.DeveloperModeTools
import com.bansify.browser.browser.gecko.TranslationEngineState
import com.bansify.browser.data.BansifyAccountState
import com.bansify.browser.data.BansifyServicesConfig
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.CommunityReportApi
import com.bansify.browser.data.CredentialEntity
import com.bansify.browser.data.DeviceRamSnapshot
import com.bansify.browser.data.PerformanceConfig
import com.bansify.browser.data.PerformanceMode
import com.bansify.browser.data.SavedAddress
import com.bansify.browser.data.ServiceId
import com.bansify.browser.data.ServiceOpenTarget
import com.bansify.browser.data.ServiceViewMode
import com.bansify.browser.data.SettingsSubScreen
import com.bansify.browser.data.SitePermission
import com.bansify.browser.data.SitePermissionDecision
import com.bansify.browser.data.UsageReportSnapshot
import com.bansify.browser.data.UsageTimeframe
import com.bansify.browser.data.UserAgentPreset
import com.bansify.browser.viewmodel.SyncPinUiState
import com.bansify.browser.ui.components.BansifyPastelPair
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.components.bansifyPastelPair
import com.bansify.browser.ui.screens.settings.BansifySettingsHome
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.screens.support.BugReportContributionScreen
import com.bansify.browser.ui.screens.support.CommunityCreditsScreen
import com.bansify.browser.ui.screens.support.FeedbackRatingScreen
import com.bansify.browser.ui.screens.support.HelpSupportScreen
import com.bansify.browser.ui.screens.support.MyReportsScreen
import com.bansify.browser.ui.theme.LocalCompactDensity
import com.bansify.browser.ui.theme.LocalExpressivePastelCards
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.updater.ShizukuStatus
import com.bansify.browser.updater.UpdateInstallMethod
import com.bansify.browser.updater.UpdateState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    subScreen: SettingsSubScreen,
    settings: BrowserSettings,
    accountState: BansifyAccountState,
    bookmarksCount: Int,
    historyCount: Int,
    openTabsCount: Int,
    shortcutsCount: Int,
    downloadsCount: Int,
    onBack: () -> Unit,
    onNavigateSubScreen: (SettingsSubScreen) -> Unit,
    onOpenDeleteBrowsingData: () -> Unit,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onSignInBansify: (displayName: String, email: String, avatarColorHex: Long) -> Unit,
    onUpdateBansifyProfile: (displayName: String, email: String, avatarColorHex: Long) -> Unit,
    onSignOutBansify: () -> Unit,
    onUpdateBansifySync: ((BansifyAccountState) -> BansifyAccountState) -> Unit,
    onSyncNow: () -> Unit,
    etpBlockedCount: Long = 0,
    sitePermissionDecisions: List<SitePermissionDecision> = emptyList(),
    onResetEtpBlockedCount: () -> Unit = {},
    onForgetSitePermission: (String, SitePermission) -> Unit = { _, _ -> },
    onForgetAllSitePermissions: () -> Unit = {},
    onToggleSiteNotification: (String, Boolean) -> Unit = { _, _ -> },
    onRequestOsNotificationPermission: ((Boolean) -> Unit) -> Unit = { it(false) },
    updateState: UpdateState = UpdateState.Idle,
    autoCheckUpdates: Boolean = true,
    showUpdatePopup: Boolean = true,
    includeBetaUpdates: Boolean = false,
    updateInstallMethod: UpdateInstallMethod = UpdateInstallMethod.AUTO,
    shizukuStatus: ShizukuStatus = ShizukuStatus.NOT_INSTALLED,
    isInstallingWithShizuku: Boolean = false,
    onCheckForUpdates: () -> Unit = {},
    onDownloadUpdate: () -> Unit = {},
    onInstallUpdate: () -> Unit = {},
    onOpenPlayListing: () -> Unit = {},
    onSetAutoCheckUpdates: (Boolean) -> Unit = {},
    onSetShowUpdatePopup: (Boolean) -> Unit = {},
    onSetIncludeBetaUpdates: (Boolean) -> Unit = {},
    onSelectUpdateInstallMethod: (UpdateInstallMethod) -> Unit = {},
    onRequestShizukuPermission: () -> Unit = {},
    onCancelUpdateDownload: () -> Unit = {},
    onOpenUpdateSheet: () -> Unit = {},
    credentials: List<CredentialEntity> = emptyList(),
    onSaveCredential: (id: Long, origin: String, username: String, plainPassword: String) -> Unit = { _, _, _, _ -> },
    onDeleteCredential: (Long) -> Unit = {},
    onDeleteAllCredentials: () -> Unit = {},
    savedAddresses: List<SavedAddress>? = null,
    onSaveAddress: ((SavedAddress) -> Unit)? = null,
    onDeleteAddress: ((String) -> Unit)? = null,
    activeTab: BrowserTab = BrowserTab(),
    deviceDefaultUserAgent: String = "",
    effectiveUserAgent: String = "",
    consoleEntries: List<DeveloperModeTools.ConsoleEntry> = emptyList(),
    devErrorEntries: List<DeveloperModeTools.DevErrorEntry> = emptyList(),
    onApplicationVersionClick: () -> Unit = {},
    onSetDeveloperOptionsMasterEnabled: (Boolean) -> Unit = {},
    onSetRemoteDebuggingEnabled: (Boolean) -> Unit = {},
    onResetDeveloperSettings: () -> Unit = {},
    onEvaluateConsoleSnippet: (String) -> Unit = {},
    onClearConsole: () -> Unit = {},
    onClearDevErrors: () -> Unit = {},
    onApplyUserAgent: (UserAgentPreset, String) -> Unit = { _, _ -> },
    onShowSnackbar: (String) -> Unit = {},
    onOpenService: (ServiceId) -> Unit = {},
    onOpenGeckoDiagnostics: () -> Unit = {},
    onBrowseAmoInGeckoTab: (String) -> Unit = {},
    onOpenExtensionPage: (url: String, title: String) -> Unit = { url, _ -> onBrowseAmoInGeckoTab(url) },
    onOpenExtensionPopupById: (String) -> Unit = {},
    hasSyncPassphrase: Boolean = false,
    syncKeyUnreadable: Boolean = false,
    syncPinUiState: SyncPinUiState = SyncPinUiState(),
    onRefreshSyncPinStatus: () -> Unit = {},
    onSetupSyncPin: (pin: String, onDone: (Boolean) -> Unit) -> Unit = { _, cb -> cb(false) },
    onUnlockSyncPin: (pin: String, onDone: (Boolean) -> Unit) -> Unit = { _, cb -> cb(false) },
    onChangeSyncPin: (currentPin: String, newPin: String, onDone: (Boolean) -> Unit) -> Unit = { _, _, cb -> cb(false) },
    onResetSyncPinVault: (onDone: (Boolean) -> Unit) -> Unit = { cb -> cb(false) },
    onClearSyncPinError: () -> Unit = {},
    onReuploadSettings: () -> Unit = {},
    appLockSummary: String = "Off",
    onOpenAppLockSettings: () -> Unit = {},
    onOpenUrl: (String) -> Unit = {},
    translationEngineState: TranslationEngineState = TranslationEngineState(),
    activeModelOperationLangs: Set<String> = emptySet(),
    onRefreshTranslationModels: () -> Unit = {},
    onDownloadTranslationModel: (String) -> Unit = {},
    onDeleteTranslationModel: (String) -> Unit = {},
    onDeleteAllTranslationModels: () -> Unit = {},
    servicesConfig: BansifyServicesConfig = BansifyServicesConfig(),
    warmServiceAppsCount: Int = 0,
    onSetServiceFastCacheEnabled: (Boolean) -> Unit = {},
    onSetServiceMaxCachedApps: (Int) -> Unit = {},
    onSetServiceOpenTarget: (ServiceOpenTarget) -> Unit = {},
    onSetServiceDefaultViewMode: (ServiceViewMode) -> Unit = {},
    onSetServicePullToRefreshEnabled: (Boolean) -> Unit = {},
    onSetServiceAppViewMode: (ServiceId, ServiceViewMode) -> Unit = { _, _ -> },
    onSetServiceVisibleOnHome: (ServiceId, Boolean) -> Unit = { _, _ -> },
    onClearServicesCache: () -> Unit = {},
    onResetServicesConfig: () -> Unit = {},
    performanceConfig: PerformanceConfig = PerformanceConfig(),
    ramSnapshot: DeviceRamSnapshot = DeviceRamSnapshot(),
    onRefreshRamSnapshot: () -> Unit = {},
    onFreeUpRamNow: () -> Unit = {},
    onSetPerformanceMode: (PerformanceMode) -> Unit = {},
    onSetAutoSuspendIdleTabs: (Boolean) -> Unit = {},
    onSetIdleSuspendMinutes: (Int) -> Unit = {},
    onSetMaxLiveTabsOverride: (Int) -> Unit = {},
    onSetReducedAmbientEffects: (Boolean) -> Unit = {},
    onSetPauseHeavyBackgroundMedia: (Boolean) -> Unit = {},
    onSetDisableWebFontsInLite: (Boolean) -> Unit = {},
    onSetCollapseProcessesInLite: (Boolean) -> Unit = {},
    onOpenAboutMemory: () -> Unit = {},
    onResetPerformanceConfig: () -> Unit = {},
    usageTrackingEnabled: Boolean = true,
    usageInsightsVersion: Long = 0L,
    onLoadUsageReport: (UsageTimeframe) -> UsageReportSnapshot = { UsageReportSnapshot(timeframe = it) },
    onSetUsageTrackingEnabled: (Boolean) -> Unit = {},
    onClearUsageReport: () -> Unit = {}
) {
    BackHandler { onBack() }

    when (subScreen) {
        SettingsSubScreen.EXTENSIONS -> {
            ExtensionsScreen(
                settings = settings,
                onBack = onBack,
                onUpdateSettings = onUpdateSettings,
                onBrowseAmoInGeckoTab = onBrowseAmoInGeckoTab,
                onOpenExtensionPage = onOpenExtensionPage,
                onOpenExtensionPopup = { ext -> onOpenExtensionPopupById(ext.id) },
                onShowSnackbar = onShowSnackbar
            )
        }

        SettingsSubScreen.BANSIFY_ACCOUNT -> {
            BansifyAccountScreen(
                accountState = accountState,
                bookmarksCount = bookmarksCount,
                historyCount = historyCount,
                openTabsCount = openTabsCount,
                shortcutsCount = shortcutsCount,
                downloadsCount = downloadsCount,
                onBack = onBack,
                onSignIn = onSignInBansify,
                onUpdateProfile = onUpdateBansifyProfile,
                onSignOut = onSignOutBansify,
                onUpdateSync = onUpdateBansifySync,
                onSyncNow = onSyncNow,
                hasSyncPassphrase = hasSyncPassphrase,
                syncKeyUnreadable = syncKeyUnreadable,
                syncPinUiState = syncPinUiState,
                onRefreshSyncPinStatus = onRefreshSyncPinStatus,
                onSetupSyncPin = onSetupSyncPin,
                onUnlockSyncPin = onUnlockSyncPin,
                onChangeSyncPin = onChangeSyncPin,
                onResetSyncPinVault = onResetSyncPinVault,
                onClearSyncPinError = onClearSyncPinError,
                onReuploadSettings = onReuploadSettings
            )
        }

        SettingsSubScreen.BANSIFY_SERVICES -> {
            BansifyServicesScreen(
                accountState = accountState,
                onBack = onBack,
                onUpdateSync = onUpdateBansifySync,
                onOpenService = onOpenService,
                servicesConfig = servicesConfig,
                warmCachedAppsCount = warmServiceAppsCount,
                onSetFastCacheEnabled = onSetServiceFastCacheEnabled,
                onSetMaxCachedApps = onSetServiceMaxCachedApps,
                onSetOpenTarget = onSetServiceOpenTarget,
                onSetDefaultViewMode = onSetServiceDefaultViewMode,
                onSetPullToRefreshEnabled = onSetServicePullToRefreshEnabled,
                onSetAppViewMode = onSetServiceAppViewMode,
                onSetServiceVisibleOnHome = onSetServiceVisibleOnHome,
                onClearServicesCache = onClearServicesCache,
                onResetServicesConfig = onResetServicesConfig,
                showOnHomeCard = settings.showNtpBansifyServices,
                onToggleShowOnHomeCard = { enabled ->
                    onUpdateSettings { it.copy(showNtpBansifyServices = enabled) }
                }
            )
        }

        SettingsSubScreen.PERFORMANCE -> {
            PerformanceSettingsScreen(
                config = performanceConfig,
                ramSnapshot = ramSnapshot,
                onBack = onBack,
                onRefreshRam = onRefreshRamSnapshot,
                onFreeUpRamNow = onFreeUpRamNow,
                onSetMode = onSetPerformanceMode,
                onSetAutoSuspendIdleTabs = onSetAutoSuspendIdleTabs,
                onSetIdleSuspendMinutes = onSetIdleSuspendMinutes,
                onSetMaxLiveTabsOverride = onSetMaxLiveTabsOverride,
                onSetReducedAmbientEffects = onSetReducedAmbientEffects,
                onSetPauseHeavyBackgroundMedia = onSetPauseHeavyBackgroundMedia,
                onSetDisableWebFontsInLite = onSetDisableWebFontsInLite,
                onSetCollapseProcessesInLite = onSetCollapseProcessesInLite,
                onOpenAboutMemory = onOpenAboutMemory,
                onResetDefaults = onResetPerformanceConfig,
                onOpenUsageInsights = { onNavigateSubScreen(SettingsSubScreen.USAGE_INSIGHTS) }
            )
        }

        SettingsSubScreen.USAGE_INSIGHTS -> {
            UsageInsightsScreen(
                usageVersion = usageInsightsVersion,
                trackingEnabled = usageTrackingEnabled,
                etpBlockedCount = etpBlockedCount,
                openTabsCount = openTabsCount,
                bookmarksCount = bookmarksCount,
                downloadsCount = downloadsCount,
                loadReport = onLoadUsageReport,
                onBack = onBack,
                onSetTrackingEnabled = onSetUsageTrackingEnabled,
                onClearUsageReport = onClearUsageReport,
                onOpenUrl = onOpenUrl
            )
        }

        SettingsSubScreen.HELP_SUPPORT -> {
            HelpSupportScreen(
                settings = settings,
                etpBlockedCount = etpBlockedCount,
                onBack = onBack,
                onNavigateSubScreen = onNavigateSubScreen,
                onShowSnackbar = onShowSnackbar,
                onOpenPublicReports = {
                    onOpenUrl(CommunityReportApi.PUBLIC_REPORTS_URL)
                }
            )
        }

        SettingsSubScreen.FEEDBACK -> {
            FeedbackRatingScreen(
                settings = settings,
                onBack = onBack,
                onShowSnackbar = onShowSnackbar,
                onOpenPublicReports = {
                    onOpenUrl(CommunityReportApi.PUBLIC_REPORTS_URL)
                }
            )
        }

        SettingsSubScreen.BUG_REPORT -> {
            BugReportContributionScreen(
                settings = settings,
                activeTabUrl = activeTab.url,
                etpBlockedCount = etpBlockedCount,
                onBack = onBack,
                onShowSnackbar = onShowSnackbar,
                onOpenPublicReports = {
                    onOpenUrl(CommunityReportApi.PUBLIC_REPORTS_URL)
                }
            )
        }

        SettingsSubScreen.MY_REPORTS -> {
            MyReportsScreen(
                onBack = onBack,
                onShowSnackbar = onShowSnackbar
            )
        }

        SettingsSubScreen.COMMUNITY_CREDITS -> {
            CommunityCreditsScreen(
                onBack = onBack,
                onOpenUrl = onOpenUrl
            )
        }

        SettingsSubScreen.DEVELOPER_OPTIONS,
        SettingsSubScreen.DEV_REMOTE_DEBUGGING,
        SettingsSubScreen.DEV_JS_CONSOLE,
        SettingsSubScreen.DEV_PAGE_SOURCE,
        SettingsSubScreen.DEV_DEVICE_INFO,
        SettingsSubScreen.DEV_USER_AGENT,
        SettingsSubScreen.DEV_SITE_DATA,
        SettingsSubScreen.DEV_ERROR_LOG,
        SettingsSubScreen.APP_CRASH_LOGS -> {
            DeveloperOptionsScreenContent(
                subScreen = subScreen,
                settings = settings,
                activeTab = activeTab,
                deviceDefaultUserAgent = deviceDefaultUserAgent,
                effectiveUserAgent = effectiveUserAgent,
                consoleEntries = consoleEntries,
                devErrorEntries = devErrorEntries,
                onBack = onBack,
                onNavigateSubScreen = onNavigateSubScreen,
                onSetMasterEnabled = onSetDeveloperOptionsMasterEnabled,
                onSetShowDevToolsInMenu = { enabled ->
                    onUpdateSettings { it.copy(showDeveloperToolsInMenu = enabled) }
                },
                onSetRemoteDebuggingEnabled = onSetRemoteDebuggingEnabled,
                onResetDeveloperSettings = onResetDeveloperSettings,
                onEvaluateConsoleSnippet = onEvaluateConsoleSnippet,
                onClearConsole = onClearConsole,
                onClearDevErrors = onClearDevErrors,
                onApplyUserAgent = onApplyUserAgent,
                onShowSnackbar = onShowSnackbar
            )
        }

        SettingsSubScreen.MAIN -> {
            BansifySettingsHome(
                settings = settings,
                appVersion = BuildConfig.VERSION_NAME,
                preferenceCount = 21,
                onBack = onBack,
                onNavigate = onNavigateSubScreen,
                onReplayOnboarding = {
                    onUpdateSettings { it.copy(onboardingCompleted = false) }
                },
                appLockSummary = appLockSummary,
                onOpenAppLockSettings = onOpenAppLockSettings
            )
        }

        else -> {
            SettingsSubScreenContent(
                subScreen = subScreen,
                updateState = updateState,
                autoCheckUpdates = autoCheckUpdates,
                showUpdatePopup = showUpdatePopup,
                includeBetaUpdates = includeBetaUpdates,
                updateInstallMethod = updateInstallMethod,
                shizukuStatus = shizukuStatus,
                isInstallingWithShizuku = isInstallingWithShizuku,
                onCheckForUpdates = onCheckForUpdates,
                onDownloadUpdate = onDownloadUpdate,
                onInstallUpdate = onInstallUpdate,
                onOpenPlayListing = onOpenPlayListing,
                onSetAutoCheckUpdates = onSetAutoCheckUpdates,
                onSetShowUpdatePopup = onSetShowUpdatePopup,
                onSetIncludeBetaUpdates = onSetIncludeBetaUpdates,
                onSelectUpdateInstallMethod = onSelectUpdateInstallMethod,
                onRequestShizukuPermission = onRequestShizukuPermission,
                onCancelUpdateDownload = onCancelUpdateDownload,
                onOpenUpdateSheet = onOpenUpdateSheet,
                settings = settings,
                onBack = onBack,
                onNavigateSubScreen = onNavigateSubScreen,
                onOpenDeleteBrowsingData = onOpenDeleteBrowsingData,
                onUpdateSettings = onUpdateSettings,
                etpBlockedCount = etpBlockedCount,
                sitePermissionDecisions = sitePermissionDecisions,
                onResetEtpBlockedCount = onResetEtpBlockedCount,
                onForgetSitePermission = onForgetSitePermission,
                onForgetAllSitePermissions = onForgetAllSitePermissions,
                onToggleSiteNotification = onToggleSiteNotification,
                onRequestOsNotificationPermission = onRequestOsNotificationPermission,
                credentials = credentials,
                onSaveCredential = onSaveCredential,
                onDeleteCredential = onDeleteCredential,
                onDeleteAllCredentials = onDeleteAllCredentials,
                savedAddresses = savedAddresses,
                onSaveAddress = onSaveAddress,
                onDeleteAddress = onDeleteAddress,
                onApplicationVersionClick = onApplicationVersionClick,
                onOpenGeckoDiagnostics = onOpenGeckoDiagnostics,
                activeTab = activeTab,
                onShowSnackbar = onShowSnackbar,
                onOpenUrl = onOpenUrl,
                translationEngineState = translationEngineState,
                activeModelOperationLangs = activeModelOperationLangs,
                onRefreshTranslationModels = onRefreshTranslationModels,
                onDownloadTranslationModel = onDownloadTranslationModel,
                onDeleteTranslationModel = onDeleteTranslationModel,
                onDeleteAllTranslationModels = onDeleteAllTranslationModels,
                isSignedIn = accountState.isSignedIn,
                syncPinUiState = syncPinUiState,
                onSetupSyncPin = onSetupSyncPin,
                onUnlockSyncPin = onUnlockSyncPin,
                onChangeSyncPin = onChangeSyncPin,
                onResetSyncPinVault = onResetSyncPinVault,
                onClearSyncPinError = onClearSyncPinError,
                appLockSummary = appLockSummary,
                onOpenAppLockSettings = onOpenAppLockSettings
            )
        }
    }
}

@Composable
fun ExpressiveSettingsSectionTitle(title: String) {
    val isDark = LocalIsDarkBrowserTheme.current
    val accent = if (isDark) {
        BansifyTokens.DarkPrimary
    } else {
        BansifyTokens.LightPrimary
    }
    Text(
        text = title.uppercase(),
        color = accent,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.sp,
        modifier = Modifier.padding(start = 2.dp, top = 12.dp, bottom = 8.dp)
    )
}

@Composable
fun ExpressiveSettingsCardRow(
    index: Int,
    totalCount: Int,
    title: String,
    subtitle: String? = null,
    testTag: String = "",
    icon: ImageVector? = null,
    pastel: BansifyPastelPair = bansifyPastelPair(index),
    onClick: () -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val compact = LocalCompactDensity.current
    val expressivePastel = LocalExpressivePastelCards.current
    val onSurface = if (isDark) BansifyTokens.DarkOnSurface else BansifyTokens.LightOnSurface
    val onVariant = if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant
    val badgeBg = if (expressivePastel) {
        pastel.container
    } else {
        if (isDark) BansifyTokens.DarkContainerHighest else BansifyTokens.LightContainerHighest
    }
    val badgeFg = if (expressivePastel) {
        pastel.onContainer
    } else {
        MaterialTheme.colorScheme.primary
    }

    ExpressiveGroupedCard(
        index = index,
        totalCount = totalCount,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier)
                .padding(horizontal = 16.dp, vertical = if (compact) 10.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (icon != null) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(badgeBg, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = badgeFg,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = onSurface,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = onVariant,
                        fontSize = 13.sp
                    )
                }
            }
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = onVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
