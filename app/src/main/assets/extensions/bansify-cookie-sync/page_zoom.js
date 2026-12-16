/*
 * Bansify GeckoView Live Page Zoom content script.
 * Applies user-selected zoom (50% - 200%) smoothly via standard CSS :root zoom
 * (natively supported in Gecko 126+ / GeckoView 133) with live updates across all tabs.
 */
(function () {
  "use strict";

  const STYLE_ID = "__bansify_page_zoom__";
  let currentZoomPercent = 100;

  function applyZoom(percent) {
    const numeric = Number(percent);
    const clamped = Number.isFinite(numeric)
      ? Math.max(50, Math.min(200, Math.round(numeric)))
      : 100;
    currentZoomPercent = clamped;

    try {
      const existing = document.getElementById(STYLE_ID);
      if (clamped === 100) {
        if (existing && existing.parentNode) {
          existing.parentNode.removeChild(existing);
        }
        return;
      }

      const factor = (clamped / 100).toFixed(2);
      const cssText = ":root { zoom: " + factor + " !important; }";
      if (existing) {
        if (existing.textContent !== cssText) {
          existing.textContent = cssText;
        }
        return;
      }

      const parent = document.head || document.documentElement;
      if (!parent) return;
      const style = document.createElement("style");
      style.id = STYLE_ID;
      style.textContent = cssText;
      parent.appendChild(style);
    } catch (_) {}
  }

  try {
    browser.runtime.onMessage.addListener((msg) => {
      if (msg && msg.type === "apply_page_zoom") {
        applyZoom(msg.zoomPercent);
      }
    });
  } catch (_) {}

  try {
    browser.runtime
      .sendMessage({ type: "get_zoom_percent" })
      .then((res) => {
        if (res && typeof res.zoomPercent === "number") {
          applyZoom(res.zoomPercent);
        }
      })
      .catch(() => {});
  } catch (_) {}

  if (document.readyState === "loading") {
    document.addEventListener(
      "DOMContentLoaded",
      function () {
        if (currentZoomPercent !== 100) {
          applyZoom(currentZoomPercent);
        }
      },
      { once: true }
    );
  }
})();
