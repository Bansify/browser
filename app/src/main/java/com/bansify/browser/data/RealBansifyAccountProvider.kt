package com.bansify.browser.data

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.bansify.browser.sync.CategorySyncState
import com.bansify.browser.sync.SyncCategory
import com.bansify.browser.sync.SyncStatusCodec
import com.bansify.browser.util.suspendRunCatching
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Real Bansify Accounts provider: OAuth 2.0 + PKCE against accounts.bansify.com,
 * scoped per [BrowserProfile] (just like Chrome desktop profiles).
 *
 * Each browser profile maintains its own independent encrypted OAuth tokens, account
 * identity, sync toggles, and sync passphrase. Two profiles can sign into completely
 * different Bansify accounts, sign into the same Bansify account independently, or
 * stay signed out as local profiles.
 *
 * Legacy un-prefixed DataStore keys map to [BrowserProfileStore.DEFAULT_PROFILE_ID]
 * so existing signed-in users upgrade with zero session loss.
 */
class RealBansifyAccountProvider(private val context: Context) : BansifyAccountProvider {

    data class SignedInProfileResult(
        val profileId: String,
        val displayName: String,
        val email: String
    )

    sealed class TokenResult {
        data class Success(val accessToken: String) : TokenResult()
        data class AuthRequired(val reason: String) : TokenResult()
        data class ServerError(val statusCode: Int, val detail: String) : TokenResult()
        data class NetworkError(val cause: Throwable?) : TokenResult()
    }

    private companion object {
        /** How long a started sign-in stays valid before a new PKCE pair is generated. */
        const val PENDING_FLOW_TTL_MS = 10 * 60 * 1000L
    }

    private val refreshMutex = Mutex()
    private val _activeProfileId = MutableStateFlow(BrowserProfileStore.DEFAULT_PROFILE_ID)

    private data class KeyVerifyCache(val cipher: String, val iv: String, val decryptable: Boolean)

    @Volatile private var masterKeyVerifyCache: KeyVerifyCache? = null
    @Volatile private var passphraseVerifyCache: KeyVerifyCache? = null

    private fun isKeyMaterialDecryptable(
        cipher: String?,
        iv: String?,
        isMaster: Boolean
    ): Boolean {
        if (cipher.isNullOrBlank() || iv.isNullOrBlank()) return false
        val cached = if (isMaster) masterKeyVerifyCache else passphraseVerifyCache
        if (cached != null && cached.cipher == cipher && cached.iv == iv) {
            return cached.decryptable
        }
        val ok = runCatching { !PasswordCrypto.decrypt(cipher, iv).isNullOrBlank() }.getOrDefault(false)
        val next = KeyVerifyCache(cipher, iv, ok)
        if (isMaster) masterKeyVerifyCache = next else passphraseVerifyCache = next
        return ok
    }

    fun setActiveProfile(profileId: String) {
        _activeProfileId.value = profileId.ifBlank { BrowserProfileStore.DEFAULT_PROFILE_ID }
    }

    fun activeProfileId(): String = _activeProfileId.value

    private object FlowKeys {
        val PENDING_VERIFIER = stringPreferencesKey("pending_code_verifier")
        val PENDING_STATE = stringPreferencesKey("pending_oauth_state")
        val PENDING_AT = longPreferencesKey("pending_oauth_at")
        val PENDING_PROFILE_ID = stringPreferencesKey("pending_oauth_profile_id")
    }

    private class ScopedKeys(profileId: String) {
        private val prefix = if (profileId == BrowserProfileStore.DEFAULT_PROFILE_ID) {
            ""
        } else {
            "p_${profileId}_"
        }

