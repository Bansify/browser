package com.bansify.browser.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Display mode override for Bansify first-party web apps (Mail, Drive, Accounts, AI, Pay, Notes).
 */
enum class ServiceViewMode(val storageCode: String) {
    FOLLOW_BROWSER("auto"),
    MOBILE("mobile"),
    DESKTOP("desktop");

    companion object {
        fun fromCode(raw: String?): ServiceViewMode =
            entries.firstOrNull { it.storageCode.equals(raw, ignoreCase = true) } ?: FOLLOW_BROWSER
    }
}

/**
 * How tapping a Bansify Service app opens it.
 */
enum class ServiceOpenTarget(val storageCode: String) {
    APP_CONTAINER("app"),
    BROWSER_TAB("tab");

    companion object {
        fun fromCode(raw: String?): ServiceOpenTarget =
            entries.firstOrNull { it.storageCode.equals(raw, ignoreCase = true) } ?: APP_CONTAINER
    }
}

/**
 * Immutable snapshot of Bansify Services preferences.
 */
data class BansifyServicesConfig(
    val fastCacheEnabled: Boolean = true,
    val maxCachedApps: Int = 3,
    val openTarget: ServiceOpenTarget = ServiceOpenTarget.APP_CONTAINER,
    val defaultViewMode: ServiceViewMode = ServiceViewMode.FOLLOW_BROWSER,
    val pullToRefreshEnabled: Boolean = true,
    val perAppViewModes: Map<ServiceId, ServiceViewMode> = emptyMap(),
    val hiddenServices: Set<ServiceId> = emptySet()
) {
    /**
     * Effective view mode for [serviceId], falling back to [defaultViewMode] when unset.
     */
    fun effectiveViewMode(serviceId: ServiceId): ServiceViewMode {
        val perApp = perAppViewModes[serviceId] ?: ServiceViewMode.FOLLOW_BROWSER
        return if (perApp != ServiceViewMode.FOLLOW_BROWSER) perApp else defaultViewMode
    }

    /**
     * Resolves whether [serviceId] should render in desktop viewport/UA mode.
     */
    fun resolveDesktopMode(serviceId: ServiceId, globalDefaultDesktop: Boolean): Boolean =
        when (effectiveViewMode(serviceId)) {
            ServiceViewMode.DESKTOP -> true
            ServiceViewMode.MOBILE -> false
            ServiceViewMode.FOLLOW_BROWSER -> globalDefaultDesktop
        }

    /**
     * Ordered Home dock list (Mail, Drive, Accounts, AI, Pay, Notes) excluding hidden apps.
     */
    fun visibleHomeDockServices(): List<ServiceId> =
        DEFAULT_HOME_DOCK_ORDER.filter { it !in hiddenServices }

    companion object {
        /**
         * Canonical Home dock ordering: AI replaces Files and swaps places with Notes.
         */
        val DEFAULT_HOME_DOCK_ORDER: List<ServiceId> = listOf(
            ServiceId.MAIL,
            ServiceId.DRIVE,
            ServiceId.ACCOUNTS,
            ServiceId.AI,
            ServiceId.PAY,
            ServiceId.NOTES
        )
    }
}

/**
 * Device-local persistence for Bansify Services settings (`bansify_services_prefs`, excluded from
 * cloud backup and device transfer). Works cleanly in pure JVM unit tests when [context] is null.
 */
class BansifyServicesPreferences(context: Context? = null) {

    private val prefs: SharedPreferences? = context?.applicationContext?.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _config = MutableStateFlow(load())
    val config: StateFlow<BansifyServicesConfig> = _config.asStateFlow()

    fun setFastCacheEnabled(enabled: Boolean) {
        update { it.copy(fastCacheEnabled = enabled) }
    }

    fun setMaxCachedApps(count: Int) {
        update { it.copy(maxCachedApps = count.coerceIn(1, ServiceId.entries.size)) }
    }

    fun setOpenTarget(target: ServiceOpenTarget) {
        update { it.copy(openTarget = target) }
    }

    fun setDefaultViewMode(mode: ServiceViewMode) {
        update { it.copy(defaultViewMode = mode) }
    }

    fun setPullToRefreshEnabled(enabled: Boolean) {
        update { it.copy(pullToRefreshEnabled = enabled) }
    }

