package com.bansify.browser.ui.screens

import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bansify.browser.R
import com.bansify.browser.browser.DeveloperModeTools
import com.bansify.browser.browser.PageTranslator
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.components.ExpressiveTopHeader
import com.bansify.browser.ui.components.expressiveCanvasColor
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DevSiteDataScreen(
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
