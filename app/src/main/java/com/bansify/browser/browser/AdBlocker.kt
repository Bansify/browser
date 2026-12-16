package com.bansify.browser.browser

import android.content.Context
import android.webkit.WebResourceResponse
import com.bansify.browser.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.ByteArrayInputStream
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

/**
 * Host-based ad and tracker blocker.
 *
 * The list ships with the app (`res/raw/adblock_hosts.txt`) so blocking works offline and
 * nothing about the pages you open leaves the device. It is a curated starter list of
 * well-known ad, analytics and tracker hosts — not a full EasyList replacement — and every
 * entry is matched on the host name only, so a CDN that also serves site assets is never
 * touched.
 *
 * A request is blocked when its host equals an entry or is a subdomain of one. Main-frame
 * requests are never blocked: the page the user asked for always loads.
 */
class AdBlocker(private val context: Context) {

    companion object {
        @Volatile
        private var sharedHosts: Set<String> = emptySet()
        private val sharedLoadLock = Any()

        private val blocked = AtomicLong(0)
        private val savedBytes = AtomicLong(0)

        private val _blockedCountFlow = MutableStateFlow(0L)
        val blockedCountFlow: StateFlow<Long> = _blockedCountFlow.asStateFlow()

        private val _bytesSavedFlow = MutableStateFlow(0L)
        val bytesSavedFlow: StateFlow<Long> = _bytesSavedFlow.asStateFlow()

        /** Requests blocked since the app started, across every tab. */
        fun blockedCount(): Long = blocked.get()

        /** Estimated network bytes saved by blocking ads & trackers. */
        fun bytesSaved(): Long = savedBytes.get()

        fun resetBlockedCount() {
            blocked.set(0)
            savedBytes.set(0)
            _blockedCountFlow.value = 0L
            _bytesSavedFlow.value = 0L
        }

        fun formatSavedData(bytes: Long): String {
            if (bytes <= 0L) return "0 KB"
            val kb = bytes / 1024.0
            if (kb < 1024.0) {
                return "${kb.toLong().coerceAtLeast(1L)} KB"
            }
            val mb = kb / 1024.0
            if (mb < 1024.0) {
                return if (mb >= 100.0) {
                    String.format(Locale.US, "%.0f MB", mb)
                } else {
                    String.format(Locale.US, "%.1f MB", mb)
                }
            }
            val gb = mb / 1024.0
            return String.format(Locale.US, "%.2f GB", gb)
        }

        private fun estimateBlockedResourceBytes(url: String): Long {
            val lower = url.lowercase(Locale.US)
            return when {
                lower.contains(".mp4") || lower.contains(".webm") || lower.contains(".m3u8") ||
                    lower.contains("vast") || lower.contains("video") -> 220L * 1024L
                lower.contains(".jpg") || lower.contains(".jpeg") || lower.contains(".png") ||
                    lower.contains(".webp") || lower.contains(".gif") -> 68L * 1024L
                lower.contains(".js") || lower.contains("gpt") || lower.contains("gtag") ||
                    lower.contains("analytics") || lower.contains("fbevents") ||
                    lower.contains("pagead") -> 52L * 1024L
                lower.contains(".html") || lower.contains("banner") || lower.contains("frame") ||
                    lower.contains("creative") -> 42L * 1024L
                else -> 18L * 1024L
            }
        }

        /**
         * Pure host matcher supporting exact hosts, subdomains, wildcard rules (`*.example.com`),
         * and per-site allowlist overrides.
         */
        fun matchHost(
            host: String?,
            blockedHosts: Set<String>,
            allowlistedHosts: Set<String> = emptySet()
        ): Boolean {
            if (host.isNullOrBlank() || blockedHosts.isEmpty()) return false
            val normalized = host.lowercase(Locale.US).trim().trimEnd('.')
            if (normalized.isEmpty()) return false
            if (allowlistedHosts.any { allowed ->
                    val cleanAllowed = allowed.lowercase(Locale.US).trim().trimEnd('.')
                    cleanAllowed.isNotEmpty() &&
                        (normalized == cleanAllowed || normalized.endsWith(".$cleanAllowed"))
                }
            ) {
                return false
            }
            var candidate = normalized
            while (true) {
                if (blockedHosts.contains(candidate) || blockedHosts.contains("*.$candidate")) {
                    return true
                }
                val dot = candidate.indexOf('.')
                if (dot < 0 || dot == candidate.length - 1) return false
                candidate = candidate.substring(dot + 1)
            }
        }

        private val YOUTUBE_AD_PATH_MARKERS = listOf(
            "/api/stats/ads",
            "/pagead/",
            "/ptracking",
            "/get_midroll_info",
            "/ad_data_204",
            "/youtubei/v1/player/ad_break",
            "&adformat=",
            "?adformat=",
            "&ad_type=",
            "?ad_type=",
            "/pcs/activeview",
            "/gampad/ads"
        )

        /**
         * Returns true when a subresource URL is a YouTube / Google Video ad beacon, VAST payload,
         * or midroll metadata endpoint. Main video streams (`googlevideo.com/videoplayback` without
         * ad markers) and main-frame navigations are never matched.
         */
        fun isYouTubeOrVideoAdSubresource(url: String, host: String, isForMainFrame: Boolean): Boolean {
            if (isForMainFrame) return false
            val lowerHost = host.lowercase(Locale.US)
            val lowerUrl = url.lowercase(Locale.US)
            if (lowerHost == "imasdk.googleapis.com" ||
                lowerHost.endsWith(".doubleclick.net") ||
                lowerHost == "googleads.g.doubleclick.net" ||
                lowerHost == "pagead2.googlesyndication.com" ||
                lowerHost == "adservice.google.com" ||
                lowerHost == "s0.2mdn.net" ||
                lowerHost == "static.doubleclick.net"
            ) {
                return true
            }
            val isYouTubeFamily = lowerHost == "youtube.com" ||
                lowerHost.endsWith(".youtube.com") ||
                lowerHost.endsWith(".googlevideo.com") ||
                lowerHost.endsWith(".ytimg.com")
            if (!isYouTubeFamily) return false
            // Never block non-ad googlevideo.com/videoplayback media chunks
            if (lowerHost.endsWith(".googlevideo.com") &&
                lowerUrl.contains("/videoplayback") &&
                !lowerUrl.contains("ctier=l") &&
                !lowerUrl.contains("&oad=") &&
                !lowerUrl.contains("&adformat=")
            ) {
                return false
            }
            return YOUTUBE_AD_PATH_MARKERS.any { marker -> lowerUrl.contains(marker) }
        }

        /**
         * Cosmetic CSS + YouTube DOM Ad-Skipper script injected into pages when AdBlocker is active.
         * - Hides YouTube mobile (`m.youtube.com`) and desktop (`www.youtube.com`) ad slots,
         *   companion banners, masthead ads, and promoted feed cards.
         * - Automatically clicks "Skip Ad" buttons and fast-forwards unskippable video ad breaks
         *   while preserving the user's normal video mute/playback state.
         */
        val YOUTUBE_AND_COSMETIC_ADBLOCK_JS: String = """
            (function() {
                if (window.__bansifyAdShieldActive) return;
                window.__bansifyAdShieldActive = true;
                try {
                    var styleId = '__bansify_adblock_css__';
                    if (!document.getElementById(styleId)) {
                        var style = document.createElement('style');
                        style.id = styleId;
                        style.textContent = [
                            'ytd-ad-slot-renderer, ytd-in-feed-ad-layout-renderer, ytd-banner-promo-renderer,',
                            'ytd-promoted-sparkles-web-renderer, ytd-promoted-video-renderer, ytd-compact-promoted-video-renderer,',
                            'ytd-display-ad-renderer, ytd-statement-banner-renderer, ytd-masthead-ad-v3-renderer,',
                            'ytm-promoted-sparkles-web-renderer, ytm-companion-ad-renderer, ytm-promoted-video-renderer,',
                            'ytm-in-feed-ad-layout-renderer, ytm-ad-slot-renderer, .ytp-ad-overlay-container,',
                            '.ytp-ad-message-container, .ytp-ad-image-overlay, .ytp-ad-text-overlay,',
                            '#masthead-ad, #player-ads, #panels > ytd-engagement-panel-section-list-renderer[target-id="engagement-panel-ads"],',
                            'ins.adsbygoogle, [id^="google_ads_iframe_"], [data-ad-client], .ad-showing > .ytp-ad-module {',
                            '  display: none !important; visibility: hidden !important; height: 0 !important; min-height: 0 !important; pointer-events: none !important;',
                            '}'
                        ].join('\n');
                        (document.head || document.documentElement).appendChild(style);
                    }
                } catch (_) {}

                var host = (location.hostname || '').toLowerCase();
                if (host === 'youtube.com' || host.endsWith('.youtube.com')) {
                    var wasMutedBeforeAd = null;
                    var savedPlaybackRate = 1;
                    var lastRunMs = 0;
                    var pendingTimer = null;
                    var observedPlayer = null;
                    var playerObserver = null;
                    var skipSelectors = [
                        '.ytp-ad-skip-button',
                        '.ytp-ad-skip-button-modern',
                        '.ytp-skip-ad-button',
                        '.ytp-ad-skip-button-slot button',
                        'button.ytp-ad-overlay-close-button'
                    ];

                    function attachPlayerObserver(player) {
                        if (!player || player === observedPlayer) return;
                        try {
                            if (playerObserver) playerObserver.disconnect();
                            observedPlayer = player;
                            playerObserver = new MutationObserver(scheduleCheck);
                            playerObserver.observe(player, {
                                attributes: true,
                                attributeFilter: ['class'],
                                childList: true,
                                subtree: true
                            });
                        } catch (_) {}
                    }

                    function handleYouTubeAds() {
                        if (document.hidden) return false;
                        lastRunMs = Date.now();
                        try {
                            var player = document.getElementById('movie_player') || document.querySelector('.html5-video-player');
                            if (player) attachPlayerObserver(player);
                            var isAdShowing = !!(player && (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting')));
                            if (isAdShowing) {
                                for (var i = 0; i < skipSelectors.length; i++) {
                                    var btn = player.querySelector(skipSelectors[i]) || document.querySelector(skipSelectors[i]);
                                    if (btn && typeof btn.click === 'function') {
                                        btn.click();
                                    }
                                }
                            }
                            var video = (player && player.querySelector('video.html5-main-video')) || document.querySelector('video.html5-main-video') || document.querySelector('video');
                            if (isAdShowing && video) {
                                if (wasMutedBeforeAd === null) {
                                    wasMutedBeforeAd = video.muted;
                                    savedPlaybackRate = video.playbackRate || 1;
                                }
                                video.muted = true;
                                if (isFinite(video.duration) && video.duration > 0.5 && video.currentTime < video.duration - 0.15) {
                                    video.currentTime = video.duration;
                                } else {
                                    video.playbackRate = 16;
                                }
                                return true;
                            } else if (!isAdShowing && video && wasMutedBeforeAd !== null) {
                                video.muted = wasMutedBeforeAd;
                                video.playbackRate = savedPlaybackRate;
                                wasMutedBeforeAd = null;
                            }
                        } catch (_) {}
                        return false;
                    }

                    function scheduleCheck() {
                        if (document.hidden || pendingTimer !== null) return;
                        var elapsed = Date.now() - lastRunMs;
                        var wait = elapsed >= 120 ? 0 : (120 - elapsed);
                        pendingTimer = setTimeout(function() {
                            pendingTimer = null;
                            handleYouTubeAds();
                        }, wait);
                    }

                    function adaptiveTick() {
                        var adActive = handleYouTubeAds();
                        setTimeout(adaptiveTick, document.hidden ? 2000 : (adActive ? 250 : 1000));
                    }

                    document.addEventListener('visibilitychange', function() {
                        if (!document.hidden) scheduleCheck();
                    });
                    adaptiveTick();
                }
            })();
        """.trimIndent()
        private val PROTECTED_SSO_EXACT_HOSTS = setOf(
            "accounts.youtube.com",
            "ogs.google.com",
            "apis.google.com",
            "myaccount.google.com",
            "gstatic.com",
            "googleusercontent.com",
            "accounts.bansify.com",
            "login.live.com",
            "login.microsoftonline.com",
            "appleid.apple.com"
        )

        /**
         * Returns true for Google / SSO / Identity origins and asset hosts that must never have
         * subresource scripts, cookies, or iframes blocked so Sign in with Google and OAuth never
         * trip "Cookie settings" / CookieMismatch checks.
         */
        fun isProtectedSsoHost(host: String?): Boolean {
            if (host.isNullOrBlank()) return false
            val normalized = host.lowercase(Locale.US).trim().trimEnd('.')
            if (normalized.startsWith("accounts.google.")) return true
            return PROTECTED_SSO_EXACT_HOSTS.any { sso ->
                normalized == sso || normalized.endsWith(".$sso")
            }
        }
    }

