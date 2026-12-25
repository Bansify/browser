package com.bansify.browser.data

import android.content.Context
import android.content.SharedPreferences
import java.net.URI
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Time window selector for the private on-device Screen Time & Browsing Usage report.
 */
enum class UsageTimeframe(val daysCount: Int, val label: String) {
    TODAY(1, "Today"),
    WEEK(7, "7 Days"),
    MONTH(30, "30 Days")
}

data class UsageDomainStat(
    val domain: String,
    val totalMs: Long,
    val visits: Int,
    val shareFraction: Float
)

data class UsageDayPoint(
    val dayKey: String,
    val shortLabel: String,
    val totalMs: Long,
    val isToday: Boolean
)

data class TimeOfDayBucket(
    val label: String,
    val totalMs: Long,
    val shareFraction: Float
)

data class UsageReportSnapshot(
    val timeframe: UsageTimeframe = UsageTimeframe.TODAY,
    val trackingEnabled: Boolean = true,
    val totalMs: Long = 0L,
    val averageDailyMs: Long = 0L,
    val totalVisits: Int = 0,
    val uniqueDomainsCount: Int = 0,
    val peakDayLabel: String = "",
    val peakDayMs: Long = 0L,
    val peakHour: Int = -1,
    val topDomains: List<UsageDomainStat> = emptyList(),
    val last7Days: List<UsageDayPoint> = emptyList(),
    val timeOfDayBuckets: List<TimeOfDayBucket> = emptyList()
)

private data class MutableDomainEntry(
    var totalMs: Long = 0L,
    var visits: Int = 0
)

private class MutableDayUsage(
    var totalMs: Long = 0L,
    var totalVisits: Int = 0,
    val hoursMs: LongArray = LongArray(24),
    val domains: MutableMap<String, MutableDomainEntry> = LinkedHashMap()
)

/**
 * Strictly local, private on-device browsing usage & screen time store (`bansify_usage_insights`).
 *
 * Privacy guarantees:
 * - Never synced to any server (`AGENTS.md` §9).
 * - Excluded from cloud backup and device transfer XML rules.
 * - Zero Incognito tracking: calls with `isIncognito = true` are dropped immediately.
 * - Zero dangerous permissions: measures only foreground active-tab browsing inside Bansify.
 * - 30-day rolling retention with compact pure-Kotlin serialization (no `org.json` dependency).
 */