        val IS_SIGNED_IN = booleanPreferencesKey("${prefix}is_signed_in")
        val USER_ID = stringPreferencesKey("${prefix}user_id")
        val DISPLAY_NAME = stringPreferencesKey("${prefix}display_name")
        val EMAIL = stringPreferencesKey("${prefix}email")
        val AVATAR_COLOR = longPreferencesKey("${prefix}avatar_color")
        val AVATAR_URL = stringPreferencesKey("${prefix}avatar_url")
        val AVATAR_UPDATED = stringPreferencesKey("${prefix}avatar_updated_at")
        val ACCESS_CIPHER = stringPreferencesKey("${prefix}access_token_cipher")
        val ACCESS_IV = stringPreferencesKey("${prefix}access_token_iv")
        val REFRESH_CIPHER = stringPreferencesKey("${prefix}refresh_token_cipher")
        val REFRESH_IV = stringPreferencesKey("${prefix}refresh_token_iv")
        val SYNC_EVERYTHING = booleanPreferencesKey("${prefix}sync_everything")
        val SYNC_SHORTCUTS = booleanPreferencesKey("${prefix}sync_shortcuts")
        val SYNC_BOOKMARKS = booleanPreferencesKey("${prefix}sync_bookmarks")
        val SYNC_SETTINGS = booleanPreferencesKey("${prefix}sync_settings")
        val SYNC_AUTOFILL = booleanPreferencesKey("${prefix}sync_autofill")
        val SYNC_PASSWORDS = booleanPreferencesKey("${prefix}sync_passwords")
        val SYNC_OPEN_TABS = booleanPreferencesKey("${prefix}sync_open_tabs")
        val AUTOCOMPLETE_SEARCHES = booleanPreferencesKey("${prefix}autocomplete_searches")
        val IMPROVE_SUGGESTIONS = booleanPreferencesKey("${prefix}improve_suggestions")
        val USAGE_REPORTS = booleanPreferencesKey("${prefix}usage_reports")
        val LAST_SYNCED_AT = longPreferencesKey("${prefix}last_synced_at")
        val LAST_SYNCED_SHORTCUTS_AT = longPreferencesKey("${prefix}last_synced_shortcuts_at")
        val LAST_SYNCED_BOOKMARKS_AT = longPreferencesKey("${prefix}last_synced_bookmarks_at")
        val LAST_SYNCED_SETTINGS_AT = longPreferencesKey("${prefix}last_synced_settings_at")
        val LAST_SYNCED_AUTOFILL_AT = longPreferencesKey("${prefix}last_synced_autofill_at")
        val LAST_SYNCED_PASSWORDS_AT = longPreferencesKey("${prefix}last_synced_passwords_at")
        val LAST_SYNCED_TABS_AT = longPreferencesKey("${prefix}last_synced_tabs_at")
        val CATEGORY_STATUSES_JSON = stringPreferencesKey("${prefix}category_statuses_json")
        val SYNC_PASSPHRASE_CIPHER = stringPreferencesKey("${prefix}sync_passphrase_cipher")
        val SYNC_PASSPHRASE_IV = stringPreferencesKey("${prefix}sync_passphrase_iv")
        val SYNC_MASTER_KEY_CIPHER = stringPreferencesKey("${prefix}sync_master_key_cipher")
        val SYNC_MASTER_KEY_IV = stringPreferencesKey("${prefix}sync_master_key_iv")
    }

    private fun readAccountState(prefs: Preferences, profileId: String): BansifyAccountState {
        val keys = ScopedKeys(profileId)
        return runCatching {
            val shortcuts = prefs[keys.SYNC_SHORTCUTS] ?: true
            val bookmarks = prefs[keys.SYNC_BOOKMARKS] ?: true
            val settings = prefs[keys.SYNC_SETTINGS] ?: true
            val autofill = prefs[keys.SYNC_AUTOFILL] ?: false
            val passwords = prefs[keys.SYNC_PASSWORDS] ?: true
            val openTabs = prefs[keys.SYNC_OPEN_TABS] ?: false
            // Master switch is ON strictly when all six individual categories are ON.
            val allOn = shortcuts && bookmarks && settings && autofill && passwords && openTabs
            BansifyAccountState(
                isSignedIn = prefs[keys.IS_SIGNED_IN] ?: false,
                userId = prefs[keys.USER_ID] ?: "",
                displayName = prefs[keys.DISPLAY_NAME] ?: "",
                email = prefs[keys.EMAIL] ?: "",
                avatarColorHex = prefs[keys.AVATAR_COLOR] ?: 0xFF1A73E8L,
                avatarUrl = prefs[keys.AVATAR_URL] ?: "",
                avatarUpdatedAt = prefs[keys.AVATAR_UPDATED] ?: "",
                syncEverything = allOn,
                syncShortcuts = shortcuts,
                syncBookmarks = bookmarks,
                syncSettings = settings,
                syncAutofill = autofill,
                syncPasswords = passwords,
                syncOpenTabs = openTabs,
                autocompleteSearches = prefs[keys.AUTOCOMPLETE_SEARCHES] ?: true,
                improveSearchSuggestions = prefs[keys.IMPROVE_SUGGESTIONS] ?: true,
                usageReportsEnabled = prefs[keys.USAGE_REPORTS] ?: false,
                lastSyncedAt = prefs[keys.LAST_SYNCED_AT] ?: 0L,
                lastSyncedShortcutsAt = prefs[keys.LAST_SYNCED_SHORTCUTS_AT] ?: 0L,
                lastSyncedBookmarksAt = prefs[keys.LAST_SYNCED_BOOKMARKS_AT] ?: 0L,
                lastSyncedSettingsAt = prefs[keys.LAST_SYNCED_SETTINGS_AT] ?: 0L,
                lastSyncedAutofillAt = prefs[keys.LAST_SYNCED_AUTOFILL_AT] ?: 0L,
                lastSyncedPasswordsAt = prefs[keys.LAST_SYNCED_PASSWORDS_AT] ?: 0L,
                lastSyncedTabsAt = prefs[keys.LAST_SYNCED_TABS_AT] ?: 0L,
                categoryStatuses = SyncStatusCodec.decodeCategoryStates(prefs[keys.CATEGORY_STATUSES_JSON]),
                isSyncing = false
            )
        }.getOrDefault(BansifyAccountState())
    }

