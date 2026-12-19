package com.bansify.browser.viewmodel

import android.graphics.Bitmap
import android.util.Base64
import androidx.lifecycle.viewModelScope
import com.bansify.browser.R
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.data.BansifyAccountState
import com.bansify.browser.data.BrowserOverlay
import com.bansify.browser.data.CredentialEntity
import com.bansify.browser.data.PasswordCrypto
import com.bansify.browser.data.PendingPasswordCapture
import com.bansify.browser.data.ReadingListEntity
import com.bansify.browser.data.ReadingModeContent
import com.bansify.browser.data.RealBansifyAccountProvider
import com.bansify.browser.data.WebAppManifestInfo
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.feedback.SoundEvent
import android.util.Log
import com.bansify.browser.sync.SyncApi
import com.bansify.browser.sync.SyncEngine
import com.bansify.browser.sync.SyncErrorKind
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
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
        showSnackbar(getString(R.string.snackbar_signed_out_account))
    }
}

fun BrowserViewModel.setSyncPassphrase(passphrase: String?) {
    val provider = accountProvider as? RealBansifyAccountProvider ?: return
    viewModelScope.launch {
        runCatching { provider.setSyncPassphrase(passphrase) }
            .onSuccess {
                val accountId = accountState.value.userId
                val profileId = activeProfile.value.id
                runCatching { syncEngine.onPassphraseChanged(accountId, profileId) }
                val cleared = passphrase.isNullOrBlank()
                showSnackbar(
                    if (cleared) "Custom sync passphrase cleared (using account E2E key)"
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
    viewModelScope.launch {
        performSyncInternal(isManual = true)
    }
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
                Log.w("BansifySync", "Token refresh network failure")
                if (isManual) {
                    BansifyFeedback.event(SoundEvent.SIGN_IN_FAIL)
                    showSnackbar(getString(R.string.snackbar_sync_failed))
                }
                return
            }
            is RealBansifyAccountProvider.TokenResult.ServerError -> {
                Log.w("BansifySync", "Token refresh server error (HTTP ${initialTokenResult.statusCode})")
                if (isManual) {
                    BansifyFeedback.event(SoundEvent.SIGN_IN_FAIL)
                    val msg = if (initialTokenResult.statusCode in 500..599) {
                        getString(R.string.snackbar_sync_auth_unavailable)
                    } else {
                        getString(R.string.snackbar_sync_unknown_error)
                    }
                    showSnackbar(msg)
                }
                return
            }
        }

        val accountId = state.userId.ifBlank { state.email }
        val profileId = activeProfile.value.id
        val passphrase = provider?.getSyncPassphrase()
        val deviceName = android.os.Build.MODEL?.takeIf { it.isNotBlank() } ?: "Bansify Browser"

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
            // Access token rejected server-side (HTTP 401) — refresh once and retry.
            when (val refreshed = provider.resolveAccessToken(failedToken = token)) {
                is RealBansifyAccountProvider.TokenResult.Success -> {
                    token = refreshed.accessToken
                    syncResult = syncEngine.sync(
                        token = token,
                        deviceName = deviceName,
                        options = options,
                        accountId = accountId,
                        syncPassphrase = passphrase,
                        accountEmail = state.email,
                        profileId = profileId,
                        addressStore = addressStore
                    )
                }
                is RealBansifyAccountProvider.TokenResult.AuthRequired -> {
                    Log.w("BansifySync", "Retry token refresh requires sign-in (${refreshed.reason})")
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
                com.bansify.browser.browser.ExitDataCleaner.syncWithSettings(getApplication(), refreshedSettings)
                com.bansify.browser.browser.gecko.GeckoSessionRegistry.updateSettingsForAll(
                    _tabs.value,
                    refreshedSettings
                )
            }
            if (summary.autofillSkippedMissingPassphrase) {
                if (isManual) {
                    showSnackbar(getString(R.string.snackbar_sync_autofill_needs_passphrase))
                }
            } else if (summary.undecryptableCredentials > 0 || summary.undecryptableAutofillEntries > 0 || summary.backupDecryptionError) {
                if (isManual) {
                    BansifyFeedback.event(SoundEvent.SIGN_IN_FAIL)
                    val detail = when {
                        summary.undecryptableCredentials > 0 -> "${summary.undecryptableCredentials} encrypted password(s)"
                        summary.undecryptableAutofillEntries > 0 -> "${summary.undecryptableAutofillEntries} encrypted autofill entry(ies)"
                        else -> "encrypted settings"
                    }
                    showSnackbar("Sync warning: check your Sync Passphrase to unlock $detail")
                }
            } else if (isManual) {
                BansifyFeedback.event(SoundEvent.SIGN_IN_OK)
                val activeCount = accountState.value.activeSyncCategoriesCount
                showSnackbar(getString(R.string.snackbar_sync_complete_fmt, activeCount))
            }
        }
    } finally {
        _isSyncing.value = false
    }
}

