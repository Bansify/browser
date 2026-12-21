package com.bansify.browser.browser.gecko.session

import android.app.Activity
import android.content.Context
import android.net.Uri
import com.bansify.browser.browser.ExternalAppCandidate
import com.bansify.browser.browser.ExternalAppLinkKind
import com.bansify.browser.browser.gecko.GeckoSessionRegistry.ManagedGeckoSession
import com.bansify.browser.browser.gecko.GeckoSessionRegistry.PendingExternalAppRequest
import com.bansify.browser.browser.gecko.GeckoSessionRegistry.SessionCallbacks
import com.bansify.browser.browser.isHttpOrHttpsUrl
import com.bansify.browser.browser.launchResolvedExternalApp
import com.bansify.browser.browser.resolveExternalAppCandidate
import com.bansify.browser.data.ExternalAppLinksMode
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Resolves external app intent/link prompts, mode policies, and temporary per-tab bypass flags
 * for external app links and userscript URLs.
 */
internal class GeckoExternalNavigationHandler(
    private val currentActivityOrNull: () -> Activity?,
    private val callbacksProvider: () -> SessionCallbacks?,
    private val externalAppLinksModeProvider: () -> ExternalAppLinksMode,
    private val loadUrlInTab: (tabId: String, url: String) -> Unit
) {
    private val bypassExternalAppPrompts = ConcurrentHashMap<String, Pair<String, Long>>()
    private val bypassUserscriptPrompts = ConcurrentHashMap<String, Pair<String, Long>>()

    fun recordExternalAppBypass(tabId: String, url: String) {
        if (url.isBlank()) return
        bypassExternalAppPrompts[tabId] = url to (System.currentTimeMillis() + 10_000L)
        loadUrlInTab(tabId, url)
    }

    fun recordUserscriptBypass(tabId: String, url: String) {
        if (url.isBlank()) return
        bypassUserscriptPrompts[tabId] = url to (System.currentTimeMillis() + 10_000L)
        loadUrlInTab(tabId, url)
    }

    fun consumeUserscriptBypassIfMatching(tabId: String, targetUri: String): Boolean {
        val usBypass = bypassUserscriptPrompts[tabId] ?: return false
        val now = System.currentTimeMillis()
        return if (now <= usBypass.second && usBypass.first == targetUri) {
            bypassUserscriptPrompts.remove(tabId)
            true
        } else {
            if (now > usBypass.second) {
                bypassUserscriptPrompts.remove(tabId)
            }
            false
        }
    }

    fun clearTabBypasses(tabId: String) {
        bypassExternalAppPrompts.remove(tabId)
        bypassUserscriptPrompts.remove(tabId)
    }

    fun clearAllBypasses() {
        bypassExternalAppPrompts.clear()
        bypassUserscriptPrompts.clear()
    }

    fun launchExternalCandidateNow(
        context: Context,
        candidate: ExternalAppCandidate,
        onFallbackUrl: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        val launchContext = currentActivityOrNull() ?: context.applicationContext
        launchResolvedExternalApp(
            context = launchContext,
            candidate = candidate,
            onFallbackUrl = onFallbackUrl,
            onError = onError
        )
    }

    fun dispatchExternalCandidateForMode(
        tabId: String,
        appContext: Context,
        candidate: ExternalAppCandidate,
        isIncognito: Boolean,
        mode: ExternalAppLinksMode,
        onStayInBrowser: (String) -> Unit,
        onFallbackUrl: (String) -> Unit,
        onError: (String) -> Unit
    ): Boolean {
        return when (mode) {
            ExternalAppLinksMode.NEVER_OPEN -> {
                if (candidate.kind == ExternalAppLinkKind.APP_LINK) {
                    false
                } else {
                    if (candidate.kind == ExternalAppLinkKind.INTENT_URI && !candidate.fallbackUrl.isNullOrBlank()) {
                        onFallbackUrl(candidate.fallbackUrl)
                    }
                    true
                }
            }
            ExternalAppLinksMode.ALWAYS_OPEN -> {
                launchExternalCandidateNow(
                    context = appContext,
                    candidate = candidate,
                    onFallbackUrl = onFallbackUrl,
                    onError = onError
                )
                true
            }
            ExternalAppLinksMode.ALWAYS_ASK -> {
                val cb = callbacksProvider()
                if (cb != null) {
                    cb.onExternalAppRequest(
                        PendingExternalAppRequest(
                            tabId = tabId,
                            candidate = candidate,
                            isIncognito = isIncognito,
                            stayInBrowserUrl = candidate.fallbackUrl,
                            onStayInBrowser = onStayInBrowser
                        )
                    )
                    true
                } else {
                    launchExternalCandidateNow(
                        context = appContext,
                        candidate = candidate,
                        onFallbackUrl = onFallbackUrl,
                        onError = onError
                    )
                    true
                }
            }
        }
    }

    fun handleExternalNavigationRequest(
        appContext: Context,
        tabId: String,
        managed: ManagedGeckoSession,
        targetUriString: String,
        parsedUri: Uri?,
        isDirectNavigation: Boolean,
        hasUserGesture: Boolean,
        isRedirect: Boolean
    ): Boolean {
        if (parsedUri == null || targetUriString.isBlank()) return false
        val scheme = parsedUri.scheme?.lowercase(Locale.US).orEmpty()
        if (scheme.isBlank()) return false
        val mode = externalAppLinksModeProvider()

        val isWebScheme = scheme in SessionSecurityAndPolicy.INTERNAL_GECKO_SCHEMES
        if (!isWebScheme) {
            val candidate = resolveExternalAppCandidate(
                context = appContext,
                uri = parsedUri,
                allowHttpAppLinks = false
            ) ?: return false
            return dispatchExternalCandidateForMode(
                tabId = tabId,
                appContext = appContext,
                candidate = candidate,
                isIncognito = managed.isIncognito,
                mode = mode,
                onStayInBrowser = { stayUrl ->
                    if (isHttpOrHttpsUrl(stayUrl)) recordExternalAppBypass(tabId, stayUrl)
                },
                onFallbackUrl = { fb -> recordExternalAppBypass(tabId, fb) },
                onError = { msg -> callbacksProvider()?.onExternalUrlError(msg) }
            )
        }

        if (scheme != "http" && scheme != "https") return false

        val bypassEntry = bypassExternalAppPrompts[tabId]
        if (bypassEntry != null) {
            val (bypassUrl, expiresAt) = bypassEntry
            if (System.currentTimeMillis() > expiresAt) {
                bypassExternalAppPrompts.remove(tabId)
            } else if (bypassUrl == targetUriString) {
                bypassExternalAppPrompts.remove(tabId)
                return false
            }
        }

        if (mode == ExternalAppLinksMode.NEVER_OPEN) return false
        if (!SessionSecurityAndPolicy.shouldCheckHttpAppLinksForNavigation(
                currentPageUrl = managed._url.value,
                targetUri = parsedUri,
                isDirectNavigation = isDirectNavigation,
                hasUserGesture = hasUserGesture,
                isRedirect = isRedirect
            )
        ) {
            return false
        }

        val candidate = resolveExternalAppCandidate(
            context = appContext,
            uri = parsedUri,
            allowHttpAppLinks = true
        ) ?: return false

        return dispatchExternalCandidateForMode(
            tabId = tabId,
            appContext = appContext,
            candidate = candidate,
            isIncognito = managed.isIncognito,
            mode = mode,
            onStayInBrowser = { stayUrl ->
                if (isHttpOrHttpsUrl(stayUrl)) recordExternalAppBypass(tabId, stayUrl)
            },
            onFallbackUrl = { fb -> recordExternalAppBypass(tabId, fb) },
            onError = { msg -> callbacksProvider()?.onExternalUrlError(msg) }
        )
    }
}
