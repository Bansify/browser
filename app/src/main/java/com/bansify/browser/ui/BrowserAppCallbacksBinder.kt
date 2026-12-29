package com.bansify.browser.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.bansify.browser.browser.DeveloperModeTools
import com.bansify.browser.browser.ExitDataCleaner
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.browser.gecko.ExtensionActionController
import com.bansify.browser.browser.gecko.GeckoPageHelper
import com.bansify.browser.browser.gecko.GeckoSessionRegistry
import com.bansify.browser.browser.gecko.PendingGeckoDownload
import com.bansify.browser.browser.gecko.TabTranslationState
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.ReadingModeContent
import com.bansify.browser.data.SitePermission
import com.bansify.browser.viewmodel.BrowserViewModel
import com.bansify.browser.viewmodel.PendingDownloadConfirmRequest
import com.bansify.browser.viewmodel.addActiveTabToReadingList
import com.bansify.browser.viewmodel.adoptPopupTab
import com.bansify.browser.viewmodel.closePopupTab
import com.bansify.browser.viewmodel.closeTab
import com.bansify.browser.viewmodel.createNewTab
import com.bansify.browser.viewmodel.effectiveDefaultDesktopSite
import com.bansify.browser.viewmodel.onDevErrorLogged
import com.bansify.browser.viewmodel.onDownloadFailed
import com.bansify.browser.viewmodel.onDownloadRecorded
import com.bansify.browser.viewmodel.onExitDataCleared
import com.bansify.browser.viewmodel.onGeckoLocationChanged
import com.bansify.browser.viewmodel.onGeckoSecurityChanged
import com.bansify.browser.viewmodel.onOfferTranslate
import com.bansify.browser.viewmodel.onPageError
import com.bansify.browser.viewmodel.onPasswordCaptureSubmitted
import com.bansify.browser.viewmodel.onPasswordFieldDetected
import com.bansify.browser.viewmodel.onPasswordOutcome
import com.bansify.browser.viewmodel.onSessionStatePersisted
import com.bansify.browser.viewmodel.onSitePermissionRequest
import com.bansify.browser.viewmodel.onStreamDownloadFinished
import com.bansify.browser.viewmodel.onStreamDownloadProgress
import com.bansify.browser.viewmodel.onStreamDownloadStarted
import com.bansify.browser.viewmodel.onTranslationStateChanged
import com.bansify.browser.viewmodel.onWebFaviconReceived
import com.bansify.browser.viewmodel.onWebPageFinished
import com.bansify.browser.viewmodel.onWebPageStarted
import com.bansify.browser.viewmodel.onWebProgressChanged
import com.bansify.browser.viewmodel.onWebTitleReceived
import com.bansify.browser.viewmodel.openUrlInActiveTab
import com.bansify.browser.viewmodel.requestDownloadConfirmation
import com.bansify.browser.viewmodel.requestExternalAppHandoff
import com.bansify.browser.viewmodel.selectTab
import com.bansify.browser.viewmodel.setFindInPageActive
import com.bansify.browser.viewmodel.showAddToHomeScreenSheet
import com.bansify.browser.viewmodel.showReadingMode
import com.bansify.browser.viewmodel.showSnackbar
import com.bansify.browser.viewmodel.updateFindResults
import org.mozilla.geckoview.GeckoSession

