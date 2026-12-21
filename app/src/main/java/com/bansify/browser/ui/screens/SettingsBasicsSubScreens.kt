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
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapHoriz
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
import com.bansify.browser.data.SearchBarPosition
import com.bansify.browser.data.SearchEngine
import com.bansify.browser.ui.components.BansifyPastelPair
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.screens.settings.BansifyTokens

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

    item(key = "search_suggestions_section") {
        Spacer(modifier = Modifier.height(18.dp))
        ExpressiveSettingsSectionTitle(stringResource(R.string.search_suggestions_section_title))
        val isCustom = settings.searchEngine == SearchEngine.CUSTOM
        ExpressiveSwitchCard(
            index = 0,
            totalCount = 1,
            title = stringResource(R.string.search_suggestions_title),
            subtitle = if (isCustom) {
                stringResource(R.string.search_suggestions_custom_note)
            } else {
                stringResource(R.string.search_suggestions_subtitle)
            },
            checked = settings.searchSuggestionsEnabled,
            enabled = !isCustom,
            icon = Icons.Outlined.Search,
            testTag = "search_suggestions_toggle",
            onCheckedChange = { enabled ->
                onUpdateSettings { it.copy(searchSuggestionsEnabled = enabled) }
            }
        )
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
        Spacer(modifier = Modifier.height(18.dp))
        ExpressiveSettingsSectionTitle("Tab switching gestures")
        ExpressiveSwitchCard(
            index = 0,
            totalCount = 1,
            title = "Swipe edges to open & close tabs",
            subtitle = "Slide inward from the left or right edge to open the Tabs screen or return to your last tab",
            checked = settings.edgeSwipeTabsEnabled,
            icon = Icons.Outlined.SwapHoriz,
            pastel = BansifyPastelPair(tokens.CardMint, tokens.OnCardMint),
            testTag = "settings_edge_swipe_tabs_switch",
            onCheckedChange = { enabled ->
                onUpdateSettings { it.copy(edgeSwipeTabsEnabled = enabled) }
            }
        )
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
