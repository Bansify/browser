package com.bansify.browser.sync

import java.security.MessageDigest
import org.json.JSONArray
import org.json.JSONObject

/** Synced categories shown in Bansify Account settings. History is never a category. */
enum class SyncCategory(val key: String) {
    SHORTCUTS("shortcuts"),
    BOOKMARKS("bookmarks"),
    SETTINGS("settings"),
    AUTOFILL("autofill"),
    PASSWORDS("passwords"),
    OPEN_TABS("open_tabs");

    companion object {
        fun fromKey(raw: String): SyncCategory? = entries.firstOrNull { it.key == raw }
    }
}

/** Explicit user-visible sync status for each category (replaces misleading permanent "Pending"). */
enum class SyncCategoryStatus {
    IDLE,
    SYNCING,
    SYNCED,
    NEEDS_PIN_UNLOCK,
    DECRYPT_ERROR,
    AUTH_EXPIRED,
    OFFLINE,
    SERVER_ERROR,
    RATE_LIMITED;

    val isError: Boolean
        get() = this == DECRYPT_ERROR ||
            this == AUTH_EXPIRED ||
            this == OFFLINE ||
            this == SERVER_ERROR ||
            this == RATE_LIMITED

    val isActionRequired: Boolean
        get() = isError || this == NEEDS_PIN_UNLOCK
}

data class CategorySyncState(
    val status: SyncCategoryStatus = SyncCategoryStatus.IDLE,
    val reason: String = "",
    val lastSyncedAt: Long = 0L,
    val warningCount: Int = 0,
    val canReuploadSettings: Boolean = false
)

/**
 * Quarantine marker for a single remote encrypted record that failed decryption.
 * Retried automatically when the Sync PIN/passphrase changes or the remote row's
 * [updatedAt] or [cipherHash] changes.
 */
data class SyncQuarantineEntry(
    val id: String,
    val updatedAt: Long,
    val cipherHash: String,
    val reason: String = "decrypt_failed"
)

internal object SyncStatusCodec {

    /** Short deterministic hash of ciphertext for quarantine change detection (never logs secrets). */
    fun cipherShortHash(cipher: String): String {
        if (cipher.isEmpty()) return ""
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(cipher.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(16)
        for (i in 0 until 8) sb.append(String.format("%02x", digest[i]))
        return sb.toString()
    }

    fun encodeCategoryStates(states: Map<SyncCategory, CategorySyncState>): String {
        val root = JSONObject()
        states.forEach { (category, state) ->
            root.put(
                category.key,
                JSONObject().apply {
                    put("status", state.status.name)
                    put("reason", state.reason.take(160))
                    put("lastSyncedAt", state.lastSyncedAt)
                    put("warningCount", state.warningCount.coerceAtLeast(0))
                    put("canReuploadSettings", state.canReuploadSettings)
                }
            )
        }
        return root.toString()
    }

    fun decodeCategoryStates(raw: String?): Map<SyncCategory, CategorySyncState> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val root = JSONObject(raw)
            buildMap {
                SyncCategory.entries.forEach { category ->
                    val obj = root.optJSONObject(category.key) ?: return@forEach
                    val status = runCatching {
                        SyncCategoryStatus.valueOf(obj.optString("status", SyncCategoryStatus.IDLE.name))
                    }.getOrDefault(SyncCategoryStatus.IDLE)
                    put(
                        category,
                        CategorySyncState(
                            status = status,
                            reason = obj.optString("reason", ""),
                            lastSyncedAt = obj.optLong("lastSyncedAt", 0L),
                            warningCount = obj.optInt("warningCount", 0).coerceAtLeast(0),
                            canReuploadSettings = obj.optBoolean("canReuploadSettings", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyMap())
    }

    fun encodeQuarantine(entries: Map<String, SyncQuarantineEntry>): String {
        val arr = JSONArray()
        entries.values.sortedBy { it.id }.forEach { entry ->
            arr.put(
                JSONObject().apply {
                    put("id", entry.id)
                    put("updatedAt", entry.updatedAt)
                    put("cipherHash", entry.cipherHash)
                    put("reason", entry.reason)
                }
            )
        }
        return arr.toString()
    }

    fun decodeQuarantine(raw: String?): Map<String, SyncQuarantineEntry> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val arr = JSONArray(raw)
            buildMap {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    if (id.isEmpty()) continue
                    put(
                        id,
                        SyncQuarantineEntry(
                            id = id,
                            updatedAt = obj.optLong("updatedAt", 0L),
                            cipherHash = obj.optString("cipherHash", ""),
                            reason = obj.optString("reason", "decrypt_failed")
                        )
                    )
                }
            }
        }.getOrDefault(emptyMap())
    }
}