private fun BrowserViewModel.maybeNotifySyncAuthExpired(isManual: Boolean) {
    val now = System.currentTimeMillis()
    if (!isManual && (now - lastAuthExpiredNoticeMs) < 30 * 60_000L) return
    lastAuthExpiredNoticeMs = now
    BansifyFeedback.event(SoundEvent.SIGN_IN_FAIL)
    showSnackbar(getString(R.string.snackbar_sync_auth_expired))
}

// --- Local Password Manager (AES-GCM Keystore) ---

fun BrowserViewModel.onPasswordFieldDetected(tabId: String, origin: String, hasPasswordField: Boolean) {
    _passwordFieldOrigins.update { current ->
        if (hasPasswordField && origin.isNotBlank()) {
            current + (tabId to origin)
        } else {
            current - tabId
        }
    }
    if (!hasPasswordField && awaitingPasswordDrafts.containsKey(tabId)) {
        val tabUrl = _tabs.value.firstOrNull { it.id == tabId }?.url.orEmpty()
        onPasswordOutcome(
            tabId = tabId,
            currentOrigin = origin,
            currentUrl = tabUrl,
            hasPasswordField = false,
            hasErrorMarker = false
        )
    }
}

fun BrowserViewModel.onPasswordCaptureSubmitted(
    tabId: String,
    origin: String,
    username: String,
    plainPassword: String,
    submittedUrl: String = "",
    isNewPasswordField: Boolean = false
) {
    if (!settings.value.saveFormDataEnabled) return
    val tab = _tabs.value.firstOrNull { it.id == tabId }
    if (tab?.isIncognito == true) return
    val cleanOrigin = PasswordCrypto.extractOrigin(origin)
    if (cleanOrigin.isBlank() || plainPassword.isBlank()) return

    val resolvedUrl = submittedUrl.ifBlank { tab?.url.orEmpty().ifBlank { cleanOrigin } }
    val decision = loginCaptureStateMachine.onFormSubmitted(
        tabId = tabId,
        origin = cleanOrigin,
        submittedUrl = resolvedUrl,
        username = username,
        plainPassword = plainPassword,
        isNewPasswordField = isNewPasswordField,
        neverSaveOrigins = settings.value.neverSavePasswordOrigins
    )
    if (decision is com.bansify.browser.data.LoginCaptureStateMachine.CaptureDecision.PendingWait) {
        awaitingPasswordDrafts[tabId] = PendingPasswordCapture(
            origin = cleanOrigin,
            username = username.trim(),
            plainPassword = plainPassword,
            isNewPasswordField = isNewPasswordField
        )
    }
}

fun BrowserViewModel.onPasswordOutcome(
    tabId: String,
    currentOrigin: String,
    currentUrl: String,
    hasPasswordField: Boolean,
    hasErrorMarker: Boolean,
    httpStatusCode: Int = 200
) {
    val draft = awaitingPasswordDrafts[tabId] ?: return
    val decision = loginCaptureStateMachine.evaluatePageOutcome(
        tabId = tabId,
        currentOrigin = currentOrigin,
        currentUrl = currentUrl,
        hasPasswordField = hasPasswordField,
        hasErrorMarker = hasErrorMarker,
        httpStatusCode = httpStatusCode
    )
    when (decision) {
        is com.bansify.browser.data.LoginCaptureStateMachine.CaptureDecision.ClearedOnFailure,
        is com.bansify.browser.data.LoginCaptureStateMachine.CaptureDecision.Ignore -> {
            awaitingPasswordDrafts.remove(tabId)
        }
        is com.bansify.browser.data.LoginCaptureStateMachine.CaptureDecision.PendingWait -> Unit
        is com.bansify.browser.data.LoginCaptureStateMachine.CaptureDecision.ConfirmedSuccess -> {
            awaitingPasswordDrafts.remove(tabId)
            viewModelScope.launch {
                val existing = repository.getCredentialByOriginAndUsername(draft.origin, draft.username)
                if (existing != null) {
                    val existingPlain = PasswordCrypto.decrypt(existing.passwordCipher, existing.iv)
                    if (existingPlain == draft.plainPassword) {
                        loginCaptureStateMachine.markSaved(draft.origin, draft.username, draft.plainPassword)
                        return@launch
                    }
                }
                val resolved = draft.copy(existingCredentialId = existing?.id)
                if (settings.value.autoSavePasswords) {
                    autoSaveConfirmedPassword(resolved)
                } else {
                    _pendingPasswordCapture.value = resolved
                }
            }
        }
    }
}

