package com.bansify.browser.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.browser.gecko.ExtensionActionController
import com.bansify.browser.browser.gecko.ExtensionManager
import com.bansify.browser.data.BrowserEngine
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.feedback.stepScrollSound
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.BansifyPillSwitch
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.components.ExpressivePastelHeroHeader
import com.bansify.browser.ui.components.ExpressivePastelIconBadge
import com.bansify.browser.ui.components.bansifyPastelPair
import com.bansify.browser.ui.components.drawAmbientSettingsCanvas
import com.bansify.browser.ui.components.expressiveCanvasColor
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import org.mozilla.geckoview.WebExtension

/**
 * Firefox Extensions (Add-ons) Manager Screen (Phase 3.4).
 *
 * Allows users to:
 * 1. Browse & one-tap install extensions from the official Mozilla Add-ons store (`addons.mozilla.org`)
 *    inside a real GeckoView tab.
 * 2. Import local `.xpi` / `.zip` extension packages with PK-ZIP signature + manifest inspection.
 * 3. View installed extensions, open their Dashboard/Settings or Popup Panel, inspect permissions,
 *    toggle enable/disable, toggle Private Browsing (Incognito) access, or uninstall cleanly.
 */
@Composable
fun ExtensionsScreen(
    settings: BrowserSettings,
    onBack: () -> Unit,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onBrowseAmoInGeckoTab: (String) -> Unit,
    onOpenExtensionPage: (url: String, title: String) -> Unit = { url, _ -> onBrowseAmoInGeckoTab(url) },
    onOpenExtensionPopup: (WebExtension) -> Unit = {},
    onShowSnackbar: (String) -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val isDark = LocalIsDarkBrowserTheme.current
    val canvasBg = expressiveCanvasColor()

    val extensions by ExtensionManager.extensions.collectAsState()
    val extensionIcons by ExtensionActionController.extensionIcons.collectAsState()
    val actionSnapshots by ExtensionActionController.actionSnapshots.collectAsState()
    val isInstalling by ExtensionManager.isInstalling.collectAsState()
    val statusMessage by ExtensionManager.lastStatusMessage.collectAsState()

    var expandedExtensionId by remember { mutableStateOf<String?>(null) }
    var extensionToRemove by remember { mutableStateOf<WebExtension?>(null) }

    LaunchedEffect(Unit) {
        ExtensionManager.ensureBound(context)
        ExtensionManager.refresh()
    }

    LaunchedEffect(statusMessage) {
        val msg = statusMessage ?: return@LaunchedEffect
        onShowSnackbar(msg)
        ExtensionManager.clearStatusMessage()
    }

    val xpiPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            ExtensionManager.importXpiFromContentUri(context, uri) { result ->
                result.onFailure { err ->
                    onShowSnackbar(err.message ?: "Failed to import .xpi extension")
                }
            }
        }
    }

    val isGeckoDefault = settings.browserEngine == BrowserEngine.GECKOVIEW

    Scaffold(
        containerColor = canvasBg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(canvasBg)
                .drawBehind {
                    drawAmbientSettingsCanvas(
                        isDark = isDark,
                        primaryPastel = BansifyPastelPalette.Peach,
                        includeTopGradientWash = true
                    )
                }
                .stepScrollSound()
                .padding(innerPadding)
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "extensions_header") {
                ExpressivePastelHeroHeader(
                    title = "Extensions",
                    subtitle = "Firefox WebExtensions (AMO store & .xpi packages) powered by Mozilla GeckoView",
                    icon = Icons.Outlined.Extension,
                    pastel = BansifyPastelPalette.Peach,
                    badgeText = "${extensions.size} INSTALLED",
                    onBack = onBack,
                    backButtonTestTag = "extensions_back_btn",
                    inScrollableList = true
                )
            }

            // Engine prompt card if user currently has WebView selected as default
            if (!isGeckoDefault) {
                item(key = "extensions_engine_prompt") {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (isDark) BansifyTokens.DarkContainerHigh else BansifyTokens.LightContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("extensions_enable_gecko_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ExpressivePastelIconBadge(
                                icon = Icons.Outlined.Security,
                                pastel = BansifyPastelPalette.Peach
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "GeckoView Engine Required for Extensions",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Switch default rendering engine to GeckoView so installed extensions run on all new tabs.",
                                    fontSize = 12.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            FilledTonalButton(
                                onClick = {
                                    BansifyFeedback.selection()
                                    onUpdateSettings { it.copy(browserEngine = BrowserEngine.GECKOVIEW) }
                                    onShowSnackbar("Switched default engine to Mozilla GeckoView")
                                },
                                modifier = Modifier.testTag("extensions_switch_to_gecko_btn")
                            ) {
                                Text("Enable")
                            }
                        }
                    }
                }
            }

            // Top Action Buttons: Browse Mozilla Add-ons Store + Import .xpi file
            item(key = "extensions_actions_row") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            BansifyFeedback.click()
                            onBrowseAmoInGeckoTab(ExtensionManager.AMO_ANDROID_STORE_URL)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("extensions_browse_amo_btn"),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.TravelExplore,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Browse AMO Store",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    FilledTonalButton(
                        onClick = {
                            BansifyFeedback.click()
                            xpiPickerLauncher.launch(arrayOf("*/*"))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("extensions_import_xpi_btn"),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FileOpen,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Import .xpi File",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (isInstalling) {
                item(key = "extensions_installing_banner") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Text(
                                text = "Verifying & installing Firefox WebExtension...",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Quick Recommended AMO Extensions Strip
            item(key = "extensions_featured_amo") {
                ExpressiveSettingsSectionTitle("Popular on Mozilla Add-ons")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickAmoChip(
                        label = "uBlock Origin",
                        slugUrl = "https://addons.mozilla.org/en-US/android/addon/ublock-origin/",
                        modifier = Modifier.weight(1f),
                        onClick = onBrowseAmoInGeckoTab
                    )
                    QuickAmoChip(
                        label = "Dark Reader",
                        slugUrl = "https://addons.mozilla.org/en-US/android/addon/darkreader/",
                        modifier = Modifier.weight(1f),
                        onClick = onBrowseAmoInGeckoTab
                    )
                    QuickAmoChip(
                        label = "Privacy Badger",
                        slugUrl = "https://addons.mozilla.org/en-US/android/addon/privacy-badger17/",
                        modifier = Modifier.weight(1f),
                        onClick = onBrowseAmoInGeckoTab
                    )
                }
            }

            item(key = "extensions_installed_section_title") {
                ExpressiveSettingsSectionTitle("Installed extensions (${extensions.size})")
            }

            if (extensions.isEmpty()) {
                item(key = "extensions_empty_state") {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("extensions_empty_state_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(BansifyPastelPalette.Peach.container),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Extension,
                                    contentDescription = null,
                                    tint = BansifyPastelPalette.Peach.onContainer,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Text(
                                text = "No Firefox extensions installed yet",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Browse official add-ons from addons.mozilla.org or import a signed .xpi package from your device.",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(extensions, key = { _, ext -> ext.id }) { index, ext ->
                    val isExpanded = expandedExtensionId == ext.id
                    val snapshot = actionSnapshots[ext.id]
                    val iconBmp = snapshot?.iconBitmap ?: extensionIcons[ext.id]
                    InstalledExtensionCard(
                        extension = ext,
                        iconBitmap = iconBmp,
                        hasInteractiveAction = snapshot?.hasAction == true && snapshot.enabled,
                        index = index,
                        totalCount = extensions.size,
                        expanded = isExpanded,
                        onToggleExpand = {
                            BansifyFeedback.click()
                            expandedExtensionId = if (isExpanded) null else ext.id
                        },
                        onOpenDashboard = { url, title ->
                            BansifyFeedback.click()
                            onOpenExtensionPage(url, title)
                        },
                        onOpenPanel = {
                            BansifyFeedback.click()
                            onOpenExtensionPopup(ext)
                        },
                        onToggleEnabled = { enabled ->
                            BansifyFeedback.selection()
                            ExtensionManager.setEnabled(context, ext, enabled) { res ->
                                res.onFailure { e ->
                                    onShowSnackbar(e.message ?: "Failed to update extension state")
                                }
                            }
                        },
                        onTogglePrivateBrowsing = { allowed ->
                            BansifyFeedback.selection()
                            ExtensionManager.setAllowedInPrivateBrowsing(context, ext, allowed) { res ->
                                res.onFailure { e ->
                                    onShowSnackbar(e.message ?: "Failed to update private browsing permission")
                                }
                            }
                        },
                        onRequestRemove = {
                            BansifyFeedback.click()
                            extensionToRemove = ext
                        }
                    )
                }
            }
        }
    }

    extensionToRemove?.let { target ->
        val name = target.metaData?.name?.takeIf { it.isNotBlank() } ?: target.id
        AlertDialog(
            onDismissRequest = { extensionToRemove = null },
            title = { Text("Remove \"$name\"?") },
            text = {
                Text("This will uninstall the extension and remove its stored data from GeckoView.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val ext = target
                        extensionToRemove = null
                        ExtensionManager.uninstall(context, ext) { res ->
                            res.onFailure { e ->
                                onShowSnackbar(e.message ?: "Failed to remove extension")
                            }
                        }
                    },
                    modifier = Modifier.testTag("extension_remove_confirm_btn")
                ) {
                    Text("Remove", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { extensionToRemove = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun QuickAmoChip(
    label: String,
    slugUrl: String,
    modifier: Modifier = Modifier,
    onClick: (String) -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isDark) BansifyTokens.DarkContainerHigh else BansifyTokens.LightContainerHigh,
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable {
                BansifyFeedback.click()
                onClick(slugUrl)
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun InstalledExtensionCard(
    extension: WebExtension,
    iconBitmap: Bitmap?,
    hasInteractiveAction: Boolean,
    index: Int,
    totalCount: Int,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onOpenDashboard: (url: String, title: String) -> Unit,
    onOpenPanel: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onTogglePrivateBrowsing: (Boolean) -> Unit,
    onRequestRemove: () -> Unit
) {
    val meta = extension.metaData
    val name = meta?.name?.takeIf { it.isNotBlank() } ?: extension.id
    val version = meta?.version.orEmpty()
    val description = meta?.description?.takeIf { it.isNotBlank() } ?: "Firefox WebExtension (${extension.id})"
    val isEnabled = meta?.enabled ?: true
    val isAllowedInPrivate = meta?.allowedInPrivateBrowsing ?: false
    val optionsUrl = meta?.optionsPageUrl?.takeIf { it.isNotBlank() }
    val imageBitmap = remember(iconBitmap) { iconBitmap?.asImageBitmap() }
    val rawPermissions = remember(extension.id, meta) {
        val perms = meta?.permissions?.toList().orEmpty()
        val origins = meta?.origins?.toList().orEmpty()
        (perms + origins).map { ExtensionManager.formatPermissionLabel(it) }.distinct()
    }

    ExpressiveGroupedCard(
        index = index,
        totalCount = totalCount,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("extension_item_${extension.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggleExpand() }
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (imageBitmap != null) {
                    val pastel = bansifyPastelPair(index)
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(pastel.container),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = imageBitmap,
                            contentDescription = name,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                } else {
                    ExpressivePastelIconBadge(
                        icon = Icons.Outlined.Extension,
                        pastel = bansifyPastelPair(index)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = name,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (version.isNotBlank()) {
                            Text(
                                text = "v$version",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = description,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if (expanded) 4 else 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                BansifyPillSwitch(
                    checked = isEnabled,
                    onCheckedChange = onToggleEnabled
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = if (expanded) "Collapse details" else "Expand details",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isEnabled && (optionsUrl != null || hasInteractiveAction)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (optionsUrl != null) {
                                FilledTonalButton(
                                    onClick = { onOpenDashboard(optionsUrl, name) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("extension_open_dashboard_btn_${extension.id}"),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Tune,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Dashboard / Settings", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (hasInteractiveAction) {
                                FilledTonalButton(
                                    onClick = onOpenPanel,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("extension_open_panel_btn_${extension.id}"),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Extension,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Open Panel", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }

                    Text(
                        text = "ID: ${extension.id}",
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Allow in Private Browsing (Incognito) toggle — secure default OFF
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                            .clickable { onTogglePrivateBrowsing(!isAllowedInPrivate) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Public,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Run in Incognito (Private tabs)",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Allow this extension to access pages in private GeckoView tabs",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        BansifyPillSwitch(
                            checked = isAllowedInPrivate,
                            onCheckedChange = onTogglePrivateBrowsing
                        )
                    }

                    if (rawPermissions.isNotEmpty()) {
                        Text(
                            text = "Permissions (${rawPermissions.size})",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            rawPermissions.forEach { perm ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Lock,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = perm,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = onRequestRemove,
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier.testTag("extension_remove_btn_${extension.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Remove Extension")
                        }
                    }
                }
            }
        }
    }
}
