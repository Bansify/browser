package com.bansify.browser.ui.screens

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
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
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bansify.browser.R
import com.bansify.browser.data.AddressBarPosition
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.CredentialEntity
import com.bansify.browser.data.SafeBrowsingLevel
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

internal fun LazyListScope.settingsAutofillItems(
    settings: BrowserSettings,
    credentials: List<CredentialEntity>,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onSaveCredential: (id: Long, origin: String, username: String, plainPassword: String) -> Unit,
    onDeleteCredential: (Long) -> Unit,
    onDeleteAllCredentials: () -> Unit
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

    item {
        PasswordManagerSection(
            credentials = credentials,
            onSaveCredential = onSaveCredential,
            onDeleteCredential = onDeleteCredential,
            onDeleteAllCredentials = onDeleteAllCredentials
        )
    }
}