    val hasSyncMasterKey: Flow<Boolean> = combine(
        _activeProfileId,
        context.bansifyAccountDataStore.data.catch { emit(emptyPreferences()) }
    ) { profileId, prefs ->
        val keys = ScopedKeys(profileId)
        isKeyMaterialDecryptable(prefs[keys.SYNC_MASTER_KEY_CIPHER], prefs[keys.SYNC_MASTER_KEY_IV], isMaster = true)
    }

    val hasSyncPassphrase: Flow<Boolean> = combine(
        _activeProfileId,
        context.bansifyAccountDataStore.data.catch { emit(emptyPreferences()) }
    ) { profileId, prefs ->
        val keys = ScopedKeys(profileId)
        val masterOk = isKeyMaterialDecryptable(prefs[keys.SYNC_MASTER_KEY_CIPHER], prefs[keys.SYNC_MASTER_KEY_IV], isMaster = true)
        val phraseOk = isKeyMaterialDecryptable(prefs[keys.SYNC_PASSPHRASE_CIPHER], prefs[keys.SYNC_PASSPHRASE_IV], isMaster = false)
        masterOk || phraseOk
    }

    /** Emits true when encrypted sync key material exists on disk but Android Keystore cannot decrypt it. */
    val syncKeyUnreadable: Flow<Boolean> = combine(
        _activeProfileId,
        context.bansifyAccountDataStore.data.catch { emit(emptyPreferences()) }
    ) { profileId, prefs ->
        val keys = ScopedKeys(profileId)
        val hasMasterRaw = !prefs[keys.SYNC_MASTER_KEY_CIPHER].isNullOrBlank() &&
            !prefs[keys.SYNC_MASTER_KEY_IV].isNullOrBlank()
        val hasPhraseRaw = !prefs[keys.SYNC_PASSPHRASE_CIPHER].isNullOrBlank() &&
            !prefs[keys.SYNC_PASSPHRASE_IV].isNullOrBlank()
        if (!hasMasterRaw && !hasPhraseRaw) return@combine false
        val masterOk = hasMasterRaw && isKeyMaterialDecryptable(prefs[keys.SYNC_MASTER_KEY_CIPHER], prefs[keys.SYNC_MASTER_KEY_IV], isMaster = true)
        val phraseOk = hasPhraseRaw && isKeyMaterialDecryptable(prefs[keys.SYNC_PASSPHRASE_CIPHER], prefs[keys.SYNC_PASSPHRASE_IV], isMaster = false)
        !masterOk && !phraseOk
    }

    suspend fun getSyncMasterKey(): String? {
        val keys = ScopedKeys(_activeProfileId.value)
        val prefs = context.bansifyAccountDataStore.data.first()
        val cipher = prefs[keys.SYNC_MASTER_KEY_CIPHER] ?: return null
        val iv = prefs[keys.SYNC_MASTER_KEY_IV] ?: return null
        return PasswordCrypto.decrypt(cipher, iv)?.takeIf { it.isNotBlank() }
    }

