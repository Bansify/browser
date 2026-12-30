package com.bansify.browser.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import com.bansify.browser.BuildConfig
import com.bansify.browser.R
import com.bansify.browser.browser.GeckoEngineController
import com.bansify.browser.browser.gecko.ExtensionActionController
import com.bansify.browser.browser.gecko.ExtensionManager
import com.bansify.browser.browser.gecko.GeckoSessionRegistry
import com.bansify.browser.browser.gecko.PasskeyVaultBridge
import com.bansify.browser.browser.gecko.UserscriptManager
import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.data.BrowserOverlay
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.PendingPasswordCapture
import com.bansify.browser.data.ReadingModeContent
import com.bansify.browser.data.SettingsSubScreen
import com.bansify.browser.data.SitePermission
import com.bansify.browser.data.WebAppManifestInfo
import com.bansify.browser.ui.components.AddToHomeScreenDialog
import com.bansify.browser.ui.components.AppLockSettingsSheet
import com.bansify.browser.ui.components.BookmarkEditDialog
import com.bansify.browser.ui.components.DownloadConfirmDialog
import com.bansify.browser.ui.components.ExtensionInstallDialog
import com.bansify.browser.ui.components.ExtensionPopupSheet
import com.bansify.browser.ui.components.ExtensionToolbarBottomSheet
import com.bansify.browser.ui.components.ExternalAppHandoffDialog
import com.bansify.browser.ui.components.GeckoOverlayHosts
import com.bansify.browser.ui.components.GeckoPromptDialogHost
import com.bansify.browser.ui.components.InAppDocumentViewerOverlay
import com.bansify.browser.ui.components.NativeVideoPlayerOverlay
import com.bansify.browser.ui.components.PageInfoBottomSheet
import com.bansify.browser.ui.components.PasskeyPromptSheet
import com.bansify.browser.ui.components.ProfileSwitcherBottomSheet
import com.bansify.browser.browser.TabHygieneHelper
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.data.SiteViewOverride
import com.bansify.browser.data.SiteViewPreferencesStore
import com.bansify.browser.ui.components.CommandPaletteCategory
import com.bansify.browser.ui.components.CommandPaletteDialog
import com.bansify.browser.ui.components.CommandPaletteItem
import com.bansify.browser.ui.components.HomeWallpaperPickerSheet
import com.bansify.browser.ui.components.LinkPreviewSheet
import com.bansify.browser.ui.components.ReadingModeOverlay
import com.bansify.browser.ui.components.SavePasswordBottomSheet
import com.bansify.browser.ui.components.ShareQrDialog
import com.bansify.browser.ui.components.SitePermissionDialog
import com.bansify.browser.ui.components.TranslatePageSheet
import com.bansify.browser.ui.components.UpdateAvailableSheet
import com.bansify.browser.ui.components.UserscriptInstallDialog
import com.bansify.browser.ui.components.buildCommandPaletteItems
import com.bansify.browser.viewmodel.*

