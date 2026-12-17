/*
 * Bansify GeckoView Website Dark Mode & Optional Force Dark content script.
 *
 * Behavior:
 * 1. When browser Dark Mode is active (`isDark = true`), websites already receive
 *    `prefers-color-scheme: dark` natively from GeckoRuntimeSettings.preferredColorScheme
 *    so dark-capable sites render their own native dark theme.
 * 2. Only when BOTH `isDark` and `forceDark` are true, light-only pages (whose
 *    background luminance indicates a light theme) receive an adaptive dark filter
 *    with media/image counter-inversion. Already-dark pages are left untouched.
 */
(function () {
  "use strict";

  const STYLE_ID = "__bansify_force_dark__";
  const SCHEME_META_ID = "__bansify_color_scheme_meta__";
  let isDarkMode = false;
  let forceDarkEnabled = false;
  let settleTimer = null;

  function parseRgb(colorStr) {
    if (!colorStr || typeof colorStr !== "string") return null;
    const m = colorStr.match(/rgba?\(\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)(?:\s*,\s*([0-9.]+))?\s*\)/i);
    if (!m) return null;
    const r = Number(m[1]);
    const g = Number(m[2]);
    const b = Number(m[3]);
    const a = m[4] !== undefined ? Number(m[4]) : 1;
    if (!Number.isFinite(a) || a <= 0.05) return null;
    return { r, g, b, a };
  }

  function isAlreadyDarkPage() {
    try {
      const root = document.documentElement;
      const body = document.body;
      const candidates = [body, root];
      for (let i = 0; i < candidates.length; i++) {
        const el = candidates[i];
        if (!el || typeof window.getComputedStyle !== "function") continue;
        const bg = parseRgb(window.getComputedStyle(el).backgroundColor);
        if (bg) {
          const luminance = (0.2126 * bg.r + 0.7152 * bg.g + 0.0722 * bg.b) / 255;
          if (luminance < 0.42) {
            return true;
          }
          // Found an opaque light background; page is light.
          return false;
        }
      }
      // If background is transparent and author explicitly declared dark color-scheme meta,
      // Gecko's dark canvas already makes it dark.
      const meta = document.querySelector('meta[name="color-scheme"]');
      if (meta && !meta.id) {
        const content = String(meta.getAttribute("content") || "").toLowerCase();
        if (content.includes("dark") && !content.startsWith("light")) {
          return true;
        }
      }
    } catch (_) {}
    return false;
  }

  function removeForceDarkStyle() {
    try {
      const existing = document.getElementById(STYLE_ID);
      if (existing && existing.parentNode) {
        existing.parentNode.removeChild(existing);
      }
    } catch (_) {}
  }

  function syncColorSchemeHint(enableDarkHint) {
    try {
      const head = document.head || document.documentElement;
      if (!head) return;
      const existingMeta = document.getElementById(SCHEME_META_ID);
      if (!enableDarkHint) {
        if (existingMeta && existingMeta.parentNode) {
          existingMeta.parentNode.removeChild(existingMeta);
        }
        return;
      }
      const authorMeta = document.querySelector('meta[name="color-scheme"]:not(#' + SCHEME_META_ID + ')');
      if (authorMeta) {
        if (existingMeta && existingMeta.parentNode) {
          existingMeta.parentNode.removeChild(existingMeta);
        }
        return;
      }
      if (!existingMeta) {
        const meta = document.createElement("meta");
        meta.id = SCHEME_META_ID;
        meta.setAttribute("name", "color-scheme");
        meta.setAttribute("content", "dark light");
        head.appendChild(meta);
      }
    } catch (_) {}
  }

  function applyForceDarkState(darkActive, forceActive) {
    isDarkMode = Boolean(darkActive);
    forceDarkEnabled = Boolean(forceActive);

    syncColorSchemeHint(isDarkMode);

    if (!isDarkMode || !forceDarkEnabled) {
      removeForceDarkStyle();
      return;
    }

    if (isAlreadyDarkPage()) {
      removeForceDarkStyle();
      return;
    }

    try {
      const cssText =
        "html { filter: invert(0.92) hue-rotate(180deg) !important; background-color: #121212 !important; color-scheme: dark !important; }\n" +
        "img, video, picture, canvas, iframe, embed, object, svg:not(svg svg), [style*=\"background-image\"] { filter: invert(1) hue-rotate(180deg) !important; }\n" +
        "picture > img, svg image, video img, [style*=\"background-image\"] img, [style*=\"background-image\"] video, [style*=\"background-image\"] svg { filter: none !important; }";

      let style = document.getElementById(STYLE_ID);
      if (style) {
        if (style.textContent !== cssText) {
          style.textContent = cssText;
        }
        return;
      }
      const parent = document.head || document.documentElement;
      if (!parent) return;
      style = document.createElement("style");
      style.id = STYLE_ID;
      style.textContent = cssText;
      parent.appendChild(style);
    } catch (_) {}
  }

  function scheduleReevaluate() {
    if (settleTimer) clearTimeout(settleTimer);
    settleTimer = setTimeout(function () {
      applyForceDarkState(isDarkMode, forceDarkEnabled);
    }, 220);
  }

  try {
    browser.runtime.onMessage.addListener((msg) => {
      if (msg && msg.type === "apply_dark_mode") {
        applyForceDarkState(Boolean(msg.isDark), Boolean(msg.forceDark));
      }
    });
  } catch (_) {}

  try {
    browser.runtime
      .sendMessage({ type: "get_dark_mode_state" })
      .then((res) => {
        if (res && typeof res === "object") {
          applyForceDarkState(Boolean(res.isDark), Boolean(res.forceDark));
        }
      })
      .catch(() => {});
  } catch (_) {}

  if (document.readyState === "loading") {
    document.addEventListener(
      "DOMContentLoaded",
      function () {
        applyForceDarkState(isDarkMode, forceDarkEnabled);
        scheduleReevaluate();
      },
      { once: true }
    );
  }
  window.addEventListener(
    "load",
    function () {
      applyForceDarkState(isDarkMode, forceDarkEnabled);
      scheduleReevaluate();
    },
    { once: true }
  );
})();
