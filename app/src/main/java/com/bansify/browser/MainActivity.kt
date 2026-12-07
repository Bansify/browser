package com.bansify.browser

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.bansify.browser.browser.WebViewPool
import com.bansify.browser.data.BansifyOAuth
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.feedback.BansifySounds
import com.bansify.browser.ui.BrowserApp
import com.bansify.browser.ui.BrowserShortcutDispatcher
import com.bansify.browser.ui.tv.TvRemoteInputDispatcher
import com.bansify.browser.viewmodel.*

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
        val fastSettings = com.bansify.browser.data.BrowserPreferences(applicationContext).readFastBootSettings()
        val sysNight = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        val useDarkBoot = when (fastSettings.themeMode) {
            com.bansify.browser.data.ThemeMode.DARK -> true
            com.bansify.browser.data.ThemeMode.LIGHT -> false
            com.bansify.browser.data.ThemeMode.SYSTEM -> sysNight
        }
        window.setBackgroundDrawable(
            android.graphics.drawable.ColorDrawable(
                if (useDarkBoot) 0xFF121118.toInt() else 0xFFF7F5FA.toInt()
            )
        )
        BansifyFeedback.init(applicationContext)
        // Hand the saved WebView state to the pool before the first tab is composed, so a
        // rotation or a process restore keeps scroll position, form input and history.
        WebViewPool.pendingState = savedInstanceState?.getBundle("webview_pool_state")
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            BrowserApp(viewModel = viewModel)
        }
    }

    override fun onResume() {
        super.onResume()
        BansifySounds.isAppInForeground = true
    }

    override fun onPause() {
        BansifySounds.isAppInForeground = false
        // Keep the last visible page as the tab's preview, so the switcher still has a real
        // card after the process is killed in the background.
        WebViewPool.active?.captureThumbnail(viewModel.activeTab.value.id)
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        val poolState = Bundle()
        WebViewPool.active?.saveStateTo(poolState)
        outState.putBundle("webview_pool_state", poolState)
        super.onSaveInstanceState(outState)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        // The OAuth redirect can arrive on a cold start too (the system may have killed us
        // while the consent page was open), so it is checked here rather than only in
        // onNewIntent. Opening it as a tab would silently drop the code.
        if (BansifyOAuth.isCallback(intent?.data)) {
            intent?.data?.let { viewModel.handleBansifyAuthCallback(it) }
            return
        }
        if (intent?.action == Intent.ACTION_VIEW) {
            val url = intent.dataString
            val isStandaloneApp = intent.getBooleanExtra("com.bansify.browser.EXTRA_STANDALONE_WEBAPP", false)
            viewModel.setStandaloneWebAppMode(isStandaloneApp)
            if (!url.isNullOrBlank()) {
                if (viewModel.settings.value.openExternalLinksInNewTab) {
                    viewModel.createNewTab(url = url, isIncognito = false)
                } else {
                    viewModel.openUrlInActiveTab(url)
                }
            }
        }
    }
}
