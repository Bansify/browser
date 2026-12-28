package com.bansify.browser.viewmodel

import android.os.Build
import android.util.Log
import androidx.lifecycle.viewModelScope
import com.bansify.browser.R
import com.bansify.browser.browser.ExitDataCleaner
import com.bansify.browser.browser.gecko.GeckoSessionRegistry
import com.bansify.browser.data.BansifyAccountState
import com.bansify.browser.data.RealBansifyAccountProvider
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.feedback.SoundEvent
import com.bansify.browser.sync.SyncApi
import com.bansify.browser.sync.SyncEngine
import com.bansify.browser.sync.SyncErrorInfo
import com.bansify.browser.sync.SyncErrorKind
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

// --- Bansify Account & Sync ---

fun BrowserViewModel.dismissSignInError() {
    _signInError.value = null
}

fun BrowserViewModel.startBansifySignIn() {
    val provider = accountProvider as? RealBansifyAccountProvider ?: return
    viewModelScope.launch {
        runCatching { provider.beginSignIn() }
            .onSuccess { url ->
                createNewTab(url = url, isIncognito = false)
                pendingAuthTabId = activeTab.value.id
                showSnackbar(getString(R.string.snackbar_bansify_signin_started))
            }
            .onFailure { showSnackbar(getString(R.string.snackbar_bansify_signin_failed)) }
    }
}

fun BrowserViewModel.handleBansifyAuthCallback(uri: android.net.Uri) {
    val provider = accountProvider as? RealBansifyAccountProvider ?: return
    viewModelScope.launch {
        val result = provider.completeSignInWithProfile(uri)
        val authTab = pendingAuthTabId
        pendingAuthTabId = null
        if (authTab != null && tabs.value.any { it.id == authTab }) {
            closeTab(authTab, allowUndo = false)
        }
        result
            .onSuccess { signedIn ->
                if (signedIn.displayName.isNotBlank()) {
                    profileStore.syncAccountNameToProfile(
                        profileId = signedIn.profileId,
                        accountDisplayName = signedIn.displayName
                    )
                }
                BansifyFeedback.event(SoundEvent.SIGN_IN_OK)
                lastAuthExpiredNoticeMs = 0L
                val greetingName = signedIn.displayName.takeIf { it.isNotBlank() }
                showSnackbar(
                    if (greetingName != null) "Signed in as $greetingName"
                    else getString(R.string.snackbar_signed_in_account)
                )
                refreshSyncPinStatus()
                scheduleAutoSync(debounceMs = 600L, force = true, announceOnResult = true)
            }
            .onFailure { error ->
                BansifyFeedback.event(SoundEvent.SIGN_IN_FAIL)
                val message = error.message?.trim().orEmpty()
                val kind = error::class.java.simpleName.ifBlank { "Error" }
                val detail = if (message.isBlank()) kind else "$kind: $message"
                _signInError.value = detail.take(300)
                showSnackbar(getString(R.string.snackbar_bansify_signin_failed))
            }
    }
}

/**
 * Local demo path only. The production flow is [startBansifySignIn] (real OAuth).
 * Kept so tests and the offline demo provider still compile; never reports success
 * for the real provider.
 */
fun BrowserViewModel.signInBansifyAccount(displayName: String, email: String, avatarColorHex: Long = 0xFF1A73E8L) {
    viewModelScope.launch {
        val provider = accountProvider
        if (provider is RealBansifyAccountProvider) {
            showSnackbar(getString(R.string.snackbar_bansify_signin_failed))
            return@launch
        }
        provider.signIn(displayName, email, avatarColorHex)
        BansifyFeedback.event(SoundEvent.SIGN_IN_OK)
        showSnackbar(getString(R.string.snackbar_signed_in_account))
    }
}

fun BrowserViewModel.updateBansifyProfile(displayName: String, email: String, avatarColorHex: Long) {
    viewModelScope.launch {
        val provider = accountProvider
        if (provider is RealBansifyAccountProvider) {
            showSnackbar(getString(R.string.snackbar_profile_updated))
            return@launch
        }
        provider.updateProfile(displayName, email, avatarColorHex)
        showSnackbar(getString(R.string.snackbar_profile_updated))
    }
}

