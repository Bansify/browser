package com.bansify.browser.data

import android.content.Context
import android.content.SharedPreferences
import java.net.URI
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Per-host display overrides remembered locally on device.
 * A `null` field means "follow the global browser setting".
 */
data class SiteViewOverride(
    val desktopOverride: Boolean? = null,
    val forceDarkOverride: Boolean? = null
) {
    val isEmpty: Boolean get() = desktopOverride == null && forceDarkOverride == null
}

/**
 * Persists per-site Desktop Mode and Force Dark overrides in device-local SharedPreferences
 * (`bansify_site_view_prefs`, excluded from cloud backup & device transfer).
 */
class SiteViewPreferencesStore(context: Context? = null) {

    private val prefs: SharedPreferences? = context?.applicationContext?.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _overrides = MutableStateFlow(loadAll())
    val overrides: StateFlow<Map<String, SiteViewOverride>> = _overrides.asStateFlow()

    fun getOverrideForHost(rawHostOrUrl: String): SiteViewOverride {
        val host = normalizeHostKey(rawHostOrUrl)
        if (host.isEmpty()) return SiteViewOverride()
        return _overrides.value[host] ?: SiteViewOverride()
    }

    fun resolveDesktopMode(rawHostOrUrl: String, globalDefault: Boolean): Boolean {
        return getOverrideForHost(rawHostOrUrl).desktopOverride ?: globalDefault
    }

    fun resolveForceDark(rawHostOrUrl: String, globalDefault: Boolean): Boolean {
        return getOverrideForHost(rawHostOrUrl).forceDarkOverride ?: globalDefault
    }

    fun setDesktopOverride(rawHostOrUrl: String, overrideValue: Boolean?) {
        updateHost(rawHostOrUrl) { it.copy(desktopOverride = overrideValue) }
    }

    fun setForceDarkOverride(rawHostOrUrl: String, overrideValue: Boolean?) {
        updateHost(rawHostOrUrl) { it.copy(forceDarkOverride = overrideValue) }
    }

    fun clearHost(rawHostOrUrl: String) {
        updateHost(rawHostOrUrl) { SiteViewOverride() }
    }

    fun clearAll() {
        _overrides.value = emptyMap()
        runCatching { prefs?.edit()?.clear()?.apply() }
    }

    fun forceDarkOverridesMap(): Map<String, Boolean> = buildMap {
        _overrides.value.forEach { (host, pref) ->
            pref.forceDarkOverride?.let { put(host, it) }
        }
    }

    private fun updateHost(rawHostOrUrl: String, transform: (SiteViewOverride) -> SiteViewOverride) {
        val host = normalizeHostKey(rawHostOrUrl)
        if (host.isEmpty()) return
        val updated = transform(_overrides.value[host] ?: SiteViewOverride())
        _overrides.update { current ->
            if (updated.isEmpty) current - host else current + (host to updated)
        }
        persistHost(host, updated)
    }

    private fun loadAll(): Map<String, SiteViewOverride> {
        val store = prefs ?: return emptyMap()
        val result = mutableMapOf<String, SiteViewOverride>()
        runCatching {
            store.all.forEach { (key, value) ->
                val encoded = value as? String ?: return@forEach
                val parsed = decodeOverride(encoded)
                if (!parsed.isEmpty) result[key] = parsed
            }
        }
        return result
    }

    private fun persistHost(host: String, override: SiteViewOverride) {
        val store = prefs ?: return
        runCatching {
            val editor = store.edit()
            if (override.isEmpty) {
                editor.remove(host)
            } else {
                editor.putString(host, encodeOverride(override))
            }
            editor.apply()
        }
    }

    companion object {
        const val PREFS_NAME = "bansify_site_view_prefs"

        fun normalizeHostKey(rawHostOrUrl: String): String {
            val trimmed = rawHostOrUrl.trim()
            if (trimmed.isEmpty()) return ""
            val host = if (trimmed.contains("://")) {
                runCatching { URI(trimmed).host }.getOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?: trimmed.substringAfter("://")
                        .substringBefore('/')
                        .substringBefore('?')
                        .substringBefore('#')
                        .substringAfterLast('@')
                        .substringBefore(':')
            } else {
                trimmed.substringBefore('/')
                    .substringBefore('?')
                    .substringBefore('#')
                    .substringBefore(':')
            }
            return host.trim().lowercase().removePrefix("www.")
        }

        internal fun encodeOverride(override: SiteViewOverride): String {
            val d = when (override.desktopOverride) {
                true -> "1"
                false -> "0"
                null -> "-"
            }
            val f = when (override.forceDarkOverride) {
                true -> "1"
                false -> "0"
                null -> "-"
            }
            return "$d,$f"
        }

        internal fun decodeOverride(raw: String): SiteViewOverride {
            val parts = raw.split(',')
            val desktop = when (parts.getOrNull(0)) {
                "1" -> true
                "0" -> false
                else -> null
            }
            val forceDark = when (parts.getOrNull(1)) {
                "1" -> true
                "0" -> false
                else -> null
            }
            return SiteViewOverride(desktopOverride = desktop, forceDarkOverride = forceDark)
        }
    }
}