    suspend fun setSyncMasterKey(masterKey: String?) {
        val keys = ScopedKeys(_activeProfileId.value)
        val clean = masterKey?.trim().orEmpty()
        context.bansifyAccountDataStore.edit { prefs ->
            if (clean.isEmpty()) {
                prefs.remove(keys.SYNC_MASTER_KEY_CIPHER)
                prefs.remove(keys.SYNC_MASTER_KEY_IV)
            } else {
                val enc = PasswordCrypto.encrypt(clean)
                prefs[keys.SYNC_MASTER_KEY_CIPHER] = enc.cipherBase64
                prefs[keys.SYNC_MASTER_KEY_IV] = enc.ivBase64
            }
        }
    }

    /** Returns the active Sync PIN master key (`kSync`), or falls back to a legacy custom passphrase. */
    suspend fun getEffectiveSyncSecret(): String? = getSyncMasterKey() ?: getSyncPassphrase()

    suspend fun getSyncPassphrase(): String? {
        val keys = ScopedKeys(_activeProfileId.value)
        val prefs = context.bansifyAccountDataStore.data.first()
        val cipher = prefs[keys.SYNC_PASSPHRASE_CIPHER] ?: return null
        val iv = prefs[keys.SYNC_PASSPHRASE_IV] ?: return null
        return PasswordCrypto.decrypt(cipher, iv)?.takeIf { it.isNotBlank() }
    }

    suspend fun setSyncPassphrase(passphrase: String?) {
        val keys = ScopedKeys(_activeProfileId.value)
        val clean = passphrase?.trim().orEmpty()
        context.bansifyAccountDataStore.edit { prefs ->
            if (clean.isEmpty()) {
                prefs.remove(keys.SYNC_PASSPHRASE_CIPHER)
                prefs.remove(keys.SYNC_PASSPHRASE_IV)
            } else {
                val enc = PasswordCrypto.encrypt(clean)
                prefs[keys.SYNC_PASSPHRASE_CIPHER] = enc.cipherBase64
                prefs[keys.SYNC_PASSPHRASE_IV] = enc.ivBase64
            }
        }
    }

    override val accountState: Flow<BansifyAccountState> = combine(
        _activeProfileId,
        context.bansifyAccountDataStore.data.catch { emit(emptyPreferences()) }
    ) { profileId, prefs ->
        readAccountState(prefs, profileId)
    }.catch { emit(BansifyAccountState()) }

    /**
     * Emits a live map of `profileId -> BansifyAccountState` across all browser profiles
     * so the unified Profile Sheet can display each profile's real Bansify photo, name, and email.
     */
    fun profileAccountsFlow(profiles: StateFlow<List<BrowserProfile>>): Flow<Map<String, BansifyAccountState>> =
        combine(
            profiles,
            context.bansifyAccountDataStore.data.catch { emit(emptyPreferences()) }
        ) { profileList, prefs ->
            profileList.associate { profile ->
                profile.id to readAccountState(prefs, profile.id)
            }
        }.catch { emit(emptyMap()) }

    /**
     * Profile edits are not a thing in OAuth: the profile lives on Accounts.
     * Callers must use [beginSignIn] / [completeSignIn]; a no-op that reports success
     * would silently fake a signed-in state.
     */
    override suspend fun signIn(displayName: String, email: String, avatarColorHex: Long): Unit =
        error("Use beginSignIn/completeSignIn for the real OAuth flow")

    override suspend fun updateProfile(displayName: String, email: String, avatarColorHex: Long): Unit =
        error("Profile is edited on accounts.bansify.com, not in the browser")

    override suspend fun signOut() {
        clearProfileAccount(_activeProfileId.value, clearPendingFlow = true)
    }

