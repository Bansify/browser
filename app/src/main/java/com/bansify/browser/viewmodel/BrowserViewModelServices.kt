package com.bansify.browser.viewmodel

import com.bansify.browser.R
import com.bansify.browser.browser.gecko.GeckoRuntimeProvider
import com.bansify.browser.browser.gecko.GeckoSessionRegistry
import com.bansify.browser.data.BrowserOverlay
import com.bansify.browser.data.ServiceId
import com.bansify.browser.data.ServiceOpenTarget
import com.bansify.browser.data.ServiceViewMode
import com.bansify.browser.data.UserAgentPreset
import com.bansify.browser.ui.screens.stripServiceEmbedParam
import java.net.URI

/**
 * Opens a Bansify first-party service respecting the user's preferred target
 * (Chrome-less App container vs regular Browser tab) and per-app desktop/mobile mode.
 */
fun BrowserViewModel.openBansifyService(serviceId: ServiceId) {
    val cfg = bansifyServicesConfig.value
    if (cfg.openTarget == ServiceOpenTarget.BROWSER_TAB) {
        val targetUrl = stripServiceEmbedParam(serviceId.url)
        val useDesktop = cfg.resolveDesktopMode(serviceId, settings.value.defaultDesktopSite)
        createNewTab(
            url = targetUrl,
            isIncognito = false,
            initialTitle = serviceId.title
        )
        val createdTab = activeTab.value
        if (createdTab.isDesktopSite != useDesktop) {
            updateTab(createdTab.id) {
                it.copy(isDesktopSite = useDesktop, userAgentPreset = UserAgentPreset.DEFAULT)
            }
            GeckoSessionRegistry.setDesktopSite(createdTab.id, useDesktop)
            persistNormalTabs()
        }
        closeOverlay()
    } else {
        openOverlay(BrowserOverlay.Service(serviceId))
    }
}

fun BrowserViewModel.setServiceFastCacheEnabled(enabled: Boolean) {
    bansifyServicesPreferences.setFastCacheEnabled(enabled)
    if (!enabled) {
        serviceSessionPool.clearAll()
    }
}

fun BrowserViewModel.setServiceMaxCachedApps(count: Int) {
    bansifyServicesPreferences.setMaxCachedApps(count)
    serviceSessionPool.trimTo(count)
}

fun BrowserViewModel.setServiceOpenTarget(target: ServiceOpenTarget) {
    bansifyServicesPreferences.setOpenTarget(target)
}

fun BrowserViewModel.setServiceDefaultViewMode(mode: ServiceViewMode) {
    bansifyServicesPreferences.setDefaultViewMode(mode)
}

fun BrowserViewModel.setServicePullToRefreshEnabled(enabled: Boolean) {
    bansifyServicesPreferences.setPullToRefreshEnabled(enabled)
}

fun BrowserViewModel.setServiceAppViewMode(serviceId: ServiceId, mode: ServiceViewMode) {
    bansifyServicesPreferences.setAppViewMode(serviceId, mode)
}

fun BrowserViewModel.setServiceVisibleOnHome(serviceId: ServiceId, visible: Boolean) {
    bansifyServicesPreferences.setServiceVisibleOnHome(serviceId, visible)
}

/**
 * Evicts all warm in-memory Bansify Service sessions and clears HTTP/disk caches for every
 * `*.bansify.com` service host without removing cookies or signing the user out.
 */
fun BrowserViewModel.clearBansifyServicesCache() {
    serviceSessionPool.clearAll()
    val hosts = buildSet {
        add("bansify.com")
        ServiceId.entries.forEach { service ->
            runCatching { URI(service.url).host }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?.let { add(it) }
        }
    }
    hosts.forEach { host ->
        GeckoRuntimeProvider.clearCacheOnlyForHost(host)
    }
    showSnackbar(getString(R.string.services_cache_cleared_msg))
}

fun BrowserViewModel.resetBansifyServicesConfig() {
    bansifyServicesPreferences.resetToDefaults()
    serviceSessionPool.clearAll()
    showSnackbar(getString(R.string.services_reset_done_msg))
}
