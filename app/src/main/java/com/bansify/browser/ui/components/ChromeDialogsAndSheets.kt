package com.bansify.browser.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bansify.browser.R
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.JsDialogState
import com.bansify.browser.data.ShortcutEntity
import com.bansify.browser.ui.theme.SecureGreen

import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Switch
import com.bansify.browser.browser.GeckoEngineController
import com.bansify.browser.data.BrowserEngine

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageInfoBottomSheet(
    tab: BrowserTab,
    cookiesAllowed: Boolean,
    globalEngine: BrowserEngine = BrowserEngine.WEBVIEW,
    siteEngineRule: BrowserEngine? = null,
    onSelectTabEngineOverride: (BrowserEngine?) -> Unit = {},
    onSelectSiteEngineRule: (BrowserEngine?) -> Unit = {},
    onToggleSiteGeckoEtp: (Boolean) -> Unit = {},
    onOpenEngineSettings: () -> Unit = {},
    onDismiss: () -> Unit,
    onClearSiteData: () -> Unit,
    onOpenSiteSettings: () -> Unit,
    onShareUrl: () -> Unit
) {
    val host = remember(tab.url) { UrlUtils.extractDisplayHost(tab.url).ifBlank { tab.title } }
    val effectiveEngine = tab.engineOverride ?: siteEngineRule ?: globalEngine
    var etpEnabledOnSite by remember(host) {
        mutableStateOf(!GeckoEngineController.isHostEtpBypassed(host))
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 20.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
                Text(
                    text = host,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = tab.url,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)

            // Connection security row
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (tab.isSecure) Icons.Outlined.Lock else Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = if (tab.isSecure) SecureGreen else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column {
                    Text(
                        text = stringResource(if (tab.isSecure) R.string.connection_secure else R.string.connection_not_secure),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(if (tab.isSecure) R.string.page_info_secure_description else R.string.page_info_insecure_description),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Per-tab Rendering Engine override & Per-Domain Auto-Rule row (Dual-Engine builds only)
            if (com.bansify.browser.BuildConfig.HAS_GECKOVIEW) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Memory,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Tab engine: ${effectiveEngine.shortLabel} (${effectiveEngine.badgeLabel})",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = when {
                                    tab.engineOverride != null -> "Pinned to ${effectiveEngine.shortLabel} for this tab"
                                    siteEngineRule != null -> "Auto-rule for $host (${siteEngineRule.shortLabel})"
                                    else -> "Using default (${globalEngine.shortLabel})"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = { onDismiss(); onOpenEngineSettings() }) {
                            Text("Configure")
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(start = 38.dp)) {
                        FilterChip(
                            selected = tab.engineOverride == null,
                            onClick = { onSelectTabEngineOverride(null) },
                            label = { Text("Default") },
                            modifier = Modifier.testTag("page_info_engine_default")
                        )
                        FilterChip(
                            selected = tab.engineOverride == BrowserEngine.WEBVIEW,
                            onClick = { onSelectTabEngineOverride(BrowserEngine.WEBVIEW) },
                            label = { Text("WebView") },
                            modifier = Modifier.testTag("page_info_engine_webview")
                        )
                        FilterChip(
                            selected = tab.engineOverride == BrowserEngine.GECKOVIEW,
                            onClick = { onSelectTabEngineOverride(BrowserEngine.GECKOVIEW) },
                            label = { Text("GeckoView") },
                            modifier = Modifier.testTag("page_info_engine_geckoview")
                        )
                    }

                    if (host.isNotBlank() && tab.url.startsWith("http", ignoreCase = true)) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Always open $host with:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 38.dp)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(start = 38.dp)) {
                            FilterChip(
                                selected = siteEngineRule == null,
                                onClick = { onSelectSiteEngineRule(null) },
                                label = { Text("Global") },
                                modifier = Modifier.testTag("page_info_site_rule_default")
                            )
                            FilterChip(
                                selected = siteEngineRule == BrowserEngine.WEBVIEW,
                                onClick = { onSelectSiteEngineRule(BrowserEngine.WEBVIEW) },
                                label = { Text("Always WebView") },
                                modifier = Modifier.testTag("page_info_site_rule_webview")
                            )
                            FilterChip(
                                selected = siteEngineRule == BrowserEngine.GECKOVIEW,
                                onClick = { onSelectSiteEngineRule(BrowserEngine.GECKOVIEW) },
                                label = { Text("Always Gecko") },
                                modifier = Modifier.testTag("page_info_site_rule_geckoview")
                            )
                        }
                    }
                }

                // Per-Site Gecko ETP Shield toggle when GeckoView is active
                if (effectiveEngine == BrowserEngine.GECKOVIEW && host.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Gecko Enhanced Tracking Protection",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (etpEnabledOnSite) "Active on $host" else "Bypassed for $host",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = etpEnabledOnSite,
                            onCheckedChange = { enabled ->
                                etpEnabledOnSite = enabled
                                GeckoEngineController.setHostEtpBypassed(host, bypassed = !enabled)
                                onToggleSiteGeckoEtp(enabled)
                            },
                            modifier = Modifier.testTag("page_info_gecko_etp_switch")
                        )
                    }
                }
            }

            // Cookies & site data
            Row(
                modifier = Modifier.fillMaxWidth().clickable(onClick = onClearSiteData)
                    .testTag("page_info_clear_cookies").padding(horizontal = 24.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Cookie, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = stringResource(R.string.cookies_and_site_data), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        text = stringResource(if (cookiesAllowed && !tab.isIncognito) R.string.page_info_cookies_allowed_subtitle else R.string.page_info_cookies_restricted_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(Icons.Outlined.DeleteOutline, contentDescription = stringResource(R.string.cd_clear_site_data), tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }

            // Site Settings
            Row(
                modifier = Modifier.fillMaxWidth().clickable { onDismiss(); onOpenSiteSettings() }
                    .testTag("page_info_site_settings").padding(horizontal = 24.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
                Spacer(modifier = Modifier.width(16.dp))
                Text(text = stringResource(R.string.site_settings_title), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            }

            // Share
            Row(
                modifier = Modifier.fillMaxWidth().clickable { onDismiss(); onShareUrl() }.padding(horizontal = 24.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Share, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
                Spacer(modifier = Modifier.width(16.dp))
                Text(text = stringResource(R.string.page_info_share_link), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
fun BookmarkEditDialog(
    bookmark: BookmarkEntity,
    onDismiss: () -> Unit,
    onSave: (id: Long, title: String, url: String, folder: String) -> Unit,
    onDelete: ((Long) -> Unit)? = null
) {
    var title by remember(bookmark) { mutableStateOf(bookmark.title) }
    var url by remember(bookmark) { mutableStateOf(bookmark.url) }
    var folder by remember(bookmark) { mutableStateOf(bookmark.folder) }
    val folderOptions = listOf(
        "Mobile bookmarks" to R.string.bookmark_folder_mobile_short,
        "Favorites" to R.string.bookmark_folder_favorites,
        "Reading list" to R.string.bookmark_folder_reading_list
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(
                    if (bookmark.id == 0L) R.string.bookmark_add_title else R.string.bookmark_edit_title
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.field_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(stringResource(R.string.field_url)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = stringResource(R.string.field_folder),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    folderOptions.forEach { (key, labelRes) ->
                        FilterChip(
                            selected = folder == key,
                            onClick = { folder = key },
                            label = {
                                Text(
                                    text = stringResource(labelRes),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (url.isNotBlank()) {
                        val normalized = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
                        onSave(bookmark.id, title.ifBlank { normalized }, normalized, folder)
                    }
                }
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            Row {
                if (bookmark.id != 0L && onDelete != null) {
                    TextButton(onClick = {
                        onDelete(bookmark.id)
                        onDismiss()
                    }) {
                        Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.cancel))
                }
            }
        }
    )
}

@Composable
fun ShortcutDialog(
    initial: ShortcutEntity? = null,
    onDismiss: () -> Unit,
    onSave: (title: String, url: String) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    var title by remember(initial) { mutableStateOf(initial?.title.orEmpty()) }
    var url by remember(initial) { mutableStateOf(initial?.url.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (initial == null) R.string.shortcut_add_title else R.string.shortcut_edit_title
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.field_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(stringResource(R.string.field_url)) },
                    placeholder = { Text(stringResource(R.string.url_placeholder_example)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (url.isNotBlank()) {
                        onSave(title.trim(), url.trim())
                    }
                }
            ) {
                Text(stringResource(R.string.done))
            }
        },
        dismissButton = {
            Row {
                if (initial != null && onDelete != null) {
                    TextButton(onClick = {
                        onDelete()
                        onDismiss()
                    }) {
                        Text(stringResource(R.string.remove), color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.cancel))
                }
            }
        }
    )
}

@Composable
fun WebViewJsDialog(dialog: JsDialogState, onDismiss: () -> Unit) {
    val pageDefault = stringResource(R.string.js_dialog_page_default)
    when (dialog) {
        is JsDialogState.Alert -> {
            val host = UrlUtils.extractDisplayHost(dialog.url).ifBlank { pageDefault }
            AlertDialog(
                onDismissRequest = { dialog.result.cancel(); onDismiss() },
                title = { Text(stringResource(R.string.js_dialog_host_says_fmt, host)) },
                text = { Text(dialog.message) },
                confirmButton = {
                    TextButton(onClick = { dialog.result.confirm(); onDismiss() }) { Text(stringResource(R.string.ok)) }
                }
            )
        }
        is JsDialogState.Confirm -> {
            val host = UrlUtils.extractDisplayHost(dialog.url).ifBlank { pageDefault }
            AlertDialog(
                onDismissRequest = { dialog.result.cancel(); onDismiss() },
                title = { Text(stringResource(R.string.js_dialog_host_says_fmt, host)) },
                text = { Text(dialog.message) },
                confirmButton = {
                    TextButton(onClick = { dialog.result.confirm(); onDismiss() }) { Text(stringResource(R.string.ok)) }
                },
                dismissButton = {
                    TextButton(onClick = { dialog.result.cancel(); onDismiss() }) { Text(stringResource(R.string.cancel)) }
                }
            )
        }
        is JsDialogState.Prompt -> {
            var input by remember(dialog) { mutableStateOf(dialog.defaultValue) }
            val host = UrlUtils.extractDisplayHost(dialog.url).ifBlank { pageDefault }
            AlertDialog(
                onDismissRequest = { dialog.result.cancel(); onDismiss() },
                title = { Text(stringResource(R.string.js_dialog_host_says_fmt, host)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(dialog.message)
                        OutlinedTextField(value = input, onValueChange = { input = it }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                },
                confirmButton = {
                    TextButton(onClick = { dialog.result.confirm(input); onDismiss() }) { Text(stringResource(R.string.ok)) }
                },
                dismissButton = {
                    TextButton(onClick = { dialog.result.cancel(); onDismiss() }) { Text(stringResource(R.string.cancel)) }
                }
            )
        }
    }
}
