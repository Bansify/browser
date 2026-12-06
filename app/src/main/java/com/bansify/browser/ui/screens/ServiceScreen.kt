package com.bansify.browser.ui.screens

import android.net.Uri
import android.webkit.ValueCallback
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.bansify.browser.R
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.ServiceId
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.feedback.SoundEvent
import com.bansify.browser.ui.components.BansifyPastelPair
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.ExpressiveTopHeader
import com.bansify.browser.ui.components.LocalExpressiveSurfacePastel
import com.bansify.browser.ui.components.buildPolarFlowerPath
import com.bansify.browser.ui.components.buildScallop12Path
import com.bansify.browser.ui.components.buildWaveRibbonPath
import com.bansify.browser.ui.components.companionPastelPair
import com.bansify.browser.ui.components.drawAmbientSettingsCanvas
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import kotlin.math.roundToInt

fun ServiceId.icon(): ImageVector = when (this) {
    ServiceId.MAIL -> Icons.Outlined.MailOutline
}

fun ServiceId.pastel(): BansifyPastelPair = when (this) {
    ServiceId.MAIL -> BansifyPastelPalette.Cyan
}

fun ServiceId.labelRes(): Int = when (this) {
    ServiceId.MAIL -> R.string.service_mail
}

fun ServiceId.subtitleRes(): Int = when (this) {
    ServiceId.MAIL -> R.string.service_mail_subtitle
}

/**
 * Chrome-less container that hosts first-party Bansify web services (Mail first, structured for
 * Drive and Notes via [ServiceId]) with native top bar, pull-to-refresh, canvas skeleton loading,
 * native error card, and zero address bar or tab strip.
 */
