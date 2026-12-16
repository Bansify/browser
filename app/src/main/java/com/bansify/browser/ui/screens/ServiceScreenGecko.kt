package com.bansify.browser.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import androidx.core.net.toUri
import com.bansify.browser.browser.GeckoEngineController
import com.bansify.browser.browser.gecko.GeckoDownloadHelper
import com.bansify.browser.browser.gecko.GeckoPromptBridge
import com.bansify.browser.browser.gecko.GeckoRuntimeProvider
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.ui.gecko.PullRefreshGeckoLayout
import java.net.URI
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.WebRequestError
import org.mozilla.geckoview.WebResponse

/**
 * Result of classifying a navigation URL inside a Bansify Service container.
 */
sealed interface ServiceNavAction {
    /** Host belongs to `bansify.com` / `*.bansify.com` (or internal web scheme) — keep inside container. */
    data object AllowInContainer : ServiceNavAction

    /** Any non-Bansify http(s) host — open in a real browser tab and close the container. */
    data class OpenInBrowserTab(val url: String) : ServiceNavAction

    /** External intent schemes such as `mailto:` and `tel:` — hand off to Android. */
    data class OpenExternalScheme(val uriString: String) : ServiceNavAction
}

/**
 * Pure URL routing classifier for the chrome-less Bansify Services container:
 * - `*.bansify.com` and `bansify.com` stay inside the container.
 * - Any other http(s) host opens in a real browser tab so the user is never trapped.
 * - `mailto:`, `tel:`, and other non-web schemes delegate to the Android system handler.
 */
fun classifyServiceNavigation(rawUrl: String): ServiceNavAction {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty()) return ServiceNavAction.AllowInContainer

    val scheme = trimmed.substringBefore(':', "").lowercase()
    if (scheme == "about" || scheme == "data" || scheme == "blob" || scheme == "javascript") {
        return ServiceNavAction.AllowInContainer
    }
    if (scheme == "mailto" || scheme == "tel") {
        return ServiceNavAction.OpenExternalScheme(trimmed)
    }
    if (scheme != "http" && scheme != "https") {
        return ServiceNavAction.OpenExternalScheme(trimmed)
    }

    val host = extractHostLowercase(trimmed)
    return if (isBansifyServiceHost(host)) {
        ServiceNavAction.AllowInContainer
    } else {
        ServiceNavAction.OpenInBrowserTab(trimmed)
    }
}

/**
 * Returns true strictly for `bansify.com` and its subdomains (`*.bansify.com`).
 */
fun isBansifyServiceHost(host: String?): Boolean {
    val clean = host?.trim()?.lowercase().orEmpty()
    if (clean.isEmpty()) return false
    return clean == "bansify.com" || clean.endsWith(".bansify.com")
}

/**
 * Removes the `embed=1` query parameter when promoting a service page into a regular browser tab
 * so the site restores its normal browser navigation chrome.
 */
fun stripServiceEmbedParam(url: String): String {
    val trimmed = url.trim()
    if (!trimmed.contains("embed=1")) return trimmed
    val hashIndex = trimmed.indexOf('#')
    val fragment = if (hashIndex >= 0) trimmed.substring(hashIndex) else ""
    val withoutFragment = if (hashIndex >= 0) trimmed.substring(0, hashIndex) else trimmed
    val qIndex = withoutFragment.indexOf('?')
    if (qIndex < 0) return trimmed
    val base = withoutFragment.substring(0, qIndex)
    val query = withoutFragment.substring(qIndex + 1)
    val remainingParams = query.split('&').filter { it.isNotEmpty() && it != "embed=1" }
    return if (remainingParams.isEmpty()) {
        base + fragment
    } else {
        "$base?${remainingParams.joinToString("&")}$fragment"
    }
}

private fun extractHostLowercase(url: String): String {
    val fromJavaUri = runCatching { URI(url).host }.getOrNull()
    if (!fromJavaUri.isNullOrBlank()) return fromJavaUri.lowercase()
    val afterScheme = url.substringAfter("://", "")
    val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
    val hostPort = authority.substringAfterLast('@')
    return hostPort.substringBefore(':').trim().lowercase()
}

internal class ServiceGeckoHolder(
    val session: GeckoSession?,
    val initialUrl: String
) {
    @Volatile var scrollY: Int = 0
    @Volatile var canGoBack: Boolean = false
    @Volatile var currentUrl: String = initialUrl
    @Volatile var disposed: Boolean = false
}

