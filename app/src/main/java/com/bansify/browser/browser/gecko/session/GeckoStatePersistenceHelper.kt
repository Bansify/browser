package com.bansify.browser.browser.gecko.session

import android.os.Build
import android.os.Bundle
import android.os.Parcel
import android.util.Log
import com.bansify.browser.browser.gecko.GeckoSessionRegistry.ManagedGeckoSession
import com.bansify.browser.browser.gecko.GeckoSessionRegistry.SessionCallbacks
import java.util.concurrent.ConcurrentHashMap
import org.mozilla.geckoview.GeckoSession

/**
 * Manages bounded in-memory and serialized [GeckoSession.SessionState] snapshots for
 * process recreation, tab hibernation, and Room persistence.
 */
internal class GeckoStatePersistenceHelper(
    private val tag: String
) {
    private val pendingSessionStates = ConcurrentHashMap<String, GeckoSession.SessionState>()
    private val pendingSerializedStates = ConcurrentHashMap<String, String>()

    fun uniqueHibernatedCount(): Int =
        (pendingSessionStates.keys + pendingSerializedStates.keys).size

    fun persistRestorableSessionStatesNow(
        sessions: Collection<ManagedGeckoSession>,
        activeTabId: String?,
        callbacks: SessionCallbacks?
    ) {
        val cb = callbacks ?: return
        val now = System.currentTimeMillis()
        sessions
            .filter { !it.isDestroyed && !it.isIncognito && it.lastSavedSessionState != null }
            .sortedByDescending { if (it.tabId == activeTabId) Long.MAX_VALUE else it.lastAccessedAt }
            .take(6)
            .forEach { managed ->
                val state = managed.lastSavedSessionState ?: return@forEach
                SessionSecurityAndPolicy.serializeSessionState(state)?.let { serialized ->
                    managed.lastPersistedStateTimeMs = now
                    cb.onSessionStatePersisted(managed.tabId, serialized)
                }
            }
    }

    fun restoreSerializedStates(states: Map<String, String>, replaceExisting: Boolean = false) {
        if (replaceExisting) {
            pendingSerializedStates.clear()
            pendingSessionStates.clear()
        }
        states.entries
            .take(SessionSecurityAndPolicy.MAX_PENDING_SERIALIZED_STATES)
            .forEach { (tabId, raw) ->
                if (tabId.isNotBlank() &&
                    raw.isNotBlank() &&
                    raw.length <= SessionSecurityAndPolicy.MAX_SERIALIZED_STATE_CHARS
                ) {
                    if (replaceExisting ||
                        (!pendingSerializedStates.containsKey(tabId) && !pendingSessionStates.containsKey(tabId))
                    ) {
                        pendingSerializedStates[tabId] = raw
                    }
                }
            }
    }

    fun exportSerializedSessionStates(
        sessions: Collection<ManagedGeckoSession>,
        onlyTabIds: Set<String>? = null
    ): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        pendingSerializedStates.forEach { (tabId, raw) ->
            if ((onlyTabIds == null || tabId in onlyTabIds) &&
                raw.length <= SessionSecurityAndPolicy.MAX_SERIALIZED_STATE_CHARS
            ) {
                result[tabId] = raw
            }
        }
        pendingSessionStates.forEach { (tabId, state) ->
            if (onlyTabIds == null || tabId in onlyTabIds) {
                SessionSecurityAndPolicy.serializeSessionState(state)?.let { result[tabId] = it }
            }
        }
        sessions.forEach { managed ->
            if (!managed.isIncognito && (onlyTabIds == null || managed.tabId in onlyTabIds)) {
                SessionSecurityAndPolicy.serializeSessionState(managed.lastSavedSessionState)?.let {
                    result[managed.tabId] = it
                }
            }
        }
        return result
    }

    fun clearAllSerializedStates() {
        pendingSerializedStates.clear()
        pendingSessionStates.clear()
    }

    fun saveStateTo(
        outState: Bundle,
        sessions: Collection<ManagedGeckoSession>,
        activeTabId: String? = null
    ) {
        val candidates = sessions
            .filter { !it.isIncognito && it.lastSavedSessionState != null }
            .sortedByDescending { managed ->
                if (managed.tabId == activeTabId) Long.MAX_VALUE else managed.lastAccessedAt
            }
            .take(SessionSecurityAndPolicy.MAX_SAVED_STATE_TABS)

        var totalBytes = 0
        for (managed in candidates) {
            val state = managed.lastSavedSessionState ?: continue
            runCatching {
                val parcel = Parcel.obtain()
                val sizeBytes = try {
                    parcel.writeParcelable(state, 0)
                    parcel.dataSize()
                } finally {
                    parcel.recycle()
                }
                if (totalBytes + sizeBytes <= SessionSecurityAndPolicy.MAX_SAVED_STATE_BYTES) {
                    outState.putParcelable("${SessionSecurityAndPolicy.STATE_KEY_PREFIX}${managed.tabId}", state)
                    totalBytes += sizeBytes
                }
            }
        }
    }

    fun restorePendingStatesFrom(savedState: Bundle?) {
        if (savedState == null || savedState.isEmpty) return
        runCatching {
            savedState.classLoader = GeckoSession.SessionState::class.java.classLoader
            for (key in savedState.keySet()) {
                if (!key.startsWith(SessionSecurityAndPolicy.STATE_KEY_PREFIX)) continue
                val tabId = key.removePrefix(SessionSecurityAndPolicy.STATE_KEY_PREFIX)
                if (tabId.isBlank()) continue
                val state = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    savedState.getParcelable(key, GeckoSession.SessionState::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    savedState.getParcelable(key) as? GeckoSession.SessionState
                }
                if (state != null) {
                    pendingSessionStates[tabId] = state
                }
            }
        }.onFailure { t ->
            Log.w(tag, "Failed to restore pending GeckoSession states", t)
        }
    }

    fun consumeRestorablePendingState(tabId: String): GeckoSession.SessionState? {
        val inMemory = pendingSessionStates.remove(tabId)
        val rawSerialized = pendingSerializedStates.remove(tabId)
        if (SessionSecurityAndPolicy.isRestorableSessionState(inMemory)) return inMemory
        return SessionSecurityAndPolicy.deserializeSessionState(rawSerialized)
    }

    fun removePendingState(tabId: String) {
        pendingSessionStates.remove(tabId)
        pendingSerializedStates.remove(tabId)
    }

    /**
     * Stores [saved] in bounded pending maps when destroying a non-incognito session with
     * `preserveState = true`, returning the serialized string to persist to Room (if valid).
     */
    fun stashSessionStateOnDestroy(
        tabId: String,
        saved: GeckoSession.SessionState
    ): String? {
        if (pendingSessionStates.size >= SessionSecurityAndPolicy.MAX_PENDING_SESSION_STATES &&
            !pendingSessionStates.containsKey(tabId)
        ) {
            val oldestKey = pendingSessionStates.keys.firstOrNull { it != tabId }
            if (oldestKey != null) pendingSessionStates.remove(oldestKey)
        }
        pendingSessionStates[tabId] = saved
        val serializedState = SessionSecurityAndPolicy.serializeSessionState(saved)
        if (serializedState != null) {
            if (pendingSerializedStates.size >= SessionSecurityAndPolicy.MAX_PENDING_SERIALIZED_STATES &&
                !pendingSerializedStates.containsKey(tabId)
            ) {
                val oldestSerializedKey = pendingSerializedStates.keys.firstOrNull { it != tabId }
                if (oldestSerializedKey != null) pendingSerializedStates.remove(oldestSerializedKey)
            }
            pendingSerializedStates[tabId] = serializedState
        }
        return serializedState
    }
}
