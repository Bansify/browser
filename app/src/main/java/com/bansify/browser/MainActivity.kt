package com.bansify.browser

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import com.bansify.browser.browser.BansifyCrashGuardian
import com.bansify.browser.browser.WebViewPool
import com.bansify.browser.data.BansifyOAuth
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.feedback.BansifySounds
import com.bansify.browser.ui.BrowserApp
import com.bansify.browser.ui.BrowserShortcutDispatcher
import com.bansify.browser.ui.tv.TvRemoteInputDispatcher
import com.bansify.browser.viewmodel.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: BrowserViewModel by viewModels()

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val hasModifier = event.isCtrlPressed || event.isAltPressed || event.isMetaPressed
        if (hasModifier && BrowserShortcutDispatcher.activeHandler?.invoke(event) == true) {
            return true
        }
        if (TvRemoteInputDispatcher.activeHandler?.invoke(event) == true) {
            return true
        }
        if (BrowserShortcutDispatcher.activeHandler?.invoke(event) == true) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching { BansifyCrashGuardian.install(applicationContext) }
        runCatching {
            val bootCache = applicationContext.getSharedPreferences("bansify_boot_cache", MODE_PRIVATE)
            val cachedTheme = runCatching { bootCache.getString("theme_mode", null) }.getOrNull()
                ?.let { runCatching { com.bansify.browser.data.ThemeMode.valueOf(it) }.getOrNull() }
                ?: com.bansify.browser.data.ThemeMode.SYSTEM
            val sysNight = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
            val useDarkBoot = when (cachedTheme) {
                com.bansify.browser.data.ThemeMode.DARK -> true
                com.bansify.browser.data.ThemeMode.LIGHT -> false
                com.bansify.browser.data.ThemeMode.SYSTEM -> sysNight
            }
            window.setBackgroundDrawable(
                android.graphics.drawable.ColorDrawable(
                    if (useDarkBoot) 0xFF121118.toInt() else 0xFFF7F5FA.toInt()
                )
            )
        }
        runCatching { BansifyFeedback.init(applicationContext) }
        if (BuildConfig.HAS_GECKOVIEW) {
            runCatching {
                com.bansify.browser.browser.gecko.ExtensionManager.initCachedCount(applicationContext)
            }
        }
        val exitRecovery = runCatching {
            com.bansify.browser.browser.ExitDataCleaner.runActivityLaunchCleanupIfNeeded(
                context = applicationContext,
                isFreshLaunch = savedInstanceState == null
            )
        }.getOrDefault(com.bansify.browser.browser.ExitDataCleaner.ExitCleanupResult())

        // Hand the saved WebView and GeckoView states before the first tab is composed, so a
        // rotation or a process restore keeps scroll position, form input and history.
        // Skip restoring stale page state if Clear Data on Exit wiped tabs during startup recovery.
        runCatching {
            if (!BansifyCrashGuardian.isSafeRecoveryBoot && !exitRecovery.clearedTabs) {
                WebViewPool.pendingState = savedInstanceState?.getBundle("webview_pool_state")
                if (BuildConfig.HAS_GECKOVIEW) {
                    com.bansify.browser.browser.gecko.GeckoSessionRegistry.restorePendingStatesFrom(
                        savedInstanceState?.getBundle("gecko_session_state")
                    )
                }
            }
        }
        runCatching { enableEdgeToEdge() }
        handleIncomingIntent(intent)

        lifecycleScope.launch {
            delay(3_500L)
            BansifyCrashGuardian.onAppBootHealthy(applicationContext)
        }

        setContent {
            BrowserApp(viewModel = viewModel)
        }
    }

    override fun onStart() {
        super.onStart()
        runCatching {
            com.bansify.browser.browser.ExitDataCleaner.registerLiveInMemoryClear { clearHistory, clearTabs ->
                viewModel.onExitDataCleared(clearHistory = clearHistory, clearTabs = clearTabs)
            }
            com.bansify.browser.browser.ExitDataCleaner.markSessionActive(applicationContext)
        }
    }

    override fun onResume() {
        super.onResume()
        BansifySounds.isAppInForeground = true
        val activeId = viewModel.activeTabId.value
        runCatching { WebViewPool.active?.onActivityResumed(activeId) }
        if (BuildConfig.HAS_GECKOVIEW) {
            runCatching {
                com.bansify.browser.browser.gecko.GeckoSessionRegistry.onActivityResumed(activeId)
            }
        }
        runCatching { viewModel.onActivityResumed() }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        runCatching {
            val currentSettings = viewModel.settings.value
            if (currentSettings.pipVideoEnabled &&
                viewModel.activeNativeVideoPlayer.value != null &&
                android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O
            ) {
                val params = android.app.PictureInPictureParams.Builder()
                    .setAspectRatio(android.util.Rational(16, 9))
                    .build()
                enterPictureInPictureMode(params)
            }
        }
    }

    override fun onPause() {
        BansifySounds.isAppInForeground = false
        val currentTab = viewModel.activeTab.value
        val currentSettings = viewModel.settings.value
        // Keep the last visible page as the tab's preview, so the switcher still has a real
        // card after the process is killed in the background.
        runCatching {
            if (!currentTab.isNewTab && !com.bansify.browser.browser.ExitDataCleaner.isExiting) {
                if (BuildConfig.HAS_GECKOVIEW &&
                    currentTab.effectiveEngine(currentSettings) == com.bansify.browser.data.BrowserEngine.GECKOVIEW
                ) {
                    com.bansify.browser.browser.gecko.GeckoSessionRegistry.captureThumbnailAsync(currentTab.id) { bmp ->
                        viewModel.onThumbnailCaptured(currentTab.id, bmp)
                    }
                } else {
                    WebViewPool.active?.captureThumbnail(currentTab.id)
                }
            }
        }
        val allowBgMedia = currentSettings.backgroundMediaPlaybackEnabled
        runCatching { WebViewPool.active?.onActivityPaused(currentTab.id, allowBgMedia) }
        if (BuildConfig.HAS_GECKOVIEW) {
            runCatching {
                com.bansify.browser.browser.gecko.GeckoSessionRegistry.onActivityPaused(currentTab.id, allowBgMedia)
            }
        }
        runCatching { android.webkit.CookieManager.getInstance().flush() }
        super.onPause()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            runCatching { viewModel.lockIncognitoTabsIfEnabled() }
        }
    }

    override fun onDestroy() {
        if (isFinishing && !isChangingConfigurations) {
            runCatching {
                if (com.bansify.browser.browser.ExitDataCleaner.isClearOnExitEnabled(applicationContext)) {
                    com.bansify.browser.browser.ExitDataCleaner.performExitCleanupBlocking(
                        context = applicationContext,
                        onInMemoryClear = { clearHistory, clearTabs ->
                            viewModel.onExitDataCleared(clearHistory = clearHistory, clearTabs = clearTabs)
                        }
                    )
                    applicationContext.stopService(
                        Intent(applicationContext, com.bansify.browser.browser.ExitCleanupService::class.java)
                    )
                }
            }
        }
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        runCatching {
            val poolState = Bundle()
            WebViewPool.active?.saveStateTo(poolState, activeTabId = viewModel.activeTabId.value)
            if (!poolState.isEmpty) {
                outState.putBundle("webview_pool_state", poolState)
            }
        }
        if (BuildConfig.HAS_GECKOVIEW) {
            runCatching {
                val geckoState = Bundle()
                com.bansify.browser.browser.gecko.GeckoSessionRegistry.saveStateTo(
                    outState = geckoState,
                    activeTabId = viewModel.activeTabId.value
                )
                if (!geckoState.isEmpty) {
                    outState.putBundle("gecko_session_state", geckoState)
                }
            }
        }
        super.onSaveInstanceState(outState)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        runCatching {
            // The OAuth redirect can arrive on a cold start too (the system may have killed us
            // while the consent page was open), so it is checked here rather than only in
            // onNewIntent. Opening it as a tab would silently drop the code.
            if (BansifyOAuth.isCallback(intent?.data)) {
                intent?.data?.let { viewModel.handleBansifyAuthCallback(it) }
                return
            }
            if (intent?.action == Intent.ACTION_VIEW) {
                val rawUrl = intent.dataString?.trim().orEmpty()
                val scheme = intent.data?.scheme?.lowercase().orEmpty()
                val isAllowedWebUrl = (scheme == "http" || scheme == "https") &&
                    rawUrl.isNotBlank() &&
                    rawUrl.length <= 8_192
                if (!isAllowedWebUrl) {
                    viewModel.setStandaloneWebAppMode(false)
                    return
                }
                val isStandaloneApp = runCatching {
                    com.bansify.browser.ui.isAuthorizedStandaloneWebAppIntent(
                        context = applicationContext,
                        intent = intent,
                        url = rawUrl
                    )
                }.getOrDefault(false)
                viewModel.setStandaloneWebAppMode(isStandaloneApp)
                if (viewModel.settings.value.openExternalLinksInNewTab) {
                    viewModel.createNewTab(url = rawUrl, isIncognito = false)
                } else {
                    viewModel.openUrlInActiveTab(rawUrl)
                }
            }
        }
    }
}
