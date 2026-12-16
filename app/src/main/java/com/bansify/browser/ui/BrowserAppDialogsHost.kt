package com.bansify.browser.ui

import android.Manifest
import android.content.pm.PackageManager
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.bansify.browser.BuildConfig
import com.bansify.browser.R
import com.bansify.browser.browser.PageTranslationState
import com.bansify.browser.browser.WebViewPool
import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.data.BrowserOverlay
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.JsDialogState
import com.bansify.browser.data.PendingPasswordCapture
import com.bansify.browser.data.ReadingModeContent
import com.bansify.browser.data.SettingsSubScreen
import com.bansify.browser.data.SitePermission
import com.bansify.browser.data.WebAppManifestInfo
import com.bansify.browser.ui.components.AddToHomeScreenDialog
import com.bansify.browser.ui.components.BookmarkEditDialog
import com.bansify.browser.ui.components.PageInfoBottomSheet
import com.bansify.browser.ui.components.QrAction
import com.bansify.browser.ui.components.QrScannerBottomSheet
import com.bansify.browser.ui.components.ReadingModeOverlay
import com.bansify.browser.ui.components.SafeBrowsingDialog
import com.bansify.browser.ui.components.SavePasswordBottomSheet
import com.bansify.browser.ui.components.SitePermissionDialog
import com.bansify.browser.ui.components.TranslatePageBottomSheet
import com.bansify.browser.ui.components.WebViewJsDialog
import com.bansify.browser.viewmodel.*
import kotlinx.coroutines.launch

