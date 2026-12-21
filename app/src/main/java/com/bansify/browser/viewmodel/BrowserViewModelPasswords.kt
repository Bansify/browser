package com.bansify.browser.viewmodel

import androidx.lifecycle.viewModelScope
import com.bansify.browser.R
import com.bansify.browser.data.CredentialCsvCodec
import com.bansify.browser.data.CredentialEntity
import com.bansify.browser.data.LoginCaptureStateMachine
import com.bansify.browser.data.PasskeyCrypto
import com.bansify.browser.data.PasskeyEntity
import com.bansify.browser.data.PasswordCrypto
import com.bansify.browser.data.PendingPasswordCapture
import com.bansify.browser.data.RecoveryKeyCrypto
import com.bansify.browser.data.RecoveryKeyDeviceStore
import com.bansify.browser.data.VaultEvent
import com.bansify.browser.data.VaultStateMachine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// --- Local Password Manager (AES-GCM Keystore) & Recovery Key Vault ---

fun BrowserViewModel.onPasswordFieldDetected(tabId: String, origin: String, hasPasswordField: Boolean) {
    _passwordFieldOrigins.update { current ->
        if (hasPasswordField && origin.isNotBlank()) current + (tabId to origin) else current - tabId
    }
    if (!hasPasswordField && awaitingPasswordDrafts.containsKey(tabId)) {
        val tabUrl = _tabs.value.firstOrNull { it.id == tabId }?.url.orEmpty()
        onPasswordOutcome(tabId, origin, tabUrl, hasPasswordField = false, hasErrorMarker = false)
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
    if (decision is LoginCaptureStateMachine.CaptureDecision.PendingWait) {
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
        is LoginCaptureStateMachine.CaptureDecision.ClearedOnFailure,
        is LoginCaptureStateMachine.CaptureDecision.Ignore -> awaitingPasswordDrafts.remove(tabId)
        is LoginCaptureStateMachine.CaptureDecision.PendingWait -> Unit
        is LoginCaptureStateMachine.CaptureDecision.ConfirmedSuccess -> {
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
                if (previousSnapshot != null) repository.updateCredential(previousSnapshot)
                else repository.deleteCredential(savedId)
                loginCaptureStateMachine.forgetUndo(capture.origin, capture.username, capture.plainPassword)
                showSnackbar(getString(R.string.password_autosave_undone))
            }
        }
    )
}

fun BrowserViewModel.confirmSavePendingPassword(editedUsername: String, editedPassword: String? = null) {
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

fun BrowserViewModel.importCredentialsBatch(rows: List<CredentialCsvCodec.PlainCredentialRow>) {
    if (rows.isEmpty()) return
    viewModelScope.launch(Dispatchers.IO) {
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

fun BrowserViewModel.deletePasskey(passkey: PasskeyEntity) {
    viewModelScope.launch(Dispatchers.IO) {
        PasskeyCrypto.deleteKey(passkey.keystoreAlias)
        repository.passkeyStore.delete(passkey.id)
        showSnackbar(getString(R.string.passkey_deleted))
    }
}

fun BrowserViewModel.saveRecoveryKeySetup(words: List<String>, enableBiometricUnlock: Boolean) {
    viewModelScope.launch(Dispatchers.IO) {
        val verifier = RecoveryKeyCrypto.createVerifier(words)
        val next = VaultStateMachine.reduce(
            _vaultSnapshot.value,
            VaultEvent.ConfirmKeyCreated(verifier = verifier, wrapOnThisDevice = enableBiometricUnlock)
        )
        RecoveryKeyDeviceStore.saveSnapshot(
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
    val ok = if (verifier != null) RecoveryKeyCrypto.verifyWords(words, verifier)
    else RecoveryKeyCrypto.validateWords(words)
    if (!ok) return false
    val next = VaultStateMachine.reduce(
        current,
        VaultEvent.UnlockWithKey(keyVerified = true, wrapOnThisDevice = true)
    ).let { if (it.verifier == null) it.copy(verifier = RecoveryKeyCrypto.createVerifier(words)) else it }
    RecoveryKeyDeviceStore.saveSnapshot(getApplication(), next, wordsToWrap = words)
    _vaultSnapshot.value = next
    return true
}

fun BrowserViewModel.keepVaultDeviceOnly() {
    val next = VaultStateMachine.reduce(_vaultSnapshot.value, VaultEvent.KeepDeviceOnly)
    RecoveryKeyDeviceStore.saveSnapshot(getApplication(), next, wordsToWrap = null)
    _vaultSnapshot.value = next
}

fun BrowserViewModel.resetRecoveryVault() {
    val next = VaultStateMachine.reduce(_vaultSnapshot.value, VaultEvent.ResetVault)
    RecoveryKeyDeviceStore.clearAll(getApplication())
    RecoveryKeyDeviceStore.saveSnapshot(getApplication(), next, wordsToWrap = null)
    _vaultSnapshot.value = next
    showSnackbar(getString(R.string.recovery_key_reset_done))
}

fun BrowserViewModel.saveManualCredential(id: Long, origin: String, username: String, plainPassword: String) {
    val cleanOrigin = PasswordCrypto.extractOrigin(
        if (origin.startsWith("http://", ignoreCase = true) || origin.startsWith("https://", ignoreCase = true)) {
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
        val accountId = accountState.value.userId
        val profileId = activeProfile.value.id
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
            syncEngine.clearPendingCredentialDeletion(cleanOrigin, cleanUsername, accountId, profileId)
            showSnackbar(getString(R.string.snackbar_password_saved))
        } else {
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
