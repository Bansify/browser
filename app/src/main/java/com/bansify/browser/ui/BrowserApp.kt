package com.bansify.browser.ui

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.speech.RecognizerIntent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bansify.browser.MainActivity
import com.bansify.browser.R
import com.bansify.browser.browser.AdBlocker
import com.bansify.browser.browser.DeveloperModeTools
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.browser.WebViewPool
import com.bansify.browser.data.AddressBarPosition
import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.data.BrowserOverlay
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.JsDialogState
import com.bansify.browser.data.ReadingModeContent
import com.bansify.browser.data.SettingsSubScreen
import com.bansify.browser.data.SitePermission
import com.bansify.browser.ui.components.AddToHomeScreenDialog
import com.bansify.browser.ui.components.BookmarkEditDialog
import com.bansify.browser.ui.components.ChromeMenuPanel
import com.bansify.browser.ui.components.ChromeOverflowMenu
import com.bansify.browser.ui.components.ChromeToolbar
import com.bansify.browser.ui.components.PageInfoBottomSheet
import com.bansify.browser.ui.components.PasswordFillSuggestionBar
import com.bansify.browser.ui.components.QrAction
import com.bansify.browser.ui.components.QrScannerBottomSheet
import com.bansify.browser.ui.components.ReadingModeOverlay
import com.bansify.browser.ui.components.SafeBrowsingDialog
import com.bansify.browser.ui.components.SavePasswordBottomSheet
import com.bansify.browser.ui.components.SitePermissionDialog
import com.bansify.browser.ui.components.TabletTabStrip
import com.bansify.browser.ui.components.ToolbarDownloadChipState
import com.bansify.browser.ui.components.TranslatePageBottomSheet
import com.bansify.browser.ui.components.WebViewJsDialog
import com.bansify.browser.ui.screens.BookmarksScreen
import com.bansify.browser.ui.screens.ChromeHomeScreen
import com.bansify.browser.ui.screens.DeleteBrowsingDataScreen
import com.bansify.browser.ui.screens.DownloadsScreen
import com.bansify.browser.ui.screens.HistoryScreen
import com.bansify.browser.ui.screens.OmniboxOverlay
import com.bansify.browser.ui.screens.ReadingListScreen
import com.bansify.browser.ui.screens.RecentTabsScreen
import com.bansify.browser.ui.screens.SettingsScreen
import com.bansify.browser.ui.screens.TabSwitcherScreen
import com.bansify.browser.data.DeviceFormFactor
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.theme.BansifyBrowserTheme
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.resolveDeviceFormFactor
import com.bansify.browser.viewmodel.BrowserViewModel
import com.bansify.browser.viewmodel.PageError
import java.util.Locale

