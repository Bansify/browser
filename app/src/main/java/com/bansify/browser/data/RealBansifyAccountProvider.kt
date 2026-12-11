package com.bansify.browser.data

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Real Bansify Accounts provider: OAuth 2.0 + PKCE against accounts.bansify.com.
 *
 * The user taps "Continue with Bansify account", the browser opens the Accounts consent
 * page in a tab, and the redirect comes back to this app through the custom scheme. Access
 * and refresh tokens are encrypted with an Android Keystore key before they touch disk.
 */
class RealBansifyAccountProvider(private val context: Context) : BansifyAccountProvider {

    private companion object {
        /** How long a started sign-in stays valid before a new PKCE pair is generated. */
        const val PENDING_FLOW_TTL_MS = 10 * 60 * 1000L
    }

    private val refreshMutex = Mutex()

    private object Keys {
        val IS_SIGNED_IN = booleanPreferencesKey("is_signed_in")
        val USER_ID = stringPreferencesKey("user_id")
        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val EMAIL = stringPreferencesKey("email")
        val AVATAR_COLOR = longPreferencesKey("avatar_color")
        val AVATAR_URL = stringPreferencesKey("avatar_url")
        val AVATAR_UPDATED = stringPreferencesKey("avatar_updated_at")
        val ACCESS_CIPHER = stringPreferencesKey("access_token_cipher")
        val ACCESS_IV = stringPreferencesKey("access_token_iv")
        val REFRESH_CIPHER = stringPreferencesKey("refresh_token_cipher")
        val REFRESH_IV = stringPreferencesKey("refresh_token_iv")
        val PENDING_VERIFIER = stringPreferencesKey("pending_code_verifier")
        val PENDING_STATE = stringPreferencesKey("pending_oauth_state")
        val PENDING_AT = longPreferencesKey("pending_oauth_at")
        val SYNC_EVERYTHING = booleanPreferencesKey("sync_everything")
        val SYNC_BOOKMARKS = booleanPreferencesKey("sync_bookmarks")
        val SYNC_OPEN_TABS = booleanPreferencesKey("sync_open_tabs")
        val SYNC_SHORTCUTS = booleanPreferencesKey("sync_shortcuts")
        val SYNC_SETTINGS = booleanPreferencesKey("sync_settings")
        val SYNC_PASSWORDS = booleanPreferencesKey("sync_passwords")
        val AUTOCOMPLETE_SEARCHES = booleanPreferencesKey("autocomplete_searches")
        val IMPROVE_SUGGESTIONS = booleanPreferencesKey("improve_suggestions")
        val USAGE_REPORTS = booleanPreferencesKey("usage_reports")
        val LAST_SYNCED_AT = longPreferencesKey("last_synced_at")
        val SYNC_PASSPHRASE_CIPHER = stringPreferencesKey("sync_passphrase_cipher")
        val SYNC_PASSPHRASE_IV = stringPreferencesKey("sync_passphrase_iv")
    }

    val hasSyncPassphrase: Flow<Boolean> =
        context.bansifyAccountDataStore.data
            .catch { emit(emptyPreferences()) }
            .map { prefs ->
                !prefs[Keys.SYNC_PASSPHRASE_CIPHER].isNullOrBlank() &&
                    !prefs[Keys.SYNC_PASSPHRASE_IV].isNullOrBlank()
            }

    suspend fun getSyncPassphrase(): String? {
        val prefs = context.bansifyAccountDataStore.data.first()
        val cipher = prefs[Keys.SYNC_PASSPHRASE_CIPHER] ?: return null
        val iv = prefs[Keys.SYNC_PASSPHRASE_IV] ?: return null
        return PasswordCrypto.decrypt(cipher, iv)?.takeIf { it.isNotBlank() }
    }

    suspend fun setSyncPassphrase(passphrase: String?) {
        val clean = passphrase?.trim().orEmpty()
        context.bansifyAccountDataStore.edit { prefs ->
            if (clean.isEmpty()) {
                prefs.remove(Keys.SYNC_PASSPHRASE_CIPHER)
                prefs.remove(Keys.SYNC_PASSPHRASE_IV)
            } else {
                val enc = PasswordCrypto.encrypt(clean)
                prefs[Keys.SYNC_PASSPHRASE_CIPHER] = enc.cipherBase64
                prefs[Keys.SYNC_PASSPHRASE_IV] = enc.ivBase64
            }
        }
    }

