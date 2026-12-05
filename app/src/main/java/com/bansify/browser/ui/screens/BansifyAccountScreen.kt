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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.data.BansifyAccountState
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.components.expressiveCanvasColor
import com.bansify.browser.ui.theme.BrandBlue
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.SecureGreen
import com.bansify.browser.ui.theme.SecureGreenDark

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.draw.drawBehind
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.BansifyPillSwitch
import com.bansify.browser.ui.components.ExpressivePastelHeroHeader
import com.bansify.browser.ui.components.LocalExpressiveSurfacePastel
import com.bansify.browser.ui.components.drawAmbientSettingsCanvas

private val BansifyAvatarColors = listOf(
    0xFF1A73E8L,
    0xFF188038L,
    0xFF8430CEL,
    0xFFD93025L,
    0xFFE37400L,
    0xFF007B83L
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BansifyAccountScreen(
    accountState: BansifyAccountState,
    bookmarksCount: Int,
    historyCount: Int,
    openTabsCount: Int,
    shortcutsCount: Int,
    downloadsCount: Int,
    onBack: () -> Unit,
    onSignIn: (displayName: String, email: String, avatarColorHex: Long) -> Unit,
    onUpdateProfile: (displayName: String, email: String, avatarColorHex: Long) -> Unit,
    onSignOut: () -> Unit,
    onUpdateSync: ((BansifyAccountState) -> BansifyAccountState) -> Unit,
    onSyncNow: () -> Unit,
    onHelpClick: (() -> Unit)? = null
) {
    BackHandler { onBack() }

    val isDark = LocalIsDarkBrowserTheme.current
    val canvasBg = expressiveCanvasColor()
    var showEditProfileDialog by remember { mutableStateOf(false) }
    val syncingBadge = stringResource(R.string.account_badge_syncing)
    val notSyncingBadge = stringResource(R.string.account_badge_not_syncing)

    CompositionLocalProvider(LocalExpressiveSurfacePastel provides BansifyPastelPalette.Blue) {
        Scaffold(
            containerColor = canvasBg,
            contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0)
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(canvasBg)
                    .drawBehind {
                        drawAmbientSettingsCanvas(
                            isDark = isDark,
                            primaryPastel = BansifyPastelPalette.Blue,
                            includeTopGradientWash = true
                        )
                    }
                    .padding(innerPadding)
                    .statusBarsPadding()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                item(key = "account_header") {
                    ExpressivePastelHeroHeader(
                        title = stringResource(
                            if (accountState.isSignedIn) {
                                R.string.account_sync_title
                            } else {
                                R.string.account_sign_in_title
                            }
                        ),
                        subtitle = stringResource(R.string.account_sign_in_subtitle),
                        icon = Icons.Outlined.Sync,
                        pastel = BansifyPastelPalette.Blue,
                        badgeText = if (accountState.isSignedIn) syncingBadge else notSyncingBadge,
                        onBack = onBack,
                        backButtonTestTag = "bansify_account_back",
                        onHelpClick = onHelpClick,
                        inScrollableList = true
                    )
                }
            if (!accountState.isSignedIn) {
                item(key = "sign_in_card") {
                    BansifySignInCard(onSignIn = onSignIn)
                }
            } else {
                // Hero Signed-In Profile + Sync Now Card
                item(key = "signed_in_hero") {
                    val syncedColor = if (LocalIsDarkBrowserTheme.current) SecureGreenDark else SecureGreen
                    ExpressiveGroupedCard(index = 0, totalCount = 1) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(Color(accountState.avatarColorHex)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = accountState.initialLetter,
                                        color = Color.White,
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(modifier = Modifier.width(16.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = accountState.displayName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = accountState.email,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = if (accountState.activeSyncCategoriesCount > 0) Icons.Outlined.CloudDone else Icons.Outlined.CloudOff,
                                            contentDescription = null,
                                            tint = if (accountState.activeSyncCategoriesCount > 0) syncedColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        val syncText = when {
                                            accountState.isSyncing -> stringResource(R.string.account_syncing_with_bansify)
                                            accountState.activeSyncCategoriesCount == 0 -> stringResource(R.string.account_sync_paused_zero)
                                            accountState.lastSyncedAt > 0L -> stringResource(
                                                R.string.account_synced_time_fmt,
                                                accountState.activeSyncCategoriesCount,
                                                UrlUtils.formatShortTime(accountState.lastSyncedAt)
                                            )
                                            else -> stringResource(
                                                R.string.account_sync_active_fmt,
                                                accountState.activeSyncCategoriesCount
                                            )
                                        }
                                        Text(
                                            text = syncText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (accountState.activeSyncCategoriesCount > 0) syncedColor else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                IconButton(onClick = { showEditProfileDialog = true }) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = stringResource(R.string.cd_edit_profile),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = onSyncNow,
                                    enabled = !accountState.isSyncing,
                                    shape = RoundedCornerShape(22.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("bansify_sync_now_button")
                                ) {
                                    if (accountState.isSyncing) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Outlined.Sync,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        stringResource(
                                            if (accountState.isSyncing) R.string.account_syncing_button else R.string.account_sync_now
                                        )
                                    )
                                }

                                OutlinedButton(
                                    onClick = onSignOut,
                                    shape = RoundedCornerShape(22.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("bansify_sign_out_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.Logout,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.account_sign_out))
                                }
                            }
                        }
                    }
                }

                // Manage what syncs
                item(key = "sync_header") {
                    Spacer(modifier = Modifier.height(14.dp))
                    ExpressiveSettingsSectionTitle(stringResource(R.string.account_manage_sync_section))
                }

                item(key = "sync_master") {
                    SyncSwitchRow(
                        index = 0,
                        totalCount = 7,
                        title = stringResource(R.string.account_sync_everything_title),
                        subtitle = stringResource(
                            if (accountState.syncEverything) {
                                R.string.account_sync_everything_on_subtitle
                            } else {
                                R.string.account_sync_everything_off_subtitle
                            }
                        ),
                        statusBadge = if (accountState.syncEverything) {
                            stringResource(R.string.account_badge_all_on)
                        } else {
                            stringResource(R.string.account_badge_count_on_fmt, accountState.activeSyncCategoriesCount)
                        },
                        isActive = accountState.syncEverything,
                        checked = accountState.syncEverything,
                        enabled = true,
                        onCheckedChange = { enabled ->
                            onUpdateSync { it.copy(syncEverything = enabled) }
                        }
                    )
                }

                item(key = "sync_bookmarks") {
                    val active = accountState.effectiveBookmarksSync
                    SyncSwitchRow(
                        index = 1,
                        totalCount = 7,
                        title = stringResource(R.string.bookmarks),
                        subtitle = stringResource(R.string.account_sync_bookmarks_subtitle_fmt, bookmarksCount),
                        statusBadge = if (active) syncingBadge else notSyncingBadge,
                        isActive = active,
                        checked = active,
                        enabled = !accountState.syncEverything,
                        onCheckedChange = { enabled ->
                            onUpdateSync { it.copy(syncBookmarks = enabled) }
                        }
                    )
                }

                item(key = "sync_history") {
                    val active = accountState.effectiveHistorySync
                    SyncSwitchRow(
                        index = 2,
                        totalCount = 7,
                        title = stringResource(R.string.history),
                        subtitle = stringResource(R.string.account_sync_history_subtitle_fmt, historyCount),
                        statusBadge = if (active) syncingBadge else notSyncingBadge,
                        isActive = active,
                        checked = active,
                        enabled = !accountState.syncEverything,
                        onCheckedChange = { enabled ->
                            onUpdateSync { it.copy(syncHistory = enabled) }
                        }
                    )
                }

                item(key = "sync_tabs") {
                    val active = accountState.effectiveTabsSync
                    SyncSwitchRow(
                        index = 3,
                        totalCount = 7,
                        title = stringResource(R.string.account_sync_open_tabs_title),
                        subtitle = stringResource(R.string.account_sync_open_tabs_subtitle_fmt, openTabsCount),
                        statusBadge = if (active) syncingBadge else notSyncingBadge,
                        isActive = active,
                        checked = active,
                        enabled = !accountState.syncEverything,
                        onCheckedChange = { enabled ->
                            onUpdateSync { it.copy(syncOpenTabs = enabled) }
                        }
                    )
                }

                item(key = "sync_shortcuts") {
                    val active = accountState.effectiveShortcutsSync
                    SyncSwitchRow(
                        index = 4,
                        totalCount = 7,
                        title = stringResource(R.string.account_sync_shortcuts_title),
                        subtitle = stringResource(R.string.account_sync_shortcuts_subtitle_fmt, shortcutsCount),
                        statusBadge = if (active) syncingBadge else notSyncingBadge,
                        isActive = active,
                        checked = active,
                        enabled = !accountState.syncEverything,
                        onCheckedChange = { enabled ->
                            onUpdateSync { it.copy(syncShortcuts = enabled) }
                        }
                    )
                }

                item(key = "sync_settings") {
                    val active = accountState.effectiveSettingsSync
                    SyncSwitchRow(
                        index = 5,
                        totalCount = 7,
                        title = stringResource(R.string.account_sync_settings_title),
                        subtitle = stringResource(R.string.account_sync_settings_subtitle),
                        statusBadge = if (active) syncingBadge else notSyncingBadge,
                        isActive = active,
                        checked = active,
                        enabled = !accountState.syncEverything,
                        onCheckedChange = { enabled ->
                            onUpdateSync { it.copy(syncSettings = enabled) }
                        }
                    )
                }

                item(key = "sync_downloads") {
                    val active = accountState.effectiveDownloadsSync
                    SyncSwitchRow(
                        index = 6,
                        totalCount = 7,
                        title = stringResource(R.string.account_sync_downloads_title),
                        subtitle = stringResource(R.string.account_sync_downloads_subtitle_fmt, downloadsCount),
                        statusBadge = if (active) syncingBadge else notSyncingBadge,
                        isActive = active,
                        checked = active,
                        enabled = !accountState.syncEverything,
                        onCheckedChange = { enabled ->
                            onUpdateSync { it.copy(syncDownloadsList = enabled) }
                        }
                    )
                }

                // Developer / Architecture note card
                item(key = "sync_arch_note") {
                    Spacer(modifier = Modifier.height(14.dp))
                    ExpressiveGroupedCard(index = 0, totalCount = 1) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Text(
                                text = stringResource(R.string.account_demo_arch_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.account_demo_arch_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(28.dp)) }
        }
    }
    }

    if (showEditProfileDialog) {
        EditBansifyProfileDialog(
            accountState = accountState,
            onDismiss = { showEditProfileDialog = false },
            onSave = { name, email, colorHex ->
                onUpdateProfile(name, email, colorHex)
                showEditProfileDialog = false
            }
        )
    }
}

@Composable
private fun BansifySignInCard(
    onSignIn: (displayName: String, email: String, avatarColorHex: Long) -> Unit
) {
    ExpressiveGroupedCard(index = 0, totalCount = 1) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(BrandBlue),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "B",
                    color = Color.White,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = stringResource(R.string.account_sign_in_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = stringResource(R.string.account_sign_in_card_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(20.dp))

            // One action only: the Accounts consent page opens inside this browser.
            Button(
                onClick = { onSignIn("", "", 0xFF1A73E8L) },
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("bansify_continue_button")
            ) {
                Text(stringResource(R.string.account_continue_with_bansify))
            }
        }
    }
}

@Composable
private fun SyncSwitchRow(
    index: Int,
    totalCount: Int,
    title: String,
    subtitle: String,
    statusBadge: String,
    isActive: Boolean,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val activeGreen = if (LocalIsDarkBrowserTheme.current) SecureGreenDark else SecureGreen
    ExpressiveGroupedCard(index = index, totalCount = totalCount) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = enabled) { onCheckedChange(!checked) }
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isActive) {
                            activeGreen.copy(alpha = 0.16f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        }
                    ) {
                        Text(
                            text = statusBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isActive) activeGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            BansifyPillSwitch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BansifyServicesScreen(
    accountState: BansifyAccountState,
    onBack: () -> Unit,
    onUpdateSync: ((BansifyAccountState) -> BansifyAccountState) -> Unit,
    onHelpClick: (() -> Unit)? = null
) {
    BackHandler { onBack() }
    val isDark = LocalIsDarkBrowserTheme.current
    val canvasBg = expressiveCanvasColor()

    CompositionLocalProvider(LocalExpressiveSurfacePastel provides BansifyPastelPalette.Cyan) {
        Scaffold(
            containerColor = canvasBg,
            contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0)
        ) { innerPadding ->
            LazyColumn(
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
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                item(key = "services_header") {
                    ExpressivePastelHeroHeader(
                        title = stringResource(R.string.bansify_services_title),
                        subtitle = "Cloud sync & search suggestions",
                        icon = Icons.Outlined.CloudDone,
                        pastel = BansifyPastelPalette.Cyan,
                        onBack = onBack,
                        onHelpClick = onHelpClick,
                        inScrollableList = true
                    )
                }
            item {
                ExpressiveSettingsSectionTitle(stringResource(R.string.services_cloud_search_section))
            }
            item {
                BansifyServiceSwitchCard(
                    index = 0,
                    totalCount = 3,
                    title = stringResource(R.string.services_autocomplete_title),
                    subtitle = stringResource(R.string.services_autocomplete_subtitle),
                    checked = accountState.autocompleteSearches,
                    onCheckedChange = { v -> onUpdateSync { it.copy(autocompleteSearches = v) } }
                )
            }
            item {
                BansifyServiceSwitchCard(
                    index = 1,
                    totalCount = 3,
                    title = stringResource(R.string.services_improve_suggestions_title),
                    subtitle = stringResource(R.string.services_improve_suggestions_subtitle),
                    checked = accountState.improveSearchSuggestions,
                    onCheckedChange = { v -> onUpdateSync { it.copy(improveSearchSuggestions = v) } }
                )
            }
            item {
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

@Composable
private fun BansifyServiceSwitchCard(
    index: Int,
    totalCount: Int,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    ExpressiveGroupedCard(index = index, totalCount = totalCount) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onCheckedChange(!checked) }
                .padding(horizontal = 20.dp, vertical = 15.dp),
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

@Composable
private fun EditBansifyProfileDialog(
    accountState: BansifyAccountState,
    onDismiss: () -> Unit,
    onSave: (displayName: String, email: String, avatarColorHex: Long) -> Unit
) {
    var name by remember(accountState) { mutableStateOf(accountState.displayName) }
    var email by remember(accountState) { mutableStateOf(accountState.email) }
    var colorHex by remember(accountState) { mutableLongStateOf(accountState.avatarColorHex) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.account_edit_profile_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.field_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text(stringResource(R.string.account_email_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BansifyAvatarColors.forEach { hex ->
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .then(
                                    if (colorHex == hex) {
                                        Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    } else {
                                        Modifier
                                    }
                                )
                                .clickable { colorHex = hex }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name, email, colorHex) }) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
