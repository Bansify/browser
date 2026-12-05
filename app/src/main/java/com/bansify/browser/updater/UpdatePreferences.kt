package com.bansify.browser.updater

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.updateDataStore: DataStore<Preferences> by preferencesDataStore(name = "update_prefs")

/** User-facing update behaviour, kept separate from the browser settings. */
class UpdatePreferences(private val context: Context) {

    private object Keys {
        val AUTO_CHECK = booleanPreferencesKey("auto_check")
        val SHOW_POPUP = booleanPreferencesKey("show_popup")
        val PENDING_APK = stringPreferencesKey("pending_apk")
        val PENDING_VERSION = stringPreferencesKey("pending_version")
    }

    val autoCheck: Flow<Boolean> = context.updateDataStore.data
        .catch { emit(emptyPreferences()) }
        .map { it[Keys.AUTO_CHECK] ?: true }
    val showPopup: Flow<Boolean> = context.updateDataStore.data
        .catch { emit(emptyPreferences()) }
        .map { it[Keys.SHOW_POPUP] ?: true }

    suspend fun setAutoCheck(enabled: Boolean) {
        runCatching { context.updateDataStore.edit { it[Keys.AUTO_CHECK] = enabled } }
    }

    suspend fun setShowPopup(enabled: Boolean) {
        runCatching { context.updateDataStore.edit { it[Keys.SHOW_POPUP] = enabled } }
    }

    suspend fun pendingApk(): Pair<String, String>? = runCatching {
        val prefs = context.updateDataStore.data.catch { emit(emptyPreferences()) }.first()
        val path = prefs[Keys.PENDING_APK] ?: return null
        path to (prefs[Keys.PENDING_VERSION] ?: "")
    }.getOrNull()

    suspend fun rememberPendingApk(path: String, version: String) {
        context.updateDataStore.edit {
            it[Keys.PENDING_APK] = path
            it[Keys.PENDING_VERSION] = version
        }
    }

    suspend fun clearPendingApk() {
        context.updateDataStore.edit {
            it.remove(Keys.PENDING_APK)
            it.remove(Keys.PENDING_VERSION)
        }
    }
}
