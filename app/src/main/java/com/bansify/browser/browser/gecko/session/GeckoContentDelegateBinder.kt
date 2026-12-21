package com.bansify.browser.browser.gecko.session

import android.content.Context
import android.util.Log
import com.bansify.browser.browser.gecko.ExtensionManager
import com.bansify.browser.browser.gecko.GeckoContextMenuBridge
import com.bansify.browser.browser.gecko.GeckoContextMenuRequest
import com.bansify.browser.browser.gecko.GeckoDownloadHelper
import com.bansify.browser.browser.gecko.GeckoRuntimeProvider
import com.bansify.browser.browser.gecko.GeckoSessionRegistry.ManagedGeckoSession
import com.bansify.browser.browser.gecko.GeckoSessionRegistry.SessionCallbacks
import com.bansify.browser.browser.gecko.UserscriptManager
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import java.util.concurrent.atomic.AtomicLong
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.WebResponse

/**
 * Binds `contentDelegate` onto a [ManagedGeckoSession], handling paint telemetry,
 * title/fullscreen/context-menu events, external downloads, and content process crash/kill recovery.
 */
internal class GeckoContentDelegateBinder(
    private val tag: String,
    private val crashCounter: AtomicLong,
    private val killCounter: AtomicLong,
    private val externalNavigationHandler: GeckoExternalNavigationHandler,
    private val callbacksProvider: () -> SessionCallbacks?,
    private val latestSettingsProvider: () -> BrowserSettings,
    private val isActivityPausedProvider: () -> Boolean,
    private val isActivityStoppedProvider: () -> Boolean,
    private val onSwitchToPaintMeasured: (Long) -> Unit,
    private val runOnMainThread: (() -> Unit) -> Unit,
    private val reopenManagedSessionIfNeeded: (ManagedGeckoSession, GeckoRuntime, String, Boolean) -> Boolean,
    private val rebindSessionToView: (GeckoView, ManagedGeckoSession, Int?) -> Unit
) {
    fun bind(appContext: Context, managed: ManagedGeckoSession) {
        val tabId = managed.tabId
        val session = managed.session

        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onFirstComposite(session: GeckoSession) {
                managed._hasRenderedFirstComposite.value = true
                managed.lastFirstCompositeAtMs = System.currentTimeMillis()
                val startedAt = managed.viewAttachStartMs
                if (startedAt > 0L) {
                    onSwitchToPaintMeasured((System.currentTimeMillis() - startedAt).coerceAtLeast(0L))
                    managed.viewAttachStartMs = 0L
                }
            }

            override fun onPaintStatusReset(session: GeckoSession) {
                managed._hasRenderedFirstComposite.value = false
            }

            override fun onCloseRequest(session: GeckoSession) {
                callbacksProvider()?.onCloseTabRequest(tabId)
            }

            override fun onTitleChange(session: GeckoSession, title: String?) {
                val cleanTitle = title.orEmpty()
                if (cleanTitle.isNotBlank()) {
                    managed._title.value = cleanTitle
                    callbacksProvider()?.onTitleChanged(tabId, cleanTitle)
                }
            }

            override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
                GeckoContextMenuBridge.setFullscreen(tabId, fullScreen)
            }

            override fun onContextMenu(
                session: GeckoSession,
                screenX: Int,
                screenY: Int,
                element: GeckoSession.ContentDelegate.ContextElement
            ) {
                GeckoContextMenuBridge.showContextMenu(
                    GeckoContextMenuRequest(
                        tabId = tabId,
                        linkUrl = element.linkUri,
                        srcUrl = element.srcUri,
                        title = element.title,
                        altText = element.altText,
                        isImage = element.type == GeckoSession.ContentDelegate.ContextElement.TYPE_IMAGE,
                        isIncognito = managed.isIncognito
                    )
                )
            }

            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                val downloadUrl = response.uri
                if (ExtensionManager.isDirectXpiInstallUrl(downloadUrl)) {
                    ExtensionManager.install(appContext, downloadUrl)
                    return
                }
                if (UserscriptManager.isUserscriptUrl(downloadUrl)) {
                    UserscriptManager.installFromUrl(
                        context = appContext,
                        url = downloadUrl,
                        onOpenSourceInTab = { externalNavigationHandler.recordUserscriptBypass(tabId, downloadUrl) }
                    )
                    return
                }
                val currentSettings = latestSettingsProvider()
                val isDesktopMode = managed.session.settings.userAgentMode ==
                    GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                val uaOverride = managed.session.settings.userAgentOverride
                GeckoDownloadHelper.handleExternalResponse(
                    context = appContext,
                    response = response,
                    isIncognito = managed.isIncognito,
                    isDesktopSite = isDesktopMode,
                    userAgentOverride = uaOverride,
                    httpsOnly = currentSettings.geckoHttpsOnlyMode,
                    notificationsEnabled = currentSettings.downloadNotificationsEnabled,
                    askBeforeSaving = currentSettings.askWhereToSaveDownloads,
                    onRequestConfirm = { req ->
                        val cb = callbacksProvider()
                        if (cb != null) {
                            cb.onRequestDownloadConfirmation(req)
                        } else {
                            req.onConfirm(req.suggestedFileName)
                        }
                    },
                    onDownloadRecorded = { fileName, url, mimeType, sizeBytes, localPath, managerId ->
                        callbacksProvider()?.onDownloadStarted(fileName, url, mimeType, sizeBytes, localPath, managerId, managed.isIncognito)
                    },
                    onDownloadFailed = { fileName, url, mimeType, sizeBytes ->
                        callbacksProvider()?.onDownloadFailed(fileName, url, mimeType, sizeBytes, managed.isIncognito)
                    },
                    onStreamStarted = { fileName, url, mimeType, totalBytes ->
                        callbacksProvider()?.onStreamDownloadStarted(fileName, url, mimeType, totalBytes, managed.isIncognito) ?: -1L
                    },
                    onStreamProgress = { downloadId, progress ->
                        callbacksProvider()?.onStreamDownloadProgress(downloadId, progress)
                    },
                    onStreamFinished = { downloadId, fileName, success, cancelled, sizeBytes, localPath ->
                        callbacksProvider()?.onStreamDownloadFinished(downloadId, fileName, success, cancelled, sizeBytes, localPath, managed.isIncognito)
                    }
                )
            }

            override fun onCrash(session: GeckoSession) {
                crashCounter.incrementAndGet()
                val now = System.currentTimeMillis()
                val recentCrashes = synchronized(managed.crashTimestamps) {
                    while (managed.crashTimestamps.isNotEmpty() && now - managed.crashTimestamps.first() > 60_000L) {
                        managed.crashTimestamps.removeFirst()
                    }
                    managed.crashTimestamps.addLast(now)
                    managed.crashTimestamps.size
                }
                val lastUrl = managed._url.value
                managed.hasCommittedDocument = false
                managed._hasRenderedFirstComposite.value = false
                managed.committedLocationUrl = ""
                managed.needsRecovery = true
                managed.lastLoadRequestTimeMs = 0L
                managed.lastLoadRequestUrl = ""
                SessionSecurityAndPolicy.clearVerifiedSecurity(managed, lastUrl.ifBlank { null })
                if (!lastUrl.isBlank() && lastUrl != BrowserTab.NEW_TAB_URL) {
                    callbacksProvider()?.onSecurityChanged(tabId, managed._isSecure.value)
                }
                callbacksProvider()?.onDevError(
                    tabId = tabId,
                    isSslError = false,
                    isCrash = true,
                    url = lastUrl,
                    code = "GECKO_CRASH",
                    description = "Gecko content process crashed (recent60s=$recentCrashes)",
                    isMainFrame = true
                )

                val attached = managed.attachedView
                if (SessionSecurityAndPolicy.shouldDeferProcessRecovery(
                        attached != null,
                        isActivityPausedProvider(),
                        isActivityStoppedProvider()
                    )
                ) {
                    managed._isLoading.value = false
                    managed._progress.value = 0
                    Log.w(tag, "Background/paused Gecko content process crashed for tab=$tabId; deferring reopen")
                    return
                }
                if (recentCrashes > 2) {
                    managed._isLoading.value = false
                    managed._progress.value = 100
                    Log.e(tag, "Gecko tab=$tabId crashed $recentCrashes times in 60s; halting auto-reload")
                    callbacksProvider()?.onPageError(
                        tabId = tabId,
                        url = lastUrl,
                        message = "This tab crashed repeatedly. Tap Try again to reload.",
                        isSslError = false
                    )
                    return
                }
                Log.w(tag, "Gecko content process crashed for tab=$tabId (attempt $recentCrashes); reopening")
                runOnMainThread {
                    if (managed.isDestroyed) return@runOnMainThread
                    val rt = GeckoRuntimeProvider.currentOrNull
                    if (rt != null) {
                        val reopened = reopenManagedSessionIfNeeded(managed, rt, lastUrl, true)
                        val currentAttached = managed.attachedView
                        if ((reopened || managed.session.isOpen) && currentAttached != null) {
                            rebindSessionToView(currentAttached, managed, null)
                        }
                    }
                }
            }

            override fun onKill(session: GeckoSession) {
                killCounter.incrementAndGet()
                val lastUrl = managed._url.value
                managed.hasCommittedDocument = false
                managed._hasRenderedFirstComposite.value = false
                managed.committedLocationUrl = ""
                managed.needsRecovery = true
                managed.lastLoadRequestTimeMs = 0L
                managed.lastLoadRequestUrl = ""
                SessionSecurityAndPolicy.clearVerifiedSecurity(managed, lastUrl.ifBlank { null })
                if (!lastUrl.isBlank() && lastUrl != BrowserTab.NEW_TAB_URL) {
                    callbacksProvider()?.onSecurityChanged(tabId, managed._isSecure.value)
                }

                val attached = managed.attachedView
                val deferBackground = SessionSecurityAndPolicy.shouldDeferProcessRecovery(
                    attached != null,
                    isActivityPausedProvider(),
                    isActivityStoppedProvider()
                )
                callbacksProvider()?.onDevError(
                    tabId = tabId,
                    isSslError = false,
                    isCrash = true,
                    url = lastUrl,
                    code = "OS_PROCESS_KILL",
                    description = "Gecko content process killed by Android OS while ${if (!deferBackground) "foreground" else "background"}",
                    isMainFrame = true
                )
                if (deferBackground) {
                    managed._isLoading.value = false
                    managed._progress.value = 0
                    Log.i(tag, "Background/paused Gecko content process killed by OS for tab=$tabId; will reopen lazily on resume")
                    return
                }
                Log.i(tag, "Foreground Gecko content process killed by OS for tab=$tabId; reopening")
                runOnMainThread {
                    if (managed.isDestroyed) return@runOnMainThread
                    val rt = GeckoRuntimeProvider.currentOrNull
                    if (rt != null) {
                        val reopened = reopenManagedSessionIfNeeded(managed, rt, lastUrl, true)
                        val currentAttached = managed.attachedView
                        if ((reopened || managed.session.isOpen) && currentAttached != null) {
                            rebindSessionToView(currentAttached, managed, null)
                        }
                    }
                }
            }
        }
    }
}