    override val accountState: Flow<BansifyAccountState> =
        context.bansifyAccountDataStore.data
            .catch { emit(emptyPreferences()) }
            .map { prefs ->
                runCatching {
                    BansifyAccountState(
                        isSignedIn = prefs[Keys.IS_SIGNED_IN] ?: false,
                        userId = prefs[Keys.USER_ID] ?: "",
                        displayName = prefs[Keys.DISPLAY_NAME] ?: "",
                        email = prefs[Keys.EMAIL] ?: "",
                        avatarColorHex = prefs[Keys.AVATAR_COLOR] ?: 0xFF1A73E8L,
                        avatarUrl = prefs[Keys.AVATAR_URL] ?: "",
                        avatarUpdatedAt = prefs[Keys.AVATAR_UPDATED] ?: "",
                        syncEverything = prefs[Keys.SYNC_EVERYTHING] ?: true,
                        syncBookmarks = prefs[Keys.SYNC_BOOKMARKS] ?: true,
                        syncOpenTabs = prefs[Keys.SYNC_OPEN_TABS] ?: true,
                        syncShortcuts = prefs[Keys.SYNC_SHORTCUTS] ?: true,
                        syncSettings = prefs[Keys.SYNC_SETTINGS] ?: true,
                        syncPasswords = prefs[Keys.SYNC_PASSWORDS] ?: true,
                        autocompleteSearches = prefs[Keys.AUTOCOMPLETE_SEARCHES] ?: true,
                        improveSearchSuggestions = prefs[Keys.IMPROVE_SUGGESTIONS] ?: true,
                        usageReportsEnabled = prefs[Keys.USAGE_REPORTS] ?: false,
                        lastSyncedAt = prefs[Keys.LAST_SYNCED_AT] ?: 0L,
                        isSyncing = false
                    )
                }.getOrDefault(BansifyAccountState())
            }
            .catch { emit(BansifyAccountState()) }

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
        val prefsSnapshot = runCatching { context.bansifyAccountDataStore.data.first() }.getOrNull()
        val refreshToRevoke = prefsSnapshot?.let { p ->
            val c = p[Keys.REFRESH_CIPHER]
            val iv = p[Keys.REFRESH_IV]
            if (c != null && iv != null) runCatching { PasswordCrypto.decrypt(c, iv) }.getOrNull() else null
        }
        val accessToRevoke = prefsSnapshot?.let { p ->
            val c = p[Keys.ACCESS_CIPHER]
            val iv = p[Keys.ACCESS_IV]
            if (c != null && iv != null) runCatching { PasswordCrypto.decrypt(c, iv) }.getOrNull() else null
        }

        // Always wipe local tokens first so sign-out cannot fail even when offline, then revoke server-side.
        context.bansifyAccountDataStore.edit { prefs ->
            prefs[Keys.IS_SIGNED_IN] = false
            prefs[Keys.USER_ID] = ""
            prefs[Keys.DISPLAY_NAME] = ""
            prefs[Keys.EMAIL] = ""
            prefs.remove(Keys.AVATAR_URL)
            prefs.remove(Keys.AVATAR_UPDATED)
            prefs.remove(Keys.ACCESS_CIPHER)
            prefs.remove(Keys.ACCESS_IV)
            prefs.remove(Keys.REFRESH_CIPHER)
            prefs.remove(Keys.REFRESH_IV)
            prefs.remove(Keys.PENDING_VERIFIER)
            prefs.remove(Keys.PENDING_STATE)
            prefs.remove(Keys.PENDING_AT)
            prefs.remove(Keys.SYNC_PASSPHRASE_CIPHER)
            prefs.remove(Keys.SYNC_PASSPHRASE_IV)
            prefs[Keys.LAST_SYNCED_AT] = 0L
        }

