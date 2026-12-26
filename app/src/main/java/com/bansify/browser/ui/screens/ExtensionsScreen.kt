package com.bansify.browser.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.browser.gecko.ExtensionActionController
import com.bansify.browser.browser.gecko.ExtensionManager
import com.bansify.browser.browser.gecko.UserscriptManager
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.feedback.stepScrollSound
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.DEFAULT_USERSCRIPT_TEMPLATE
import com.bansify.browser.ui.components.ExpressivePastelHeroHeader
import com.bansify.browser.ui.components.InstalledUserscriptCard
import com.bansify.browser.ui.components.drawAmbientSettingsCanvas
import com.bansify.browser.ui.components.expressiveCanvasColor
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
@Suppress("UNUSED_PARAMETER")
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
    val defaultStatuses by ExtensionManager.defaultExtensionStatuses.collectAsState()
    val extensionIcons by ExtensionActionController.extensionIcons.collectAsState()
    val actionSnapshots by ExtensionActionController.actionSnapshots.collectAsState()
    val isInstalling by ExtensionManager.isInstalling.collectAsState()
    val statusMessage by ExtensionManager.lastStatusMessage.collectAsState()
    val userscripts by UserscriptManager.scripts.collectAsState()
    val userscriptStatusMessage by UserscriptManager.lastStatusMessage.collectAsState()

    val installedById = remember(extensions) { extensions.associateBy { it.id } }
    val customExtensions = remember(extensions) {
        extensions.filter { !ExtensionManager.isDefaultExtension(it.id) }
    }

    var expandedExtensionId by remember { mutableStateOf<String?>(null) }
    var extensionToRemove by remember { mutableStateOf<WebExtension?>(null) }
    var expandedUserscriptId by remember { mutableStateOf<String?>(null) }
    var userscriptToRemove by remember { mutableStateOf<UserscriptManager.InstalledUserscript?>(null) }
    var editorTargetScript by remember { mutableStateOf<UserscriptManager.InstalledUserscript?>(null) }
    var editorInitialCode by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        ExtensionManager.ensureBound(context)
        ExtensionManager.refresh()
        UserscriptManager.ensureLoaded(context)
    }

    LaunchedEffect(statusMessage) {
        val msg = statusMessage ?: return@LaunchedEffect
        onShowSnackbar(msg)
        ExtensionManager.clearStatusMessage()
    }

    LaunchedEffect(userscriptStatusMessage) {
        val msg = userscriptStatusMessage ?: return@LaunchedEffect
        onShowSnackbar(msg)
        UserscriptManager.clearStatusMessage()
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

    val scriptPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            UserscriptManager.importFromContentUri(context, uri) { result ->
                result.onFailure { err ->
                    onShowSnackbar(err.message ?: "Failed to import .user.js userscript")
                }
            }
        }
    }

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
                        isDark = isDark,
                        primaryPastel = BansifyPastelPalette.Peach,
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
                    title = "Extensions",
                    subtitle = "Firefox WebExtensions (AMO store & .xpi packages) and .user.js Userscripts powered by Mozilla GeckoView",
                    icon = Icons.Outlined.Extension,
                    pastel = BansifyPastelPalette.Peach,
                    onBack = onBack,
                    backButtonTestTag = "extensions_back_btn",
                    inScrollableList = true
                )
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .stepScrollSound(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {

            item(key = "extensions_actions_row") {
                ExtensionsActionsRow(
                    onBrowseAmo = { onBrowseAmoInGeckoTab(ExtensionManager.AMO_ANDROID_STORE_URL) },
                    onImportXpi = { xpiPickerLauncher.launch(arrayOf("*/*")) },
                    onImportUserscript = { scriptPickerLauncher.launch(arrayOf("*/*")) },
                    onNewUserscript = {
                        editorTargetScript = null
                        editorInitialCode = DEFAULT_USERSCRIPT_TEMPLATE
                    }
                )
            }

            if (isInstalling) {
                item(key = "extensions_installing_banner") {
                    ExtensionsInstallingBanner(isDark = isDark)
                }
            }

            item(key = "extensions_default_section_title") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    ExpressiveSettingsSectionTitle(ExtensionManager.DEFAULT_EXTENSIONS_CATEGORY)
                    Text(
                        text = "Auto-installed & ON by default for every user after install — keeps your app download lightweight.",
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            itemsIndexed(
                items = ExtensionManager.DEFAULT_EXTENSIONS,
                key = { _, spec -> "default_${spec.id}" }
            ) { index, spec ->
                val status = defaultStatuses[spec.id]
                val installedExt = installedById[spec.id] ?: status?.installedExtension
                if (installedExt != null) {
                    val isExpanded = expandedExtensionId == installedExt.id
                    val snapshot = actionSnapshots[installedExt.id]
                    val iconBmp = snapshot?.iconBitmap ?: extensionIcons[installedExt.id]
                    InstalledExtensionCard(
                        extension = installedExt,
                        isDefaultExtension = true,
                        iconBitmap = iconBmp,
                        hasInteractiveAction = snapshot?.hasAction == true && snapshot.enabled,
                        index = index,
                        totalCount = ExtensionManager.DEFAULT_EXTENSIONS.size,
                        expanded = isExpanded,
                        onToggleExpand = {
                            BansifyFeedback.click()
                            expandedExtensionId = if (isExpanded) null else installedExt.id
                        },
                        onOpenDashboard = { url, title ->
                            BansifyFeedback.click()
                            onOpenExtensionPage(url, title)
                        },
                        onOpenPanel = {
                            BansifyFeedback.click()
                            onOpenExtensionPopup(installedExt)
                        },
                        onToggleEnabled = { enabled ->
                            BansifyFeedback.selection()
                            ExtensionManager.setEnabled(context, installedExt, enabled) { res ->
                                res.onFailure { e ->
                                    onShowSnackbar(e.message ?: "Failed to update extension state")
                                }
                            }
                        },
                        onTogglePrivateBrowsing = { allowed ->
                            BansifyFeedback.selection()
                            ExtensionManager.setAllowedInPrivateBrowsing(context, installedExt, allowed) { res ->
                                res.onFailure { e ->
                                    onShowSnackbar(e.message ?: "Failed to update private browsing permission")
                                }
                            }
                        },
                        onRequestRemove = {
                            BansifyFeedback.click()
                            extensionToRemove = installedExt
                        }
                    )
                } else {
                    DefaultExtensionPendingCard(
                        spec = spec,
                        status = status,
                        index = index,
                        totalCount = ExtensionManager.DEFAULT_EXTENSIONS.size,
                        onInstall = {
                            BansifyFeedback.click()
                            ExtensionManager.installDefaultExtension(context, spec.id) { res ->
                                res.onFailure { e ->
                                    onShowSnackbar(e.message ?: "Failed to install ${spec.name}")
                                }
                            }
                        },
                        onOpenAmoPage = {
                            BansifyFeedback.click()
                            onBrowseAmoInGeckoTab(spec.amoPageUrl)
                        }
                    )
                }
            }

            item(key = "extensions_installed_section_title") {
                ExpressiveSettingsSectionTitle("Installed Extensions (${customExtensions.size})")
            }

            if (customExtensions.isEmpty()) {
                item(key = "extensions_empty_state") {
                    ExtensionsEmptyStateCard(isDark = isDark)
                }
            } else {
                itemsIndexed(customExtensions, key = { _, ext -> ext.id }) { index, ext ->
                    val isExpanded = expandedExtensionId == ext.id
                    val snapshot = actionSnapshots[ext.id]
                    val iconBmp = snapshot?.iconBitmap ?: extensionIcons[ext.id]
                    InstalledExtensionCard(
                        extension = ext,
                        isDefaultExtension = false,
                        iconBitmap = iconBmp,
                        hasInteractiveAction = snapshot?.hasAction == true && snapshot.enabled,
                        index = index,
                        totalCount = customExtensions.size,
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

            item(key = "userscripts_section_title") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    ExpressiveSettingsSectionTitle("Userscripts (.user.js) (${userscripts.size})")
                    Text(
                        text = "Upload a .user.js file, tap any .user.js link on the web, or paste custom JavaScript to run on matching sites.",
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            if (userscripts.isEmpty()) {
                item(key = "userscripts_empty_state") {
                    UserscriptsEmptyStateCard(isDark = isDark)
                }
            } else {
                itemsIndexed(userscripts, key = { _, script -> "us_${script.id}" }) { index, script ->
                    val isExpanded = expandedUserscriptId == script.id
                    InstalledUserscriptCard(
                        script = script,
                        index = index,
                        totalCount = userscripts.size,
                        expanded = isExpanded,
                        onToggleExpand = {
                            BansifyFeedback.click()
                            expandedUserscriptId = if (isExpanded) null else script.id
                        },
                        onToggleEnabled = { enabled ->
                            BansifyFeedback.selection()
                            UserscriptManager.setEnabled(context, script.id, enabled)
                        },
                        onTogglePrivateBrowsing = { allowed ->
                            BansifyFeedback.selection()
                            UserscriptManager.setAllowedInPrivateBrowsing(context, script.id, allowed)
                        },
                        onEdit = {
                            BansifyFeedback.click()
                            editorTargetScript = script
                            editorInitialCode = UserscriptManager.readScriptCode(context, script.id)
                                ?: DEFAULT_USERSCRIPT_TEMPLATE
                        },
                        onRequestRemove = {
                            BansifyFeedback.click()
                            userscriptToRemove = script
                        }
                    )
                }
            }

            item(key = "extensions_featured_amo") {
                ExpressiveSettingsSectionTitle("Popular on Mozilla Add-ons")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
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
                    QuickAmoChip(
                        label = "Bitwarden",
                        slugUrl = "https://addons.mozilla.org/en-US/android/addon/bitwarden-password-manager/",
                        modifier = Modifier.weight(1f),
                        onClick = onBrowseAmoInGeckoTab
                    )
                }
            }
            }
        }
    }

    ExtensionsDialogsHost(
        context = context,
        extensionToRemove = extensionToRemove,
        userscriptToRemove = userscriptToRemove,
        editorTargetScript = editorTargetScript,
        editorInitialCode = editorInitialCode,
        onDismissExtensionRemove = { extensionToRemove = null },
        onDismissUserscriptRemove = { userscriptToRemove = null },
        onDismissEditor = {
            editorTargetScript = null
            editorInitialCode = null
        },
        onShowSnackbar = onShowSnackbar
    )
}