    /**
     * Revokes tokens and wipes all Bansify Account keys for [profileId] without affecting
     * any other browser profile's account session.
     */
    suspend fun clearProfileAccount(profileId: String, clearPendingFlow: Boolean = false) {
        val keys = ScopedKeys(profileId)
        val prefsSnapshot = suspendRunCatching { context.bansifyAccountDataStore.data.first() }.getOrNull()
        val refreshToRevoke = prefsSnapshot?.let { p ->
            val c = p[keys.REFRESH_CIPHER]
            val iv = p[keys.REFRESH_IV]
            if (c != null && iv != null) runCatching { PasswordCrypto.decrypt(c, iv) }.getOrNull() else null
        }
        val accessToRevoke = prefsSnapshot?.let { p ->
            val c = p[keys.ACCESS_CIPHER]
            val iv = p[keys.ACCESS_IV]
            if (c != null && iv != null) runCatching { PasswordCrypto.decrypt(c, iv) }.getOrNull() else null
        }

        // Always wipe local tokens first so sign-out cannot fail even when offline, then revoke server-side.
        context.bansifyAccountDataStore.edit { prefs ->
            prefs[keys.IS_SIGNED_IN] = false
            prefs[keys.USER_ID] = ""
            prefs[keys.DISPLAY_NAME] = ""
            prefs[keys.EMAIL] = ""
            prefs.remove(keys.AVATAR_URL)
            prefs.remove(keys.AVATAR_UPDATED)
            prefs.remove(keys.ACCESS_CIPHER)
            prefs.remove(keys.ACCESS_IV)
            prefs.remove(keys.REFRESH_CIPHER)
            prefs.remove(keys.REFRESH_IV)
            prefs.remove(keys.SYNC_PASSPHRASE_CIPHER)
            prefs.remove(keys.SYNC_PASSPHRASE_IV)
            prefs.remove(keys.SYNC_MASTER_KEY_CIPHER)
            prefs.remove(keys.SYNC_MASTER_KEY_IV)
            prefs[keys.LAST_SYNCED_AT] = 0L
            prefs[keys.LAST_SYNCED_SHORTCUTS_AT] = 0L
            prefs[keys.LAST_SYNCED_BOOKMARKS_AT] = 0L
            prefs[keys.LAST_SYNCED_SETTINGS_AT] = 0L
            prefs[keys.LAST_SYNCED_AUTOFILL_AT] = 0L
            prefs[keys.LAST_SYNCED_PASSWORDS_AT] = 0L
            prefs[keys.LAST_SYNCED_TABS_AT] = 0L
            prefs.remove(keys.CATEGORY_STATUSES_JSON)
            if (clearPendingFlow || prefs[FlowKeys.PENDING_PROFILE_ID] == profileId) {
                prefs.remove(FlowKeys.PENDING_VERIFIER)
                prefs.remove(FlowKeys.PENDING_STATE)
                prefs.remove(FlowKeys.PENDING_AT)
                prefs.remove(FlowKeys.PENDING_PROFILE_ID)
            }
        }

        if (!refreshToRevoke.isNullOrBlank()) {
            BansifyOAuth.revoke(refreshToRevoke, tokenTypeHint = "refresh_token")
        }
        if (!accessToRevoke.isNullOrBlank()) {
            BansifyOAuth.revoke(accessToRevoke, tokenTypeHint = "access_token")
        }
    }

    override suspend fun updateSyncPreferences(transform: (BansifyAccountState) -> BansifyAccountState) {
        val profileId = _activeProfileId.value
        val keys = ScopedKeys(profileId)
        val current = readAccountState(context.bansifyAccountDataStore.data.first(), profileId)
        val updated = transform(current)
        context.bansifyAccountDataStore.edit { prefs ->
            prefs[keys.SYNC_EVERYTHING] = updated.allCategoriesOn
            prefs[keys.SYNC_SHORTCUTS] = updated.syncShortcuts
            prefs[keys.SYNC_BOOKMARKS] = updated.syncBookmarks
            prefs[keys.SYNC_SETTINGS] = updated.syncSettings
            prefs[keys.SYNC_AUTOFILL] = updated.syncAutofill
            prefs[keys.SYNC_PASSWORDS] = updated.syncPasswords
            prefs[keys.SYNC_OPEN_TABS] = updated.syncOpenTabs
            prefs[keys.AUTOCOMPLETE_SEARCHES] = updated.autocompleteSearches
            prefs[keys.IMPROVE_SUGGESTIONS] = updated.improveSearchSuggestions
            prefs[keys.USAGE_REPORTS] = updated.usageReportsEnabled
        }
    }

    /**
     * Records the timestamp after a successful SyncEngine.sync. The actual network
     * work lives in [com.bansify.browser.sync.SyncEngine]; this only stamps the UI.
     */
    override suspend fun performSync(): Long {
        val profileId = _activeProfileId.value
        val state = readAccountState(context.bansifyAccountDataStore.data.first(), profileId)
        if (!state.isSignedIn) return 0L
        val keys = ScopedKeys(profileId)
        val now = System.currentTimeMillis()
        context.bansifyAccountDataStore.edit { prefs -> prefs[keys.LAST_SYNCED_AT] = now }
        return now
    }