        if (!refreshToRevoke.isNullOrBlank()) {
            BansifyOAuth.revoke(refreshToRevoke, tokenTypeHint = "refresh_token")
        }
        if (!accessToRevoke.isNullOrBlank()) {
            BansifyOAuth.revoke(accessToRevoke, tokenTypeHint = "access_token")
        }
    }

    override suspend fun updateSyncPreferences(transform: (BansifyAccountState) -> BansifyAccountState) {
        val current = accountState.first()
        val updated = transform(current)
        context.bansifyAccountDataStore.edit { prefs ->
            prefs[Keys.SYNC_EVERYTHING] = updated.syncEverything
            prefs[Keys.SYNC_BOOKMARKS] = updated.syncBookmarks
            prefs[Keys.SYNC_OPEN_TABS] = updated.syncOpenTabs
            prefs[Keys.SYNC_SHORTCUTS] = updated.syncShortcuts
            prefs[Keys.SYNC_SETTINGS] = updated.syncSettings
            prefs[Keys.SYNC_PASSWORDS] = updated.syncPasswords
            prefs[Keys.AUTOCOMPLETE_SEARCHES] = updated.autocompleteSearches
            prefs[Keys.IMPROVE_SUGGESTIONS] = updated.improveSearchSuggestions
            prefs[Keys.USAGE_REPORTS] = updated.usageReportsEnabled
        }
    }

    /**
     * Records the timestamp after a successful SyncEngine.sync. The actual network
     * work lives in [com.bansify.browser.sync.SyncEngine]; this only stamps the UI.
     */
    override suspend fun performSync(): Long {
        val state = accountState.first()
        if (!state.isSignedIn) return 0L
        val now = System.currentTimeMillis()
        context.bansifyAccountDataStore.edit { prefs -> prefs[Keys.LAST_SYNCED_AT] = now }
        return now
    }

    /**
     * Builds the authorize URL and remembers the PKCE verifier for the callback.
     *
     * If a flow is already in progress (a second tap, or coming back to the consent page),
     * the existing verifier is reused. Overwriting it would make the first code fail PKCE
     * at the token exchange, which is exactly what "sign-in did nothing" looked like.
     */
    suspend fun beginSignIn(): String {
        val prefs = context.bansifyAccountDataStore.data.first()
        val existingVerifier = prefs[Keys.PENDING_VERIFIER]
        val existingState = prefs[Keys.PENDING_STATE]
        val startedAt = prefs[Keys.PENDING_AT] ?: 0L
        val stillFresh = System.currentTimeMillis() - startedAt < PENDING_FLOW_TTL_MS

        if (!existingVerifier.isNullOrBlank() && !existingState.isNullOrBlank() && stillFresh) {
            return BansifyOAuth.authorizeUrl(
                BansifyOAuth.pkceFromVerifier(existingVerifier, existingState)
            )
        }

        val pkce = BansifyOAuth.newPkce()
        context.bansifyAccountDataStore.edit { p ->
            p[Keys.PENDING_VERIFIER] = pkce.verifier
            p[Keys.PENDING_STATE] = pkce.state
            p[Keys.PENDING_AT] = System.currentTimeMillis()
        }
        return BansifyOAuth.authorizeUrl(pkce)
    }

    /** Handles the redirect from accounts.bansify.com and stores encrypted tokens. */
    suspend fun completeSignIn(callback: Uri): Result<Unit> = runCatching {
        val error = callback.getQueryParameter("error")
        if (!error.isNullOrBlank()) error("Sign-in was cancelled ($error)")

        val code = callback.getQueryParameter("code")
            ?: error("The redirect carried no code")
        val state = callback.getQueryParameter("state")

        val prefs = context.bansifyAccountDataStore.data.first()
        val expectedState = prefs[Keys.PENDING_STATE]
        // CSRF: state is mandatory. A missing expected state means no in-flight flow —
        // skip verification only makes a crafted redirect acceptable, which is the bug.
        if (expectedState.isNullOrBlank()) {
            error("No sign-in was in progress (state missing)")
        }
        if (state.isNullOrBlank() || state != expectedState) {
            error("Sign-in state did not match")
        }
        val verifier = prefs[Keys.PENDING_VERIFIER] ?: error("No sign-in was in progress")

        val tokens = BansifyOAuth.exchangeCode(code, verifier).getOrThrow()
        val profile = BansifyOAuth.userInfo(tokens.accessToken).getOrThrow()

        val access = PasswordCrypto.encrypt(tokens.accessToken)
        val refresh = tokens.refreshToken?.let { PasswordCrypto.encrypt(it) }

        context.bansifyAccountDataStore.edit { p ->
            p[Keys.IS_SIGNED_IN] = true
            p[Keys.USER_ID] = profile.userId
            p[Keys.DISPLAY_NAME] = profile.displayName
            p[Keys.AVATAR_URL] = profile.avatarUrl
            p[Keys.AVATAR_UPDATED] = profile.avatarUpdatedAt
            p[Keys.EMAIL] = profile.email
            p[Keys.ACCESS_CIPHER] = access.cipherBase64
            p[Keys.ACCESS_IV] = access.ivBase64
            if (refresh != null) {
                p[Keys.REFRESH_CIPHER] = refresh.cipherBase64
                p[Keys.REFRESH_IV] = refresh.ivBase64
            }
            p.remove(Keys.PENDING_VERIFIER)
            p.remove(Keys.PENDING_STATE)
            p.remove(Keys.PENDING_AT)
            p[Keys.LAST_SYNCED_AT] = System.currentTimeMillis()
        }
    }

    /** Decrypted access token for API calls. Never log this value. */
    suspend fun accessToken(): String? {
        val prefs = context.bansifyAccountDataStore.data.first()
        val cipher = prefs[Keys.ACCESS_CIPHER] ?: return null
        val iv = prefs[Keys.ACCESS_IV] ?: return null
        return PasswordCrypto.decrypt(cipher, iv)
    }

    /**
     * Returns a usable access token, refreshing via the stored refresh token when the
     * current one is missing or the server has rejected it. Returns null when neither
     * token works — the caller must treat that as a hard sign-in-required failure.
     */
    suspend fun usableAccessToken(failedToken: String? = null): String? {
        val initialPrefs = context.bansifyAccountDataStore.data.first()
        val initialCipher = initialPrefs[Keys.ACCESS_CIPHER]
        val initialIv = initialPrefs[Keys.ACCESS_IV]
        val initialCurrent = if (initialCipher != null && initialIv != null) {
            PasswordCrypto.decrypt(initialCipher, initialIv)
        } else null

        if (initialCurrent != null && (failedToken == null || initialCurrent != failedToken)) {
            return initialCurrent
        }

        return refreshMutex.withLock {
            // Re-check under the lock in case a concurrent caller already rotated the token.
            val prefs = context.bansifyAccountDataStore.data.first()
            if (prefs[Keys.IS_SIGNED_IN] != true) return@withLock null

            val accessCipher = prefs[Keys.ACCESS_CIPHER]
            val accessIv = prefs[Keys.ACCESS_IV]
            val current = if (accessCipher != null && accessIv != null) {
                PasswordCrypto.decrypt(accessCipher, accessIv)
            } else null

            if (current != null && (failedToken == null || current != failedToken)) {
                return@withLock current
            }

            val refreshCipher = prefs[Keys.REFRESH_CIPHER]
            val refreshIv = prefs[Keys.REFRESH_IV]
            if (refreshCipher == null || refreshIv == null) return@withLock null
            val refreshToken = runCatching { PasswordCrypto.decrypt(refreshCipher, refreshIv) }.getOrNull()
            if (refreshToken.isNullOrBlank()) return@withLock null

            val tokens = BansifyOAuth.refresh(refreshToken).getOrNull() ?: return@withLock null
            val newAccess = runCatching { PasswordCrypto.encrypt(tokens.accessToken) }.getOrNull()
                ?: return@withLock null
            val newRefresh = tokens.refreshToken?.let { token ->
                runCatching { PasswordCrypto.encrypt(token) }.getOrNull()
            }
            context.bansifyAccountDataStore.edit { p ->
                // Sign-out may have raced the refresh — never resurrect a cleared session.
                if (p[Keys.IS_SIGNED_IN] != true) return@edit
                p[Keys.ACCESS_CIPHER] = newAccess.cipherBase64
                p[Keys.ACCESS_IV] = newAccess.ivBase64
                if (newRefresh != null) {
                    p[Keys.REFRESH_CIPHER] = newRefresh.cipherBase64
                    p[Keys.REFRESH_IV] = newRefresh.ivBase64
                }
            }
            val stillSignedIn = context.bansifyAccountDataStore.data.first()[Keys.IS_SIGNED_IN] == true
            if (stillSignedIn) tokens.accessToken else null
        }
    }
}
