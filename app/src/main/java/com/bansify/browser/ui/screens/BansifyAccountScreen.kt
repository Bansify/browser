package com.bansify.browser.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.data.BansifyAccountState
import com.bansify.browser.sync.SyncCategory
import com.bansify.browser.ui.components.BansifyAvatar
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.components.ExpressivePastelHeroHeader
import com.bansify.browser.ui.components.LocalExpressiveSurfacePastel
import com.bansify.browser.ui.components.drawAmbientSettingsCanvas
import com.bansify.browser.ui.components.expressiveCanvasColor
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.SecureGreen
import com.bansify.browser.ui.theme.SecureGreenDark
import com.bansify.browser.viewmodel.SyncPinUiState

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
    hasSyncPassphrase: Boolean = false,
    syncKeyUnreadable: Boolean = false,
    syncPinUiState: SyncPinUiState = SyncPinUiState(),
    onRefreshSyncPinStatus: () -> Unit = {},
    onSetupSyncPin: (pin: String, onDone: (Boolean) -> Unit) -> Unit = { _, cb -> cb(false) },
    onUnlockSyncPin: (pin: String, onDone: (Boolean) -> Unit) -> Unit = { _, cb -> cb(false) },
    onChangeSyncPin: (currentPin: String, newPin: String, onDone: (Boolean) -> Unit) -> Unit = { _, _, cb -> cb(false) },
    onResetSyncPinVault: (onDone: (Boolean) -> Unit) -> Unit = { cb -> cb(false) },
    onClearSyncPinError: () -> Unit = {},
    onReuploadSettings: () -> Unit = {},
    onHelpClick: (() -> Unit)? = null
) {
    BackHandler { onBack() }

    val isDark = LocalIsDarkBrowserTheme.current
    val canvasBg = expressiveCanvasColor()
    var showEditProfileDialog by remember { mutableStateOf(false) }
    var syncPinDialogMode by remember { mutableStateOf(SyncPinDialogMode.NONE) }
    LaunchedEffect(accountState.isSignedIn, accountState.userId) {
        if (accountState.isSignedIn) onRefreshSyncPinStatus()
    }

    CompositionLocalProvider(LocalExpressiveSurfacePastel provides BansifyPastelPalette.Blue) {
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
                            primaryPastel = BansifyPastelPalette.Blue,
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
                        title = "Bansify account",
                        subtitle = stringResource(R.string.account_sign_in_subtitle),
                        icon = Icons.Outlined.Sync,
                        pastel = BansifyPastelPalette.Blue,
                        onBack = onBack,
                        backButtonTestTag = "bansify_account_back",
                        inScrollableList = true
                    )
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (!accountState.isSignedIn) {
                        item(key = "sign_in_card") {
                            BansifySignInCard(onSignIn = onSignIn)
                        }
                    } else {
                        item(key = "signed_in_hero") {
                            SignedInHeroCard(
                                accountState = accountState,
                                onEditClick = { showEditProfileDialog = true },
                                onSyncNow = onSyncNow,
                                onSignOut = onSignOut
                            )
                        }

                        item(key = "sync_header") {
                            Spacer(modifier = Modifier.height(14.dp))
                            ExpressiveSettingsSectionTitle(stringResource(R.string.account_manage_sync_section))
                        }

                        item(key = "sync_master") {
                            val masterOn = accountState.effectiveSyncEverything
                            SyncSwitchRow(
                                index = 0,
                                totalCount = 7,
                                title = stringResource(R.string.account_sync_everything_title),
                                subtitle = stringResource(R.string.account_sync_everything_on_subtitle),
                                statusBadge = if (masterOn) {
                                    stringResource(R.string.account_badge_all_on)
                                } else {
                                    stringResource(R.string.account_badge_count_on_fmt, accountState.activeSyncCategoriesCount)
                                },
                                isActive = masterOn,
                                checked = masterOn,
                                enabled = true,
                                onCheckedChange = { enabled -> onUpdateSync { it.withMasterSync(enabled) } }
                            )
                        }

                        item(key = "sync_shortcuts") {
                            val active = accountState.effectiveShortcutsSync
                            val visual = resolveSyncRowVisual(
                                SyncCategory.SHORTCUTS, active, accountState.lastSyncedShortcutsAt,
                                accountState, false, hasSyncPassphrase, syncKeyUnreadable, syncPinUiState
                            )
                            SyncSwitchRow(
                                index = 1,
                                totalCount = 7,
                                title = stringResource(R.string.account_sync_shortcuts_title),
                                subtitle = stringResource(R.string.account_sync_shortcuts_subtitle),
                                statusBadge = visual.badge,
                                isActive = visual.isActiveGreen,
                                checked = active,
                                enabled = true,
                                lastSyncedLabel = visual.detailLabel,
                                badgeTintOverride = visual.badgeTintOverride,
                                onCheckedChange = { enabled -> onUpdateSync { it.withCategorySync(shortcuts = enabled) } }
                            )
                        }

                        item(key = "sync_bookmarks") {
                            val active = accountState.effectiveBookmarksSync
                            val visual = resolveSyncRowVisual(
                                SyncCategory.BOOKMARKS, active, accountState.lastSyncedBookmarksAt,
                                accountState, false, hasSyncPassphrase, syncKeyUnreadable, syncPinUiState
                            )
                            SyncSwitchRow(
                                index = 2,
                                totalCount = 7,
                                title = stringResource(R.string.account_sync_bookmarks_title),
                                subtitle = stringResource(R.string.account_sync_bookmarks_subtitle),
                                statusBadge = visual.badge,
                                isActive = visual.isActiveGreen,
                                checked = active,
                                enabled = true,
                                lastSyncedLabel = visual.detailLabel,
                                badgeTintOverride = visual.badgeTintOverride,
                                onCheckedChange = { enabled -> onUpdateSync { it.withCategorySync(bookmarks = enabled) } }
                            )
                        }

                        item(key = "sync_open_tabs") {
                            val active = accountState.effectiveTabsSync
                            val visual = resolveSyncRowVisual(
                                SyncCategory.OPEN_TABS, active, accountState.lastSyncedTabsAt,
                                accountState, false, hasSyncPassphrase, syncKeyUnreadable, syncPinUiState
                            )
                            SyncSwitchRow(
                                index = 3,
                                totalCount = 7,
                                title = stringResource(R.string.account_sync_open_tabs_title),
                                subtitle = stringResource(R.string.account_sync_open_tabs_subtitle),
                                statusBadge = visual.badge,
                                isActive = visual.isActiveGreen,
                                checked = active,
                                enabled = true,
                                lastSyncedLabel = visual.detailLabel,
                                badgeTintOverride = visual.badgeTintOverride,
                                onCheckedChange = { enabled -> onUpdateSync { it.withCategorySync(openTabs = enabled) } }
                            )
                        }

                        item(key = "sync_settings") {
                            val active = accountState.effectiveSettingsSync
                            val visual = resolveSyncRowVisual(
                                SyncCategory.SETTINGS, active, accountState.lastSyncedSettingsAt,
                                accountState, false, hasSyncPassphrase, syncKeyUnreadable, syncPinUiState
                            )
                            val showReupload = active && accountState.categoryStatuses[SyncCategory.SETTINGS]?.canReuploadSettings == true
                            Column {
                                SyncSwitchRow(
                                    index = 4,
                                    totalCount = 7,
                                    title = stringResource(R.string.account_sync_settings_title),
                                    subtitle = stringResource(R.string.account_sync_settings_subtitle),
                                    statusBadge = visual.badge,
                                    isActive = visual.isActiveGreen,
                                    checked = active,
                                    enabled = true,
                                    lastSyncedLabel = visual.detailLabel,
                                    badgeTintOverride = visual.badgeTintOverride,
                                    onCheckedChange = { enabled -> onUpdateSync { it.withCategorySync(settings = enabled) } }
                                )
                                if (showReupload) {
                                    ReuploadSettingsRecoveryAction(
                                        enabled = !accountState.isSyncing,
                                        onClick = onReuploadSettings
                                    )
                                }
                            }
                        }

                        item(key = "sync_autofill") {
                            val active = accountState.effectiveAutofillSync
                            val visual = resolveSyncRowVisual(
                                SyncCategory.AUTOFILL, active, accountState.lastSyncedAutofillAt,
                                accountState, true, hasSyncPassphrase, syncKeyUnreadable, syncPinUiState
                            )
                            SyncSwitchRow(
                                index = 5,
                                totalCount = 7,
                                title = stringResource(R.string.account_sync_autofill_title),
                                subtitle = stringResource(R.string.account_sync_autofill_subtitle),
                                statusBadge = visual.badge,
                                isActive = visual.isActiveGreen,
                                checked = active,
                                enabled = true,
                                lastSyncedLabel = visual.detailLabel,
                                badgeTintOverride = visual.badgeTintOverride,
                                onCheckedChange = { enabled -> onUpdateSync { it.withCategorySync(autofill = enabled) } }
                            )
                        }

                        item(key = "sync_passwords") {
                            val active = accountState.effectivePasswordsSync
                            val visual = resolveSyncRowVisual(
                                SyncCategory.PASSWORDS, active, accountState.lastSyncedPasswordsAt,
                                accountState, true, hasSyncPassphrase, syncKeyUnreadable, syncPinUiState
                            )
                            SyncSwitchRow(
                                index = 6,
                                totalCount = 7,
                                title = stringResource(R.string.account_sync_passwords_title),
                                subtitle = stringResource(R.string.account_sync_passwords_subtitle),
                                statusBadge = visual.badge,
                                isActive = visual.isActiveGreen,
                                checked = active,
                                enabled = true,
                                lastSyncedLabel = visual.detailLabel,
                                badgeTintOverride = visual.badgeTintOverride,
                                onCheckedChange = { enabled -> onUpdateSync { it.withCategorySync(passwords = enabled) } }
                            )
                        }

                        item(key = "sync_encryption_header") {
                            Spacer(modifier = Modifier.height(14.dp))
                            ExpressiveSettingsSectionTitle("End-to-end encryption")
                        }

                        item(key = "sync_pin_card") {
                            SyncPinEntryCard(
                                uiState = syncPinUiState,
                                onActionClick = {
                                    onClearSyncPinError()
                                    syncPinDialogMode = when {
                                        syncPinUiState.permanentlyLocked -> SyncPinDialogMode.RESET_CONFIRM
                                        syncPinUiState.isUnlockedLocally -> SyncPinDialogMode.CHANGE
                                        syncPinUiState.vaultExistsOnServer -> SyncPinDialogMode.UNLOCK
                                        else -> SyncPinDialogMode.SETUP
                                    }
                                },
                                onResetClick = {
                                    onClearSyncPinError()
                                    syncPinDialogMode = SyncPinDialogMode.RESET_CONFIRM
                                },
                                testTag = "bansify_sync_pin_card"
                            )
                        }
                    }

                    item(key = "account_legal_section") {
                        Spacer(modifier = Modifier.height(14.dp))
                        AccountLegalSection(showDeleteAccount = true)
                    }

                    item { Spacer(modifier = Modifier.height(28.dp)) }
                }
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

    when (syncPinDialogMode) {
        SyncPinDialogMode.SETUP -> SyncPinSetupDialog(
            uiState = syncPinUiState,
            onDismiss = { onClearSyncPinError(); syncPinDialogMode = SyncPinDialogMode.NONE },
            onConfirm = { pin -> onSetupSyncPin(pin) { ok -> if (ok) syncPinDialogMode = SyncPinDialogMode.NONE } }
        )
        SyncPinDialogMode.UNLOCK -> SyncPinUnlockDialog(
            uiState = syncPinUiState,
            onDismiss = { onClearSyncPinError(); syncPinDialogMode = SyncPinDialogMode.NONE },
            onUnlock = { pin -> onUnlockSyncPin(pin) { ok -> if (ok) syncPinDialogMode = SyncPinDialogMode.NONE } },
            onForgotPin = { onClearSyncPinError(); syncPinDialogMode = SyncPinDialogMode.RESET_CONFIRM }
        )
        SyncPinDialogMode.CHANGE -> SyncPinChangeDialog(
            uiState = syncPinUiState,
            onDismiss = { onClearSyncPinError(); syncPinDialogMode = SyncPinDialogMode.NONE },
            onChange = { cur, next -> onChangeSyncPin(cur, next) { ok -> if (ok) syncPinDialogMode = SyncPinDialogMode.NONE } }
        )
        SyncPinDialogMode.RESET_CONFIRM -> SyncPinResetConfirmDialog(
            uiState = syncPinUiState,
            onDismiss = { onClearSyncPinError(); syncPinDialogMode = SyncPinDialogMode.NONE },
            onConfirmReset = { onResetSyncPinVault { ok -> if (ok) syncPinDialogMode = SyncPinDialogMode.SETUP } }
        )
        SyncPinDialogMode.NONE -> Unit
    }
}