private suspend fun BrowserViewModel.autoSaveConfirmedPassword(capture: PendingPasswordCapture) {
    val encrypted = runCatching { PasswordCrypto.encrypt(capture.plainPassword) }.getOrNull() ?: return
    val host = capture.origin.removePrefix("https://").removePrefix("http://")
    val existing = if (capture.existingCredentialId != null) {
        credentials.value.firstOrNull { it.id == capture.existingCredentialId }
    } else {
        repository.getCredentialByOriginAndUsername(capture.origin, capture.username)
    }
    val previousSnapshot = existing
    val savedId = if (existing != null) {
        repository.updateCredential(
            existing.copy(
                passwordCipher = encrypted.cipherBase64,
                iv = encrypted.ivBase64,
                createdAt = System.currentTimeMillis()
            )
        )
        existing.id
    } else {
        repository.insertCredential(
            CredentialEntity(
                origin = capture.origin,
                username = capture.username,
                passwordCipher = encrypted.cipherBase64,
                iv = encrypted.ivBase64
            )
        )
    }
    loginCaptureStateMachine.markSaved(capture.origin, capture.username, capture.plainPassword)
    syncEngine.clearPendingCredentialDeletion(capture.origin, capture.username, accountState.value.userId, activeProfile.value.id)
    scheduleAutoSync(debounceMs = 4_000L, minIntervalMs = 20_000L)
    showSnackbar(
        message = getString(R.string.password_autosaved_fmt, host),
        actionLabel = getString(R.string.undo),
        durationLong = true,
        onAction = {
            viewModelScope.launch {
                if (previousSnapshot != null) {
                    repository.updateCredential(previousSnapshot)
                } else {
                    repository.deleteCredential(savedId)
                }
                loginCaptureStateMachine.forgetUndo(capture.origin, capture.username, capture.plainPassword)
                showSnackbar(getString(R.string.password_autosave_undone))
            }
        }
    )
}

fun BrowserViewModel.confirmSavePendingPassword(
    editedUsername: String,
    editedPassword: String? = null
) {
    val pending = _pendingPasswordCapture.value ?: return
    _pendingPasswordCapture.value = null
    val finalUsername = editedUsername.trim()
    val finalPassword = editedPassword?.takeIf { it.isNotBlank() } ?: pending.plainPassword
    viewModelScope.launch {
        val encrypted = runCatching { PasswordCrypto.encrypt(finalPassword) }.getOrNull()
        if (encrypted == null) {
            showSnackbar("Could not securely encrypt password; please try again")
            return@launch
        }
        val existing = if (pending.existingCredentialId != null) {
            credentials.value.firstOrNull { it.id == pending.existingCredentialId }
        } else {
            repository.getCredentialByOriginAndUsername(pending.origin, finalUsername)
        }
        if (existing != null) {
            repository.updateCredential(
                existing.copy(
                    username = finalUsername,
                    passwordCipher = encrypted.cipherBase64,
                    iv = encrypted.ivBase64,
                    createdAt = System.currentTimeMillis()
                )
            )
            showSnackbar(getString(R.string.snackbar_password_updated))
        } else {
            repository.insertCredential(
                CredentialEntity(
                    origin = pending.origin,
                    username = finalUsername,
                    passwordCipher = encrypted.cipherBase64,
                    iv = encrypted.ivBase64
                )
            )
            syncEngine.clearPendingCredentialDeletion(pending.origin, finalUsername, accountState.value.userId, activeProfile.value.id)
            showSnackbar(getString(R.string.snackbar_password_saved))
        }
        loginCaptureStateMachine.markSaved(pending.origin, finalUsername, finalPassword)
        scheduleAutoSync(debounceMs = 4_000L, minIntervalMs = 20_000L)
    }
}

fun BrowserViewModel.dismissPendingPasswordCapture(neverSaveForSite: Boolean = false) {
    val pending = _pendingPasswordCapture.value
    _pendingPasswordCapture.value = null
    if (pending != null) {
        loginCaptureStateMachine.markRejected(pending.origin, pending.username, pending.plainPassword)
        if (neverSaveForSite) {
            val cleanOrigin = pending.origin.trim().lowercase()
            updateSettings { it.copy(neverSavePasswordOrigins = it.neverSavePasswordOrigins + cleanOrigin) }
        }
    }
}