class UsageInsightsStore(
    context: Context? = null,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val timeZoneProvider: () -> TimeZone = { TimeZone.getDefault() }
) {
    private val prefs: SharedPreferences? = context?.applicationContext?.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val lock = Any()
    private val days = LinkedHashMap<String, MutableDayUsage>()
    private var dirtySinceLastPersist: Boolean = false
    private var lastPersistMs: Long = 0L

    private val _trackingEnabled = MutableStateFlow(true)
    val trackingEnabled: StateFlow<Boolean> = _trackingEnabled.asStateFlow()

    private val _version = MutableStateFlow(0L)
    val version: StateFlow<Long> = _version.asStateFlow()

    init {
        loadFromPrefs()
    }

    fun setTrackingEnabled(enabled: Boolean) {
        synchronized(lock) {
            if (_trackingEnabled.value == enabled) return
            _trackingEnabled.value = enabled
            persistLocked(force = true)
            bumpVersionLocked()
        }
    }

    /**
     * Records foreground browsing duration for [url]. Safely ignores Incognito tabs, internal
     * browser pages, and anomalous time jumps larger than [MAX_SINGLE_HEARTBEAT_MS].
     */
    fun recordHeartbeat(url: String?, isIncognito: Boolean, deltaMs: Long) {
        if (isIncognito || !_trackingEnabled.value || deltaMs <= 0L) return
        val domain = normalizeTrackableDomain(url) ?: return
        val clampedDelta = deltaMs.coerceAtMost(MAX_SINGLE_HEARTBEAT_MS)
        val now = clockMs()
        val cal = calendarFor(now)
        val dayKey = formatDayKey(cal)
        val hour = cal.get(Calendar.HOUR_OF_DAY).coerceIn(0, 23)

        synchronized(lock) {
            val day = days.getOrPut(dayKey) { MutableDayUsage() }
            day.totalMs += clampedDelta
            day.hoursMs[hour] += clampedDelta
            val entry = day.domains.getOrPut(domain) { MutableDomainEntry() }
            entry.totalMs += clampedDelta
            pruneLocked(now)
            dirtySinceLastPersist = true
            if (now - lastPersistMs >= PERSIST_THROTTLE_MS) {
                persistLocked(force = true)
            }
            bumpVersionLocked()
        }
    }

    /**
     * Records a completed non-Incognito page visit for [url].
     */
    fun recordPageVisit(url: String?, isIncognito: Boolean) {
        if (isIncognito || !_trackingEnabled.value) return
        val domain = normalizeTrackableDomain(url) ?: return
        val now = clockMs()
        val cal = calendarFor(now)
        val dayKey = formatDayKey(cal)

        synchronized(lock) {
            val day = days.getOrPut(dayKey) { MutableDayUsage() }
            day.totalVisits += 1
            val entry = day.domains.getOrPut(domain) { MutableDomainEntry() }
            entry.visits += 1
            pruneLocked(now)
            dirtySinceLastPersist = true
            persistLocked(force = true)
            bumpVersionLocked()
        }
    }

    /**
     * Forces any pending in-memory usage increments to disk (call from `onPause()`).
     */
    fun flush() {
        synchronized(lock) {
            if (dirtySinceLastPersist) {
                persistLocked(force = true)
            }
        }
    }

    /**
     * Clears all stored screen time and domain usage stats on device.
     */
    fun clearAll() {
        synchronized(lock) {
            days.clear()
            dirtySinceLastPersist = false
            persistLocked(force = true)
            bumpVersionLocked()
        }
    }

    /**
     * Builds an immutable report snapshot for [timeframe] ending on the current local day.
     */
    fun buildReport(timeframe: UsageTimeframe, maxDomains: Int = 10): UsageReportSnapshot {
        val now = clockMs()
        val dayKeys = recentDayKeys(timeframe.daysCount, now)
        val last7Meta = recentDayPointsMeta(now)

        synchronized(lock) {
            pruneLocked(now)
            var totalMs = 0L
            var totalVisits = 0
            val hourTotals = LongArray(24)
            val mergedDomains = HashMap<String, MutableDomainEntry>()
            var activeDaysWithUsage = 0
            var peakDayLabel = ""
            var peakDayMs = 0L

            dayKeys.forEachIndexed { idx, key ->
                val day = days[key] ?: return@forEachIndexed
                if (day.totalMs > 0L || day.totalVisits > 0) {
                    activeDaysWithUsage += 1
                }
                totalMs += day.totalMs
                totalVisits += day.totalVisits
                if (day.totalMs > peakDayMs) {
                    peakDayMs = day.totalMs
                    peakDayLabel = if (idx == 0) "Today" else shortWeekdayForKey(key)
                }
                for (h in 0..23) {
                    hourTotals[h] += day.hoursMs[h]
                }
                day.domains.forEach { (domain, stat) ->
                    val merged = mergedDomains.getOrPut(domain) { MutableDomainEntry() }
                    merged.totalMs += stat.totalMs
                    merged.visits += stat.visits
                }
            }

            val topDomains = mergedDomains.entries
                .sortedWith(compareByDescending<Map.Entry<String, MutableDomainEntry>> { it.value.totalMs }
                    .thenByDescending { it.value.visits }
                    .thenBy { it.key })
                .take(maxDomains.coerceAtLeast(1))
                .map { (domain, stat) ->
                    val share = if (totalMs > 0L) {
                        (stat.totalMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
                    } else if (totalVisits > 0) {
                        (stat.visits.toFloat() / totalVisits.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    UsageDomainStat(
                        domain = domain,
                        totalMs = stat.totalMs,
                        visits = stat.visits,
                        shareFraction = share
                    )
                }

            val last7Days = last7Meta.map { (key, label, isToday) ->
                UsageDayPoint(
                    dayKey = key,
                    shortLabel = label,
                    totalMs = days[key]?.totalMs ?: 0L,
                    isToday = isToday
                )
            }

            var morningMs = 0L
            var afternoonMs = 0L
            var eveningMs = 0L
            var nightMs = 0L
            var peakHour = -1
            var peakHourMs = 0L
            for (h in 0..23) {
                val ms = hourTotals[h]
                if (ms > peakHourMs) {
                    peakHourMs = ms
                    peakHour = h
                }
                when (h) {
                    in 5..11 -> morningMs += ms
                    in 12..16 -> afternoonMs += ms
                    in 17..20 -> eveningMs += ms
                    else -> nightMs += ms
                }
            }

            val timeOfDayBuckets = listOf(
                TimeOfDayBucket("Morning", morningMs, shareOf(morningMs, totalMs)),
                TimeOfDayBucket("Afternoon", afternoonMs, shareOf(afternoonMs, totalMs)),
                TimeOfDayBucket("Evening", eveningMs, shareOf(eveningMs, totalMs)),
                TimeOfDayBucket("Night", nightMs, shareOf(nightMs, totalMs))
            )

            val divisor = if (timeframe == UsageTimeframe.TODAY) 1 else activeDaysWithUsage.coerceAtLeast(1)
            return UsageReportSnapshot(
                timeframe = timeframe,
                trackingEnabled = _trackingEnabled.value,
                totalMs = totalMs,
                averageDailyMs = totalMs / divisor,
                totalVisits = totalVisits,
                uniqueDomainsCount = mergedDomains.size,
                peakDayLabel = peakDayLabel,
                peakDayMs = peakDayMs,
                peakHour = peakHour,
                topDomains = topDomains,
                last7Days = last7Days,
                timeOfDayBuckets = timeOfDayBuckets
            )
        }
    }

    private fun shareOf(part: Long, total: Long): Float =
        if (total <= 0L) 0f else (part.toFloat() / total.toFloat()).coerceIn(0f, 1f)

    private fun bumpVersionLocked() {
        _version.value = _version.value + 1L
    }

    private fun pruneLocked(nowMs: Long) {
        val validKeys = recentDayKeys(MAX_RETENTION_DAYS, nowMs).toHashSet()
        days.keys.retainAll(validKeys)
        days.values.forEach { day ->
            if (day.domains.size > MAX_DOMAINS_PER_DAY) {
                val keep = day.domains.entries
                    .sortedByDescending { it.value.totalMs }
                    .take(MAX_DOMAINS_PER_DAY)
                    .map { it.key }
                    .toHashSet()
                day.domains.keys.retainAll(keep)
            }
        }
    }

    private fun calendarFor(timeMs: Long): Calendar =
        Calendar.getInstance(timeZoneProvider(), Locale.US).apply {
            this.timeInMillis = timeMs
        }

    private fun recentDayKeys(count: Int, nowMs: Long): List<String> {
        val cal = calendarFor(nowMs)
        return buildList(count) {
            repeat(count) {
                add(formatDayKey(cal))
                cal.add(Calendar.DAY_OF_YEAR, -1)
            }
        }
    }

    private fun recentDayPointsMeta(nowMs: Long): List<Triple<String, String, Boolean>> {
        val cal = calendarFor(nowMs)
        val raw = mutableListOf<Triple<String, String, Boolean>>()
        repeat(7) { idx ->
            val key = formatDayKey(cal)
            val label = shortWeekdayName(cal.get(Calendar.DAY_OF_WEEK))
            raw.add(Triple(key, label, idx == 0))
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        return raw.reversed()
    }

    private fun shortWeekdayForKey(dayKey: String): String {
        val parts = dayKey.split('-')
        if (parts.size != 3) return dayKey
        val year = parts[0].toIntOrNull() ?: return dayKey
        val month = parts[1].toIntOrNull() ?: return dayKey
        val day = parts[2].toIntOrNull() ?: return dayKey
        val cal = Calendar.getInstance(timeZoneProvider(), Locale.US).apply {
            set(year, month - 1, day, 12, 0, 0)
        }
        return shortWeekdayName(cal.get(Calendar.DAY_OF_WEEK))
    }

    private fun shortWeekdayName(dayOfWeek: Int): String = when (dayOfWeek) {
        Calendar.SUNDAY -> "Sun"
        Calendar.MONDAY -> "Mon"
        Calendar.TUESDAY -> "Tue"
        Calendar.WEDNESDAY -> "Wed"
        Calendar.THURSDAY -> "Thu"
        Calendar.FRIDAY -> "Fri"
        Calendar.SATURDAY -> "Sat"
        else -> ""
    }

    private fun formatDayKey(cal: Calendar): String = String.format(
        Locale.US,
        "%04d-%02d-%02d",
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH) + 1,
        cal.get(Calendar.DAY_OF_MONTH)
    )

    private fun loadFromPrefs() {
        val store = prefs ?: return
        synchronized(lock) {
            _trackingEnabled.value = store.getBoolean(KEY_TRACKING_ENABLED, true)
            val raw = store.getString(KEY_DAYS_BLOB, null).orEmpty()
            days.clear()
            if (raw.isNotBlank()) {
                decodeDaysBlob(raw, days)
            }
            pruneLocked(clockMs())
        }
    }

    private fun persistLocked(force: Boolean) {
        val store = prefs ?: return
        if (!force && !dirtySinceLastPersist) return
        val encoded = encodeDaysBlob(days)
        runCatching {
            store.edit()
                .putBoolean(KEY_TRACKING_ENABLED, _trackingEnabled.value)
                .putString(KEY_DAYS_BLOB, encoded)
                .apply()
        }
        dirtySinceLastPersist = false
        lastPersistMs = clockMs()
    }

    companion object {
        const val PREFS_NAME = "bansify_usage_insights"
        private const val KEY_TRACKING_ENABLED = "usage_tracking_enabled"
        private const val KEY_DAYS_BLOB = "usage_days_v1"
        private const val MAX_RETENTION_DAYS = 30
        private const val MAX_DOMAINS_PER_DAY = 120
        const val MAX_SINGLE_HEARTBEAT_MS = 60_000L
        private const val PERSIST_THROTTLE_MS = 15_000L

        /**
         * Extracts a clean lowercase hostname suitable for on-device analytics, or returns null
         * for internal browser screens, blank tabs, data URLs, or non-HTTP(S) schemes.
         */
        fun normalizeTrackableDomain(rawUrl: String?): String? {
            val clean = rawUrl?.trim().orEmpty()
            if (clean.isEmpty()) return null
            val lower = clean.lowercase(Locale.US)
            if (lower == "about:blank" ||
                lower == "about:newtab" ||
                lower.startsWith("about:") ||
                lower.startsWith("bansify:") ||
                lower.startsWith("chrome:") ||
                lower.startsWith("moz-extension:") ||
                lower.startsWith("data:") ||
                lower.startsWith("blob:") ||
                lower.startsWith("file:") ||
                lower.startsWith("javascript:")
            ) {
                return null
            }
            val parsedHost = runCatching { URI(clean).host }.getOrNull()
                ?.lowercase(Locale.US)
                ?.trim()
                ?.removePrefix("www.")
                ?.removePrefix("m.")
                ?.trimEnd('.')
                .orEmpty()
            if (parsedHost.isBlank() || parsedHost == "localhost") return null
            val scheme = runCatching { URI(clean).scheme }.getOrNull()?.lowercase(Locale.US).orEmpty()
            if (scheme != "http" && scheme != "https") return null
            return parsedHost.replace("|", "").replace("\n", "")
        }

        /**
         * Formats duration compactly for UI metrics (e.g., "2h 14m", "38m", "45s", "0m").
         */
        fun formatDurationCompact(ms: Long): String {
            val safeSec = (ms / 1_000L).coerceAtLeast(0L)
            if (safeSec == 0L) return "0m"
            if (safeSec < 60L) return "${safeSec}s"
            val totalMinutes = safeSec / 60L
            val hours = totalMinutes / 60L
            val minutes = totalMinutes % 60L
            return when {
                hours > 0L && minutes > 0L -> "${hours}h ${minutes}m"
                hours > 0L -> "${hours}h"
                else -> "${minutes}m"
            }
        }

        /**
         * Formats a 0..23 hour bucket into a short human-readable label (e.g., "9 AM", "8 PM").
         */
        fun formatHourLabel(hour24: Int): String {
            val h = hour24.coerceIn(0, 23)
            return when {
                h == 0 -> "12 AM"
                h < 12 -> "$h AM"
                h == 12 -> "12 PM"
                else -> "${h - 12} PM"
            }
        }

        private fun encodeDaysBlob(map: Map<String, MutableDayUsage>): String {
            val sb = StringBuilder()
            map.forEach { (key, day) ->
                sb.append("D|").append(key)
                    .append('|').append(day.totalMs)
                    .append('|').append(day.totalVisits)
                    .append('|').append(day.hoursMs.joinToString(","))
                    .append('\n')
                day.domains.forEach { (domain, stat) ->
                    sb.append("S|").append(key)
                        .append('|').append(domain)
                        .append('|').append(stat.totalMs)
                        .append('|').append(stat.visits)
                        .append('\n')
                }
            }
            return sb.toString()
        }

        private fun decodeDaysBlob(raw: String, out: MutableMap<String, MutableDayUsage>) {
            raw.lineSequence().forEach { line ->
                if (line.isBlank()) return@forEach
                val parts = line.split('|')
                when (parts.firstOrNull()) {
                    "D" -> if (parts.size >= 5) {
                        val key = parts[1]
                        val totalMs = parts[2].toLongOrNull() ?: 0L
                        val visits = parts[3].toIntOrNull() ?: 0
                        val hours = LongArray(24)
                        parts[4].split(',').forEachIndexed { idx, value ->
                            if (idx in 0..23) hours[idx] = value.toLongOrNull() ?: 0L
                        }
                        out[key] = MutableDayUsage(
                            totalMs = totalMs.coerceAtLeast(0L),
                            totalVisits = visits.coerceAtLeast(0),
                            hoursMs = hours
                        )
                    }
                    "S" -> if (parts.size >= 5) {
                        val key = parts[1]
                        val domain = parts[2]
                        if (domain.isNotBlank()) {
                            val day = out.getOrPut(key) { MutableDayUsage() }
                            val ms = (parts[3].toLongOrNull() ?: 0L).coerceAtLeast(0L)
                            val visits = (parts[4].toIntOrNull() ?: 0).coerceAtLeast(0)
                            day.domains[domain] = MutableDomainEntry(totalMs = ms, visits = visits)
                        }
                    }
                }
            }
        }
    }
}
