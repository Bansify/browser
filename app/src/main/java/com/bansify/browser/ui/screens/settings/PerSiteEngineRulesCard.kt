package com.bansify.browser.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.data.BrowserEngine
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.ExpressivePastelIconBadge
import com.bansify.browser.ui.screens.ExpressiveSettingsSectionTitle
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme

/**
 * Per-Site Engine Auto-Rules section in Settings -> Browser Engine.
 * Lets the user assign specific domains (e.g. `addons.mozilla.org`, `youtube.com`) to always
 * load in either Android WebView (Blink) or Mozilla GeckoView (Quantum) automatically.
 */
@Composable
fun PerSiteEngineRulesSection(
    settings: BrowserSettings,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    var showAddRuleDialog by remember { mutableStateOf(false) }
    val rules = settings.siteEngineRules.entries.toList()

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ExpressiveSettingsSectionTitle("Per-site engine auto-rules")

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ExpressivePastelIconBadge(
                        icon = Icons.Outlined.Language,
                        pastel = BansifyPastelPalette.Blue
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Domain Engine Routing",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (rules.isEmpty()) {
                                "Automatically switch between WebView and GeckoView for specific sites"
                            } else {
                                "${rules.size} custom domain rule(s) active"
                            },
                            fontSize = 12.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(
                        onClick = {
                            BansifyFeedback.click()
                            showAddRuleDialog = true
                        },
                        modifier = Modifier.testTag("add_site_engine_rule_btn")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add site")
                    }
                }

                if (rules.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        rules.forEach { (host, engine) ->
                            val badgePastel = if (engine == BrowserEngine.GECKOVIEW) {
                                BansifyPastelPalette.Peach
                            } else {
                                BansifyPastelPalette.Cyan
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isDark) BansifyTokens.DarkContainerHigh else BansifyTokens.LightContainerHigh,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(badgePastel.container),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = host.take(1).uppercase(),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = badgePastel.onContainer
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = host,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = badgePastel.container,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                BansifyFeedback.selection()
                                                val toggled = if (engine == BrowserEngine.WEBVIEW) {
                                                    BrowserEngine.GECKOVIEW
                                                } else {
                                                    BrowserEngine.WEBVIEW
                                                }
                                                onUpdateSettings { current ->
                                                    current.copy(siteEngineRules = current.siteEngineRules + (host to toggled))
                                                }
                                            }
                                    ) {
                                        Text(
                                            text = engine.badgeLabel,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold,
                                            color = badgePastel.onContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    IconButton(
                                        onClick = {
                                            BansifyFeedback.click()
                                            onUpdateSettings { current ->
                                                current.copy(siteEngineRules = current.siteEngineRules - host)
                                            }
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = "Remove rule",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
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

    if (showAddRuleDialog) {
        var hostInput by remember { mutableStateOf("") }
        var selectedEngine by remember { mutableStateOf(BrowserEngine.GECKOVIEW) }

        AlertDialog(
            onDismissRequest = { showAddRuleDialog = false },
            title = { Text("Add per-site engine rule") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = hostInput,
                        onValueChange = { hostInput = it },
                        label = { Text("Domain (e.g. youtube.com)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = selectedEngine == BrowserEngine.WEBVIEW,
                            onClick = { selectedEngine = BrowserEngine.WEBVIEW },
                            label = { Text("WebView (Blink)") }
                        )
                        FilterChip(
                            selected = selectedEngine == BrowserEngine.GECKOVIEW,
                            onClick = { selectedEngine = BrowserEngine.GECKOVIEW },
                            label = { Text("GeckoView (Quantum)") }
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleanHost = BrowserSettings.normalizeRuleHost(hostInput)
                        if (cleanHost.isNotBlank()) {
                            onUpdateSettings { current ->
                                current.copy(siteEngineRules = current.siteEngineRules + (cleanHost to selectedEngine))
                            }
                            showAddRuleDialog = false
                        }
                    },
                    enabled = BrowserSettings.normalizeRuleHost(hostInput).isNotBlank()
                ) {
                    Text("Save rule")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddRuleDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
