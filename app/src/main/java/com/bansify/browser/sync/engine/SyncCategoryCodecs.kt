package com.bansify.browser.sync.engine

import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.data.CredentialEntity
import com.bansify.browser.data.SavedAddress
import com.bansify.browser.data.ShortcutEntity
import com.bansify.browser.sync.SyncEngine.DecodedShortcutBackup
import com.bansify.browser.sync.SyncEngine.ShortcutPayloadItem
import com.bansify.browser.sync.SyncedRemoteTab
import org.json.JSONArray
import org.json.JSONObject

/** Pure serialization, canonicalization, JSON equality, and delta-filter helpers for sync. */
internal object SyncCategoryCodecs {

    fun canonicalBookmarkUrl(raw: String): String =
        UrlUtils.normalizeBookmarkUrl(raw).ifBlank { raw.trim() }

    fun canonicalShortcutUrl(raw: String): String =
        raw.trim().lowercase().trimEnd('/')

    fun decodeShortcutBackup(raw: String): DecodedShortcutBackup {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return DecodedShortcutBackup(emptyList(), emptyMap(), isLegacyFormat = true)
        }
        return runCatching {
            if (trimmed.startsWith("[")) {
                DecodedShortcutBackup(
                    items = parseShortcutJsonArray(JSONArray(trimmed)),
                    tombstones = emptyMap(),
                    isLegacyFormat = true
                )
            } else {
                val root = JSONObject(trimmed)
                val items = root.optJSONArray("items")?.let(::parseShortcutJsonArray).orEmpty()
                val tombstones = LinkedHashMap<String, Long>()
                val tombArr = root.optJSONArray("tombstones")
                if (tombArr != null) {
                    for (i in 0 until tombArr.length()) {
                        val obj = tombArr.optJSONObject(i) ?: continue
                        val norm = canonicalShortcutUrl(obj.optString("url"))
                        val deletedAt = obj.optLong("deletedAt", 0L)
                        if (norm.isNotBlank() && deletedAt > 0L) {
                            val prev = tombstones[norm] ?: 0L
                            if (deletedAt > prev) tombstones[norm] = deletedAt
                        }
                    }
                }
                DecodedShortcutBackup(items = items, tombstones = tombstones, isLegacyFormat = false)
            }
        }.getOrDefault(DecodedShortcutBackup(emptyList(), emptyMap(), isLegacyFormat = true))
    }

    private fun parseShortcutJsonArray(arr: JSONArray): List<ShortcutPayloadItem> = buildList {
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val url = obj.optString("url").trim()
            if (url.isBlank()) continue
            val title = obj.optString("title").trim().ifBlank { url }
            val color = obj.optLong("colorHex", 0xFF4285F4L)
            add(ShortcutPayloadItem(title = title, url = url, colorHex = color))
        }
    }

    fun encodeShortcutBackupV2(
        items: List<ShortcutPayloadItem>,
        tombstones: Map<String, Long>
    ): String {
        val root = JSONObject()
        root.put("v", 2)
        val itemsArr = JSONArray()
        items.forEach { item ->
            itemsArr.put(
                JSONObject().apply {
                    put("title", item.title)
                    put("url", item.url)
                    put("colorHex", item.colorHex)
                }
            )
        }
        root.put("items", itemsArr)
        val tombArr = JSONArray()
        tombstones.entries.sortedBy { it.key }.forEach { (url, deletedAt) ->
            tombArr.put(
                JSONObject().apply {
                    put("url", url)
                    put("deletedAt", deletedAt)
                }
            )
        }
        root.put("tombstones", tombArr)
        return root.toString()
    }

    fun jsonObjectsEqual(a: JSONObject, b: JSONObject): Boolean {
        if (a.length() != b.length()) return false
        val keys = a.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            if (!b.has(key)) return false
            if (a.opt(key)?.toString() != b.opt(key)?.toString()) return false
        }
        return true
    }

    fun filterDeltaBookmarks(items: List<BookmarkEntity>, lastPushAt: Long): List<BookmarkEntity> =
        if (lastPushAt <= 0L) items else items.filter { maxOf(it.updatedAt, it.createdAt) > lastPushAt }

    fun filterDeltaShortcuts(items: List<ShortcutEntity>, lastPushAt: Long): List<ShortcutEntity> =
        if (lastPushAt <= 0L) items else items.filter { it.updatedAt > lastPushAt }

    fun filterDeltaCredentials(items: List<CredentialEntity>, lastPushAt: Long): List<CredentialEntity> =
        if (lastPushAt <= 0L) items else items.filter { it.createdAt > lastPushAt }

    fun filterDeltaAutofill(items: List<SavedAddress>, lastPushAt: Long): List<SavedAddress> =
        if (lastPushAt <= 0L) items else items.filter { it.updatedAt > lastPushAt }

    fun encodeSet(values: Set<String>): String = values.joinToString("\n")

    fun decodeSet(raw: String?): Set<String> =
        raw.orEmpty().split('\n').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    fun encodeCredentialKeys(keys: Set<Pair<String, String>>): String =
        keys.joinToString("\n") { (o, u) -> "$o\t$u" }

    fun decodeCredentialKeys(raw: String?): Set<Pair<String, String>> =
        raw.orEmpty().split('\n').mapNotNull { line ->
            val idx = line.indexOf('\t')
            if (idx <= 0) null else line.substring(0, idx) to line.substring(idx + 1)
        }.toSet()

    fun encodeRemoteTabs(tabs: List<SyncedRemoteTab>): String {
        val arr = JSONArray()
        tabs.forEach { tab ->
            arr.put(
                JSONObject().apply {
                    put("id", tab.id)
                    put("deviceId", tab.deviceId)
                    put("deviceName", tab.deviceName)
                    put("url", tab.url)
                    put("title", tab.title)
                    put("updatedAt", tab.updatedAt)
                }
            )
        }
        return arr.toString()
    }

    fun decodeRemoteTabs(raw: String?): List<SyncedRemoteTab> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val url = o.optString("url").trim()
                    if (url.isBlank()) continue
                    add(
                        SyncedRemoteTab(
                            id = o.optString("id"),
                            deviceId = o.optString("deviceId"),
                            deviceName = o.optString("deviceName").ifBlank { "Other device" },
                            url = url,
                            title = o.optString("title").ifBlank { url },
                            updatedAt = o.optLong("updatedAt", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
