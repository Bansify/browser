package com.bansify.browser.browser.gecko

import android.content.Context
import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

private const val USERSCRIPT_STORE_TAG = "UserscriptManager"
private const val USERSCRIPT_STORE_DIR_NAME = "userscripts"
private const val USERSCRIPT_INDEX_FILE_NAME = "index.json"

/**
 * Parses a standard `==UserScript== ... ==/UserScript==` metadata block.
 * Falls back to matching all HTTP(S) URLs and `document_end` when omitted.
 */
internal fun parseUserscriptMetadataInternal(
    code: String,
    fallbackName: String = "Custom Userscript"
): UserscriptManager.ParsedUserscriptMetadata {
    var name = fallbackName.ifBlank { "Custom Userscript" }
    var namespace = ""
    var version = "1.0"
    var description = ""
    var author = ""
    val matches = mutableListOf<String>()
    val includes = mutableListOf<String>()
    val excludes = mutableListOf<String>()
    var runAt = UserscriptManager.UserscriptRunAt.DOCUMENT_END

    val headerRegex = Regex(
        pattern = """//\s*==UserScript==([\s\S]*?)//\s*==/UserScript=="""
    )
    val headerMatch = headerRegex.find(code)
    if (headerMatch != null) {
        val lines = headerMatch.groupValues[1].lines()
        val directiveRegex = Regex("""^\s*//\s*@([A-Za-z0-9_-]+)\s+(.+?)\s*$""")
        for (line in lines) {
            val m = directiveRegex.find(line) ?: continue
            val key = m.groupValues[1].lowercase(Locale.US)
            val value = m.groupValues[2].trim()
            if (value.isBlank()) continue
            when (key) {
                "name" -> name = value
                "namespace" -> namespace = value
                "version" -> version = value
                "description" -> description = value
                "author" -> author = value
                "match" -> matches.add(value)
                "include" -> includes.add(value)
                "exclude", "exclude-match" -> excludes.add(value)
                "run-at" -> runAt = UserscriptManager.UserscriptRunAt.fromDirective(value)
            }
        }
    }

    val normalizedMatches = if (matches.isEmpty() && includes.isEmpty()) {
        listOf("*://*/*")
    } else {
        matches.distinct()
    }

    return UserscriptManager.ParsedUserscriptMetadata(
        name = name,
        namespace = namespace,
        version = version,
        description = description,
        author = author,
        matches = normalizedMatches,
        includes = includes.distinct(),
        excludes = excludes.distinct(),
        runAt = runAt
    )
}

internal fun looksUserscriptBinaryPayload(bytes: ByteArray): Boolean {
    if (bytes.size >= 2 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()) return true // ZIP / XPI
    if (bytes.size >= 4 &&
        bytes[0] == 0x43.toByte() &&
        bytes[1] == 0x72.toByte() &&
        bytes[2] == 0x32.toByte() &&
        bytes[3] == 0x34.toByte()
    ) {
        return true // CRX
    }
    val sampleLen = bytes.size.coerceAtMost(2048)
    for (i in 0 until sampleLen) {
        if (bytes[i] == 0.toByte()) return true
    }
    return false
}

internal fun readBoundedUserscriptBytes(input: InputStream, maxBytes: Long): ByteArray? {
    val out = ByteArrayOutputStream()
    val buf = ByteArray(8 * 1024)
    var total = 0L
    while (true) {
        val read = input.read(buf)
        if (read <= 0) break
        total += read
        if (total > maxBytes) return null
        out.write(buf, 0, read)
    }
    return out.toByteArray()
}

internal fun userscriptStoreDir(context: Context): File =
    File(context.filesDir, USERSCRIPT_STORE_DIR_NAME).apply { mkdirs() }

internal fun userscriptFileForId(context: Context, scriptId: String): File {
    val safeId = scriptId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
    return File(userscriptStoreDir(context), "$safeId.user.js")
}

internal fun readUserscriptIndexFromDisk(context: Context): List<UserscriptManager.InstalledUserscript> {
    val indexFile = File(userscriptStoreDir(context), USERSCRIPT_INDEX_FILE_NAME)
    if (!indexFile.exists() || !indexFile.isFile) return emptyList()
    return runCatching {
        val raw = indexFile.readText(Charsets.UTF_8)
        if (raw.isBlank()) return emptyList()
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val name = obj.optString("name").trim()
                if (id.isBlank() || name.isBlank()) continue
                if (!userscriptFileForId(context, id).exists()) continue
                add(
                    UserscriptManager.InstalledUserscript(
                        id = id,
                        name = name,
                        namespace = obj.optString("namespace"),
                        version = obj.optString("version", "1.0"),
                        description = obj.optString("description"),
                        author = obj.optString("author"),
                        matches = userscriptJsonArrayToList(obj.optJSONArray("matches")).ifEmpty { listOf("*://*/*") },
                        includes = userscriptJsonArrayToList(obj.optJSONArray("includes")),
                        excludes = userscriptJsonArrayToList(obj.optJSONArray("excludes")),
                        runAt = UserscriptManager.UserscriptRunAt.fromDirective(obj.optString("runAt")),
                        enabled = obj.optBoolean("enabled", true),
                        allowInPrivateBrowsing = obj.optBoolean("allowInPrivateBrowsing", false),
                        sourceUrl = obj.optString("sourceUrl").takeIf { it.isNotBlank() },
                        fileName = obj.optString("fileName"),
                        updatedAtMs = obj.optLong("updatedAtMs", System.currentTimeMillis())
                    )
                )
            }
        }
    }.getOrDefault(emptyList())
}

internal fun writeUserscriptIndexToDisk(
    context: Context,
    list: List<UserscriptManager.InstalledUserscript>
) {
    runCatching {
        val arr = JSONArray()
        list.forEach { script ->
            arr.put(
                JSONObject().apply {
                    put("id", script.id)
                    put("name", script.name)
                    put("namespace", script.namespace)
                    put("version", script.version)
                    put("description", script.description)
                    put("author", script.author)
                    put("matches", JSONArray(script.matches))
                    put("includes", JSONArray(script.includes))
                    put("excludes", JSONArray(script.excludes))
                    put("runAt", script.runAt.geckoValue)
                    put("enabled", script.enabled)
                    put("allowInPrivateBrowsing", script.allowInPrivateBrowsing)
                    put("sourceUrl", script.sourceUrl.orEmpty())
                    put("fileName", script.fileName)
                    put("updatedAtMs", script.updatedAtMs)
                }
            )
        }
        val dir = userscriptStoreDir(context)
        val tmp = File(dir, "$USERSCRIPT_INDEX_FILE_NAME.tmp")
        val dest = File(dir, USERSCRIPT_INDEX_FILE_NAME)
        tmp.writeText(arr.toString(), Charsets.UTF_8)
        if (!tmp.renameTo(dest)) {
            dest.writeText(arr.toString(), Charsets.UTF_8)
            tmp.delete()
        }
    }.onFailure { t ->
        Log.w(USERSCRIPT_STORE_TAG, "Failed writing userscript index", t)
    }
}

private fun userscriptJsonArrayToList(arr: JSONArray?): List<String> {
    if (arr == null) return emptyList()
    return buildList {
        for (i in 0 until arr.length()) {
            arr.optString(i)?.trim()?.takeIf { it.isNotBlank() }?.let { add(it) }
        }
    }
}