fun BrowserViewModel.removeNeverSaveOrigin(origin: String) {
    val clean = origin.trim().lowercase()
    updateSettings { it.copy(neverSavePasswordOrigins = it.neverSavePasswordOrigins - clean) }
}

fun BrowserViewModel.importCredentialsBatch(rows: List<com.bansify.browser.data.CredentialCsvCodec.PlainCredentialRow>) {
    if (rows.isEmpty()) return
    viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
        rows.forEach { row ->
            val cleanOrigin = PasswordCrypto.extractOrigin(row.origin)
            if (cleanOrigin.isBlank() || row.password.isBlank()) return@forEach
            val encrypted = runCatching { PasswordCrypto.encrypt(row.password) }.getOrNull() ?: return@forEach
            val existing = repository.getCredentialByOriginAndUsername(cleanOrigin, row.username)
            if (existing != null) {
                repository.updateCredential(
                    existing.copy(
                        passwordCipher = encrypted.cipherBase64,
                        iv = encrypted.ivBase64,
                        createdAt = row.updatedAtMs
                    )
                )
            } else {
                repository.insertCredential(
                    CredentialEntity(
                        origin = cleanOrigin,
                        username = row.username,
                        passwordCipher = encrypted.cipherBase64,
                        iv = encrypted.ivBase64,
                        createdAt = row.updatedAtMs
                    )
                )
            }
        }
        scheduleAutoSync(debounceMs = 4_000L, minIntervalMs = 20_000L)
    }
}

fun BrowserViewModel.deletePasskey(passkey: com.bansify.browser.data.PasskeyEntity) {
    viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
        com.bansify.browser.data.PasskeyCrypto.deleteKey(passkey.keystoreAlias)
        repository.passkeyStore.delete(passkey.id)
        showSnackbar(getString(R.string.passkey_deleted))
    }
}

// --- Recovery Key Vault (Parts D & E) ---

fun BrowserViewModel.saveRecoveryKeySetup(words: List<String>, enableBiometricUnlock: Boolean) {
    viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
        val verifier = com.bansify.browser.data.RecoveryKeyCrypto.createVerifier(words)
        val next = com.bansify.browser.data.VaultStateMachine.reduce(
            _vaultSnapshot.value,
            com.bansify.browser.data.VaultEvent.ConfirmKeyCreated(
                verifier = verifier,
                wrapOnThisDevice = enableBiometricUnlock
            )
        )
        com.bansify.browser.data.RecoveryKeyDeviceStore.saveSnapshot(
            getApplication(),
            next,
            wordsToWrap = if (enableBiometricUnlock) words else null
        )
        _vaultSnapshot.value = next
    }
}

fun BrowserViewModel.unlockVaultWithRecoveryKey(words: List<String>): Boolean {
    val current = _vaultSnapshot.value
    val verifier = current.verifier
    val ok = if (verifier != null) {
        com.bansify.browser.data.RecoveryKeyCrypto.verifyWords(words, verifier)
    } else {
        com.bansify.browser.data.RecoveryKeyCrypto.validateWords(words)
    }
    if (!ok) return false
    val next = com.bansify.browser.data.VaultStateMachine.reduce(
        current,
        com.bansify.browser.data.VaultEvent.UnlockWithKey(keyVerified = true, wrapOnThisDevice = true)
    ).let { if (it.verifier == null) it.copy(verifier = com.bansify.browser.data.RecoveryKeyCrypto.createVerifier(words)) else it }
    com.bansify.browser.data.RecoveryKeyDeviceStore.saveSnapshot(getApplication(), next, wordsToWrap = words)
    _vaultSnapshot.value = next
    return true
}

fun BrowserViewModel.keepVaultDeviceOnly() {
    val next = com.bansify.browser.data.VaultStateMachine.reduce(
        _vaultSnapshot.value,
        com.bansify.browser.data.VaultEvent.KeepDeviceOnly
    )
    com.bansify.browser.data.RecoveryKeyDeviceStore.saveSnapshot(getApplication(), next, wordsToWrap = null)
    _vaultSnapshot.value = next
}

