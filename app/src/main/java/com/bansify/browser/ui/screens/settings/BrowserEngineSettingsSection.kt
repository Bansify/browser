package com.bansify.browser.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Https
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.browser.GeckoEngineController
import com.bansify.browser.data.BrowserEngine
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.GeckoEtpLevel
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.BansifyPillSwitch
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.components.ExpressivePastelIconBadge
import com.bansify.browser.ui.screens.ExpressiveSettingsSectionTitle
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme

@Composable
fun BrowserEngineSettingsSection(
    settings: BrowserSettings,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onOpenGeckoDiagnostics: () -> Unit = {},
    onOpenExtensions: () -> Unit = {}
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val etpBlocked by GeckoEngineController.etpBlockedCount.collectAsState()
    val etpStats by GeckoEngineController.etpStats.collectAsState()
    val installedExtensions by com.bansify.browser.browser.gecko.ExtensionManager.extensions.collectAsState()
    val isGeckoActive = settings.browserEngine == BrowserEngine.GECKOVIEW

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ExpressiveSettingsSectionTitle("Select rendering engine")

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BrowserEngineSelectorCard(
                engine = BrowserEngine.WEBVIEW,
                selected = settings.browserEngine == BrowserEngine.WEBVIEW,
                isDark = isDark,
                highlights = listOf(
                    "Android System Chromium Blink + V8 JavaScript JIT",
                    "Ultra-low RAM overhead & instant cold-start",
                    "Normalized Chrome UA for Cloudflare / Turnstile pass-through"
                ),
                testTag = "engine_card_webview",
                onSelect = {
                    BansifyFeedback.selection()
                    onUpdateSettings { it.copy(browserEngine = BrowserEngine.WEBVIEW) }
                }
            )

            BrowserEngineSelectorCard(
                engine = BrowserEngine.GECKOVIEW,
                selected = settings.browserEngine == BrowserEngine.GECKOVIEW,
                isDark = isDark,
                highlights = listOf(
                    "Mozilla Firefox Quantum (Gecko ${GeckoEngineController.GECKO_RELEASE_VERSION} + SpiderMonkey profile)",
                    "Firefox WebExtensions (.xpi / AMO add-ons) & ETP tracker shield",
                    "Total Cookie Protection (dFPI), Client-Hints stripping & RFP mode",
                    "Note: Independent Mozilla runtime uses more RAM than system WebView"
                ),
                testTag = "engine_card_geckoview",
                onSelect = {
                    BansifyFeedback.selection()
                    onUpdateSettings { it.copy(browserEngine = BrowserEngine.GECKOVIEW) }
                }
            )
        }

        PerSiteEngineRulesSection(
            settings = settings,
            onUpdateSettings = onUpdateSettings
        )

        // Firefox WebExtensions (Add-ons) Manager Launcher Card
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = if (isDark) BansifyTokens.DarkContainerHigh else BansifyTokens.LightContainerHigh,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .clickable {
                    BansifyFeedback.click()
                    onOpenExtensions()
                }
                .testTag("gecko_open_extensions_manager")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExpressivePastelIconBadge(
                    icon = Icons.Outlined.Extension,
                    pastel = BansifyPastelPalette.Purple
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Firefox Extensions (Add-ons)",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${installedExtensions.size} installed • Browse Mozilla Add-ons or import .xpi files",
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "Manage",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        // Live about:gecko Engine Diagnostics Launcher Card
        val context = androidx.compose.ui.platform.LocalContext.current
        val runtimeStatus by com.bansify.browser.browser.gecko.GeckoRuntimeProvider.status.collectAsState()
        val nativePresent = GeckoEngineController.isNativeGeckoArtifactPresent

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = if (isDark) BansifyTokens.DarkContainerHigh else BansifyTokens.LightContainerHigh,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .clickable {
                    BansifyFeedback.click()
                    onOpenGeckoDiagnostics()
                }
                .testTag("gecko_open_about_diagnostics")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExpressivePastelIconBadge(
                    icon = Icons.Outlined.Memory,
                    pastel = if (isGeckoActive) BansifyPastelPalette.Peach else BansifyPastelPalette.Cyan
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Open about:gecko Live Runtime Probe",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Native GeckoView: ${if (nativePresent) "Linked ($runtimeStatus)" else "Missing"} • Inspect DOM tokens & ETP stats",
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "Launch",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        // Real Mozilla GeckoView Smoke Test Launcher Card (Developer Mode only; Dual-Engine builds)
        if (settings.developerOptionsEnabled && com.bansify.browser.BuildConfig.HAS_GECKOVIEW) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = if (isDark) BansifyTokens.DarkContainerHigh else BansifyTokens.LightContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .clickable {
                        BansifyFeedback.click()
                        runCatching {
                            val intent = android.content.Intent(
                                context,
                                com.bansify.browser.ui.dev.GeckoSmokeTestActivity::class.java
                            ).apply {
                                if (context !is android.app.Activity) {
                                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                            }
                            context.startActivity(intent)
                        }
                    }
                    .testTag("gecko_open_smoke_test")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ExpressivePastelIconBadge(
                        icon = Icons.Outlined.Security,
                        pastel = BansifyPastelPalette.Mint
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "GeckoView Native Smoke Test",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Verify isolated GeckoRuntime + GeckoSession rendering on example.com",
                            fontSize = 12.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "Verify",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        ExpressiveSettingsSectionTitle("GeckoView Quantum & ETP controls")

        // Live ETP Counter & 4-Category Bento Breakdown Card
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ExpressivePastelIconBadge(
                        icon = Icons.Outlined.Shield,
                        pastel = if (isGeckoActive) BansifyPastelPalette.Peach else BansifyPastelPalette.Blue
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Gecko ETP Tracker Shield",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "$etpBlocked total trackers intercepted",
                            fontSize = 12.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(
                        onClick = {
                            BansifyFeedback.selection()
                            GeckoEngineController.resetEtpBlockedCount()
                        },
                        enabled = etpBlocked > 0L,
                        modifier = Modifier.testTag("gecko_etp_reset_count")
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reset")
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    EtpMiniStatTile("Cryptominers", etpStats.cryptominers, Modifier.weight(1f), isDark)
                    EtpMiniStatTile("Fingerprinters", etpStats.fingerprinters, Modifier.weight(1f), isDark)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    EtpMiniStatTile("Social Trackers", etpStats.socialTrackers, Modifier.weight(1f), isDark)
                    EtpMiniStatTile("Cross-Site", etpStats.crossSiteTrackers, Modifier.weight(1f), isDark)
                }
            }
        }

        // Enhanced Tracking Protection (ETP) Level Radio Group
        val etpLevels = GeckoEtpLevel.entries
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            etpLevels.forEachIndexed { index, level ->
                ExpressiveGroupedCard(index = index, totalCount = etpLevels.size, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                BansifyFeedback.selection()
                                onUpdateSettings { it.copy(geckoEtpLevel = level) }
                            }
                            .testTag("gecko_etp_level_${level.name.lowercase()}")
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = settings.geckoEtpLevel == level,
                            onClick = {
                                BansifyFeedback.selection()
                                onUpdateSettings { it.copy(geckoEtpLevel = level) }
                            }
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ETP: ${level.label}",
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = level.summary,
                                fontSize = 12.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // GeckoView Hardening Switches
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            ExpressiveGroupedCard(index = 0, totalCount = 3) {
                EngineToggleRow(
                    icon = Icons.Outlined.Cookie,
                    pastel = BansifyPastelPalette.Peach,
                    title = "Total Cookie Protection (dFPI)",
                    subtitle = "Confines cookies to the site where they were created so trackers can't follow you across sites",
                    checked = settings.geckoTotalCookieProtection,
                    testTag = "gecko_switch_tcp",
                    onCheckedChange = { enabled -> onUpdateSettings { it.copy(geckoTotalCookieProtection = enabled) } }
                )
            }
            ExpressiveGroupedCard(index = 1, totalCount = 3) {
                EngineToggleRow(
                    icon = Icons.Outlined.Https,
                    pastel = BansifyPastelPalette.Mint,
                    title = "Gecko HTTPS-Only Mode",
                    subtitle = "Automatically upgrades all main-frame connections to encrypted HTTPS when GeckoView is active",
                    checked = settings.geckoHttpsOnlyMode,
                    testTag = "gecko_switch_https_only",
                    onCheckedChange = { enabled -> onUpdateSettings { it.copy(geckoHttpsOnlyMode = enabled) } }
                )
            }
            ExpressiveGroupedCard(index = 2, totalCount = 3) {
                EngineToggleRow(
                    icon = Icons.Outlined.Fingerprint,
                    pastel = BansifyPastelPalette.Purple,
                    title = "Resist Fingerprinting (RFP)",
                    subtitle = "Normalizes WebGL vendor/renderer, hardwareConcurrency & colorDepth against browser fingerprinting",
                    checked = settings.geckoResistFingerprinting,
                    testTag = "gecko_switch_rfp",
                    onCheckedChange = { enabled -> onUpdateSettings { it.copy(geckoResistFingerprinting = enabled) } }
                )
            }
        }
    }
}

@Composable
private fun EtpMiniStatTile(label: String, count: Long, modifier: Modifier, isDark: Boolean) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isDark) BansifyTokens.DarkContainerHigh else BansifyTokens.LightContainerHigh,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = count.toString(),
                fontSize = 14.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun BrowserEngineSelectorCard(
    engine: BrowserEngine,
    selected: Boolean,
    isDark: Boolean,
    highlights: List<String>,
    testTag: String,
    onSelect: () -> Unit
) {
    val pastel = if (engine == BrowserEngine.GECKOVIEW) {
        BansifyPastelPalette.Peach
    } else {
        BansifyPastelPalette.Cyan
    }
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    }
    val containerColor = if (selected) {
        if (isDark) BansifyTokens.DarkContainerHigh else BansifyTokens.LightContainerHigh
    } else {
        if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = containerColor,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(22.dp)
            )
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onSelect)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(pastel.container),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (engine == BrowserEngine.GECKOVIEW) {
                            Icons.Outlined.Security
                        } else {
                            Icons.Outlined.Bolt
                        },
                        contentDescription = null,
                        tint = pastel.onContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = engine.shortLabel,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = pastel.container
                        ) {
                            Text(
                                text = engine.badgeLabel,
                                color = pastel.onContainer,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = engine.engineFamily,
                        fontSize = 12.5.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (selected) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = "Active engine",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                } else {
                    RadioButton(selected = false, onClick = onSelect)
                }
            }

            Text(
                text = engine.subtitle,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                highlights.forEach { bullet ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Memory,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = bullet,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EngineToggleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    pastel: com.bansify.browser.ui.components.BansifyPastelPair,
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                BansifyFeedback.selection()
                onCheckedChange(!checked)
            }
            .testTag(testTag)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ExpressivePastelIconBadge(icon = icon, pastel = pastel)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                fontSize = 12.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        BansifyPillSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}
