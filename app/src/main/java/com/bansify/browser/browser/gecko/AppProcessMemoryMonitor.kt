package com.bansify.browser.browser.gecko

import android.app.ActivityManager
import android.content.Context
import android.os.Process
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.ProcessRamInfo

/**
 * Live engine state for an individual tab (truthful state reported by [GeckoSessionRegistry],
 * never guessed or fabricated byte counts).
 */
enum class TabMemoryState {
    NEW_TAB,
    ACTIVE,
    LIVE_WARM,
    SLEEPING
}

data class TabMemorySummary(
    val tabId: String,
    val state: TabMemoryState,
    val isPlayingMedia: Boolean = false
)

data class AppMemoryBreakdown(
    val totalAppPssMb: Int = 0,
    val contentProcessPssMb: Int = 0,
    val processes: List<ProcessRamInfo> = emptyList(),
    val tabSummaries: Map<String, TabMemorySummary> = emptyMap(),
    val liveWebTabsCount: Int = 0
) {
    /**
     * Truthful per-tab shared average of live Gecko content-process memory (in MB), or `null`
     * when OS process breakdown is unavailable or no live web tab exists.
     */
    val estimatedSharedMbPerLiveTab: Int?
        get() = if (contentProcessPssMb > 0 && liveWebTabsCount > 0) {
            (contentProcessPssMb / liveWebTabsCount).coerceAtLeast(1)
        } else {
            null
        }
}

/**
 * Reads real OS-level PSS memory usage for this app's own processes (main UI/Gecko parent,
 * Gecko content processes, GPU/media/extension processes) via `ActivityManager.getProcessMemoryInfo`.
 */
object AppProcessMemoryMonitor {

    fun snapshot(
        context: Context,
        tabs: List<BrowserTab>,
        activeTabId: String?
    ): AppMemoryBreakdown {
        val processEntries = readOwnProcessesPss(context.applicationContext)
        val totalPssMb = processEntries.sumOf { it.pssMb }
        val contentPssMb = processEntries
            .filter { it.role == ProcessRamInfo.ROLE_CONTENT }
            .sumOf { it.pssMb }

        val summaries = LinkedHashMap<String, TabMemorySummary>(tabs.size)
        var liveWebCount = 0
        for (tab in tabs) {
            val managed = GeckoSessionRegistry.peekManaged(tab.id)
            val isPlaying = GeckoMediaSessionController.isTabPlaying(tab.id)
            val state = when {
                tab.isNewTab && managed == null -> TabMemoryState.NEW_TAB
                managed != null && !managed.isDestroyed && managed.session.isOpen -> {
                    if (!tab.isNewTab) liveWebCount++
                    if (tab.id == activeTabId || managed.attachedView != null) {
                        TabMemoryState.ACTIVE
                    } else {
                        TabMemoryState.LIVE_WARM
                    }
                }
                tab.isNewTab -> TabMemoryState.NEW_TAB
                else -> TabMemoryState.SLEEPING
            }
            summaries[tab.id] = TabMemorySummary(
                tabId = tab.id,
                state = state,
                isPlayingMedia = isPlaying
            )
        }

        return AppMemoryBreakdown(
            totalAppPssMb = totalPssMb,
            contentProcessPssMb = contentPssMb,
            processes = processEntries.sortedByDescending { it.pssMb },
            tabSummaries = summaries,
            liveWebTabsCount = liveWebCount
        )
    }

    internal fun classifyProcessLabel(processName: String, packageName: String): Pair<String, String> {
        val suffix = processName.removePrefix(packageName).lowercase()
        return when {
            suffix.isBlank() -> "Main / UI & Gecko" to ProcessRamInfo.ROLE_MAIN
            suffix.contains("tab") || suffix.contains("content") -> {
                val idx = Regex("""(\d+)$""").find(suffix)?.groupValues?.getOrNull(1)
                val label = if (idx != null) "Web content #$idx" else "Web content"
                label to ProcessRamInfo.ROLE_CONTENT
            }
            suffix.contains("gpu") -> "GPU compositor" to ProcessRamInfo.ROLE_GPU
            suffix.contains("ext") -> "Extensions" to ProcessRamInfo.ROLE_EXTENSION
            suffix.contains("media") -> "Media" to ProcessRamInfo.ROLE_MEDIA
            else -> suffix.removePrefix(":").ifBlank { processName } to ProcessRamInfo.ROLE_OTHER
        }
    }

    private fun readOwnProcessesPss(appContext: Context): List<ProcessRamInfo> {
        return runCatching {
            val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                ?: return emptyList()
            val myUid = Process.myUid()
            val pkg = appContext.packageName
            val ownProcs = am.runningAppProcesses
                ?.filter { it.uid == myUid }
                .orEmpty()
            if (ownProcs.isEmpty()) {
                val selfMem = am.getProcessMemoryInfo(intArrayOf(Process.myPid()))
                val pssMb = (selfMem.firstOrNull()?.totalPss ?: 0) / 1024
                return if (pssMb > 0) {
                    listOf(ProcessRamInfo(pid = Process.myPid(), label = "Main / UI & Gecko", role = ProcessRamInfo.ROLE_MAIN, pssMb = pssMb))
                } else {
                    emptyList()
                }
            }
            val pids = ownProcs.map { it.pid }.toIntArray()
            val infos = am.getProcessMemoryInfo(pids)
            ownProcs.mapIndexedNotNull { idx, proc ->
                val pssKb = infos.getOrNull(idx)?.totalPss ?: 0
                if (pssKb <= 0) return@mapIndexedNotNull null
                val (label, role) = classifyProcessLabel(proc.processName.orEmpty(), pkg)
                ProcessRamInfo(
                    pid = proc.pid,
                    label = label,
                    role = role,
                    pssMb = (pssKb / 1024).coerceAtLeast(1)
                )
            }
        }.getOrDefault(emptyList())
    }
}
