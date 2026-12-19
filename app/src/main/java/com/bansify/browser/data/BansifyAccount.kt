package com.bansify.browser.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

internal val Context.bansifyAccountDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "bansify_account_store"
)

data class BansifyAccountState(
    val isSignedIn: Boolean = false,
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val avatarColorHex: Long = 0xFF1A73E8L,
    /** Account picture URL; the letter avatar is the fallback while it is empty or loading. */
    val avatarUrl: String = "",
    val avatarUpdatedAt: String = "",
    val syncEverything: Boolean = true,
    val syncBookmarks: Boolean = true,
    val syncOpenTabs: Boolean = true,
    val syncShortcuts: Boolean = true,
    val syncSettings: Boolean = true,
    /** Autofill entries and saved passwords. Encrypted on the device before they are sent. */
    val syncPasswords: Boolean = true,
    val autocompleteSearches: Boolean = true,
    val improveSearchSuggestions: Boolean = true,
    val usageReportsEnabled: Boolean = false,
    val lastSyncedAt: Long = 0L,
    val lastSyncedBookmarksAt: Long = 0L,
    val lastSyncedTabsAt: Long = 0L,
    val lastSyncedShortcutsAt: Long = 0L,
    val lastSyncedSettingsAt: Long = 0L,
    val lastSyncedPasswordsAt: Long = 0L,
    val isSyncing: Boolean = false
) {
    val effectiveBookmarksSync: Boolean get() = isSignedIn && (syncEverything || syncBookmarks)
    val effectiveTabsSync: Boolean get() = isSignedIn && (syncEverything || syncOpenTabs)
    val effectiveShortcutsSync: Boolean get() = isSignedIn && (syncEverything || syncShortcuts)
    val effectiveSettingsSync: Boolean get() = isSignedIn && (syncEverything || syncSettings)
    val effectivePasswordsSync: Boolean get() = isSignedIn && (syncEverything || syncPasswords)

    val activeSyncCategoriesCount: Int
        get() = listOf(
            effectiveBookmarksSync,
            effectiveTabsSync,
            effectiveShortcutsSync,
            effectiveSettingsSync,
            effectivePasswordsSync
        ).count { it }

    val initialLetter: String
        get() = displayName.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString()
            ?: email.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString()
            ?: "B"
}

/**
 * Clean contract for Bansify Account authentication & cloud sync,
 * implemented by [RealBansifyAccountProvider].
 */
interface BansifyAccountProvider {
    val accountState: Flow<BansifyAccountState>
    suspend fun signIn(displayName: String, email: String, avatarColorHex: Long = 0xFF1A73E8L)
    suspend fun updateProfile(displayName: String, email: String, avatarColorHex: Long)
    suspend fun signOut()
    suspend fun updateSyncPreferences(transform: (BansifyAccountState) -> BansifyAccountState)
    suspend fun performSync(): Long
}