fun BrowserViewModel.signOutBansifyAccount() {
    autoSyncJob?.cancel()
    lastAuthExpiredNoticeMs = 0L
    lastAutoSyncAttemptMs = 0L
    viewModelScope.launch {
        val pid = activeProfile.value.id
        accountProvider.signOut()
        syncEngine.clearRemoteTabs(pid)
        _syncPinUiState.value = SyncPinUiState()
        showSnackbar(getString(R.string.snackbar_signed_out_account))
    }
}

fun BrowserViewModel.setSyncPassphrase(passphrase: String?) {
    val provider = accountProvider as? RealBansifyAccountProvider ?: return
    viewModelScope.launch {
        runCatching { provider.setSyncPassphrase(passphrase) }
            .onSuccess {
                runCatching { syncEngine.onPassphraseChanged(accountState.value.userId, activeProfile.value.id) }
                showSnackbar(
                    if (passphrase.isNullOrBlank()) "Custom sync passphrase cleared (using account E2E key)"
                    else "Custom sync passphrase saved"
                )
                scheduleAutoSync(debounceMs = 800L, force = true)
            }
            .onFailure {
                showSnackbar("Could not securely store sync passphrase; please try again")
            }
    }
}

fun BrowserViewModel.updateBansifySync(transform: (BansifyAccountState) -> BansifyAccountState) {
    viewModelScope.launch {
        val before = accountState.value
        accountProvider.updateSyncPreferences(transform)
        val after = accountProvider.accountState.first()
        if (after.isSignedIn && after.activeSyncCategoriesCount > 0) {
            val enabledMore = after.activeSyncCategoriesCount > before.activeSyncCategoriesCount ||
                after.syncEverything != before.syncEverything ||
                after.effectiveShortcutsSync != before.effectiveShortcutsSync ||
                after.effectiveBookmarksSync != before.effectiveBookmarksSync ||
                after.effectiveSettingsSync != before.effectiveSettingsSync ||
                after.effectiveAutofillSync != before.effectiveAutofillSync ||
                after.effectivePasswordsSync != before.effectivePasswordsSync
            if (enabledMore) {
                scheduleAutoSync(debounceMs = 700L, minIntervalMs = 5_000L, force = true)
            }
        }
    }
}

fun BrowserViewModel.scheduleAutoSync(
    debounceMs: Long = 1_500L,
    minIntervalMs: Long = 30_000L,
    force: Boolean = false,
    announceOnResult: Boolean = false
) {
    val state = accountState.value
    if (!state.isSignedIn || state.activeSyncCategoriesCount == 0) return
    val now = System.currentTimeMillis()
    if (!force && (now - lastAutoSyncAttemptMs) < minIntervalMs) return
    autoSyncJob?.cancel()
    autoSyncJob = viewModelScope.launch {
        if (debounceMs > 0L) delay(debounceMs)
        val latest = accountState.value
        if (!latest.isSignedIn || latest.activeSyncCategoriesCount == 0) return@launch
        val runAt = System.currentTimeMillis()
        if (!force && (runAt - lastAutoSyncAttemptMs) < minIntervalMs) return@launch
        performSyncInternal(isManual = announceOnResult)
    }
}

fun BrowserViewModel.triggerManualSync() {
    if (!accountState.value.isSignedIn || _isSyncing.value) return
    autoSyncJob?.cancel()
    viewModelScope.launch { performSyncInternal(isManual = true) }
}