fun BrowserViewModel.resetRecoveryVault() {
    val next = com.bansify.browser.data.VaultStateMachine.reduce(
        _vaultSnapshot.value,
        com.bansify.browser.data.VaultEvent.ResetVault
    )
    com.bansify.browser.data.RecoveryKeyDeviceStore.clearAll(getApplication())
    com.bansify.browser.data.RecoveryKeyDeviceStore.saveSnapshot(getApplication(), next, wordsToWrap = null)
    _vaultSnapshot.value = next
    showSnackbar(getString(R.string.recovery_key_reset_done))
}

fun BrowserViewModel.saveManualCredential(id: Long, origin: String, username: String, plainPassword: String) {
    val cleanOrigin = PasswordCrypto.extractOrigin(
        if (origin.startsWith("http://", ignoreCase = true) ||
            origin.startsWith("https://", ignoreCase = true)
        ) {
            origin
        } else {
            "https://$origin"
        }
    )
    val cleanUsername = username.trim()
    if (cleanOrigin.isBlank() || plainPassword.isBlank()) return
    viewModelScope.launch {
        val encrypted = runCatching { PasswordCrypto.encrypt(plainPassword) }.getOrNull()
        if (encrypted == null) {
            showSnackbar("Could not securely encrypt password; please try again")
            return@launch
        }
        if (id == 0L) {
            val existing = repository.getCredentialByOriginAndUsername(cleanOrigin, cleanUsername)
            if (existing != null) {
                repository.updateCredential(
                    existing.copy(
                        passwordCipher = encrypted.cipherBase64,
                        iv = encrypted.ivBase64,
                        createdAt = System.currentTimeMillis()
                    )
                )
            } else {
                repository.insertCredential(
                    CredentialEntity(
                        origin = cleanOrigin,
                        username = cleanUsername,
                        passwordCipher = encrypted.cipherBase64,
                        iv = encrypted.ivBase64
                    )
                )
            }
            val accountId = accountState.value.userId
            val profileId = activeProfile.value.id
            syncEngine.clearPendingCredentialDeletion(cleanOrigin, cleanUsername, accountId, profileId)
            showSnackbar(getString(R.string.snackbar_password_saved))
        } else {
            val accountId = accountState.value.userId
            val profileId = activeProfile.value.id
            val previous = repository.credentials.first().firstOrNull { it.id == id }
            val resolvedProfileId = previous?.profileId?.ifBlank { profileId } ?: profileId
            if (previous != null && (previous.origin != cleanOrigin || previous.username != cleanUsername)) {
                syncEngine.recordCredentialDeleted(previous.origin, previous.username, accountId, profileId)
            }
            syncEngine.clearPendingCredentialDeletion(cleanOrigin, cleanUsername, accountId, profileId)
            repository.updateCredential(
                CredentialEntity(
                    id = id,
                    origin = cleanOrigin,
                    username = cleanUsername,
                    passwordCipher = encrypted.cipherBase64,
                    iv = encrypted.ivBase64,
                    createdAt = System.currentTimeMillis(),
                    profileId = resolvedProfileId
                )
            )
            showSnackbar(getString(R.string.snackbar_password_updated))
        }
        scheduleAutoSync(debounceMs = 4_000L, minIntervalMs = 20_000L)
    }
}

fun BrowserViewModel.deleteCredential(id: Long) {
    viewModelScope.launch {
        val accountId = accountState.value.userId
        val profileId = activeProfile.value.id
        val existing = repository.credentials.first().firstOrNull { it.id == id }
        repository.deleteCredential(id)
        if (existing != null) {
            syncEngine.recordCredentialDeleted(existing.origin, existing.username, accountId, profileId)
        }
        showSnackbar(getString(R.string.snackbar_password_deleted))
        scheduleAutoSync(debounceMs = 4_000L, minIntervalMs = 20_000L)
    }
}

fun BrowserViewModel.deleteAllCredentials() {
    viewModelScope.launch {
        val accountId = accountState.value.userId
        val profileId = activeProfile.value.id
        val all = repository.credentials.first()
        repository.deleteAllCredentials()
        all.forEach { c -> syncEngine.recordCredentialDeleted(c.origin, c.username, accountId, profileId) }
        showSnackbar(getString(R.string.snackbar_all_passwords_deleted))
        scheduleAutoSync(debounceMs = 4_000L, minIntervalMs = 20_000L)
    }
}

// --- Reading List (Offline-Capable) & Add to Home Screen ---

