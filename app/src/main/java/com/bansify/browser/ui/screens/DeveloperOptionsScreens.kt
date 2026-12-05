package com.bansify.browser.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.browser.DeveloperModeTools
import com.bansify.browser.browser.PageTranslator
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.browser.UserAgentUtils
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.SettingsSubScreen
import com.bansify.browser.data.UserAgentPreset
import androidx.compose.ui.draw.drawBehind
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.BansifyPillSwitch
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.components.ExpressivePastelHeroHeader
import com.bansify.browser.ui.components.ExpressivePastelIconBadge
import com.bansify.browser.ui.components.ExpressiveTopHeader
import com.bansify.browser.ui.components.bansifyPastelPair
import com.bansify.browser.ui.components.drawAmbientSettingsCanvas
import com.bansify.browser.ui.components.expressiveCanvasColor
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeveloperOptionsScreenContent(
    subScreen: SettingsSubScreen,
    settings: BrowserSettings,
    activeTab: BrowserTab,
    activeWebView: WebView?,
    deviceDefaultUserAgent: String,
    effectiveUserAgent: String,
    consoleEntries: List<DeveloperModeTools.ConsoleEntry>,
    devErrorEntries: List<DeveloperModeTools.DevErrorEntry>,
    onBack: () -> Unit,
    onNavigateSubScreen: (SettingsSubScreen) -> Unit,
    onSetMasterEnabled: (Boolean) -> Unit,
    onSetRemoteDebuggingEnabled: (Boolean) -> Unit,
    onResetDeveloperSettings: () -> Unit,
    onEvaluateConsoleSnippet: (String) -> Unit,
    onClearConsole: () -> Unit,
    onClearDevErrors: () -> Unit,
    onApplyUserAgent: (UserAgentPreset, String) -> Unit,
    onClearWebViewCache: () -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    when (subScreen) {
        SettingsSubScreen.DEVELOPER_OPTIONS -> {
            DeveloperOptionsMainScreen(
                settings = settings,
                onBack = onBack,
                onNavigateSubScreen = onNavigateSubScreen,
                onSetMasterEnabled = onSetMasterEnabled,
                onResetDeveloperSettings = onResetDeveloperSettings
            )
        }
        SettingsSubScreen.DEV_REMOTE_DEBUGGING -> {
            DevRemoteDebuggingScreen(
                settings = settings,
                onBack = onBack,
                onHelpClick = { onNavigateSubScreen(SettingsSubScreen.ABOUT) },
                onSetRemoteDebuggingEnabled = onSetRemoteDebuggingEnabled
            )
        }
        SettingsSubScreen.DEV_JS_CONSOLE -> {
            DevJsConsoleScreen(
                activeTab = activeTab,
                consoleEntries = consoleEntries,
                onBack = onBack,
                onEvaluateSnippet = onEvaluateConsoleSnippet,
                onClearConsole = onClearConsole,
                onShowSnackbar = onShowSnackbar
            )
        }
        SettingsSubScreen.DEV_PAGE_SOURCE -> {
            DevPageSourceScreen(
                activeTab = activeTab,
                activeWebView = activeWebView,
                onBack = onBack,
                onShowSnackbar = onShowSnackbar
            )
        }
        SettingsSubScreen.DEV_DEVICE_WEBVIEW_INFO -> {
            DevDeviceWebViewInfoScreen(
                deviceDefaultUserAgent = deviceDefaultUserAgent,
                onBack = onBack,
                onShowSnackbar = onShowSnackbar
            )
        }
        SettingsSubScreen.DEV_USER_AGENT -> {
            DevUserAgentScreen(
                activeTab = activeTab,
                deviceDefaultUserAgent = deviceDefaultUserAgent,
                effectiveUserAgent = effectiveUserAgent,
                onBack = onBack,
                onHelpClick = { onNavigateSubScreen(SettingsSubScreen.ABOUT) },
                onApplyUserAgent = onApplyUserAgent,
                onShowSnackbar = onShowSnackbar
            )
        }
        SettingsSubScreen.DEV_SITE_DATA -> {
            DevSiteDataScreen(
                activeTab = activeTab,
                activeWebView = activeWebView,
                onBack = onBack,
                onClearWebViewCache = onClearWebViewCache,
                onShowSnackbar = onShowSnackbar
            )
        }
        SettingsSubScreen.DEV_ERROR_LOG -> {
            DevErrorLogScreen(
                entries = devErrorEntries,
                onBack = onBack,
                onClearErrors = onClearDevErrors,
                onShowSnackbar = onShowSnackbar
            )
        }
        else -> Unit
    }
}