@Composable
internal fun BindBrowserAppEngineCallbacks(
    viewModel: BrowserViewModel,
    context: Context
) {
    DisposableEffect(viewModel) {
        val geckoCallbacks = object : GeckoSessionRegistry.SessionCallbacks {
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
                viewModel.onWebPageFinished(tabId, url, title, canGoBack, canGoForward, isSecure)
            }

            override fun onLocationChanged(
                tabId: String,
                url: String,
                canGoBack: Boolean,
                canGoForward: Boolean,
                isSecure: Boolean
            ) {
                viewModel.onGeckoLocationChanged(tabId, url, canGoBack, canGoForward, isSecure)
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

            override fun onFaviconReceived(tabId: String, icon: Bitmap?) {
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
                    openerTabId = openerTabId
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

            override fun onExternalAppRequest(
                request: GeckoSessionRegistry.PendingExternalAppRequest
            ) {
                viewModel.requestExternalAppHandoff(request)
            }

            override fun onFindResults(activeMatchOrdinal: Int, numberOfMatches: Int) {
                viewModel.updateFindResults(activeMatchOrdinal, numberOfMatches)
            }

            override fun onRequestSessionRecoveryLoad(tabId: String, url: String) {
                if (url.isNotBlank()) {
                    viewModel.emitLoadUrl(tabId, url)
                }
            }

            override fun onSessionStatePersisted(tabId: String, serializedState: String) {
                viewModel.onSessionStatePersisted(tabId, serializedState)
            }

            override fun onDevError(
                tabId: String,
                isSslError: Boolean,
                isCrash: Boolean,
                url: String,
                code: String,
                description: String,
                isMainFrame: Boolean
            ) {
                val errorType = when {
                    isCrash -> DeveloperModeTools.DevErrorType.CRASH
                    isSslError -> DeveloperModeTools.DevErrorType.SSL
                    else -> DeveloperModeTools.DevErrorType.NETWORK
                }
                viewModel.onDevErrorLogged(
                    tabId = tabId,
                    type = errorType,
                    url = url,
                    code = code,
                    description = description,
                    isMainFrame = isMainFrame
                )
            }

            override fun onDownloadStarted(
                fileName: String,
                url: String,
                mimeType: String,
                sizeBytes: Long,
                localPath: String,
                managerId: Long,
                isIncognito: Boolean
            ) {
                viewModel.onDownloadRecorded(fileName, url, mimeType, sizeBytes, localPath, managerId, isIncognito)
            }

            override fun onDownloadFailed(
                fileName: String,
                url: String,
                mimeType: String,
                sizeBytes: Long,
                isIncognito: Boolean
            ) {
                viewModel.onDownloadFailed(fileName, url, mimeType, sizeBytes, isIncognito)
            }

            override suspend fun onStreamDownloadStarted(
                fileName: String,
                url: String,
                mimeType: String,
                totalBytes: Long,
                isIncognito: Boolean
            ): Long {
                return viewModel.onStreamDownloadStarted(fileName, url, mimeType, totalBytes, isIncognito)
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
                localPath: String,
                isIncognito: Boolean
            ) {
                viewModel.onStreamDownloadFinished(
                    downloadId = downloadId,
                    fileName = fileName,
                    success = success,
                    cancelled = cancelled,
                    sizeBytes = sizeBytes,
                    localPath = localPath,
                    isIncognito = isIncognito
                )
            }

            override fun onRequestDownloadConfirmation(request: PendingGeckoDownload) {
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
                permission: SitePermission,
                onResult: (Boolean) -> Unit
            ) {
                viewModel.onSitePermissionRequest(tabId, origin, permission, onResult)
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
                plainPassword: String,
                tabUrl: String,
                isNewPasswordField: Boolean
            ) {
                if (viewModel.settings.value.saveFormDataEnabled) {
                    viewModel.onPasswordCaptureSubmitted(
                        tabId = tabId,
                        origin = origin,
                        username = username,
                        plainPassword = plainPassword,
                        submittedUrl = tabUrl,
                        isNewPasswordField = isNewPasswordField
                    )
                }
            }

            override fun onPasswordOutcome(
                tabId: String,
                origin: String,
                tabUrl: String,
                hasPasswordField: Boolean,
                hasErrorMarker: Boolean
            ) {
                if (viewModel.settings.value.saveFormDataEnabled) {
                    viewModel.onPasswordOutcome(
                        tabId = tabId,
                        currentOrigin = origin,
                        currentUrl = tabUrl,
                        hasPasswordField = hasPasswordField,
                        hasErrorMarker = hasErrorMarker
                    )
                }
            }

            override fun onTranslationStateChange(tabId: String, state: TabTranslationState) {
                viewModel.onTranslationStateChanged(tabId, state)
            }

            override fun onOfferTranslate(tabId: String) {
                viewModel.onOfferTranslate(tabId)
            }
        }
        GeckoSessionRegistry.callbacks = geckoCallbacks
        val extensionTabBridge = object : ExtensionActionController.TabBridge {
            override fun onOpenExtensionTab(
                url: String,
                title: String?,
                selectTab: Boolean,
                isIncognito: Boolean,
                openerTabId: String?
            ): GeckoSession? {
                val created = GeckoSessionRegistry.createSessionForExtensionTab(
                    context = context,
                    initialUrl = url,
                    isIncognito = isIncognito,
                    settings = viewModel.settings.value,
                    defaultDesktopSite = viewModel.effectiveDefaultDesktopSite()
                ) ?: return null
                val (newTabId, newSession) = created
                viewModel.adoptPopupTab(
                    tabId = newTabId,
                    isIncognito = isIncognito,
                    initialUrl = url,
                    openerTabId = openerTabId,
                    initialTitle = title,
                    selectTab = selectTab
                )
                return newSession
            }

            override fun onOpenOptionsPage(url: String, title: String?, isIncognito: Boolean) {
                viewModel.createNewTab(
                    url = url,
                    isIncognito = isIncognito,
                    initialTitle = title,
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
        ExtensionActionController.tabBridge = extensionTabBridge
        onDispose {
            if (GeckoSessionRegistry.callbacks === geckoCallbacks) {
                GeckoSessionRegistry.callbacks = null
            }
            if (ExtensionActionController.tabBridge === extensionTabBridge) {
                ExtensionActionController.tabBridge = null
                ExtensionActionController.dismissPopup()
            }
        }
    }
}

internal fun pinCurrentPageToHomeScreen(
    activeTab: BrowserTab,
    settings: BrowserSettings,
    viewModel: BrowserViewModel
) {
    if (activeTab.isNewTab) return
    GeckoPageHelper.inspectWebAppManifest(activeTab, settings) { manifestInfo ->
        viewModel.showAddToHomeScreenSheet(manifestInfo)
    }
}

internal fun addCurrentPageToReadingList(
    activeTab: BrowserTab,
    settings: BrowserSettings,
    viewModel: BrowserViewModel
) {
    if (activeTab.isNewTab) return
    GeckoPageHelper.extractReadableArticle(activeTab, settings) { extractedTitle, paragraphs ->
        viewModel.addActiveTabToReadingList(extractedTitle, paragraphs)
    }
}

internal fun navigateBackInCurrentTab(
    activeTab: BrowserTab,
    tabs: List<BrowserTab>,
    viewModel: BrowserViewModel
) {
    val wentBack = GeckoSessionRegistry.goBack(activeTab.id)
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

internal fun openReadingModeForCurrentTab(
    activeTab: BrowserTab,
    settings: BrowserSettings,
    viewModel: BrowserViewModel
) {
    if (activeTab.isNewTab) return
    GeckoPageHelper.extractReadableArticle(activeTab, settings) { title, paragraphs ->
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

internal fun performBrowserExitCleanup(
    context: Context,
    viewModel: BrowserViewModel
) {
    val hostActivity = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
        .filterIsInstance<Activity>()
        .firstOrNull()
    ExitDataCleaner.performExitCleanupAndThen(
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

@Composable
internal fun BoxScope.BrowserAppSnackbarHost(
    snackbarHostState: SnackbarHostState,
    isDarkNow: Boolean,
    bottomPaddingDp: Int
) {
    SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .imePadding()
            .padding(bottom = bottomPaddingDp.dp)
    ) { data ->
        Snackbar(
            snackbarData = data,
            containerColor = if (isDarkNow) Color(0xFF2A2D31) else Color(0xFF1F2226),
            contentColor = Color.White,
            actionColor = Color(0xFF8AB4F8)
        )
    }
}