    /**
     * Records the overall timestamp plus individual timestamps strictly for categories
     * that actually succeeded during this sync run.
     */
    suspend fun recordCategorySyncTimestamps(
        shortcuts: Boolean,
        bookmarks: Boolean,
        settings: Boolean,
        autofill: Boolean,
        passwords: Boolean,
        openTabs: Boolean = false,
        timestamp: Long = System.currentTimeMillis()
    ): Long {
        val profileId = _activeProfileId.value
        val state = readAccountState(context.bansifyAccountDataStore.data.first(), profileId)
        if (!state.isSignedIn) return 0L
        val keys = ScopedKeys(profileId)
        context.bansifyAccountDataStore.edit { prefs ->
            prefs[keys.LAST_SYNCED_AT] = timestamp
            if (shortcuts) prefs[keys.LAST_SYNCED_SHORTCUTS_AT] = timestamp
            if (bookmarks) prefs[keys.LAST_SYNCED_BOOKMARKS_AT] = timestamp
            if (settings) prefs[keys.LAST_SYNCED_SETTINGS_AT] = timestamp
            if (autofill) prefs[keys.LAST_SYNCED_AUTOFILL_AT] = timestamp
            if (passwords) prefs[keys.LAST_SYNCED_PASSWORDS_AT] = timestamp
            if (openTabs) prefs[keys.LAST_SYNCED_TABS_AT] = timestamp
        }
        return timestamp
    }

    suspend fun recordCategoryStatuses(updates: Map<SyncCategory, CategorySyncState>) {
        if (updates.isEmpty()) return
        val profileId = _activeProfileId.value
        val keys = ScopedKeys(profileId)
        context.bansifyAccountDataStore.edit { prefs ->
            val current = SyncStatusCodec.decodeCategoryStates(prefs[keys.CATEGORY_STATUSES_JSON]).toMutableMap()
            updates.forEach { (category, state) -> current[category] = state }
            prefs[keys.CATEGORY_STATUSES_JSON] = SyncStatusCodec.encodeCategoryStates(current)
        }
    }

    /**
     * Builds the authorize URL and remembers the PKCE verifier + target profile for the callback.
     *
     * If a flow is already in progress for the SAME profile (a second tap, or coming back to
     * the consent page), the existing verifier is reused so the first code won't fail PKCE.
     */
    suspend fun beginSignIn(profileId: String = _activeProfileId.value): String {
        val targetProfileId = profileId.ifBlank { BrowserProfileStore.DEFAULT_PROFILE_ID }
        val prefs = context.bansifyAccountDataStore.data.first()
        val existingVerifier = prefs[FlowKeys.PENDING_VERIFIER]
        val existingState = prefs[FlowKeys.PENDING_STATE]
        val existingProfileId = prefs[FlowKeys.PENDING_PROFILE_ID] ?: BrowserProfileStore.DEFAULT_PROFILE_ID
        val startedAt = prefs[FlowKeys.PENDING_AT] ?: 0L
        val stillFresh = System.currentTimeMillis() - startedAt < PENDING_FLOW_TTL_MS

        if (
            !existingVerifier.isNullOrBlank() &&
            !existingState.isNullOrBlank() &&
            stillFresh &&
            existingProfileId == targetProfileId
        ) {
            return BansifyOAuth.authorizeUrl(
                BansifyOAuth.pkceFromVerifier(existingVerifier, existingState)
            )
        }

        val pkce = BansifyOAuth.newPkce()
        context.bansifyAccountDataStore.edit { p ->
            p[FlowKeys.PENDING_VERIFIER] = pkce.verifier
            p[FlowKeys.PENDING_STATE] = pkce.state
            p[FlowKeys.PENDING_AT] = System.currentTimeMillis()
            p[FlowKeys.PENDING_PROFILE_ID] = targetProfileId
        }
        return BansifyOAuth.authorizeUrl(pkce)
    }

