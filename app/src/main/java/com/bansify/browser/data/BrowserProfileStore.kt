package com.bansify.browser.data

import android.content.Context
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class BrowserProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val badgeLabel: String = "",
    val avatarColorHex: Long = 0xFF4B46C8L,
    val isDefault: Boolean = false
) {
    val initial: String
        get() = name.trim().take(1).uppercase().ifBlank { "P" }
}

class BrowserProfileStore(context: Context) {

    private val prefs = context.getSharedPreferences("bansify_profiles_store", Context.MODE_PRIVATE)

    private val _profiles = MutableStateFlow(loadProfiles())
    val profiles: StateFlow<List<BrowserProfile>> = _profiles.asStateFlow()

    private val _activeProfile = MutableStateFlow(resolveActiveProfile(_profiles.value))
    val activeProfile: StateFlow<BrowserProfile> = _activeProfile.asStateFlow()

    /**
     * Emits the previous tab ids when the active profile changes, so the ViewModel can
     * destroy that profile's WebViews instead of leaking them in the pool.
     */
    private val _switchedAwayTabIds = MutableStateFlow<List<String>>(emptyList())
    val switchedAwayTabIds: StateFlow<List<String>> = _switchedAwayTabIds.asStateFlow()

    fun consumeSwitchedAwayTabIds(): List<String> {
        val ids = _switchedAwayTabIds.value
        if (ids.isNotEmpty()) _switchedAwayTabIds.value = emptyList()
        return ids
    }

    private fun defaultSeededProfiles(): List<BrowserProfile> = listOf(
        BrowserProfile(
            id = DEFAULT_PROFILE_ID,
            name = "Profile 1",
            badgeLabel = "",
            avatarColorHex = 0xFF4B46C8L,
            isDefault = true
        )
    )

