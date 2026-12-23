package com.bansify.browser.browser.gecko

import android.content.Context
import android.net.Uri
import android.util.Log
import com.bansify.browser.browser.handleExternalBrowserScheme
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebRequestError
import org.mozilla.geckoview.WebResponse

/**
 * Popup session builder and delegate binder extracted from [ExtensionActionController].
 */
internal object ExtensionPopupSessionCoordinator {

    private const val TAG = "ExtensionActionCtrl"

    fun buildPopupSession(
        extension: WebExtension,
        usePrivate: Boolean
    ): GeckoSession {
        val contextId = GeckoSessionSettingsMapper.resolveSessionContextId(
            profileId = GeckoSessionRegistry.activeProfileId,
            isIncognito = usePrivate
        )
        val popupSettings = GeckoSessionSettings.Builder()
            .usePrivateMode(usePrivate)
            .useTrackingProtection(false)
            .displayMode(GeckoSessionSettings.DISPLAY_MODE_BROWSER)
            .viewportMode(GeckoSessionSettings.VIEWPORT_MODE_MOBILE)
            .userAgentMode(GeckoSessionSettings.USER_AGENT_MODE_MOBILE)
            .apply {
                if (contextId != null) contextId(contextId)
            }
            .build()
        return GeckoSession(popupSettings)
    }

