package com.bansify.browser.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Accessibility
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tab
import android.webkit.WebView
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.browser.DeveloperModeTools
import com.bansify.browser.data.AddressBarPosition
import com.bansify.browser.data.BansifyAccountState
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.SettingsSubScreen
import com.bansify.browser.data.UserAgentPreset
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.components.expressiveCanvasColor
import com.bansify.browser.ui.screens.settings.BansifySettingsHome
import com.bansify.browser.ui.theme.BrandBlue

private data class SettingsEntry(
    val title: String,
    val subtitle: String? = null,
    val testTag: String,
    val target: SettingsSubScreen,
    val keywords: String = ""
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    subScreen: SettingsSubScreen,
    settings: BrowserSettings,
    accountState: BansifyAccountState,
    bookmarksCount: Int,
    historyCount: Int,
    openTabsCount: Int,
    shortcutsCount: Int,
    downloadsCount: Int,
    onBack: () -> Unit,
    onNavigateSubScreen: (SettingsSubScreen) -> Unit,
    onOpenDeleteBrowsingData: () -> Unit,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onSignInBansify: (displayName: String, email: String, avatarColorHex: Long) -> Unit,
    onUpdateBansifyProfile: (displayName: String, email: String, avatarColorHex: Long) -> Unit,
    onSignOutBansify: () -> Unit,
    onUpdateBansifySync: ((BansifyAccountState) -> BansifyAccountState) -> Unit,
    onSyncNow: () -> Unit,
    adBlockedCount: Long = 0,
    sitePermissionDecisions: List<com.bansify.browser.data.SitePermissionDecision> = emptyList(),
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
    credentials: List<com.bansify.browser.data.CredentialEntity> = emptyList(),
    onSaveCredential: (id: Long, origin: String, username: String, plainPassword: String) -> Unit = { _, _, _, _ -> },
    onDeleteCredential: (Long) -> Unit = {},
    onDeleteAllCredentials: () -> Unit = {},
    activeTab: BrowserTab = BrowserTab(),
    activeWebView: WebView? = null,
    deviceDefaultUserAgent: String = "",
    effectiveUserAgent: String = "",
    consoleEntries: List<DeveloperModeTools.ConsoleEntry> = emptyList(),
    devErrorEntries: List<DeveloperModeTools.DevErrorEntry> = emptyList(),
    onApplicationVersionClick: () -> Unit = {},
    onSetDeveloperOptionsMasterEnabled: (Boolean) -> Unit = {},
    onSetRemoteDebuggingEnabled: (Boolean) -> Unit = {},
    onResetDeveloperSettings: () -> Unit = {},
    onEvaluateConsoleSnippet: (String) -> Unit = {},
    onClearConsole: () -> Unit = {},
    onClearDevErrors: () -> Unit = {},
    onApplyUserAgent: (UserAgentPreset, String) -> Unit = { _, _ -> },
    onClearWebViewCache: () -> Unit = {},
    onShowSnackbar: (String) -> Unit = {}
) {
    BackHandler { onBack() }

    when (subScreen) {
        SettingsSubScreen.BANSIFY_ACCOUNT -> {
            BansifyAccountScreen(
                accountState = accountState,
                bookmarksCount = bookmarksCount,
                historyCount = historyCount,
                openTabsCount = openTabsCount,
                shortcutsCount = shortcutsCount,
                downloadsCount = downloadsCount,
                onBack = onBack,
                onSignIn = onSignInBansify,
                onUpdateProfile = onUpdateBansifyProfile,
                onSignOut = onSignOutBansify,
                onUpdateSync = onUpdateBansifySync,
                onSyncNow = onSyncNow,
                onHelpClick = { onNavigateSubScreen(SettingsSubScreen.ABOUT) }
            )
            return
        }

        SettingsSubScreen.BANSIFY_SERVICES -> {
            BansifyServicesScreen(
                accountState = accountState,
                onBack = onBack,
                onUpdateSync = onUpdateBansifySync,
                onHelpClick = { onNavigateSubScreen(SettingsSubScreen.ABOUT) }
            )
            return
        }

        SettingsSubScreen.DEVELOPER_OPTIONS,
        SettingsSubScreen.DEV_REMOTE_DEBUGGING,
        SettingsSubScreen.DEV_JS_CONSOLE,
        SettingsSubScreen.DEV_PAGE_SOURCE,
        SettingsSubScreen.DEV_DEVICE_WEBVIEW_INFO,
        SettingsSubScreen.DEV_USER_AGENT,
        SettingsSubScreen.DEV_SITE_DATA,
        SettingsSubScreen.DEV_ERROR_LOG -> {
            DeveloperOptionsScreenContent(
                subScreen = subScreen,
                settings = settings,
                activeTab = activeTab,
                activeWebView = activeWebView,
                deviceDefaultUserAgent = deviceDefaultUserAgent,
                effectiveUserAgent = effectiveUserAgent,
                consoleEntries = consoleEntries,
                devErrorEntries = devErrorEntries,
                onBack = onBack,
                onNavigateSubScreen = onNavigateSubScreen,
                onSetMasterEnabled = onSetDeveloperOptionsMasterEnabled,
                onSetRemoteDebuggingEnabled = onSetRemoteDebuggingEnabled,
                onResetDeveloperSettings = onResetDeveloperSettings,
                onEvaluateConsoleSnippet = onEvaluateConsoleSnippet,
                onClearConsole = onClearConsole,
                onClearDevErrors = onClearDevErrors,
                onApplyUserAgent = onApplyUserAgent,
                onClearWebViewCache = onClearWebViewCache,
                onShowSnackbar = onShowSnackbar
            )
            return
        }

        SettingsSubScreen.MAIN -> {
            BansifySettingsHome(
                settings = settings,
                appVersion = com.bansify.browser.BuildConfig.VERSION_NAME,
                preferenceCount = 17,
                onBack = onBack,
                onNavigate = onNavigateSubScreen
            )
            return
        }

        else -> {
            SettingsSubScreenContent(
                subScreen = subScreen,
                updateState = updateState,
                autoCheckUpdates = autoCheckUpdates,
                showUpdatePopup = showUpdatePopup,
                onCheckForUpdates = onCheckForUpdates,
                onDownloadUpdate = onDownloadUpdate,
                onInstallUpdate = onInstallUpdate,
                onOpenPlayListing = onOpenPlayListing,
                onSetAutoCheckUpdates = onSetAutoCheckUpdates,
                onSetShowUpdatePopup = onSetShowUpdatePopup,
                settings = settings,
                onBack = onBack,
                onNavigateSubScreen = onNavigateSubScreen,
                onOpenDeleteBrowsingData = onOpenDeleteBrowsingData,
                onUpdateSettings = onUpdateSettings,
                adBlockedCount = adBlockedCount,
                sitePermissionDecisions = sitePermissionDecisions,
                onResetAdBlockCount = onResetAdBlockCount,
                onForgetSitePermission = onForgetSitePermission,
                onForgetAllSitePermissions = onForgetAllSitePermissions,
                adBlockAllowlist = adBlockAllowlist,
                onDisallowAds = onDisallowAds,
                onClearAdsAllowlist = onClearAdsAllowlist,
                credentials = credentials,
                onSaveCredential = onSaveCredential,
                onDeleteCredential = onDeleteCredential,
                onDeleteAllCredentials = onDeleteAllCredentials,
                onApplicationVersionClick = onApplicationVersionClick
            )
            return
        }
    }

    var searchQuery by remember { mutableStateOf("") }
    val canvasBg = expressiveCanvasColor()

    val searchEngineTitle = stringResource(R.string.search_engine_title)
    val addressBarTitle = stringResource(R.string.address_bar_title)
    val addressBarSub = stringResource(
        when (settings.addressBarPosition) {
            AddressBarPosition.TOP -> R.string.address_bar_top
            AddressBarPosition.BOTTOM -> R.string.address_bar_bottom
        }
    )
    val privacyTitle = stringResource(R.string.privacy_security_title)
    val blockingTitle = stringResource(R.string.blocking_permissions_title)
    val safetyCheckTitle = stringResource(R.string.safety_check_title)
    val defaultBrowserTitle = stringResource(R.string.default_browser_title)
    val autofillTitle = stringResource(R.string.autofill_passwords_title)

    val tabsTitle = stringResource(R.string.tabs_and_groups_title)
    val homepageTitle = stringResource(R.string.homepage_title)
    val homepageSub = stringResource(if (settings.homepageEnabled) R.string.state_on else R.string.state_off)
    val notificationsTitle = stringResource(R.string.notifications_title)
    val appearanceTitle = stringResource(R.string.appearance_title)
    val accessibilityTitle = stringResource(R.string.accessibility_title)
    val siteSettingsTitle = stringResource(R.string.site_settings_title)
    val languagesTitle = stringResource(R.string.languages_title)
    val downloadsTitle = stringResource(R.string.downloads)
    val aboutTitle = stringResource(R.string.about_bansify_title)
    val devOptionsTitle = stringResource(R.string.dev_options_title)
    val devOptionsSub = stringResource(R.string.dev_options_settings_subtitle)

    val basicsItems = remember(
        settings,
        searchEngineTitle,
        addressBarTitle,
        addressBarSub,
        privacyTitle,
        blockingTitle,
        safetyCheckTitle,
        defaultBrowserTitle,
        autofillTitle
    ) {
        listOf(
            SettingsEntry(
                title = searchEngineTitle,
                subtitle = settings.searchEngine.displayName,
                testTag = "settings_search_engine",
                target = SettingsSubScreen.SEARCH_ENGINE,
                keywords = "google bing duckduckgo yahoo brave ecosia"
            ),
            SettingsEntry(
                title = addressBarTitle,
                subtitle = addressBarSub,
                testTag = "settings_address_bar",
                target = SettingsSubScreen.ADDRESS_BAR,
                keywords = "top bottom toolbar omnibox position"
            ),
            SettingsEntry(
                title = privacyTitle,
                testTag = "settings_privacy",
                target = SettingsSubScreen.PRIVACY_SECURITY,
                keywords = "safe browsing https cookies delete browsing data do not track incognito"
            ),
            SettingsEntry(
                title = blockingTitle,
                testTag = "settings_blocking_permissions",
                target = SettingsSubScreen.BLOCKING_PERMISSIONS,
                keywords = "ads tracker blocker camera microphone location permission allow block"
            ),
            SettingsEntry(
                title = safetyCheckTitle,
                testTag = "settings_safety_check",
                target = SettingsSubScreen.SAFETY_CHECK,
                keywords = "security scan protection check"
            ),
            SettingsEntry(
                title = defaultBrowserTitle,
                testTag = "settings_default_browser",
                target = SettingsSubScreen.DEFAULT_BROWSER,
                keywords = "system apps links"
            ),
            SettingsEntry(
                title = autofillTitle,
                testTag = "settings_autofill",
                target = SettingsSubScreen.AUTOFILL,
                keywords = "forms addresses save"
            )
        )
    }

    val advancedItems = remember(
        settings,
        tabsTitle,
        homepageTitle,
        homepageSub,
        notificationsTitle,
        appearanceTitle,
        accessibilityTitle,
        siteSettingsTitle,
        languagesTitle,
        downloadsTitle,
        aboutTitle,
        devOptionsTitle,
        devOptionsSub
    ) {
        buildList {
            add(
                SettingsEntry(
                    title = tabsTitle,
                    testTag = "settings_tabs",
                    target = SettingsSubScreen.TABS,
                    keywords = "inactive auto close groups external links"
                )
            )
            add(
                SettingsEntry(
                    title = homepageTitle,
                    subtitle = homepageSub,
                    testTag = "settings_homepage",
                    target = SettingsSubScreen.HOMEPAGE,
                    keywords = "home button custom url start page"
                )
            )
            add(
                SettingsEntry(
                    title = notificationsTitle,
                    testTag = "settings_notifications",
                    target = SettingsSubScreen.NOTIFICATIONS,
                    keywords = "alerts downloads sites"
                )
            )
            add(
                SettingsEntry(
                    title = appearanceTitle,
                    testTag = "settings_appearance",
                    target = SettingsSubScreen.APPEARANCE,
                    keywords = "theme dark light system toolbar shortcut dynamic wallpaper material you"
                )
            )
            add(
                SettingsEntry(
                    title = accessibilityTitle,
                    testTag = "settings_accessibility",
                    target = SettingsSubScreen.ACCESSIBILITY,
                    keywords = "text scaling font zoom simplified reading"
                )
            )
            add(
                SettingsEntry(
                    title = siteSettingsTitle,
                    testTag = "settings_site_settings",
                    target = SettingsSubScreen.SITE_SETTINGS,
                    keywords = "javascript cookies popups images desktop autoplay permissions"
                )
            )
            add(
                SettingsEntry(
                    title = languagesTitle,
                    testTag = "settings_languages",
                    target = SettingsSubScreen.LANGUAGES,
                    keywords = "translate english hindi marathi"
                )
            )
            add(
                SettingsEntry(
                    title = downloadsTitle,
                    testTag = "settings_downloads",
                    target = SettingsSubScreen.DOWNLOADS_SETTINGS,
                    keywords = "storage folder files save"
                )
            )
            if (settings.developerModeUnlocked && settings.developerOptionsEnabled) {
                add(
                    SettingsEntry(
                        title = devOptionsTitle,
                        subtitle = devOptionsSub,
                        testTag = "settings_developer_options",
                        target = SettingsSubScreen.DEVELOPER_OPTIONS,
                        keywords = "developer debug console source user agent cookies error log inspect"
                    )
                )
            }
            add(
                SettingsEntry(
                    title = aboutTitle,
                    testTag = "settings_about",
                    target = SettingsSubScreen.ABOUT,
                    keywords = "version webview package android info"
                )
            )
        }
    }

    val query = searchQuery.trim()
    val showYouAndBansify = remember(query, accountState) {
        query.isEmpty() ||
            "you and bansify account sync login bookmarks profile services".contains(query, ignoreCase = true) ||
            accountState.displayName.contains(query, ignoreCase = true) ||
            accountState.email.contains(query, ignoreCase = true)
    }
    val filteredBasics = remember(basicsItems, query) {
        if (query.isEmpty()) basicsItems
        else basicsItems.filter {
            it.title.contains(query, true) ||
                (it.subtitle?.contains(query, true) == true) ||
                it.keywords.contains(query, true)
        }
    }
    val filteredAdvanced = remember(advancedItems, query) {
        if (query.isEmpty()) advancedItems
        else advancedItems.filter {
            it.title.contains(query, true) ||
                (it.subtitle?.contains(query, true) == true) ||
                it.keywords.contains(query, true)
        }
    }

    Scaffold(
        containerColor = canvasBg,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.settings),
                        style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp)
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { onNavigateSubScreen(SettingsSubScreen.ABOUT) }) {
                        Icon(
                            imageVector = Icons.Outlined.HelpOutline,
                            contentDescription = stringResource(R.string.cd_help_and_about)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = canvasBg)
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(canvasBg)
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            // Pill "Search settings" Bar
            item(key = "settings_search_bar") {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                        .height(50.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 16.sp
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_search_input"),
                                decorationBox = { inner ->
                                    if (searchQuery.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.settings_search_placeholder),
                                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    inner()
                                }
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.cd_clear),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // "You and Bansify" Section
            if (showYouAndBansify) {
                item(key = "header_you_and_bansify") {
                    ExpressiveSettingsSectionTitle(stringResource(R.string.settings_section_you_and_bansify))
                }

                // Card 1: Bansify Account Profile / Sign-in Card
                item(key = "bansify_account_card") {
                    ExpressiveGroupedCard(
                        index = 0,
                        totalCount = 2,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onNavigateSubScreen(SettingsSubScreen.BANSIFY_ACCOUNT) }
                                .testTag("settings_bansify_account")
                                .padding(horizontal = 18.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (accountState.isSignedIn) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(Color(accountState.avatarColorHex)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = accountState.initialLetter,
                                        color = Color.White,
                                        fontSize = 19.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AccountCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (accountState.isSignedIn) {
                                        accountState.displayName
                                    } else {
                                        stringResource(R.string.account_sign_in_title)
                                    },
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontSize = 16.5.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (accountState.isSignedIn) {
                                        stringResource(
                                            R.string.account_syncing_summary_fmt,
                                            accountState.email,
                                            accountState.activeSyncCategoriesCount
                                        )
                                    } else {
                                        stringResource(R.string.account_sign_in_subtitle)
                                    },
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Card 2: Bansify services
                item(key = "bansify_services_card") {
                    ExpressiveGroupedCard(
                        index = 1,
                        totalCount = 2,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onNavigateSubScreen(SettingsSubScreen.BANSIFY_SERVICES) }
                                .testTag("settings_bansify_services")
                                .padding(horizontal = 18.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(BrandBlue),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "B",
                                    color = Color.White,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.width(18.dp))
                            Text(
                                text = stringResource(R.string.bansify_services_title),
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Basics Section
            if (filteredBasics.isNotEmpty()) {
                item(key = "header_basics") {
                    if (showYouAndBansify) Spacer(modifier = Modifier.height(14.dp))
                    ExpressiveSettingsSectionTitle(stringResource(R.string.settings_section_basics))
                }
                itemsIndexed(filteredBasics, key = { _, item -> item.testTag }) { index, item ->
                    ExpressiveSettingsCardRow(
                        index = index,
                        totalCount = filteredBasics.size,
                        title = item.title,
                        subtitle = item.subtitle,
                        testTag = item.testTag,
                        icon = settingsIconFor(item.target),
                        onClick = { onNavigateSubScreen(item.target) }
                    )
                }
            }

            // Advanced Section
            if (filteredAdvanced.isNotEmpty()) {
                item(key = "header_advanced") {
                    Spacer(modifier = Modifier.height(14.dp))
                    ExpressiveSettingsSectionTitle(stringResource(R.string.settings_section_advanced))
                }
                itemsIndexed(filteredAdvanced, key = { _, item -> item.testTag }) { index, item ->
                    ExpressiveSettingsCardRow(
                        index = index,
                        totalCount = filteredAdvanced.size,
                        title = item.title,
                        subtitle = item.subtitle,
                        testTag = item.testTag,
                        icon = settingsIconFor(item.target),
                        onClick = { onNavigateSubScreen(item.target) }
                    )
                }
            }

            if (!showYouAndBansify && filteredBasics.isEmpty() && filteredAdvanced.isEmpty()) {
                item(key = "empty_search") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.settings_search_empty_fmt, query),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(28.dp)) }
        }
    }
}

@Composable
fun ExpressiveSettingsSectionTitle(title: String) {
    val isDark = com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme.current
    val accent = if (isDark) {
        com.bansify.browser.ui.screens.settings.BansifyTokens.DarkPrimary
    } else {
        com.bansify.browser.ui.screens.settings.BansifyTokens.LightPrimary
    }
    Text(
        text = title.uppercase(),
        color = accent,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.sp,
        modifier = Modifier.padding(start = 2.dp, top = 12.dp, bottom = 8.dp)
    )
}

@Composable
fun ExpressiveSettingsCardRow(
    index: Int,
    totalCount: Int,
    title: String,
    subtitle: String? = null,
    testTag: String = "",
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    pastel: com.bansify.browser.ui.components.BansifyPastelPair = com.bansify.browser.ui.components.bansifyPastelPair(index),
    onClick: () -> Unit
) {
    val isDark = com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme.current
    val compact = com.bansify.browser.ui.theme.LocalCompactDensity.current
    val expressivePastel = com.bansify.browser.ui.theme.LocalExpressivePastelCards.current
    val onSurface = if (isDark) com.bansify.browser.ui.screens.settings.BansifyTokens.DarkOnSurface else com.bansify.browser.ui.screens.settings.BansifyTokens.LightOnSurface
    val onVariant = if (isDark) com.bansify.browser.ui.screens.settings.BansifyTokens.DarkOnSurfaceVariant else com.bansify.browser.ui.screens.settings.BansifyTokens.LightOnSurfaceVariant
    val badgeBg = if (expressivePastel) {
        pastel.container
    } else {
        if (isDark) com.bansify.browser.ui.screens.settings.BansifyTokens.DarkContainerHighest else com.bansify.browser.ui.screens.settings.BansifyTokens.LightContainerHighest
    }
    val badgeFg = if (expressivePastel) {
        pastel.onContainer
    } else {
        MaterialTheme.colorScheme.primary
    }

    ExpressiveGroupedCard(
        index = index,
        totalCount = totalCount,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier)
                .padding(horizontal = 16.dp, vertical = if (compact) 10.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (icon != null) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(badgeBg, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = badgeFg,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = onSurface,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = onVariant,
                        fontSize = 13.sp
                    )
                }
            }
            Icon(
                imageVector = androidx.compose.material.icons.Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = onVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

private fun settingsIconFor(target: SettingsSubScreen): androidx.compose.ui.graphics.vector.ImageVector =
    when (target) {
        SettingsSubScreen.DEVICE_DISPLAY -> Icons.Outlined.Devices
        SettingsSubScreen.SEARCH_ENGINE -> Icons.Outlined.Search
        SettingsSubScreen.ADDRESS_BAR -> Icons.Outlined.Language
        SettingsSubScreen.PRIVACY_SECURITY -> Icons.Outlined.Lock
        SettingsSubScreen.BLOCKING_PERMISSIONS -> Icons.Outlined.Block
        SettingsSubScreen.SAFETY_CHECK -> Icons.Outlined.Security
        SettingsSubScreen.DEFAULT_BROWSER -> Icons.Outlined.Home
        SettingsSubScreen.AUTOFILL -> Icons.Outlined.Key
        SettingsSubScreen.TABS -> Icons.Outlined.Tab
        SettingsSubScreen.HOMEPAGE -> Icons.Outlined.Home
        SettingsSubScreen.NOTIFICATIONS -> Icons.Outlined.Notifications
        SettingsSubScreen.APPEARANCE -> Icons.Outlined.Palette
        SettingsSubScreen.ACCESSIBILITY -> Icons.Outlined.Accessibility
        SettingsSubScreen.DEVELOPER_OPTIONS -> Icons.Outlined.Code
        SettingsSubScreen.ABOUT -> Icons.Outlined.Info
        else -> Icons.Outlined.Settings
    }
