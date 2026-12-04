package com.bansify.browser.ui.screens

import android.app.Activity
import android.app.KeyguardManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.BuildConfig
import com.bansify.browser.R
import com.bansify.browser.data.AddressBarPosition
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.CredentialEntity
import com.bansify.browser.data.PasswordCrypto
import com.bansify.browser.data.SafeBrowsingLevel
import com.bansify.browser.data.SearchEngine
import com.bansify.browser.data.SettingsSubScreen
import com.bansify.browser.data.SitePermission
import com.bansify.browser.data.SitePermissionDecision
import com.bansify.browser.data.ThemeMode
import com.bansify.browser.data.ThirdPartyCookiePolicy
import com.bansify.browser.data.ToolbarShortcut
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.components.expressiveCanvasColor
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.SecureGreen
import com.bansify.browser.ui.theme.SecureGreenDark
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSubScreenContent(
    subScreen: SettingsSubScreen,
    settings: BrowserSettings,
    onBack: () -> Unit,
    onNavigateSubScreen: (SettingsSubScreen) -> Unit,
    onOpenDeleteBrowsingData: () -> Unit,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    adBlockedCount: Long = 0,
    sitePermissionDecisions: List<SitePermissionDecision> = emptyList(),
    onResetAdBlockCount: () -> Unit = {},
    onForgetSitePermission: (String) -> Unit = {},
    onForgetAllSitePermissions: () -> Unit = {},
    adBlockAllowlist: Set<String> = emptySet(),
    onDisallowAds: (String) -> Unit = {},
    onClearAdsAllowlist: () -> Unit = {},
    updateState: com.bansify.browser.updater.UpdateState = com.bansify.browser.updater.UpdateState.Idle,
    autoCheckUpdates: Boolean = true,
    showUpdatePopup: Boolean = true,
    onCheckForUpdates: () -> Unit = {},
    onDownloadUpdate: () -> Unit = {},
    onInstallUpdate: () -> Unit = {},
    onOpenPlayListing: () -> Unit = {},
    onSetAutoCheckUpdates: (Boolean) -> Unit = {},
    onSetShowUpdatePopup: (Boolean) -> Unit = {},
    credentials: List<CredentialEntity> = emptyList(),
    onSaveCredential: (id: Long, origin: String, username: String, plainPassword: String) -> Unit = { _, _, _, _ -> },
    onDeleteCredential: (Long) -> Unit = {},
    onDeleteAllCredentials: () -> Unit = {},
    onApplicationVersionClick: () -> Unit = {}
) {
    val canvasBg = expressiveCanvasColor()
    val context = LocalContext.current

    val subScreenTitle = when (subScreen) {
        SettingsSubScreen.MAIN -> stringResource(R.string.settings)
        SettingsSubScreen.BANSIFY_ACCOUNT -> stringResource(R.string.account_sync_title)
        SettingsSubScreen.BANSIFY_SERVICES -> stringResource(R.string.bansify_services_title)
        SettingsSubScreen.SEARCH_ENGINE -> stringResource(R.string.search_engine_title)
        SettingsSubScreen.ADDRESS_BAR -> stringResource(R.string.address_bar_title)
        SettingsSubScreen.PRIVACY_SECURITY -> stringResource(R.string.privacy_security_title)
        SettingsSubScreen.BLOCKING_PERMISSIONS -> stringResource(R.string.blocking_permissions_title)
        SettingsSubScreen.SAFE_BROWSING -> stringResource(R.string.safe_browsing_title)
        SettingsSubScreen.THIRD_PARTY_COOKIES -> stringResource(R.string.third_party_cookies_title)
        SettingsSubScreen.SAFETY_CHECK -> stringResource(R.string.safety_check_title)
        SettingsSubScreen.DEFAULT_BROWSER -> stringResource(R.string.default_browser_title)
        SettingsSubScreen.AUTOFILL -> stringResource(R.string.autofill_passwords_title)
        SettingsSubScreen.APPEARANCE -> stringResource(R.string.appearance_title)
        SettingsSubScreen.THEME -> stringResource(R.string.theme_title)
        SettingsSubScreen.TOOLBAR_SHORTCUT -> stringResource(R.string.toolbar_shortcut_title)
        SettingsSubScreen.HOMEPAGE -> stringResource(R.string.homepage_title)
        SettingsSubScreen.TABS -> stringResource(R.string.tabs_and_groups_title)
        SettingsSubScreen.NOTIFICATIONS -> stringResource(R.string.notifications_title)
        SettingsSubScreen.SITE_SETTINGS -> stringResource(R.string.site_settings_title)
        SettingsSubScreen.LANGUAGES -> stringResource(R.string.languages_title)
        SettingsSubScreen.ACCESSIBILITY -> stringResource(R.string.accessibility_title)
        SettingsSubScreen.DOWNLOADS_SETTINGS -> stringResource(R.string.downloads)
        SettingsSubScreen.ABOUT -> stringResource(R.string.about_bansify_title)
        SettingsSubScreen.DEVELOPER_OPTIONS,
        SettingsSubScreen.DEV_REMOTE_DEBUGGING,
        SettingsSubScreen.DEV_JS_CONSOLE,
        SettingsSubScreen.DEV_PAGE_SOURCE,
        SettingsSubScreen.DEV_DEVICE_WEBVIEW_INFO,
        SettingsSubScreen.DEV_USER_AGENT,
        SettingsSubScreen.DEV_SITE_DATA,
        SettingsSubScreen.DEV_ERROR_LOG -> stringResource(R.string.dev_options_title)
    }

    val tokens = com.bansify.browser.ui.screens.settings.BansifyTokens
    val isDarkTokens = LocalIsDarkBrowserTheme.current
    val pageCanvas = if (isDarkTokens) tokens.DarkBackground else tokens.LightBackground
    val pageOnSurface = if (isDarkTokens) tokens.DarkOnSurface else tokens.LightOnSurface

    Scaffold(
        containerColor = pageCanvas,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(pageCanvas)
                    .statusBarsPadding()
                    .padding(start = 4.dp, end = 16.dp, top = 4.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = pageOnSurface
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = subScreenTitle,
                    color = pageOnSurface,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = (-0.15).sp
                )
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(pageCanvas)
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            when (subScreen) {
                SettingsSubScreen.SEARCH_ENGINE -> {
                    val engines = SearchEngine.entries
                    items(engines.size) { idx ->
                        val engine = engines[idx]
                        ExpressiveRadioCard(
                            index = idx,
                            totalCount = engines.size,
                            title = if (engine == SearchEngine.CUSTOM && settings.customSearchName.isNotBlank()) {
                                settings.customSearchName
                            } else if (engine == SearchEngine.CUSTOM) {
                                stringResource(R.string.search_engine_custom_label)
                            } else {
                                engine.displayName
                            },
                            subtitle = if (engine == SearchEngine.CUSTOM) {
                                if (settings.customSearchTemplate.contains("%s")) {
                                    settings.customSearchTemplate
                                } else {
                                    stringResource(R.string.search_engine_custom_url_hint)
                                }
                            } else {
                                engine.domain
                            },
                            selected = settings.searchEngine == engine,
                            onSelect = { onUpdateSettings { it.copy(searchEngine = engine) } }
                        )
                    }

                    if (settings.searchEngine == SearchEngine.CUSTOM) {
                        item {
                            Spacer(modifier = Modifier.height(12.dp))
                            ExpressiveSettingsSectionTitle(stringResource(R.string.search_engine_custom_section))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = settings.customSearchName,
                                    onValueChange = { v ->
                                        onUpdateSettings { it.copy(customSearchName = v.take(40)) }
                                    },
                                    label = { Text(stringResource(R.string.field_name)) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = settings.customSearchTemplate,
                                    onValueChange = { v ->
                                        onUpdateSettings { it.copy(customSearchTemplate = v.take(300)) }
                                    },
                                    label = { Text(stringResource(R.string.search_engine_custom_url_label)) },
                                    placeholder = { Text(stringResource(R.string.search_engine_custom_url_placeholder)) },
                                    singleLine = true,
                                    isError = settings.customSearchTemplate.isNotBlank() &&
                                        !settings.customSearchTemplate.contains("%s"),
                                    supportingText = {
                                        Text(
                                            stringResource(
                                                if (settings.customSearchTemplate.contains("%s")) {
                                                    R.string.search_engine_custom_url_valid_support
                                                } else {
                                                    R.string.search_engine_custom_url_invalid_support
                                                }
                                            )
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                SettingsSubScreen.ADDRESS_BAR -> {
                    item {
                        ExpressiveSettingsSectionTitle(stringResource(R.string.address_bar_choose_position))
                    }
                    val positions = AddressBarPosition.entries
                    items(positions.size) { idx ->
                        val pos = positions[idx]
                        val posLabel = stringResource(
                            when (pos) {
                                AddressBarPosition.TOP -> R.string.address_bar_top
                                AddressBarPosition.BOTTOM -> R.string.address_bar_bottom
                            }
                        )
                        val posDesc = stringResource(
                            when (pos) {
                                AddressBarPosition.TOP -> R.string.address_bar_top_desc
                                AddressBarPosition.BOTTOM -> R.string.address_bar_bottom_desc
                            }
                        )
                        ExpressiveGroupedCard(index = idx, totalCount = positions.size) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onUpdateSettings { it.copy(addressBarPosition = pos) } }
                                    .padding(horizontal = 16.dp, vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = settings.addressBarPosition == pos,
                                    onClick = { onUpdateSettings { it.copy(addressBarPosition = pos) } }
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = posLabel,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = posDesc,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                AddressBarMiniPreview(isBottom = pos == AddressBarPosition.BOTTOM)
                            }
                        }
                    }
                }

                SettingsSubScreen.SAFETY_CHECK -> {
                    item {
                        var hasRunCheck by remember { mutableStateOf(true) }
                        val okColor = if (LocalIsDarkBrowserTheme.current) SecureGreenDark else SecureGreen
                        val safeBrowsingOk = settings.safeBrowsingLevel != SafeBrowsingLevel.NONE

                        ExpressiveGroupedCard(index = 0, totalCount = 1) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.safety_check_intro),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = { hasRunCheck = true },
                                    shape = RoundedCornerShape(24.dp)
                                ) {
                                    Text(stringResource(R.string.safety_check_check_now))
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        if (hasRunCheck) {
                            SafetyCheckItemCard(
                                index = 0,
                                totalCount = 3,
                                title = stringResource(R.string.safe_browsing_title),
                                subtitle = safeBrowsingLevelLabel(settings.safeBrowsingLevel),
                                isSafe = safeBrowsingOk,
                                safeColor = okColor,
                                onClick = { onNavigateSubScreen(SettingsSubScreen.SAFE_BROWSING) }
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            SafetyCheckItemCard(
                                index = 1,
                                totalCount = 3,
                                title = stringResource(R.string.privacy_always_secure_connections),
                                subtitle = stringResource(
                                    if (settings.httpsFirstEnabled) {
                                        R.string.safety_check_https_active
                                    } else {
                                        R.string.safety_check_https_tap_enable
                                    }
                                ),
                                isSafe = settings.httpsFirstEnabled,
                                safeColor = okColor,
                                onClick = { onNavigateSubScreen(SettingsSubScreen.PRIVACY_SECURITY) }
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            SafetyCheckItemCard(
                                index = 2,
                                totalCount = 3,
                                title = stringResource(R.string.third_party_cookies_title),
                                subtitle = thirdPartyCookiePolicyLabel(settings.thirdPartyCookiePolicy),
                                isSafe = settings.thirdPartyCookiePolicy != ThirdPartyCookiePolicy.ALLOW,
                                safeColor = okColor,
                                onClick = { onNavigateSubScreen(SettingsSubScreen.THIRD_PARTY_COOKIES) }
                            )
                        }
                    }
                }

                SettingsSubScreen.DEFAULT_BROWSER -> {
                    item {
                        ExpressiveGroupedCard(index = 0, totalCount = 1) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.default_browser_heading),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.default_browser_description),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val roleManager = remember {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                        context.getSystemService(android.app.role.RoleManager::class.java)
                                    } else {
                                        null
                                    }
                                }
                                val alreadyDefault = remember(roleManager) {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                        roleManager?.isRoleHeld(android.app.role.RoleManager.ROLE_BROWSER) == true
                                    } else {
                                        false
                                    }
                                }
                                if (alreadyDefault) {
                                    Text(
                                        text = stringResource(R.string.default_browser_already_default),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Button(
                                    onClick = {
                                        val roleIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                            roleManager?.createRequestRoleIntent(
                                                android.app.role.RoleManager.ROLE_BROWSER
                                            )
                                        } else {
                                            null
                                        }
                                        runCatching {
                                            val intent = roleIntent
                                                ?: Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
                                            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            context.startActivity(intent)
                                        }
                                    },
                                    shape = RoundedCornerShape(24.dp)
                                ) {
                                    Text(stringResource(R.string.default_browser_open_settings))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                SettingsSubScreen.AUTOFILL -> {
                    item {
                        ExpressiveSwitchCard(
                            index = 0,
                            totalCount = 2,
                            title = stringResource(R.string.autofill_save_forms_title),
                            subtitle = stringResource(R.string.autofill_save_forms_subtitle),
                            checked = settings.saveFormDataEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(saveFormDataEnabled = v) } }
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        ExpressiveSwitchCard(
                            index = 1,
                            totalCount = 2,
                            title = stringResource(R.string.autofill_addresses_title),
                            subtitle = stringResource(R.string.autofill_addresses_subtitle),
                            checked = settings.autofillAddressesEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(autofillAddressesEnabled = v) } }
                        )
                    }

                    item {
                        PasswordManagerSection(
                            credentials = credentials,
                            onSaveCredential = onSaveCredential,
                            onDeleteCredential = onDeleteCredential,
                            onDeleteAllCredentials = onDeleteAllCredentials
                        )
                    }
                }

                SettingsSubScreen.APPEARANCE -> {
                    item {
                        val isDynamicColorSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                        ExpressiveSettingsCardRow(
                            index = 0,
                            totalCount = 4,
                            title = stringResource(R.string.theme_title),
                            subtitle = themeModeLabel(settings.themeMode),
                            onClick = { onNavigateSubScreen(SettingsSubScreen.THEME) }
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        ExpressiveSwitchCard(
                            index = 1,
                            totalCount = 4,
                            title = stringResource(R.string.appearance_dynamic_color_title),
                            subtitle = stringResource(
                                if (isDynamicColorSupported) {
                                    R.string.appearance_dynamic_color_subtitle
                                } else {
                                    R.string.appearance_dynamic_color_unsupported_subtitle
                                }
                            ),
                            checked = isDynamicColorSupported && settings.useDynamicColor,
                            enabled = isDynamicColorSupported,
                            testTag = "settings_dynamic_color_switch",
                            onCheckedChange = { v ->
                                if (isDynamicColorSupported) {
                                    onUpdateSettings { it.copy(useDynamicColor = v) }
                                }
                            }
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        ExpressiveSettingsCardRow(
                            index = 2,
                            totalCount = 4,
                            title = stringResource(R.string.toolbar_shortcut_title),
                            subtitle = toolbarShortcutLabel(settings.toolbarShortcut),
                            onClick = { onNavigateSubScreen(SettingsSubScreen.TOOLBAR_SHORTCUT) }
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        ExpressiveSwitchCard(
                            index = 3,
                            totalCount = 4,
                            title = stringResource(R.string.appearance_show_recent_cards_title),
                            subtitle = stringResource(R.string.appearance_show_recent_cards_subtitle),
                            checked = settings.showRecentCardsOnNtp,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(showRecentCardsOnNtp = v) } }
                        )
                    }
                }

                SettingsSubScreen.THEME -> {
                    val modes = ThemeMode.entries
                    items(modes.size) { idx ->
                        val mode = modes[idx]
                        ExpressiveRadioCard(
                            index = idx,
                            totalCount = modes.size,
                            title = themeModeLabel(mode),
                            subtitle = stringResource(
                                when (mode) {
                                    ThemeMode.SYSTEM -> R.string.theme_system_subtitle
                                    ThemeMode.LIGHT -> R.string.theme_light_subtitle
                                    ThemeMode.DARK -> R.string.theme_dark_subtitle
                                }
                            ),
                            selected = settings.themeMode == mode,
                            onSelect = { onUpdateSettings { it.copy(themeMode = mode) } }
                        )
                    }
                }

                SettingsSubScreen.TOOLBAR_SHORTCUT -> {
                    val options = ToolbarShortcut.entries
                    items(options.size) { idx ->
                        val shortcut = options[idx]
                        ExpressiveRadioCard(
                            index = idx,
                            totalCount = options.size,
                            title = toolbarShortcutLabel(shortcut),
                            subtitle = stringResource(
                                when (shortcut) {
                                    ToolbarShortcut.NEW_TAB -> R.string.toolbar_shortcut_new_tab_subtitle
                                    ToolbarShortcut.SHARE -> R.string.toolbar_shortcut_share_subtitle
                                    ToolbarShortcut.BOOKMARK -> R.string.toolbar_shortcut_bookmark_subtitle
                                    ToolbarShortcut.NONE -> R.string.toolbar_shortcut_none_subtitle
                                }
                            ),
                            selected = settings.toolbarShortcut == shortcut,
                            onSelect = { onUpdateSettings { it.copy(toolbarShortcut = shortcut) } }
                        )
                    }
                }

                SettingsSubScreen.HOMEPAGE -> {
                    item {
                        ExpressiveSwitchCard(
                            index = 0,
                            totalCount = 1,
                            title = stringResource(R.string.state_on),
                            subtitle = stringResource(R.string.homepage_show_button_subtitle),
                            checked = settings.homepageEnabled,
                            onCheckedChange = { enabled ->
                                onUpdateSettings { it.copy(homepageEnabled = enabled) }
                            }
                        )
                        if (settings.homepageEnabled) {
                            Spacer(modifier = Modifier.height(14.dp))
                            ExpressiveSettingsSectionTitle(stringResource(R.string.homepage_open_this_page))
                            ExpressiveRadioCard(
                                index = 0,
                                totalCount = 2,
                                title = stringResource(R.string.homepage_bansify_title),
                                subtitle = stringResource(R.string.homepage_bansify_subtitle),
                                selected = !settings.useCustomHomepage,
                                onSelect = { onUpdateSettings { it.copy(useCustomHomepage = false) } }
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            ExpressiveRadioCard(
                                index = 1,
                                totalCount = 2,
                                title = stringResource(R.string.homepage_custom_address_title),
                                subtitle = null,
                                selected = settings.useCustomHomepage,
                                onSelect = { onUpdateSettings { it.copy(useCustomHomepage = true) } }
                            )
                            if (settings.useCustomHomepage) {
                                var urlDraft by remember(settings.customHomepageUrl) {
                                    mutableStateOf(settings.customHomepageUrl)
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedTextField(
                                    value = urlDraft,
                                    onValueChange = { value ->
                                        urlDraft = value
                                        onUpdateSettings { it.copy(customHomepageUrl = value) }
                                    },
                                    label = { Text(stringResource(R.string.homepage_url_label)) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(18.dp))
                        ExpressiveSettingsSectionTitle(stringResource(R.string.homepage_feed_sections_title))
                        ExpressiveSwitchCard(
                            index = 0,
                            totalCount = 4,
                            title = stringResource(R.string.feed_section_recently_visited),
                            subtitle = stringResource(R.string.homepage_feed_recently_visited_subtitle),
                            checked = settings.showFeedRecentlyVisited,
                            testTag = "settings_feed_recently_visited_switch",
                            onCheckedChange = { v ->
                                onUpdateSettings { it.copy(showFeedRecentlyVisited = v) }
                            }
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        ExpressiveSwitchCard(
                            index = 1,
                            totalCount = 4,
                            title = stringResource(R.string.bookmarks),
                            subtitle = stringResource(R.string.homepage_feed_bookmarks_subtitle),
                            checked = settings.showFeedBookmarks,
                            testTag = "settings_feed_bookmarks_switch",
                            onCheckedChange = { v ->
                                onUpdateSettings { it.copy(showFeedBookmarks = v) }
                            }
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        ExpressiveSwitchCard(
                            index = 2,
                            totalCount = 4,
                            title = stringResource(R.string.downloads),
                            subtitle = stringResource(R.string.homepage_feed_downloads_subtitle),
                            checked = settings.showFeedDownloads,
                            testTag = "settings_feed_downloads_switch",
                            onCheckedChange = { v ->
                                onUpdateSettings { it.copy(showFeedDownloads = v) }
                            }
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        ExpressiveSwitchCard(
                            index = 3,
                            totalCount = 4,
                            title = stringResource(R.string.reading_list_title),
                            subtitle = stringResource(R.string.homepage_feed_reading_list_subtitle),
                            checked = settings.showFeedReadingList,
                            testTag = "settings_feed_reading_list_switch",
                            onCheckedChange = { v ->
                                onUpdateSettings { it.copy(showFeedReadingList = v) }
                            }
                        )
                    }
                }

                SettingsSubScreen.TABS -> {
                    item {
                        ExpressiveSettingsSectionTitle(stringResource(R.string.tabs_behavior_section))
                        ExpressiveSwitchCard(
                            index = 0,
                            totalCount = 1,
                            title = stringResource(R.string.tabs_external_links_title),
                            subtitle = stringResource(R.string.tabs_external_links_subtitle),
                            checked = settings.openExternalLinksInNewTab,
                            onCheckedChange = { v ->
                                onUpdateSettings { it.copy(openExternalLinksInNewTab = v) }
                            }
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        ExpressiveSettingsSectionTitle(stringResource(R.string.tabs_auto_close_section))
                        val options = listOf(
                            0 to stringResource(R.string.tabs_auto_close_never),
                            7 to stringResource(R.string.tabs_auto_close_days_fmt, 7),
                            14 to stringResource(R.string.tabs_auto_close_days_fmt, 14),
                            21 to stringResource(R.string.tabs_auto_close_days_fmt, 21)
                        )
                        options.forEachIndexed { idx, (days, label) ->
                            ExpressiveRadioCard(
                                index = idx,
                                totalCount = options.size,
                                title = label,
                                subtitle = null,
                                selected = settings.autoCloseTabsDays == days,
                                onSelect = { onUpdateSettings { it.copy(autoCloseTabsDays = days) } }
                            )
                            if (idx < options.lastIndex) Spacer(modifier = Modifier.height(2.dp))
                        }
                    }
                }

                SettingsSubScreen.NOTIFICATIONS -> {
                    item {
                        ExpressiveSwitchCard(
                            index = 0,
                            totalCount = 2,
                            title = stringResource(R.string.notifications_show_title),
                            subtitle = stringResource(R.string.notifications_show_subtitle),
                            checked = settings.notificationsEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(notificationsEnabled = v) } }
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        ExpressiveSwitchCard(
                            index = 1,
                            totalCount = 2,
                            title = stringResource(R.string.notifications_downloads_title),
                            subtitle = stringResource(R.string.notifications_downloads_subtitle),
                            checked = settings.downloadNotificationsEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(downloadNotificationsEnabled = v) } }
                        )
                    }
                }

                SettingsSubScreen.LANGUAGES -> {
                    item {
                        ExpressiveSettingsSectionTitle(stringResource(R.string.languages_preferred_section))
                        val languages = listOf(
                            "English (United States)" to R.string.lang_pref_english_us,
                            "Hindi (India)" to R.string.lang_pref_hindi_in,
                            "Marathi (India)" to R.string.lang_pref_marathi_in,
                            "Spanish (Spain)" to R.string.lang_pref_spanish_es,
                            "French (France)" to R.string.lang_pref_french_fr,
                            "German (Germany)" to R.string.lang_pref_german_de,
                            "Japanese (Japan)" to R.string.lang_pref_japanese_jp
                        )
                        languages.forEachIndexed { idx, (langKey, labelRes) ->
                            ExpressiveRadioCard(
                                index = idx,
                                totalCount = languages.size,
                                title = stringResource(labelRes),
                                subtitle = if (settings.preferredLanguage == langKey) {
                                    stringResource(R.string.languages_active_header_subtitle)
                                } else {
                                    null
                                },
                                selected = settings.preferredLanguage == langKey,
                                onSelect = { onUpdateSettings { it.copy(preferredLanguage = langKey) } }
                            )
                            if (idx < languages.lastIndex) Spacer(modifier = Modifier.height(2.dp))
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        ExpressiveSettingsSectionTitle(stringResource(R.string.languages_translation_section))
                        ExpressiveSwitchCard(
                            index = 0,
                            totalCount = 1,
                            title = stringResource(R.string.languages_offer_translate_title),
                            subtitle = stringResource(R.string.languages_offer_translate_subtitle),
                            checked = settings.offerTranslatePages,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(offerTranslatePages = v) } }
                        )
                    }
                }

                SettingsSubScreen.BLOCKING_PERMISSIONS -> {
                    item {
                        ExpressiveSettingsSectionTitle(stringResource(R.string.blocking_ads_trackers_section))
                        ExpressiveSwitchCard(
                            index = 0,
                            totalCount = 2,
                            title = stringResource(R.string.blocking_ads_title),
                            subtitle = if (settings.adBlockEnabled) {
                                stringResource(R.string.blocking_ads_on_subtitle_fmt, adBlockedCount)
                            } else {
                                stringResource(R.string.blocking_ads_off_subtitle)
                            },
                            checked = settings.adBlockEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(adBlockEnabled = v) } }
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        ExpressiveSwitchCard(
                            index = 1,
                            totalCount = 2,
                            title = stringResource(R.string.blocking_site_permissions_title),
                            subtitle = stringResource(
                                if (settings.sitePermissionPromptsEnabled) {
                                    R.string.blocking_site_permissions_on_subtitle
                                } else {
                                    R.string.blocking_site_permissions_off_subtitle
                                }
                            ),
                            checked = settings.sitePermissionPromptsEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(sitePermissionPromptsEnabled = v) } }
                        )
                        if (adBlockedCount > 0) {
                            TextButton(onClick = onResetAdBlockCount) {
                                Text(stringResource(R.string.blocking_reset_counter))
                            }
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(14.dp))
                        ExpressiveSettingsSectionTitle(stringResource(R.string.blocking_sites_allowed_section))
                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (sitePermissionDecisions.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.blocking_no_sites_allowed),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                                )
                            } else {
                                sitePermissionDecisions.forEach { decision ->
                                    val permTitle = when (decision.permission) {
                                        SitePermission.CAMERA -> stringResource(R.string.site_permission_camera)
                                        SitePermission.MICROPHONE -> stringResource(R.string.site_permission_microphone)
                                        SitePermission.LOCATION -> stringResource(R.string.site_permission_location)
                                        SitePermission.NOTIFICATIONS -> stringResource(R.string.site_permission_notifications)
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 20.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = permTitle,
                                                style = MaterialTheme.typography.bodyLarge
                                            )
                                            Text(
                                                text = decision.origin,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        TextButton(onClick = { onForgetSitePermission(decision.origin) }) {
                                            Text(stringResource(R.string.remove))
                                        }
                                    }
                                }
                                TextButton(
                                    onClick = onForgetAllSitePermissions,
                                    modifier = Modifier.padding(start = 12.dp)
                                ) {
                                    Text(stringResource(R.string.clear_all))
                                }
                            }
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(14.dp))
                        ExpressiveSettingsSectionTitle(stringResource(R.string.blocking_ads_allowlist_section))
                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (adBlockAllowlist.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.blocking_ads_allowlist_empty),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                                )
                            } else {
                                adBlockAllowlist.sorted().forEach { host ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 20.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = host,
                                            style = MaterialTheme.typography.bodyLarge,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(onClick = { onDisallowAds(host) }) {
                                            Text(stringResource(R.string.blocking_block_again))
                                        }
                                    }
                                }
                                TextButton(
                                    onClick = onClearAdsAllowlist,
                                    modifier = Modifier.padding(start = 12.dp)
                                ) {
                                    Text(stringResource(R.string.blocking_block_ads_everywhere))
                                }
                            }
                        }
                    }
                }

                SettingsSubScreen.PRIVACY_SECURITY -> {
                    item {
                        ExpressiveSettingsCardRow(
                            index = 0,
                            totalCount = 6,
                            title = stringResource(R.string.delete_browsing_data),
                            subtitle = stringResource(R.string.privacy_delete_browsing_data_subtitle),
                            onClick = onOpenDeleteBrowsingData
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        ExpressiveSettingsCardRow(
                            index = 1,
                            totalCount = 6,
                            title = stringResource(R.string.safe_browsing_title),
                            subtitle = safeBrowsingLevelLabel(settings.safeBrowsingLevel),
                            onClick = { onNavigateSubScreen(SettingsSubScreen.SAFE_BROWSING) }
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        ExpressiveSwitchCard(
                            index = 2,
                            totalCount = 6,
                            title = stringResource(R.string.privacy_always_secure_connections),
                            subtitle = stringResource(R.string.privacy_always_secure_connections_subtitle),
                            checked = settings.httpsFirstEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(httpsFirstEnabled = v) } }
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        ExpressiveSwitchCard(
                            index = 3,
                            totalCount = 6,
                            title = stringResource(R.string.privacy_do_not_track_title),
                            subtitle = stringResource(R.string.privacy_do_not_track_subtitle),
                            checked = settings.doNotTrackEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(doNotTrackEnabled = v) } }
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        ExpressiveSettingsCardRow(
                            index = 4,
                            totalCount = 6,
                            title = stringResource(R.string.third_party_cookies_title),
                            subtitle = thirdPartyCookiePolicyLabel(settings.thirdPartyCookiePolicy),
                            onClick = { onNavigateSubScreen(SettingsSubScreen.THIRD_PARTY_COOKIES) }
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        ExpressiveSwitchCard(
                            index = 5,
                            totalCount = 6,
                            title = stringResource(R.string.privacy_lock_incognito_title),
                            subtitle = stringResource(R.string.privacy_lock_incognito_subtitle),
                            checked = settings.lockIncognitoOnLeave,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(lockIncognitoOnLeave = v) } }
                        )
                    }
                }

                SettingsSubScreen.SAFE_BROWSING -> {
                    val levels = SafeBrowsingLevel.entries
                    items(levels.size) { idx ->
                        val level = levels[idx]
                        ExpressiveRadioCard(
                            index = idx,
                            totalCount = levels.size,
                            title = safeBrowsingLevelLabel(level),
                            subtitle = safeBrowsingLevelSummary(level),
                            selected = settings.safeBrowsingLevel == level,
                            onSelect = { onUpdateSettings { it.copy(safeBrowsingLevel = level) } }
                        )
                    }
                }

                SettingsSubScreen.THIRD_PARTY_COOKIES -> {
                    val policies = ThirdPartyCookiePolicy.entries
                    items(policies.size) { idx ->
                        val policy = policies[idx]
                        ExpressiveRadioCard(
                            index = idx,
                            totalCount = policies.size,
                            title = thirdPartyCookiePolicyLabel(policy),
                            subtitle = thirdPartyCookiePolicySummary(policy),
                            selected = settings.thirdPartyCookiePolicy == policy,
                            onSelect = { onUpdateSettings { it.copy(thirdPartyCookiePolicy = policy) } }
                        )
                    }
                }

                SettingsSubScreen.SITE_SETTINGS -> {
                    item {
                        ExpressiveSettingsSectionTitle(stringResource(R.string.site_settings_content_section))
                        ExpressiveSwitchCard(
                            index = 0,
                            totalCount = 6,
                            title = stringResource(R.string.site_settings_javascript_title),
                            subtitle = stringResource(
                                if (settings.javascriptEnabled) {
                                    R.string.site_settings_allowed_recommended
                                } else {
                                    R.string.site_settings_blocked
                                }
                            ),
                            checked = settings.javascriptEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(javascriptEnabled = v) } }
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        ExpressiveSwitchCard(
                            index = 1,
                            totalCount = 6,
                            title = stringResource(R.string.site_settings_cookies_title),
                            subtitle = stringResource(
                                if (settings.cookiesEnabled) {
                                    R.string.site_settings_cookies_allowed_subtitle
                                } else {
                                    R.string.site_settings_cookies_blocked_subtitle
                                }
                            ),
                            checked = settings.cookiesEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(cookiesEnabled = v) } }
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        ExpressiveSwitchCard(
                            index = 2,
                            totalCount = 6,
                            title = stringResource(R.string.site_settings_popups_title),
                            subtitle = stringResource(
                                if (settings.popupsAllowed) {
                                    R.string.site_settings_allowed
                                } else {
                                    R.string.site_settings_blocked_recommended
                                }
                            ),
                            checked = settings.popupsAllowed,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(popupsAllowed = v) } }
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        ExpressiveSwitchCard(
                            index = 3,
                            totalCount = 6,
                            title = stringResource(R.string.site_settings_images_title),
                            subtitle = stringResource(
                                if (settings.loadImagesEnabled) {
                                    R.string.site_settings_images_allowed_subtitle
                                } else {
                                    R.string.site_settings_images_blocked_subtitle
                                }
                            ),
                            checked = settings.loadImagesEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(loadImagesEnabled = v) } }
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        ExpressiveSwitchCard(
                            index = 4,
                            totalCount = 6,
                            title = stringResource(R.string.desktop_site),
                            subtitle = stringResource(
                                if (settings.defaultDesktopSite) {
                                    R.string.site_settings_desktop_on_subtitle
                                } else {
                                    R.string.site_settings_desktop_off_subtitle
                                }
                            ),
                            checked = settings.defaultDesktopSite,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(defaultDesktopSite = v) } }
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        ExpressiveSwitchCard(
                            index = 5,
                            totalCount = 6,
                            title = stringResource(R.string.site_settings_autoplay_title),
                            subtitle = stringResource(
                                if (settings.mediaAutoplayEnabled) {
                                    R.string.site_settings_allowed
                                } else {
                                    R.string.site_settings_autoplay_off_subtitle
                                }
                            ),
                            checked = settings.mediaAutoplayEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(mediaAutoplayEnabled = v) } }
                        )
                    }
                }

                SettingsSubScreen.ACCESSIBILITY -> {
                    item {
                        ExpressiveGroupedCard(index = 0, totalCount = 3) {
                            Column(modifier = Modifier.padding(20.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.accessibility_text_scaling_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${settings.textZoomPercent}%",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Slider(
                                    value = settings.textZoomPercent.toFloat(),
                                    onValueChange = { v ->
                                        val snapped = (v / 5f).roundToInt() * 5
                                        onUpdateSettings { it.copy(textZoomPercent = snapped.coerceIn(50, 200)) }
                                    },
                                    valueRange = 50f..200f,
                                    steps = 29
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = stringResource(R.string.accessibility_text_scaling_preview),
                                    fontSize = (14f * (settings.textZoomPercent / 100f)).sp,
                                    lineHeight = (20f * (settings.textZoomPercent / 100f)).sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        ExpressiveSwitchCard(
                            index = 1,
                            totalCount = 3,
                            title = stringResource(R.string.accessibility_force_zoom_title),
                            subtitle = stringResource(R.string.accessibility_force_zoom_subtitle),
                            checked = settings.forceEnableZoom,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(forceEnableZoom = v) } }
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        ExpressiveSwitchCard(
                            index = 2,
                            totalCount = 3,
                            title = stringResource(R.string.accessibility_simplified_view_title),
                            subtitle = stringResource(R.string.accessibility_simplified_view_subtitle),
                            checked = settings.simplifiedViewEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(simplifiedViewEnabled = v) } }
                        )
                    }
                }

                SettingsSubScreen.DOWNLOADS_SETTINGS -> {
                    item {
                        ExpressiveSettingsCardRow(
                            index = 0,
                            totalCount = 2,
                            title = stringResource(R.string.downloads_location_title),
                            subtitle = stringResource(R.string.downloads_location_path),
                            onClick = {}
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        ExpressiveSwitchCard(
                            index = 1,
                            totalCount = 2,
                            title = stringResource(R.string.downloads_ask_where_title),
                            subtitle = stringResource(R.string.downloads_ask_where_subtitle),
                            checked = settings.askWhereToSaveDownloads,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(askWhereToSaveDownloads = v) } }
                        )
                    }
                }

                SettingsSubScreen.ABOUT -> {
                    item {
                        com.bansify.browser.ui.screens.settings.BansifyUpdateCard(
                            state = updateState,
                            autoCheck = autoCheckUpdates,
                            showPopup = showUpdatePopup,
                            onCheck = onCheckForUpdates,
                            onDownload = onDownloadUpdate,
                            onInstall = onInstallUpdate,
                            onOpenPlay = onOpenPlayListing,
                            onSetAutoCheck = onSetAutoCheckUpdates,
                            onSetShowPopup = onSetShowUpdatePopup
                        )
                        androidx.compose.foundation.layout.Spacer(
                            modifier = androidx.compose.ui.Modifier.height(12.dp)
                        )
                    }
                    item {
                        val webViewPkg = remember {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                WebView.getCurrentWebViewPackage()
                            } else {
                                null
                            }
                        }
                        val defaultWebViewLabel = stringResource(R.string.about_default_webview)
                        val realVersionValue = remember {
                            "Bansify Browser ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
                        }
                        val aboutItems = listOf(
                            stringResource(R.string.about_app_version_label) to realVersionValue,
                            stringResource(R.string.about_package_name_label) to BuildConfig.APPLICATION_ID,
                            stringResource(R.string.about_webview_engine_label) to (webViewPkg?.let { "${it.packageName} (${it.versionName})" }
                                ?: defaultWebViewLabel),
                            stringResource(R.string.about_os_label) to "Android ${Build.VERSION.RELEASE}; ${Build.MODEL}",
                            stringResource(R.string.about_account_storage_label) to stringResource(R.string.about_account_storage_value)
                        )
                        aboutItems.forEachIndexed { idx, (label, value) ->
                            ExpressiveSettingsCardRow(
                                index = idx,
                                totalCount = aboutItems.size,
                                title = label,
                                subtitle = value,
                                testTag = if (idx == 0) "about_application_version_row" else "about_row_$idx",
                                onClick = {
                                    if (idx == 0) {
                                        onApplicationVersionClick()
                                    }
                                }
                            )
                            if (idx < aboutItems.lastIndex) Spacer(modifier = Modifier.height(2.dp))
                        }
                    }
                }

                SettingsSubScreen.MAIN,
                SettingsSubScreen.BANSIFY_ACCOUNT,
                SettingsSubScreen.BANSIFY_SERVICES,
                SettingsSubScreen.DEVELOPER_OPTIONS,
                SettingsSubScreen.DEV_REMOTE_DEBUGGING,
                SettingsSubScreen.DEV_JS_CONSOLE,
                SettingsSubScreen.DEV_PAGE_SOURCE,
                SettingsSubScreen.DEV_DEVICE_WEBVIEW_INFO,
                SettingsSubScreen.DEV_USER_AGENT,
                SettingsSubScreen.DEV_SITE_DATA,
                SettingsSubScreen.DEV_ERROR_LOG -> Unit
            }

            item { Spacer(modifier = Modifier.height(28.dp)) }
        }
    }
}