@Composable
internal fun BrowserAppDialogsAndSheetsHost(
    viewModel: BrowserViewModel,
    activeTab: BrowserTab,
    settings: BrowserSettings,
    isDarkNow: Boolean,
    pendingPermission: PendingSitePermission?,
    onRequestOsPermission: (String, Boolean) -> Unit,
    signInError: String?,
    readingMode: ReadingModeContent?,
    showPageInfo: Boolean,
    editingBookmark: BookmarkEntity?,
    pendingPasswordCapture: PendingPasswordCapture?,
    pendingHomeScreenShortcut: WebAppManifestInfo?
) {
    val context = LocalContext.current

    pendingPermission?.let { pending ->
        SitePermissionDialog(
            pending = pending,
            onAnswer = { grant, remember ->
                if (!grant) {
                    viewModel.answerPendingPermission(false, remember)
                } else {
                    val androidPermission = when (pending.permission) {
                        SitePermission.CAMERA -> Manifest.permission.CAMERA
                        SitePermission.MICROPHONE -> Manifest.permission.RECORD_AUDIO
                        SitePermission.LOCATION -> Manifest.permission.ACCESS_FINE_LOCATION
                        SitePermission.NOTIFICATIONS ->
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                                Manifest.permission.POST_NOTIFICATIONS
                            } else {
                                null
                            }
                    }
                    val alreadyGranted = androidPermission == null ||
                        ContextCompat.checkSelfPermission(context, androidPermission) ==
                        PackageManager.PERMISSION_GRANTED
                    if (alreadyGranted) {
                        viewModel.answerPendingPermission(true, remember)
                    } else {
                        onRequestOsPermission(androidPermission, remember)
                    }
                }
            }
        )
    }

    val pendingExternalApp = viewModel.pendingExternalAppPrompt.collectAsState().value
    pendingExternalApp?.let { request ->
        ExternalAppHandoffDialog(
            pending = request,
            onAnswer = { openApp, alwaysOpen, openInBrowserInstead ->
                viewModel.answerPendingExternalAppPrompt(
                    openApp = openApp,
                    alwaysOpen = alwaysOpen,
                    openInBrowserInstead = openInBrowserInstead
                )
            }
        )
    }

    signInError?.let { detail ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissSignInError() },
            title = { Text(stringResource(R.string.dialog_signin_failed_title)) },
            text = {
                Text(detail + "\n\nApp " + BuildConfig.VERSION_NAME)
            },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissSignInError() }) {
                    Text(stringResource(R.string.dialog_close_button))
                }
            }
        )
    }

    readingMode?.let { article ->
        ReadingModeOverlay(
            content = article,
            initialDark = isDarkNow,
            onClose = { viewModel.closeReadingMode() }
        )
    }

    val activeNativeVideo = viewModel.activeNativeVideoPlayer.collectAsState().value
    if (activeNativeVideo != null) {
        NativeVideoPlayerOverlay(
            title = activeNativeVideo.title.ifBlank { activeTab.title },
            directVideoUrl = activeNativeVideo.videoUrl,
            activeTabId = activeNativeVideo.tabId.ifBlank { activeTab.id },
            userAgent = GeckoEngineController.buildGeckoUserAgent(isDesktop = activeTab.isDesktopSite),
            onClose = {
                viewModel.closeNativeVideoPlayer()
            }
        )
    }

    val siteViewOverrides = viewModel.siteViewOverrides.collectAsState().value
    val etpBlockedCount = GeckoEngineController.etpBlockedCount.collectAsState().value
    if (showPageInfo && !activeTab.isNewTab) {
        val hostKey = SiteViewPreferencesStore.normalizeHostKey(activeTab.url)
        val currentSiteOverride = siteViewOverrides[hostKey] ?: SiteViewOverride()
        PageInfoBottomSheet(
            tab = activeTab,
            cookiesAllowed = settings.cookiesEnabled,
            etpBlockedCount = etpBlockedCount,
            cookieBannerAutoRejectEnabled = settings.cookieBannerAutoReject,
            pageZoomPercent = settings.textZoomPercent,
            siteViewOverride = currentSiteOverride,
            onSetSiteDesktopOverride = { value ->
                viewModel.setSiteDesktopOverride(activeTab.url, value)
            },
            onSetSiteForceDarkOverride = { value ->
                viewModel.setSiteForceDarkOverride(activeTab.url, value)
            },
            onToggleSiteGeckoEtp = { enabled ->
                GeckoSessionRegistry.updateSettingsForAll(viewModel.tabs.value, settings)
                GeckoSessionRegistry.reload(
                    activeTab.id,
                    fallbackUrl = activeTab.url,
                    bypassCache = true
                )
                viewModel.showSnackbar(
                    if (enabled) "Gecko ETP enabled for this site" else "Gecko ETP bypassed for this site"
                )
            },
            onAdjustPageZoom = { target ->
                val clamped = target.coerceIn(50, 200)
                viewModel.updateSettings { it.copy(textZoomPercent = clamped) }
                GeckoSessionRegistry.setPageZoomPercent(
                    zoomPercent = clamped,
                    settings = settings.copy(textZoomPercent = clamped)
                )
            },
            onDismiss = { viewModel.setPageInfoVisible(false) },
            onClearSiteData = {
                viewModel.clearSiteDataForActiveSite {
                    GeckoSessionRegistry.reload(
                        activeTab.id,
                        fallbackUrl = activeTab.url,
                        bypassCache = true
                    )
                }
            },
            onOpenSiteSettings = {
                viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.SITE_SETTINGS))
            },
            onShareUrl = {
                shareBrowserText(
                    context,
                    activeTab.title,
                    activeTab.url,
                    stripTracking = settings.stripTrackingParamsEnabled
                )
            },
            onShareQrCode = {
                viewModel.setShareQrDialogVisible(true)
            }
        )
    }

    val showShareQr = viewModel.showShareQrDialog.collectAsState().value
    if (showShareQr && !activeTab.isNewTab) {
        val qrUrl = if (settings.stripTrackingParamsEnabled) {
            UrlUtils.stripTrackingParameters(activeTab.url)
        } else {
            activeTab.url
        }
        ShareQrDialog(
            title = activeTab.title,
            url = qrUrl,
            onDismiss = { viewModel.setShareQrDialogVisible(false) },
            onCopyLink = {
                copyBrowserUrlToClipboard(context, viewModel, qrUrl, stripTracking = false)
            },
            onShareLink = {
                shareBrowserText(context, activeTab.title, qrUrl, stripTracking = false)
            }
        )
    }

    val translateSheetVisible = viewModel.translateSheetVisible.collectAsState().value
    if (translateSheetVisible && !activeTab.isNewTab) {
        val tabTransState = viewModel.activeTranslationState.collectAsState().value
        val engineState = viewModel.translationEngineState.collectAsState().value
        val pairSizeBytes = viewModel.pendingPairDownloadSizeBytes.collectAsState().value
        TranslatePageSheet(
            tabTranslationState = tabTransState,
            engineState = engineState,
            pairDownloadSizeBytes = pairSizeBytes,
            onDismiss = { viewModel.dismissTranslateSheet() },
            onSelectPair = { from, to -> viewModel.checkTranslationPairSize(from, to) },
            onTranslate = { from, to -> viewModel.translateActiveTab(from, to) },
            onRestoreOriginal = { viewModel.restoreActiveTabOriginal() },
            onRetryLoad = { viewModel.refreshTranslationData(includeModels = false) },
            onOpenLanguagePacks = {
                viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.TRANSLATION_MODELS))
            }
        )
    }

    val showExtensionsSheet = viewModel.showExtensionsToolbarSheet.collectAsState().value
    if (showExtensionsSheet) {
        ExtensionToolbarBottomSheet(
            activeTab = activeTab,
            onDismiss = { viewModel.setExtensionsToolbarSheetVisible(false) },
            onReloadActiveTab = {
                GeckoSessionRegistry.reload(
                    activeTab.id,
                    fallbackUrl = activeTab.url
                )
            },
            onOpenExtensionPopup = { ext ->
                val opened = ExtensionActionController.openExtensionPopupOrOptions(
                    context = context,
                    extension = ext,
                    activeTabId = activeTab.id
                )
                if (!opened) {
                    viewModel.showSnackbar("This extension does not provide a popup panel or options page")
                }
            },
            onOpenExtensionOptions = { extUrl, extTitle ->
                val allowPrivate = activeTab.isIncognito &&
                    ExtensionManager.extensions.value.any { ext ->
                        val base = ext.metaData.baseUrl
                        !base.isNullOrBlank() &&
                            extUrl.startsWith(base, ignoreCase = true) &&
                            ext.metaData.allowedInPrivateBrowsing == true
                    }
                viewModel.createNewTab(
                    url = extUrl,
                    isIncognito = allowPrivate,
                    initialTitle = extTitle,
                    openerTabId = activeTab.id
                )
            },
            onOpenExtensionsManager = {
                viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.EXTENSIONS))
            },
            onBrowseAmoStore = {
                viewModel.createNewTab(
                    url = ExtensionManager.AMO_ANDROID_STORE_URL,
                    isIncognito = activeTab.isIncognito,
                    openerTabId = activeTab.id
                )
            },
            onShowSnackbar = { msg -> viewModel.showSnackbar(msg) }
        )
    }

    val activeExtPopup = ExtensionActionController
        .activePopup
        .collectAsState()
        .value
    val extIcons = ExtensionActionController
        .extensionIcons
        .collectAsState()
        .value
    activeExtPopup?.let { popup ->
        ExtensionPopupSheet(
            popup = popup,
            iconBitmap = extIcons[popup.extensionId],
            onOpenOptionsPage = { url, title ->
                val allowPrivate = activeTab.isIncognito &&
                    ExtensionManager.extensions.value
                        .firstOrNull { it.id == popup.extensionId }
                        ?.metaData?.allowedInPrivateBrowsing == true
                viewModel.createNewTab(
                    url = url,
                    isIncognito = allowPrivate,
                    initialTitle = title,
                    openerTabId = activeTab.id
                )
            },
            onDismiss = {
                ExtensionActionController.dismissPopup()
            }
        )
    }

    val activeInAppDoc = viewModel.activeInAppDocument.collectAsState().value
    if (activeInAppDoc != null) {
        InAppDocumentViewerOverlay(
            document = activeInAppDoc,
            onClose = { viewModel.closeInAppDocument() }
        )
    }

    editingBookmark?.let { bm ->
        BookmarkEditDialog(
            bookmark = bm,
            onDismiss = { viewModel.startEditingBookmark(null) },
            onSave = { id, title, url, folder ->
                viewModel.saveBookmark(id, title, url, folder)
            },
            onDelete = { id -> viewModel.deleteBookmark(id) }
        )
    }

    pendingPasswordCapture?.let { capture ->
        SavePasswordBottomSheet(
            capture = capture,
            onDismiss = { viewModel.dismissPendingPasswordCapture(neverSaveForSite = false) },
            onNeverSave = { viewModel.dismissPendingPasswordCapture(neverSaveForSite = true) },
            onConfirmSave = { username, plainPassword ->
                viewModel.confirmSavePendingPassword(username, plainPassword)
            }
        )
    }

    val pendingPasskeyPrompt = PasskeyVaultBridge
        .pendingPrompt
        .collectAsState()
        .value
    pendingPasskeyPrompt?.let { prompt ->
        PasskeyPromptSheet(
            prompt = prompt,
            onDismissCancel = {
                PasskeyVaultBridge.cancel(prompt.requestId)
            },
            onUseOtherProvider = {
                PasskeyVaultBridge.fallbackToOtherProvider(prompt.requestId)
            }
        )
    }

    pendingHomeScreenShortcut?.let { manifestInfo ->
        AddToHomeScreenDialog(
            manifestInfo = manifestInfo,
            onDismiss = { viewModel.dismissAddToHomeScreenSheet() },
            onConfirmAdd = { label, startUrl, mode ->
                viewModel.dismissAddToHomeScreenSheet()
                createBrowserLauncherShortcut(context, viewModel, activeTab, label, startUrl, mode)
            }
        )
    }

    val showProfileSwitcher = viewModel.showProfileSwitcherSheet.collectAsState().value
    val appLockState = viewModel.appLockState.collectAsState().value
    val startupProfileMode = viewModel.startupProfileMode.collectAsState().value
    val profiles = viewModel.profiles.collectAsState().value
    if (showProfileSwitcher) {
        val activeProfile = viewModel.activeProfile.collectAsState().value
        val profileAccounts = viewModel.profileAccounts.collectAsState().value
        ProfileSwitcherBottomSheet(
            profiles = profiles,
            activeProfile = activeProfile,
            profileAccounts = profileAccounts,
            appLockState = appLockState,
            startupProfileMode = startupProfileMode,
            onSetStartupProfileMode = { mode -> viewModel.setStartupProfileMode(mode) },
            onOpenAppLockSettings = { viewModel.setAppLockSettingsSheetVisible(true) },
            onDismiss = { viewModel.setProfileSwitcherVisible(false) },
            onSelectProfile = { profileId -> viewModel.switchBrowserProfile(profileId) },
            onCreateProfile = { name, colorHex ->
                viewModel.createAndSwitchBrowserProfile(name = name, colorHex = colorHex)
            },
            onCreateProfileAndSignIn = { colorHex ->
                viewModel.createAndSwitchBrowserProfile(
                    name = "Profile ${profiles.size + 1}",
                    colorHex = colorHex,
                    startSignInAfterCreate = true
                )
            },
            onRenameProfile = { profileId, newName ->
                viewModel.renameBrowserProfile(profileId, newName)
            },
            onDeleteProfile = { profileId -> viewModel.deleteBrowserProfile(profileId) },
            onSignInActiveProfile = { viewModel.startBansifySignIn() },
            onOpenAccountSettings = {
                viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.BANSIFY_ACCOUNT))
            }
        )
    }

    val showAppLockSettings = viewModel.showAppLockSettingsSheet.collectAsState().value
    if (showAppLockSettings) {
        AppLockSettingsSheet(
            lockState = appLockState,
            profiles = profiles,
            startupProfileMode = startupProfileMode,
            onDismiss = { viewModel.setAppLockSettingsSheetVisible(false) },
            onSetupPin = { pin, len -> viewModel.setupAppLockPin(pin, pinLength = len) },
            onChangePin = { current, next, len -> viewModel.changeAppLockPin(current, next, len) },
            onVerifyPin = { pin -> viewModel.verifyAppLockPin(pin, unlockSessionOnSuccess = true) },
            onDisableLock = { viewModel.disableAppLock() },
            onSetApplyToAllProfiles = { applyAll -> viewModel.setAppLockApplyToAllProfiles(applyAll) },
            onSetProfileLocked = { profileId, locked -> viewModel.setProfileAppLockEnabled(profileId, locked) },
            onSetBiometricEnabled = { enabled -> viewModel.setAppLockBiometricEnabled(enabled) },
            onSetTimeout = { timeout -> viewModel.setAppLockTimeout(timeout) },
            onSetDefaultProfile = { profileId -> viewModel.setDefaultBrowserProfile(profileId) },
            onSetStartupProfileMode = { mode -> viewModel.setStartupProfileMode(mode) },
            onLockNow = { viewModel.lockBrowserNow() }
        )
    }

    val showUpdateSheet = viewModel.showUpdateSheet.collectAsState().value
    val currentUpdateState = viewModel.updateState.collectAsState().value
    val updateInstallMethod = viewModel.updateInstallMethod.collectAsState().value
    val shizukuStatus = viewModel.shizukuStatus.collectAsState().value
    val isInstallingWithShizuku = viewModel.isInstallingWithShizuku.collectAsState().value
    val activeRelease = viewModel.activeUpdateRelease()
    if (showUpdateSheet && activeRelease != null) {
        UpdateAvailableSheet(
            updateState = currentUpdateState,
            release = activeRelease,
            currentVersionName = BuildConfig.VERSION_NAME,
            currentVersionCode = BuildConfig.VERSION_CODE,
            installMethod = updateInstallMethod,
            shizukuStatus = shizukuStatus,
            isInstallingWithShizuku = isInstallingWithShizuku,
            onSelectInstallMethod = { viewModel.setUpdateInstallMethod(it) },
            onRequestShizukuPermission = { viewModel.requestShizukuUpdatePermission() },
            onDownloadAndInstall = { viewModel.downloadUpdate() },
            onCancelDownload = { viewModel.cancelUpdateDownload() },
            onInstallReady = { viewModel.installPendingUpdate() },
            onAboutThisUpdate = { rel -> viewModel.openAboutThisUpdate(rel) },
            onDismiss = { viewModel.dismissUpdateSheet() }
        )
    }

    val pendingExtensionInstall = ExtensionManager
        .pendingInstallPrompt
        .collectAsState()
        .value
    pendingExtensionInstall?.let { prompt ->
        ExtensionInstallDialog(prompt = prompt)
    }

    val pendingUserscriptInstall = UserscriptManager
        .pendingInstallPrompt
        .collectAsState()
        .value
    pendingUserscriptInstall?.let { prompt ->
        UserscriptInstallDialog(prompt = prompt)
    }

    val pendingDownloadConfirm = viewModel.pendingDownloadConfirm.collectAsState().value
    pendingDownloadConfirm?.let { req ->
        DownloadConfirmDialog(
            request = req,
            onConfirm = { finalName -> viewModel.confirmPendingDownload(finalName) },
            onCancel = { viewModel.cancelPendingDownload() }
        )
    }

    val previewLinkUrl = viewModel.previewLinkUrl.collectAsState().value
    if (!previewLinkUrl.isNullOrBlank()) {
        LinkPreviewSheet(
            url = previewLinkUrl,
            isIncognito = activeTab.isIncognito,
            onDismiss = { viewModel.closeLinkPreview() },
            onOpenInNewTab = { url, incog ->
                viewModel.createNewTab(url = url, isIncognito = incog, openerTabId = activeTab.id)
            },
            onCopyLink = { url -> copyBrowserUrlToClipboard(context, viewModel, url) },
            onShareLink = { title, url -> shareBrowserText(context, title, url) }
        )
    }

    val showHomeWallpaperSheet = viewModel.showHomeWallpaperSheet.collectAsState().value
    if (showHomeWallpaperSheet) {
        val wallpaperConfig = viewModel.homeWallpaperConfig.collectAsState().value
        HomeWallpaperPickerSheet(
            config = wallpaperConfig,
            isDark = isDarkNow,
            onSelectPreset = { preset -> viewModel.selectHomeWallpaperPreset(preset) },
            onImportCustomUri = { uri -> viewModel.importHomeWallpaperUri(uri) },
            onDimPercentChange = { percent -> viewModel.setHomeWallpaperDimPercent(percent) },
            onReset = { viewModel.resetHomeWallpaper() },
            onDismiss = { viewModel.setHomeWallpaperSheetVisible(false) }
        )
    }

    val showCommandPalette = viewModel.showCommandPalette.collectAsState().value
    if (showCommandPalette) {
        val allTabs = viewModel.tabs.collectAsState().value
        val bookmarks = viewModel.bookmarks.collectAsState().value
        val recentlyClosed = viewModel.recentlyClosedTabs.collectAsState().value
        val paletteActions = listOf(
            CommandPaletteItem("act_new_tab", "New tab", "Open a normal tab", CommandPaletteCategory.ACTION, "Ctrl+T") {
                viewModel.createNewTab(isIncognito = false)
            },
            CommandPaletteItem("act_incognito", "New Incognito tab", "Browse privately", CommandPaletteCategory.ACTION, "Ctrl+Shift+N") {
                viewModel.createNewTab(isIncognito = true)
            },
            CommandPaletteItem("act_split", "Toggle split view", "View two tabs side by side", CommandPaletteCategory.ACTION) {
                if (viewModel.splitViewState.value.isActive) viewModel.closeSplitView()
                else viewModel.openTabInSplitView(activeTab.id)
            },
            CommandPaletteItem("act_dupes", "Close duplicate tabs", "Clean up repeated open URLs", CommandPaletteCategory.ACTION) {
                viewModel.closeDuplicateTabs()
            },
            CommandPaletteItem("act_inactive", "Close inactive tabs (7+ days)", "Free RAM from old untouched tabs", CommandPaletteCategory.ACTION) {
                val count = viewModel.closeInactiveTabs(TabHygieneHelper.DEFAULT_INACTIVE_THRESHOLD_MS)
                if (count == 0) viewModel.showSnackbar("No inactive tabs found")
            },
            CommandPaletteItem("act_ram", "Free up RAM", "Suspend idle background tabs", CommandPaletteCategory.ACTION) {
                viewModel.freeUpRamNow()
            },
            CommandPaletteItem("act_desktop", if (activeTab.isDesktopSite) "Switch to mobile site" else "Switch to desktop site", "Toggle active tab site mode", CommandPaletteCategory.ACTION) {
                val enabled = viewModel.toggleDesktopSiteForActiveTab()
                GeckoSessionRegistry.setDesktopSite(activeTab.id, enabled)
            },
            CommandPaletteItem("act_wallpaper", "Customize home wallpaper", "Choose gradient or photo", CommandPaletteCategory.ACTION) {
                viewModel.setHomeWallpaperSheetVisible(true)
            },
            CommandPaletteItem("act_downloads", "Downloads", "View downloaded files", CommandPaletteCategory.ACTION, "Ctrl+J") {
                viewModel.openOverlay(BrowserOverlay.Downloads)
            },
            CommandPaletteItem("act_history", "History", "Browse visit history", CommandPaletteCategory.ACTION, "Ctrl+H") {
                viewModel.openOverlay(BrowserOverlay.History)
            },
            CommandPaletteItem("act_extensions", "Extensions", "Manage browser add-ons", CommandPaletteCategory.ACTION, "Ctrl+Shift+E") {
                viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.EXTENSIONS))
            },
            CommandPaletteItem("act_settings", "Settings", "Preferences, privacy, and sync", CommandPaletteCategory.ACTION, "Ctrl+,") {
                viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.MAIN))
            }
        )
        CommandPaletteDialog(
            items = buildCommandPaletteItems(
                tabs = allTabs,
                activeTabId = activeTab.id,
                bookmarks = bookmarks,
                recentlyClosed = recentlyClosed,
                actions = paletteActions,
                onSelectTab = { tabId -> viewModel.selectTab(tabId) },
                onOpenUrl = { url -> viewModel.openUrlInActiveTab(url) }
            ),
            onDismiss = { viewModel.setCommandPaletteVisible(false) }
        )
    }

    GeckoOverlayHosts(
        onOpenInNewTab = { url, incog ->
            viewModel.createNewTab(
                url = url,
                isIncognito = incog,
                openerTabId = activeTab.id
            )
        },
        onPreviewLink = { url -> viewModel.openLinkPreview(url) },
        onCopyLink = { url -> copyBrowserUrlToClipboard(context, viewModel, url) },
        onShareLink = { title, url -> shareBrowserText(context, title, url) },
        onDownloadUrl = { url, suggestedName, incog ->
            viewModel.enqueueDirectDownload(
                url = url,
                suggestedFileName = suggestedName,
                isIncognito = incog
            )
        }
    )

    GeckoPromptDialogHost()
}