@Composable
private fun SignedInHeroCard(
    accountState: BansifyAccountState,
    onEditClick: () -> Unit,
    onSyncNow: () -> Unit,
    onSignOut: () -> Unit
) {
    val syncedColor = if (LocalIsDarkBrowserTheme.current) SecureGreenDark else SecureGreen
    val context = LocalContext.current
    ExpressiveGroupedCard(index = 0, totalCount = 1) {
        Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BansifyAvatar(
                    avatarUrl = accountState.avatarUrl,
                    avatarUpdatedAt = accountState.avatarUpdatedAt,
                    initial = accountState.initialLetter,
                    background = Color(accountState.avatarColorHex),
                    size = 56.dp,
                    fontSize = 24.sp
                )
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
                                UrlUtils.formatSyncTimestamp(accountState.lastSyncedAt)
                            )
                            else -> stringResource(R.string.account_sync_active_fmt, accountState.activeSyncCategoriesCount)
                        }
                        Text(
                            text = syncText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (accountState.activeSyncCategoriesCount > 0) syncedColor else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onEditClick) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = stringResource(R.string.cd_edit_profile),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton(
                    onClick = onSyncNow,
                    enabled = !accountState.isSyncing,
                    shape = RoundedCornerShape(22.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f).testTag("bansify_sync_now_button")
                ) {
                    if (accountState.isSyncing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(imageVector = Icons.Outlined.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(if (accountState.isSyncing) R.string.account_syncing_button else R.string.account_sync_now),
                        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = onSignOut,
                    shape = RoundedCornerShape(22.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f).testTag("bansify_sign_out_button")
                ) {
                    Icon(imageVector = Icons.AutoMirrored.Outlined.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.account_sign_out),
                        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            TextButton(
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://accounts.bansify.com"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("bansify_manage_account_button")
            ) {
                Text(stringResource(R.string.account_manage_account_button))
            }
        }
    }
}