    /** Handles the redirect from accounts.bansify.com and stores encrypted tokens for the profile that started sign-in. */
    suspend fun completeSignInWithProfile(callback: Uri): Result<SignedInProfileResult> = suspendRunCatching {
        val error = callback.getQueryParameter("error")
        if (!error.isNullOrBlank()) error("Sign-in was cancelled ($error)")

        val code = callback.getQueryParameter("code")
            ?: error("The redirect carried no code")
        val state = callback.getQueryParameter("state")

        val prefs = context.bansifyAccountDataStore.data.first()
        val expectedState = prefs[FlowKeys.PENDING_STATE]
        // CSRF: state is mandatory. A missing expected state means no in-flight flow —
        // skip verification only makes a crafted redirect acceptable, which is the bug.
        if (expectedState.isNullOrBlank()) {
            error("No sign-in was in progress (state missing)")
        }
        val startedAt = prefs[FlowKeys.PENDING_AT] ?: 0L
        if (startedAt > 0L && System.currentTimeMillis() - startedAt > PENDING_FLOW_TTL_MS) {
            context.bansifyAccountDataStore.edit { p ->
                p.remove(FlowKeys.PENDING_VERIFIER)
                p.remove(FlowKeys.PENDING_STATE)
                p.remove(FlowKeys.PENDING_AT)
                p.remove(FlowKeys.PENDING_PROFILE_ID)
            }
            error("Sign-in session expired. Please try again.")
        }
        if (state.isNullOrBlank() || state != expectedState) {
            error("Sign-in state did not match")
        }
        val verifier = prefs[FlowKeys.PENDING_VERIFIER] ?: error("No sign-in was in progress")
        val targetProfileId = prefs[FlowKeys.PENDING_PROFILE_ID]?.takeIf { it.isNotBlank() }
            ?: _activeProfileId.value

        val tokens = BansifyOAuth.exchangeCode(code, verifier).getOrThrow()
        val profile = BansifyOAuth.userInfo(tokens.accessToken).getOrThrow()

        val access = PasswordCrypto.encrypt(tokens.accessToken)
        val refresh = tokens.refreshToken?.let { PasswordCrypto.encrypt(it) }
        val keys = ScopedKeys(targetProfileId)

        context.bansifyAccountDataStore.edit { p ->
            p[keys.IS_SIGNED_IN] = true
            p[keys.USER_ID] = profile.userId
            p[keys.DISPLAY_NAME] = profile.displayName
            p[keys.AVATAR_URL] = profile.avatarUrl
            p[keys.AVATAR_UPDATED] = profile.avatarUpdatedAt
            p[keys.EMAIL] = profile.email
            p[keys.ACCESS_CIPHER] = access.cipherBase64
            p[keys.ACCESS_IV] = access.ivBase64
            if (refresh != null) {
                p[keys.REFRESH_CIPHER] = refresh.cipherBase64
                p[keys.REFRESH_IV] = refresh.ivBase64
            }
            p.remove(FlowKeys.PENDING_VERIFIER)
            p.remove(FlowKeys.PENDING_STATE)
            p.remove(FlowKeys.PENDING_AT)
            p.remove(FlowKeys.PENDING_PROFILE_ID)
            p[keys.LAST_SYNCED_AT] = 0L
            p[keys.LAST_SYNCED_SHORTCUTS_AT] = 0L
            p[keys.LAST_SYNCED_BOOKMARKS_AT] = 0L
            p[keys.LAST_SYNCED_SETTINGS_AT] = 0L
            p[keys.LAST_SYNCED_AUTOFILL_AT] = 0L
            p[keys.LAST_SYNCED_PASSWORDS_AT] = 0L
        }

        SignedInProfileResult(
            profileId = targetProfileId,
            displayName = profile.displayName,
            email = profile.email
        )
    }

    /** Handles the redirect from accounts.bansify.com and stores encrypted tokens. */
    suspend fun completeSignIn(callback: Uri): Result<Unit> =
        completeSignInWithProfile(callback).map {}

    /** Decrypted access token for API calls for the active profile. Never log this value. */
    suspend fun accessToken(): String? {
        val keys = ScopedKeys(_activeProfileId.value)
        val prefs = context.bansifyAccountDataStore.data.first()
        val cipher = prefs[keys.ACCESS_CIPHER] ?: return null
        val iv = prefs[keys.ACCESS_IV] ?: return null
        return PasswordCrypto.decrypt(cipher, iv)
    }

