package com.bansify.browser.ui.screens

import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.ServiceId
import com.bansify.browser.ui.gecko.PullRefreshGeckoLayout
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.mozilla.geckoview.GeckoSession

/**
 * Instance-scoped LRU pool that keeps recently opened Bansify Service [ServiceGeckoHolder]
 * sessions warm in memory so reopening Mail, AI, Drive, Accounts, Pay, or Notes feels instant.
 * Owned by `BrowserViewModel` (never a mutable global singleton) and cleared on shutdown,
 * cache clear, or when fast-open caching is disabled.
 */
class ServiceGeckoSessionPool {

    private val entries = LinkedHashMap<String, ServiceGeckoHolder>(4, 0.75f, true)
    private val _warmCount = MutableStateFlow(0)
    val warmCount: StateFlow<Int> = _warmCount.asStateFlow()

    @Volatile
    var cacheDisabledByLowMemory: Boolean = false

    private fun key(profileId: String, serviceId: ServiceId): String =
        "${profileId}_${serviceId.name}"

    @Synchronized
    internal fun acquireOrCreate(
        profileId: String,
        serviceId: ServiceId,
        settings: BrowserSettings
    ): ServiceGeckoHolder {
        val k = key(profileId, serviceId)
        val cached = entries.remove(k)
        if (cached != null && !cached.disposed && cached.session?.isOpen == true) {
            cached.latestSettings = settings
            updateCountLocked()
            return cached
        }
        if (cached != null) {
            destroyServiceGeckoHolder(cached, null)
        }
        updateCountLocked()
        return createServiceGeckoHolder(serviceId.url, settings)
    }

    @Synchronized
    internal fun releaseOrDestroy(
        profileId: String,
        serviceId: ServiceId,
        holder: ServiceGeckoHolder,
        layout: PullRefreshGeckoLayout?,
        keepCached: Boolean,
        maxCached: Int
    ) {
        val session = holder.session
        val canKeep = keepCached && !cacheDisabledByLowMemory && maxCached > 0 && !holder.disposed && session != null && session.isOpen
        if (!canKeep) {
            destroyServiceGeckoHolder(holder, layout)
            updateCountLocked()
            return
        }

        // Detach from the dying View without closing the underlying GeckoSession.
        runCatching {
            layout?.geckoView?.let { gv ->
                if (gv.session === session) {
                    gv.releaseSession()
                }
            }
        }
        holder.attachedViewRef = null
        runCatching {
            session.setPriorityHint(GeckoSession.PRIORITY_DEFAULT)
            session.setActive(false)
        }
        ServiceBackDispatcher.activeBackHandler = null

        val k = key(profileId, serviceId)
        val previous = entries.put(k, holder)
        if (previous != null && previous !== holder) {
            destroyServiceGeckoHolder(previous, null)
        }
        trimToLocked(maxCached.coerceAtLeast(1))
        updateCountLocked()
    }

    @Synchronized
    fun trimTo(maxCached: Int) {
        trimToLocked(maxCached.coerceAtLeast(0))
        updateCountLocked()
    }

    @Synchronized
    fun clearAll() {
        val snapshot = entries.values.toList()
        entries.clear()
        updateCountLocked()
        snapshot.forEach { destroyServiceGeckoHolder(it, null) }
    }

    private fun trimToLocked(maxCached: Int) {
        val iterator = entries.entries.iterator()
        while (entries.size > maxCached && iterator.hasNext()) {
            val oldest = iterator.next().value
            iterator.remove()
            destroyServiceGeckoHolder(oldest, null)
        }
    }

    private fun updateCountLocked() {
        _warmCount.value = entries.size
    }
}
