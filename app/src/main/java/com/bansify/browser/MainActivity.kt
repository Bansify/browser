package com.bansify.browser

import android.app.PendingIntent
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import com.bansify.browser.browser.BansifyCrashGuardian
import com.bansify.browser.browser.ExitCleanupService
import com.bansify.browser.browser.ExitDataCleaner
import com.bansify.browser.browser.WebNotificationManager
import com.bansify.browser.browser.gecko.ExtensionManager
import com.bansify.browser.browser.gecko.GeckoActivityDelegateBridge
import com.bansify.browser.browser.gecko.GeckoMouseInputCompat
import com.bansify.browser.browser.gecko.GeckoRuntimeProvider
import com.bansify.browser.browser.gecko.GeckoSessionRegistry
import com.bansify.browser.browser.gecko.PasskeyErrorKind
import com.bansify.browser.browser.gecko.PasskeyVaultBridge
import com.bansify.browser.data.BansifyOAuth
import com.bansify.browser.data.BrowserOverlay
import com.bansify.browser.data.SettingsSubScreen
import com.bansify.browser.data.ThemeMode
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.feedback.BansifySounds
import com.bansify.browser.ui.BrowserApp
import com.bansify.browser.ui.BrowserShortcutDispatcher
import com.bansify.browser.ui.components.activeNativeVideoKeyHandler
import com.bansify.browser.ui.isAuthorizedStandaloneWebAppIntent
import com.bansify.browser.ui.tv.TvRemoteInputDispatcher
import com.bansify.browser.viewmodel.*
import com.bansify.browser.widget.BansifySearchWidgetProvider
import java.util.ArrayDeque
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity(), GeckoActivityDelegateBridge.Host {

    private val viewModel: BrowserViewModel by viewModels()
    private val inFlightGeckoRequestIds = ArrayDeque<Int>()

    private val geckoPendingIntentLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val requestId = synchronized(inFlightGeckoRequestIds) {
            inFlightGeckoRequestIds.pollFirst()
        } ?: return@registerForActivityResult
        GeckoActivityDelegateBridge.onPendingIntentResult(
            requestId = requestId,
            resultCode = result.resultCode,
            data = result.data
        )
    }

    override fun launchGeckoPendingIntent(requestId: Int, pendingIntent: PendingIntent) {
        runOnUiThread {
            synchronized(inFlightGeckoRequestIds) {
                inFlightGeckoRequestIds.addLast(requestId)
            }
            runCatching {
                geckoPendingIntentLauncher.launch(
                    IntentSenderRequest.Builder(pendingIntent).build()
                )
            }.onFailure { err ->
                synchronized(inFlightGeckoRequestIds) {
                    inFlightGeckoRequestIds.remove(requestId)
                }
                GeckoActivityDelegateBridge.onPendingIntentLaunchFailed(requestId, err)
            }
        }
    }

    override fun onPasskeyCeremonyError(kind: PasskeyErrorKind, message: String) {
        if (kind.isBenignCancel) return
        val localized = runCatching {
            GeckoActivityDelegateBridge.resolveMessage(this, kind)
        }.getOrDefault(message)
        runOnUiThread {
            viewModel.showSnackbar(message = localized, durationLong = true)
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (activeNativeVideoKeyHandler?.invoke(event) == true) {
            return true
        }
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

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (GeckoMouseInputCompat.shouldDismissTvPointerOnMotionEvent(
                deviceId = event.deviceId,
                isMouseSource = event.isFromSource(InputDevice.SOURCE_MOUSE),
                actionMasked = event.actionMasked
            )
        ) {
            TvRemoteInputDispatcher.onHardwareMouseActivity?.invoke()
        }
        return super.dispatchGenericMotionEvent(event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                window.decorView.isForceDarkAllowed = false
            }
        }
        runCatching { BansifyCrashGuardian.install(applicationContext) }
        runCatching {
            val bootCache = applicationContext.getSharedPreferences("bansify_boot_cache", MODE_PRIVATE)
            val cachedTheme = runCatching { bootCache.getString("theme_mode", null) }.getOrNull()
                ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM
            val sysNight = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
            val useDarkBoot = when (cachedTheme) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> sysNight
            }
            window.setBackgroundDrawable(
                android.graphics.drawable.ColorDrawable(
                    if (useDarkBoot) 0xFF121118.toInt() else 0xFFF7F5FA.toInt()
                )
            )
        }
        runCatching { BansifyFeedback.init(applicationContext) }
        runCatching {
            ExtensionManager.initCachedCount(applicationContext)
        }
        val exitRecovery = runCatching {
            ExitDataCleaner.runActivityLaunchCleanupIfNeeded(
                context = applicationContext,
                isFreshLaunch = savedInstanceState == null
            )
        }.getOrDefault(ExitDataCleaner.ExitCleanupResult())

        // Hand the saved GeckoView states before the first tab is composed, so a
        // rotation or a process restore keeps scroll position, form input and history.
        // Skip restoring stale page state if Clear Data on Exit wiped tabs during startup recovery.
        runCatching {
            if (!BansifyCrashGuardian.isSafeRecoveryBoot && !exitRecovery.clearedTabs) {
                GeckoSessionRegistry.restorePendingStatesFrom(
                    savedInstanceState?.getBundle("gecko_session_state")
                )
            }
        }
        runCatching { enableEdgeToEdge() }
        handleIncomingIntent(intent)

        lifecycleScope.launch {
            delay(250L)
            val skipEagerPrewarm = GeckoRuntimeProvider.shouldSkipEagerPrewarm(applicationContext)
            if (!skipEagerPrewarm &&
                !BansifyCrashGuardian.isSafeRecoveryBoot &&
                !BansifyCrashGuardian.isCrashRecoveryProcess(applicationContext)
            ) {
                runCatching {
                    val fastSettings = viewModel.preferences.readFastBootSettings()
                    GeckoRuntimeProvider
                        .prewarmIfNeeded(applicationContext, fastSettings)
                }
            }
            delay(1_150L)
            if (!skipEagerPrewarm && !BansifyCrashGuardian.isSafeRecoveryBoot) {
                runCatching {
                    ExtensionManager
                        .scheduleDefaultExtensionsWarmup(applicationContext)
                }
            }
            delay(2_100L)
            BansifyCrashGuardian.onAppBootHealthy(applicationContext)
        }

        setContent {
            BrowserApp(viewModel = viewModel)
        }
    }

    override fun onStart() {
        super.onStart()
        runCatching {
            GeckoActivityDelegateBridge.attach(this)
            GeckoSessionRegistry.bindActivity(this)
            ExitDataCleaner.registerLiveInMemoryClear { clearHistory, clearTabs ->
                viewModel.onExitDataCleared(clearHistory = clearHistory, clearTabs = clearTabs)
            }
            ExitDataCleaner.markSessionActive(applicationContext)
        }
    }

    override fun onResume() {
        super.onResume()
        BansifySounds.isAppInForeground = true
        val activeId = viewModel.activeTabId.value
        runCatching {
            GeckoActivityDelegateBridge.attach(this)
            PasskeyVaultBridge.pushStateToBridge()
            GeckoSessionRegistry.bindActivity(this)
            GeckoSessionRegistry.onActivityResumed(activeId)
        }
        runCatching { viewModel.onAppResumedForLock() }
        runCatching { viewModel.onActivityResumed() }
        runCatching { viewModel.startUsageTracking() }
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
            if (!currentTab.isNewTab && !ExitDataCleaner.isExiting) {
                GeckoSessionRegistry.captureThumbnailAsync(currentTab.id) { bmp ->
                    viewModel.onThumbnailCaptured(currentTab.id, bmp)
                }
            }
        }
        val allowBgMedia = currentSettings.backgroundMediaPlaybackEnabled &&
            !(viewModel.performanceConfig.value.pauseHeavyBackgroundMedia && viewModel.isEffectiveLiteModeActive())
        runCatching { viewModel.pauseUsageTracking() }
        runCatching {
            GeckoSessionRegistry.onActivityPaused(currentTab.id, allowBgMedia)
        }
        super.onPause()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            runCatching { GeckoSessionRegistry.onActivityStopped() }
            runCatching { ExitDataCleaner.markSessionBackgrounded() }
            runCatching { viewModel.onAppBackgrounded() }
            runCatching { viewModel.lockIncognitoTabsIfEnabled() }
        }
    }

    override fun onDestroy() {
        runCatching { GeckoActivityDelegateBridge.detach(this) }
        runCatching { GeckoSessionRegistry.unbindActivity(this) }
        if (isFinishing && !isChangingConfigurations) {
            runCatching {
                if (ExitDataCleaner.isClearOnExitEnabled(applicationContext)) {
                    ExitDataCleaner.performExitCleanupBlocking(
                        context = applicationContext,
                        onInMemoryClear = { clearHistory, clearTabs ->
                            viewModel.onExitDataCleared(clearHistory = clearHistory, clearTabs = clearTabs)
                        }
                    )
                    applicationContext.stopService(
                        Intent(applicationContext, ExitCleanupService::class.java)
                    )
                }
            }
        }
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        runCatching {
            val geckoState = Bundle()
            GeckoSessionRegistry.saveStateTo(
                outState = geckoState,
                activeTabId = viewModel.activeTabId.value
            )
            if (!geckoState.isEmpty) {
                outState.putBundle("gecko_session_state", geckoState)
            }
        }
        super.onSaveInstanceState(outState)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                window.decorView.isForceDarkAllowed = false
            }
        }
        runCatching {
            GeckoRuntimeProvider.onConfigurationChanged(newConfig)
        }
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
            val widgetAction = intent?.getStringExtra(BansifySearchWidgetProvider.EXTRA_WIDGET_ACTION)
            if (!widgetAction.isNullOrBlank()) {
                intent.removeExtra(BansifySearchWidgetProvider.EXTRA_WIDGET_ACTION)
                when (widgetAction) {
                    BansifySearchWidgetProvider.ACTION_SEARCH -> {
                        viewModel.openOverlay(BrowserOverlay.Omnibox(initialQuery = ""))
                        return
                    }
                    BansifySearchWidgetProvider.ACTION_VOICE -> {
                        viewModel.requestWidgetVoiceSearch()
                        return
                    }
                    BansifySearchWidgetProvider.ACTION_INCOGNITO -> {
                        viewModel.createNewTab(isIncognito = true)
                        return
                    }
                }
            }
            when (intent?.action) {
                WebNotificationManager.ACTION_OPEN_WEB_NOTIFICATION -> {
                    val key = intent.getStringExtra(
                        WebNotificationManager.EXTRA_NOTIF_KEY
                    )
                    val sourceUrl = intent.getStringExtra(
                        WebNotificationManager.EXTRA_SOURCE_URL
                    )
                    WebNotificationManager.handleNotificationClicked(key)
                    viewModel.focusOrOpenUrlFromNotification(sourceUrl)
                    return
                }
                WebNotificationManager.ACTION_OPEN_NOTIFICATION_SETTINGS -> {
                    viewModel.openOverlay(
                        BrowserOverlay.Settings(
                            SettingsSubScreen.NOTIFICATIONS
                        )
                    )
                    return
                }
                WebNotificationManager.ACTION_OPEN_UPDATE_SHEET -> {
                    viewModel.openUpdateSheet()
                    return
                }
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
                    isAuthorizedStandaloneWebAppIntent(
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
