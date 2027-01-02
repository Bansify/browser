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
import com.bansify.browser.sync.CategorySyncState
import com.bansify.browser.sync.SyncApi
import com.bansify.browser.sync.SyncCategory
import com.bansify.browser.sync.SyncCategoryStatus
import com.bansify.browser.sync.SyncEngine
import com.bansify.browser.sync.SyncErrorInfo
import com.bansify.browser.sync.SyncErrorKind
import kotlinx.coroutines.CancellationException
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
    pendingSyncResync = false
    pendingSyncManual = false
    pendingSyncForceReuploadSettings = false
    lastSyncFailed = false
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
                after.effectivePasswordsSync != before.effectivePasswordsSync ||
                after.effectiveTabsSync != before.effectiveTabsSync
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
    if (_isSyncing.value) {
        pendingSyncResync = true
        if (announceOnResult) pendingSyncManual = true
        return
    }
    val now = System.currentTimeMillis()
    if (!force && !lastSyncFailed && (now - lastAutoSyncAttemptMs) < minIntervalMs) return
    autoSyncJob?.cancel()
    autoSyncJob = viewModelScope.launch {
        if (debounceMs > 0L) delay(debounceMs)
        val latest = accountState.value
        if (!latest.isSignedIn || latest.activeSyncCategoriesCount == 0) return@launch
        val runAt = System.currentTimeMillis()
        if (!force && !lastSyncFailed && (runAt - lastAutoSyncAttemptMs) < minIntervalMs) return@launch
        performSyncInternal(isManual = announceOnResult, forceReuploadSettings = false)
    }
}

fun BrowserViewModel.retrySyncIfNeeded() {
    val state = accountState.value
    if (!state.isSignedIn || state.activeSyncCategoriesCount == 0) return
    if (!lastSyncFailed && !pendingSyncResync) return
    scheduleAutoSync(debounceMs = 1_200L, minIntervalMs = 10_000L, force = true)
}

fun BrowserViewModel.reuploadLocalSettings() {
    if (!accountState.value.isSignedIn) return
    autoSyncJob?.cancel()
    if (_isSyncing.value) {
        pendingSyncResync = true
        pendingSyncManual = true
        pendingSyncForceReuploadSettings = true
        return
    }
    viewModelScope.launch {
        performSyncInternal(isManual = true, forceReuploadSettings = true)
    }
}

fun BrowserViewModel.triggerManualSync() {
    if (!accountState.value.isSignedIn) return
    if (_isSyncing.value) {
        pendingSyncResync = true
        pendingSyncManual = true
        return
    }
    autoSyncJob?.cancel()
    viewModelScope.launch { performSyncInternal(isManual = true, forceReuploadSettings = false) }
}

private suspend fun BrowserViewModel.performSyncInternal(
    isManual: Boolean,
    forceReuploadSettings: Boolean
) {
    if (!accountState.value.isSignedIn || _isSyncing.value) {
        if (accountState.value.isSignedIn) {
            pendingSyncResync = true
            if (isManual) pendingSyncManual = true
            if (forceReuploadSettings) pendingSyncForceReuploadSettings = true
        }
        return
    }
    _isSyncing.value = true
    var runManual = isManual
    var runForceSettings = forceReuploadSettings
    try {
        while (true) {
            pendingSyncResync = false
            pendingSyncManual = false
            pendingSyncForceReuploadSettings = false
            lastAutoSyncAttemptMs = System.currentTimeMillis()
            executeSingleSyncPass(runManual, runForceSettings)
            if (!pendingSyncResync || !accountState.value.isSignedIn || accountState.value.activeSyncCategoriesCount == 0) {
                break
            }
            runManual = pendingSyncManual
            runForceSettings = pendingSyncForceReuploadSettings
        }
    } finally {
        _isSyncing.value = false
    }
}

