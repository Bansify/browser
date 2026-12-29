package com.bansify.browser.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bansify.browser.R
import com.bansify.browser.browser.DeveloperModeTools
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.BansifyPillSwitch
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.components.ExpressivePastelHeroHeader
import com.bansify.browser.ui.components.ExpressiveTopHeader
import com.bansify.browser.ui.components.drawAmbientSettingsCanvas
import com.bansify.browser.ui.components.expressiveCanvasColor
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme

/**
 * Website Network, HTTP & SSL Error Log screen inside Website Developer Options.
 * Strictly displays website loading errors (no app crash logs or crash recovery preview).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DevErrorLogScreen(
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
    val hasAnyLogs = entries.isNotEmpty()

    fun copyAll() {
        val webErrorsText = entries.joinToString("\n") { e ->
            val ts = DeveloperModeTools.formatTimestamp(e.timestampMs)
            "[$ts] [${e.type.badgeLabel}] ${e.code} (${e.description}) - ${e.url}"
        }
        copyTextToClipboard(context, "dev_error_log", webErrorsText)
        onShowSnackbar(copiedAllMsg)
    }

    Scaffold(
        containerColor = canvasBg,
        topBar = {
            ExpressiveTopHeader(
                title = "Network log",
                onBack = onBack
            )
        }
    ) { innerPadding ->
        if (!hasAnyLogs) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(canvasBg)
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No website network or SSL errors recorded",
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
                item(key = "web_errors_section_title") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "WEBSITE NETWORK / SSL / HTTP LOGS (${entries.size})",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { copyAll() },
                            modifier = Modifier.testTag("dev_error_log_copy_all")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = stringResource(R.string.dev_action_copy_all),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                onClearErrors()
                                onShowSnackbar(clearedMsg)
                            },
                            modifier = Modifier.testTag("dev_error_log_clear")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = stringResource(R.string.dev_action_clear),
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DevRemoteDebuggingScreen(
    settings: BrowserSettings,
    onBack: () -> Unit,
    onSetRemoteDebuggingEnabled: (Boolean) -> Unit
) {
    val isDarkRemoteDebug = LocalIsDarkBrowserTheme.current
    val canvasBg = expressiveCanvasColor()
    Scaffold(
        containerColor = canvasBg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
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
                .padding(innerPadding)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp)
            ) {
                ExpressivePastelHeroHeader(
                    title = "Remote debug",
                    subtitle = stringResource(R.string.dev_row_remote_debugging_desc),
                    icon = Icons.Outlined.BugReport,
                    pastel = BansifyPastelPalette.Purple,
                    onBack = onBack,
                    inScrollableList = true
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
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
}

internal fun copyTextToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText(label, text))
}