@Composable
private fun safeBrowsingLevelLabel(level: SafeBrowsingLevel): String =
    stringResource(
        when (level) {
            SafeBrowsingLevel.ENHANCED -> R.string.safe_browsing_enhanced_label
            SafeBrowsingLevel.STANDARD -> R.string.safe_browsing_standard_label
            SafeBrowsingLevel.NONE -> R.string.safe_browsing_none_label
        }
    )

@Composable
private fun safeBrowsingLevelSummary(level: SafeBrowsingLevel): String =
    stringResource(
        when (level) {
            SafeBrowsingLevel.ENHANCED -> R.string.safe_browsing_enhanced_summary
            SafeBrowsingLevel.STANDARD -> R.string.safe_browsing_standard_summary
            SafeBrowsingLevel.NONE -> R.string.safe_browsing_none_summary
        }
    )

@Composable
private fun thirdPartyCookiePolicyLabel(policy: ThirdPartyCookiePolicy): String =
    stringResource(
        when (policy) {
            ThirdPartyCookiePolicy.ALLOW -> R.string.cookies_allow_third_party_label
            ThirdPartyCookiePolicy.BLOCK_INCOGNITO -> R.string.cookies_block_incognito_label
            ThirdPartyCookiePolicy.BLOCK_ALL -> R.string.cookies_block_all_third_party_label
        }
    )

