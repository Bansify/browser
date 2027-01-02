package com.bansify.browser.sync.engine

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.bansify.browser.data.BrowserProfileStore

/** Scoped DataStore preference key definitions for [com.bansify.browser.sync.SyncEngine]. */
internal object SyncStoreKeys {
    val DEVICE_ID = stringPreferencesKey("device_id")
    val LEGACY_CURSOR = longPreferencesKey("cursor")
    val LEGACY_DELETED_BOOKMARK_URLS = stringPreferencesKey("deleted_bookmark_urls")
    val LEGACY_DELETED_CREDENTIAL_KEYS = stringPreferencesKey("deleted_credential_keys")
    val LEGACY_REMOTE_TABS_JSON = stringPreferencesKey("remote_tabs_json")

    private fun normalizeScope(raw: String): String {
        val clean = raw.trim().replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return clean.ifBlank { "default" }
    }

    fun scopeId(profileId: String, accountId: String): String {
        val cleanProfile = profileId.trim().ifBlank { BrowserProfileStore.DEFAULT_PROFILE_ID }
        val cleanAccount = accountId.trim().ifBlank { "default" }
        return "${cleanProfile}__${cleanAccount}"
    }

    fun isDefaultProfile(profileId: String): Boolean {
        val clean = profileId.trim()
        return clean.isBlank() || clean == BrowserProfileStore.DEFAULT_PROFILE_ID
    }

    fun remoteTabsKey(profileId: String): Preferences.Key<String> {
        val cleanProfile = profileId.trim().ifBlank { BrowserProfileStore.DEFAULT_PROFILE_ID }
        return stringPreferencesKey("remote_tabs_json_${normalizeScope(cleanProfile)}")
    }

    fun bookmarksCursorKey(scope: String) =
        longPreferencesKey("cursor_bookmarks_${normalizeScope(scope)}")

    fun bookmarksPushedAtKey(scope: String) =
        longPreferencesKey("pushed_at_bookmarks_${normalizeScope(scope)}")

    fun shortcutsCursorKey(scope: String) =
        longPreferencesKey("cursor_shortcuts_${normalizeScope(scope)}")

    fun shortcutsPushedAtKey(scope: String) =
        longPreferencesKey("pushed_at_shortcuts_${normalizeScope(scope)}")

    fun shortcutsMigratedV2Key(scope: String) =
        booleanPreferencesKey("shortcuts_migrated_v2_${normalizeScope(scope)}")

    fun tabsCursorKey(scope: String) =
        longPreferencesKey("cursor_tabs_${normalizeScope(scope)}")

    fun credentialsCursorKey(scope: String) =
        longPreferencesKey("cursor_credentials_${normalizeScope(scope)}")

    fun credentialsPushedAtKey(scope: String) =
        longPreferencesKey("pushed_at_credentials_${normalizeScope(scope)}")

    fun autofillCursorKey(scope: String) =
        longPreferencesKey("cursor_autofill_${normalizeScope(scope)}")

    fun autofillPushedAtKey(scope: String) =
        longPreferencesKey("pushed_at_autofill_${normalizeScope(scope)}")

    fun settingsBackupAtKey(scope: String) =
        longPreferencesKey("backup_settings_at_${normalizeScope(scope)}")

    fun deletedBookmarkUrlsKey(scope: String) =
        stringPreferencesKey("deleted_bookmark_urls_${normalizeScope(scope)}")

    fun deletedCredentialKeysKey(scope: String) =
        stringPreferencesKey("deleted_credential_keys_${normalizeScope(scope)}")

    fun deletedShortcutUrlsKey(scope: String) =
        stringPreferencesKey("deleted_shortcut_urls_${normalizeScope(scope)}")

    fun deletedAutofillIdsKey(scope: String) =
        stringPreferencesKey("deleted_autofill_ids_${normalizeScope(scope)}")

    fun syncedTabIdsKey(scope: String) =
        stringPreferencesKey("synced_tab_ids_${normalizeScope(scope)}")

    fun passphraseChangedAtKey(scope: String) =
        longPreferencesKey("passphrase_changed_at_${normalizeScope(scope)}")

    fun quarantinedCredentialsKey(scope: String) =
        stringPreferencesKey("quarantined_credentials_${normalizeScope(scope)}")

    fun quarantinedAutofillKey(scope: String) =
        stringPreferencesKey("quarantined_autofill_${normalizeScope(scope)}")

    fun settingsLocalModifiedAtKey(scope: String) =
        longPreferencesKey("settings_local_modified_at_${normalizeScope(scope)}")

    fun settingsRemoteDecryptedAtKey(scope: String) =
        longPreferencesKey("settings_remote_decrypted_at_${normalizeScope(scope)}")
}