@Composable
fun BrowserApp(viewModel: BrowserViewModel) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val signInError by viewModel.signInError.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val autoCheckUpdates by viewModel.autoCheckUpdates.collectAsStateWithLifecycle()
    val showUpdatePopup by viewModel.showUpdatePopup.collectAsStateWithLifecycle()
    val accountState by viewModel.accountState.collectAsStateWithLifecycle()
    val tabs by viewModel.tabs.collectAsStateWithLifecycle()
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    BansifyFeedback.updateState(settings, activeTab.isIncognito)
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
    var dismissedFillTabId by remember { mutableStateOf<String?>(null) }

    var overflowMenuExpanded by remember { mutableStateOf(false) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customFullscreenCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var pendingFileChooserCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

    val fileChooserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        pendingFileChooserCallback?.onReceiveValue(uris.toTypedArray())
        pendingFileChooserCallback = null
    }

    // A WebView grant only works if the app itself holds the OS permission, so ask the user
    // for the Android permission first, then answer the page.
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

    val webViewPool = remember {
        WebViewPool(
            context = context,
            callbacks = object : WebViewPool.Callbacks {
                override fun onPageStarted(tabId: String, url: String) {
                    viewModel.onWebPageStarted(tabId, url)
                }

                override fun onPageFinished(
                    tabId: String,
                    url: String,
                    title: String,
                    canGoBack: Boolean,
                    canGoForward: Boolean
                ) {
                    viewModel.onWebPageFinished(tabId, url, title, canGoBack, canGoForward)
                }

                override fun onProgressChanged(tabId: String, progress: Int) {
                    viewModel.onWebProgressChanged(tabId, progress)
                }

                override fun onTitleReceived(tabId: String, title: String) {
                    viewModel.onWebTitleReceived(tabId, title)
                }

                override fun onFaviconReceived(tabId: String, icon: Bitmap?) {
                    viewModel.onWebFaviconReceived(tabId, icon)
                }

                override fun onThumbnailCaptured(tabId: String, bitmap: Bitmap) {
                    viewModel.onThumbnailCaptured(tabId, bitmap)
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

                override fun onJsDialog(dialog: JsDialogState) {
                    viewModel.showJsDialog(dialog)
                }

                override fun onShowCustomView(view: View, callback: WebChromeClient.CustomViewCallback) {
                    customFullscreenView = view
                    customFullscreenCallback = callback
                }

                override fun onHideCustomView() {
                    customFullscreenView = null
                    customFullscreenCallback?.onCustomViewHidden()
                    customFullscreenCallback = null
                }

                override fun onFileChooserRequested(
                    filePathCallback: ValueCallback<Array<Uri>>,
                    acceptTypes: Array<String>
                ) {
                    pendingFileChooserCallback?.onReceiveValue(null)
                    pendingFileChooserCallback = filePathCallback
                    val mime = acceptTypes.firstOrNull { it.isNotBlank() } ?: "*/*"
                    fileChooserLauncher.launch(mime)
                }

                override fun onFindResults(activeMatchOrdinal: Int, numberOfMatches: Int) {
                    viewModel.updateFindResults(activeMatchOrdinal, numberOfMatches)
                }

                override fun onOpenNewTabRequest(url: String, isIncognito: Boolean) {
                    viewModel.createNewTab(url = url, isIncognito = isIncognito)
                }

                override fun onPopupTabCreated(tabId: String, isIncognito: Boolean) {
                    viewModel.adoptPopupTab(tabId, isIncognito)
                }

                override fun onPageError(
                    tabId: String,
                    url: String,
                    message: String,
                    isSslError: Boolean
                ) {
                    viewModel.onPageError(tabId, url, message, isSslError)
                }

                override fun onRendererGone(tabId: String, didCrash: Boolean) {
                    viewModel.onRendererGone(tabId, didCrash)
                }

                override fun onSitePermissionRequest(
                    tabId: String,
                    origin: String,
                    permission: SitePermission,
                    onResult: (Boolean) -> Unit
                ) {
                    viewModel.onSitePermissionRequest(tabId, origin, permission, onResult)
                }

                override fun onSafeBrowsingHit(
                    tabId: String,
                    url: String,
                    threatType: Int,
                    response: android.webkit.SafeBrowsingResponse
                ) {
                    viewModel.onSafeBrowsingHit(tabId, url, threatType, response)
                }

                override fun onExternalUrlError(message: String) {
                    viewModel.showSnackbar(message)
                }

                override fun onPasswordCaptureSubmitted(
                    tabId: String,
                    origin: String,
                    username: String,
                    password: String
                ) {
                    viewModel.onPasswordCaptureSubmitted(tabId, origin, username, password)
                }

                override fun onPasswordFieldDetected(
                    tabId: String,
                    origin: String,
                    hasPasswordField: Boolean
                ) {
                    viewModel.onPasswordFieldDetected(tabId, origin, hasPasswordField)
                }

                override fun onConsoleMessage(
                    tabId: String,
                    level: DeveloperModeTools.ConsoleLevel,
                    message: String,
                    sourceId: String,
                    lineNumber: Int
                ) {
                    viewModel.onConsoleMessage(tabId, level, message, sourceId, lineNumber)
                }

                override fun onDevErrorLogged(
                    tabId: String,
                    type: DeveloperModeTools.DevErrorType,
                    url: String,
                    code: String,
                    description: String,
                    isMainFrame: Boolean
                ) {
                    viewModel.onDevErrorLogged(tabId, type, url, code, description, isMainFrame)
                }
            }
        )
    }

    DisposableEffect(Unit) {
        onDispose { webViewPool.destroyAll() }
    }

    LaunchedEffect(settings) {
        webViewPool.updateSettingsForAll(tabs, settings)
    }

    LaunchedEffect(adBlockAllowlist) {
        val allowed = adBlockAllowlist
        webViewPool.adsAllowedFor = { host -> allowed.contains(host) }
    }

    // Background tabs are demoted so the visible one keeps its renderer.
    LaunchedEffect(activeTab.id) {
        webViewPool.updateRendererPriorities(activeTab.id)
    }

    // Incognito tabs must not show up in the recents thumbnail or a screenshot.
    val hasIncognitoTab = tabs.any { it.isIncognito }
    DisposableEffect(hasIncognitoTab) {
        val window = (context as? Activity)?.window
        if (hasIncognitoTab) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }

    // WebView keeps one cookie jar for the whole process, so the incognito session is wiped
    // when its last tab closes.
    var hadIncognitoTab by remember { mutableStateOf(false) }
    LaunchedEffect(hasIncognitoTab) {
        if (hadIncognitoTab && !hasIncognitoTab) {
            webViewPool.clearIncognitoData()
        }
        hadIncognitoTab = hasIncognitoTab
    }

    LaunchedEffect(Unit) {
        viewModel.checkForUpdatesOnLaunch()
    }

    LaunchedEffect(Unit) {
        viewModel.destroyedTabIds.collect { tabId ->
            webViewPool.destroyTab(tabId)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.loadUrlCommands.collect { (tabId, url) ->
            val tab = viewModel.tabs.value.firstOrNull { it.id == tabId }
            if (tab != null) {
                webViewPool.getOrCreateWebView(tab, viewModel.settings.value)
                webViewPool.loadUrl(tabId, url, viewModel.settings.value)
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
        !activeTab.isNewTab && bookmarks.any { it.url == activeTab.url }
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

    fun shareText(title: String, text: String) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(sendIntent, context.getString(R.string.share_via)))
    }

    fun copyToClipboard(text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("URL", text))
        viewModel.showSnackbar(context.getString(R.string.snackbar_link_copied))
    }

    fun pinCurrentPageToHomeScreen() {
        if (activeTab.isNewTab) return
        webViewPool.inspectWebAppManifest(activeTab) { manifestInfo ->
            viewModel.showAddToHomeScreenSheet(manifestInfo)
        }
    }

    fun createLauncherShortcut(label: String, startUrl: String) {
        if (ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
            val shortcutIntent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                data = Uri.parse(startUrl)
            }
            val icon = activeTab.favicon?.let { IconCompat.createWithBitmap(it) }
                ?: IconCompat.createWithResource(context, R.mipmap.ic_launcher)
            val shortcutInfo = ShortcutInfoCompat.Builder(context, "bansify_${startUrl.hashCode()}")
                .setShortLabel(label.take(24))
                .setLongLabel(label.take(30))
                .setIcon(icon)
                .setIntent(shortcutIntent)
                .build()
            ShortcutManagerCompat.requestPinShortcut(context, shortcutInfo, null)
            viewModel.showSnackbar(context.getString(R.string.snackbar_shortcut_requested))
        } else {
            viewModel.showSnackbar(context.getString(R.string.snackbar_shortcuts_unsupported))
        }
    }

    fun addCurrentPageToReadingList() {
        if (activeTab.isNewTab) return
        webViewPool.extractReadableArticle(activeTab.id) { extractedTitle, paragraphs ->
            viewModel.addActiveTabToReadingList(extractedTitle, paragraphs)
        }
    }

    fun navigateBackInCurrentTab() {
        if (!webViewPool.goBack(activeTab.id)) {
            viewModel.openUrlInActiveTab(BrowserTab.NEW_TAB_URL)
        }
    }

    fun openReadingModeForCurrentTab() {
        if (activeTab.isNewTab) return
        webViewPool.extractReadableArticle(activeTab.id) { title, paragraphs ->
            viewModel.showReadingMode(
                ReadingModeContent(
                    title = title.ifBlank { activeTab.title },
                    domain = UrlUtils.extractDisplayHost(activeTab.url),
                    url = activeTab.url,
                    paragraphs = paragraphs
                )
            )
        }
    }

    BackHandler(enabled = customFullscreenView != null) {
        customFullscreenCallback?.onCustomViewHidden()
        customFullscreenView = null
        customFullscreenCallback = null
    }

    BackHandler(enabled = customFullscreenView == null && readingMode == null && findInPage.isActive && overlay == BrowserOverlay.None) {
        webViewPool.clearFindMatches(activeTab.id)
        viewModel.setFindInPageActive(false)
    }

    BackHandler(enabled = customFullscreenView == null && readingMode == null && !findInPage.isActive && overlay == BrowserOverlay.None && !activeTab.isNewTab) {
        navigateBackInCurrentTab()
    }

    val useIncognitoTheme = activeTab.isIncognito &&
        (overlay == BrowserOverlay.None || overlay is BrowserOverlay.Omnibox)

    val currentConfig = LocalConfiguration.current
    val resolvedFormFactor = resolveDeviceFormFactor(settings.deviceFormFactor, context, currentConfig)
    val isBottomAddressBar = settings.addressBarPosition == AddressBarPosition.BOTTOM &&
        !activeTab.isNewTab &&
        resolvedFormFactor != DeviceFormFactor.DESKTOP
    val isTabletLayout = when (resolvedFormFactor) {
        DeviceFormFactor.TABLET, DeviceFormFactor.DESKTOP -> true
        DeviceFormFactor.PHONE, DeviceFormFactor.ANDROID_TV -> false
        DeviceFormFactor.AUTO -> currentConfig.screenWidthDp >= 600
    }

    val adBlockedCount by AdBlocker.blockedCountFlow.collectAsStateWithLifecycle()
    val adBlockedBytesSaved by AdBlocker.bytesSavedFlow.collectAsStateWithLifecycle()

    BansifyBrowserTheme(
        themeMode = settings.themeMode,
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

        val toolbarComposable: @Composable (Boolean) -> Unit = { inScrollableHome ->
            ChromeToolbar(
                activeTab = activeTab,
                tabCount = tabCountForCurrentMode,
                settings = settings,
                accountState = accountState,
                isBookmarked = isBookmarked,
                findInPage = findInPage,
                isBottomPlacement = isBottomAddressBar,
                isTabletTabStripVisible = isTabletLayout,
                overflowMenuExpanded = overflowMenuExpanded,
                onOverflowMenuChange = { overflowMenuExpanded = it },
                onHomeClick = { viewModel.navigateHome() },
                onAccountClick = {
                    viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.BANSIFY_ACCOUNT))
                },
                onOmniboxClick = { viewModel.openOverlay(BrowserOverlay.Omnibox()) },
                onVoiceSearchClick = { launchVoiceSearch() },
                onQrScannerClick = { viewModel.setQrScannerVisible(true) },
                downloadChipState = downloadChipState,
                onDownloadChipClick = { viewModel.openOverlay(BrowserOverlay.Downloads) },
                onPageInfoClick = { viewModel.setPageInfoVisible(true) },
                onTabSwitcherClick = {
                    if (!activeTab.isNewTab) {
                        webViewPool.captureThumbnail(activeTab.id)
                    }
                    viewModel.openOverlay(BrowserOverlay.TabSwitcher(showIncognito = activeTab.isIncognito))
                },
                onNewTabClick = { viewModel.createNewTab(isIncognito = false) },
                onNewIncognitoTabClick = { viewModel.createNewTab(isIncognito = true) },
                onCloseActiveTabClick = { viewModel.closeTab(activeTab.id) },
                onShareClick = {
                    if (!activeTab.isNewTab) shareText(activeTab.title, activeTab.url)
                },
                onToggleBookmarkClick = { viewModel.toggleBookmarkForActiveTab() },
                onFindQueryChange = { query ->
                    viewModel.updateFindQuery(query)
                    webViewPool.findInPage(activeTab.id, query)
                },
                onFindNext = { forward -> webViewPool.findNext(activeTab.id, forward) },
                onCloseFindInPage = {
                    webViewPool.clearFindMatches(activeTab.id)
                    viewModel.setFindInPageActive(false)
                },
                adBlockedCount = adBlockedCount,
                onShieldClick = {
                    viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.BLOCKING_PERMISSIONS))
                },
                inScrollableHome = inScrollableHome,
                overflowMenuContent = {}
            )
        }

        val tabletStripComposable: @Composable () -> Unit = {
            TabletTabStrip(
                tabs = tabs,
                activeTab = activeTab,
                onSelectTab = { tabId -> viewModel.selectTab(tabId) },
                onCloseTab = { tabId -> viewModel.closeTab(tabId) },
                onNewTabClick = { viewModel.createNewTab(isIncognito = activeTab.isIncognito) },
                onReorderTab = { fromTabId, toTabId -> viewModel.reorderTab(fromTabId, toTabId) },
                onOpenTabGroupsGrid = {
                    if (!activeTab.isNewTab) {
                        webViewPool.captureThumbnail(activeTab.id)
                    }
                    viewModel.openOverlay(BrowserOverlay.TabSwitcher(showIncognito = activeTab.isIncognito))
                }
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (resolvedFormFactor == DeviceFormFactor.ANDROID_TV) {
                        Modifier
                            .background(MaterialTheme.colorScheme.background)
                            .padding(horizontal = 24.dp, vertical = 14.dp)
                    } else {
                        Modifier
                    }
                )
        ) {
            Scaffold(
                contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = {
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier.navigationBarsPadding()
                    ) { data ->
                        // Default Snackbar colours come from inverseSurface, which rendered a
                        // white card on the dark browser chrome and was unreadable. Pin the
                        // colours to the browser's own dark/light decision.
                        Snackbar(
                            snackbarData = data,
                            containerColor = if (LocalIsDarkBrowserTheme.current) {
                                Color(0xFF2A2D31)
                            } else {
                                Color(0xFF1F2226)
                            },
                            contentColor = Color.White,
                            actionColor = Color(0xFF8AB4F8)
                        )
                    }
                },
                topBar = {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (isTabletLayout) {
                            tabletStripComposable()
                        }
                        if (!isBottomAddressBar && !activeTab.isNewTab) {
                            toolbarComposable(false)
                        }
                    }
                },
                bottomBar = {
                    if (isBottomAddressBar) toolbarComposable(false)
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .then(
                            if (isBottomAddressBar) {
                                if (!isTabletLayout) Modifier.statusBarsPadding() else Modifier
                            } else {
                                Modifier.navigationBarsPadding()
                            }
                        )
                        .imePadding()
                ) {
                    if (!activeTab.isNewTab &&
                        !activeTab.isIncognito &&
                        activeTabFillableCredentials.isNotEmpty() &&
                        dismissedFillTabId != activeTab.id
                    ) {
                        PasswordFillSuggestionBar(
                            credentials = activeTabFillableCredentials,
                            onSelectCredential = { username, plainPassword ->
                                webViewPool.fillCredentialInTab(activeTab.id, username, plainPassword)
                                dismissedFillTabId = activeTab.id
                            },
                            onDismiss = {
                                dismissedFillTabId = activeTab.id
                            }
                        )
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        if (activeTab.isNewTab) {
                            ChromeHomeScreen(
                                isIncognito = activeTab.isIncognito,
                                settings = settings,
                                shortcuts = shortcuts,
                                recentBookmarks = bookmarks,
                                recentHistory = history,
                                recentDownloads = downloads,
                                readingList = readingList,
                                adBlockedCount = adBlockedCount,
                                adBlockedBytesSaved = adBlockedBytesSaved,
                                topHeaderBar = if (!isBottomAddressBar) {
                                    { toolbarComposable(true) }
                                } else {
                                    null
                                },
                                onSearchClick = { viewModel.openOverlay(BrowserOverlay.Omnibox()) },
                                onVoiceSearchClick = { launchVoiceSearch() },
                                onQrScannerClick = { viewModel.setQrScannerVisible(true) },
                                onShieldClick = {
                                    viewModel.openOverlay(
                                        BrowserOverlay.Settings(SettingsSubScreen.BLOCKING_PERMISSIONS)
                                    )
                                },
                                onNewTabClick = { viewModel.createNewTab(isIncognito = false) },
                                onNewIncognitoTabClick = { viewModel.createNewTab(isIncognito = true) },
                                onOpenUrl = { url -> viewModel.openUrlInActiveTab(url) },
                                onAddShortcut = { title, url -> viewModel.addShortcut(title, url) },
                                onUpdateShortcut = { shortcut -> viewModel.updateShortcut(shortcut) },
                                onDeleteShortcut = { id -> viewModel.deleteShortcut(id) },
                                onToggleIncognitoBlockThirdParty = { block ->
                                    viewModel.toggleIncognitoBlockThirdPartyCookies(block)
                                },
                                onOpenBookmarks = { viewModel.openOverlay(BrowserOverlay.Bookmarks) },
                                onOpenHistory = { viewModel.openOverlay(BrowserOverlay.History) },
                                onOpenDownloads = { viewModel.openOverlay(BrowserOverlay.Downloads) },
                                onOpenReadingList = { viewModel.openOverlay(BrowserOverlay.ReadingList) },
                                onOpenReadingListItem = { item -> viewModel.openReadingListItemOffline(item) }
                            )
                        } else {
                            AndroidView(
                                factory = { ctx ->
                                    FrameLayout(ctx).apply {
                                        layoutParams = ViewGroup.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT
                                        )
                                    }
                                },
                                update = { container ->
                                    val targetWebView = webViewPool.getOrCreateWebView(activeTab, settings)
                                    if (container.childCount != 1 || container.getChildAt(0) !== targetWebView) {
                                        container.removeAllViews()
                                        (targetWebView.parent as? ViewGroup)?.removeView(targetWebView)
                                        container.addView(
                                            targetWebView,
                                            FrameLayout.LayoutParams(
                                                ViewGroup.LayoutParams.MATCH_PARENT,
                                                ViewGroup.LayoutParams.MATCH_PARENT
                                            )
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        val currentError = pageError
                        if (currentError != null && currentError.tabId == activeTab.id) {
                            PageErrorOverlay(
                                error = currentError,
                                onRetry = {
                                    viewModel.dismissPageError()
                                    webViewPool.reload(currentError.tabId)
                                },
                                onClose = {
                                    viewModel.dismissPageError()
                                    viewModel.closeTab(currentError.tabId)
                                }
                            )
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
                            if (alreadyGranted) {
                                viewModel.answerPendingPermission(true, remember)
                            } else {
                                pendingOsPermission = androidPermission!! to remember
                                osPermissionLauncher.launch(androidPermission)
                            }
                        }
                    }
                )
            }

            safeBrowsingWarning?.let { warning ->
                signInError?.let { detail ->
                    AlertDialog(
                        onDismissRequest = { viewModel.dismissSignInError() },
                        title = { Text("Bansify sign-in failed") },
                        text = {
                            Text(
                                detail + "\n\nApp " + com.bansify.browser.BuildConfig.VERSION_NAME
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = { viewModel.dismissSignInError() }) {
                                Text("Close")
                            }
                        }
                    )
                }

                SafeBrowsingDialog(
                    warning = warning,
                    onResolve = { proceed -> viewModel.resolveSafeBrowsing(proceed) }
                )
            }

                signInError?.let { detail ->
                    AlertDialog(
                        onDismissRequest = { viewModel.dismissSignInError() },
                        title = { Text("Bansify sign-in failed") },
                        text = {
                            Text(
                                detail + "\n\nApp " + com.bansify.browser.BuildConfig.VERSION_NAME
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = { viewModel.dismissSignInError() }) {
                                Text("Close")
                            }
                        }
                    )
                }


            // Root-aligned Chrome 3-Dot Floating Overflow Menu
            ChromeOverflowMenu(
                expanded = overflowMenuExpanded,
                activeTab = activeTab,
                isBookmarked = isBookmarked,
                isBottomPlacement = isBottomAddressBar,
                onDismiss = { overflowMenuExpanded = false },
                onBack = { navigateBackInCurrentTab() },
                onForward = { webViewPool.goForward(activeTab.id) },
                onToggleBookmark = { viewModel.toggleBookmarkForActiveTab() },
                onDownloadPage = {
                    webViewPool.saveCurrentPageArchive(
                        tabId = activeTab.id,
                        title = activeTab.title,
                        url = activeTab.url
                    )
                },
                onReloadOrStop = {
                    if (activeTab.isLoading) {
                        webViewPool.stopLoading(activeTab.id)
                    } else {
                        webViewPool.reload(activeTab.id)
                    }
                },
                onNewTab = { viewModel.createNewTab(isIncognito = false) },
                onNewIncognitoTab = { viewModel.createNewTab(isIncognito = true) },
                onAddTabToNewGroup = { viewModel.addActiveTabToNewGroup() },
                onHistory = { viewModel.openOverlay(BrowserOverlay.History) },
                onDeleteBrowsingData = { viewModel.openOverlay(BrowserOverlay.DeleteBrowsingData) },
                onSiteControls = { viewModel.setPageInfoVisible(true) },
                onDownloads = { viewModel.openOverlay(BrowserOverlay.Downloads) },
                onBookmarks = { viewModel.openOverlay(BrowserOverlay.Bookmarks) },
                onReadingList = { viewModel.openOverlay(BrowserOverlay.ReadingList) },
                onRecentTabs = { viewModel.openOverlay(BrowserOverlay.RecentTabs) },
                onShare = {
                    if (!activeTab.isNewTab) shareText(activeTab.title, activeTab.url)
                },
                onFindInPage = { viewModel.setFindInPageActive(true) },
                onPrint = {
                    val wv = webViewPool.getWebViewIfExists(activeTab.id)
                    val printManager = context.getSystemService(Context.PRINT_SERVICE) as? android.print.PrintManager
                    if (wv != null && printManager != null) {
                        val jobName = activeTab.title.ifBlank { context.getString(R.string.app_name) }
                        runCatching {
                            printManager.print(
                                jobName,
                                wv.createPrintDocumentAdapter(jobName),
                                android.print.PrintAttributes.Builder().build()
                            )
                        }.onFailure { viewModel.showSnackbar(context.getString(R.string.snackbar_printing_unavailable)) }
                    } else {
                        viewModel.showSnackbar(context.getString(R.string.snackbar_nothing_to_print))
                    }
                },
                onScanQrCode = { viewModel.setQrScannerVisible(true) },
                onAllowAdsOnThisSite = { viewModel.allowAdsForActiveTab() },
                showAllowAds = settings.adBlockEnabled && !activeTab.isNewTab &&
                    !adBlockAllowlist.contains(
                        runCatching { Uri.parse(activeTab.url).host }.getOrNull().orEmpty()
                    ),
                onTranslate = {
                    viewModel.prepareTranslateSheet(webViewPool.getWebViewIfExists(activeTab.id))
                },
                onReadingMode = { openReadingModeForCurrentTab() },
                onAddToReadingList = { addCurrentPageToReadingList() },
                onAddToHomeScreen = { pinCurrentPageToHomeScreen() },
                onToggleDesktopSite = {
                    val enabled = viewModel.toggleDesktopSiteForActiveTab()
                    webViewPool.setDesktopSite(activeTab, enabled)
                    viewModel.showSnackbar(
                        context.getString(
                            if (enabled) R.string.snackbar_desktop_site_enabled else R.string.snackbar_mobile_site_enabled
                        )
                    )
                },
                onSettings = {
                    viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.MAIN))
                },
                onHelpAndFeedback = {
                    viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.ABOUT))
                }
            )

            // Fullscreen Chrome Overlays
            when (val currentOverlay = overlay) {
                BrowserOverlay.None -> Unit

                is BrowserOverlay.Omnibox -> {
                    OmniboxOverlay(
                        activeTab = activeTab,
                        openTabs = tabs,
                        bookmarks = bookmarks,
                        history = history,
                        shortcuts = shortcuts,
                        recentSearches = recentSearches,
                        settings = settings,
                        onDismiss = { viewModel.closeOverlay() },
                        onSubmitUrl = { input -> viewModel.openUrlInActiveTab(input) },
                        onVoiceSearchClick = { launchVoiceSearch() },
                        onQrScannerClick = {
                            viewModel.closeOverlay()
                            viewModel.setQrScannerVisible(true)
                        },
                        onNewTabClick = { viewModel.createNewTab(isIncognito = false) },
                        onSwitchToTab = { tabId -> viewModel.selectTab(tabId) },
                        onShareCurrentUrl = {
                            if (!activeTab.isNewTab) shareText(activeTab.title, activeTab.url)
                        },
                        onCopyCurrentUrl = {
                            if (!activeTab.isNewTab) copyToClipboard(activeTab.url)
                        }
                    )
                }

                is BrowserOverlay.TabSwitcher -> {
                    TabSwitcherScreen(
                        tabs = tabs,
                        activeTabId = activeTab.id,
                        initialShowIncognito = currentOverlay.showIncognito,
                        onDismiss = { viewModel.closeOverlay() },
                        onSelectTab = { tabId -> viewModel.selectTab(tabId) },
                        onCloseTab = { tabId -> viewModel.closeTab(tabId) },
                        onCreateNewTab = { incognito -> viewModel.createNewTab(isIncognito = incognito) },
                        onCloseAllTabs = { incognitoOnly -> viewModel.closeAllTabs(incognitoOnly) },
                        onOpenSettings = {
                            viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.MAIN))
                        },
                        onAssignTabToGroup = { tabId, groupName, groupColor ->
                            viewModel.assignTabToGroup(tabId, groupName, groupColor)
                        },
                        onCreateGroupWithTabs = { tabIds, groupName, groupColor ->
                            viewModel.createTabGroupWithTabs(tabIds, groupName, groupColor)
                        },
                        onRenameGroup = { oldName, newName, isIncognito ->
                            viewModel.renameTabGroup(oldName, newName, isIncognito)
                        },
                        onRecolorGroup = { groupName, newColor, isIncognito ->
                            viewModel.recolorTabGroup(groupName, newColor, isIncognito)
                        },
                        onRemoveTabFromGroup = { tabId ->
                            viewModel.removeTabFromGroup(tabId)
                        },
                        onUngroupAll = { groupName, isIncognito ->
                            viewModel.ungroupAllInGroup(groupName, isIncognito)
                        },
                        onCloseGroup = { groupName, isIncognito ->
                            viewModel.closeTabGroup(groupName, isIncognito)
                        }
                    )
                }

                BrowserOverlay.Bookmarks -> {
                    BookmarksScreen(
                        bookmarks = bookmarks,
                        accountState = accountState,
                        onClose = { viewModel.closeOverlay() },
                        onOpenUrl = { url -> viewModel.openUrlInActiveTab(url) },
                        onOpenInNewTab = { url, incog -> viewModel.createNewTab(url = url, isIncognito = incog) },
                        onAddBookmark = {
                            viewModel.startEditingBookmark(
                                BookmarkEntity(
                                    id = 0L,
                                    title = if (activeTab.isNewTab) "" else activeTab.title,
                                    url = if (activeTab.isNewTab) "https://" else activeTab.url
                                )
                            )
                        },
                        onEditBookmark = { bm -> viewModel.startEditingBookmark(bm) },
                        onDeleteBookmark = { id -> viewModel.deleteBookmark(id) },
                        onCopyUrl = { url -> copyToClipboard(url) },
                        onOpenSyncSettings = {
                            viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.BANSIFY_ACCOUNT))
                        },
                        onOpenReadingList = {
                            viewModel.openOverlay(BrowserOverlay.ReadingList)
                        }
                    )
                }

                BrowserOverlay.ReadingList -> {
                    ReadingListScreen(
                        items = readingList,
                        canSaveCurrentPage = !activeTab.isNewTab,
                        onClose = { viewModel.closeOverlay() },
                        onOpenItemOffline = { item -> viewModel.openReadingListItemOffline(item) },
                        onToggleRead = { item -> viewModel.toggleReadingListItemRead(item) },
                        onDeleteItem = { id -> viewModel.deleteReadingListItem(id) },
                        onSaveCurrentPage = { addCurrentPageToReadingList() }
                    )
                }

                BrowserOverlay.History -> {
                    HistoryScreen(
                        history = history,
                        onClose = { viewModel.closeOverlay() },
                        onOpenUrl = { url -> viewModel.openUrlInActiveTab(url) },
                        onDeleteItem = { id -> viewModel.deleteHistoryItem(id) },
                        onOpenDeleteBrowsingData = { viewModel.openOverlay(BrowserOverlay.DeleteBrowsingData) }
                    )
                }

                BrowserOverlay.Downloads -> {
                    DownloadsScreen(
                        downloads = downloads,
                        onClose = { viewModel.closeOverlay() },
                        onOpenDownloadUrl = { url -> viewModel.openUrlInActiveTab(url) },
                        onShareDownload = { dl -> viewModel.shareDownloadedFile(dl.id) },
                        downloadProgress = downloadProgress,
                        onOpenFile = { id -> viewModel.openDownloadedFile(id) },
                        onCancelDownload = { id -> viewModel.cancelDownload(id) },
                        onRetryDownload = { id -> viewModel.retryDownload(id) },
                        onDeleteDownload = { id -> viewModel.deleteDownload(id) },
                        onOpenDownloadsSettings = {
                            viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.DOWNLOADS_SETTINGS))
                        }
                    )
                }

                BrowserOverlay.RecentTabs -> {
                    RecentTabsScreen(
                        recentlyClosedTabs = recentlyClosed,
                        onClose = { viewModel.closeOverlay() },
                        onReopenTab = { url -> viewModel.createNewTab(url = url, isIncognito = false) },
                        onOpenFullHistory = { viewModel.openOverlay(BrowserOverlay.History) }
                    )
                }

                BrowserOverlay.DeleteBrowsingData -> {
                    DeleteBrowsingDataScreen(
                        historyCount = history.size,
                        openNormalTabCount = tabs.count { !it.isIncognito },
                        onBack = { viewModel.closeOverlay() },
                        onConfirmClear = { range, clearHist, clearCookies, clearCache, clearSiteData, closeTabs ->
                            viewModel.clearBrowsingData(
                                timeRange = range,
                                clearHistory = clearHist,
                                clearCookies = clearCookies,
                                clearCache = clearCache,
                                clearSiteData = clearSiteData,
                                closeOpenTabs = closeTabs,
                                onClearWebViewCache = { webViewPool.clearAllCaches() }
                            )
                        }
                    )
                }

                is BrowserOverlay.Settings -> {
                    SettingsScreen(
                        subScreen = currentOverlay.subScreen,
                        updateState = updateState,
                        autoCheckUpdates = autoCheckUpdates,
                        showUpdatePopup = showUpdatePopup,
                        onCheckForUpdates = { viewModel.checkForUpdates() },
                        onDownloadUpdate = { viewModel.downloadUpdate() },
                        onInstallUpdate = { viewModel.installPendingUpdate() },
                        onOpenPlayListing = { viewModel.openPlayListing() },
                        onSetAutoCheckUpdates = { viewModel.setAutoCheckUpdates(it) },
                        onSetShowUpdatePopup = { viewModel.setShowUpdatePopup(it) },
                        settings = settings,
                        accountState = accountState,
                        bookmarksCount = bookmarks.size,
                        historyCount = history.size,
                        openTabsCount = tabs.count { !it.isIncognito },
                        shortcutsCount = shortcuts.size,
                        downloadsCount = downloads.size,
                        onBack = { viewModel.navigateSettingsBack() },
                        onNavigateSubScreen = { sub -> viewModel.navigateSettingsSubScreen(sub) },
                        onOpenDeleteBrowsingData = { viewModel.openOverlay(BrowserOverlay.DeleteBrowsingData) },
                        onUpdateSettings = { transform -> viewModel.updateSettings(transform) },
                        // One action: opens accounts.bansify.com inside this browser.
                        onSignInBansify = { _, _, _ -> viewModel.startBansifySignIn() },
                        onUpdateBansifyProfile = { name, email, color ->
                            viewModel.updateBansifyProfile(name, email, color)
                        },
                        onSignOutBansify = { viewModel.signOutBansifyAccount() },
                        onUpdateBansifySync = { transform -> viewModel.updateBansifySync(transform) },
                        onSyncNow = { viewModel.triggerManualSync() },
                        adBlockedCount = adBlockedCount,
                        sitePermissionDecisions = sitePermissionDecisions,
                        onResetAdBlockCount = { AdBlocker.resetBlockedCount() },
                        onForgetSitePermission = { origin -> viewModel.forgetSitePermission(origin) },
                        onForgetAllSitePermissions = { viewModel.forgetAllSitePermissions() },
                        adBlockAllowlist = adBlockAllowlist,
                        onDisallowAds = { host -> viewModel.disallowAds(host) },
                        onClearAdsAllowlist = { viewModel.clearAdBlockAllowlist() },
                        credentials = credentials,
                        onSaveCredential = { id, origin, username, plainPassword ->
                            viewModel.saveManualCredential(id, origin, username, plainPassword)
                        },
                        onDeleteCredential = { id -> viewModel.deleteCredential(id) },
                        onDeleteAllCredentials = { viewModel.deleteAllCredentials() },
                        activeTab = activeTab,
                        activeWebView = webViewPool.getWebViewIfExists(activeTab.id),
                        deviceDefaultUserAgent = webViewPool.getDeviceDefaultUserAgent(activeTab.id),
                        effectiveUserAgent = webViewPool.getEffectiveUserAgent(activeTab, settings),
                        consoleEntries = consoleEntries,
                        devErrorEntries = devErrorEntries,
                        onApplicationVersionClick = { viewModel.onApplicationVersionTapped() },
                        onSetDeveloperOptionsMasterEnabled = { enabled ->
                            viewModel.setDeveloperOptionsMasterEnabled(enabled)
                        },
                        onSetRemoteDebuggingEnabled = { enabled ->
                            viewModel.setRemoteDebuggingEnabled(enabled)
                        },
                        onResetDeveloperSettings = {
                            viewModel.resetDeveloperSettings { updatedTabs ->
                                updatedTabs.forEach { tab ->
                                    webViewPool.applyUserAgentForTab(tab, viewModel.settings.value)
                                }
                            }
                        },
                        onEvaluateConsoleSnippet = { snippet ->
                            viewModel.evaluateConsoleSnippet(
                                webView = webViewPool.getWebViewIfExists(activeTab.id),
                                snippet = snippet
                            )
                        },
                        onClearConsole = { viewModel.clearConsole() },
                        onClearDevErrors = { viewModel.clearDevErrors() },
                        onApplyUserAgent = { preset, customUa ->
                            viewModel.applyUserAgentToActiveTab(preset, customUa) { updatedTab ->
                                webViewPool.applyUserAgentForTab(updatedTab, settings)
                            }
                        },
                        onClearWebViewCache = { webViewPool.clearAllCaches() },
                        onShowSnackbar = { msg -> viewModel.showSnackbar(msg) }
                    )
                }
            }

            // Reading Mode Distraction-Free Overlay
            readingMode?.let { article ->
                ReadingModeOverlay(
                    content = article,
                    initialDark = isDarkNow,
                    onClose = { viewModel.closeReadingMode() }
                )
            }

            // Fullscreen WebView Video Container
            customFullscreenView?.let { fsView ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                ) {
                    AndroidView(
                        factory = { ctx ->
                            FrameLayout(ctx).apply {
                                (fsView.parent as? ViewGroup)?.removeView(fsView)
                                addView(fsView)
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // Chrome Page Info / Site Controls Bottom Sheet
            if (showPageInfo && !activeTab.isNewTab) {
                PageInfoBottomSheet(
                    tab = activeTab,
                    cookiesAllowed = settings.cookiesEnabled,
                    onDismiss = { viewModel.setPageInfoVisible(false) },
                    onClearSiteData = {
                        viewModel.clearSiteDataForActiveSite { webViewPool.clearAllCaches() }
                    },
                    onOpenSiteSettings = {
                        viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.SITE_SETTINGS))
                    },
                    onShareUrl = { shareText(activeTab.title, activeTab.url) }
                )
            }

            // On-Device ML Kit Page Translation Bottom Sheet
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

            // QR Code Scanner Bottom Sheet (ML Kit + CameraX)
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

            // Bookmark Add / Edit Dialog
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

            // WebView JavaScript Alert / Confirm / Prompt Dialogs
            jsDialog?.let { dialog ->
                WebViewJsDialog(
                    dialog = dialog,
                    onDismiss = { viewModel.showJsDialog(null) }
                )
            }

            // Save / Update Password Bottom Sheet (never auto-saves)
            pendingPasswordCapture?.let { capture ->
                SavePasswordBottomSheet(
                    capture = capture,
                    onDismiss = { viewModel.dismissPendingPasswordCapture() },
                    onConfirmSave = { username, plainPassword ->
                        viewModel.confirmSavePendingPassword(username, plainPassword)
                    }
                )
            }

            // Add to Home Screen Confirmation Dialog (Web App Manifest / PWA-lite)
            pendingHomeScreenShortcut?.let { manifestInfo ->
                AddToHomeScreenDialog(
                    manifestInfo = manifestInfo,
                    onDismiss = { viewModel.dismissAddToHomeScreenSheet() },
                    onConfirmAdd = { label, startUrl ->
                        viewModel.dismissAddToHomeScreenSheet()
                        createLauncherShortcut(label, startUrl)
                    }
                )
            }
        }
    }
}

/**
 * Shown over a page that failed to load, so a network or certificate failure never leaves a
 * blank screen behind the toolbar.
 */
@Composable
private fun PageErrorOverlay(
    error: PageError,
    onRetry: () -> Unit,
    onClose: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .padding(24.dp)
                .widthIn(max = 420.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(
                        if (error.isSslError) R.string.page_error_ssl_title else R.string.page_error_load_title
                    ),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = error.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Start
                )
                if (error.url.isNotBlank()) {
                    Text(
                        text = error.url,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(onClick = onRetry) {
                        Text(stringResource(R.string.try_again))
                    }
                    TextButton(onClick = onClose) {
                        Text(stringResource(R.string.close_tab))
                    }
                }
            }
        }
    }
}
