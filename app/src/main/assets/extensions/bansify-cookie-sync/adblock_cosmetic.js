/*
 * Bansify GeckoView Cosmetic & YouTube Ad-Shield content script.
 * Queries the background extension for user AdBlocker enabled state and allowlist
 * so GeckoView enjoys the same cosmetic ad hiding & throttled YouTube ad skipping as WebView.
 */
(function () {
  "use strict";
  if (window.__bansifyAdShieldActive) return;

  function isHostAllowlisted(host, allowlist) {
    if (!host || !Array.isArray(allowlist) || allowlist.length === 0) return false;
    const cleanHost = String(host).toLowerCase().replace(/\.$/, "");
    for (let i = 0; i < allowlist.length; i++) {
      const allowed = String(allowlist[i] || "").toLowerCase().trim().replace(/\.$/, "");
      if (!allowed) continue;
      if (cleanHost === allowed || cleanHost.endsWith("." + allowed)) {
        return true;
      }
    }
    return false;
  }

  function activateShield() {
    if (window.__bansifyAdShieldActive) return;
    window.__bansifyAdShieldActive = true;
    try {
      const styleId = "__bansify_adblock_css__";
      if (!document.getElementById(styleId)) {
        const style = document.createElement("style");
        style.id = styleId;
        style.textContent = [
          "ytd-ad-slot-renderer, ytd-in-feed-ad-layout-renderer, ytd-banner-promo-renderer,",
          "ytd-promoted-sparkles-web-renderer, ytd-promoted-video-renderer, ytd-compact-promoted-video-renderer,",
          "ytd-display-ad-renderer, ytd-statement-banner-renderer, ytd-masthead-ad-v3-renderer,",
          "ytm-promoted-sparkles-web-renderer, ytm-companion-ad-renderer, ytm-promoted-video-renderer,",
          "ytm-in-feed-ad-layout-renderer, ytm-ad-slot-renderer, .ytp-ad-overlay-container,",
          ".ytp-ad-message-container, .ytp-ad-image-overlay, .ytp-ad-text-overlay,",
          "#masthead-ad, #player-ads, #panels > ytd-engagement-panel-section-list-renderer[target-id=\"engagement-panel-ads\"],",
          "ins.adsbygoogle, [id^=\"google_ads_iframe_\"], [data-ad-client], .ad-showing > .ytp-ad-module {",
          "  display: none !important; visibility: hidden !important; height: 0 !important; min-height: 0 !important; pointer-events: none !important;",
          "}"
        ].join("\n");
        (document.head || document.documentElement).appendChild(style);
      }
    } catch (_) {}

    const host = (location.hostname || "").toLowerCase();
    if (host === "youtube.com" || host.endsWith(".youtube.com")) {
      let wasMutedBeforeAd = null;
      let savedPlaybackRate = 1;
      let lastRunMs = 0;
      let pendingTimer = null;
      let observedPlayer = null;
      let playerObserver = null;
      const skipSelectors = [
        ".ytp-ad-skip-button",
        ".ytp-ad-skip-button-modern",
        ".ytp-skip-ad-button",
        ".ytp-ad-skip-button-slot button",
        "button.ytp-ad-overlay-close-button"
      ];

      function attachPlayerObserver(player) {
        if (!player || player === observedPlayer) return;
        try {
          if (playerObserver) playerObserver.disconnect();
          observedPlayer = player;
          playerObserver = new MutationObserver(scheduleCheck);
          playerObserver.observe(player, {
            attributes: true,
            attributeFilter: ["class"],
            childList: true,
            subtree: true
          });
        } catch (_) {}
      }

      function handleYouTubeAds() {
        if (document.hidden) return false;
        lastRunMs = Date.now();
        try {
          const player = document.getElementById("movie_player") || document.querySelector(".html5-video-player");
          if (player) attachPlayerObserver(player);
          const isAdShowing = !!(player && (player.classList.contains("ad-showing") || player.classList.contains("ad-interrupting")));
          if (isAdShowing) {
            for (let i = 0; i < skipSelectors.length; i++) {
              const btn = player.querySelector(skipSelectors[i]) || document.querySelector(skipSelectors[i]);
              if (btn && typeof btn.click === "function") {
                btn.click();
              }
            }
          }
          const video =
            (player && player.querySelector("video.html5-main-video")) ||
            document.querySelector("video.html5-main-video") ||
            document.querySelector("video");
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
        const elapsed = Date.now() - lastRunMs;
        const wait = elapsed >= 120 ? 0 : 120 - elapsed;
        pendingTimer = setTimeout(function () {
          pendingTimer = null;
          handleYouTubeAds();
        }, wait);
      }

      function adaptiveTick() {
        const adActive = handleYouTubeAds();
        setTimeout(adaptiveTick, document.hidden ? 2000 : adActive ? 250 : 1000);
      }

      document.addEventListener("visibilitychange", function () {
        if (!document.hidden) scheduleCheck();
      });
      adaptiveTick();
    }
  }

  try {
    browser.runtime
      .sendMessage({ type: "get_adblock_config" })
      .then((cfg) => {
        if (!cfg || cfg.enabled === false) return;
        if (isHostAllowlisted(location.hostname, cfg.allowlist)) return;
        activateShield();
      })
      .catch(() => {});
  } catch (_) {}
})();
