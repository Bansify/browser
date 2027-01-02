package com.bansify.browser.sync

import org.json.JSONArray
import org.json.JSONObject

internal fun buildSyncPushBodyJson(
    deviceId: String,
    deviceName: String,
    chunk: SyncApi.PushChunk
): JSONObject = JSONObject().apply {
    put(
        "device",
        JSONObject().apply {
            put("id", deviceId)
            put("name", deviceName)
            put("platform", "android")
        }
    )
    put("bookmarks", JSONArray().apply {
        chunk.bookmarks.forEach { bookmark ->
            put(
                JSONObject().apply {
                    put("id", bookmark.id)
                    put("url", bookmark.url)
                    put("title", bookmark.title)
                    put("folder", bookmark.folder)
                    put("sortOrder", 0)
                    put("deleted", bookmark.deleted)
                    if (bookmark.updatedAt > 0L) {
                        put("updatedAt", bookmark.updatedAt)
                    }
                }
            )
        }
    })
    put("tabs", JSONArray().apply {
        chunk.tabs.forEach { tab ->
            put(
                JSONObject().apply {
                    put("id", tab.id)
                    put("url", tab.url)
                    put("title", tab.title)
                    put("position", tab.position)
                    put("deleted", tab.deleted)
                    if (tab.updatedAt > 0L) {
                        put("updatedAt", tab.updatedAt)
                    }
                }
            )
        }
    })
    put("credentials", JSONArray().apply {
        chunk.credentials.forEach { credential ->
            put(
                JSONObject().apply {
                    put("id", credential.id)
                    put("origin", credential.origin)
                    put("username", credential.username)
                    // Portable E2E ciphertext: the server never sees a password.
                    put("passwordCipher", credential.passwordCipher)
                    put("iv", credential.iv)
                    put("deleted", credential.deleted)
                    if (credential.updatedAt > 0L) {
                        put("updatedAt", credential.updatedAt)
                    }
                }
            )
        }
    })
    put("shortcuts", JSONArray().apply {
        chunk.shortcuts.forEach { shortcut ->
            put(
                JSONObject().apply {
                    put("id", shortcut.id)
                    put("url", shortcut.url)
                    put("title", shortcut.title)
                    put("accentColor", shortcut.accentColor)
                    put("position", shortcut.position)
                    put("deleted", shortcut.deleted)
                    if (shortcut.updatedAt > 0L) {
                        put("updatedAt", shortcut.updatedAt)
                    }
                }
            )
        }
    })
    put("autofill", JSONArray().apply {
        chunk.autofill.forEach { entry ->
            put(
                JSONObject().apply {
                    put("id", entry.id)
                    // Generic non-PII label only; real name/address live inside valueCipher.
                    put("label", entry.label)
                    put("valueCipher", entry.valueCipher)
                    put("iv", entry.iv)
                    put("kind", entry.kind)
                    put("deleted", entry.deleted)
                    if (entry.updatedAt > 0L) {
                        put("updatedAt", entry.updatedAt)
                    }
                }
            )
        }
    })
}