    /**
     * Resolves a usable access token and classifies failure causes accurately so callers can
     * distinguish expired/revoked sessions from real network outages or server errors.
     */
    suspend fun resolveAccessToken(failedToken: String? = null): TokenResult {
        val profileId = _activeProfileId.value
        val keys = ScopedKeys(profileId)
        val initialPrefs = context.bansifyAccountDataStore.data.first()
        if (initialPrefs[keys.IS_SIGNED_IN] != true) {
            return TokenResult.AuthRequired("not_signed_in")
        }
        val initialCipher = initialPrefs[keys.ACCESS_CIPHER]
        val initialIv = initialPrefs[keys.ACCESS_IV]
        val initialCurrent = if (initialCipher != null && initialIv != null) {
            PasswordCrypto.decrypt(initialCipher, initialIv)
        } else null

        if (!initialCurrent.isNullOrBlank() && (failedToken == null || initialCurrent != failedToken)) {
            return TokenResult.Success(initialCurrent)
        }

        return refreshMutex.withLock {
            // Re-check under the lock in case a concurrent caller already rotated the token.
            val prefs = context.bansifyAccountDataStore.data.first()
            if (prefs[keys.IS_SIGNED_IN] != true) {
                return@withLock TokenResult.AuthRequired("not_signed_in")
            }

            val accessCipher = prefs[keys.ACCESS_CIPHER]
            val accessIv = prefs[keys.ACCESS_IV]
            val current = if (accessCipher != null && accessIv != null) {
                PasswordCrypto.decrypt(accessCipher, accessIv)
            } else null

            if (!current.isNullOrBlank() && (failedToken == null || current != failedToken)) {
                return@withLock TokenResult.Success(current)
            }

            val refreshCipher = prefs[keys.REFRESH_CIPHER]
            val refreshIv = prefs[keys.REFRESH_IV]
            if (refreshCipher == null || refreshIv == null) {
                return@withLock TokenResult.AuthRequired("missing_refresh_token")
            }
            val refreshToken = PasswordCrypto.decrypt(refreshCipher, refreshIv)
            if (refreshToken.isNullOrBlank()) {
                return@withLock TokenResult.AuthRequired("unreadable_refresh_token")
            }

            val refreshResult = BansifyOAuth.refresh(refreshToken)
            val tokens = refreshResult.getOrElse { error ->
                return@withLock when (error) {
                    is OAuthHttpException -> {
                        if (error.statusCode in listOf(400, 401, 403) ||
                            error.errorCode == "invalid_grant" ||
                            error.errorCode == "invalid_token" ||
                            error.errorCode == "invalid_client"
                        ) {
                            TokenResult.AuthRequired(error.errorCode ?: "http_${error.statusCode}")
                        } else {
                            TokenResult.ServerError(error.statusCode, error.message)
                        }
                    }
                    is java.io.IOException -> TokenResult.NetworkError(error)
                    else -> TokenResult.ServerError(0, error::class.java.simpleName)
                }
            }
            val newAccess = runCatching { PasswordCrypto.encrypt(tokens.accessToken) }.getOrNull()
                ?: return@withLock TokenResult.AuthRequired("keystore_unavailable")
            val newRefresh = tokens.refreshToken?.let { token ->
                runCatching { PasswordCrypto.encrypt(token) }.getOrNull()
            }
            context.bansifyAccountDataStore.edit { p ->
                // Sign-out may have raced the refresh — never resurrect a cleared session.
                if (p[keys.IS_SIGNED_IN] != true) return@edit
                p[keys.ACCESS_CIPHER] = newAccess.cipherBase64
                p[keys.ACCESS_IV] = newAccess.ivBase64
                if (newRefresh != null) {
                    p[keys.REFRESH_CIPHER] = newRefresh.cipherBase64
                    p[keys.REFRESH_IV] = newRefresh.ivBase64
                }
            }
            val stillSignedIn = context.bansifyAccountDataStore.data.first()[keys.IS_SIGNED_IN] == true
            if (stillSignedIn) {
                TokenResult.Success(tokens.accessToken)
            } else {
                TokenResult.AuthRequired("signed_out")
            }
        }
    }

    /**
     * Returns a usable access token for the active profile, refreshing via the stored refresh
     * token when the current one is missing or the server has rejected it. Returns null when
     * neither token works — prefer [resolveAccessToken] when failure reason matters.
     */
    suspend fun usableAccessToken(failedToken: String? = null): String? =
        (resolveAccessToken(failedToken) as? TokenResult.Success)?.accessToken
}