fun BrowserViewModel.addActiveTabToReadingList(extractedTitle: String, paragraphs: List<String>) {
    val tab = activeTab.value
    if (tab.isNewTab) return
    val resolvedTitle = extractedTitle.trim().ifBlank { tab.title.ifBlank { tab.url } }
    val domain = UrlUtils.extractShortDomain(tab.url).ifBlank { tab.url }
    val articleText = paragraphs.joinToString("\n\n")
    val thumbBase64 = encodeThumbnailBase64(tab.thumbnail ?: tab.favicon)

    viewModelScope.launch {
        val existing = repository.getReadingListByUrl(tab.url)
        if (existing != null) {
            repository.updateReadingListItem(
                existing.copy(
                    title = resolvedTitle,
                    domain = domain,
                    articleText = articleText.ifBlank { existing.articleText },
                    thumbnailBase64 = thumbBase64.ifBlank { existing.thumbnailBase64 },
                    savedAt = System.currentTimeMillis()
                )
            )
        } else {
            repository.insertReadingListItem(
                ReadingListEntity(
                    title = resolvedTitle,
                    url = tab.url,
                    domain = domain,
                    articleText = articleText,
                    thumbnailBase64 = thumbBase64,
                    isRead = false
                )
            )
        }
        BansifyFeedback.event(SoundEvent.BOOKMARK_ADD)
        showSnackbar(
            message = getString(R.string.snackbar_added_to_reading_list),
            actionLabel = getString(R.string.action_view),
            onAction = { openOverlay(BrowserOverlay.ReadingList) }
        )
    }
}

fun BrowserViewModel.openReadingListItemOffline(item: ReadingListEntity) {
    viewModelScope.launch {
        if (!item.isRead) {
            repository.setReadingListItemRead(item.id, true)
        }
    }
    _overlay.value = BrowserOverlay.None
    val paragraphs = item.articleText
        .split("\n\n")
        .map { it.trim() }
        .filter { it.isNotBlank() }
    if (paragraphs.isNotEmpty()) {
        _readingModeContent.value = ReadingModeContent(
            title = item.title,
            domain = item.domain,
            url = item.url,
            paragraphs = paragraphs
        )
    } else {
        openUrlInActiveTab(item.url)
    }
}

fun BrowserViewModel.toggleReadingListItemRead(item: ReadingListEntity) {
    viewModelScope.launch {
        repository.setReadingListItemRead(item.id, !item.isRead)
    }
}

fun BrowserViewModel.deleteReadingListItem(id: Long) {
    viewModelScope.launch {
        repository.deleteReadingListItem(id)
        BansifyFeedback.event(SoundEvent.BOOKMARK_REMOVE)
        showSnackbar(getString(R.string.snackbar_removed_from_reading_list))
    }
}

private fun encodeThumbnailBase64(bitmap: Bitmap?): String {
    if (bitmap == null || bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return ""
    return runCatching {
        val scaled = Bitmap.createScaledBitmap(bitmap, 96, 96, true)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 70, out)
        if (scaled !== bitmap && !scaled.isRecycled) {
            scaled.recycle()
        }
        Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }.getOrDefault("")
}

fun BrowserViewModel.showAddToHomeScreenSheet(info: WebAppManifestInfo) {
    _pendingHomeScreenShortcut.value = info
}

fun BrowserViewModel.dismissAddToHomeScreenSheet() {
    _pendingHomeScreenShortcut.value = null
}

// --- Multiple Browser Profiles ---

fun BrowserViewModel.setProfileSwitcherVisible(visible: Boolean) {
    _showProfileSwitcherSheet.value = visible
}

