package com.bansify.browser.browser.gecko.session

import android.net.Uri
import com.bansify.browser.browser.GeckoEngineController
import com.bansify.browser.browser.gecko.GeckoContextMenuBridge
import com.bansify.browser.browser.gecko.GeckoFaviconFetcher
import com.bansify.browser.browser.gecko.GeckoJsBridge
import com.bansify.browser.browser.gecko.GeckoSessionRegistry.ManagedGeckoSession
import com.bansify.browser.browser.gecko.GeckoSessionRegistry.SessionCallbacks
import com.bansify.browser.browser.gecko.GeckoSessionSettingsMapper
import com.bansify.browser.browser.gecko.GeckoTranslationController
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.PasswordCrypto
import com.bansify.browser.data.SitePermission
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.TranslationsController

/**
 * Binds `contentBlockingDelegate`, `permissionDelegate`, and `progressDelegate`
 * onto a [ManagedGeckoSession].
 */
internal class GeckoPermissionsAndProgressBinder(
    private val callbacksProvider: () -> SessionCallbacks?,
    private val latestSettingsProvider: () -> BrowserSettings
) {
    fun bind(managed: ManagedGeckoSession) {
        val tabId = managed.tabId
        val session = managed.session

        session.contentBlockingDelegate = object : ContentBlocking.Delegate {
            override fun onContentBlocked(
                session: GeckoSession,
                event: ContentBlocking.BlockEvent
            ) {
                GeckoEngineController.recordNativeGeckoContentBlock(event.antiTrackingCategory)
            }
        }

        session.permissionDelegate = object : GeckoSession.PermissionDelegate {
            override fun onAndroidPermissionsRequest(
                session: GeckoSession,
                permissions: Array<out String>?,
                callback: GeckoSession.PermissionDelegate.Callback
            ) {
                val permList = permissions?.filter { it.isNotBlank() }.orEmpty()
                if (permList.isEmpty()) {
                    callback.grant()
                    return
                }
                GeckoContextMenuBridge.requestAndroidPermissions(tabId, permList) { granted ->
                    if (granted) callback.grant() else callback.reject()
                }
            }

            override fun onMediaPermissionRequest(
                session: GeckoSession,
                uri: String,
                video: Array<out GeckoSession.PermissionDelegate.MediaSource>?,
                audio: Array<out GeckoSession.PermissionDelegate.MediaSource>?,
                callback: GeckoSession.PermissionDelegate.MediaCallback
            ) {
                val selectedVideo = video?.firstOrNull()
                val selectedAudio = audio?.firstOrNull()
                val cb = callbacksProvider()
                if ((selectedVideo == null && selectedAudio == null) || cb == null) {
                    callback.reject()
                    return
                }
                val host = runCatching { Uri.parse(uri).host }.getOrNull().orEmpty().ifBlank { uri }
                when {
                    selectedVideo != null && selectedAudio != null -> {
                        cb.onSitePermissionRequest(tabId, host, SitePermission.CAMERA) { camAllowed ->
                            cb.onSitePermissionRequest(tabId, host, SitePermission.MICROPHONE) { micAllowed ->
                                val grantVideo = if (camAllowed) selectedVideo else null
                                val grantAudio = if (micAllowed) selectedAudio else null
                                if (grantVideo != null || grantAudio != null) {
                                    callback.grant(grantVideo, grantAudio)
                                } else {
                                    callback.reject()
                                }
                            }
                        }
                    }
                    selectedVideo != null -> {
                        cb.onSitePermissionRequest(tabId, host, SitePermission.CAMERA) { camAllowed ->
                            if (camAllowed) callback.grant(selectedVideo, null) else callback.reject()
                        }
                    }
                    else -> {
                        cb.onSitePermissionRequest(tabId, host, SitePermission.MICROPHONE) { micAllowed ->
                            if (micAllowed) callback.grant(null, selectedAudio) else callback.reject()
                        }
                    }
                }
            }

            override fun onContentPermissionRequest(
                session: GeckoSession,
                perm: GeckoSession.PermissionDelegate.ContentPermission
            ): GeckoResult<Int>? {
                val sitePerm = when (perm.permission) {
                    GeckoSession.PermissionDelegate.PERMISSION_GEOLOCATION -> SitePermission.LOCATION
                    GeckoSession.PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION -> SitePermission.NOTIFICATIONS
                    GeckoSession.PermissionDelegate.PERMISSION_STORAGE_ACCESS,
                    GeckoSession.PermissionDelegate.PERMISSION_TRACKING,
                    GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE,
                    GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE -> {
                        val decision = GeckoSessionSettingsMapper.resolveContentPermissionValue(
                            permission = perm.permission,
                            pageUri = perm.uri,
                            thirdPartyOrigin = perm.thirdPartyOrigin,
                            privateMode = perm.privateMode || managed.isIncognito,
                            settings = latestSettingsProvider()
                        )
                        return GeckoResult.fromValue(decision)
                    }
                    else -> return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_PROMPT)
                }
                val host = runCatching { Uri.parse(perm.uri).host }.getOrNull().orEmpty().ifBlank { perm.uri }
                val res = GeckoResult<Int>()
                val cb = callbacksProvider()
                if (cb == null) {
                    res.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
                } else {
                    cb.onSitePermissionRequest(tabId, host, sitePerm) { allowed ->
                        res.complete(
                            if (allowed) {
                                GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
                            } else {
                                GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
                            }
                        )
                    }
                }
                return res
            }
        }

        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                managed.awaitingExternalOpen = false
                managed.needsRecovery = false
                managed.isUserStopped = false
                managed.scrollY = 0
                managed._isLoading.value = true
                managed._progress.value = 15
                val cleanUrl = url.trim()
                val isTransientBlank = cleanUrl.isBlank() ||
                    cleanUrl.equals("about:blank", ignoreCase = true) ||
                    cleanUrl.startsWith("data:text/html", ignoreCase = true)
                if (!isTransientBlank) {
                    if (managed.restoreAttemptToken != 0L) {
                        managed.receivedRealLoadForToken = managed.restoreAttemptToken
                    }
                    val prevOrigin = PasswordCrypto.extractOrigin(managed._url.value)
                    val nextOrigin = PasswordCrypto.extractOrigin(cleanUrl)
                    if (prevOrigin != nextOrigin || !managed.hasCommittedDocument) {
                        SessionSecurityAndPolicy.clearVerifiedSecurity(managed, cleanUrl)
                    }
                    managed._url.value = cleanUrl
                    if (!managed.isIncognito) {
                        callbacksProvider()?.onPasswordFieldDetected(tabId, PasswordCrypto.extractOrigin(cleanUrl), false)
                    }
                    callbacksProvider()?.onPageStarted(tabId, cleanUrl)
                } else {
                    // Preserve the existing tab URL during transient about:blank redirects so
                    // the active tab never flips to isNewTab and flashes the Home screen.
                    callbacksProvider()?.onProgressChanged(tabId, 15)
                }
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                val clamped = progress.coerceIn(0, 100)
                managed._progress.value = clamped
                managed._isLoading.value = clamped in 1..99
                callbacksProvider()?.onProgressChanged(tabId, clamped)
            }

            override fun onSecurityChange(
                session: GeckoSession,
                securityInfo: GeckoSession.ProgressDelegate.SecurityInformation
            ) {
                val resolvedSecure = SessionSecurityAndPolicy.resolveSecurityChangeUpdate(
                    currentUrl = managed._url.value,
                    committedUrl = managed.committedLocationUrl,
                    hasCommittedDocument = managed.hasCommittedDocument,
                    secIsSecure = securityInfo.isSecure,
                    secIsException = securityInfo.isException,
                    secSecurityMode = securityInfo.securityMode,
                    secHost = securityInfo.host,
                    secOrigin = securityInfo.origin
                ) ?: return
                val origin = PasswordCrypto.extractOrigin(
                    managed.committedLocationUrl.ifBlank { managed._url.value }
                )
                managed.verifiedSecurityOrigin = origin
                managed.verifiedSecurityIsSecure = resolvedSecure
                managed.lastSecurityOrigin = origin
                managed._isSecure.value = resolvedSecure
                callbacksProvider()?.onSecurityChanged(tabId, resolvedSecure)
            }

            override fun onSessionStateChange(
                session: GeckoSession,
                sessionState: GeckoSession.SessionState
            ) {
                if (!managed.isIncognito && SessionSecurityAndPolicy.isRestorableSessionState(sessionState)) {
                    managed.lastSavedSessionState = sessionState
                    val now = System.currentTimeMillis()
                    if (now - managed.lastPersistedStateTimeMs >= SessionSecurityAndPolicy.STATE_PERSIST_DEBOUNCE_MS) {
                        SessionSecurityAndPolicy.serializeSessionState(sessionState)?.let { serialized ->
                            managed.lastPersistedStateTimeMs = now
                            callbacksProvider()?.onSessionStatePersisted(tabId, serialized)
                        }
                    }
                }
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                managed._isLoading.value = false
                managed._progress.value = 100
                val currentUrl = managed._url.value.trim()
                if (currentUrl.isBlank() || currentUrl.equals("about:blank", ignoreCase = true)) {
                    // Initial about:blank popup/redirect document finished before the target URL arrived;
                    // never overwrite the tab's URL with blank (which would flash the Home page).
                    return
                }
                if (success && !SessionSecurityAndPolicy.isTransientBlankUrl(currentUrl)) {
                    managed.hasCommittedDocument = true
                    if (managed.committedLocationUrl.isBlank()) {
                        managed.committedLocationUrl = currentUrl
                    }
                }
                val currentTitle = managed._title.value
                callbacksProvider()?.onPageFinished(
                    tabId = tabId,
                    url = currentUrl,
                    title = currentTitle,
                    canGoBack = managed._canGoBack.value,
                    canGoForward = managed._canGoForward.value,
                    isSecure = managed._isSecure.value
                )
                GeckoFaviconFetcher.fetchForPage(
                    url = currentUrl,
                    isIncognito = managed.isIncognito,
                    tabId = tabId
                ) { iconBmp ->
                    callbacksProvider()?.onFaviconReceived(tabId, iconBmp)
                }
                val isDesktopMode = session.settings.userAgentMode ==
                    GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                GeckoJsBridge.injectPrivacyDomHardeningIfEnabled(
                    tabId = tabId,
                    isDesktop = isDesktopMode,
                    settings = latestSettingsProvider()
                )
            }
        }

        session.translationsSessionDelegate = object : TranslationsController.SessionTranslation.Delegate {
            override fun onOfferTranslate(session: GeckoSession) {
                callbacksProvider()?.onOfferTranslate(tabId)
            }

            override fun onTranslationStateChange(
                session: GeckoSession,
                translationState: TranslationsController.SessionTranslation.TranslationState?
            ) {
                val raw = translationState ?: return
                val mapped = GeckoTranslationController.mapSessionState(
                    tabId = tabId,
                    pageUrl = managed._url.value,
                    raw = raw
                )
                callbacksProvider()?.onTranslationStateChange(tabId, mapped)
            }
        }
    }
}