@Composable
private fun thirdPartyCookiePolicySummary(policy: ThirdPartyCookiePolicy): String =
    stringResource(
        when (policy) {
            ThirdPartyCookiePolicy.ALLOW -> R.string.cookies_allow_third_party_summary
            ThirdPartyCookiePolicy.BLOCK_INCOGNITO -> R.string.cookies_block_incognito_summary
            ThirdPartyCookiePolicy.BLOCK_ALL -> R.string.cookies_block_all_third_party_summary
        }
    )

@Composable
private fun themeModeLabel(mode: ThemeMode): String =
    stringResource(
        when (mode) {
            ThemeMode.SYSTEM -> R.string.theme_system_default
            ThemeMode.LIGHT -> R.string.theme_light
            ThemeMode.DARK -> R.string.theme_dark
        }
    )

@Composable
private fun toolbarShortcutLabel(shortcut: ToolbarShortcut): String =
    stringResource(
        when (shortcut) {
            ToolbarShortcut.NEW_TAB -> R.string.new_tab
            ToolbarShortcut.SHARE -> R.string.share
            ToolbarShortcut.BOOKMARK -> R.string.cd_bookmark
            ToolbarShortcut.NONE -> R.string.toolbar_shortcut_none_label
        }
    )

@Composable
private fun AddressBarMiniPreview(isBottom: Boolean) {
    Box(
        modifier = Modifier
            .width(38.dp)
            .height(54.dp)
            .clip(RoundedCornerShape(8.dp))
            .border(1.5.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
            .padding(4.dp)
    ) {
        Box(
            modifier = Modifier
                .align(if (isBottom) Alignment.BottomCenter else Alignment.TopCenter)
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.primary)
        )
    }
}