@Composable
internal fun BrowserAppDialogsAndSheetsHost(
    viewModel: BrowserViewModel,
    webViewPool: WebViewPool,
    activeTab: BrowserTab,
    settings: BrowserSettings,
    isDarkNow: Boolean,
    pendingPermission: PendingSitePermission?,
    onRequestOsPermission: (String, Boolean) -> Unit,
    safeBrowsingWarning: SafeBrowsingWarning?,
    signInError: String?,
    readingMode: ReadingModeContent?,
    customFullscreenView: View?,
    onCloseCustomFullscreen: () -> Unit = {},
    showPageInfo: Boolean,
    showTranslate: Boolean,
    translationState: PageTranslationState,
    showQrScanner: Boolean,
    editingBookmark: BookmarkEntity?,
    jsDialog: JsDialogState?,
    pendingPasswordCapture: PendingPasswordCapture?,
    pendingHomeScreenShortcut: WebAppManifestInfo?
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    fun switchTabEngineWithCookieSync(
        tabSnapshot: BrowserTab,
        targetEngine: com.bansify.browser.data.BrowserEngine
    ) {
        if (BuildConfig.HAS_GECKOVIEW) {
            com.bansify.browser.browser.gecko.EngineCookieSyncBridge.armEngineSwitchGate(targetEngine)
        }
        coroutineScope.launch {
            try {
                if (BuildConfig.HAS_GECKOVIEW && !tabSnapshot.isIncognito) {
                    if (targetEngine == com.bansify.browser.data.BrowserEngine.GECKOVIEW) {
                        val extra = if (!tabSnapshot.isNewTab) listOf(tabSnapshot.url) else emptyList()
                        com.bansify.browser.browser.gecko.GeckoRuntimeProvider.get(context, viewModel.settings.value)
                        com.bansify.browser.browser.gecko.EngineCookieSyncBridge.syncWebViewToGeckoAndAwait(
                            extraUrls = extra,
                            timeoutMs = 1_600L
                        )
                    } else {
                        com.bansify.browser.browser.gecko.EngineCookieSyncBridge.syncGeckoToWebViewAndAwait(
                            timeoutMs = 1_600L
                        )
                    }
                }
            } finally {
                if (BuildConfig.HAS_GECKOVIEW) {
                    com.bansify.browser.browser.gecko.EngineCookieSyncBridge.releaseEngineSwitchGate(targetEngine)
                }
            }
            val latestSettings = viewModel.settings.value
            val latestTab = viewModel.tabs.value.firstOrNull { it.id == tabSnapshot.id } ?: tabSnapshot
            if (BuildConfig.HAS_GECKOVIEW && targetEngine == com.bansify.browser.data.BrowserEngine.GECKOVIEW) {
                webViewPool.destroyTab(latestTab.id)
                val managed = com.bansify.browser.browser.gecko.GeckoSessionRegistry.getOrCreate(
                    context = context,
                    tab = latestTab,
                    settings = latestSettings,
                    autoLoadInitialUrl = false
                )
                if (managed != null && !latestTab.isNewTab) {
                    com.bansify.browser.browser.gecko.GeckoSessionRegistry.loadUrl(
                        latestTab.id,
                        latestTab.url,
                        latestSettings
                    )
                }
            } else {
                if (BuildConfig.HAS_GECKOVIEW) {
                    com.bansify.browser.browser.gecko.GeckoSessionRegistry.destroy(latestTab.id)
                }
                val wv = webViewPool.getOrCreateWebView(latestTab, latestSettings)
                val alreadyLoaded = !wv.url.isNullOrBlank() && wv.url != "about:blank"
                webViewPool.applyEngineChange(
                    viewModel.tabs.value,
                    latestSettings,
                    reloadTabId = if (alreadyLoaded) latestTab.id else null
                )
                if (!alreadyLoaded && !latestTab.isNewTab) {
                    webViewPool.loadUrl(latestTab.id, latestTab.url, latestSettings)
                }
            }
        }
    }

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
                        SitePermission.NOTIFICATIONS -> null
                    }
                    val alreadyGranted = androidPermission == null ||
                        ContextCompat.checkSelfPermission(context, androidPermission) ==
                        PackageManager.PERMISSION_GRANTED
                    if (alreadyGranted || androidPermission == null) {
                        viewModel.answerPendingPermission(true, remember)
                    } else {
                        onRequestOsPermission(androidPermission, remember)
                    }
                }
            }
        )
    }

    safeBrowsingWarning?.let { warning ->
        SafeBrowsingDialog(
            warning = warning,
            onResolve = { proceed -> viewModel.resolveSafeBrowsing(proceed) }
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
    if (customFullscreenView != null || activeNativeVideo != null) {
        val activeWebView = webViewPool.getWebViewIfExists(activeTab.id)
        com.bansify.browser.ui.components.NativeVideoPlayerOverlay(
            title = activeNativeVideo?.title?.ifBlank { activeTab.title } ?: activeTab.title,
            directVideoUrl = activeNativeVideo?.videoUrl,
            customFullscreenView = customFullscreenView,
            activeWebView = activeWebView,
            userAgent = webViewPool.getEffectiveUserAgent(activeTab, settings),
            isIncognito = activeTab.isIncognito,
            onClose = {
                if (customFullscreenView != null) {
                    activeWebView?.evaluateJavascript(
                        "(function(){try{if(document.fullscreenElement)document.exitFullscreen();else if(document.webkitExitFullscreen)document.webkitExitFullscreen();}catch(_){}})();",
                        null
                    )
                }
                viewModel.closeNativeVideoPlayer()
                onCloseCustomFullscreen()
            }
        )
    }

    if (showPageInfo && !activeTab.isNewTab) {
        val currentHostRule = settings.siteEngineRuleForHost(activeTab.url)
        PageInfoBottomSheet(
            tab = activeTab,
            cookiesAllowed = settings.cookiesEnabled,
            globalEngine = settings.browserEngine,
            siteEngineRule = currentHostRule,
            onSelectTabEngineOverride = { overrideEngine ->
                val targetEngine = overrideEngine ?: settings.browserEngine
                if (BuildConfig.HAS_GECKOVIEW) {
                    com.bansify.browser.browser.gecko.EngineCookieSyncBridge.armEngineSwitchGate(targetEngine)
                }
                val updated = viewModel.setEngineOverrideForActiveTab(overrideEngine)
                val effective = updated.effectiveEngine(settings)
                switchTabEngineWithCookieSync(updated, effective)
                viewModel.showSnackbar(
                    if (overrideEngine == null) {
                        "Tab engine reset to default (${effective.shortLabel})"
                    } else {
                        "Pinned tab engine to ${effective.displayName}"
                    }
                )
            },
            onSelectSiteEngineRule = { ruleEngine ->
                val ruleHost = BrowserSettings.normalizeRuleHost(activeTab.url)
                if (ruleHost.isNotBlank()) {
                    val targetEngine = ruleEngine ?: settings.browserEngine
                    if (BuildConfig.HAS_GECKOVIEW) {
                        com.bansify.browser.browser.gecko.EngineCookieSyncBridge.armEngineSwitchGate(targetEngine)
                    }
                    val updatedTab = viewModel.setEngineOverrideForActiveTab(null)
                    viewModel.updateSettings { current ->
                        val nextRules = if (ruleEngine == null) {
                            current.siteEngineRules - ruleHost
                        } else {
                            current.siteEngineRules + (ruleHost to ruleEngine)
                        }
                        current.copy(siteEngineRules = nextRules)
                    }
                    switchTabEngineWithCookieSync(updatedTab, targetEngine)
                    viewModel.showSnackbar(
                        if (ruleEngine == null) {
                            "Removed custom engine rule for $ruleHost"
                        } else {
                            "Always opening $ruleHost with ${ruleEngine.shortLabel}"
                        }
                    )
                }
            },
            onToggleSiteGeckoEtp = { enabled ->
                if (activeTab.effectiveEngine(settings) == com.bansify.browser.data.BrowserEngine.GECKOVIEW) {
                    com.bansify.browser.browser.gecko.GeckoSessionRegistry.updateSettingsForAll(viewModel.tabs.value, settings)
                    com.bansify.browser.browser.gecko.GeckoSessionRegistry.reload(activeTab.id)
                } else {
                    webViewPool.reload(activeTab.id)
                }
                viewModel.showSnackbar(
                    if (enabled) "Gecko ETP enabled for this site" else "Gecko ETP bypassed for this site"
                )
            },
            onOpenEngineSettings = {
                viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.BROWSER_ENGINE))
            },
            onDismiss = { viewModel.setPageInfoVisible(false) },
            onClearSiteData = {
                viewModel.clearSiteDataForActiveSite {
                    if (activeTab.effectiveEngine(settings) == com.bansify.browser.data.BrowserEngine.GECKOVIEW) {
                        com.bansify.browser.browser.gecko.GeckoSessionRegistry.reload(activeTab.id)
                    } else {
                        webViewPool.reload(activeTab.id)
                    }
                }
            },
            onOpenSiteSettings = {
                viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.SITE_SETTINGS))
            },
            onShareUrl = { shareBrowserText(context, activeTab.title, activeTab.url) }
        )
    }

    val showExtensionsSheet = viewModel.showExtensionsToolbarSheet.collectAsState().value
    if (BuildConfig.HAS_GECKOVIEW && showExtensionsSheet) {
        com.bansify.browser.ui.components.ExtensionToolbarBottomSheet(
            activeTab = activeTab,
            effectiveEngine = activeTab.effectiveEngine(settings),
            onDismiss = { viewModel.setExtensionsToolbarSheetVisible(false) },
            onSwitchTabToGecko = {
                com.bansify.browser.browser.gecko.EngineCookieSyncBridge.armEngineSwitchGate(
                    com.bansify.browser.data.BrowserEngine.GECKOVIEW
                )
                val updated = viewModel.setEngineOverrideForActiveTab(com.bansify.browser.data.BrowserEngine.GECKOVIEW)
                switchTabEngineWithCookieSync(updated, com.bansify.browser.data.BrowserEngine.GECKOVIEW)
                viewModel.showSnackbar("Switched tab to GeckoView for Firefox extensions")
            },
            onReloadActiveTab = {
                if (activeTab.effectiveEngine(settings) == com.bansify.browser.data.BrowserEngine.GECKOVIEW) {
                    com.bansify.browser.browser.gecko.GeckoSessionRegistry.reload(activeTab.id)
                } else {
                    webViewPool.reload(activeTab.id)
                }
            },
            onOpenExtensionPopup = { ext ->
                val opened = com.bansify.browser.browser.gecko.ExtensionActionController.openExtensionPopupOrOptions(
                    context = context,
                    extension = ext,
                    activeTabId = activeTab.id
                )
                if (!opened) {
                    viewModel.showSnackbar("This extension does not provide a popup panel or options page")
                }
            },
            onOpenExtensionOptions = { extUrl, extTitle ->
                viewModel.createGeckoTab(
                    url = extUrl,
                    initialTitle = extTitle,
                    showEngineNotice = false,
                    openerTabId = activeTab.id
                )
            },
            onOpenExtensionsManager = {
                viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.EXTENSIONS))
            },
            onBrowseAmoStore = {
                viewModel.createGeckoTab(
                    url = com.bansify.browser.browser.gecko.ExtensionManager.AMO_ANDROID_STORE_URL,
                    showEngineNotice = false,
                    openerTabId = activeTab.id
                )
            },
            onShowSnackbar = { msg -> viewModel.showSnackbar(msg) }
        )
    }

    if (BuildConfig.HAS_GECKOVIEW) {
        val activeExtPopup = com.bansify.browser.browser.gecko.ExtensionActionController
            .activePopup
            .collectAsState()
            .value
        val extIcons = com.bansify.browser.browser.gecko.ExtensionActionController
            .extensionIcons
            .collectAsState()
            .value
        activeExtPopup?.let { popup ->
            com.bansify.browser.ui.components.ExtensionPopupSheet(
                popup = popup,
                iconBitmap = extIcons[popup.extensionId],
                onOpenOptionsPage = { url, title ->
                    viewModel.createGeckoTab(
                        url = url,
                        initialTitle = title,
                        showEngineNotice = false,
                        openerTabId = activeTab.id
                    )
                },
                onDismiss = {
                    com.bansify.browser.browser.gecko.ExtensionActionController.dismissPopup()
                }
            )
        }
    }

    val activeInAppDoc = viewModel.activeInAppDocument.collectAsState().value
    if (activeInAppDoc != null) {
        com.bansify.browser.ui.components.InAppDocumentViewerOverlay(
            document = activeInAppDoc,
            onClose = { viewModel.closeInAppDocument() }
        )
    }

    if (showTranslate && !activeTab.isNewTab) {
        TranslatePageBottomSheet(
            state = translationState,
            javascriptEnabled = settings.javascriptEnabled,
            onDismiss = { viewModel.setTranslateSheetVisible(false) },
            onSelectTargetLanguage = { code ->
                viewModel.selectTranslationTargetLanguage(code)
            },
            onTranslateClick = { code ->
                viewModel.translateActivePageOnDevice(
                    webView = webViewPool.getWebViewIfExists(activeTab.id),
                    targetLangCode = code
                )
            },
            onShowOriginalClick = {
                viewModel.restoreOriginalPage(
                    webView = webViewPool.getWebViewIfExists(activeTab.id)
                )
            }
        )
    }

    if (showQrScanner) {
        QrScannerBottomSheet(
            onDismiss = { viewModel.setQrScannerVisible(false) },
            onResult = { action ->
                when (action) {
                    is QrAction.OpenUrlInNewTab -> {
                        viewModel.createNewTab(
                            url = action.url,
                            isIncognito = activeTab.isIncognito
                        )
                    }
                    is QrAction.SearchQuery -> {
                        viewModel.openUrlInActiveTab(action.query)
                    }
                }
            }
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

    jsDialog?.let { dialog ->
        WebViewJsDialog(
            dialog = dialog,
            onDismiss = { viewModel.showJsDialog(null) }
        )
    }

    pendingPasswordCapture?.let { capture ->
        SavePasswordBottomSheet(
            capture = capture,
            onDismiss = { viewModel.dismissPendingPasswordCapture() },
            onConfirmSave = { username, plainPassword ->
                viewModel.confirmSavePendingPassword(username, plainPassword)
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
    if (showProfileSwitcher) {
        val profiles = viewModel.profiles.collectAsState().value
        val activeProfile = viewModel.activeProfile.collectAsState().value
        val profileAccounts = viewModel.profileAccounts.collectAsState().value
        com.bansify.browser.ui.components.ProfileSwitcherBottomSheet(
            profiles = profiles,
            activeProfile = activeProfile,
            profileAccounts = profileAccounts,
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

    val showUpdateSheet = viewModel.showUpdateSheet.collectAsState().value
    val currentUpdateState = viewModel.updateState.collectAsState().value
    val activeRelease = viewModel.activeUpdateRelease()
    if (showUpdateSheet && activeRelease != null) {
        com.bansify.browser.ui.components.UpdateAvailableSheet(
            updateState = currentUpdateState,
            release = activeRelease,
            currentVersionName = BuildConfig.VERSION_NAME,
            currentVersionCode = BuildConfig.VERSION_CODE,
            onDownloadAndInstall = { viewModel.downloadUpdate() },
            onCancelDownload = { viewModel.cancelUpdateDownload() },
            onInstallReady = { viewModel.installPendingUpdate() },
            onOpenOnGitHub = { url -> viewModel.openUpdateOnGitHub(url) },
            onSkipThisVersion = { rel -> viewModel.skipUpdateVersion(rel) },
            onRemindMeLater = { viewModel.remindUpdateLater() },
            onDismiss = { viewModel.dismissUpdateSheet() }
        )
    }

    if (BuildConfig.HAS_GECKOVIEW) {
        val pendingExtensionInstall = com.bansify.browser.browser.gecko.ExtensionManager
            .pendingInstallPrompt
            .collectAsState()
            .value
        pendingExtensionInstall?.let { prompt ->
            com.bansify.browser.ui.components.ExtensionInstallDialog(prompt = prompt)
        }
    }

    val pendingDownloadConfirm = viewModel.pendingDownloadConfirm.collectAsState().value
    pendingDownloadConfirm?.let { req ->
        com.bansify.browser.ui.components.DownloadConfirmDialog(
            request = req,
            onConfirm = { finalName -> viewModel.confirmPendingDownload(finalName) },
            onCancel = { viewModel.cancelPendingDownload() }
        )
    }

    if (BuildConfig.HAS_GECKOVIEW) {
        com.bansify.browser.ui.components.GeckoOverlayHosts(
            onOpenInNewTab = { url, incog ->
                viewModel.createNewTab(
                    url = url,
                    isIncognito = incog,
                    openerTabId = activeTab.id
                )
            },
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

        com.bansify.browser.ui.components.GeckoPromptDialogHost()
    }

    val pendingWebViewHttpAuth = com.bansify.browser.browser.WebViewHttpAuthBridge
        .activeRequest
        .collectAsState()
        .value
    pendingWebViewHttpAuth?.let { authReq ->
        WebViewHttpAuthDialog(request = authReq)
    }
}

@Composable
private fun WebViewHttpAuthDialog(
    request: com.bansify.browser.browser.WebViewHttpAuthBridge.PendingHttpAuth
) {
    var username by androidx.compose.runtime.remember(request) {
        androidx.compose.runtime.mutableStateOf("")
    }
    var password by androidx.compose.runtime.remember(request) {
        androidx.compose.runtime.mutableStateOf("")
    }
    AlertDialog(
        onDismissRequest = {
            password = ""
            request.cancel()
        },
        title = { Text("Sign in to ${request.host}") },
        text = {
            androidx.compose.foundation.layout.Column(
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)
            ) {
                if (request.realm.isNotBlank()) {
                    Text(
                        text = request.realm,
                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall
                    )
                }
                androidx.compose.material3.OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Username") },
                    singleLine = true,
                    modifier = androidx.compose.ui.Modifier
                        .fillMaxWidth()
                        .testTag("webview_http_auth_username")
                )
                androidx.compose.material3.OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    modifier = androidx.compose.ui.Modifier
                        .fillMaxWidth()
                        .testTag("webview_http_auth_password")
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val user = username
                    val pass = password
                    password = ""
                    request.proceed(user, pass)
                },
                modifier = androidx.compose.ui.Modifier.testTag("webview_http_auth_submit")
            ) {
                Text("Sign in")
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    password = ""
                    request.cancel()
                },
                modifier = androidx.compose.ui.Modifier.testTag("webview_http_auth_cancel")
            ) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
