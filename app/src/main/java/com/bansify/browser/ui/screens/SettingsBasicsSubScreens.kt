package com.bansify.browser.ui.screens

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bansify.browser.R
import com.bansify.browser.data.AddressBarPosition
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.CredentialEntity
import com.bansify.browser.data.SafeBrowsingLevel
import com.bansify.browser.data.SearchBarPosition
import com.bansify.browser.data.SearchEngine
import com.bansify.browser.data.SettingsSubScreen
import com.bansify.browser.data.ThirdPartyCookiePolicy
import com.bansify.browser.ui.components.BansifyPastelPair
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.SecureGreen
import com.bansify.browser.ui.theme.SecureGreenDark

internal fun LazyListScope.settingsSearchEngineItems(
    settings: BrowserSettings,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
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

internal fun LazyListScope.settingsAddressBarItems(
    settings: BrowserSettings,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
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
    item(key = "address_bar_home_one_handed_section") {
        val tokens = BansifyTokens
        Spacer(modifier = Modifier.height(18.dp))
        ExpressiveSettingsSectionTitle("Home screen (one-handed)")
        ExpressiveSwitchCard(
            index = 0,
            totalCount = 2,
            title = "Home toolbar at bottom",
            subtitle = "Move Home, Profile, Tabs, and Menu bar to the bottom of the Home screen",
            checked = settings.homeToolbarPosition == AddressBarPosition.BOTTOM,
            icon = Icons.Outlined.Home,
            pastel = BansifyPastelPair(tokens.CardPurple, tokens.OnCardPurple),
            testTag = "settings_home_toolbar_bottom_switch",
            onCheckedChange = { moveBottom ->
                onUpdateSettings {
                    it.copy(
                        homeToolbarPosition = if (moveBottom) {
                            AddressBarPosition.BOTTOM
                        } else {
                            AddressBarPosition.TOP
                        }
                    )
                }
            }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 1,
            totalCount = 2,
            title = "Home search bar at bottom",
            subtitle = "Pin the search bar at the bottom of the Home screen for easy thumb reach",
            checked = settings.searchBarPosition == SearchBarPosition.BOTTOM,
            icon = Icons.Outlined.Search,
            pastel = BansifyPastelPair(tokens.CardBlue, tokens.OnCardBlue),
            testTag = "settings_home_search_bar_bottom_switch",
            onCheckedChange = { moveBottom ->
                onUpdateSettings {
                    it.copy(
                        searchBarPosition = if (moveBottom) {
                            SearchBarPosition.BOTTOM
                        } else {
                            SearchBarPosition.TOP
                        }
                    )
                }
            }
        )
    }
}

internal fun LazyListScope.settingsSafetyCheckItems(
    settings: BrowserSettings,
    onNavigateSubScreen: (SettingsSubScreen) -> Unit
) {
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

internal fun LazyListScope.settingsDefaultBrowserItems(
    context: Context
) {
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
                val roleManager = remember(context) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        runCatching {
                            context.getSystemService(android.app.role.RoleManager::class.java)
                        }.getOrNull()
                    } else {
                        null
                    }
                }
                var alreadyDefault by remember(roleManager) {
                    mutableStateOf(
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            runCatching {
                                roleManager?.isRoleHeld(android.app.role.RoleManager.ROLE_BROWSER) == true
                            }.getOrDefault(false)
                        } else {
                            false
                        }
                    )
                }
                val defaultBrowserLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartActivityForResult()
                ) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        alreadyDefault = runCatching {
                            roleManager?.isRoleHeld(android.app.role.RoleManager.ROLE_BROWSER) == true
                        }.getOrDefault(alreadyDefault)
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
                            runCatching {
                                if (roleManager != null &&
                                    roleManager.isRoleAvailable(android.app.role.RoleManager.ROLE_BROWSER) &&
                                    !roleManager.isRoleHeld(android.app.role.RoleManager.ROLE_BROWSER)
                                ) {
                                    roleManager.createRequestRoleIntent(
                                        android.app.role.RoleManager.ROLE_BROWSER
                                    )
                                } else {
                                    null
                                }
                            }.getOrNull()
                        } else {
                            null
                        }
                        if (roleIntent != null) {
                            val launched = runCatching {
                                defaultBrowserLauncher.launch(roleIntent)
                                true
                            }.getOrDefault(false)
                            if (launched) return@Button
                        }
                        runCatching {
                            val fallback = Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).apply {
                                if (context !is android.app.Activity) {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                            }
                            context.startActivity(fallback)
                        }.onFailure {
                            runCatching {
                                val appSettings = Intent(Settings.ACTION_SETTINGS).apply {
                                    if (context !is android.app.Activity) {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                }
                                context.startActivity(appSettings)
                            }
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

internal fun LazyListScope.settingsAutofillItems(
    settings: BrowserSettings,
    credentials: List<CredentialEntity>,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onSaveCredential: (id: Long, origin: String, username: String, plainPassword: String) -> Unit,
    onDeleteCredential: (Long) -> Unit,
    onDeleteAllCredentials: () -> Unit,
    activeTab: BrowserTab = BrowserTab(),
    onShowSnackbar: (String) -> Unit = {}
) {
    val tokens = BansifyTokens
    item {
        ExpressiveSwitchCard(
            index = 0,
            totalCount = 2,
            title = stringResource(R.string.autofill_save_forms_title),
            subtitle = stringResource(R.string.autofill_save_forms_subtitle),
            checked = settings.saveFormDataEnabled,
            icon = Icons.Outlined.Edit,
            pastel = BansifyPastelPair(tokens.CardBlue, tokens.OnCardBlue),
            onCheckedChange = { v -> onUpdateSettings { it.copy(saveFormDataEnabled = v) } }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 1,
            totalCount = 2,
            title = stringResource(R.string.autofill_addresses_title),
            subtitle = stringResource(R.string.autofill_addresses_subtitle),
            checked = settings.autofillAddressesEnabled,
            icon = Icons.Outlined.Home,
            pastel = BansifyPastelPair(tokens.CardMint, tokens.OnCardMint),
            onCheckedChange = { v -> onUpdateSettings { it.copy(autofillAddressesEnabled = v) } }
        )
    }

    if (settings.autofillAddressesEnabled) {
        item {
            Spacer(modifier = Modifier.height(12.dp))
            SavedAddressesSection(
                activeTab = activeTab,
                onShowSnackbar = onShowSnackbar
            )
        }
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

@Composable
private fun SavedAddressesSection(
    activeTab: BrowserTab,
    onShowSnackbar: (String) -> Unit
) {
    val context = LocalContext.current
    val store = remember(context) { com.bansify.browser.data.SavedAddressStore(context.applicationContext) }
    val addresses by store.addresses.collectAsState()
    var showAddDialog by remember { mutableStateOf(false) }

    ExpressiveSettingsSectionTitle("Saved addresses")

    ExpressiveGroupedCard(index = 0, totalCount = 1) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (addresses.isEmpty()) {
                Text(
                    text = "No saved addresses yet. Add an address to quickly fill checkout and contact forms.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                addresses.forEach { addr ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = addr.fullName.ifBlank { "Saved address" },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val line = addr.summaryLine
                            if (line.isNotBlank()) {
                                Text(
                                    text = line,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (!activeTab.isNewTab) {
                            TextButton(
                                onClick = {
                                    val session = com.bansify.browser.browser.gecko.GeckoSessionRegistry.getSession(activeTab.id)
                                    if (session != null) {
                                        val js = com.bansify.browser.data.SavedAddressStore.buildAutofillJs(addr)
                                        session.loadUri("javascript:$js")
                                        onShowSnackbar("Address autofill sent to current page")
                                    } else {
                                        onShowSnackbar("Open a webpage first to autofill an address")
                                    }
                                },
                                modifier = Modifier.testTag("autofill_address_fill_button")
                            ) {
                                Text("Fill")
                            }
                        }
                        IconButton(
                            onClick = {
                                store.deleteAddress(addr.id)
                                onShowSnackbar("Address removed")
                            },
                            modifier = Modifier.testTag("autofill_address_delete_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = "Delete address",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = { showAddDialog = true },
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.testTag("autofill_add_address_button")
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add address")
            }
        }
    }

    if (showAddDialog) {
        var fullName by remember { mutableStateOf("") }
        var street by remember { mutableStateOf("") }
        var city by remember { mutableStateOf("") }
        var state by remember { mutableStateOf("") }
        var postalCode by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var email by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add address") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it.take(80) },
                        label = { Text("Full name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = street,
                        onValueChange = { street = it.take(160) },
                        label = { Text("Street address") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = city,
                            onValueChange = { city = it.take(60) },
                            label = { Text("City") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = postalCode,
                            onValueChange = { postalCode = it.take(20) },
                            label = { Text("PIN / ZIP") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = state,
                        onValueChange = { state = it.take(60) },
                        label = { Text("State / Region") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it.take(30) },
                        label = { Text("Phone (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it.take(100) },
                        label = { Text("Email (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = fullName.isNotBlank() || street.isNotBlank(),
                    onClick = {
                        store.saveAddress(
                            com.bansify.browser.data.SavedAddress(
                                fullName = fullName,
                                street = street,
                                city = city,
                                state = state,
                                postalCode = postalCode,
                                phone = phone,
                                email = email
                            )
                        )
                        onShowSnackbar("Address saved")
                        showAddDialog = false
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