@Composable
private fun SafetyCheckItemCard(
    index: Int,
    totalCount: Int,
    title: String,
    subtitle: String,
    isSafe: Boolean,
    safeColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    ExpressiveGroupedCard(index = index, totalCount = totalCount) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isSafe) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber,
                contentDescription = null,
                tint = if (isSafe) safeColor else MaterialTheme.colorScheme.error,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ExpressiveRadioCard(
    index: Int,
    totalCount: Int,
    title: String,
    subtitle: String?,
    selected: Boolean,
    onSelect: () -> Unit
) {
    ExpressiveGroupedCard(index = index, totalCount = totalCount) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onSelect)
                .padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = selected, onClick = onSelect)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ExpressiveSwitchCard(
    index: Int,
    totalCount: Int,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    testTag: String? = null,
    onCheckedChange: (Boolean) -> Unit
) {
    ExpressiveGroupedCard(index = index, totalCount = totalCount) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = enabled) { onCheckedChange(!checked) }
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
                .padding(horizontal = 20.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (enabled) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                    }
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Switch(
                checked = checked,
                enabled = enabled,
                onCheckedChange = onCheckedChange
            )
        }
    }
}

@Composable
private fun PasswordManagerSection(
    credentials: List<CredentialEntity>,
    onSaveCredential: (id: Long, origin: String, username: String, plainPassword: String) -> Unit,
    onDeleteCredential: (Long) -> Unit,
    onDeleteAllCredentials: () -> Unit
) {
    val context = LocalContext.current
    val grouped = remember(credentials) {
        credentials.groupBy { it.origin }
    }

    val revealedPasswords = remember { mutableStateMapOf<Long, String>() }
    var pendingRevealCredential by remember { mutableStateOf<CredentialEntity?>(null) }
    var editingCredential by remember { mutableStateOf<CredentialEntity?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showDeleteAllConfirm by remember { mutableStateOf(false) }

    val authTitle = stringResource(R.string.password_manager_auth_title)
    val authSubtitle = stringResource(R.string.password_manager_auth_subtitle)
    val copiedToast = stringResource(R.string.password_manager_username_copied)

    val deviceCredentialLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val cred = pendingRevealCredential
        pendingRevealCredential = null
        if (result.resultCode == Activity.RESULT_OK && cred != null) {
            val plain = PasswordCrypto.decrypt(cred.passwordCipher, cred.iv)
            if (plain != null) {
                revealedPasswords[cred.id] = plain
            }
        }
    }

    fun requestReveal(cred: CredentialEntity) {
        if (revealedPasswords.containsKey(cred.id)) {
            revealedPasswords.remove(cred.id)
            return
        }
        val keyguardManager = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        @Suppress("DEPRECATION")
        val confirmIntent = if (keyguardManager?.isDeviceSecure == true) {
            keyguardManager.createConfirmDeviceCredentialIntent(authTitle, authSubtitle)
        } else {
            null
        }
        if (confirmIntent != null) {
            pendingRevealCredential = cred
            runCatching {
                deviceCredentialLauncher.launch(confirmIntent)
            }.onFailure {
                val plain = PasswordCrypto.decrypt(cred.passwordCipher, cred.iv)
                if (plain != null) revealedPasswords[cred.id] = plain
            }
        } else {
            val plain = PasswordCrypto.decrypt(cred.passwordCipher, cred.iv)
            if (plain != null) revealedPasswords[cred.id] = plain
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Spacer(modifier = Modifier.height(18.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                ExpressiveSettingsSectionTitle(stringResource(R.string.password_manager_section_title))
            }
            OutlinedButton(
                onClick = { showAddDialog = true },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.testTag("password_manager_add_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.password_manager_add_action))
            }
            if (credentials.isNotEmpty()) {
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    onClick = { showDeleteAllConfirm = true },
                    modifier = Modifier.testTag("password_manager_delete_all_button")
                ) {
                    Text(
                        text = stringResource(R.string.clear_all),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (credentials.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Key,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.password_manager_empty_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.password_manager_empty_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            grouped.entries.forEach { (origin, siteCreds) ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = origin.removePrefix("https://").removePrefix("http://"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        siteCreds.forEachIndexed { idx, cred ->
                            val isRevealed = revealedPasswords.containsKey(cred.id)
                            val passwordText = revealedPasswords[cred.id] ?: "••••••••••••"
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("credential_item_${cred.id}")
                                    .padding(vertical = 6.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = cred.username.ifBlank {
                                                stringResource(R.string.password_manager_no_username)
                                            },
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = passwordText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isRevealed) {
                                                MaterialTheme.colorScheme.onSurface
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            cm?.setPrimaryClip(ClipData.newPlainText("username", cred.username))
                                            Toast.makeText(context, copiedToast, Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.testTag("credential_copy_user_${cred.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ContentCopy,
                                            contentDescription = stringResource(R.string.password_manager_copy_username),
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { requestReveal(cred) },
                                        modifier = Modifier.testTag("credential_reveal_${cred.id}")
                                    ) {
                                        Icon(
                                            imageVector = if (isRevealed) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                            contentDescription = stringResource(R.string.password_manager_reveal),
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { editingCredential = cred },
                                        modifier = Modifier.testTag("credential_edit_${cred.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Edit,
                                            contentDescription = stringResource(R.string.edit),
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            revealedPasswords.remove(cred.id)
                                            onDeleteCredential(cred.id)
                                        },
                                        modifier = Modifier.testTag("credential_delete_${cred.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = stringResource(R.string.delete),
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                            }
                            if (idx < siteCreds.lastIndex) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog || editingCredential != null) {
        val current = editingCredential
        var originDraft by remember(current) { mutableStateOf(current?.origin ?: "https://") }
        var usernameDraft by remember(current) { mutableStateOf(current?.username.orEmpty()) }
        var passwordDraft by remember(current) {
            mutableStateOf(
                if (current != null) {
                    PasswordCrypto.decrypt(current.passwordCipher, current.iv).orEmpty()
                } else {
                    ""
                }
            )
        }
        var showPlain by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = {
                showAddDialog = false
                editingCredential = null
            },
            title = {
                Text(
                    stringResource(
                        if (current == null) R.string.password_manager_add_title else R.string.password_manager_edit_title
                    )
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = originDraft,
                        onValueChange = { originDraft = it },
                        label = { Text(stringResource(R.string.field_url)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = usernameDraft,
                        onValueChange = { usernameDraft = it },
                        label = { Text(stringResource(R.string.password_manager_username_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = passwordDraft,
                        onValueChange = { passwordDraft = it },
                        label = { Text(stringResource(R.string.password_manager_password_label)) },
                        singleLine = true,
                        visualTransformation = if (showPlain) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(onClick = { showPlain = !showPlain }) {
                                Icon(
                                    imageVector = if (showPlain) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = stringResource(R.string.password_manager_reveal)
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (originDraft.isNotBlank() && passwordDraft.isNotBlank()) {
                            onSaveCredential(
                                current?.id ?: 0L,
                                originDraft.trim(),
                                usernameDraft.trim(),
                                passwordDraft
                            )
                            if (current != null) {
                                revealedPasswords.remove(current.id)
                            }
                            showAddDialog = false
                            editingCredential = null
                        }
                    }
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showAddDialog = false
                    editingCredential = null
                }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showDeleteAllConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteAllConfirm = false },
            title = { Text(stringResource(R.string.password_manager_delete_all_title)) },
            text = { Text(stringResource(R.string.password_manager_delete_all_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        revealedPasswords.clear()
                        onDeleteAllCredentials()
                        showDeleteAllConfirm = false
                    }
                ) {
                    Text(
                        text = stringResource(R.string.delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAllConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}
