package com.bansify.browser.browser

import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.ShortcutEntity
import java.net.URI

/**
 * Pure, unit-testable tab hygiene and shortcut reordering helpers for Tab Search,
 * duplicate cleanup, inactive tab archiving, and drag-to-reorder shortcuts.
 */
object TabHygieneHelper {

    const val DEFAULT_INACTIVE_THRESHOLD_MS: Long = 7L * 24L * 60L * 60L * 1000L

    /**
     * Normalizes an HTTP/HTTPS URL for duplicate detection (ignores trailing slashes and
     * `#fragments`, lowercases scheme & host, strips leading `www.`). Returns `""` for new tabs.
     */
    fun normalizeTabUrlForDuplicate(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty() || trimmed == BrowserTab.NEW_TAB_URL) return ""
        return runCatching {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase() ?: return@runCatching ""
            if (scheme != "http" && scheme != "https") return@runCatching trimmed.lowercase()
            val host = uri.host?.lowercase()?.removePrefix("www.") ?: return@runCatching ""
            val port = if (uri.port > 0 && !isDefaultPort(scheme, uri.port)) ":${uri.port}" else ""
            val path = uri.rawPath.orEmpty().trimEnd('/')
            val query = uri.rawQuery?.takeIf { it.isNotBlank() }?.let { "?$it" }.orEmpty()
            "$scheme://$host$port$path$query"
        }.getOrElse {
            trimmed.substringBefore('#').trimEnd('/').lowercase()
        }
    }

    private fun isDefaultPort(scheme: String, port: Int): Boolean =
        (scheme == "http" && port == 80) || (scheme == "https" && port == 443)

    /**
     * Returns IDs of redundant duplicate tabs within the same browsing mode (normal/incognito).
     * Never returns pinned tabs or [activeTabId]. For any duplicate group, keeps the active tab
     * first, then a pinned tab, otherwise the earliest/most-established tab in list order.
     */
    fun findDuplicateTabIds(
        tabs: List<BrowserTab>,
        activeTabId: String,
        incognitoOnly: Boolean? = null
    ): List<String> {
        val filtered = if (incognitoOnly == null) tabs else tabs.filter { it.isIncognito == incognitoOnly }
        val byKey = LinkedHashMap<Pair<Boolean, String>, MutableList<BrowserTab>>()
        for (tab in filtered) {
            if (tab.isNewTab) continue
            val norm = normalizeTabUrlForDuplicate(tab.url)
            if (norm.isEmpty()) continue
            byKey.getOrPut(tab.isIncognito to norm) { ArrayList() }.add(tab)
        }
        val redundant = ArrayList<String>()
        for (group in byKey.values) {
            if (group.size <= 1) continue
            val keeper = group.firstOrNull { it.id == activeTabId }
                ?: group.firstOrNull { it.isPinned }
                ?: group.first()
            for (tab in group) {
                if (tab.id != keeper.id && !tab.isPinned && tab.id != activeTabId) {
                    redundant.add(tab.id)
                }
            }
        }
        return redundant
    }

    data class TabActivityPartition(
        val recentTabs: List<BrowserTab>,
        val inactiveTabs: List<BrowserTab>
    )

    /**
     * Separates non-pinned, non-incognito, non-new tabs that haven't been accessed for at least
     * [thresholdMs] (default 7 days) so users can keep their main grid clean without losing tabs.
     */
    fun partitionInactiveTabs(
        tabs: List<BrowserTab>,
        activeTabId: String,
        thresholdMs: Long = DEFAULT_INACTIVE_THRESHOLD_MS,
        nowMs: Long = System.currentTimeMillis()
    ): TabActivityPartition {
        val recent = ArrayList<BrowserTab>(tabs.size)
        val inactive = ArrayList<BrowserTab>()
        for (tab in tabs) {
            val isEligible = !tab.isIncognito &&
                !tab.isPinned &&
                !tab.isNewTab &&
                tab.id != activeTabId &&
                tab.lastAccessedAt > 0L &&
                (nowMs - tab.lastAccessedAt) >= thresholdMs
            if (isEligible) {
                inactive.add(tab)
            } else {
                recent.add(tab)
            }
        }
        return TabActivityPartition(recentTabs = recent, inactiveTabs = inactive)
    }

    /**
     * Case-insensitive filter across tab title, URL, and group name.
     */
    fun filterTabsByQuery(tabs: List<BrowserTab>, query: String): List<BrowserTab> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return tabs
        return tabs.filter { tab ->
            tab.title.lowercase().contains(q) ||
                tab.url.lowercase().contains(q) ||
                tab.groupName.orEmpty().lowercase().contains(q)
        }
    }

    /**
     * Moves shortcut [fromId] into the position of [toId], returning a new list if changed.
     */
    fun reorderShortcuts(
        shortcuts: List<ShortcutEntity>,
        fromId: Long,
        toId: Long
    ): List<ShortcutEntity> {
        if (fromId == toId) return shortcuts
        val fromIdx = shortcuts.indexOfFirst { it.id == fromId }
        val toIdx = shortcuts.indexOfFirst { it.id == toId }
        if (fromIdx < 0 || toIdx < 0) return shortcuts
        val mutable = shortcuts.toMutableList()
        val moved = mutable.removeAt(fromIdx)
        mutable.add(toIdx, moved)
        return mutable
    }
}
