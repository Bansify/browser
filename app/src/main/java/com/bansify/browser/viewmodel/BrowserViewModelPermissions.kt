package com.bansify.browser.viewmodel

import androidx.lifecycle.viewModelScope
import com.bansify.browser.R
import com.bansify.browser.browser.gecko.GeckoSessionRegistry
import com.bansify.browser.data.ExternalAppLinksMode
import com.bansify.browser.data.SitePermission
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.feedback.SoundEvent
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.launch

// --- Site Permissions & External App Handoff Prompts ---

fun BrowserViewModel.onSitePermissionRequest(
    tabId: String,
    origin: String,
    permission: SitePermission,
    onResult: (Boolean) -> Unit
) {
    viewModelScope.launch {
        val currentSettings = settings.value
        if (permission == SitePermission.NOTIFICATIONS && !currentSettings.notificationsEnabled) {
            onResult(false)
            return@launch
        }
        val remembered = sitePermissionStore.decisionFor(origin, permission)
        when {
            remembered == true -> onResult(true)
            remembered == false -> onResult(false)
            !currentSettings.sitePermissionPromptsEnabled -> onResult(false)
            permission == SitePermission.NOTIFICATIONS && currentSettings.quietNotificationPrompts -> {
                showQuietNotificationPrompt(origin = origin, onResult = onResult)
            }
            else -> {
                val request = PendingSitePermission(
                    tabId = tabId,
                    origin = origin,
                    permission = permission,
                    onResult = onResult
                )
                if (_pendingPermission.value == null) {
                    BansifyFeedback.event(SoundEvent.PROMPT)
                    _pendingPermission.value = request
                } else {
                    pendingPermissionQueue.addLast(request)
                }
            }
        }
    }
}

private fun BrowserViewModel.showQuietNotificationPrompt(
    origin: String,
    onResult: (Boolean) -> Unit
) {
    val cleanHost = origin.trim().removePrefix("https://").removePrefix("http://")
        .substringBefore('/').ifBlank { getString(R.string.site_permission_default_origin) }
    val resolved = AtomicBoolean(false)
    showSnackbar(
        message = getString(R.string.notifications_quiet_prompt_fmt, cleanHost),
        actionLabel = getString(R.string.allow),
        durationLong = true,
        onAction = {
            if (resolved.compareAndSet(false, true)) {
                requestOsNotificationPermission { granted ->
                    if (granted) {
                        viewModelScope.launch {
                            sitePermissionStore.remember(origin, SitePermission.NOTIFICATIONS, true)
                            runCatching { onResult(true) }
                        }
                    } else {
                        runCatching { onResult(false) }
                    }
                }
            }
        },
        onDismiss = {
            if (resolved.compareAndSet(false, true)) {
                runCatching { onResult(false) }
            }
        }
    )
}

internal fun BrowserViewModel.advancePendingPermissionQueue() {
    if (_pendingPermission.value != null || pendingPermissionQueue.isEmpty()) return
    val next = pendingPermissionQueue.removeFirst()
    viewModelScope.launch {
        val currentSettings = settings.value
        val tabStillOpen = _tabs.value.any { it.id == next.tabId }
        if (!tabStillOpen || (next.permission == SitePermission.NOTIFICATIONS && !currentSettings.notificationsEnabled)) {
            runCatching { next.onResult(false) }
            advancePendingPermissionQueue()
            return@launch
        }
        val remembered = sitePermissionStore.decisionFor(next.origin, next.permission)
        when {
            remembered == true -> {
                runCatching { next.onResult(true) }
                advancePendingPermissionQueue()
            }
            remembered == false -> {
                runCatching { next.onResult(false) }
                advancePendingPermissionQueue()
            }
            !currentSettings.sitePermissionPromptsEnabled -> {
                runCatching { next.onResult(false) }
                advancePendingPermissionQueue()
            }
            next.permission == SitePermission.NOTIFICATIONS && currentSettings.quietNotificationPrompts -> {
                showQuietNotificationPrompt(origin = next.origin, onResult = next.onResult)
                advancePendingPermissionQueue()
            }
            _pendingPermission.value == null -> {
                BansifyFeedback.event(SoundEvent.PROMPT)
                _pendingPermission.value = next
            }
            else -> {
                pendingPermissionQueue.addFirst(next)
            }
        }
    }
}

fun BrowserViewModel.answerPendingPermission(grant: Boolean, remember: Boolean) {
    val pending = _pendingPermission.value ?: return
    _pendingPermission.value = null
    if (remember) {
        viewModelScope.launch {
            sitePermissionStore.remember(pending.origin, pending.permission, grant)
            runCatching { pending.onResult(grant) }
            advancePendingPermissionQueue()
        }
    } else {
        runCatching { pending.onResult(grant) }
        advancePendingPermissionQueue()
    }
}

fun BrowserViewModel.requestExternalAppHandoff(
    request: GeckoSessionRegistry.PendingExternalAppRequest
) {
    val active = _pendingExternalAppPrompt.value
    if (active != null &&
        active.tabId == request.tabId &&
        active.candidate.uriString == request.candidate.uriString
    ) {
        return
    }
    if (pendingExternalAppQueue.any {
            it.tabId == request.tabId && it.candidate.uriString == request.candidate.uriString
        }
    ) {
        return
    }
    if (active == null) {
        BansifyFeedback.event(SoundEvent.PROMPT)
        _pendingExternalAppPrompt.value = request
    } else {
        pendingExternalAppQueue.addLast(request)
    }
}

fun BrowserViewModel.answerPendingExternalAppPrompt(
    openApp: Boolean,
    alwaysOpen: Boolean = false,
    openInBrowserInstead: Boolean = false
) {
    val pending = _pendingExternalAppPrompt.value ?: return
    val next = if (pendingExternalAppQueue.isNotEmpty()) pendingExternalAppQueue.removeFirst() else null
    _pendingExternalAppPrompt.value = next

    if (openApp && alwaysOpen) {
        updateSettings { it.copy(externalAppLinksMode = ExternalAppLinksMode.ALWAYS_OPEN) }
    }
    if (openApp) {
        GeckoSessionRegistry.launchExternalCandidateNow(
            context = getApplication(),
            candidate = pending.candidate,
            onFallbackUrl = { fb ->
                pending.onStayInBrowser?.invoke(fb)
                    ?: GeckoSessionRegistry.loadUrlBypassingExternalApps(pending.tabId, fb)
            },
            onError = { msg -> showSnackbar(msg) }
        )
    } else if (openInBrowserInstead && !pending.stayInBrowserUrl.isNullOrBlank()) {
        pending.onStayInBrowser?.invoke(pending.stayInBrowserUrl)
            ?: GeckoSessionRegistry.loadUrlBypassingExternalApps(
                pending.tabId,
                pending.stayInBrowserUrl
            )
    }
}

fun BrowserViewModel.setSiteNotificationAllowed(origin: String, allowed: Boolean) {
    viewModelScope.launch {
        sitePermissionStore.remember(origin, SitePermission.NOTIFICATIONS, allowed)
    }
}

fun BrowserViewModel.forgetSitePermission(origin: String, permission: SitePermission? = null) {
    viewModelScope.launch {
        if (permission != null) {
            sitePermissionStore.forget(origin, permission)
        } else {
            sitePermissionStore.forget(origin)
        }
    }
}

fun BrowserViewModel.forgetAllSitePermissions() {
    viewModelScope.launch { sitePermissionStore.forgetAll() }
}