internal fun parseSyncPulledJson(json: JSONObject): SyncApi.Pulled {
    val bookmarks = mutableListOf<SyncApi.RemoteBookmark>()
    json.optJSONArray("bookmarks")?.let { array ->
        for (i in 0 until array.length()) {
            val row = array.optJSONObject(i) ?: continue
            bookmarks.add(
                SyncApi.RemoteBookmark(
                    id = row.optString("id"),
                    url = row.optString("url"),
                    title = row.optString("title"),
                    folder = row.optString("folder"),
                    deleted = row.optBoolean("deleted") || row.optInt("deleted", 0) == 1,
                    updatedAt = row.optLong("updated_at", row.optLong("updatedAt", 0L))
                )
            )
        }
    }
    val tabs = mutableListOf<SyncApi.RemoteTab>()
    json.optJSONArray("tabs")?.let { array ->
        for (i in 0 until array.length()) {
            val row = array.optJSONObject(i) ?: continue
            tabs.add(
                SyncApi.RemoteTab(
                    id = row.optString("id"),
                    deviceId = row.optString("device_id").ifBlank { row.optString("deviceId") },
                    url = row.optString("url"),
                    title = row.optString("title"),
                    position = row.optInt("position", 0),
                    updatedAt = row.optLong("updated_at", row.optLong("updatedAt", 0L)),
                    deleted = row.optBoolean("deleted") || row.optInt("deleted", 0) == 1
                )
            )
        }
    }
    val credentials = mutableListOf<SyncApi.RemoteCredential>()
    json.optJSONArray("credentials")?.let { array ->
        for (i in 0 until array.length()) {
            val row = array.optJSONObject(i) ?: continue
            credentials.add(
                SyncApi.RemoteCredential(
                    id = row.optString("id"),
                    origin = row.optString("origin"),
                    username = row.optString("username"),
                    passwordCipher = row.optString("password_cipher").ifBlank {
                        row.optString("passwordCipher")
                    },
                    iv = row.optString("iv"),
                    deleted = row.optBoolean("deleted") || row.optInt("deleted", 0) == 1,
                    updatedAt = row.optLong("updated_at", row.optLong("updatedAt", 0L))
                )
            )
        }
    }
    val shortcuts = mutableListOf<SyncApi.RemoteShortcut>()
    json.optJSONArray("shortcuts")?.let { array ->
        for (i in 0 until array.length()) {
            val row = array.optJSONObject(i) ?: continue
            shortcuts.add(
                SyncApi.RemoteShortcut(
                    id = row.optString("id"),
                    url = row.optString("url"),
                    title = row.optString("title"),
                    accentColor = row.optLong("accent_color", row.optLong("accentColor", 0L)),
                    position = row.optInt("position", 0),
                    updatedAt = row.optLong("updated_at", row.optLong("updatedAt", 0L)),
                    deleted = row.optBoolean("deleted") || row.optInt("deleted", 0) == 1
                )
            )
        }
    }
    val autofill = mutableListOf<SyncApi.RemoteAutofill>()
    json.optJSONArray("autofill")?.let { array ->
        for (i in 0 until array.length()) {
            val row = array.optJSONObject(i) ?: continue
            autofill.add(
                SyncApi.RemoteAutofill(
                    id = row.optString("id"),
                    label = row.optString("label"),
                    valueCipher = row.optString("value_cipher").ifBlank {
                        row.optString("valueCipher")
                    },
                    iv = row.optString("iv"),
                    kind = row.optString("kind", "address"),
                    updatedAt = row.optLong("updated_at", row.optLong("updatedAt", 0L)),
                    deleted = row.optBoolean("deleted") || row.optInt("deleted", 0) == 1
                )
            )
        }
    }
    val devices = mutableListOf<SyncApi.RemoteDevice>()
    json.optJSONArray("devices")?.let { array ->
        for (i in 0 until array.length()) {
            val row = array.optJSONObject(i) ?: continue
            devices.add(
                SyncApi.RemoteDevice(
                    id = row.optString("id"),
                    name = row.optString("name"),
                    platform = row.optString("platform"),
                    lastSeen = row.optLong("last_seen", 0L)
                )
            )
        }
    }
    val cursor = when {
        json.has("cursor") -> json.optLong("cursor", 0L)
        else -> System.currentTimeMillis()
    }
    val hasMore = json.optBoolean("hasMore", false)
    val nextCursors = json.optJSONObject("nextCursors")?.let { nc ->
        SyncApi.PerCategoryCursors(
            bookmarks = nc.optLong("bookmarks", cursor),
            tabs = nc.optLong("tabs", cursor),
            credentials = nc.optLong("credentials", cursor),
            shortcuts = nc.optLong("shortcuts", cursor),
            autofill = nc.optLong("autofill", cursor)
        )
    }
    return SyncApi.Pulled(
        bookmarks = bookmarks,
        tabs = tabs,
        credentials = credentials,
        shortcuts = shortcuts,
        autofill = autofill,
        devices = devices,
        cursor = cursor,
        hasMore = hasMore,
        nextCursors = nextCursors
    )
}