fun BrowserViewModel.switchBrowserProfile(
    profileId: String,
    startSignInAfterSwitch: Boolean = false
) {
    val currentProfile = activeProfile.value
    if (currentProfile.id == profileId) {
        if (startSignInAfterSwitch) startBansifySignIn()
        return
    }
    persistTabsJob?.cancel()
    persistTabsJob = null
    profileSwitchJob?.cancel()

    val currentTabs = _tabs.value
    val outgoingValidIds = currentTabs.filter { !it.isIncognito }.map { it.id }.toSet()
    val outgoingStates = HashMap<String, String>().apply {
        putAll(tabSerializedStates.filterKeys { it in outgoingValidIds })
        putAll(com.bansify.browser.browser.gecko.GeckoSessionRegistry.exportSerializedSessionStates(outgoingValidIds))
    }
    profileStore.saveTabsForProfile(currentProfile.id, currentTabs)

    val knownUrlsForCookies = buildList {
        currentTabs.filter { !it.isIncognito && !it.isNewTab }.forEach { add(it.url) }
        bookmarks.value.forEach { add(it.url) }
        shortcuts.value.forEach { add(it.url) }
        history.value.take(60).forEach { add(it.url) }
    }

    // Freeze persistence before swapping profileId so outgoing or placeholder tabs cannot
    // overwrite the incoming profile's saved Room rows while IO loads complete.
    isInitialTabsRestored = false
    tabSerializedStates.clear()
    com.bansify.browser.browser.gecko.GeckoSessionRegistry.clearAllSerializedStates()
    currentTabs.forEach { tab -> emitDestroyedTab(tab.id) }

    val transitionPlaceholder = com.bansify.browser.data.BrowserTab(
        isDesktopSite = settings.value.defaultDesktopSite
    )
    _tabs.value = listOf(transitionPlaceholder)
    _activeTabId.value = transitionPlaceholder.id
    _pageError.value = null
    _findInPage.value = com.bansify.browser.data.FindInPageState()
    _readingModeContent.value = null
    _passwordFieldOrigins.value = emptyMap()
    _detectedVideos.value = emptyMap()

    val target = profileStore.selectProfile(profileId)
    com.bansify.browser.browser.gecko.GeckoSessionRegistry.activeProfileId = target.id
    repository.setActiveProfile(target.id)
    (accountProvider as? RealBansifyAccountProvider)?.setActiveProfile(target.id)

    profileSwitchJob = viewModelScope.launch {
        try {
            runCatching { repository.persistOpenTabs(currentTabs, currentProfile.id, outgoingStates) }
            // Sync contextual profile state BEFORE creating/loading the target profile's tabs.
            profileStore.swapCookieJarToProfile(
                outgoingProfileId = currentProfile.id,
                targetProfileId = target.id,
                knownUrls = knownUrlsForCookies
            )

            val savedTargetRows = runCatching { repository.loadSavedTabs(target.id) }.getOrDefault(emptyList())
            val restoredTargetStateMap = savedTargetRows.mapNotNull { entity ->
                entity.sessionStateJson?.takeIf { it.isNotBlank() }?.let { entity.tabId to it }
            }.toMap()
            if (restoredTargetStateMap.isNotEmpty()) {
                tabSerializedStates.putAll(restoredTargetStateMap)
                com.bansify.browser.browser.gecko.GeckoSessionRegistry.restoreSerializedStates(restoredTargetStateMap)
            }
            val roomTabs = savedTargetRows.map {
                com.bansify.browser.data.BrowserTab(
                    id = it.tabId,
                    url = it.url,
                    title = it.title,
                    isIncognito = false,
                    isDesktopSite = it.isDesktopSite,
                    groupName = it.groupName,
                    groupColor = it.groupColor,
                    isSecure = it.url.startsWith("https://", ignoreCase = true),
                    lastAccessedAt = it.lastAccessedAt
                )
            }
            val loadedTabs = roomTabs.ifEmpty {
                profileStore.loadTabsForProfile(target.id).ifEmpty {
                    listOf(com.bansify.browser.data.BrowserTab(isDesktopSite = settings.value.defaultDesktopSite))
                }
            }
            emitDestroyedTab(transitionPlaceholder.id)
            _tabs.value = loadedTabs
            val nextActive = loadedTabs.maxByOrNull { it.lastAccessedAt } ?: loadedTabs.last()
            _activeTabId.value = nextActive.id
            if (!nextActive.isNewTab && nextActive.url.isNotBlank()) {
                emitLoadUrl(nextActive.id, nextActive.url)
            }
            runCatching { repository.ensureDefaultShortcuts(target.id) }
            runCatching { profileStore.saveTabsForProfile(target.id, loadedTabs) }
            runCatching { repository.persistOpenTabs(loadedTabs, target.id, restoredTargetStateMap) }
            isInitialTabsRestored = true

            val displayName = profileAccounts.value[target.id]
                ?.takeIf { it.isSignedIn && it.displayName.isNotBlank() }
                ?.displayName
                ?: target.name
            showSnackbar("Switched to $displayName")
            if (startSignInAfterSwitch) {
                startBansifySignIn()
            }
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            isInitialTabsRestored = true
        }
    }
}

fun BrowserViewModel.createAndSwitchBrowserProfile(
    name: String,
    badgeLabel: String = "",
    colorHex: Long,
    startSignInAfterCreate: Boolean = false
) {
    val created = profileStore.addProfile(name, badgeLabel, colorHex)
    switchBrowserProfile(created.id, startSignInAfterSwitch = startSignInAfterCreate)
}

