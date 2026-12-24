package com.bansify.browser.sync.engine

import android.util.Log
import com.bansify.browser.data.AddressBarPosition
import com.bansify.browser.data.BrowserRepository
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.GeckoEtpLevel
import com.bansify.browser.data.SearchBarPosition
import com.bansify.browser.data.SearchEngine
import com.bansify.browser.data.ShortcutEntity
import com.bansify.browser.data.SyncCrypto
import com.bansify.browser.data.ThemeMode
import com.bansify.browser.data.ThirdPartyCookiePolicy
import com.bansify.browser.sync.SyncApi
import com.bansify.browser.sync.engine.SyncCategoryCodecs.canonicalShortcutUrl
import com.bansify.browser.sync.engine.SyncCategoryCodecs.decodeShortcutBackup
import com.bansify.browser.sync.engine.SyncCategoryCodecs.jsonObjectsEqual
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import org.json.JSONObject

/** Handles encrypted settings backup sync and one-time legacy shortcuts backup migration. */
internal class SyncSettingsBackupCoordinator(
    private val repository: BrowserRepository
) {
    data class SettingsSyncResult(
        val backupAt: Long,
        val applied: Boolean,
        val decryptionFailed: Boolean,
        val pushed: Boolean
    )

    suspend fun migrateLegacyShortcutsBackup(
        token: String,
        accountId: String,
        syncPassphrase: String?,
        accountEmail: String,
        profileId: String,
        localShortcuts: List<ShortcutEntity>,
        locallyDeletedUrls: Set<String>
    ): Int {
        val backupKind = SyncApi.backupKindForProfile("shortcuts", profileId)
        val remoteBackup = try {
            SyncApi.getBackup(token, backupKind).getOrNull()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w("SyncEngine", "Legacy shortcuts backup migration read failed", e)
            null
        } ?: return 0
        if (remoteBackup.data.isBlank()) return 0
        val decrypted = SyncCrypto.decryptFromSync(remoteBackup.data, accountId, syncPassphrase, accountEmail)
            ?: return 0
        if (decrypted.isBlank()) return 0
        val decoded = decodeShortcutBackup(decrypted)
        val normalizedDeleted = locallyDeletedUrls.map(::canonicalShortcutUrl).toSet()
        val existingUrls = localShortcuts.map { canonicalShortcutUrl(it.url) }.toSet()
        val baseTs = remoteBackup.updatedAt.takeIf { it > 0L } ?: System.currentTimeMillis()
        var inserted = 0
        decoded.items.forEachIndexed { idx, item ->
            val norm = canonicalShortcutUrl(item.url)
            if (norm.isBlank() || norm in existingUrls || norm in normalizedDeleted) return@forEachIndexed
            if (norm in decoded.tombstones) return@forEachIndexed
            repository.addShortcut(
                title = item.title,
                url = item.url,
                accentColor = item.colorHex,
                profileId = profileId,
                sortOrder = localShortcuts.size + idx,
                updatedAt = baseTs
            )
            inserted++
        }
        return inserted
    }

    suspend fun syncSettingsBackup(
        token: String,
        accountId: String,
        syncPassphrase: String?,
        accountEmail: String,
        profileId: String,
        lastAppliedAt: Long,
        passphraseChangedAt: Long = 0L
    ): SettingsSyncResult {
        val backupKind = SyncApi.backupKindForProfile("settings", profileId)
        val remoteBackup = SyncApi.getBackup(token, backupKind).getOrThrow()
        var remoteDecryptedJson: String? = null
        var applied = false
        if (remoteBackup != null && remoteBackup.data.isNotBlank()) {
            remoteDecryptedJson = SyncCrypto.decryptFromSync(
                remoteBackup.data,
                accountId,
                syncPassphrase,
                accountEmail
            ) ?: return SettingsSyncResult(
                backupAt = lastAppliedAt,
                applied = false,
                decryptionFailed = true,
                pushed = false
            )
            if (remoteBackup.updatedAt > lastAppliedAt && remoteDecryptedJson.isNotBlank()) {
                runCatching {
                    val obj = JSONObject(remoteDecryptedJson)
                    applyRemoteSettings(obj)
                    applied = true
                }
            }
        }

        val current = repository.settings.first()
        val payload = encodeSettingsJson(current)
        val payloadStr = payload.toString()
        val needsReEncrypt = passphraseChangedAt > (remoteBackup?.updatedAt ?: 0L)
        val sameAsRemote = !remoteDecryptedJson.isNullOrBlank() &&
            (remoteDecryptedJson == payloadStr ||
                runCatching { jsonObjectsEqual(JSONObject(remoteDecryptedJson), payload) }.getOrDefault(false))
        if (remoteBackup != null && sameAsRemote && !needsReEncrypt) {
            return SettingsSyncResult(remoteBackup.updatedAt, applied, decryptionFailed = false, pushed = false)
        }
        val env = SyncCrypto.encryptForSync(payloadStr, accountId, syncPassphrase, accountEmail)
        val pushedAt = SyncApi.putBackup(token, backupKind, env.cipherField, version = 1).getOrThrow()
        return SettingsSyncResult(pushedAt, applied, decryptionFailed = false, pushed = true)
    }

    private suspend fun applyRemoteSettings(obj: JSONObject) {
        repository.updateSettings { cur ->
            cur.copy(
                searchEngine = runCatching { SearchEngine.valueOf(obj.optString("searchEngine", cur.searchEngine.name)) }.getOrDefault(cur.searchEngine),
                themeMode = runCatching { ThemeMode.valueOf(obj.optString("themeMode", cur.themeMode.name)) }.getOrDefault(cur.themeMode),
                forceDarkWebsites = obj.optBoolean("forceDarkWebsites", cur.forceDarkWebsites),
                addressBarPosition = runCatching { AddressBarPosition.valueOf(obj.optString("addressBarPosition", cur.addressBarPosition.name)) }.getOrDefault(cur.addressBarPosition),
                homeToolbarPosition = runCatching { AddressBarPosition.valueOf(obj.optString("homeToolbarPosition", cur.homeToolbarPosition.name)) }.getOrDefault(cur.homeToolbarPosition),
                searchBarPosition = runCatching { SearchBarPosition.valueOf(obj.optString("searchBarPosition", cur.searchBarPosition.name)) }.getOrDefault(cur.searchBarPosition),
                useCustomHomepage = obj.optBoolean("useCustomHomepage", cur.useCustomHomepage),
                customHomepageUrl = sanitizeSyncedHomepageUrl(obj.optString("customHomepageUrl", cur.customHomepageUrl), cur.customHomepageUrl),
                doNotTrackEnabled = obj.optBoolean("doNotTrackEnabled", cur.doNotTrackEnabled),
                stripTrackingParamsEnabled = obj.optBoolean("stripTrackingParamsEnabled", cur.stripTrackingParamsEnabled),
                httpsFirstEnabled = obj.optBoolean("httpsFirstEnabled", cur.httpsFirstEnabled),
                geckoHttpsOnlyMode = obj.optBoolean("geckoHttpsOnlyMode", cur.geckoHttpsOnlyMode),
                geckoEtpLevel = runCatching { GeckoEtpLevel.valueOf(obj.optString("geckoEtpLevel", cur.geckoEtpLevel.name)) }.getOrDefault(cur.geckoEtpLevel),
                geckoTotalCookieProtection = obj.optBoolean("geckoTotalCookieProtection", cur.geckoTotalCookieProtection),
                geckoResistFingerprinting = obj.optBoolean("geckoResistFingerprinting", cur.geckoResistFingerprinting),
                javascriptEnabled = obj.optBoolean("javascriptEnabled", cur.javascriptEnabled),
                cookiesEnabled = obj.optBoolean("cookiesEnabled", cur.cookiesEnabled),
                thirdPartyCookiePolicy = runCatching { ThirdPartyCookiePolicy.valueOf(obj.optString("thirdPartyCookiePolicy", cur.thirdPartyCookiePolicy.name)) }.getOrDefault(cur.thirdPartyCookiePolicy),
                popupsAllowed = obj.optBoolean("popupsAllowed", cur.popupsAllowed),
                mediaAutoplayEnabled = obj.optBoolean("mediaAutoplayEnabled", cur.mediaAutoplayEnabled),
                backgroundMediaPlaybackEnabled = obj.optBoolean("backgroundMediaPlaybackEnabled", cur.backgroundMediaPlaybackEnabled),
                pipVideoEnabled = obj.optBoolean("pipVideoEnabled", cur.pipVideoEnabled),
                textZoomPercent = obj.optInt("textZoomPercent", cur.textZoomPercent).coerceIn(50, 200),
                showNtpShortcuts = obj.optBoolean("showNtpShortcuts", cur.showNtpShortcuts),
                showNtpBookmarks = obj.optBoolean("showNtpBookmarks", cur.showNtpBookmarks),
                showNtpBansifyServices = obj.optBoolean("showNtpBansifyServices", cur.showNtpBansifyServices),
                showNtpDiscover = obj.optBoolean("showNtpDiscover", cur.showNtpDiscover)
            )
        }
    }

    private fun encodeSettingsJson(current: BrowserSettings): JSONObject =
        JSONObject().apply {
            put("searchEngine", current.searchEngine.name)
            put("themeMode", current.themeMode.name)
            put("forceDarkWebsites", current.forceDarkWebsites)
            put("addressBarPosition", current.addressBarPosition.name)
            put("homeToolbarPosition", current.homeToolbarPosition.name)
            put("searchBarPosition", current.searchBarPosition.name)
            put("useCustomHomepage", current.useCustomHomepage)
            put("customHomepageUrl", current.customHomepageUrl)
            put("doNotTrackEnabled", current.doNotTrackEnabled)
            put("stripTrackingParamsEnabled", current.stripTrackingParamsEnabled)
            put("httpsFirstEnabled", current.httpsFirstEnabled)
            put("geckoHttpsOnlyMode", current.geckoHttpsOnlyMode)
            put("geckoEtpLevel", current.geckoEtpLevel.name)
            put("geckoTotalCookieProtection", current.geckoTotalCookieProtection)
            put("geckoResistFingerprinting", current.geckoResistFingerprinting)
            put("javascriptEnabled", current.javascriptEnabled)
            put("cookiesEnabled", current.cookiesEnabled)
            put("thirdPartyCookiePolicy", current.thirdPartyCookiePolicy.name)
            put("popupsAllowed", current.popupsAllowed)
            put("mediaAutoplayEnabled", current.mediaAutoplayEnabled)
            put("backgroundMediaPlaybackEnabled", current.backgroundMediaPlaybackEnabled)
            put("pipVideoEnabled", current.pipVideoEnabled)
            put("textZoomPercent", current.textZoomPercent)
            put("showNtpShortcuts", current.showNtpShortcuts)
            put("showNtpBookmarks", current.showNtpBookmarks)
            put("showNtpBansifyServices", current.showNtpBansifyServices)
            put("showNtpDiscover", current.showNtpDiscover)
        }

    private fun sanitizeSyncedHomepageUrl(raw: String, fallback: String): String {
        val trimmed = raw.trim()
        return if (trimmed.length in 1..2048 &&
            (trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("http://", ignoreCase = true))
        ) trimmed else fallback
    }
}
