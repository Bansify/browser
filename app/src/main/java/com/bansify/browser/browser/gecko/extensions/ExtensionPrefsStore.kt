package com.bansify.browser.browser.gecko.extensions

import android.content.Context

/**
 * Persistence wrapper for `bansify_gecko_ext_prefs` (already excluded from cloud backup and
 * device transfer in `backup_rules.xml` / `data_extraction_rules.xml`).
 */
internal class ExtensionPrefsStore(
    private val ublockOriginId: String
) {
    fun readCachedCount(context: Context, fallbackCount: Int): Int {
        return runCatching {
            val prefs = prefs(context)
            if (prefs.contains(KEY_INSTALLED_EXT_COUNT)) {
                prefs.getInt(KEY_INSTALLED_EXT_COUNT, fallbackCount)
            } else {
                fallbackCount
            }
        }.getOrDefault(fallbackCount).coerceAtLeast(0)
    }

    fun writeCachedCount(context: Context, count: Int) {
        val safe = count.coerceAtLeast(0)
        runCatching {
            prefs(context).edit().putInt(KEY_INSTALLED_EXT_COUNT, safe).apply()
        }
    }

    fun isDefaultRemovedByUser(context: Context, specId: String): Boolean {
        val p = prefs(context)
        val perSpec = p.getBoolean("$KEY_USER_REMOVED_DEFAULT_PREFIX$specId", false)
        return if (specId == ublockOriginId) {
            perSpec || p.getBoolean(KEY_USER_REMOVED_DEFAULT_UBLOCK, false)
        } else {
            perSpec
        }
    }

    fun markDefaultRemovedByUser(context: Context, specId: String, removed: Boolean) {
        runCatching {
            val edit = prefs(context).edit()
                .putBoolean("$KEY_USER_REMOVED_DEFAULT_PREFIX$specId", removed)
            if (specId == ublockOriginId) {
                edit.putBoolean(KEY_USER_REMOVED_DEFAULT_UBLOCK, removed)
            }
            edit.apply()
        }
    }

    fun isDefaultSeeded(context: Context, specId: String): Boolean {
        val p = prefs(context)
        val perSpec = p.getBoolean("$KEY_DEFAULT_EXT_SEEDED_PREFIX$specId", false)
        return if (specId == ublockOriginId) {
            perSpec || p.getBoolean(KEY_DEFAULT_UBLOCK_SEEDED, false)
        } else {
            perSpec
        }
    }

    fun markDefaultSeeded(context: Context, specId: String) {
        runCatching {
            val edit = prefs(context).edit()
                .putBoolean("$KEY_DEFAULT_EXT_SEEDED_PREFIX$specId", true)
            if (specId == ublockOriginId) {
                edit.putBoolean(KEY_DEFAULT_UBLOCK_SEEDED, true)
            }
            edit.apply()
        }
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREFS_NAME = "bansify_gecko_ext_prefs"
        private const val KEY_INSTALLED_EXT_COUNT = "installed_ext_count"
        private const val KEY_DEFAULT_UBLOCK_SEEDED = "default_ublock_seeded_v1"
        private const val KEY_USER_REMOVED_DEFAULT_UBLOCK = "user_removed_default_ublock"
        private const val KEY_DEFAULT_EXT_SEEDED_PREFIX = "default_ext_seeded_"
        private const val KEY_USER_REMOVED_DEFAULT_PREFIX = "user_removed_default_"
    }
}