@Composable
fun ServiceScreen(
    serviceId: ServiceId,
    settings: BrowserSettings,
    onClose: () -> Unit,
    onOpenInRealTab: (String) -> Unit,
    onFileChooserRequested: ((ValueCallback<Array<Uri>>, Array<String>) -> Unit)? = null
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkBrowserTheme.current
    val pastel = serviceId.pastel()
    val companion = companionPastelPair(pastel)
    val canvasBg = if (isDark) BansifyTokens.DarkBackground else BansifyTokens.LightBackground
    val accent = if (isDark) BansifyTokens.DarkPrimary else BansifyTokens.LightPrimary
    val serviceTitle = stringResource(serviceId.labelRes())

    var currentUrl by remember(serviceId) { mutableStateOf(serviceId.url) }
    var isInitialLoading by remember(serviceId) { mutableStateOf(true) }
    var isRefreshing by remember(serviceId) { mutableStateOf(false) }
    var loadProgress by remember(serviceId) { mutableIntStateOf(0) }
    var hasError by remember(serviceId) { mutableStateOf(false) }
    var pullFraction by remember(serviceId) { mutableFloatStateOf(0f) }
    var overflowExpanded by remember(serviceId) { mutableStateOf(false) }

    val webView = remember(serviceId) {
        ServicePullRefreshWebView(context).also { wv ->
            configureServiceWebView(
                webView = wv,
                context = context,
                settings = settings,
                canvasBgArgb = canvasBg.toArgb(),
                onUrlChanged = { url -> currentUrl = url },
                onLoadingStateChange = { loading, progress ->
                    loadProgress = progress
                    if (!loading || progress >= 85) {
                        isInitialLoading = false
                    }
                    if (!loading) {
                        isRefreshing = false
                    }
                },
                onMainFrameError = {
                    isInitialLoading = false
                    isRefreshing = false
                    hasError = true
                },
                onOpenInRealTab = { externalUrl ->
                    onOpenInRealTab(externalUrl)
                },
                onFileChooserRequested = onFileChooserRequested
            )
            wv.loadUrl(serviceId.url)
        }
    }

    fun triggerReload() {
        BansifyFeedback.event(SoundEvent.PULL_REFRESH)
        if (hasError) {
            hasError = false
            isInitialLoading = true
            isRefreshing = false
            webView.loadUrl(currentUrl.ifBlank { serviceId.url })
        } else {
            isRefreshing = true
            webView.reload()
        }
    }

    webView.pullEnabled = !hasError && !isInitialLoading && !isRefreshing
    webView.onPullFractionChange = { pullFraction = it }
    webView.onPullRefreshTriggered = { triggerReload() }

    DisposableEffect(webView) {
        onDispose { destroyServiceWebView(webView) }
    }

    fun handleBack() {
        if (!hasError && webView.canGoBack()) {
            webView.goBack()
        } else {
            onClose()
        }
    }

    BackHandler { handleBack() }

    val actionFill = if (isDark) BansifyTokens.DarkContainerHighest else companion.container.copy(alpha = 0.78f)
    val actionStroke = if (isDark) companion.container.copy(alpha = 0.28f) else companion.onContainer.copy(alpha = 0.14f)
    val actionTint = if (isDark) companion.container else companion.onContainer

    CompositionLocalProvider(LocalExpressiveSurfacePastel provides pastel) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            containerColor = canvasBg,
            modifier = Modifier
                .fillMaxSize()
                .testTag("service_screen_${serviceId.name.lowercase()}"),
            topBar = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(canvasBg)
                ) {
                    ExpressiveTopHeader(
                        title = serviceTitle,
                        onBack = { handleBack() },
                        backTestTag = "service_back_button",
                        actions = {
                            ServiceScallopActionButton(
                                icon = Icons.Outlined.Refresh,
                                contentDescription = stringResource(R.string.cd_service_refresh),
                                fill = actionFill,
                                stroke = actionStroke,
                                tint = actionTint,
                                testTag = "service_refresh_button",
                                onClick = { triggerReload() }
                            )
                            Box {
                                ServiceScallopActionButton(
                                    icon = Icons.Default.MoreVert,
                                    contentDescription = stringResource(R.string.cd_more_options),
                                    fill = actionFill,
                                    stroke = actionStroke,
                                    tint = actionTint,
                                    testTag = "service_overflow_button",
                                    onClick = { overflowExpanded = true }
                                )
                                DropdownMenu(
                                    expanded = overflowExpanded,
                                    onDismissRequest = { overflowExpanded = false },
                                    shape = RoundedCornerShape(18.dp),
                                    containerColor = if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.service_open_in_tab)) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Outlined.OpenInNew,
                                                contentDescription = null,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        },
                                        onClick = {
                                            overflowExpanded = false
                                            BansifyFeedback.click()
                                            onOpenInRealTab(stripServiceEmbedParam(currentUrl.ifBlank { serviceId.url }))
                                        },
                                        modifier = Modifier.testTag("service_menu_open_in_tab")
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.service_reload)) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Outlined.Refresh,
                                                contentDescription = null,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        },
                                        onClick = {
                                            overflowExpanded = false
                                            triggerReload()
                                        },
                                        modifier = Modifier.testTag("service_menu_reload")
                                    )
                                }
                            }
                        }
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(canvasBg)
                    .padding(innerPadding)
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                AndroidView(
                    factory = { webView },
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(if (hasError || isInitialLoading) 0f else 1f)
                        .testTag("service_webview_container")
                )

                // Accent-colored pull-to-refresh indicator
                if (isRefreshing || pullFraction > 0.05f) {
                    val yOffsetPx = if (isRefreshing) {
                        52
                    } else {
                        (pullFraction.coerceIn(0f, 1.2f) * 86f).roundToInt()
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (isDark) BansifyTokens.DarkContainerHigh else BansifyTokens.LightContainer,
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .offset { IntOffset(0, yOffsetPx) }
                            .size(40.dp)
                            .border(
                                1.dp,
                                accent.copy(alpha = 0.28f),
                                CircleShape
                            )
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isRefreshing) {
                                CircularProgressIndicator(
                                    color = accent,
                                    strokeWidth = 2.6.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                CircularProgressIndicator(
                                    progress = { pullFraction.coerceIn(0f, 1f) },
                                    color = accent,
                                    trackColor = accent.copy(alpha = 0.18f),
                                    strokeWidth = 2.6.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                // Native loading skeleton in our canvas colour — never a blank white WebView flash
                AnimatedVisibility(
                    visible = isInitialLoading && !hasError,
                    enter = fadeIn(tween(120)),
                    exit = fadeOut(tween(220))
                ) {
                    ServiceLoadingSkeleton(
                        canvasBg = canvasBg,
                        isDark = isDark,
                        pastel = pastel
                    )
                }

                // Native error card — never shows WebView's net::ERR_* page
                AnimatedVisibility(
                    visible = hasError,
                    enter = fadeIn(tween(150)),
                    exit = fadeOut(tween(120))
                ) {
                    ServiceErrorCard(
                        serviceTitle = serviceTitle,
                        canvasBg = canvasBg,
                        isDark = isDark,
                        pastel = pastel,
                        onRetry = { triggerReload() }
                    )
                }
            }
        }
    }
}
