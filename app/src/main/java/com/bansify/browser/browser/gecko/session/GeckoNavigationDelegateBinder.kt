package com.bansify.browser.browser.gecko.session

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.bansify.browser.browser.gecko.ExtensionActionController
import com.bansify.browser.browser.gecko.ExtensionManager
import com.bansify.browser.browser.gecko.GeckoSessionRegistry.ManagedGeckoSession
import com.bansify.browser.browser.gecko.GeckoSessionRegistry.SessionCallbacks
import com.bansify.browser.browser.gecko.GeckoSessionSettingsMapper
import com.bansify.browser.browser.gecko.UserscriptManager
import com.bansify.browser.data.BansifyOAuth
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.PasswordCrypto
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.WebRequestError

/**
 * Binds `scrollDelegate` and `navigationDelegate` onto a [ManagedGeckoSession],
 * handling direct XPI/userscript interception, Bansify OAuth callbacks, external app routing,
 * location/security transitions, and linked `window.open()` popup sessions.
 */
internal class GeckoNavigationDelegateBinder(
    private val tag: String,
    private val lock: Any,
    private val managedSessions: ConcurrentHashMap<String, ManagedGeckoSession>,
    private val popupCounter: AtomicInteger,
    private val externalNavigationHandler: GeckoExternalNavigationHandler,
    private val currentActivityOrNull: () -> Activity?,
    private val callbacksProvider: () -> SessionCallbacks?,
    private val latestSettingsProvider: () -> BrowserSettings,
    private val evictLruBackgroundSessionIfNeeded: (keepTabId: String) -> Unit,
    private val wireAllDelegates: (Context, ManagedGeckoSession) -> Unit
) {
    fun bind(appContext: Context, managed: ManagedGeckoSession) {
        val tabId = managed.tabId
        val session = managed.session

        session.scrollDelegate = object : GeckoSession.ScrollDelegate {
            override fun onScrollChanged(session: GeckoSession, scrollX: Int, scrollY: Int) {
                managed.scrollY = scrollY
            }
        }

        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLoadRequest(
                session: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest
            ): GeckoResult<AllowOrDeny>? {
                val targetUri = request.uri.trim()
                if (ExtensionManager.isDirectXpiInstallUrl(targetUri)) {
                    ExtensionManager.install(appContext, targetUri)
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }
                val userscriptBypassed = externalNavigationHandler.consumeUserscriptBypassIfMatching(tabId, targetUri)
                if (!userscriptBypassed &&
                    request.hasUserGesture &&
                    !request.isDirectNavigation &&
                    UserscriptManager.isUserscriptUrl(targetUri)
                ) {
                    UserscriptManager.installFromUrl(
                        context = appContext,
                        url = targetUri,
                        onOpenSourceInTab = { externalNavigationHandler.recordUserscriptBypass(tabId, targetUri) }
                    )
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }
                val parsedUri = runCatching { Uri.parse(targetUri) }.getOrNull()
                if (parsedUri != null && BansifyOAuth.isAppSchemeCallback(parsedUri)) {
                    val launchContext = currentActivityOrNull() ?: appContext
                    runCatching {
                        val callbackIntent = Intent(Intent.ACTION_VIEW, parsedUri).apply {
                            setPackage(appContext.packageName)
                            if (launchContext !is Activity) {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        }
                        launchContext.startActivity(callbackIntent)
                    }.onFailure { t ->
                        Log.w(tag, "Failed dispatching Bansify OAuth callback from GeckoView", t)
                    }
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }
                if (externalNavigationHandler.handleExternalNavigationRequest(
                        appContext = appContext,
                        tabId = tabId,
                        managed = managed,
                        targetUriString = targetUri,
                        parsedUri = parsedUri,
                        isDirectNavigation = request.isDirectNavigation,
                        hasUserGesture = request.hasUserGesture,
                        isRedirect = request.isRedirect
                    )
                ) {
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }
                return GeckoResult.fromValue(AllowOrDeny.ALLOW)
            }

            override fun onSubframeLoadRequest(
                session: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest
            ): GeckoResult<AllowOrDeny>? {
                if (!request.hasUserGesture && !request.isRedirect) {
                    return GeckoResult.fromValue(AllowOrDeny.ALLOW)
                }
                val targetUri = request.uri.trim()
                val parsedUri = runCatching { Uri.parse(targetUri) }.getOrNull()
                    ?: return GeckoResult.fromValue(AllowOrDeny.ALLOW)
                val scheme = parsedUri.scheme?.lowercase(Locale.US).orEmpty()
                if (scheme.isBlank() || scheme in SessionSecurityAndPolicy.INTERNAL_GECKO_SCHEMES) {
                    return GeckoResult.fromValue(AllowOrDeny.ALLOW)
                }
                val handled = externalNavigationHandler.handleExternalNavigationRequest(
                    appContext = appContext,
                    tabId = tabId,
                    managed = managed,
                    targetUriString = targetUri,
                    parsedUri = parsedUri,
                    isDirectNavigation = false,
                    hasUserGesture = request.hasUserGesture,
                    isRedirect = request.isRedirect
                )
                return GeckoResult.fromValue(if (handled) AllowOrDeny.DENY else AllowOrDeny.ALLOW)
            }

            override fun onLoadError(
                session: GeckoSession,
                uri: String?,
                error: WebRequestError
            ): GeckoResult<String>? {
                val failedUrl = uri.orEmpty().ifBlank { managed._url.value }
                val isSsl = error.category == WebRequestError.ERROR_CATEGORY_SECURITY
                val message = when (error.category) {
                    WebRequestError.ERROR_CATEGORY_SECURITY ->
                        "Secure connection failed — SSL/TLS certificate is invalid or untrusted"
                    WebRequestError.ERROR_CATEGORY_NETWORK ->
                        "Unable to connect — check your internet connection and try again"
                    WebRequestError.ERROR_CATEGORY_URI ->
                        "Invalid or unreachable web address"
                    WebRequestError.ERROR_CATEGORY_PROXY ->
                        "Proxy server refused the connection"
                    else -> "This page could not be loaded (error ${error.code})"
                }
                callbacksProvider()?.onPageError(tabId, failedUrl, message, isSsl)
                callbacksProvider()?.onDevError(
                    tabId = tabId,
                    isSslError = isSsl,
                    isCrash = false,
                    url = failedUrl,
                    code = "WEB_ERR_${error.code}",
                    description = message,
                    isMainFrame = failedUrl == managed._url.value || uri.isNullOrBlank()
                )
                return GeckoResult.fromValue(null)
            }

            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean
            ) {
                val cleanUrl = url.orEmpty().trim()
                val isAboutBlank = cleanUrl.equals("about:blank", ignoreCase = true)
                val isTransientBlank = cleanUrl.isBlank() ||
                    cleanUrl.startsWith("data:text/html", ignoreCase = true) ||
                    (isAboutBlank &&
                        managed._url.value.isNotBlank() &&
                        !managed._url.value.equals("about:blank", ignoreCase = true))
                if (!isTransientBlank) {
                    val prevOrigin = PasswordCrypto.extractOrigin(managed._url.value)
                    val newOrigin = PasswordCrypto.extractOrigin(cleanUrl)
                    if (prevOrigin != newOrigin) {
                        managed.verifiedSecurityOrigin = ""
                        managed.verifiedSecurityIsSecure = null
                        managed.lastSecurityOrigin = ""
                    }
                    managed.needsRecovery = false
                    managed.isUserStopped = false
                    managed.hasCommittedDocument = !isAboutBlank && cleanUrl != BrowserTab.NEW_TAB_URL
                    managed.committedLocationUrl = if (managed.hasCommittedDocument) cleanUrl else ""
                    if (managed.hasCommittedDocument && managed.restoreAttemptToken != 0L) {
                        managed.receivedRealLoadForToken = managed.restoreAttemptToken
                    }
                    managed._url.value = cleanUrl
                    val nextIsSecure = SessionSecurityAndPolicy.resolveLocationSecurityState(
                        url = cleanUrl,
                        verifiedOrigin = managed.verifiedSecurityOrigin,
                        verifiedIsSecure = managed.verifiedSecurityIsSecure
                    )
                    managed._isSecure.value = nextIsSecure
                    // Dynamically update ETP from user settings & per-site ETP bypasses
                    runCatching {
                        session.settings.useTrackingProtection =
                            GeckoSessionSettingsMapper.shouldUseTrackingProtection(
                                url = cleanUrl,
                                isIncognito = managed.isIncognito,
                                settings = latestSettingsProvider()
                            )
                    }
                    callbacksProvider()?.onLocationChanged(
                        tabId = tabId,
                        url = cleanUrl,
                        canGoBack = managed._canGoBack.value,
                        canGoForward = managed._canGoForward.value,
                        isSecure = nextIsSecure
                    )
                }
            }

            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                managed._canGoBack.value = canGoBack
                callbacksProvider()?.onLocationChanged(
                    tabId = tabId,
                    url = managed._url.value,
                    canGoBack = canGoBack,
                    canGoForward = managed._canGoForward.value,
                    isSecure = managed._isSecure.value
                )
            }

            override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
                managed._canGoForward.value = canGoForward
                callbacksProvider()?.onLocationChanged(
                    tabId = tabId,
                    url = managed._url.value,
                    canGoBack = managed._canGoBack.value,
                    canGoForward = canGoForward,
                    isSecure = managed._isSecure.value
                )
            }

            override fun onNewSession(
                session: GeckoSession,
                uri: String
            ): GeckoResult<GeckoSession>? {
                val trimmedUri = uri.trim()
                if (trimmedUri.isNotBlank() && ExtensionManager.isDirectXpiInstallUrl(trimmedUri)) {
                    ExtensionManager.install(appContext, trimmedUri)
                    return GeckoResult.fromValue(null)
                }
                val parsedUri = trimmedUri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
                if (trimmedUri.isNotBlank() &&
                    externalNavigationHandler.handleExternalNavigationRequest(
                        appContext = appContext,
                        tabId = tabId,
                        managed = managed,
                        targetUriString = trimmedUri,
                        parsedUri = parsedUri,
                        isDirectNavigation = false,
                        hasUserGesture = true,
                        isRedirect = false
                    )
                ) {
                    return GeckoResult.fromValue(null)
                }
                return try {
                    val popupTabId = "gecko_popup_${System.currentTimeMillis()}_${popupCounter.incrementAndGet()}"
                    val currentSettings = latestSettingsProvider()
                    val initialUrl = uri.ifBlank { "about:blank" }
                    val useEtp = GeckoSessionSettingsMapper.shouldUseTrackingProtection(
                        url = initialUrl,
                        isIncognito = managed.isIncognito,
                        settings = currentSettings
                    )
                    val parentContextId = if (!managed.isIncognito) {
                        managed.session.settings.contextId
                    } else {
                        null
                    }
                    val popupSessionSettings = GeckoSessionSettings.Builder()
                        .usePrivateMode(managed.isIncognito)
                        .allowJavascript(currentSettings.javascriptEnabled)
                        .useTrackingProtection(useEtp)
                        .displayMode(GeckoSessionSettings.DISPLAY_MODE_BROWSER)
                        .userAgentMode(managed.session.settings.userAgentMode)
                        .viewportMode(managed.session.settings.viewportMode)
                        .apply {
                            if (!parentContextId.isNullOrBlank()) {
                                contextId(parentContextId)
                            }
                        }
                        .build()
                    // Return an UNOPENED GeckoSession so GeckoView opens and links it to the
                    // opener (preserving window.opener, OAuth postMessage, and dFPI login heuristics).
                    val popupSession = GeckoSession(popupSessionSettings)
                    val popupManaged = ManagedGeckoSession(
                        tabId = popupTabId,
                        isIncognito = managed.isIncognito,
                        session = popupSession
                    ).apply {
                        awaitingExternalOpen = true
                        _url.value = initialUrl
                        _isLoading.value = true
                        if (initialUrl != "about:blank") {
                            _isSecure.value = initialUrl.startsWith("https://", ignoreCase = true) ||
                                initialUrl.startsWith("moz-extension://", ignoreCase = true)
                        }
                    }
                    synchronized(lock) {
                        evictLruBackgroundSessionIfNeeded(popupTabId)
                        wireAllDelegates(appContext, popupManaged)
                        managedSessions[popupTabId] = popupManaged
                    }
                    ExtensionActionController.attachSessionDelegates(popupManaged)
                    callbacksProvider()?.onPopupTabCreated(
                        tabId = popupTabId,
                        url = initialUrl,
                        isIncognito = managed.isIncognito,
                        openerTabId = tabId
                    )
                    GeckoResult.fromValue(popupSession)
                } catch (t: Throwable) {
                    if (t is CancellationException || t is VirtualMachineError) throw t
                    Log.w(tag, "Failed to create linked popup GeckoSession for uri=$uri", t)
                    if (uri.isNotBlank()) {
                        callbacksProvider()?.onOpenNewTabRequest(uri, managed.isIncognito)
                    }
                    GeckoResult.fromValue(null)
                }
            }
        }
    }
}