private suspend fun BrowserViewModel.performSyncInternal(isManual: Boolean) {
    if (!accountState.value.isSignedIn || _isSyncing.value) return
    _isSyncing.value = true
    lastAutoSyncAttemptMs = System.currentTimeMillis()
    try {
        val provider = accountProvider as? RealBansifyAccountProvider
        val state = accountState.value
        val options = SyncEngine.SyncOptions(
            shortcuts = state.effectiveShortcutsSync,
            bookmarks = state.effectiveBookmarksSync,
            settings = state.effectiveSettingsSync,
            autofill = state.effectiveAutofillSync,
            passwords = state.effectivePasswordsSync,
            openTabs = false
        )
        if (!options.anyEnabled) {
            if (isManual) showSnackbar(getString(R.string.snackbar_sync_no_categories))
            return
        }
        val initialTokenResult = provider?.resolveAccessToken()
            ?: RealBansifyAccountProvider.TokenResult.AuthRequired("no_provider")
        var token = when (initialTokenResult) {
            is RealBansifyAccountProvider.TokenResult.Success -> initialTokenResult.accessToken
            is RealBansifyAccountProvider.TokenResult.AuthRequired -> {
                Log.w("BansifySync", "Token resolution requires sign-in (${initialTokenResult.reason})")
                maybeNotifySyncAuthExpired(isManual)
                return
            }
            is RealBansifyAccountProvider.TokenResult.NetworkError -> {
                if (isManual) {
                    BansifyFeedback.event(SoundEvent.SIGN_IN_FAIL)
                    showSnackbar(getString(R.string.snackbar_sync_failed))
                }
                return
            }
            is RealBansifyAccountProvider.TokenResult.ServerError -> {
                if (isManual) {
                    BansifyFeedback.event(SoundEvent.SIGN_IN_FAIL)
                    showSnackbar(
                        if (initialTokenResult.statusCode in 500..599) getString(R.string.snackbar_sync_auth_unavailable)
                        else getString(R.string.snackbar_sync_unknown_error)
                    )
                }
                return
            }
        }

        val accountId = state.userId.ifBlank { state.email }
        val profileId = activeProfile.value.id
        val passphrase = provider?.getEffectiveSyncSecret()
        val deviceName = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Bansify Browser"

        var syncResult = syncEngine.sync(
            token = token,
            deviceName = deviceName,
            options = options,
            accountId = accountId,
            syncPassphrase = passphrase,
            accountEmail = state.email,
            profileId = profileId,
            addressStore = addressStore
        )

        val firstError = syncResult.exceptionOrNull()
        if (firstError != null && provider != null && SyncApi.classifySyncError(firstError).kind == SyncErrorKind.AUTH_EXPIRED) {
            when (val refreshed = provider.resolveAccessToken(failedToken = token)) {
                is RealBansifyAccountProvider.TokenResult.Success -> {
                    token = refreshed.accessToken
                    syncResult = syncEngine.sync(token, deviceName, options, accountId, passphrase, state.email, profileId, addressStore)
                }
                is RealBansifyAccountProvider.TokenResult.AuthRequired -> {
                    maybeNotifySyncAuthExpired(isManual)
                    return
                }
                is RealBansifyAccountProvider.TokenResult.NetworkError -> {
                    if (isManual) {
                        BansifyFeedback.event(SoundEvent.SIGN_IN_FAIL)
                        showSnackbar(getString(R.string.snackbar_sync_failed))
                    }
                    return
                }
                is RealBansifyAccountProvider.TokenResult.ServerError -> {
                    if (isManual) {
                        BansifyFeedback.event(SoundEvent.SIGN_IN_FAIL)
                        showSnackbar(getString(R.string.snackbar_sync_auth_unavailable))
                    }
                    return
                }
            }
        }

        val summary = syncResult.getOrNull()
        if (summary == null) {
            val err = syncResult.exceptionOrNull() ?: IllegalStateException("Unknown sync error")
            val info = SyncApi.classifySyncError(err)
            Log.w("BansifySync", "Sync failed: kind=${info.kind} status=${info.statusCode ?: -1} detail=${info.detail.take(120)}")
            handleSyncErrorSnackbar(info, isManual)
        } else {
            lastAuthExpiredNoticeMs = 0L
            provider?.recordCategorySyncTimestamps(
                shortcuts = summary.shortcutsSynced,
                bookmarks = summary.bookmarksSynced,
                settings = summary.settingsSynced,
                autofill = summary.autofillSynced,
                passwords = summary.passwordsSynced
            )
            if (summary.settingsUpdated) {
                val refreshedSettings = repository.settings.first()
                ExitDataCleaner.syncWithSettings(getApplication(), refreshedSettings)
                GeckoSessionRegistry.updateSettingsForAll(_tabs.value, refreshedSettings)
            }
            if (summary.passwordsSkippedMissingPassphrase && summary.autofillSkippedMissingPassphrase) {
                if (isManual) showSnackbar(getString(R.string.snackbar_sync_vault_needs_passphrase))
            } else if (summary.passwordsSkippedMissingPassphrase) {
                if (isManual) showSnackbar(getString(R.string.snackbar_sync_passwords_needs_passphrase))
            } else if (summary.autofillSkippedMissingPassphrase) {
                if (isManual) showSnackbar(getString(R.string.snackbar_sync_autofill_needs_passphrase))
            } else if (summary.undecryptableCredentials > 0 || summary.undecryptableAutofillEntries > 0 || summary.backupDecryptionError) {
                if (isManual) {
                    BansifyFeedback.event(SoundEvent.SIGN_IN_FAIL)
                    val detail = when {
                        summary.undecryptableCredentials > 0 -> "${summary.undecryptableCredentials} encrypted password(s)"
                        summary.undecryptableAutofillEntries > 0 -> "${summary.undecryptableAutofillEntries} encrypted autofill entry(ies)"
                        else -> "encrypted settings"
                    }
                    showSnackbar("Sync warning: enter your 6-digit Sync PIN to unlock $detail")
                }
            } else if (isManual) {
                BansifyFeedback.event(SoundEvent.SIGN_IN_OK)
                showSnackbar(getString(R.string.snackbar_sync_complete_fmt, accountState.value.activeSyncCategoriesCount))
            }
        }
    } finally {
        _isSyncing.value = false
    }
}

