package com.bansify.browser.browser.gecko.session

import android.content.Context
import android.util.Log
import com.bansify.browser.browser.gecko.ExtensionActionController
import com.bansify.browser.browser.gecko.GeckoRuntimeProvider
import com.bansify.browser.browser.gecko.GeckoSessionRegistry.ManagedGeckoSession
import com.bansify.browser.browser.gecko.GeckoSessionSettingsMapper
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.GeckoEtpLevel
import com.bansify.browser.data.UserAgentPreset
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings

/**
 * Constructs and opens [ManagedGeckoSession] instances for regular tabs and extension-created
 * tabs while applying profile context IDs, ETP, and desktop/user-agent configuration.
 */
internal class GeckoSessionFactory(
    private val tag: String,
    private val lock: Any,
    private val managedSessions: ConcurrentHashMap<String, ManagedGeckoSession>,
    private val popupCounter: AtomicInteger,
    private val statePersistenceHelper: GeckoStatePersistenceHelper,
    private val recoveryHelper: GeckoSessionRecoveryHelper,
    private val wireDelegates: (Context, ManagedGeckoSession) -> Unit,
    private val hibernateIdleBackgroundTabs: (String?) -> Unit,
    private val evictLruBackgroundSessionIfNeeded: (String) -> Unit,
    private val currentLiveSessionCapacity: () -> Int,
    private val loadUrl: (String, String, BrowserSettings?) -> Unit
) {
    fun createSessionForExtensionTab(
        appContext: Context,
        initialUrl: String,
        isIncognito: Boolean,
        settings: BrowserSettings,
        profileId: String,
        defaultDesktopSite: Boolean = settings.defaultDesktopSite
    ): Pair<String, GeckoSession>? {
        GeckoRuntimeProvider.get(appContext, settings) ?: return null
        return try {
            val tabId = "gecko_ext_${System.currentTimeMillis()}_${popupCounter.incrementAndGet()}"
            val cleanUrl = initialUrl.trim().ifBlank { "about:blank" }
            val expectedContextId = GeckoSessionSettingsMapper.resolveSessionContextId(profileId, isIncognito)
            val sessionSettings = GeckoSessionSettings.Builder()
                .usePrivateMode(isIncognito)
                .allowJavascript(settings.javascriptEnabled)
                .useTrackingProtection(settings.geckoEtpLevel != GeckoEtpLevel.OFF)
                .displayMode(GeckoSessionSettings.DISPLAY_MODE_BROWSER)
                .userAgentMode(
                    if (defaultDesktopSite) {
                        GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                    } else {
                        GeckoSessionSettings.USER_AGENT_MODE_MOBILE
                    }
                )
                .viewportMode(
                    if (defaultDesktopSite) {
                        GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
                    } else {
                        GeckoSessionSettings.VIEWPORT_MODE_MOBILE
                    }
                )
                .apply {
                    if (!expectedContextId.isNullOrBlank()) {
                        contextId(expectedContextId)
                    }
                }
                .build()
            val session = GeckoSession(sessionSettings)
            val managed = ManagedGeckoSession(
                tabId = tabId,
                isIncognito = isIncognito,
                session = session
            ).apply {
                awaitingExternalOpen = true
                _url.value = cleanUrl
                _isLoading.value = true
                _isSecure.value = cleanUrl.startsWith("https://", ignoreCase = true) ||
                    cleanUrl.startsWith("moz-extension://", ignoreCase = true) ||
                    cleanUrl.startsWith("about:", ignoreCase = true)
            }
            synchronized(lock) {
                hibernateIdleBackgroundTabs(tabId)
                evictLruBackgroundSessionIfNeeded(tabId)
                wireDelegates(appContext, managed)
                managedSessions[tabId] = managed
            }
            ExtensionActionController.attachSessionDelegates(managed)
            tabId to session
        } catch (t: Throwable) {
            if (t is CancellationException || t is VirtualMachineError) throw t
            Log.e(tag, "Failed to create GeckoSession for extension tab url=$initialUrl", t)
            null
        }
    }

    fun createAndOpenTabSession(
        appContext: Context,
        runtime: GeckoRuntime,
        tab: BrowserTab,
        settings: BrowserSettings,
        expectedContextId: String?,
        autoLoadInitialUrl: Boolean
    ): ManagedGeckoSession? {
        return try {
            val useEtp = GeckoSessionSettingsMapper.shouldUseTrackingProtectionForTab(tab, settings)
            val wantDesktop = tab.isDesktopSite ||
                tab.userAgentPreset == UserAgentPreset.DESKTOP_CHROME ||
                tab.userAgentPreset == UserAgentPreset.DESKTOP_FIREFOX
            val uaOverride = GeckoSessionSettingsMapper.resolveUserAgentOverride(tab)
            val sessionSettings = GeckoSessionSettings.Builder()
                .usePrivateMode(tab.isIncognito)
                .allowJavascript(settings.javascriptEnabled)
                .useTrackingProtection(useEtp)
                .displayMode(GeckoSessionSettings.DISPLAY_MODE_BROWSER)
                .userAgentMode(
                    if (wantDesktop) {
                        GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                    } else {
                        GeckoSessionSettings.USER_AGENT_MODE_MOBILE
                    }
                )
                .viewportMode(
                    if (wantDesktop) {
                        GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
                    } else {
                        GeckoSessionSettings.VIEWPORT_MODE_MOBILE
                    }
                )
                .apply {
                    if (!expectedContextId.isNullOrBlank()) {
                        contextId(expectedContextId)
                    }
                    if (!uaOverride.isNullOrBlank()) {
                        userAgentOverride(uaOverride)
                    }
                }
                .build()

            val geckoSession = GeckoSession(sessionSettings)
            val managed = ManagedGeckoSession(
                tabId = tab.id,
                isIncognito = tab.isIncognito,
                session = geckoSession
            )
            wireDelegates(appContext, managed)
            geckoSession.open(runtime)
            managedSessions[tab.id] = managed
            ExtensionActionController.attachSessionDelegates(managed)

            val savedState = if (!tab.isIncognito) {
                statePersistenceHelper.consumeRestorablePendingState(tab.id)
            } else {
                statePersistenceHelper.removePendingState(tab.id)
                null
            }
            if (autoLoadInitialUrl && SessionSecurityAndPolicy.isRestorableSessionState(savedState)) {
                managed.lastSavedSessionState = savedState
                recoveryHelper.restoreOrReloadSessionContent(managed, tab.url)
            } else if (autoLoadInitialUrl && !tab.isNewTab) {
                loadUrl(tab.id, tab.url, settings)
            }
            Log.i(tag, "Created real GeckoSession for tab=${tab.id} (incognito=${tab.isIncognito}, live=${managedSessions.size}/${currentLiveSessionCapacity()})")
            managed
        } catch (t: Throwable) {
            if (t is CancellationException || t is VirtualMachineError) throw t
            Log.e(tag, "Failed to create GeckoSession for tab=${tab.id}", t)
            null
        }
    }
}