    fun wirePopupSessionDelegates(
        popupSession: GeckoSession,
        extName: String,
        isIncognito: Boolean,
        runOnMain: (() -> Unit) -> Unit,
        updatePopup: (GeckoSession, (ExtensionActionController.ActiveExtensionPopup) -> ExtensionActionController.ActiveExtensionPopup) -> Unit,
        isCurrentPopupSession: (GeckoSession) -> Boolean,
        dismissPopup: () -> Unit,
        tabBridgeProvider: () -> ExtensionActionController.TabBridge?,
        activeTabIdProvider: () -> String?,
        appContextProvider: () -> Context?
    ) {
        popupSession.promptDelegate = GeckoPromptBridge.createDelegate()
        popupSession.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                val clean = url.trim()
                runOnMain {
                    updatePopup(session) {
                        it.copy(
                            isLoading = true,
                            progress = 20,
                            currentUrl = clean.ifBlank { it.currentUrl },
                            loadError = null
                        )
                    }
                }
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                val clamped = progress.coerceIn(0, 100)
                runOnMain {
                    updatePopup(session) {
                        it.copy(
                            progress = clamped,
                            isLoading = clamped in 1..99
                        )
                    }
                }
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                runOnMain {
                    updatePopup(session) {
                        it.copy(
                            isLoading = false,
                            progress = 100
                        )
                    }
                }
            }
        }
        popupSession.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onCloseRequest(session: GeckoSession) {
                dismissPopup()
            }

            override fun onCrash(session: GeckoSession) {
                runOnMain {
                    updatePopup(session) {
                        it.copy(
                            isLoading = false,
                            loadError = "Extension panel process stopped unexpectedly."
                        )
                    }
                }
            }

            override fun onKill(session: GeckoSession) {
                runOnMain {
                    updatePopup(session) {
                        it.copy(
                            isLoading = false,
                            loadError = "Extension panel was closed by system memory manager."
                        )
                    }
                }
            }

            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                val url = response.uri
                if (url.isNotBlank()) {
                    dismissPopup()
                    runOnMain { tabBridgeProvider()?.onOpenOptionsPage(url, extName, isIncognito) }
                }
            }
        }
        popupSession.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession> {
                val targetUrl = uri.trim().ifBlank { "about:blank" }
                dismissPopup()
                val res = GeckoResult<GeckoSession>()
                runOnMain {
                    val created = tabBridgeProvider()?.onOpenExtensionTab(
                        url = targetUrl,
                        title = if (targetUrl.startsWith("moz-extension://", ignoreCase = true)) extName else null,
                        selectTab = true,
                        isIncognito = isIncognito,
                        openerTabId = activeTabIdProvider()
                    )
                    res.complete(created)
                }
                return res
            }

            override fun onLoadError(
                session: GeckoSession,
                uri: String?,
                error: WebRequestError
            ): GeckoResult<String>? {
                runOnMain {
                    updatePopup(session) {
                        it.copy(
                            isLoading = false,
                            loadError = "Could not load extension panel (error ${error.code})."
                        )
                    }
                }
                return GeckoResult.fromValue(null)
            }

            override fun onLoadRequest(
                session: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest
            ): GeckoResult<AllowOrDeny> {
                val targetUri = request.uri.trim()
                val isExtensionInternal = targetUri.startsWith("moz-extension://", ignoreCase = true) ||
                    targetUri.startsWith("about:", ignoreCase = true) ||
                    targetUri.startsWith("data:", ignoreCase = true) ||
                    targetUri.startsWith("blob:", ignoreCase = true) ||
                    targetUri.startsWith("javascript:", ignoreCase = true)
                if (isExtensionInternal) {
                    if (targetUri.startsWith("moz-extension://", ignoreCase = true)) {
                        runOnMain {
                            updatePopup(session) {
                                if (it.currentUrl.isBlank()) it.copy(currentUrl = targetUri) else it
                            }
                        }
                    }
                    return GeckoResult.fromValue(AllowOrDeny.ALLOW)
                }
                // Never navigate inside the privileged popup session for http(s) or external schemes.
                if (targetUri.startsWith("http://", ignoreCase = true) ||
                    targetUri.startsWith("https://", ignoreCase = true)
                ) {
                    val triggeredByPopup = isCurrentPopupSession(session) &&
                        (request.hasUserGesture ||
                            request.triggerUri?.startsWith("moz-extension://", ignoreCase = true) == true)
                    if (triggeredByPopup) {
                        dismissPopup()
                        runOnMain {
                            tabBridgeProvider()?.onOpenOptionsPage(targetUri, null, isIncognito)
                        }
                    }
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }
                val parsed = runCatching { Uri.parse(targetUri) }.getOrNull()
                val scheme = parsed?.scheme?.lowercase().orEmpty()
                if (scheme == "file" || scheme == "content" || scheme.isBlank()) {
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }
                if (request.hasUserGesture && parsed != null) {
                    val ctx = appContextProvider()
                    if (ctx != null) {
                        dismissPopup()
                        runOnMain {
                            handleExternalBrowserScheme(
                                context = ctx,
                                uri = parsed,
                                onFallbackUrl = { fallback ->
                                    tabBridgeProvider()?.onOpenOptionsPage(fallback, null, isIncognito)
                                },
                                onError = {}
                            )
                        }
                    }
                }
                return GeckoResult.fromValue(AllowOrDeny.DENY)
            }
        }
    }

    fun openPopupSession(
        extension: WebExtension,
        usePrivate: Boolean,
        appContext: Context?,
        runOnMain: (() -> Unit) -> Unit,
        updatePopup: (GeckoSession, (ExtensionActionController.ActiveExtensionPopup) -> ExtensionActionController.ActiveExtensionPopup) -> Unit,
        isCurrentPopupSession: (GeckoSession) -> Boolean,
        dismissPopup: () -> Unit,
        tabBridgeProvider: () -> ExtensionActionController.TabBridge?,
        activeTabIdProvider: () -> String?,
        onPopupReady: (ExtensionActionController.ActiveExtensionPopup) -> Unit
    ): GeckoResult<GeckoSession> {
        val result = GeckoResult<GeckoSession>()
        runOnMain {
            dismissPopup()
            val runtime = GeckoRuntimeProvider.currentOrNull
                ?: appContext?.let { GeckoRuntimeProvider.get(it) }
            if (runtime == null) {
                Log.w(TAG, "Cannot open extension popup for ${extension.id}: GeckoRuntime unavailable")
                result.complete(null)
                return@runOnMain
            }
            val extName = extension.metaData?.name?.takeIf { it.isNotBlank() } ?: extension.id
            val optionsUrl = extension.metaData?.optionsPageUrl?.takeIf { it.isNotBlank() }
            val popupSession = buildPopupSession(extension, usePrivate)
            wirePopupSessionDelegates(
                popupSession = popupSession,
                extName = extName,
                isIncognito = usePrivate,
                runOnMain = runOnMain,
                updatePopup = updatePopup,
                isCurrentPopupSession = isCurrentPopupSession,
                dismissPopup = dismissPopup,
                tabBridgeProvider = tabBridgeProvider,
                activeTabIdProvider = activeTabIdProvider,
                appContextProvider = { appContext }
            )
            val opened = runCatching {
                popupSession.open(runtime)
                popupSession.setActive(true)
                true
            }.onFailure { t ->
                Log.e(TAG, "Failed to open popup GeckoSession for ${extension.id}", t)
                runCatching { popupSession.close() }
            }.getOrDefault(false)

            if (!opened) {
                result.complete(null)
                return@runOnMain
            }
            onPopupReady(
                ExtensionActionController.ActiveExtensionPopup(
                    extensionId = extension.id,
                    extensionName = extName,
                    optionsPageUrl = optionsUrl,
                    session = popupSession,
                    isLoading = true,
                    progress = 15
                )
            )
            result.complete(popupSession)
        }
        return result
    }
}
