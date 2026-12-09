package com.bansify.browser.ui.gecko

import android.view.ViewGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.bansify.browser.browser.gecko.GeckoRuntimeProvider
import com.bansify.browser.browser.gecko.GeckoSessionRegistry
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import org.mozilla.geckoview.GeckoView

/**
 * Isolated Jetpack Compose host for real Mozilla [GeckoView] rendering (Phase 2.3 + Phase 5.4).
 *
 * - Attaches the tab's [GeckoSessionRegistry.ManagedGeckoSession] to an Android [GeckoView].
 * - Calls `session.setActive(true)` while attached and `session.setActive(false)` + `releaseSession()`
 *   when the tab is hidden or disposed to pause background rendering and conserve memory/battery.
 * - Shows a non-blocking status pill during first-time `GeckoRuntime` warm-up.
 */
@Composable
fun GeckoViewContainer(
    activeTab: BrowserTab,
    settings: BrowserSettings,
    modifier: Modifier = Modifier,
    onFallbackToWebView: @Composable () -> Unit = {}
) {
    val context = LocalContext.current
    val runtimeStatus by GeckoRuntimeProvider.status.collectAsState()

    val managedSession = remember(activeTab.id, activeTab.isIncognito, activeTab.isDesktopSite, settings.geckoEtpLevel) {
        GeckoSessionRegistry.getOrCreate(
            context = context,
            tab = activeTab,
            settings = settings
        )
    }

    if (managedSession == null) {
        onFallbackToWebView()
        return
    }

    DisposableEffect(activeTab.id, managedSession) {
        runCatching { managedSession.session.setActive(true) }
        onDispose {
            runCatching { managedSession.attachedView?.releaseSession() }
            managedSession.attachedView = null
            runCatching { managedSession.session.setActive(false) }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                GeckoView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    isFocusable = true
                    isFocusableInTouchMode = true
                }
            },
            update = { view ->
                if (view.session !== managedSession.session) {
                    runCatching {
                        view.releaseSession()
                        managedSession.session.setActive(true)
                        view.setSession(managedSession.session)
                        managedSession.attachedView = view
                    }
                } else {
                    managedSession.attachedView = view
                }
            },
            onRelease = { view ->
                if (managedSession.attachedView === view) {
                    managedSession.attachedView = null
                }
                runCatching {
                    view.releaseSession()
                    managedSession.session.setActive(false)
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .testTag("geckoview_tab_container_${activeTab.id}")
        )

        if (runtimeStatus == GeckoRuntimeProvider.RuntimeStatus.INITIALIZING) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 4.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Starting Firefox Gecko Engine…",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}