private fun BrowserViewModel.handleSyncErrorSnackbar(info: SyncErrorInfo, isManual: Boolean) {
    when (info.kind) {
        SyncErrorKind.AUTH_EXPIRED -> maybeNotifySyncAuthExpired(isManual)
        SyncErrorKind.NO_CATEGORIES -> if (isManual) showSnackbar(getString(R.string.snackbar_sync_no_categories))
        SyncErrorKind.AUTH_UNAVAILABLE -> if (isManual) {
            BansifyFeedback.event(SoundEvent.SIGN_IN_FAIL)
            showSnackbar(getString(R.string.snackbar_sync_auth_unavailable))
        }
        SyncErrorKind.FORBIDDEN -> if (isManual) {
            BansifyFeedback.event(SoundEvent.SIGN_IN_FAIL)
            showSnackbar(getString(R.string.snackbar_sync_forbidden))
        }
        SyncErrorKind.RATE_LIMITED -> if (isManual) {
            BansifyFeedback.event(SoundEvent.SIGN_IN_FAIL)
            showSnackbar(getString(R.string.snackbar_sync_rate_limited))
        }
        SyncErrorKind.PAYLOAD_TOO_LARGE -> if (isManual) {
            BansifyFeedback.event(SoundEvent.SIGN_IN_FAIL)
            showSnackbar(getString(R.string.snackbar_sync_too_large))
        }
        SyncErrorKind.SERVER_ERROR -> if (isManual) {
            BansifyFeedback.event(SoundEvent.SIGN_IN_FAIL)
            showSnackbar(getString(R.string.snackbar_sync_server_error_fmt, info.statusCode ?: 500))
        }
        SyncErrorKind.NETWORK_ERROR -> if (isManual) {
            BansifyFeedback.event(SoundEvent.SIGN_IN_FAIL)
            showSnackbar(getString(R.string.snackbar_sync_failed))
        }
        SyncErrorKind.UNKNOWN -> if (isManual) {
            BansifyFeedback.event(SoundEvent.SIGN_IN_FAIL)
            showSnackbar(getString(R.string.snackbar_sync_unknown_error))
        }
    }
}

private fun BrowserViewModel.maybeNotifySyncAuthExpired(isManual: Boolean) {
    val now = System.currentTimeMillis()
    if (!isManual && (now - lastAuthExpiredNoticeMs) < 30 * 60_000L) return
    lastAuthExpiredNoticeMs = now
    BansifyFeedback.event(SoundEvent.SIGN_IN_FAIL)
    showSnackbar(getString(R.string.snackbar_sync_auth_expired))
}