fun BrowserViewModel.renameBrowserProfile(profileId: String, newName: String) {
    val clean = newName.trim()
    if (clean.isBlank()) return
    profileStore.renameProfile(profileId, clean)
    showSnackbar("Profile renamed to $clean")
}

fun BrowserViewModel.deleteBrowserProfile(profileId: String) {
    val wasActive = activeProfile.value.id == profileId
    val outgoingTabs = _tabs.value
    val provider = accountProvider as? RealBansifyAccountProvider
    var transitionPlaceholder: com.bansify.browser.data.BrowserTab? = null

    if (wasActive) {
        persistTabsJob?.cancel()
        persistTabsJob = null
        profileSwitchJob?.cancel()
        isInitialTabsRestored = false
        tabSerializedStates.clear()
        com.bansify.browser.browser.gecko.GeckoSessionRegistry.clearAllSerializedStates()
        outgoingTabs.forEach { tab -> emitDestroyedTab(tab.id) }
        val placeholder = com.bansify.browser.data.BrowserTab(
            isDesktopSite = settings.value.defaultDesktopSite
        )
        transitionPlaceholder = placeholder
        _tabs.value = listOf(placeholder)
        _activeTabId.value = placeholder.id
        _pageError.value = null
        _findInPage.value = com.bansify.browser.data.FindInPageState()
        _readingModeContent.value = null
        _passwordFieldOrigins.value = emptyMap()
        _detectedVideos.value = emptyMap()
    }

    val fallback = profileStore.deleteProfile(profileId)
    if (wasActive) {
        com.bansify.browser.browser.gecko.GeckoSessionRegistry.activeProfileId = fallback.id
        repository.setActiveProfile(fallback.id)
        provider?.setActiveProfile(fallback.id)
    }
    com.bansify.browser.browser.gecko.GeckoRuntimeProvider.clearDataForSessionContext(profileId)

    val job = viewModelScope.launch {
        try {
            runCatching { provider?.clearProfileAccount(profileId) }
            runCatching { repository.clearProfileData(profileId) }
            runCatching { syncEngine.clearProfileSyncData(profileId) }
            if (wasActive) {
                profileStore.swapCookieJarToProfile(
                    outgoingProfileId = null,
                    targetProfileId = fallback.id,
                    knownUrls = emptyList()
                )
                val savedFallbackRows = runCatching { repository.loadSavedTabs(fallback.id) }.getOrDefault(emptyList())
                val restoredFallbackStateMap = savedFallbackRows.mapNotNull { entity ->
                    entity.sessionStateJson?.takeIf { it.isNotBlank() }?.let { entity.tabId to it }
                }.toMap()
                if (restoredFallbackStateMap.isNotEmpty()) {
                    tabSerializedStates.putAll(restoredFallbackStateMap)
                    com.bansify.browser.browser.gecko.GeckoSessionRegistry.restoreSerializedStates(restoredFallbackStateMap)
                }
                val roomTabs = savedFallbackRows.map {
                    com.bansify.browser.data.BrowserTab(
                        id = it.tabId,
                        url = it.url,
                        title = it.title,
                        isIncognito = false,
                        isDesktopSite = it.isDesktopSite,
                        groupName = it.groupName,
                        groupColor = it.groupColor,
                        isSecure = it.url.startsWith("https://", ignoreCase = true),
                        lastAccessedAt = it.lastAccessedAt
                    )
                }
                val loadedTabs = roomTabs.ifEmpty {
                    profileStore.loadTabsForProfile(fallback.id).ifEmpty {
                        listOf(com.bansify.browser.data.BrowserTab(isDesktopSite = settings.value.defaultDesktopSite))
                    }
                }
                transitionPlaceholder?.let { emitDestroyedTab(it.id) }
                _tabs.value = loadedTabs
                val nextActive = loadedTabs.maxByOrNull { it.lastAccessedAt } ?: loadedTabs.last()
                _activeTabId.value = nextActive.id
                if (!nextActive.isNewTab && nextActive.url.isNotBlank()) {
                    emitLoadUrl(nextActive.id, nextActive.url)
                }
                runCatching { repository.ensureDefaultShortcuts(fallback.id) }
                runCatching { profileStore.saveTabsForProfile(fallback.id, loadedTabs) }
                runCatching { repository.persistOpenTabs(loadedTabs, fallback.id, restoredFallbackStateMap) }
                isInitialTabsRestored = true
            }
            showSnackbar("Profile removed")
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            if (wasActive) isInitialTabsRestored = true
        }
    }
    if (wasActive) {
        profileSwitchJob = job
    }
}

