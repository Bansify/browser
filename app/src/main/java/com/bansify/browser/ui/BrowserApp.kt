package com.bansify.browser.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import android.view.View
import android.view.WindowManager
import android.webkit.MimeTypeMap
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bansify.browser.R
import com.bansify.browser.browser.*
import com.bansify.browser.data.AddressBarPosition
import com.bansify.browser.data.BrowserOverlay
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.DeviceFormFactor
import com.bansify.browser.data.ReadingModeContent
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.components.ToolbarDownloadChipState
import com.bansify.browser.ui.onboarding.OnboardingFlow
import com.bansify.browser.ui.theme.BansifyBrowserTheme
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.resolveDeviceFormFactor
import com.bansify.browser.ui.tv.TvRemoteAndPointerHost
import com.bansify.browser.viewmodel.*
import java.util.Locale

@Composable
fun BrowserApp(viewModel: BrowserViewModel) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isSettingsLoaded by viewModel.isSettingsLoaded.collectAsStateWithLifecycle()
    val signInError by viewModel.signInError.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val autoCheckUpdates by viewModel.autoCheckUpdates.collectAsStateWithLifecycle()
    val showUpdatePopup by viewModel.showUpdatePopup.collectAsStateWithLifecycle()
    val accountState by viewModel.accountState.collectAsStateWithLifecycle()
    val tabs by viewModel.tabs.collectAsStateWithLifecycle()
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    BansifyFeedback.updateState(settings, activeTab.isIncognito)
    val currentConfig = LocalConfiguration.current
    val resolvedFormFactor = resolveDeviceFormFactor(settings.deviceFormFactor, context, currentConfig)

    if (!isSettingsLoaded || !settings.onboardingCompleted) {
        BansifyBrowserTheme(
            themeMode = settings.themeMode,
            themeStyle = settings.themeStyle,
            accentPalette = settings.accentPalette,
            expressivePastelCards = settings.expressivePastelCards,
            compactDensity = settings.compactDensity,
            deviceFormFactor = resolvedFormFactor,
            followDeviceDpi = settings.followDeviceDpi,
            customDpi = settings.customDpi,
            isIncognito = false,
            useDynamicColor = settings.useDynamicColor
        ) {
            if (!isSettingsLoaded) {
                Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
            } else {
                OnboardingFlow(
                    onFinish = { viewModel.completeOnboarding() },
                    onSignIn = { viewModel.startBansifySignIn() },
                    onSetDefaultBrowser = {},
                    settings = settings,
                    onUpdateSettings = { transform -> viewModel.updateSettings(transform) }
                )
            }
        }
        return
    }
    val pageError by viewModel.pageError.collectAsStateWithLifecycle()
    val pendingPermission by viewModel.pendingPermission.collectAsStateWithLifecycle()
    val safeBrowsingWarning by viewModel.safeBrowsingWarning.collectAsStateWithLifecycle()
    val sitePermissionDecisions by viewModel.sitePermissionDecisions.collectAsStateWithLifecycle()
    val downloadProgress by viewModel.downloadProgress.collectAsStateWithLifecycle()
    val downloadChipSavedVisible by viewModel.downloadChipSavedVisible.collectAsStateWithLifecycle()
    val adBlockAllowlist by viewModel.adBlockAllowlist.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val shortcuts by viewModel.shortcuts.collectAsStateWithLifecycle()
    val recentlyClosed by viewModel.recentlyClosedTabs.collectAsStateWithLifecycle()
    val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()
    val overlay by viewModel.overlay.collectAsStateWithLifecycle()
    val findInPage by viewModel.findInPage.collectAsStateWithLifecycle()
    val jsDialog by viewModel.jsDialog.collectAsStateWithLifecycle()
    val showPageInfo by viewModel.showPageInfoSheet.collectAsStateWithLifecycle()
    val showTranslate by viewModel.showTranslateSheet.collectAsStateWithLifecycle()
    val showQrScanner by viewModel.showQrScannerSheet.collectAsStateWithLifecycle()
    val translationState by viewModel.activeTabTranslationState.collectAsStateWithLifecycle()
    val readingMode by viewModel.readingModeContent.collectAsStateWithLifecycle()
    val editingBookmark by viewModel.editingBookmark.collectAsStateWithLifecycle()
    val credentials by viewModel.credentials.collectAsStateWithLifecycle()
    val readingList by viewModel.readingList.collectAsStateWithLifecycle()
    val pendingPasswordCapture by viewModel.pendingPasswordCapture.collectAsStateWithLifecycle()
    val activeTabFillableCredentials by viewModel.activeTabFillableCredentials.collectAsStateWithLifecycle()
    val pendingHomeScreenShortcut by viewModel.pendingHomeScreenShortcut.collectAsStateWithLifecycle()
    val consoleEntries by viewModel.consoleEntries.collectAsStateWithLifecycle()
    val devErrorEntries by viewModel.devErrorEntries.collectAsStateWithLifecycle()

    var overflowMenuExpanded by remember { mutableStateOf(false) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customFullscreenCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var pendingFileChooserCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

    val fileChooserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val callback = pendingFileChooserCallback
        pendingFileChooserCallback = null
        if (callback == null) return@rememberLauncherForActivityResult
        if (result.resultCode != Activity.RESULT_OK || result.data == null) {
            callback.onReceiveValue(null)
            return@rememberLauncherForActivityResult
        }
        val intentData = result.data
        val uris = buildList {
            val clip = intentData?.clipData
            if (clip != null && clip.itemCount > 0) {
                for (i in 0 until clip.itemCount) {
                    clip.getItemAt(i)?.uri?.let { add(it) }
                }
            } else {
                intentData?.data?.let { add(it) }
            }
        }
        callback.onReceiveValue(uris.takeIf { it.isNotEmpty() }?.toTypedArray())
    }

    var pendingOsPermission by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    val osPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val rememberDecision = pendingOsPermission?.second ?: false
        pendingOsPermission = null
        viewModel.answerPendingPermission(granted, rememberDecision)
    }

    val voiceSearchLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                viewModel.openUrlInActiveTab(spoken)
            }
        }
    }

    fun launchVoiceSearch() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(
                RecognizerIntent.EXTRA_PROMPT,
                context.getString(R.string.voice_search_prompt_fmt, settings.searchEngine.displayName)
            )
        }
        try {
            voiceSearchLauncher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            viewModel.showSnackbar(context.getString(R.string.snackbar_voice_search_unavailable))
        }
    }

    fun handleFileChooser(
        filePathCallback: ValueCallback<Array<Uri>>,
        acceptTypes: Array<String>,
        allowMultiple: Boolean
    ) {
        pendingFileChooserCallback?.onReceiveValue(null)
        pendingFileChooserCallback = filePathCallback
        val mimeMap = MimeTypeMap.getSingleton()
        val normalizedMimes = linkedSetOf<String>()
        var hasWildcard = false
        acceptTypes.forEach { rawEntry ->
            rawEntry.split(',').forEach { token ->
                val clean = token.trim().lowercase()
                when {
                    clean.isBlank() -> Unit
                    clean == "*" || clean == "*/*" -> hasWildcard = true
                    clean.startsWith(".") -> {
                        val ext = clean.removePrefix(".")
                        val mapped = mimeMap.getMimeTypeFromExtension(ext)
                        if (!mapped.isNullOrBlank()) {
                            normalizedMimes.add(mapped)
                        } else {
                            hasWildcard = true
                        }
                    }
                    clean.contains('/') -> normalizedMimes.add(clean)
                    else -> {
                        val mapped = mimeMap.getMimeTypeFromExtension(clean)
                        if (!mapped.isNullOrBlank()) normalizedMimes.add(mapped)
                    }
                }
            }
        }
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, allowMultiple)
            when {
                hasWildcard || normalizedMimes.isEmpty() -> type = "*/*"
                normalizedMimes.size == 1 -> type = normalizedMimes.first()
                else -> {
                    type = "*/*"
                    putExtra(Intent.EXTRA_MIME_TYPES, normalizedMimes.toTypedArray())
                }
            }
        }
        try {
            fileChooserLauncher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            pendingFileChooserCallback?.onReceiveValue(null)
            pendingFileChooserCallback = null
            viewModel.showSnackbar("No file picker available")
        }
    }

    val webViewPool = rememberBrowserWebViewPool(
        context = context,
        viewModel = viewModel,
        onShowCustomView = { view, callback ->
            customFullscreenView = view
            customFullscreenCallback = callback
        },
        onHideCustomView = {
            customFullscreenView = null
            customFullscreenCallback?.onCustomViewHidden()
            customFullscreenCallback = null
        },
        onFileChooserRequested = ::handleFileChooser
    )

    val engineRouter = remember(webViewPool) {
        com.bansify.browser.browser.engine.EngineRouter(
            context = context,
            webViewPool = webViewPool,
            tabLookup = { id -> viewModel.tabs.value.firstOrNull { it.id == id } },
            settingsLookup = { viewModel.settings.value }
        )
    }

    DisposableEffect(viewModel) {
        val geckoCallbacks: com.bansify.browser.browser.gecko.GeckoSessionRegistry.SessionCallbacks? =
            if (com.bansify.browser.BuildConfig.HAS_GECKOVIEW) {
                object : com.bansify.browser.browser.gecko.GeckoSessionRegistry.SessionCallbacks {
            override fun onPageStarted(tabId: String, url: String) {
                viewModel.onWebPageStarted(tabId, url)
            }

            override fun onPageFinished(
                tabId: String,
                url: String,
                title: String,
                canGoBack: Boolean,
                canGoForward: Boolean,
                isSecure: Boolean
            ) {
                viewModel.onWebPageFinished(tabId, url, title, canGoBack, canGoForward)
                viewModel.onGeckoSecurityChanged(tabId, isSecure)
            }

            override fun onLocationChanged(
                tabId: String,
                url: String,
                canGoBack: Boolean,
                canGoForward: Boolean
            ) {
                viewModel.onGeckoLocationChanged(tabId, url, canGoBack, canGoForward)
            }

            override fun onTitleChanged(tabId: String, title: String) {
                viewModel.onWebTitleReceived(tabId, title)
            }

            override fun onProgressChanged(tabId: String, progress: Int) {
                viewModel.onWebProgressChanged(tabId, progress)
            }

            override fun onSecurityChanged(tabId: String, isSecure: Boolean) {
                viewModel.onGeckoSecurityChanged(tabId, isSecure)
            }

            override fun onFaviconReceived(tabId: String, icon: android.graphics.Bitmap?) {
                viewModel.onWebFaviconReceived(tabId, icon)
            }

            override fun onOpenNewTabRequest(url: String, isIncognito: Boolean) {
                viewModel.createNewTab(
                    url = url,
                    isIncognito = isIncognito,
                    openerTabId = viewModel.activeTab.value.id
                )
            }

            override fun onPopupTabCreated(
                tabId: String,
                url: String,
                isIncognito: Boolean,
                openerTabId: String
            ) {
                viewModel.adoptPopupTab(
                    tabId = tabId,
                    isIncognito = isIncognito,
                    initialUrl = url,
                    openerTabId = openerTabId,
                    engineOverride = com.bansify.browser.data.BrowserEngine.GECKOVIEW
                )
            }

            override fun onCloseTabRequest(tabId: String) {
                viewModel.closePopupTab(tabId)
            }

            override fun onPageError(tabId: String, url: String, message: String, isSslError: Boolean) {
                viewModel.onPageError(tabId, url, message, isSslError)
            }

            override fun onExternalUrlError(message: String) {
                viewModel.showSnackbar(message)
            }

            override fun onFindResults(activeMatchOrdinal: Int, numberOfMatches: Int) {
                viewModel.updateFindResults(activeMatchOrdinal, numberOfMatches)
            }

            override fun onDownloadStarted(
                fileName: String,
                url: String,
                mimeType: String,
                sizeBytes: Long,
                localPath: String,
                managerId: Long
            ) {
                viewModel.onDownloadRecorded(fileName, url, mimeType, sizeBytes, localPath, managerId)
            }

            override suspend fun onStreamDownloadStarted(
                fileName: String,
                url: String,
                mimeType: String,
                totalBytes: Long
            ): Long {
                return viewModel.onStreamDownloadStarted(fileName, url, mimeType, totalBytes)
            }

            override fun onStreamDownloadProgress(downloadId: Long, progress: Float) {
                viewModel.onStreamDownloadProgress(downloadId, progress)
            }

            override fun onStreamDownloadFinished(
                downloadId: Long,
                fileName: String,
                success: Boolean,
                cancelled: Boolean,
                sizeBytes: Long,
                localPath: String
            ) {
                viewModel.onStreamDownloadFinished(
                    downloadId = downloadId,
                    fileName = fileName,
                    success = success,
                    cancelled = cancelled,
                    sizeBytes = sizeBytes,
                    localPath = localPath
                )
            }

            override fun onRequestDownloadConfirmation(
                request: com.bansify.browser.browser.gecko.PendingGeckoDownload
            ) {
                viewModel.requestDownloadConfirmation(
                    PendingDownloadConfirmRequest(
                        suggestedFileName = request.suggestedFileName,
                        url = request.url,
                        mimeType = request.mimeType,
                        sizeBytes = request.sizeBytes,
                        onConfirm = request.onConfirm,
                        onCancel = request.onCancel
                    )
                )
            }

            override fun onSitePermissionRequest(
                tabId: String,
                origin: String,
                permission: com.bansify.browser.data.SitePermission,
                onResult: (Boolean) -> Unit
            ) {
                viewModel.onSitePermissionRequest(tabId, origin, permission, onResult)
            }

            override fun onShouldHandoffToWebView(tabId: String, url: String): Boolean {
                return viewModel.handoffTabEngineIfRuleMatches(
                    tabId = tabId,
                    url = url,
                    currentEngine = com.bansify.browser.data.BrowserEngine.GECKOVIEW
                )
            }

            override fun onPasswordFieldDetected(
                tabId: String,
                origin: String,
                hasPasswordField: Boolean
            ) {
                if (viewModel.settings.value.saveFormDataEnabled) {
                    viewModel.onPasswordFieldDetected(tabId, origin, hasPasswordField)
                }
            }

            override fun onPasswordCaptureSubmitted(
                tabId: String,
                origin: String,
                username: String,
                plainPassword: String
            ) {
                if (viewModel.settings.value.saveFormDataEnabled) {
                    viewModel.onPasswordCaptureSubmitted(tabId, origin, username, plainPassword)
                }
            }
            }
        } else {
            null
        }
        if (geckoCallbacks != null) {
            com.bansify.browser.browser.gecko.GeckoSessionRegistry.callbacks = geckoCallbacks
        }
        val extensionTabBridge: com.bansify.browser.browser.gecko.ExtensionActionController.TabBridge? =
            if (com.bansify.browser.BuildConfig.HAS_GECKOVIEW) {
                object : com.bansify.browser.browser.gecko.ExtensionActionController.TabBridge {
                    override fun onOpenExtensionTab(
                        url: String,
                        title: String?,
                        selectTab: Boolean,
                        isIncognito: Boolean,
                        openerTabId: String?
                    ): org.mozilla.geckoview.GeckoSession? {
                        val created = com.bansify.browser.browser.gecko.GeckoSessionRegistry.createSessionForExtensionTab(
                            context = context,
                            initialUrl = url,
                            isIncognito = isIncognito,
                            settings = viewModel.settings.value
                        ) ?: return null
                        val (newTabId, newSession) = created
                        viewModel.adoptPopupTab(
                            tabId = newTabId,
                            isIncognito = isIncognito,
                            initialUrl = url,
                            openerTabId = openerTabId,
                            engineOverride = com.bansify.browser.data.BrowserEngine.GECKOVIEW,
                            initialTitle = title,
                            selectTab = selectTab
                        )
                        return newSession
                    }

                    override fun onOpenOptionsPage(url: String, title: String?) {
                        viewModel.createGeckoTab(
                            url = url,
                            isIncognito = false,
                            initialTitle = title,
                            showEngineNotice = false,
                            openerTabId = viewModel.activeTab.value.id
                        )
                    }

                    override fun onSelectTab(tabId: String) {
                        viewModel.selectTab(tabId)
                    }

                    override fun onCloseTab(tabId: String) {
                        viewModel.closePopupTab(tabId)
                    }

                    override fun isActiveTabIncognito(): Boolean = viewModel.activeTab.value.isIncognito

                    override fun activeTabId(): String = viewModel.activeTab.value.id
                }
            } else {
                null
            }
        if (extensionTabBridge != null) {
            com.bansify.browser.browser.gecko.ExtensionActionController.tabBridge = extensionTabBridge
        }
        onDispose {
            if (geckoCallbacks != null &&
                com.bansify.browser.browser.gecko.GeckoSessionRegistry.callbacks === geckoCallbacks
            ) {
                com.bansify.browser.browser.gecko.GeckoSessionRegistry.callbacks = null
            }
            if (extensionTabBridge != null &&
                com.bansify.browser.browser.gecko.ExtensionActionController.tabBridge === extensionTabBridge
            ) {
                com.bansify.browser.browser.gecko.ExtensionActionController.tabBridge = null
                com.bansify.browser.browser.gecko.ExtensionActionController.dismissPopup()
            }
            engineRouter.destroyAll()
            webViewPool.destroyAll()
        }
    }

    var lastAppliedEngine by remember { mutableStateOf(settings.browserEngine) }
    LaunchedEffect(settings) {
        if (com.bansify.browser.BuildConfig.HAS_GECKOVIEW) {
            com.bansify.browser.browser.gecko.GeckoSessionRegistry.updateSettingsForAll(tabs, settings)
            if (lastAppliedEngine != settings.browserEngine) {
                val targetEngine = settings.browserEngine
                lastAppliedEngine = targetEngine
                try {
                    if (targetEngine == com.bansify.browser.data.BrowserEngine.WEBVIEW) {
                        // Switching GeckoView -> WebView: export ALL unpartitioned GeckoView cookies
                        // first (without pushing stale WebView cookies back into Gecko).
                        com.bansify.browser.browser.gecko.EngineCookieSyncBridge.syncGeckoToWebViewAndAwait(
                            timeoutMs = 1_600L
                        )
                    } else {
                        // Switching WebView -> GeckoView: ensure GeckoRuntime + extension port is up,
                        // then await full WebView -> Gecko cookie transfer before destroying WebViews.
                        val nonIncogUrls = tabs
                            .filter { !it.isIncognito && !it.isNewTab }
                            .map { it.url }
                        com.bansify.browser.browser.gecko.GeckoRuntimeProvider.get(context, settings)
                        com.bansify.browser.browser.gecko.EngineCookieSyncBridge.syncWebViewToGeckoAndAwait(
                            extraUrls = nonIncogUrls,
                            timeoutMs = 1_600L
                        )
                    }
                    tabs.forEach { tab ->
                        if (tab.effectiveEngine(settings) == com.bansify.browser.data.BrowserEngine.GECKOVIEW) {
                            webViewPool.destroyTab(tab.id)
                        } else {
                            com.bansify.browser.browser.gecko.GeckoSessionRegistry.destroy(tab.id)
                        }
                    }
                    val existingWebViewHasPage = !webViewPool.getWebViewIfExists(activeTab.id)?.url.isNullOrBlank()
                    webViewPool.applyEngineChange(
                        tabs,
                        settings,
                        reloadTabId = if (existingWebViewHasPage) activeTab.id else null
                    )
                } finally {
                    com.bansify.browser.browser.gecko.EngineCookieSyncBridge.releaseEngineSwitchGate(targetEngine)
                }
                if (activeTab.effectiveEngine(settings) == com.bansify.browser.data.BrowserEngine.GECKOVIEW && !activeTab.isNewTab) {
                    val managed = com.bansify.browser.browser.gecko.GeckoSessionRegistry.getOrCreate(
                        context = context,
                        tab = activeTab,
                        settings = settings,
                        autoLoadInitialUrl = false
                    )
                    if (managed != null && !managed.isLoading.value) {
                        com.bansify.browser.browser.gecko.GeckoSessionRegistry.loadUrl(activeTab.id, activeTab.url, settings)
                    }
                } else if (activeTab.effectiveEngine(settings) == com.bansify.browser.data.BrowserEngine.WEBVIEW && !activeTab.isNewTab) {
                    val wv = webViewPool.getWebViewIfExists(activeTab.id)
                    if (wv == null) {
                        webViewPool.getOrCreateWebView(activeTab, settings)
                    } else if (wv.url.isNullOrBlank() || wv.url == "about:blank") {
                        webViewPool.loadUrl(activeTab.id, activeTab.url, settings)
                    }
                }
            } else {
                webViewPool.updateSettingsForAll(tabs, settings)
            }
        } else {
            webViewPool.updateSettingsForAll(tabs, settings)
        }
    }
    LaunchedEffect(settings.adBlockEnabled, adBlockAllowlist) {
        val allowed = adBlockAllowlist
        webViewPool.adBlockAllowlistHosts = allowed
        webViewPool.adsAllowedFor = { host -> AdBlocker.matchHost(host, allowed) }
        if (com.bansify.browser.BuildConfig.HAS_GECKOVIEW) {
            com.bansify.browser.browser.gecko.EngineCookieSyncBridge.updateAdBlockConfig(
                enabled = settings.adBlockEnabled,
                allowlist = allowed
            )
        }
    }
    LaunchedEffect(tabs, bookmarks, shortcuts, history) {
        if (com.bansify.browser.BuildConfig.HAS_GECKOVIEW) {
            val knownUrls = buildList {
                tabs.filter { !it.isIncognito && !it.isNewTab }.forEach { add(it.url) }
                bookmarks.forEach { add(it.url) }
                shortcuts.forEach { add(it.url) }
                history.take(40).forEach { add(it.url) }
            }
            com.bansify.browser.browser.gecko.EngineCookieSyncBridge.registerKnownUrls(knownUrls)
        }
    }
    LaunchedEffect(activeTab.id) { webViewPool.updateRendererPriorities(activeTab.id) }
    LaunchedEffect(activeTab.id, activeTab.isIncognito, settings.cookiesEnabled, settings.thirdPartyCookiePolicy, settings.geckoTotalCookieProtection) {
        if (com.bansify.browser.BuildConfig.HAS_GECKOVIEW) {
            com.bansify.browser.browser.gecko.GeckoRuntimeProvider.syncCookieBehaviorForActiveTab(
                settings = settings,
                isIncognitoTab = activeTab.isIncognito
            )
        }
    }

    val isIncognitoLocked by viewModel.isIncognitoLocked.collectAsStateWithLifecycle()
    val hasIncognitoTab = tabs.any { it.isIncognito }
    DisposableEffect(hasIncognitoTab) {
        val window = (context as? Activity)?.window
        if (hasIncognitoTab) window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }

    var hadIncognitoTab by remember { mutableStateOf(false) }
    LaunchedEffect(hasIncognitoTab) {
        if (!hasIncognitoTab && isIncognitoLocked) {
            viewModel.unlockIncognitoTabs()
        }
        if (hadIncognitoTab && !hasIncognitoTab) {
            val activeNormalHosts = tabs
                .filter { !it.isIncognito && !it.isNewTab }
                .mapNotNull { runCatching { Uri.parse(it.url).host?.lowercase() }.getOrNull() }
                .toSet()
            webViewPool.clearIncognitoData(activeNormalHosts)
            if (com.bansify.browser.BuildConfig.HAS_GECKOVIEW) {
                com.bansify.browser.browser.gecko.GeckoSessionRegistry.destroyIncognitoSessions()
            }
        }
        hadIncognitoTab = hasIncognitoTab
    }
    LaunchedEffect(Unit) { viewModel.checkForUpdatesOnLaunch() }
    LaunchedEffect(Unit) {
        viewModel.destroyedTabIds.collect { tabId ->
            engineRouter.destroySession(tabId)
        }
    }
    LaunchedEffect(Unit) {
        viewModel.loadUrlCommands.collect { (tabId, url) ->
            val tab = viewModel.tabs.value.firstOrNull { it.id == tabId }
            if (tab != null) {
                val currentSettings = viewModel.settings.value
                if (tab.effectiveEngine(currentSettings) == com.bansify.browser.data.BrowserEngine.GECKOVIEW) {
                    val managed = com.bansify.browser.browser.gecko.GeckoSessionRegistry.getOrCreate(
                        context = context,
                        tab = tab,
                        settings = currentSettings,
                        autoLoadInitialUrl = false
                    )
                    if (managed != null) {
                        webViewPool.destroyTab(tabId)
                        com.bansify.browser.browser.gecko.GeckoSessionRegistry.loadUrl(tabId, url, currentSettings)
                    } else {
                        webViewPool.getOrCreateWebView(tab, currentSettings)
                        webViewPool.loadUrl(tabId, url, currentSettings)
                    }
                } else {
                    if (com.bansify.browser.BuildConfig.HAS_GECKOVIEW) {
                        com.bansify.browser.browser.gecko.GeckoSessionRegistry.destroy(tabId)
                    }
                    webViewPool.getOrCreateWebView(tab, currentSettings)
                    webViewPool.loadUrl(tabId, url, currentSettings)
                }
            }
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { event ->
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = event.message,
                actionLabel = event.actionLabel,
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                event.onAction?.invoke()
            }
        }
    }

    val isBookmarked = remember(bookmarks, activeTab.url) {
        if (activeTab.isNewTab) {
            false
        } else {
            val activeNorm = UrlUtils.normalizeBookmarkUrl(activeTab.url)
            bookmarks.any { UrlUtils.normalizeBookmarkUrl(it.url) == activeNorm }
        }
    }

    val tabCountForCurrentMode = remember(tabs, activeTab.isIncognito) {
        tabs.count { it.isIncognito == activeTab.isIncognito }
    }

    val downloadChipState: ToolbarDownloadChipState = remember(downloadProgress, downloadChipSavedVisible) {
        when {
            downloadProgress.isNotEmpty() -> {
                val avg = downloadProgress.values.average().toFloat().coerceIn(0f, 1f)
                ToolbarDownloadChipState.Active(
                    progress = avg,
                    activeCount = downloadProgress.size
                )
            }
            downloadChipSavedVisible -> ToolbarDownloadChipState.Saved
            else -> ToolbarDownloadChipState.Hidden
        }
    }

    fun pinCurrentPageToHomeScreen() {
        if (activeTab.isNewTab) return
        if (activeTab.effectiveEngine(settings) == com.bansify.browser.data.BrowserEngine.GECKOVIEW) {
            com.bansify.browser.browser.gecko.GeckoPageHelper.inspectWebAppManifest(activeTab) { manifestInfo ->
                viewModel.showAddToHomeScreenSheet(manifestInfo)
            }
        } else {
            webViewPool.inspectWebAppManifest(activeTab) { manifestInfo ->
                viewModel.showAddToHomeScreenSheet(manifestInfo)
            }
        }
    }

    fun addCurrentPageToReadingList() {
        if (activeTab.isNewTab) return
        if (activeTab.effectiveEngine(settings) == com.bansify.browser.data.BrowserEngine.GECKOVIEW) {
            com.bansify.browser.browser.gecko.GeckoPageHelper.extractReadableArticle(activeTab) { extractedTitle, paragraphs ->
                viewModel.addActiveTabToReadingList(extractedTitle, paragraphs)
            }
        } else {
            webViewPool.extractReadableArticle(activeTab.id) { extractedTitle, paragraphs ->
                viewModel.addActiveTabToReadingList(extractedTitle, paragraphs)
            }
        }
    }

    fun navigateBackInCurrentTab() {
        val wentBack = if (activeTab.effectiveEngine(settings) == com.bansify.browser.data.BrowserEngine.GECKOVIEW) {
            com.bansify.browser.browser.gecko.GeckoSessionRegistry.goBack(activeTab.id)
        } else {
            webViewPool.goBack(activeTab.id)
        }
        if (!wentBack) {
            val openerId = activeTab.openerTabId
            val hasLivingOpener = openerId != null && tabs.any { it.id == openerId }
            if (hasLivingOpener || UrlUtils.isExtensionUrl(activeTab.url)) {
                viewModel.closeTab(activeTab.id, allowUndo = false)
            } else {
                viewModel.openUrlInActiveTab(BrowserTab.NEW_TAB_URL)
            }
        }
    }

    fun openReadingModeForCurrentTab() {
        if (activeTab.isNewTab) return
        val showArticle: (String, List<String>) -> Unit = { title, paragraphs ->
            viewModel.showReadingMode(
                ReadingModeContent(
                    title = title.ifBlank { activeTab.title },
                    domain = UrlUtils.extractDisplayHost(activeTab.url),
                    url = activeTab.url,
                    paragraphs = paragraphs
                )
            )
        }
        if (activeTab.effectiveEngine(settings) == com.bansify.browser.data.BrowserEngine.GECKOVIEW) {
            com.bansify.browser.browser.gecko.GeckoPageHelper.extractReadableArticle(activeTab, showArticle)
        } else {
            webViewPool.extractReadableArticle(activeTab.id, showArticle)
        }
    }

    BackHandler(enabled = customFullscreenView != null) {
        customFullscreenCallback?.onCustomViewHidden()
        customFullscreenView = null
        customFullscreenCallback = null
    }

    BackHandler(enabled = customFullscreenView == null && readingMode == null && findInPage.isActive && overlay == BrowserOverlay.None) {
        if (activeTab.effectiveEngine(settings) == com.bansify.browser.data.BrowserEngine.GECKOVIEW) {
            com.bansify.browser.browser.gecko.GeckoSessionRegistry.clearFindMatches(activeTab.id)
        } else {
            webViewPool.clearFindMatches(activeTab.id)
        }
        viewModel.setFindInPageActive(false)
    }

    BackHandler(enabled = customFullscreenView == null && readingMode == null && !findInPage.isActive && overlay == BrowserOverlay.None && !activeTab.isNewTab) {
        navigateBackInCurrentTab()
    }

    BackHandler(
        enabled = settings.clearDataOnExitEnabled &&
            customFullscreenView == null &&
            readingMode == null &&
            !findInPage.isActive &&
            overlay == BrowserOverlay.None &&
            activeTab.isNewTab
    ) {
        val hostActivity = generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }
            .filterIsInstance<android.app.Activity>()
            .firstOrNull()
        com.bansify.browser.browser.ExitDataCleaner.performExitCleanupAndThen(
            context = context.applicationContext,
            onInMemoryClear = { clearHistory, clearTabs ->
                viewModel.onExitDataCleared(clearHistory = clearHistory, clearTabs = clearTabs)
            },
            onComplete = {
                if (hostActivity != null && !hostActivity.isFinishing && !hostActivity.isDestroyed) {
                    runCatching { hostActivity.finishAndRemoveTask() }
                        .onFailure { hostActivity.finish() }
                }
            }
        )
    }

    val isTvMode = resolvedFormFactor == DeviceFormFactor.ANDROID_TV
    webViewPool.isTvModeActive = isTvMode

    val useIncognitoTheme = activeTab.isIncognito &&
        (overlay == BrowserOverlay.None || overlay is BrowserOverlay.Omnibox)

    val canUseBottomChrome = resolvedFormFactor != DeviceFormFactor.DESKTOP && !isTvMode
    val isBottomAddressBar = canUseBottomChrome && if (activeTab.isNewTab) {
        settings.homeToolbarPosition == AddressBarPosition.BOTTOM
    } else {
        settings.addressBarPosition == AddressBarPosition.BOTTOM
    }
    val isTabletLayout = when (resolvedFormFactor) {
        DeviceFormFactor.TABLET, DeviceFormFactor.DESKTOP, DeviceFormFactor.ANDROID_TV -> true
        DeviceFormFactor.PHONE -> false
        DeviceFormFactor.AUTO -> currentConfig.screenWidthDp >= 600
    }

    val adBlockedCount by AdBlocker.blockedCountFlow.collectAsStateWithLifecycle()
    val adBlockedBytesSaved by AdBlocker.bytesSavedFlow.collectAsStateWithLifecycle()

    BindBrowserKeyboardShortcuts(
        viewModel = viewModel,
        webViewPool = webViewPool,
        overflowMenuExpanded = overflowMenuExpanded,
        onOverflowMenuChange = { overflowMenuExpanded = it },
        onNavigateBackInCurrentTab = { navigateBackInCurrentTab() }
    )

    BansifyBrowserTheme(
        themeMode = settings.themeMode,
        themeStyle = settings.themeStyle,
        accentPalette = settings.accentPalette,
        expressivePastelCards = settings.expressivePastelCards,
        compactDensity = settings.compactDensity,
        deviceFormFactor = resolvedFormFactor,
        followDeviceDpi = settings.followDeviceDpi,
        customDpi = settings.customDpi,
        isIncognito = useIncognitoTheme,
        useDynamicColor = settings.useDynamicColor
    ) {
        val isDarkNow = LocalIsDarkBrowserTheme.current
        val tvOverscan = if (isTvMode && settings.tvOverscanMarginDp > 0) settings.tvOverscanMarginDp.dp else 0.dp

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (tvOverscan > 0.dp) {
                        Modifier.background(MaterialTheme.colorScheme.background).padding(tvOverscan)
                    } else Modifier
                )
        ) {
            BrowserAppMainScaffold(
                viewModel = viewModel,
                webViewPool = webViewPool,
                snackbarHostState = snackbarHostState,
                tabs = tabs,
                activeTab = activeTab,
                tabCountForCurrentMode = tabCountForCurrentMode,
                settings = settings,
                accountState = accountState,
                isBookmarked = isBookmarked,
                findInPage = findInPage,
                isBottomAddressBar = isBottomAddressBar,
                isTabletLayout = isTabletLayout,
                overflowMenuExpanded = overflowMenuExpanded,
                onOverflowMenuChange = { overflowMenuExpanded = it },
                downloadChipState = downloadChipState,
                adBlockedCount = adBlockedCount,
                adBlockedBytesSaved = adBlockedBytesSaved,
                activeTabFillableCredentials = activeTabFillableCredentials,
                shortcuts = shortcuts,
                bookmarks = bookmarks,
                history = history,
                downloads = downloads,
                readingList = readingList,
                pageError = pageError,
                onLaunchVoiceSearch = { launchVoiceSearch() },
                onOpenReadingMode = { openReadingModeForCurrentTab() }
            )

            BrowserAppOverflowMenuHost(
                overflowMenuExpanded = overflowMenuExpanded,
                onDismissOverflow = { overflowMenuExpanded = false },
                activeTab = activeTab,
                isBookmarked = isBookmarked,
                isBottomAddressBar = isBottomAddressBar,
                settings = settings,
                adBlockAllowlist = adBlockAllowlist,
                webViewPool = webViewPool,
                viewModel = viewModel,
                onNavigateBackInCurrentTab = { navigateBackInCurrentTab() },
                onOpenReadingModeForCurrentTab = { openReadingModeForCurrentTab() },
                onAddCurrentPageToReadingList = { addCurrentPageToReadingList() },
                onPinCurrentPageToHomeScreen = { pinCurrentPageToHomeScreen() }
            )

            BrowserAppOverlaysHost(
                overlay = overlay,
                viewModel = viewModel,
                webViewPool = webViewPool,
                activeTab = activeTab,
                tabs = tabs,
                bookmarks = bookmarks,
                history = history,
                downloads = downloads,
                shortcuts = shortcuts,
                readingList = readingList,
                recentlyClosed = recentlyClosed,
                recentSearches = recentSearches,
                settings = settings,
                accountState = accountState,
                updateState = updateState,
                autoCheckUpdates = autoCheckUpdates,
                showUpdatePopup = showUpdatePopup,
                downloadProgress = downloadProgress,
                adBlockedCount = adBlockedCount,
                sitePermissionDecisions = sitePermissionDecisions,
                adBlockAllowlist = adBlockAllowlist,
                credentials = credentials,
                consoleEntries = consoleEntries,
                devErrorEntries = devErrorEntries,
                onLaunchVoiceSearch = { launchVoiceSearch() },
                onAddCurrentPageToReadingList = { addCurrentPageToReadingList() },
                onFileChooserRequested = ::handleFileChooser
            )

            BrowserAppDialogsAndSheetsHost(
                viewModel = viewModel,
                webViewPool = webViewPool,
                activeTab = activeTab,
                settings = settings,
                isDarkNow = isDarkNow,
                pendingPermission = pendingPermission,
                onRequestOsPermission = { perm, rememberDecision ->
                    pendingOsPermission = perm to rememberDecision
                    osPermissionLauncher.launch(perm)
                },
                safeBrowsingWarning = safeBrowsingWarning,
                signInError = signInError,
                readingMode = readingMode,
                customFullscreenView = customFullscreenView,
                onCloseCustomFullscreen = {
                    customFullscreenCallback?.onCustomViewHidden()
                    customFullscreenView = null
                    customFullscreenCallback = null
                },
                showPageInfo = showPageInfo,
                showTranslate = showTranslate,
                translationState = translationState,
                showQrScanner = showQrScanner,
                editingBookmark = editingBookmark,
                jsDialog = jsDialog,
                pendingPasswordCapture = pendingPasswordCapture,
                pendingHomeScreenShortcut = pendingHomeScreenShortcut
            )

            TvRemoteAndPointerHost(
                isTvMode = isTvMode,
                settings = settings,
                viewModel = viewModel,
                webViewPool = webViewPool,
                overflowMenuExpanded = overflowMenuExpanded,
                onOverflowMenuChange = { overflowMenuExpanded = it },
                onNavigateBackInCurrentTab = { navigateBackInCurrentTab() }
            )

            val viewingIncognitoContent = (overlay == BrowserOverlay.None && activeTab.isIncognito) ||
                (overlay is BrowserOverlay.Omnibox && activeTab.isIncognito) ||
                (overlay is BrowserOverlay.TabSwitcher && (overlay as BrowserOverlay.TabSwitcher).showIncognito)
            if (isIncognitoLocked && hasIncognitoTab && viewingIncognitoContent) {
                com.bansify.browser.ui.components.IncognitoLockOverlay(
                    incognitoTabCount = tabs.count { it.isIncognito },
                    onUnlocked = { viewModel.unlockIncognitoTabs() },
                    onSwitchToNormalTabs = { viewModel.switchToNormalTabFromIncognitoLock() }
                )
            }
        }
    }
}