private suspend fun BrowserViewModel.executeSingleSyncPass(
    isManual: Boolean,
    forceReuploadSettings: Boolean
) {
    val provider = accountProvider as? RealBansifyAccountProvider
    val state = accountState.value
    val options = SyncEngine.SyncOptions(
        shortcuts = state.effectiveShortcutsSync,
        bookmarks = state.effectiveBookmarksSync,
        settings = state.effectiveSettingsSync,
        autofill = state.effectiveAutofillSync,
        passwords = state.effectivePasswordsSync,
        openTabs = state.effectiveTabsSync
    )
    if (!options.anyEnabled) {
        if (isManual) showSnackbar(getString(R.string.snackbar_sync_no_categories))
        return
    }

    val initialTokenResult = try {
        provider?.resolveAccessToken() ?: RealBansifyAccountProvider.TokenResult.AuthRequired("no_provider")
    } catch (ce: CancellationException) {
        throw ce
    } catch (t: Throwable) {
        if (t is VirtualMachineError) throw t
        Log.w("BansifySync", "Token lookup failed", t)
        RealBansifyAccountProvider.TokenResult.ServerError(0, t::class.java.simpleName)
    }

    var token = when (initialTokenResult) {
        is RealBansifyAccountProvider.TokenResult.Success -> initialTokenResult.accessToken
        is RealBansifyAccountProvider.TokenResult.AuthRequired -> {
            lastSyncFailed = true
            persistUniformFailureStatus(provider, state, options, SyncCategoryStatus.AUTH_EXPIRED, "sign_in_required")
            maybeNotifySyncAuthExpired(isManual)
            return
        }
        is RealBansifyAccountProvider.TokenResult.NetworkError -> {
            lastSyncFailed = true
            persistUniformFailureStatus(provider, state, options, SyncCategoryStatus.OFFLINE, "offline")
            if (isManual) {
                BansifyFeedback.event(SoundEvent.SIGN_IN_FAIL)
                showSnackbar(getString(R.string.snackbar_sync_failed))
            }
            return
        }
        is RealBansifyAccountProvider.TokenResult.ServerError -> {
            lastSyncFailed = true
            persistUniformFailureStatus(provider, state, options, SyncCategoryStatus.SERVER_ERROR, "auth_unavailable")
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
    val keyUnreadable = syncKeyUnreadable.value
    val deviceName = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Bansify Browser"

    var syncResult = syncEngine.sync(
        token = token,
        deviceName = deviceName,
        options = options,
        accountId = accountId,
        syncPassphrase = passphrase,
        accountEmail = state.email,
        profileId = profileId,
        addressStore = addressStore,
        forceReuploadSettings = forceReuploadSettings
    )

    val firstError = syncResult.exceptionOrNull()
    if (firstError != null && provider != null && SyncApi.classifySyncError(firstError).kind == SyncErrorKind.AUTH_EXPIRED) {
        when (val refreshed = provider.resolveAccessToken(failedToken = token)) {
            is RealBansifyAccountProvider.TokenResult.Success -> {
                token = refreshed.accessToken
                syncResult = syncEngine.sync(
                    token, deviceName, options, accountId, passphrase, state.email, profileId, addressStore, forceReuploadSettings
                )
            }
            is RealBansifyAccountProvider.TokenResult.AuthRequired -> {
                lastSyncFailed = true
                persistUniformFailureStatus(provider, state, options, SyncCategoryStatus.AUTH_EXPIRED, "sign_in_required")
                maybeNotifySyncAuthExpired(isManual)
                return
            }
            is RealBansifyAccountProvider.TokenResult.NetworkError -> {
                lastSyncFailed = true
                persistUniformFailureStatus(provider, state, options, SyncCategoryStatus.OFFLINE, "offline")
                if (isManual) {
                    BansifyFeedback.event(SoundEvent.SIGN_IN_FAIL)
                    showSnackbar(getString(R.string.snackbar_sync_failed))
                }
                return
            }
            is RealBansifyAccountProvider.TokenResult.ServerError -> {
                lastSyncFailed = true
                persistUniformFailureStatus(provider, state, options, SyncCategoryStatus.SERVER_ERROR, "auth_unavailable")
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
        lastSyncFailed = true
        val err = syncResult.exceptionOrNull() ?: IllegalStateException("Unknown sync error")
        val info = SyncApi.classifySyncError(err)
        Log.w("BansifySync", "Sync failed: kind=${info.kind} status=${info.statusCode ?: -1} detail=${info.detail.take(120)}")
        val status = when (info.kind) {
            SyncErrorKind.AUTH_EXPIRED -> SyncCategoryStatus.AUTH_EXPIRED
            SyncErrorKind.RATE_LIMITED -> SyncCategoryStatus.RATE_LIMITED
            SyncErrorKind.NETWORK_ERROR -> SyncCategoryStatus.OFFLINE
            else -> SyncCategoryStatus.SERVER_ERROR
        }
        persistUniformFailureStatus(provider, state, options, status, info.errorCode ?: info.kind.name.lowercase())
        handleSyncErrorSnackbar(info, isManual)
        return
    }

    lastSyncFailed = false
    lastAuthExpiredNoticeMs = 0L
    val now = System.currentTimeMillis()
    provider?.recordCategorySyncTimestamps(
        shortcuts = summary.shortcutsSynced,
        bookmarks = summary.bookmarksSynced,
        settings = summary.settingsSynced,
        autofill = summary.autofillSynced,
        passwords = summary.passwordsSynced,
        openTabs = summary.tabsSynced,
        timestamp = now
    )
    provider?.recordCategoryStatuses(buildCategoryStatuses(state, options, summary, keyUnreadable, now))

    if (summary.settingsUpdated) {
        val refreshedSettings = repository.settings.first()
        ExitDataCleaner.syncWithSettings(getApplication(), refreshedSettings)
        GeckoSessionRegistry.updateSettingsForAll(_tabs.value, refreshedSettings)
    }

    showSyncOutcomeSnackbar(summary, keyUnreadable, isManual)
}

private fun buildCategoryStatuses(
    state: BansifyAccountState,
    options: SyncEngine.SyncOptions,
    summary: SyncEngine.Summary,
    keyUnreadable: Boolean,
    now: Long
): Map<SyncCategory, CategorySyncState> = buildMap {
    if (options.shortcuts) put(SyncCategory.SHORTCUTS, CategorySyncState(SyncCategoryStatus.SYNCED, lastSyncedAt = now))
    if (options.bookmarks) put(SyncCategory.BOOKMARKS, CategorySyncState(SyncCategoryStatus.SYNCED, lastSyncedAt = now))
    if (options.openTabs) put(SyncCategory.OPEN_TABS, CategorySyncState(SyncCategoryStatus.SYNCED, lastSyncedAt = now))
    if (options.settings) {
        val st = when {
            summary.settingsUnrecoverableLegacyBackup -> CategorySyncState(
                status = SyncCategoryStatus.DECRYPT_ERROR,
                reason = "unrecoverable_legacy_backup",
                lastSyncedAt = state.lastSyncedSettingsAt,
                canReuploadSettings = true
            )
            summary.settingsNeedsPinUnlock -> CategorySyncState(
                status = SyncCategoryStatus.NEEDS_PIN_UNLOCK,
                reason = "needs_pin_unlock",
                lastSyncedAt = state.lastSyncedSettingsAt
            )
            summary.backupDecryptionError -> CategorySyncState(
                status = SyncCategoryStatus.DECRYPT_ERROR,
                reason = "decrypt_failed",
                lastSyncedAt = state.lastSyncedSettingsAt,
                canReuploadSettings = true
            )
            else -> CategorySyncState(SyncCategoryStatus.SYNCED, lastSyncedAt = now)
        }
        put(SyncCategory.SETTINGS, st)
    }
    if (options.passwords) {
        val credIssues = summary.quarantinedCredentials + summary.localCredentialDecryptFailures + summary.rejectedCredentials
        val st = when {
            summary.passwordsSkippedMissingPassphrase && keyUnreadable -> CategorySyncState(
                SyncCategoryStatus.DECRYPT_ERROR, "key_unreadable", state.lastSyncedPasswordsAt
            )
            summary.passwordsSkippedMissingPassphrase -> CategorySyncState(
                SyncCategoryStatus.NEEDS_PIN_UNLOCK, "needs_pin_unlock", state.lastSyncedPasswordsAt
            )
            credIssues > 0 -> CategorySyncState(
                SyncCategoryStatus.DECRYPT_ERROR,
                if (summary.localCredentialDecryptFailures > 0) "local_decrypt_failed" else "partial_decrypt",
                if (summary.passwordsSynced) now else state.lastSyncedPasswordsAt,
                warningCount = credIssues
            )
            else -> CategorySyncState(SyncCategoryStatus.SYNCED, lastSyncedAt = now)
        }
        put(SyncCategory.PASSWORDS, st)
    }
    if (options.autofill) {
        val afIssues = summary.quarantinedAutofillEntries + summary.rejectedAutofill
        val st = when {
            summary.autofillSkippedMissingPassphrase && keyUnreadable -> CategorySyncState(
                SyncCategoryStatus.DECRYPT_ERROR, "key_unreadable", state.lastSyncedAutofillAt
            )
            summary.autofillSkippedMissingPassphrase -> CategorySyncState(
                SyncCategoryStatus.NEEDS_PIN_UNLOCK, "needs_pin_unlock", state.lastSyncedAutofillAt
            )
            afIssues > 0 -> CategorySyncState(
                SyncCategoryStatus.DECRYPT_ERROR, "partial_decrypt",
                if (summary.autofillSynced) now else state.lastSyncedAutofillAt,
                warningCount = afIssues
            )
            else -> CategorySyncState(SyncCategoryStatus.SYNCED, lastSyncedAt = now)
        }
        put(SyncCategory.AUTOFILL, st)
    }
}

private suspend fun persistUniformFailureStatus(
    provider: RealBansifyAccountProvider?,
    state: BansifyAccountState,
    options: SyncEngine.SyncOptions,
    status: SyncCategoryStatus,
    reason: String
) {
    if (provider == null) return
    val updates = buildMap {
        if (options.shortcuts) put(SyncCategory.SHORTCUTS, CategorySyncState(status, reason, state.lastSyncedShortcutsAt))
        if (options.bookmarks) put(SyncCategory.BOOKMARKS, CategorySyncState(status, reason, state.lastSyncedBookmarksAt))
        if (options.settings) put(SyncCategory.SETTINGS, CategorySyncState(status, reason, state.lastSyncedSettingsAt))
        if (options.autofill) put(SyncCategory.AUTOFILL, CategorySyncState(status, reason, state.lastSyncedAutofillAt))
        if (options.passwords) put(SyncCategory.PASSWORDS, CategorySyncState(status, reason, state.lastSyncedPasswordsAt))
        if (options.openTabs) put(SyncCategory.OPEN_TABS, CategorySyncState(status, reason, state.lastSyncedTabsAt))
    }
    provider.recordCategoryStatuses(updates)
}

private fun BrowserViewModel.showSyncOutcomeSnackbar(
    summary: SyncEngine.Summary,
    keyUnreadable: Boolean,
    isManual: Boolean
) {
    if (!isManual) return
    when {
        keyUnreadable && (summary.passwordsSkippedMissingPassphrase || summary.autofillSkippedMissingPassphrase) -> {
            BansifyFeedback.event(SoundEvent.SIGN_IN_FAIL)
            showSnackbar("Sync key couldn't be unlocked on this device — re-enter your Sync PIN")
        }
        summary.passwordsSkippedMissingPassphrase && summary.autofillSkippedMissingPassphrase ->
            showSnackbar(getString(R.string.snackbar_sync_vault_needs_passphrase))
        summary.passwordsSkippedMissingPassphrase ->
            showSnackbar(getString(R.string.snackbar_sync_passwords_needs_passphrase))
        summary.autofillSkippedMissingPassphrase ->
            showSnackbar(getString(R.string.snackbar_sync_autofill_needs_passphrase))
        summary.settingsUnrecoverableLegacyBackup -> {
            BansifyFeedback.event(SoundEvent.SIGN_IN_FAIL)
            showSnackbar("Older settings backup couldn't be unlocked — use Re-upload settings")
        }
        summary.quarantinedCredentials > 0 || summary.quarantinedAutofillEntries > 0 ||
            summary.localCredentialDecryptFailures > 0 || summary.backupDecryptionError -> {
            BansifyFeedback.event(SoundEvent.SIGN_IN_FAIL)
            val detail = when {
                summary.quarantinedCredentials > 0 -> "${summary.quarantinedCredentials} password(s) couldn't decrypt"
                summary.localCredentialDecryptFailures > 0 -> "${summary.localCredentialDecryptFailures} local password(s) couldn't decrypt"
                summary.quarantinedAutofillEntries > 0 -> "${summary.quarantinedAutofillEntries} autofill item(s) couldn't decrypt"
                else -> "encrypted settings"
            }
            showSnackbar("Sync warning: $detail")
        }
        else -> {
            BansifyFeedback.event(SoundEvent.SIGN_IN_OK)
            showSnackbar(getString(R.string.snackbar_sync_complete_fmt, accountState.value.activeSyncCategoriesCount))
        }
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