    private fun ensureLoaded(): Set<String> {
        val cached = sharedHosts
        if (cached.isNotEmpty()) return cached
        synchronized(sharedLoadLock) {
            val again = sharedHosts
            if (again.isNotEmpty()) return again
            val loaded = runCatching {
                context.resources.openRawResource(R.raw.adblock_hosts).bufferedReader().useLines { lines ->
                    lines.map { it.trim().lowercase().removePrefix("*.") }
                        .filter { it.isNotEmpty() && !it.startsWith("#") }
                        .toSet()
                }
            }.getOrDefault(emptySet())
            sharedHosts = loaded
            return loaded
        }
    }

    fun isBlockedHost(
        host: String?,
        allowlistedHosts: Set<String> = emptySet()
    ): Boolean = matchHost(host, ensureLoaded(), allowlistedHosts)

    fun shouldBlock(
        url: String,
        isForMainFrame: Boolean,
        allowlistedHosts: Set<String> = emptySet(),
        pageHost: String? = null
    ): Boolean {
        // Rule 8: The ad blocker never blocks the main frame.
        if (isForMainFrame) return false
        val host = runCatching { android.net.Uri.parse(url).host }.getOrNull() ?: return false
        if (isProtectedSsoHost(host) || isProtectedSsoHost(pageHost)) {
            return false
        }
        if (allowlistedHosts.isNotEmpty()) {
            if (!pageHost.isNullOrBlank() && isHostInAllowlist(pageHost, allowlistedHosts)) {
                return false
            }
            if (isHostInAllowlist(host, allowlistedHosts)) {
                return false
            }
        }
        val blockedNow = isBlockedHost(host, allowlistedHosts) ||
            isYouTubeOrVideoAdSubresource(url, host, isForMainFrame)
        if (blockedNow) {
            val newCount = blocked.incrementAndGet()
            val addedBytes = estimateBlockedResourceBytes(url)
            val newBytes = savedBytes.addAndGet(addedBytes)
            _blockedCountFlow.update { newCount }
            _bytesSavedFlow.update { newBytes }
        }
        return blockedNow
    }

    private fun isHostInAllowlist(host: String, allowlistedHosts: Set<String>): Boolean {
        val normalized = host.lowercase(Locale.US).trim().trimEnd('.')
        if (normalized.isEmpty()) return false
        return allowlistedHosts.any { allowed ->
            val cleanAllowed = allowed.lowercase(Locale.US).trim().trimEnd('.')
            cleanAllowed.isNotEmpty() &&
                (normalized == cleanAllowed || normalized.endsWith(".$cleanAllowed"))
        }
    }

    /** Empty 200 that stops the request without an error dialog on the page. */
    fun emptyResponse(): WebResourceResponse =
        WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
}
