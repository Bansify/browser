package com.bansify.browser.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import com.bansify.browser.sync.CategorySyncState
import com.bansify.browser.sync.SyncCategory
import kotlinx.coroutines.flow.Flow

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
    val syncEverything: Boolean = false,
    val syncShortcuts: Boolean = true,
    val syncBookmarks: Boolean = true,
    val syncSettings: Boolean = true,
    /** E2E-encrypted autofill names, addresses, phones, and emails. Default off until enabled. */
    val syncAutofill: Boolean = false,
    /** Saved passwords encrypted on the device before leaving the phone. */
    val syncPasswords: Boolean = true,
    /** Open tabs synced across devices. Default off until explicitly enabled by the user. */
    val syncOpenTabs: Boolean = false,
    val autocompleteSearches: Boolean = true,
    val improveSearchSuggestions: Boolean = true,
    val usageReportsEnabled: Boolean = false,
    val lastSyncedAt: Long = 0L,
    val lastSyncedShortcutsAt: Long = 0L,
    val lastSyncedBookmarksAt: Long = 0L,
    val lastSyncedSettingsAt: Long = 0L,
    val lastSyncedAutofillAt: Long = 0L,
    val lastSyncedPasswordsAt: Long = 0L,
    val lastSyncedTabsAt: Long = 0L,
    val categoryStatuses: Map<SyncCategory, CategorySyncState> = emptyMap(),
    val isSyncing: Boolean = false
) {
    val allCategoriesOn: Boolean
        get() = syncShortcuts && syncBookmarks && syncSettings && syncAutofill && syncPasswords && syncOpenTabs

    /** Master switch shows ON only when all six individual categories are ON. */
    val effectiveSyncEverything: Boolean get() = allCategoriesOn

    val effectiveShortcutsSync: Boolean get() = isSignedIn && syncShortcuts
    val effectiveBookmarksSync: Boolean get() = isSignedIn && syncBookmarks
    val effectiveSettingsSync: Boolean get() = isSignedIn && syncSettings
    val effectiveAutofillSync: Boolean get() = isSignedIn && syncAutofill
    val effectivePasswordsSync: Boolean get() = isSignedIn && syncPasswords
    val effectiveTabsSync: Boolean get() = isSignedIn && syncOpenTabs

    /** Turns all six categories ON when [enabled] is true, or all six OFF when false. */
    fun withMasterSync(enabled: Boolean): BansifyAccountState = copy(
        syncEverything = enabled,
        syncShortcuts = enabled,
        syncBookmarks = enabled,
        syncSettings = enabled,
        syncAutofill = enabled,
        syncPasswords = enabled,
        syncOpenTabs = enabled
    )

    /** Applies an individual category change and keeps [syncEverything] equal to all-six-on. */
    fun withCategorySync(
        shortcuts: Boolean = syncShortcuts,
        bookmarks: Boolean = syncBookmarks,
        settings: Boolean = syncSettings,
        autofill: Boolean = syncAutofill,
        passwords: Boolean = syncPasswords,
        openTabs: Boolean = syncOpenTabs
    ): BansifyAccountState = copy(
        syncShortcuts = shortcuts,
        syncBookmarks = bookmarks,
        syncSettings = settings,
        syncAutofill = autofill,
        syncPasswords = passwords,
        syncOpenTabs = openTabs,
        syncEverything = shortcuts && bookmarks && settings && autofill && passwords && openTabs
    )

    val activeSyncCategoriesCount: Int
        get() = listOf(
            effectiveShortcutsSync,
            effectiveBookmarksSync,
            effectiveSettingsSync,
            effectiveAutofillSync,
            effectivePasswordsSync,
            effectiveTabsSync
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