internal fun createServiceGeckoHolder(
    context: Context,
    initialUrl: String,
    settings: BrowserSettings,
    onUrlChanged: (String) -> Unit,
    onLoadingStateChange: (isLoading: Boolean, progress: Int) -> Unit,
    onMainFrameError: () -> Unit,
    onOpenInRealTab: (String) -> Unit
): ServiceGeckoHolder {
    val appContext = context.applicationContext
    val runtime = GeckoRuntimeProvider.get(appContext, settings)
    if (runtime == null) {
        onMainFrameError()
        return ServiceGeckoHolder(session = null, initialUrl = initialUrl)
    }

    val sessionSettings = GeckoSessionSettings.Builder()
        .usePrivateMode(false)
        .useTrackingProtection(false)
        .displayMode(GeckoSessionSettings.DISPLAY_MODE_BROWSER)
        .userAgentMode(GeckoSessionSettings.USER_AGENT_MODE_MOBILE)
        .viewportMode(GeckoSessionSettings.VIEWPORT_MODE_MOBILE)
        .build()

    val session = GeckoSession(sessionSettings)
    val holder = ServiceGeckoHolder(session = session, initialUrl = initialUrl)

    session.promptDelegate = GeckoPromptBridge.createDelegate()
    session.scrollDelegate = object : GeckoSession.ScrollDelegate {
        override fun onScrollChanged(session: GeckoSession, scrollX: Int, scrollY: Int) {
            holder.scrollY = scrollY
        }
    }

    session.navigationDelegate = object : GeckoSession.NavigationDelegate {
        override fun onLoadRequest(
            session: GeckoSession,
            request: GeckoSession.NavigationDelegate.LoadRequest
        ): GeckoResult<AllowOrDeny>? {
            val targetUrl = request.uri.trim()
            if (targetUrl.isEmpty()) return GeckoResult.fromValue(AllowOrDeny.ALLOW)
            return when (val action = classifyServiceNavigation(targetUrl)) {
                ServiceNavAction.AllowInContainer -> GeckoResult.fromValue(AllowOrDeny.ALLOW)
                is ServiceNavAction.OpenInBrowserTab -> {
                    onOpenInRealTab(stripServiceEmbedParam(action.url))
                    GeckoResult.fromValue(AllowOrDeny.DENY)
                }
                is ServiceNavAction.OpenExternalScheme -> {
                    launchExternalScheme(appContext, action.uriString, onFallbackUrl = onOpenInRealTab)
                    GeckoResult.fromValue(AllowOrDeny.DENY)
                }
            }
        }

        override fun onNewSession(
            session: GeckoSession,
            uri: String
        ): GeckoResult<GeckoSession>? {
            val trimmed = uri.trim()
            if (trimmed.isNotEmpty() && !trimmed.equals("about:blank", ignoreCase = true)) {
                when (val action = classifyServiceNavigation(trimmed)) {
                    is ServiceNavAction.OpenExternalScheme -> {
                        launchExternalScheme(appContext, action.uriString, onFallbackUrl = onOpenInRealTab)
                    }
                    else -> {
                        onOpenInRealTab(stripServiceEmbedParam(trimmed))
                    }
                }
            }
            return GeckoResult.fromValue(null)
        }

        override fun onLocationChange(
            session: GeckoSession,
            url: String?,
            perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
            hasUserGesture: Boolean
        ) {
            val actualUrl = url.orEmpty().trim()
            if (actualUrl.isNotEmpty() && actualUrl != "about:blank") {
                holder.currentUrl = actualUrl
                onUrlChanged(actualUrl)
            }
        }

        override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
            holder.canGoBack = canGoBack
        }

        override fun onLoadError(
            session: GeckoSession,
            uri: String?,
            error: WebRequestError
        ): GeckoResult<String>? {
            onMainFrameError()
            return GeckoResult.fromValue(null)
        }
    }

    session.progressDelegate = object : GeckoSession.ProgressDelegate {
        override fun onPageStart(session: GeckoSession, url: String) {
            val clean = url.trim()
            if (clean.isNotEmpty() && clean != "about:blank") {
                holder.currentUrl = clean
                onUrlChanged(clean)
            }
            onLoadingStateChange(true, 15)
        }

        override fun onProgressChange(session: GeckoSession, progress: Int) {
            val clamped = progress.coerceIn(0, 100)
            onLoadingStateChange(clamped < 100, clamped)
        }

        override fun onPageStop(session: GeckoSession, success: Boolean) {
            onLoadingStateChange(false, 100)
        }
    }

    session.contentDelegate = object : GeckoSession.ContentDelegate {
        override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
            val downloadUrl = response.uri
            if (!downloadUrl.startsWith("http://", ignoreCase = true) &&
                !downloadUrl.startsWith("https://", ignoreCase = true)
            ) {
                return
            }
            GeckoDownloadHelper.handleExternalResponse(
                context = appContext,
                response = response,
                isIncognito = false,
                isDesktopSite = false,
                notificationsEnabled = settings.downloadNotificationsEnabled,
                askBeforeSaving = false,
                onRequestConfirm = { req -> req.onConfirm(req.suggestedFileName) },
                onDownloadRecorded = { _, _, _, _, _, _ -> }
            )
        }

        override fun onCrash(session: GeckoSession) {
            if (holder.disposed) return
            runCatching {
                val rt = GeckoRuntimeProvider.currentOrNull
                if (rt != null && !session.isOpen) {
                    session.open(rt)
                    session.loadUri(holder.currentUrl.ifBlank { initialUrl })
                } else {
                    onMainFrameError()
                }
            }.onFailure {
                onMainFrameError()
            }
        }

        override fun onKill(session: GeckoSession) {
            if (holder.disposed) return
            runCatching {
                val rt = GeckoRuntimeProvider.currentOrNull
                if (rt != null && !session.isOpen) {
                    session.open(rt)
                    session.loadUri(holder.currentUrl.ifBlank { initialUrl })
                }
            }
        }
    }

    runCatching {
        session.open(runtime)
        session.setActive(true)
        session.loadUri(initialUrl)
    }.onFailure {
        onMainFrameError()
    }

    return holder
}