    fun setAppViewMode(serviceId: ServiceId, mode: ServiceViewMode) {
        update { current ->
            val next = current.perAppViewModes.toMutableMap()
            if (mode == ServiceViewMode.FOLLOW_BROWSER) {
                next.remove(serviceId)
            } else {
                next[serviceId] = mode
            }
            current.copy(perAppViewModes = next)
        }
    }

    fun setServiceVisibleOnHome(serviceId: ServiceId, visible: Boolean) {
        update { current ->
            val next = current.hiddenServices.toMutableSet()
            if (visible) next.remove(serviceId) else next.add(serviceId)
            current.copy(hiddenServices = next)
        }
    }

    fun resetToDefaults() {
        val defaults = BansifyServicesConfig()
        _config.value = defaults
        persist(defaults)
    }

    private fun update(transform: (BansifyServicesConfig) -> BansifyServicesConfig) {
        var snapshot = BansifyServicesConfig()
        _config.update { current ->
            val updated = transform(current)
            snapshot = updated
            updated
        }
        persist(snapshot)
    }

    private fun load(): BansifyServicesConfig {
        val store = prefs ?: return BansifyServicesConfig()
        return runCatching {
            val fastCache = store.getBoolean(KEY_FAST_CACHE, true)
            val maxCached = store.getInt(KEY_MAX_CACHED, 3).coerceIn(1, ServiceId.entries.size)
            val openTarget = ServiceOpenTarget.fromCode(store.getString(KEY_OPEN_TARGET, null))
            val defaultMode = ServiceViewMode.fromCode(store.getString(KEY_DEFAULT_VIEW_MODE, null))
            val pullRefresh = store.getBoolean(KEY_PULL_TO_REFRESH, true)
            val perApp = buildMap {
                ServiceId.entries.forEach { id ->
                    val raw = store.getString(perAppModeKey(id), null)
                    val mode = ServiceViewMode.fromCode(raw)
                    if (mode != ServiceViewMode.FOLLOW_BROWSER) {
                        put(id, mode)
                    }
                }
            }
            val hidden = store.getStringSet(KEY_HIDDEN_SERVICES, emptySet())
                .orEmpty()
                .mapNotNull { name -> ServiceId.entries.firstOrNull { it.name == name } }
                .toSet()

            BansifyServicesConfig(
                fastCacheEnabled = fastCache,
                maxCachedApps = maxCached,
                openTarget = openTarget,
                defaultViewMode = defaultMode,
                pullToRefreshEnabled = pullRefresh,
                perAppViewModes = perApp,
                hiddenServices = hidden
            )
        }.getOrDefault(BansifyServicesConfig())
    }

    private fun persist(config: BansifyServicesConfig) {
        val store = prefs ?: return
        runCatching {
            store.edit().apply {
                putBoolean(KEY_FAST_CACHE, config.fastCacheEnabled)
                putInt(KEY_MAX_CACHED, config.maxCachedApps)
                putString(KEY_OPEN_TARGET, config.openTarget.storageCode)
                putString(KEY_DEFAULT_VIEW_MODE, config.defaultViewMode.storageCode)
                putBoolean(KEY_PULL_TO_REFRESH, config.pullToRefreshEnabled)
                ServiceId.entries.forEach { id ->
                    val mode = config.perAppViewModes[id]
                    if (mode == null || mode == ServiceViewMode.FOLLOW_BROWSER) {
                        remove(perAppModeKey(id))
                    } else {
                        putString(perAppModeKey(id), mode.storageCode)
                    }
                }
                putStringSet(KEY_HIDDEN_SERVICES, config.hiddenServices.mapTo(mutableSetOf()) { it.name })
            }.apply()
        }
    }

    companion object {
        const val PREFS_NAME = "bansify_services_prefs"
        private const val KEY_FAST_CACHE = "fast_cache_enabled"
        private const val KEY_MAX_CACHED = "max_cached_apps"
        private const val KEY_OPEN_TARGET = "open_target"
        private const val KEY_DEFAULT_VIEW_MODE = "default_view_mode"
        private const val KEY_PULL_TO_REFRESH = "pull_to_refresh"
        private const val KEY_HIDDEN_SERVICES = "hidden_services"
        private fun perAppModeKey(id: ServiceId): String = "view_mode_${id.name.lowercase()}"
    }
}