    private fun loadProfiles(): List<BrowserProfile> {
        val raw = prefs.getString(KEY_PROFILES_JSON, null)
        if (raw.isNullOrBlank()) {
            val defaults = defaultSeededProfiles()
            persistProfiles(defaults)
            prefs.edit().putBoolean(KEY_PROFILES_V2_MIGRATED, true).apply()
            return defaults
        }
        val parsed = runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        BrowserProfile(
                            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                            name = obj.optString("name", "Profile ${i + 1}"),
                            badgeLabel = obj.optString("badgeLabel", ""),
                            avatarColorHex = obj.optLong("avatarColorHex", 0xFF4B46C8L),
                            isDefault = obj.optBoolean("isDefault", i == 0)
                        )
                    )
                }
            }.ifEmpty { defaultSeededProfiles() }
        }.getOrElse { defaultSeededProfiles() }

        if (!prefs.getBoolean(KEY_PROFILES_V2_MIGRATED, false)) {
            val activeId = prefs.getString(KEY_ACTIVE_PROFILE_ID, DEFAULT_PROFILE_ID)
            val legacyFactoryBadges = setOf("Default", "Workspace", "Focus", "Personal", "Custom")
            val migrated = parsed
                .filterNot { profile ->
                    val isUnusedFactoryPreset = (profile.id == "profile_work" || profile.id == "profile_study") &&
                        profile.id != activeId &&
                        prefs.getString("profile_tabs_${profile.id}", null).isNullOrBlank() &&
                        prefs.getString("profile_cookies_cipher_${profile.id}", null).isNullOrBlank()
                    isUnusedFactoryPreset
                }
                .map { profile ->
                    val cleanName = if (
                        profile.id == DEFAULT_PROFILE_ID &&
                        profile.name.equals("Personal", ignoreCase = true) &&
                        profile.badgeLabel.equals("Default", ignoreCase = true)
                    ) {
                        "Profile 1"
                    } else {
                        profile.name
                    }
                    val cleanBadge = if (profile.badgeLabel in legacyFactoryBadges) "" else profile.badgeLabel
                    profile.copy(name = cleanName, badgeLabel = cleanBadge)
                }
                .ifEmpty { defaultSeededProfiles() }

            persistProfiles(migrated)
            prefs.edit().putBoolean(KEY_PROFILES_V2_MIGRATED, true).apply()
            return migrated
        }

        return parsed
    }

    private fun persistProfiles(list: List<BrowserProfile>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { profile ->
                arr.put(
                    JSONObject().apply {
                        put("id", profile.id)
                        put("name", profile.name)
                        put("badgeLabel", profile.badgeLabel)
                        put("avatarColorHex", profile.avatarColorHex)
                        put("isDefault", profile.isDefault)
                    }
                )
            }
            prefs.edit().putString(KEY_PROFILES_JSON, arr.toString()).apply()
        }
    }

    private fun resolveActiveProfile(list: List<BrowserProfile>): BrowserProfile {
        val savedId = prefs.getString(KEY_ACTIVE_PROFILE_ID, DEFAULT_PROFILE_ID)
        return list.firstOrNull { it.id == savedId } ?: list.first()
    }

    fun selectProfile(profileId: String): BrowserProfile {
        val target = _profiles.value.firstOrNull { it.id == profileId } ?: return _activeProfile.value
        prefs.edit().putString(KEY_ACTIVE_PROFILE_ID, target.id).apply()
        _activeProfile.value = target
        return target
    }

    fun addProfile(name: String, badgeLabel: String = "", avatarColorHex: Long): BrowserProfile {
        val cleanName = name.trim().ifBlank { "Profile ${_profiles.value.size + 1}" }.take(28)
        val cleanBadge = badgeLabel.trim().take(16)
        val created = BrowserProfile(
            name = cleanName,
            badgeLabel = cleanBadge,
            avatarColorHex = avatarColorHex,
            isDefault = false
        )
        val updated = _profiles.value + created
        _profiles.value = updated
        persistProfiles(updated)
        return created
    }

    fun renameProfile(profileId: String, name: String) {
        val cleanName = name.trim().take(28)
        if (cleanName.isBlank()) return
        val current = _profiles.value
        val existing = current.firstOrNull { it.id == profileId } ?: return
        if (existing.name == cleanName) return
        val updated = current.map { p ->
            if (p.id == profileId) p.copy(name = cleanName) else p
        }
        _profiles.value = updated
        persistProfiles(updated)
        if (_activeProfile.value.id == profileId) {
            _activeProfile.value = updated.first { it.id == profileId }
        }
    }

    fun syncAccountNameToProfile(profileId: String, accountDisplayName: String) {
        val cleanName = accountDisplayName.trim().take(28)
        if (cleanName.isBlank()) return
        renameProfile(profileId, cleanName)
    }

    fun updateProfile(profileId: String, name: String, badgeLabel: String = "", avatarColorHex: Long) {
        val cleanName = name.trim().ifBlank { "Profile" }.take(28)
        val cleanBadge = badgeLabel.trim().take(16)
        val updated = _profiles.value.map { p ->
            if (p.id == profileId) {
                p.copy(name = cleanName, badgeLabel = cleanBadge, avatarColorHex = avatarColorHex)
            } else {
                p
            }
        }
        _profiles.value = updated
        persistProfiles(updated)
        if (_activeProfile.value.id == profileId) {
            _activeProfile.value = updated.first { it.id == profileId }
        }
    }

    fun deleteProfile(profileId: String): BrowserProfile {
        val current = _profiles.value
        val target = current.firstOrNull { it.id == profileId } ?: return _activeProfile.value
        if (target.isDefault || current.size <= 1) return _activeProfile.value

        val updated = current.filterNot { it.id == profileId }
        _profiles.value = updated
        persistProfiles(updated)
        prefs.edit()
            .remove("profile_tabs_$profileId")
            .remove("profile_cookies_cipher_$profileId")
            .remove("profile_cookies_iv_$profileId")
            .apply()

        if (_activeProfile.value.id == profileId) {
            val fallback = updated.first()
            prefs.edit().putString(KEY_ACTIVE_PROFILE_ID, fallback.id).apply()
            _activeProfile.value = fallback
        }
        return _activeProfile.value
    }

    /**
     * Snapshots current WebView cookies (plus any cached security attributes from
     * [com.bansify.browser.browser.gecko.EngineCookieSyncBridge]) for [urls] into an Android
     * Keystore AES-GCM encrypted per-profile store so switching profiles isolates website sessions.
     */
    fun saveCookiesForProfile(profileId: String, urls: Collection<String>) {
        runCatching {
            val cm = android.webkit.CookieManager.getInstance()
            val allCandidateUrls = LinkedHashSet<String>(urls.size + 64).apply {
                addAll(urls)
                if (com.bansify.browser.BuildConfig.HAS_GECKOVIEW) {
                    addAll(com.bansify.browser.browser.gecko.EngineCookieSyncBridge.getTrackedUrlsSnapshot())
                }
            }
            val origins = allCandidateUrls.mapNotNull { raw ->
                val uri = runCatching { android.net.Uri.parse(raw) }.getOrNull() ?: return@mapNotNull null
                val host = uri.host?.lowercase()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val scheme = uri.scheme?.lowercase()?.takeIf { it == "http" || it == "https" } ?: "https"
                "$scheme://$host/"
            }.distinct()

            val entries = JSONArray()
            origins.forEach { origin ->
                val cookieHeader = cm.getCookie(origin)
                if (cookieHeader.isNullOrBlank()) return@forEach
                val host = runCatching { android.net.Uri.parse(origin).host?.lowercase() }.getOrNull().orEmpty()
                val isHttps = origin.startsWith("https://", ignoreCase = true)
                val cookiesArr = JSONArray()
                cookieHeader.split(';').forEach { pair ->
                    val trimmed = pair.trim()
                    val eqIdx = trimmed.indexOf('=')
                    if (eqIdx <= 0) return@forEach
                    val name = trimmed.substring(0, eqIdx).trim()
                    val value = trimmed.substring(eqIdx + 1).trim()
                    if (name.isEmpty()) return@forEach
                    val meta = if (com.bansify.browser.BuildConfig.HAS_GECKOVIEW) {
                        com.bansify.browser.browser.gecko.EngineCookieSyncBridge.getCookieMeta(host, name)
                    } else {
                        null
                    }
                    cookiesArr.put(
                        JSONObject().apply {
                            put("name", name)
                            put("value", value)
                            put("path", meta?.path ?: "/")
                            put("secure", meta?.secure ?: (isHttps || name.startsWith("__Secure-") || name.startsWith("__Host-")))
                            put("httpOnly", meta?.httpOnly ?: false)
                            put("sameSite", meta?.sameSite ?: inferDefaultSameSite(name, isHttps))
                            put("hostOnly", meta?.hostOnly ?: name.startsWith("__Host-"))
                            if (meta != null && !meta.hostOnly && meta.domain.startsWith(".") && !name.startsWith("__Host-")) {
                                put("domain", meta.domain)
                            }
                        }
                    )
                }
                if (cookiesArr.length() > 0) {
                    entries.put(
                        JSONObject().apply {
                            put("origin", origin)
                            put("cookies", cookiesArr)
                        }
                    )
                }
            }
            if (entries.length() > 0) {
                val root = JSONObject().apply {
                    put("__v", 2)
                    put("entries", entries)
                }
                val enc = PasswordCrypto.encrypt(root.toString())
                prefs.edit()
                    .putString("profile_cookies_cipher_$profileId", enc.cipherBase64)
                    .putString("profile_cookies_iv_$profileId", enc.ivBase64)
                    .apply()
            } else {
                prefs.edit()
                    .remove("profile_cookies_cipher_$profileId")
                    .remove("profile_cookies_iv_$profileId")
                    .apply()
            }
        }
    }

    private fun inferDefaultSameSite(cookieName: String, isHttps: Boolean): String {
        if (!isHttps) return "lax"
        if (cookieName.startsWith("__Secure-3P") ||
            cookieName.startsWith("__Secure-1P") ||
            cookieName.startsWith("__Host-1P") ||
            cookieName.startsWith("__Host-3P") ||
            cookieName.startsWith("__Secure-") ||
            cookieName in setOf(
                "SID", "HSID", "SSID", "APISID", "SAPISID", "SIDCC",
                "LSID", "OSID", "OTZ", "LSOLH", "ACCOUNT_CHOOSER",
                "NID", "AEC", "SOCS", "LOGIN_INFO"
            )
        ) {
            return "no_restriction"
        }
        return "lax"
    }

    /**
     * Deterministically swaps the cookie jar and site storage from [outgoingProfileId] to
     * [targetProfileId], awaiting GeckoView export, storage clearing, and WebView cookie removal
     * BEFORE returning so caller tabs never load against a half-cleared or wrong profile's cookies.
     */
    suspend fun swapCookieJarToProfile(
        outgoingProfileId: String?,
        targetProfileId: String,
        knownUrls: Collection<String>
    ) {
        if (!outgoingProfileId.isNullOrBlank()) {
            // Pull any GeckoView-only cookies into WebView before snapshotting outgoing profile.
            if (com.bansify.browser.BuildConfig.HAS_GECKOVIEW) {
                runCatching {
                    com.bansify.browser.browser.gecko.EngineCookieSyncBridge.exportGeckoCookiesAndAwait(1_200L)
                }
            }
            saveCookiesForProfile(outgoingProfileId, knownUrls)
        }
        if (com.bansify.browser.BuildConfig.HAS_GECKOVIEW) {
            com.bansify.browser.browser.gecko.EngineCookieSyncBridge.resetForProfileSwitch()
        }
        runCatching { android.webkit.WebStorage.getInstance().deleteAllData() }

        // Await GeckoView cookie + site storage wipe with a safety timeout.
        if (com.bansify.browser.BuildConfig.HAS_GECKOVIEW) {
            kotlinx.coroutines.withTimeoutOrNull(2_000L) {
                kotlinx.coroutines.suspendCancellableCoroutine<Unit> { cont ->
                    com.bansify.browser.browser.gecko.GeckoRuntimeProvider.clearBrowsingData(
                        clearCookies = true,
                        clearCache = false,
                        clearSiteData = true
                    ) {
                        if (cont.isActive) cont.resumeWith(Result.success(Unit))
                    }
                }
            }
        }

        // Await WebView removeAllCookies before restoring target profile cookies.
        kotlinx.coroutines.withTimeoutOrNull(2_000L) {
            kotlinx.coroutines.suspendCancellableCoroutine<Unit> { cont ->
                runCatching {
                    val cm = android.webkit.CookieManager.getInstance()
                    cm.removeAllCookies {
                        if (cont.isActive) cont.resumeWith(Result.success(Unit))
                    }
                    cm.flush()
                }.onFailure {
                    if (cont.isActive) cont.resumeWith(Result.success(Unit))
                }
            }
        }

        restoreCookiesForProfile(targetProfileId)
    }

    fun restoreCookiesForProfile(profileId: String) {
        runCatching {
            val cipher = prefs.getString("profile_cookies_cipher_$profileId", null)
            val iv = prefs.getString("profile_cookies_iv_$profileId", null)
            if (cipher == null || iv == null) return
            val raw = PasswordCrypto.decrypt(cipher, iv) ?: return
            val obj = JSONObject(raw)
            val cm = android.webkit.CookieManager.getInstance()
            val restoredUrls = mutableListOf<String>()

            if (obj.optInt("__v", 1) >= 2 && obj.has("entries")) {
                val entries = obj.optJSONArray("entries")
                if (entries != null) {
                    for (i in 0 until entries.length()) {
                        val entry = entries.optJSONObject(i) ?: continue
                        val origin = entry.optString("origin").trim()
                        val cookies = entry.optJSONArray("cookies") ?: continue
                        if (origin.isBlank()) continue
                        restoredUrls.add(origin)
                        val isHttps = origin.startsWith("https://", ignoreCase = true)
                        for (j in 0 until cookies.length()) {
                            val c = cookies.optJSONObject(j) ?: continue
                            val name = c.optString("name").trim()
                            val value = c.optString("value", "")
                            if (name.isEmpty()) continue
                            val path = c.optString("path", "/").ifBlank { "/" }
                            val sameSite = c.optString("sameSite", "lax").lowercase()
                            val isSameSiteNone = sameSite == "no_restriction"
                            val secure = c.optBoolean("secure", isHttps) || isSameSiteNone ||
                                name.startsWith("__Secure-") || name.startsWith("__Host-")
                            val httpOnly = c.optBoolean("httpOnly", false)
                            val hostOnly = c.optBoolean("hostOnly", name.startsWith("__Host-"))
                            val domain = c.optString("domain", "").trim()
                            val header = buildString {
                                append("$name=$value; Path=$path")
                                if (!hostOnly && domain.startsWith(".") && !name.startsWith("__Host-")) {
                                    append("; Domain=$domain")
                                }
                                when (sameSite) {
                                    "no_restriction" -> append("; SameSite=None")
                                    "lax" -> append("; SameSite=Lax")
                                    "strict" -> append("; SameSite=Strict")
                                }
                                if (secure) append("; Secure")
                                if (httpOnly) append("; HttpOnly")
                            }
                            cm.setCookie(origin, header)
                        }
                    }
                }
            } else {
                // Backwards-compatible legacy format: { "https://host/": "k=v; k2=v2" }
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val origin = keys.next()
                    val cookieHeader = obj.optString(origin)
                    if (cookieHeader.isBlank()) continue
                    restoredUrls.add(origin)
                    val isHttps = origin.startsWith("https://", ignoreCase = true)
                    cookieHeader.split(';').forEach { pair ->
                        val trimmed = pair.trim()
                        val eqIdx = trimmed.indexOf('=')
                        if (eqIdx > 0) {
                            val name = trimmed.substring(0, eqIdx).trim()
                            val sameSite = inferDefaultSameSite(name, isHttps)
                            val needSecure = isHttps || sameSite == "no_restriction" ||
                                name.startsWith("__Secure-") || name.startsWith("__Host-")
                            val header = buildString {
                                append("$trimmed; Path=/")
                                if (sameSite == "no_restriction") append("; SameSite=None")
                                else append("; SameSite=Lax")
                                if (needSecure) append("; Secure")
                            }
                            cm.setCookie(origin, header)
                        }
                    }
                }
            }

            cm.flush()
            if (restoredUrls.isNotEmpty() && com.bansify.browser.BuildConfig.HAS_GECKOVIEW) {
                com.bansify.browser.browser.gecko.EngineCookieSyncBridge.registerKnownUrls(restoredUrls)
                com.bansify.browser.browser.gecko.EngineCookieSyncBridge.pushAllWebViewCookiesToGecko(
                    isInitialBootstrap = false
                )
            }
        }
    }

    fun saveTabsForProfile(profileId: String, tabs: List<BrowserTab>) {
        runCatching {
            val normalTabs = tabs.filter { !it.isIncognito }
            val arr = JSONArray()
            normalTabs.forEach { t ->
                arr.put(
                    JSONObject().apply {
                        put("id", t.id)
                        put("url", t.url)
                        put("title", t.title)
                        put("isDesktopSite", t.isDesktopSite)
                        put("lastAccessedAt", t.lastAccessedAt)
                        put("groupName", t.groupName ?: "")
                        if (t.groupColor != null) put("groupColor", t.groupColor)
                        if (t.engineOverride != null) put("engineOverride", t.engineOverride.name)
                    }
                )
            }
            prefs.edit().putString("profile_tabs_$profileId", arr.toString()).apply()
        }
    }

    fun loadTabsForProfile(profileId: String): List<BrowserTab> {
        val raw = prefs.getString("profile_tabs_$profileId", null) ?: return listOf(BrowserTab())
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val url = obj.optString("url", BrowserTab.NEW_TAB_URL)
                    val groupName = obj.optString("groupName", "").takeIf { it.isNotBlank() }
                    val groupColor = if (obj.has("groupColor")) obj.optLong("groupColor") else null
                    val engineOverrideRaw = obj.optString("engineOverride", "")
                    val engineOverride = engineOverrideRaw.takeIf { it.isNotBlank() }?.let { rawName ->
                        runCatching { BrowserEngine.valueOf(rawName) }.getOrNull()
                    }
                    add(
                        BrowserTab(
                            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                            url = url,
                            title = obj.optString("title", "New tab"),
                            isDesktopSite = obj.optBoolean("isDesktopSite", false),
                            isSecure = url.startsWith("https://", ignoreCase = true),
                            groupName = groupName,
                            groupColor = groupColor,
                            engineOverride = engineOverride,
                            lastAccessedAt = obj.optLong("lastAccessedAt", System.currentTimeMillis())
                        )
                    )
                }
            }.ifEmpty { listOf(BrowserTab()) }
        }.getOrElse { listOf(BrowserTab()) }
    }

    companion object {
        const val DEFAULT_PROFILE_ID = "profile_personal"
        private const val PREFS_NAME = "bansify_profiles_store"
        private const val KEY_PROFILES_JSON = "profiles_json"
        private const val KEY_ACTIVE_PROFILE_ID = "active_profile_id"
        private const val KEY_PROFILES_V2_MIGRATED = "profiles_v2_migrated"

        /**
         * Synchronously removes saved tab snapshots for every browser profile so "Clear Data on
         * Exit -> Open tabs" is never resurrected from SharedPreferences on the next launch.
         */
        fun clearAllSavedTabsSync(context: Context) {
            runCatching {
                val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val tabKeys = p.all.keys.filter { it.startsWith("profile_tabs_") }
                if (tabKeys.isNotEmpty()) {
                    val editor = p.edit()
                    tabKeys.forEach { editor.remove(it) }
                    editor.commit()
                }
            }
        }

        /**
         * Synchronously removes encrypted per-profile cookie snapshots for every browser profile
         * when "Clear Data on Exit -> Cookies & site data" runs.
         */
        fun clearAllSavedCookiesSync(context: Context) {
            runCatching {
                val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val cookieKeys = p.all.keys.filter {
                    it.startsWith("profile_cookies_cipher_") || it.startsWith("profile_cookies_iv_")
                }
                if (cookieKeys.isNotEmpty()) {
                    val editor = p.edit()
                    cookieKeys.forEach { editor.remove(it) }
                    editor.commit()
                }
            }
        }

        val AVATAR_COLOR_OPTIONS = listOf(
            0xFF4B46C8L, // Bansify Indigo
            0xFF1A73E8L, // Chrome Blue
            0xFFE65100L, // Saffron Flame
            0xFF115C2DL, // Emerald Mint
            0xFF0C5166L, // Ocean Teal
            0xFF9C2760L, // Rose Crimson
            0xFF6B3FA0L  // Royal Amethyst
        )
    }
}