internal fun attachServiceGeckoView(
    holder: ServiceGeckoHolder,
    layout: PullRefreshGeckoLayout
) {
    val session = holder.session ?: return
    val view = layout.geckoView
    view.layoutParams = ViewGroup.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT
    )
    if (view.session !== session) {
        runCatching {
            val rt = GeckoRuntimeProvider.currentOrNull
            if (!session.isOpen && rt != null) {
                session.open(rt)
                session.loadUri(holder.currentUrl.ifBlank { holder.initialUrl })
            }
            session.setActive(true)
            view.setSession(session)
        }
    }
}

internal fun destroyServiceGeckoHolder(holder: ServiceGeckoHolder, layout: PullRefreshGeckoLayout?) {
    holder.disposed = true
    runCatching {
        layout?.geckoView?.let { gv ->
            if (gv.session === holder.session) {
                gv.releaseSession()
            }
        }
    }
    runCatching {
        holder.session?.setActive(false)
        holder.session?.close()
    }
}

private val BLOCKED_SERVICE_EXTERNAL_SCHEMES = setOf(
    "javascript",
    "file",
    "content",
    "data",
    "blob",
    "about",
    "vbscript"
)

private fun launchExternalScheme(
    context: Context,
    rawUri: String,
    onFallbackUrl: ((String) -> Unit)? = null
) {
    val uri = runCatching { rawUri.toUri() }.getOrNull() ?: return
    val scheme = uri.scheme?.lowercase().orEmpty()
    if (scheme.isBlank() || scheme in BLOCKED_SERVICE_EXTERNAL_SCHEMES) return
    var fallbackUrl: String? = null
    runCatching {
        val intent = if (scheme == "intent") {
            val parsed = Intent.parseUri(rawUri, Intent.URI_INTENT_SCHEME)
            fallbackUrl = parsed.getStringExtra("browser_fallback_url")
                ?.trim()
                ?.takeIf {
                    it.startsWith("http://", ignoreCase = true) ||
                        it.startsWith("https://", ignoreCase = true)
                }
            parsed.component = null
            parsed.selector = null
            parsed.addCategory(Intent.CATEGORY_BROWSABLE)
            parsed.flags = parsed.flags and (
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
                ).inv()
            if (parsed.`package`?.equals(context.packageName, ignoreCase = true) == true) return
            val targetDataScheme = parsed.data?.scheme?.lowercase().orEmpty()
            if (targetDataScheme in BLOCKED_SERVICE_EXTERNAL_SCHEMES) return
            parsed
        } else {
            Intent(Intent.ACTION_VIEW, uri).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
            }
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }.onFailure {
        val safeFallback = fallbackUrl
        if (!safeFallback.isNullOrBlank()) {
            onFallbackUrl?.invoke(safeFallback)
        }
    }
}
