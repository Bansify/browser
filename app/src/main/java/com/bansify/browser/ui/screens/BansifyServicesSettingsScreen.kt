package com.bansify.browser.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bansify.browser.R
import com.bansify.browser.data.BansifyAccountState
import com.bansify.browser.data.BansifyServicesConfig
import com.bansify.browser.data.ServiceId
import com.bansify.browser.data.ServiceOpenTarget
import com.bansify.browser.data.ServiceViewMode
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.BansifyPillSwitch
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.components.ExpressivePastelHeroHeader
import com.bansify.browser.ui.components.LocalExpressiveSurfacePastel
import com.bansify.browser.ui.components.drawAmbientSettingsCanvas
import com.bansify.browser.ui.components.expressiveCanvasColor
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme

/**
 * Dedicated Settings screen for Bansify Services:
 * - Quick launcher cards for Mail, Drive, Accounts, AI, Pay, and Notes
 * - Fast-open warm session caching + cache limit control
 * - Open mode (App container vs Browser tab) and pull-to-refresh toggle
 * - Default & per-app Mobile / Desktop display mode overrides
 * - Per-app Home dock visibility toggles
 * - Cache clear (preserving sign-in cookies) & reset to defaults
 * - Cloud search & usage switches
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BansifyServicesScreen(
    accountState: BansifyAccountState,
    onBack: () -> Unit,
    onUpdateSync: ((BansifyAccountState) -> BansifyAccountState) -> Unit,
    onOpenService: (ServiceId) -> Unit = {},
    servicesConfig: BansifyServicesConfig = BansifyServicesConfig(),
    warmCachedAppsCount: Int = 0,
    onSetFastCacheEnabled: (Boolean) -> Unit = {},
    onSetMaxCachedApps: (Int) -> Unit = {},
    onSetOpenTarget: (ServiceOpenTarget) -> Unit = {},
    onSetDefaultViewMode: (ServiceViewMode) -> Unit = {},
    onSetPullToRefreshEnabled: (Boolean) -> Unit = {},
    onSetAppViewMode: (ServiceId, ServiceViewMode) -> Unit = { _, _ -> },
    onSetServiceVisibleOnHome: (ServiceId, Boolean) -> Unit = { _, _ -> },
    onClearServicesCache: () -> Unit = {},
    onResetServicesConfig: () -> Unit = {},
    showOnHomeCard: Boolean = true,
    onToggleShowOnHomeCard: ((Boolean) -> Unit)? = null
) {
    BackHandler { onBack() }
    val isDark = LocalIsDarkBrowserTheme.current
    val canvasBg = expressiveCanvasColor()
    val orderedServices = BansifyServicesConfig.DEFAULT_HOME_DOCK_ORDER

    CompositionLocalProvider(LocalExpressiveSurfacePastel provides BansifyPastelPalette.Cyan) {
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
                            primaryPastel = BansifyPastelPalette.Cyan,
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
                        title = stringResource(R.string.home_bansify_services_section),
                        subtitle = stringResource(R.string.services_settings_hero_subtitle),
                        icon = Icons.Outlined.CloudDone,
                        pastel = BansifyPastelPalette.Cyan,
                        onBack = onBack,
                        inScrollableList = true
                    )
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("bansify_services_list"),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {

                item(key = "services_apps_section") {
                    ExpressiveSettingsSectionTitle(stringResource(R.string.service_apps_section))
                }
                orderedServices.forEach { service ->
                    item(key = "service_card_${service.name}") {
                        BansifyServiceHubCard(
                            service = service,
                            isDark = isDark,
                            onClick = { onOpenService(service) }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }

                item(key = "services_behavior_section") {
                    ExpressiveSettingsSectionTitle(stringResource(R.string.services_behavior_section))
                }
                val behaviorCount = if (onToggleShowOnHomeCard != null) 6 else 5
                var bIndex = 0
                if (onToggleShowOnHomeCard != null) {
                    val idx = bIndex++
                    item(key = "service_show_home_card") {
                        BansifyServiceSwitchCard(
                            index = idx,
                            totalCount = behaviorCount,
                            title = stringResource(R.string.settings_ntp_services_title),
                            subtitle = stringResource(R.string.settings_ntp_services_subtitle),
                            checked = showOnHomeCard,
                            onCheckedChange = onToggleShowOnHomeCard,
                            testTag = "services_show_home_switch"
                        )
                    }
                }
                val fastCacheIdx = bIndex++
                item(key = "service_fast_cache") {
                    BansifyServiceSwitchCard(
                        index = fastCacheIdx,
                        totalCount = behaviorCount,
                        title = stringResource(R.string.services_fast_cache_title),
                        subtitle = buildString {
                            append(stringResource(R.string.services_fast_cache_subtitle))
                            append(" · ")
                            append(
                                if (warmCachedAppsCount > 0) {
                                    stringResource(R.string.services_warm_count_fmt, warmCachedAppsCount)
                                } else {
                                    stringResource(R.string.services_warm_none)
                                }
                            )
                        },
                        checked = servicesConfig.fastCacheEnabled,
                        onCheckedChange = onSetFastCacheEnabled,
                        testTag = "services_fast_cache_switch"
                    )
                }
                val limitIdx = bIndex++
                item(key = "service_cache_limit") {
                    ServiceCacheLimitCard(
                        index = limitIdx,
                        totalCount = behaviorCount,
                        currentLimit = servicesConfig.maxCachedApps,
                        enabled = servicesConfig.fastCacheEnabled,
                        onSelectLimit = onSetMaxCachedApps
                    )
                }
                val targetIdx = bIndex++
                item(key = "service_open_target") {
                    ServiceOpenTargetCard(
                        index = targetIdx,
                        totalCount = behaviorCount,
                        selected = servicesConfig.openTarget,
                        onSelect = onSetOpenTarget
                    )
                }
                val defaultModeIdx = bIndex++
                item(key = "service_default_view_mode") {
                    ServiceDefaultViewModeCard(
                        index = defaultModeIdx,
                        totalCount = behaviorCount,
                        selected = servicesConfig.defaultViewMode,
                        onSelect = onSetDefaultViewMode
                    )
                }
                val pullIdx = bIndex
                item(key = "service_pull_refresh") {
                    BansifyServiceSwitchCard(
                        index = pullIdx,
                        totalCount = behaviorCount,
                        title = stringResource(R.string.services_pull_refresh_title),
                        subtitle = stringResource(R.string.services_pull_refresh_subtitle),
                        checked = servicesConfig.pullToRefreshEnabled,
                        onCheckedChange = onSetPullToRefreshEnabled,
                        testTag = "services_pull_refresh_switch"
                    )
                }

                item(key = "services_per_app_section") {
                    ExpressiveSettingsSectionTitle(stringResource(R.string.services_per_app_section))
                }
                orderedServices.forEachIndexed { idx, service ->
                    item(key = "service_app_mode_${service.name}") {
                        ServicePerAppControlCard(
                            index = idx,
                            totalCount = orderedServices.size,
                            service = service,
                            selectedMode = servicesConfig.perAppViewModes[service]
                                ?: ServiceViewMode.FOLLOW_BROWSER,
                            visibleOnHome = service !in servicesConfig.hiddenServices,
                            onSelectMode = { mode -> onSetAppViewMode(service, mode) },
                            onToggleVisible = { visible -> onSetServiceVisibleOnHome(service, visible) }
                        )
                    }
                }

                item(key = "services_maintenance_section") {
                    ExpressiveSettingsSectionTitle(stringResource(R.string.services_maintenance_section))
                }
                item(key = "service_clear_cache") {
                    ServiceActionCard(
                        index = 0,
                        totalCount = 2,
                        icon = Icons.Outlined.DeleteSweep,
                        title = stringResource(R.string.services_clear_cache_title),
                        subtitle = stringResource(R.string.services_clear_cache_subtitle),
                        actionLabel = stringResource(R.string.services_clear_cache_action),
                        testTag = "services_clear_cache_button",
                        onClick = onClearServicesCache
                    )
                }
                item(key = "service_reset_defaults") {
                    ServiceActionCard(
                        index = 1,
                        totalCount = 2,
                        icon = Icons.Outlined.RestartAlt,
                        title = stringResource(R.string.services_reset_title),
                        subtitle = stringResource(R.string.services_reset_subtitle),
                        actionLabel = stringResource(R.string.services_reset_action),
                        testTag = "services_reset_button",
                        onClick = onResetServicesConfig
                    )
                }

                item(key = "services_cloud_search_section") {
                    ExpressiveSettingsSectionTitle(stringResource(R.string.services_cloud_search_section))
                }
                item(key = "services_autocomplete") {
                    BansifyServiceSwitchCard(
                        index = 0,
                        totalCount = 3,
                        title = stringResource(R.string.services_autocomplete_title),
                        subtitle = stringResource(R.string.services_autocomplete_subtitle),
                        checked = accountState.autocompleteSearches,
                        onCheckedChange = { v -> onUpdateSync { it.copy(autocompleteSearches = v) } }
                    )
                }
                item(key = "services_improve_suggestions") {
                    BansifyServiceSwitchCard(
                        index = 1,
                        totalCount = 3,
                        title = stringResource(R.string.services_improve_suggestions_title),
                        subtitle = stringResource(R.string.services_improve_suggestions_subtitle),
                        checked = accountState.improveSearchSuggestions,
                        onCheckedChange = { v -> onUpdateSync { it.copy(improveSearchSuggestions = v) } }
                    )
                }
                item(key = "services_usage_reports") {
                    BansifyServiceSwitchCard(
                        index = 2,
                        totalCount = 3,
                        title = stringResource(R.string.services_usage_reports_title),
                        subtitle = stringResource(R.string.services_usage_reports_subtitle),
                        checked = accountState.usageReportsEnabled,
                        onCheckedChange = { v -> onUpdateSync { it.copy(usageReportsEnabled = v) } }
                    )
                }
                }
            }
        }
    }
}

@Composable
private fun ServiceCacheLimitCard(
    index: Int,
    totalCount: Int,
    currentLimit: Int,
    enabled: Boolean,
    onSelectLimit: (Int) -> Unit
) {
    ExpressiveGroupedCard(index = index, totalCount = totalCount) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            Text(
                text = stringResource(R.string.services_cache_limit_title),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.services_cache_limit_subtitle, currentLimit),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 2, 3, 6).forEach { count ->
                    FilterChip(
                        selected = currentLimit == count,
                        enabled = enabled,
                        onClick = {
                            BansifyFeedback.click()
                            onSelectLimit(count)
                        },
                        label = { Text("$count") },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("services_cache_limit_$count")
                    )
                }
            }
        }
    }
}

@Composable
private fun ServiceOpenTargetCard(
    index: Int,
    totalCount: Int,
    selected: ServiceOpenTarget,
    onSelect: (ServiceOpenTarget) -> Unit
) {
    ExpressiveGroupedCard(index = index, totalCount = totalCount) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            Text(
                text = stringResource(R.string.services_open_target_title),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selected == ServiceOpenTarget.APP_CONTAINER,
                    onClick = {
                        BansifyFeedback.click()
                        onSelect(ServiceOpenTarget.APP_CONTAINER)
                    },
                    label = { Text(stringResource(R.string.services_open_target_app)) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("services_open_target_app")
                )
                FilterChip(
                    selected = selected == ServiceOpenTarget.BROWSER_TAB,
                    onClick = {
                        BansifyFeedback.click()
                        onSelect(ServiceOpenTarget.BROWSER_TAB)
                    },
                    label = { Text(stringResource(R.string.services_open_target_tab)) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("services_open_target_tab")
                )
            }
        }
    }
}

@Composable
private fun ServiceDefaultViewModeCard(
    index: Int,
    totalCount: Int,
    selected: ServiceViewMode,
    onSelect: (ServiceViewMode) -> Unit
) {
    ExpressiveGroupedCard(index = index, totalCount = totalCount) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            Text(
                text = stringResource(R.string.services_default_view_mode_title),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            ServiceViewModeChips(
                selected = selected,
                testTagPrefix = "services_default_mode",
                onSelect = onSelect
            )
        }
    }
}

@Composable
private fun ServicePerAppControlCard(
    index: Int,
    totalCount: Int,
    service: ServiceId,
    selectedMode: ServiceViewMode,
    visibleOnHome: Boolean,
    onSelectMode: (ServiceViewMode) -> Unit,
    onToggleVisible: (Boolean) -> Unit
) {
    val pastel = service.pastel()
    val isDark = LocalIsDarkBrowserTheme.current
    val label = stringResource(service.labelRes())

    ExpressiveGroupedCard(index = index, totalCount = totalCount) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            if (isDark) pastel.container.copy(alpha = 0.22f) else pastel.container
                        )
                        .border(
                            0.8.dp,
                            if (isDark) pastel.container.copy(alpha = 0.35f) else pastel.onContainer.copy(alpha = 0.16f),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = service.icon(),
                        contentDescription = null,
                        tint = if (isDark) pastel.container else pastel.onContainer,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stripServiceEmbedParam(service.url).removePrefix("https://").trimEnd('/'),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = {
                        BansifyFeedback.click()
                        onToggleVisible(!visibleOnHome)
                    },
                    modifier = Modifier.testTag("services_visibility_${service.name.lowercase()}")
                ) {
                    Icon(
                        imageVector = if (visibleOnHome) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                        contentDescription = stringResource(R.string.services_show_on_home_cd, label),
                        tint = if (visibleOnHome) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            ServiceViewModeChips(
                selected = selectedMode,
                testTagPrefix = "services_app_mode_${service.name.lowercase()}",
                onSelect = onSelectMode
            )
        }
    }
}

@Composable
private fun ServiceViewModeChips(
    selected: ServiceViewMode,
    testTagPrefix: String,
    onSelect: (ServiceViewMode) -> Unit
) {
    val options = listOf(
        ServiceViewMode.FOLLOW_BROWSER to R.string.services_view_mode_auto,
        ServiceViewMode.MOBILE to R.string.services_view_mode_mobile,
        ServiceViewMode.DESKTOP to R.string.services_view_mode_desktop
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (mode, labelRes) ->
            FilterChip(
                selected = selected == mode,
                onClick = {
                    BansifyFeedback.click()
                    onSelect(mode)
                },
                label = { Text(stringResource(labelRes)) },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("${testTagPrefix}_${mode.storageCode}")
            )
        }
    }
}

@Composable
private fun ServiceActionCard(
    index: Int,
    totalCount: Int,
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String,
    testTag: String,
    onClick: () -> Unit
) {
    ExpressiveGroupedCard(index = index, totalCount = totalCount) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    BansifyFeedback.click()
                    onClick()
                }
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(
                onClick = {
                    BansifyFeedback.click()
                    onClick()
                },
                modifier = Modifier.testTag(testTag)
            ) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
internal fun BansifyServiceSwitchCard(
    index: Int,
    totalCount: Int,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null
) {
    ExpressiveGroupedCard(index = index, totalCount = totalCount) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onCheckedChange(!checked) }
                .padding(horizontal = 20.dp, vertical = 15.dp)
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            BansifyPillSwitch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}