private data class DevOptionMenuRow(
    val icon: ImageVector,
    val title: String,
    val description: String,
    val target: SettingsSubScreen,
    val testTag: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeveloperOptionsMainScreen(
    settings: BrowserSettings,
    onBack: () -> Unit,
    onNavigateSubScreen: (SettingsSubScreen) -> Unit,
    onSetMasterEnabled: (Boolean) -> Unit,
    onResetDeveloperSettings: () -> Unit
) {
    val canvasBg = expressiveCanvasColor()
    var showResetConfirm by remember { mutableStateOf(false) }

    val rows = listOf(
        DevOptionMenuRow(
            icon = Icons.Outlined.BugReport,
            title = stringResource(R.string.dev_row_remote_debugging_title),
            description = stringResource(R.string.dev_row_remote_debugging_desc),
            target = SettingsSubScreen.DEV_REMOTE_DEBUGGING,
            testTag = "dev_row_remote_debugging"
        ),
        DevOptionMenuRow(
            icon = Icons.Outlined.Terminal,
            title = stringResource(R.string.dev_row_js_console_title),
            description = stringResource(R.string.dev_row_js_console_desc),
            target = SettingsSubScreen.DEV_JS_CONSOLE,
            testTag = "dev_row_js_console"
        ),
        DevOptionMenuRow(
            icon = Icons.Outlined.Code,
            title = stringResource(R.string.dev_row_page_source_title),
            description = stringResource(R.string.dev_row_page_source_desc),
            target = SettingsSubScreen.DEV_PAGE_SOURCE,
            testTag = "dev_row_page_source"
        ),
        DevOptionMenuRow(
            icon = Icons.Outlined.Devices,
            title = stringResource(R.string.dev_row_device_info_title),
            description = stringResource(R.string.dev_row_device_info_desc),
            target = SettingsSubScreen.DEV_DEVICE_WEBVIEW_INFO,
            testTag = "dev_row_device_info"
        ),
        DevOptionMenuRow(
            icon = Icons.Outlined.Public,
            title = stringResource(R.string.dev_row_user_agent_title),
            description = stringResource(R.string.dev_row_user_agent_desc),
            target = SettingsSubScreen.DEV_USER_AGENT,
            testTag = "dev_row_user_agent"
        ),
        DevOptionMenuRow(
            icon = Icons.Outlined.Cookie,
            title = stringResource(R.string.dev_row_site_data_title),
            description = stringResource(R.string.dev_row_site_data_desc),
            target = SettingsSubScreen.DEV_SITE_DATA,
            testTag = "dev_row_site_data"
        ),
        DevOptionMenuRow(
            icon = Icons.Outlined.ErrorOutline,
            title = stringResource(R.string.dev_row_error_log_title),
            description = stringResource(R.string.dev_row_error_log_desc),
            target = SettingsSubScreen.DEV_ERROR_LOG,
            testTag = "dev_row_error_log"
        )
    )

    val isDarkDevMain = LocalIsDarkBrowserTheme.current
    Scaffold(
        containerColor = canvasBg,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(canvasBg)
                .drawBehind {
                    drawAmbientSettingsCanvas(
                        isDark = isDarkDevMain,
                        primaryPastel = BansifyPastelPalette.Cyan,
                        includeTopGradientWash = true
                    )
                }
                .padding(innerPadding)
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            item(key = "dev_header") {
                ExpressivePastelHeroHeader(
                    title = stringResource(R.string.dev_options_title),
                    subtitle = stringResource(R.string.dev_options_settings_subtitle),
                    icon = Icons.Outlined.Code,
                    pastel = BansifyPastelPalette.Cyan,
                    badgeText = stringResource(if (settings.developerOptionsEnabled) R.string.state_on else R.string.state_off),
                    onBack = onBack,
                    backButtonTestTag = "dev_options_back",
                    onHelpClick = { onNavigateSubScreen(SettingsSubScreen.ABOUT) },
                    inScrollableList = true
                )
            }
            // Persistent warning banner
            item(key = "dev_warning_banner") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = stringResource(R.string.dev_options_warning_banner),
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.dev_options_warning_banner),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            // Master switch
            item(key = "dev_master_switch") {
                ExpressiveGroupedCard(index = 0, totalCount = 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSetMasterEnabled(!settings.developerOptionsEnabled) }
                            .testTag("dev_master_switch")
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.dev_options_master_switch_title),
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.dev_options_master_switch_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        BansifyPillSwitch(
                            checked = settings.developerOptionsEnabled,
                            onCheckedChange = { onSetMasterEnabled(it) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }

            // 7 Developer tool rows in exact required order
            itemsIndexed(rows, key = { _, item -> item.testTag }) { index, row ->
                ExpressiveGroupedCard(
                    index = index,
                    totalCount = rows.size,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onNavigateSubScreen(row.target) }
                            .testTag(row.testTag)
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ExpressivePastelIconBadge(
                            icon = row.icon,
                            pastel = bansifyPastelPair(index)
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = row.title,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = row.description,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = row.title,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Red "Reset developer settings" row at the bottom
            item(key = "dev_reset_row") {
                Spacer(modifier = Modifier.height(16.dp))
                ExpressiveGroupedCard(index = 0, totalCount = 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showResetConfirm = true }
                            .testTag("dev_reset_settings_row")
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(BansifyTokens.BadgeShape)
                                .background(MaterialTheme.colorScheme.errorContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.RestartAlt,
                                contentDescription = stringResource(R.string.dev_reset_title),
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.dev_reset_title),
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = MaterialTheme.colorScheme.error
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.dev_reset_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(28.dp))
            }
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text(stringResource(R.string.dev_reset_confirm_title)) },
            text = { Text(stringResource(R.string.dev_reset_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetConfirm = false
                        onResetDeveloperSettings()
                    },
                    modifier = Modifier.testTag("dev_reset_confirm_button")
                ) {
                    Text(
                        text = stringResource(R.string.dev_reset_action),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

// ---------------------------------------------------------------------------
// 1. Remote Debugging Toggle
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DevRemoteDebuggingScreen(
    settings: BrowserSettings,
    onBack: () -> Unit,
    onHelpClick: () -> Unit,
    onSetRemoteDebuggingEnabled: (Boolean) -> Unit
) {
    val isDarkRemoteDebug = LocalIsDarkBrowserTheme.current
    val canvasBg = expressiveCanvasColor()
    Scaffold(
        containerColor = canvasBg,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(canvasBg)
                .drawBehind {
                    drawAmbientSettingsCanvas(
                        isDark = isDarkRemoteDebug,
                        primaryPastel = BansifyPastelPalette.Purple,
                        includeTopGradientWash = true
                    )
                }
                .verticalScroll(rememberScrollState())
                .padding(innerPadding)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ExpressivePastelHeroHeader(
                title = stringResource(R.string.dev_row_remote_debugging_title),
                subtitle = stringResource(R.string.dev_row_remote_debugging_desc),
                icon = Icons.Outlined.BugReport,
                pastel = BansifyPastelPalette.Purple,
                badgeText = stringResource(if (settings.remoteDebuggingEnabled) R.string.state_on else R.string.state_off),
                onBack = onBack,
                onHelpClick = onHelpClick,
                inScrollableList = true
            )
            ExpressiveGroupedCard(index = 0, totalCount = 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSetRemoteDebuggingEnabled(!settings.remoteDebuggingEnabled) }
                        .testTag("dev_remote_debugging_switch")
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.dev_remote_debugging_switch_label),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    BansifyPillSwitch(
                        checked = settings.remoteDebuggingEnabled,
                        onCheckedChange = { onSetRemoteDebuggingEnabled(it) }
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.dev_remote_debugging_explanation),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(18.dp)
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 2. JavaScript Console
// ---------------------------------------------------------------------------

private enum class ConsoleFilter { ALL, LOG, WARN, ERROR }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DevJsConsoleScreen(
    activeTab: BrowserTab,
    consoleEntries: List<DeveloperModeTools.ConsoleEntry>,
    onBack: () -> Unit,
    onEvaluateSnippet: (String) -> Unit,
    onClearConsole: () -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    val canvasBg = expressiveCanvasColor()
    val context = LocalContext.current
    var filter by remember { mutableStateOf(ConsoleFilter.ALL) }
    var inputCode by remember { mutableStateOf("") }

    val filteredEntries = remember(consoleEntries, filter) {
        when (filter) {
            ConsoleFilter.ALL -> consoleEntries
            ConsoleFilter.LOG -> consoleEntries.filter { it.level == DeveloperModeTools.ConsoleLevel.LOG }
            ConsoleFilter.WARN -> consoleEntries.filter { it.level == DeveloperModeTools.ConsoleLevel.WARN }
            ConsoleFilter.ERROR -> consoleEntries.filter { it.level == DeveloperModeTools.ConsoleLevel.ERROR }
        }
    }

    val copiedAllMsg = stringResource(R.string.dev_console_copied_all)
    val clearedMsg = stringResource(R.string.dev_console_cleared)

    fun copyAll() {
        val text = filteredEntries.joinToString("\n") { entry ->
            val ts = DeveloperModeTools.formatTimestamp(entry.timestampMs)
            val src = if (entry.sourceId.isNotBlank()) " (${entry.sourceId}:${entry.lineNumber})" else ""
            "[$ts] [${entry.level.badgeLabel}] ${entry.message}$src"
        }
        copyTextToClipboard(context, "console_log", text)
        onShowSnackbar(copiedAllMsg)
    }

    fun runInput() {
        val snippet = inputCode.trim()
        if (snippet.isNotEmpty()) {
            onEvaluateSnippet(snippet)
            inputCode = ""
        }
    }

    Scaffold(
        containerColor = canvasBg,
        topBar = {
            ExpressiveTopHeader(
                title = stringResource(R.string.dev_row_js_console_title),
                onBack = onBack,
                actions = {
                    IconButton(
                        onClick = { copyAll() },
                        enabled = filteredEntries.isNotEmpty(),
                        modifier = Modifier.testTag("dev_console_copy_all")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = stringResource(R.string.dev_action_copy_all)
                        )
                    }
                    IconButton(
                        onClick = {
                            onClearConsole()
                            onShowSnackbar(clearedMsg)
                        },
                        enabled = consoleEntries.isNotEmpty(),
                        modifier = Modifier.testTag("dev_console_clear")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = stringResource(R.string.dev_action_clear)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(canvasBg)
                .padding(innerPadding)
        ) {
            // Active page subtitle + Filter chips
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Text(
                    text = if (activeTab.isNewTab) {
                        stringResource(R.string.dev_console_no_active_page)
                    } else {
                        stringResource(
                            R.string.dev_console_active_tab_fmt,
                            UrlUtils.extractDisplayHost(activeTab.url).ifBlank { activeTab.url }
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FilterChip(
                        selected = filter == ConsoleFilter.ALL,
                        onClick = { filter = ConsoleFilter.ALL },
                        label = { Text(stringResource(R.string.dev_filter_all)) }
                    )
                    FilterChip(
                        selected = filter == ConsoleFilter.LOG,
                        onClick = { filter = ConsoleFilter.LOG },
                        label = { Text(stringResource(R.string.dev_filter_log)) }
                    )
                    FilterChip(
                        selected = filter == ConsoleFilter.WARN,
                        onClick = { filter = ConsoleFilter.WARN },
                        label = { Text(stringResource(R.string.dev_filter_warn)) }
                    )
                    FilterChip(
                        selected = filter == ConsoleFilter.ERROR,
                        onClick = { filter = ConsoleFilter.ERROR },
                        label = { Text(stringResource(R.string.dev_filter_errors)) }
                    )
                }
            }

            // Console entries list
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                if (filteredEntries.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.dev_console_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    SelectionContainer {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(filteredEntries, key = { it.id }) { entry ->
                                ConsoleEntryRow(entry = entry)
                            }
                        }
                    }
                }
            }

            // Input bar at bottom
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = inputCode,
                        onValueChange = { inputCode = it },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.dev_console_input_hint),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp
                            )
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.5.sp
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { runInput() }),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dev_console_input")
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = { runInput() },
                        enabled = inputCode.isNotBlank(),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("dev_console_run_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = stringResource(R.string.dev_console_run_cd),
                            tint = if (inputCode.isNotBlank()) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConsoleEntryRow(entry: DeveloperModeTools.ConsoleEntry) {
    val isError = entry.level == DeveloperModeTools.ConsoleLevel.ERROR
    val isWarn = entry.level == DeveloperModeTools.ConsoleLevel.WARN

    val containerColor = when {
        isError -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
        isWarn -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val badgeBg = when {
        isError -> MaterialTheme.colorScheme.error
        isWarn -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.secondaryContainer
    }
    val badgeText = when {
        isError -> MaterialTheme.colorScheme.onError
        isWarn -> MaterialTheme.colorScheme.onTertiary
        else -> MaterialTheme.colorScheme.onSecondaryContainer
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = badgeBg
                ) {
                    Text(
                        text = entry.level.badgeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        ),
                        color = badgeText,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                if (entry.sourceId.isNotBlank()) {
                    val shortSource = entry.sourceId.substringAfterLast('/').ifBlank { entry.sourceId }
                    Text(
                        text = "$shortSource:${entry.lineNumber}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = DeveloperModeTools.formatTimestamp(entry.timestampMs),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = entry.message,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp
                ),
                color = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

// ---------------------------------------------------------------------------
// 3. Page Source Viewer
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DevPageSourceScreen(
    activeTab: BrowserTab,
    activeWebView: WebView?,
    onBack: () -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    val canvasBg = expressiveCanvasColor()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var isLoading by remember { mutableStateOf(false) }
    var truncatedSource by remember { mutableStateOf<DeveloperModeTools.TruncatedSource?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var activeMatchIdx by remember { mutableIntStateOf(0) }

    val lines = remember(truncatedSource) {
        truncatedSource?.content?.lines() ?: emptyList()
    }

    val matchingLineIndices = remember(lines, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            emptyList()
        } else {
            lines.mapIndexedNotNull { index, line ->
                if (line.contains(q, ignoreCase = true)) index else null
            }
        }
    }

    LaunchedEffect(matchingLineIndices) {
        activeMatchIdx = 0
        if (matchingLineIndices.isNotEmpty()) {
            listState.scrollToItem(matchingLineIndices[0])
        }
    }

    LaunchedEffect(activeTab.id, activeTab.url, activeWebView) {
        if (activeTab.isNewTab || activeWebView == null) {
            truncatedSource = null
            isLoading = false
        } else {
            isLoading = true
            val raw = runCatching {
                PageTranslator.evaluateJs(
                    activeWebView,
                    "(function(){ return document.documentElement ? document.documentElement.outerHTML : ''; })();"
                )
            }.getOrNull()
            val html = DeveloperModeTools.decodeJsEvalResult(raw)
            truncatedSource = DeveloperModeTools.truncateSource(html)
            isLoading = false
        }
    }

    val copiedMsg = stringResource(R.string.dev_page_source_copied)

    Scaffold(
        containerColor = canvasBg,
        topBar = {
            ExpressiveTopHeader(
                title = stringResource(R.string.dev_row_page_source_title),
                onBack = onBack,
                actions = {
                    IconButton(
                        onClick = {
                            val text = truncatedSource?.content.orEmpty()
                            if (text.isNotEmpty()) {
                                copyTextToClipboard(context, "page_source", text)
                                onShowSnackbar(copiedMsg)
                            }
                        },
                        enabled = !truncatedSource?.content.isNullOrEmpty(),
                        modifier = Modifier.testTag("dev_page_source_copy_all")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = stringResource(R.string.dev_action_copy_all)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(canvasBg)
                .padding(innerPadding)
        ) {
            when {
                activeTab.isNewTab || activeWebView == null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.dev_page_source_empty_ntp),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = stringResource(R.string.dev_page_source_loading),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                else -> {
                    // Search bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text(stringResource(R.string.dev_page_source_search_hint)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = stringResource(R.string.dev_page_source_search_hint)
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = stringResource(R.string.cd_clear)
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dev_page_source_search_input")
                        )
                        if (searchQuery.isNotBlank()) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (matchingLineIndices.isEmpty()) {
                                    "0/0"
                                } else {
                                    "${activeMatchIdx + 1}/${matchingLineIndices.size}"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            IconButton(
                                onClick = {
                                    if (matchingLineIndices.isNotEmpty()) {
                                        activeMatchIdx =
                                            (activeMatchIdx - 1 + matchingLineIndices.size) % matchingLineIndices.size
                                        scope.launch {
                                            listState.animateScrollToItem(matchingLineIndices[activeMatchIdx])
                                        }
                                    }
                                },
                                enabled = matchingLineIndices.isNotEmpty()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowUp,
                                    contentDescription = stringResource(R.string.dev_page_source_prev_match)
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (matchingLineIndices.isNotEmpty()) {
                                        activeMatchIdx = (activeMatchIdx + 1) % matchingLineIndices.size
                                        scope.launch {
                                            listState.animateScrollToItem(matchingLineIndices[activeMatchIdx])
                                        }
                                    }
                                },
                                enabled = matchingLineIndices.isNotEmpty()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = stringResource(R.string.dev_page_source_next_match)
                                )
                            }
                        }
                    }

                    // Truncation notice banner if > 200 KB
                    val src = truncatedSource
                    if (src != null && src.isTruncated) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.dev_page_source_truncated_banner_fmt,
                                    src.displayedSizeKb,
                                    src.originalSizeKb
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }

                    // Monospace line-by-line virtualized reader
                    SelectionContainer {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp),
                            contentPadding = PaddingValues(vertical = 8.dp)
                        ) {
                            itemsIndexed(lines) { idx, line ->
                                val isMatch = searchQuery.isNotBlank() &&
                                    line.contains(searchQuery.trim(), ignoreCase = true)
                                val isCurrentMatch = matchingLineIndices.getOrNull(activeMatchIdx) == idx
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            when {
                                                isCurrentMatch -> MaterialTheme.colorScheme.primaryContainer
                                                isMatch -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                                                else -> Color.Transparent
                                            }
                                        )
                                        .padding(vertical = 2.dp, horizontal = 4.dp)
                                ) {
                                    Text(
                                        text = "${idx + 1}",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.5.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.width(42.dp)
                                    )
                                    Text(
                                        text = line,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 4. Device & WebView Info
// ---------------------------------------------------------------------------

private data class DiagnosticRowItem(
    val label: String,
    val value: String
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun DevDeviceWebViewInfoScreen(
    deviceDefaultUserAgent: String,
    onBack: () -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    val canvasBg = expressiveCanvasColor()
    val context = LocalContext.current

    val diagnostics = remember(context) {
        DeveloperModeTools.collectDiagnostics(context)
    }

    val supportedYes = stringResource(R.string.dev_feature_supported)
    val supportedNo = stringResource(R.string.dev_feature_not_supported)
    val copiedItemMsg = stringResource(R.string.dev_info_copied_item)
    val copiedAllMsg = stringResource(R.string.dev_info_copied_all)
    val orientationLabel = if (diagnostics.isLandscape) "Landscape" else "Portrait"

    val appRows = listOf(
        DiagnosticRowItem(
            stringResource(R.string.dev_info_app_version),
            "${diagnostics.versionName} (${diagnostics.versionCode})"
        ),
        DiagnosticRowItem(stringResource(R.string.dev_info_package_name), diagnostics.packageName),
        DiagnosticRowItem(stringResource(R.string.dev_info_install_source), diagnostics.installSource),
        DiagnosticRowItem(stringResource(R.string.dev_info_signature_sha256), diagnostics.signatureSha256Prefix),
        DiagnosticRowItem(stringResource(R.string.dev_info_abi_list), diagnostics.abiList)
    )

    val engineRows = listOf(
        DiagnosticRowItem(stringResource(R.string.dev_info_webview_package), diagnostics.webViewPackageAndVersion),
        DiagnosticRowItem(stringResource(R.string.dev_info_chromium_major), diagnostics.chromiumMajorVersion),
        DiagnosticRowItem(
            stringResource(R.string.dev_info_default_ua),
            deviceDefaultUserAgent.ifBlank { diagnostics.defaultUserAgent }
        )
    )

    val screenRows = listOf(
        DiagnosticRowItem(
            stringResource(R.string.dev_info_screen_dp),
            diagnostics.screenDp
        ),
        DiagnosticRowItem(
            stringResource(R.string.dev_info_density),
            "${diagnostics.screenDensityDpi} (${diagnostics.screenDpr})"
        ),
        DiagnosticRowItem(stringResource(R.string.dev_info_refresh_rate), diagnostics.refreshRateHz),
        DiagnosticRowItem(stringResource(R.string.dev_info_orientation), orientationLabel)
    )

    val deviceRows = listOf(
        DiagnosticRowItem(stringResource(R.string.dev_info_manufacturer), diagnostics.manufacturer),
        DiagnosticRowItem(stringResource(R.string.dev_info_model), diagnostics.model),
        DiagnosticRowItem(
            stringResource(R.string.dev_info_android_version),
            "Android ${diagnostics.androidVersion} (SDK ${diagnostics.sdkLevel})"
        )
    )

    val featureRows = listOf(
        DiagnosticRowItem(
            stringResource(R.string.dev_info_feature_dark_mode),
            if (diagnostics.darkModeSupported) supportedYes else supportedNo
        ),
        DiagnosticRowItem(
            stringResource(R.string.dev_info_feature_force_dark),
            if (diagnostics.forceDarkSupported) supportedYes else supportedNo
        ),
        DiagnosticRowItem(
            stringResource(R.string.dev_info_feature_service_worker),
            if (diagnostics.serviceWorkerSupported) supportedYes else supportedNo
        ),
        DiagnosticRowItem(
            stringResource(R.string.dev_info_feature_proxy),
            if (diagnostics.proxyControllerSupported) supportedYes else supportedNo
        )
    )

    val sections = listOf(
        stringResource(R.string.dev_info_section_app) to appRows,
        stringResource(R.string.dev_info_section_engine) to engineRows,
        stringResource(R.string.dev_info_section_screen) to screenRows,
        stringResource(R.string.dev_info_section_device) to deviceRows,
        stringResource(R.string.dev_info_section_features) to featureRows
    )

    fun copyAllAsText() {
        val sb = StringBuilder()
        sections.forEach { (sectionTitle, items) ->
            sb.appendLine("=== $sectionTitle ===")
            items.forEach { row ->
                sb.appendLine("${row.label}: ${row.value}")
            }
            sb.appendLine()
        }
        copyTextToClipboard(context, "device_webview_info", sb.toString().trim())
        onShowSnackbar(copiedAllMsg)
    }

    Scaffold(
        containerColor = canvasBg,
        topBar = {
            ExpressiveTopHeader(
                title = stringResource(R.string.dev_row_device_info_title),
                onBack = onBack,
                actions = {
                    TextButton(
                        onClick = { copyAllAsText() },
                        modifier = Modifier.testTag("dev_info_copy_all_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = stringResource(R.string.dev_info_copy_all_action),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.dev_info_copy_all_action))
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(canvasBg)
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            sections.forEach { (sectionTitle, items) ->
                item(key = "section_$sectionTitle") {
                    Spacer(modifier = Modifier.height(8.dp))
                    ExpressiveSettingsSectionTitle(sectionTitle)
                }
                itemsIndexed(items, key = { _, row -> "${sectionTitle}_${row.label}" }) { index, row ->
                    ExpressiveGroupedCard(index = index, totalCount = items.size) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = {
                                        copyTextToClipboard(context, row.label, row.value)
                                        onShowSnackbar(copiedItemMsg)
                                    },
                                    onLongClick = {
                                        copyTextToClipboard(context, row.label, row.value)
                                        onShowSnackbar(copiedItemMsg)
                                    }
                                )
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = row.label,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = row.value,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = stringResource(R.string.dev_action_copy),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(28.dp)) }
        }
    }
}

// ---------------------------------------------------------------------------
// 5. User-Agent Switcher (Active Tab Only)
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DevUserAgentScreen(
    activeTab: BrowserTab,
    deviceDefaultUserAgent: String,
    effectiveUserAgent: String,
    onBack: () -> Unit,
    onHelpClick: () -> Unit,
    onApplyUserAgent: (UserAgentPreset, String) -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    val canvasBg = expressiveCanvasColor()
    val context = LocalContext.current

    var selectedPreset by remember(activeTab.id, activeTab.userAgentPreset) {
        mutableStateOf(activeTab.userAgentPreset)
    }
    var customDraft by remember(activeTab.id, activeTab.customUserAgent) {
        mutableStateOf(
            activeTab.customUserAgent.ifBlank { deviceDefaultUserAgent }
        )
    }

    val appliedMsg = stringResource(R.string.dev_ua_applied_snackbar)
    val copiedMsg = stringResource(R.string.dev_info_copied_item)

    val presets = listOf(
        UserAgentPreset.DEFAULT to stringResource(R.string.dev_ua_preset_default),
        UserAgentPreset.CHROME_ANDROID to stringResource(R.string.dev_ua_preset_chrome_android),
        UserAgentPreset.DESKTOP_CHROME to stringResource(R.string.dev_ua_preset_desktop_chrome),
        UserAgentPreset.CUSTOM to stringResource(R.string.dev_ua_preset_custom)
    )

    val isDarkUa = LocalIsDarkBrowserTheme.current
    Scaffold(
        containerColor = canvasBg,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(canvasBg)
                .drawBehind {
                    drawAmbientSettingsCanvas(
                        isDark = isDarkUa,
                        primaryPastel = BansifyPastelPalette.Cyan,
                        includeTopGradientWash = true
                    )
                }
                .padding(innerPadding)
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            item(key = "ua_header") {
                ExpressivePastelHeroHeader(
                    title = stringResource(R.string.dev_row_user_agent_title),
                    subtitle = stringResource(R.string.dev_row_user_agent_desc),
                    icon = Icons.Outlined.Public,
                    pastel = BansifyPastelPalette.Cyan,
                    onBack = onBack,
                    onHelpClick = onHelpClick,
                    inScrollableList = true
                )
            }
            item(key = "ua_scope_notice") {
                Text(
                    text = stringResource(R.string.dev_ua_active_tab_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }

            itemsIndexed(presets) { index, (preset, label) ->
                ExpressiveGroupedCard(index = index, totalCount = presets.size) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedPreset = preset
                                if (preset != UserAgentPreset.CUSTOM) {
                                    onApplyUserAgent(preset, "")
                                    onShowSnackbar(appliedMsg)
                                } else if (UserAgentUtils.isValidCustomUserAgent(customDraft)) {
                                    onApplyUserAgent(UserAgentPreset.CUSTOM, customDraft)
                                    onShowSnackbar(appliedMsg)
                                }
                            }
                            .testTag("dev_ua_preset_${preset.name.lowercase()}")
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedPreset == preset,
                            onClick = {
                                selectedPreset = preset
                                if (preset != UserAgentPreset.CUSTOM) {
                                    onApplyUserAgent(preset, "")
                                    onShowSnackbar(appliedMsg)
                                } else if (UserAgentUtils.isValidCustomUserAgent(customDraft)) {
                                    onApplyUserAgent(UserAgentPreset.CUSTOM, customDraft)
                                    onShowSnackbar(appliedMsg)
                                }
                            }
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (selectedPreset == UserAgentPreset.CUSTOM) {
                item(key = "ua_custom_editor") {
                    val isValid = UserAgentUtils.isValidCustomUserAgent(customDraft)
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = customDraft,
                                onValueChange = { customDraft = it },
                                label = { Text(stringResource(R.string.dev_ua_custom_field_label)) },
                                isError = !isValid,
                                supportingText = {
                                    if (!isValid) {
                                        Text(stringResource(R.string.dev_ua_custom_invalid_error))
                                    }
                                },
                                textStyle = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("dev_ua_custom_input")
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = {
                                        onApplyUserAgent(UserAgentPreset.CUSTOM, customDraft)
                                        onShowSnackbar(appliedMsg)
                                    },
                                    enabled = isValid,
                                    modifier = Modifier.testTag("dev_ua_apply_custom_button")
                                ) {
                                    Text(stringResource(R.string.dev_ua_apply_action))
                                }
                                OutlinedButton(
                                    onClick = {
                                        selectedPreset = UserAgentPreset.DEFAULT
                                        customDraft = deviceDefaultUserAgent
                                        onApplyUserAgent(UserAgentPreset.DEFAULT, "")
                                        onShowSnackbar(appliedMsg)
                                    },
                                    modifier = Modifier.testTag("dev_ua_reset_default_button")
                                ) {
                                    Text(stringResource(R.string.dev_ua_reset_default_action))
                                }
                            }
                        }
                    }
                }
            } else if (selectedPreset != UserAgentPreset.DEFAULT) {
                item(key = "ua_reset_quick") {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            selectedPreset = UserAgentPreset.DEFAULT
                            onApplyUserAgent(UserAgentPreset.DEFAULT, "")
                            onShowSnackbar(appliedMsg)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dev_ua_reset_default_button")
                    ) {
                        Text(stringResource(R.string.dev_ua_reset_default_action))
                    }
                }
            }

            item(key = "ua_effective_preview") {
                Spacer(modifier = Modifier.height(14.dp))
                ExpressiveSettingsSectionTitle(stringResource(R.string.dev_ua_effective_section))
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            copyTextToClipboard(context, "user_agent", effectiveUserAgent)
                            onShowSnackbar(copiedMsg)
                        }
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        SelectionContainer {
                            Text(
                                text = effectiveUserAgent,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    lineHeight = 18.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 6. Site Data (Cookies + localStorage) for Current Site Only
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DevSiteDataScreen(
    activeTab: BrowserTab,
    activeWebView: WebView?,
    onBack: () -> Unit,
    onClearWebViewCache: () -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    val canvasBg = expressiveCanvasColor()
    val scope = rememberCoroutineScope()

    val pageUrl = activeTab.url
    val host = remember(pageUrl) { UrlUtils.extractDisplayHost(pageUrl) }
    val origin = remember(pageUrl) {
        runCatching {
            val uri = Uri.parse(pageUrl)
            if (!uri.scheme.isNullOrBlank() && !uri.host.isNullOrBlank()) {
                "${uri.scheme}://${uri.authority}"
            } else {
                ""
            }
        }.getOrDefault("")
    }

    var cookies by remember { mutableStateOf<List<DeveloperModeTools.SiteCookieEntry>>(emptyList()) }
    var localStorageItems by remember { mutableStateOf<List<DeveloperModeTools.LocalStorageEntry>>(emptyList()) }
    val expandedKeys = remember { mutableStateListOf<String>() }
    var showClearAllConfirm by remember { mutableStateOf(false) }

    fun refreshSiteData() {
        if (activeTab.isNewTab || pageUrl.isBlank()) {
            cookies = emptyList()
            localStorageItems = emptyList()
            return
        }
        val rawCookie = runCatching { CookieManager.getInstance().getCookie(pageUrl) }.getOrNull()
        cookies = DeveloperModeTools.parseCookies(rawCookie)

        if (activeWebView != null) {
            scope.launch {
                val js = """
                    (function() {
                        try {
                            var out = [];
                            for (var i = 0; i < localStorage.length; i++) {
                                var k = localStorage.key(i);
                                out.push({ k: k, v: String(localStorage.getItem(k)) });
                            }
                            return JSON.stringify(out);
                        } catch (e) {
                            return "[]";
                        }
                    })();
                """.trimIndent()
                val rawJson = runCatching { PageTranslator.evaluateJs(activeWebView, js) }.getOrNull()
                val decoded = DeveloperModeTools.decodeJsEvalResult(rawJson)
                val parsed = runCatching {
                    val arr = JSONArray(decoded)
                    val list = ArrayList<DeveloperModeTools.LocalStorageEntry>(arr.length())
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        list.add(
                            DeveloperModeTools.LocalStorageEntry(
                                key = obj.optString("k"),
                                value = obj.optString("v")
                            )
                        )
                    }
                    list
                }.getOrDefault(emptyList())
                localStorageItems = parsed
            }
        } else {
            localStorageItems = emptyList()
        }
    }

    LaunchedEffect(activeTab.id, pageUrl, activeWebView) {
        refreshSiteData()
    }

    fun deleteSingleCookie(cookieName: String) {
        val cm = CookieManager.getInstance()
        val domainPart = if (host.isNotBlank()) "; Domain=$host" else ""
        cm.setCookie(pageUrl, "$cookieName=; Max-Age=0; Path=/")
        if (domainPart.isNotEmpty()) {
            cm.setCookie(pageUrl, "$cookieName=; Max-Age=0; Path=/$domainPart")
        }
        cm.flush()
        refreshSiteData()
    }

    fun deleteAllCookiesForSite() {
        val cm = CookieManager.getInstance()
        cookies.forEach { entry ->
            cm.setCookie(pageUrl, "${entry.name}=; Max-Age=0; Path=/")
            if (host.isNotBlank()) {
                cm.setCookie(pageUrl, "${entry.name}=; Max-Age=0; Path=/; Domain=$host")
            }
        }
        cm.flush()
        refreshSiteData()
    }

    fun deleteLocalStorageKey(key: String) {
        val wv = activeWebView ?: return
        scope.launch {
            val quoted = JSONObject.quote(key)
            runCatching {
                PageTranslator.evaluateJs(wv, "(function(){ try { localStorage.removeItem($quoted); } catch(e){} })();")
            }
            refreshSiteData()
        }
    }

    fun clearAllLocalStorageForSite() {
        val wv = activeWebView ?: return
        scope.launch {
            runCatching {
                PageTranslator.evaluateJs(wv, "(function(){ try { localStorage.clear(); } catch(e){} })();")
            }
            refreshSiteData()
        }
    }

    val clearedSummaryFmt = stringResource(R.string.dev_site_data_cleared_report_fmt)

    fun clearAllSiteData() {
        val removedCookiesCount = cookies.size
        val removedLsCount = localStorageItems.size
        deleteAllCookiesForSite()
        val wv = activeWebView
        scope.launch {
            if (wv != null) {
                runCatching {
                    PageTranslator.evaluateJs(
                        wv,
                        "(function(){ try { localStorage.clear(); sessionStorage.clear(); } catch(e){} })();"
                    )
                }
            }
            if (origin.isNotBlank()) {
                runCatching { WebStorage.getInstance().deleteOrigin(origin) }
            }
            onClearWebViewCache()
            refreshSiteData()
            onShowSnackbar(String.format(clearedSummaryFmt, removedCookiesCount, removedLsCount))
        }
    }

    Scaffold(
        containerColor = canvasBg,
        topBar = {
            ExpressiveTopHeader(
                title = stringResource(R.string.dev_row_site_data_title),
                onBack = onBack,
                actions = {
                    IconButton(
                        onClick = { refreshSiteData() },
                        enabled = !activeTab.isNewTab
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = stringResource(R.string.cd_reload)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        if (activeTab.isNewTab) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(canvasBg)
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.dev_site_data_empty_ntp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(canvasBg)
                    .padding(innerPadding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Current site header + One-tap "Clear this site's data"
                item(key = "site_header") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = host.ifBlank { pageUrl },
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Button(
                                onClick = { showClearAllConfirm = true },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("dev_site_data_clear_all_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = stringResource(R.string.dev_site_data_clear_button),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.dev_site_data_clear_button))
                            }
                        }
                    }
                }

                // Cookies section
                item(key = "cookies_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            ExpressiveSettingsSectionTitle(
                                stringResource(R.string.dev_site_data_cookies_section_fmt, cookies.size)
                            )
                        }
                        if (cookies.isNotEmpty()) {
                            TextButton(onClick = { deleteAllCookiesForSite() }) {
                                Text(stringResource(R.string.dev_site_data_delete_all_cookies))
                            }
                        }
                    }
                }

                if (cookies.isEmpty()) {
                    item(key = "cookies_empty") {
                        Text(
                            text = stringResource(R.string.dev_site_data_no_cookies),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                    }
                } else {
                    itemsIndexed(cookies, key = { idx, item -> "cookie_${idx}_${item.name}" }) { index, cookie ->
                        ExpressiveGroupedCard(index = index, totalCount = cookies.size) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = cookie.name,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontFamily = FontFamily.Monospace
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = cookie.value.ifBlank { "\"\"" },
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { deleteSingleCookie(cookie.name) }) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = stringResource(R.string.delete),
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }

                // localStorage section
                item(key = "ls_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            ExpressiveSettingsSectionTitle(
                                stringResource(
                                    R.string.dev_site_data_local_storage_section_fmt,
                                    localStorageItems.size
                                )
                            )
                        }
                        if (localStorageItems.isNotEmpty()) {
                            TextButton(onClick = { clearAllLocalStorageForSite() }) {
                                Text(stringResource(R.string.clear_all))
                            }
                        }
                    }
                }

                if (localStorageItems.isEmpty()) {
                    item(key = "ls_empty") {
                        Text(
                            text = stringResource(R.string.dev_site_data_no_local_storage),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                    }
                } else {
                    itemsIndexed(localStorageItems, key = { _, item -> "ls_${item.key}" }) { index, entry ->
                        val isExpanded = expandedKeys.contains(entry.key)
                        val isLong = entry.value.length > 200
                        val displayedValue = if (isLong && !isExpanded) {
                            entry.value.take(200) + "…"
                        } else {
                            entry.value
                        }
                        ExpressiveGroupedCard(index = index, totalCount = localStorageItems.size) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = isLong) {
                                        if (isExpanded) expandedKeys.remove(entry.key) else expandedKeys.add(entry.key)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.key,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontFamily = FontFamily.Monospace
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = displayedValue,
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { deleteLocalStorageKey(entry.key) }) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = stringResource(R.string.delete),
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(28.dp)) }
            }
        }
    }

    if (showClearAllConfirm) {
        AlertDialog(
            onDismissRequest = { showClearAllConfirm = false },
            title = { Text(stringResource(R.string.dev_site_data_clear_confirm_title)) },
            text = { Text(stringResource(R.string.dev_site_data_clear_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearAllConfirm = false
                        clearAllSiteData()
                    }
                ) {
                    Text(
                        text = stringResource(R.string.dev_site_data_clear_button),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

// ---------------------------------------------------------------------------
// 7. Error Log (Network, SSL, Renderer Crash)
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DevErrorLogScreen(
    entries: List<DeveloperModeTools.DevErrorEntry>,
    onBack: () -> Unit,
    onClearErrors: () -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    val canvasBg = expressiveCanvasColor()
    val context = LocalContext.current
    val expandedIds = remember { mutableStateListOf<Long>() }

    val copiedAllMsg = stringResource(R.string.dev_error_log_copied_all)
    val clearedMsg = stringResource(R.string.dev_error_log_cleared)

    fun copyAll() {
        val text = entries.joinToString("\n") { e ->
            val ts = DeveloperModeTools.formatTimestamp(e.timestampMs)
            "[$ts] [${e.type.badgeLabel}] ${e.code} (${e.description}) - ${e.url}"
        }
        copyTextToClipboard(context, "dev_error_log", text)
        onShowSnackbar(copiedAllMsg)
    }

    Scaffold(
        containerColor = canvasBg,
        topBar = {
            ExpressiveTopHeader(
                title = stringResource(R.string.dev_row_error_log_title),
                onBack = onBack,
                actions = {
                    IconButton(
                        onClick = { copyAll() },
                        enabled = entries.isNotEmpty(),
                        modifier = Modifier.testTag("dev_error_log_copy_all")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = stringResource(R.string.dev_action_copy_all)
                        )
                    }
                    IconButton(
                        onClick = {
                            onClearErrors()
                            onShowSnackbar(clearedMsg)
                        },
                        enabled = entries.isNotEmpty(),
                        modifier = Modifier.testTag("dev_error_log_clear")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = stringResource(R.string.dev_action_clear)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        if (entries.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(canvasBg)
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.dev_error_log_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(canvasBg)
                    .padding(innerPadding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(entries, key = { it.id }) { entry ->
                    val isExpanded = expandedIds.contains(entry.id)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (isExpanded) expandedIds.remove(entry.id) else expandedIds.add(entry.id)
                            }
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.errorContainer
                                ) {
                                    Text(
                                        text = entry.type.badgeLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = entry.code,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = DeveloperModeTools.formatTimestamp(entry.timestampMs),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (entry.description.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = entry.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (entry.url.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = entry.url,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = if (isExpanded) Int.MAX_VALUE else 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun copyTextToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText(label, text))
}
