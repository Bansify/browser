/*
 * Bansify GeckoView Force Dark content script (runs in all frames).
 *
 * Behavior:
 * 1. Native dark-mode detection (`prefers-color-scheme: dark`) is enforced cleanly by
 *    GeckoRuntimeSettings.preferredColorScheme + browserSettings.overrideContentColorScheme.
 *    When `forceDark` is OFF, this script removes all synthetic Force Dark styles/attributes so
 *    sites render cleanly using their native light or dark CSS without dark-text-on-dark-canvas bugs.
 * 2. When BOTH `isDark` and `forceDark` are true:
 *    - Mode "root": Light pages and subframes inside non-inverted parents receive a clean root
 *      luminance inversion (`#ffffff` pre-invert canvas -> `#141414` dark surface), preserving
 *      natural photos/videos/canvases/leaf photo boxes without flipping gradients, container blocks,
 *      iframes, or monochrome UI SVG icons back to white.
 *    - Mode "selective": Mixed or natively dark pages that still render bright white cards, modals,
 *      tables, or inputs keep their dark theme intact while stubborn light surfaces and dark text
 *      inside them are selectively darkened and observed for dynamic DOM updates.
 */
(function () {
  "use strict";

  const STYLE_ID = "__bansify_force_dark__";
  const SCHEME_META_ID = "__bansify_color_scheme_meta__";
  const ATTR_ROOT_MODE = "data-bansify-fd";
  const ATTR_PHOTO_BG = "data-bansify-photo-bg";
  const ATTR_FD_BG = "data-bansify-fd-bg";
  const ATTR_FD_FG = "data-bansify-fd-fg";
  const ATTR_FD_INPUT = "data-bansify-fd-input";
  const ATTR_FD_NOGRAD = "data-bansify-fd-nograd";

  const IS_TOP = (function () {
    try {
      return window === window.top;
    } catch (_) {
      return false;
    }
  })();

  let isDarkMode = false;
  let forceDarkEnabled = false;
  let topFrameMode = "unknown";
  let currentAppliedMode = "off";
  let settleTimer = null;
  let mutationTimer = null;
  let observer = null;

  function parseRgb(colorStr) {
    if (!colorStr || typeof colorStr !== "string") return null;
    let m = colorStr.match(
      /rgba?\(\s*([\d.]+)\s*,\s*([\d.]+)\s*,\s*([\d.]+)(?:\s*,\s*([\d.]+%?))?\s*\)/i
    );
    if (!m) {
      m = colorStr.match(
        /rgba?\(\s*([\d.]+)\s+([\d.]+)\s+([\d.]+)(?:\s*\/\s*([\d.]+%?))?\s*\)/i
      );
    }
    if (!m) return null;
    const r = Number(m[1]);
    const g = Number(m[2]);
    const b = Number(m[3]);
    let a = 1;
    if (m[4] !== undefined) {
      a = m[4].endsWith("%") ? Number(m[4].slice(0, -1)) / 100 : Number(m[4]);
    }
    if (!Number.isFinite(a) || a <= 0.08) return null;
    return { r, g, b, a };
  }

  function luminanceOf(rgb) {
    return (0.2126 * rgb.r + 0.7152 * rgb.g + 0.0722 * rgb.b) / 255;
  }

  function getTopFrameModeSync() {
    if (IS_TOP) return currentAppliedMode;
    try {
      const topAttr = window.top.document.documentElement.getAttribute(ATTR_ROOT_MODE);
      if (topAttr) return topAttr;
    } catch (_) {}
    return topFrameMode || "unknown";
  }

  function reportTopModeIfNeeded(mode) {
    if (!IS_TOP) return;
    try {
      const p = browser.runtime.sendMessage({
        type: "report_top_frame_mode",
        mode: mode
      });
      if (p && typeof p.catch === "function") p.catch(() => {});
    } catch (_) {}
  }

  function detectSelfDarkness() {
    try {
      const root = document.documentElement;
      const body = document.body;
      const vw = window.innerWidth || (root ? root.clientWidth : 0) || 0;
      const vh = window.innerHeight || (root ? root.clientHeight : 0) || 0;

      if (vw > 40 && vh > 40 && typeof document.elementsFromPoint === "function" && body) {
        const points = [
          [vw * 0.5, vh * 0.25],
          [vw * 0.5, vh * 0.58],
          [vw * 0.22, vh * 0.45],
          [vw * 0.78, vh * 0.45]
        ];
        let darkSamples = 0;
        let lightSamples = 0;
        for (let p = 0; p < points.length; p++) {
          const stack = document.elementsFromPoint(points[p][0], points[p][1]) || [];
          for (let i = 0; i < stack.length; i++) {
            const el = stack[i];
            if (!el || el.nodeType !== 1) continue;
            const tag = el.tagName;
            if (
              tag === "IMG" ||
              tag === "VIDEO" ||
              tag === "PICTURE" ||
              tag === "CANVAS" ||
              tag === "SVG" ||
              tag === "IFRAME"
            ) {
              continue;
            }
            const style = window.getComputedStyle(el);
            const bg = parseRgb(style.backgroundColor);
            if (bg) {
              if (luminanceOf(bg) < 0.44) {
                darkSamples++;
              } else {
                lightSamples++;
              }
              break;
            }
          }
        }
        if (lightSamples >= 2 || (lightSamples > 0 && darkSamples === 0)) {
          return false;
        }
        if (darkSamples >= 2 && lightSamples === 0) {
          return true;
        }
      }

      const candidates = [body, root];
      for (let i = 0; i < candidates.length; i++) {
        const el = candidates[i];
        if (!el || typeof window.getComputedStyle !== "function") continue;
        const bg = parseRgb(window.getComputedStyle(el).backgroundColor);
        if (bg) {
          return luminanceOf(bg) < 0.44;
        }
      }

      // Transparent root/body: only treat as natively dark if the page actually computed dark text
      // (`color` is bright/light on transparent dark UA canvas) — never assume transparent = dark
      // solely from a meta tag when text is dark.
      if (body && typeof window.getComputedStyle === "function") {
        const fg = parseRgb(window.getComputedStyle(body).color);
        if (fg && luminanceOf(fg) > 0.65) {
          return true;
        }
      }
    } catch (_) {}
    return false;
  }

  function clearTaggedAttributes() {
    try {
      const attrs = [ATTR_PHOTO_BG, ATTR_FD_BG, ATTR_FD_FG, ATTR_FD_INPUT, ATTR_FD_NOGRAD];
      for (let a = 0; a < attrs.length; a++) {
        const attr = attrs[a];
        const nodes = document.querySelectorAll("[" + attr + "]");
        for (let i = 0; i < nodes.length; i++) {
          nodes[i].removeAttribute(attr);
        }
      }
    } catch (_) {}
  }

  function stopObserver() {
    if (observer) {
      try {
        observer.disconnect();
      } catch (_) {}
      observer = null;
    }
    if (mutationTimer) {
      clearTimeout(mutationTimer);
      mutationTimer = null;
    }
  }

  function removeLegacySchemeMeta() {
    try {
      const existingMeta = document.getElementById(SCHEME_META_ID);
      if (existingMeta && existingMeta.parentNode) {
        existingMeta.parentNode.removeChild(existingMeta);
      }
    } catch (_) {}
  }

  function clearForceDark() {
    stopObserver();
    currentAppliedMode = "off";
    try {
      const root = document.documentElement;
      if (root) {
        root.removeAttribute(ATTR_ROOT_MODE);
      }
      const existing = document.getElementById(STYLE_ID);
      if (existing && existing.parentNode) {
        existing.parentNode.removeChild(existing);
      }
    } catch (_) {}
    clearTaggedAttributes();
    removeLegacySchemeMeta();
    reportTopModeIfNeeded("off");
  }

  function upsertStyle(cssText) {
    try {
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

  function markLeafPhotoBackgrounds() {
    try {
      if (!document.body || typeof window.getComputedStyle !== "function") return;
      const inlineUrlNodes = document.querySelectorAll('[style*="url(" i]');
      for (let i = 0; i < inlineUrlNodes.length && i < 400; i++) {
        const el = inlineUrlNodes[i];
        if (!el || el.nodeType !== 1) continue;
        const styleBg = window.getComputedStyle(el).backgroundImage || "";
        if (!styleBg || styleBg === "none") continue;
        const hasUrl = /url\(/i.test(styleBg);
        const hasGradient = /gradient\(/i.test(styleBg);
        const isSvgData = /data:image\/svg\+xml/i.test(styleBg);
        const isLeafMediaBox =
          el.children.length === 0 && (el.textContent || "").trim().length === 0;
        if (hasUrl && !hasGradient && !isSvgData && isLeafMediaBox) {
          const rect = el.getBoundingClientRect();
          if (rect.width >= 24 && rect.height >= 24) {
            el.setAttribute(ATTR_PHOTO_BG, "1");
          }
        }
      }
    } catch (_) {}
  }

  function markLightDescendantText(container) {
    try {
      const descendants = container.querySelectorAll(
        "p, span, div, h1, h2, h3, h4, h5, h6, li, td, th, dt, dd, label, a, strong, b, em, code, pre, small"
      );
      const limit = Math.min(descendants.length, 180);
      for (let i = 0; i < limit; i++) {
        const node = descendants[i];
        if (!node || node.hasAttribute(ATTR_FD_FG)) continue;
        const fg = parseRgb(window.getComputedStyle(node).color);
        if (fg && luminanceOf(fg) < 0.48) {
          node.setAttribute(ATTR_FD_FG, "1");
        }
      }
      const selfFg = parseRgb(window.getComputedStyle(container).color);
      if (selfFg && luminanceOf(selfFg) < 0.48) {
        container.setAttribute(ATTR_FD_FG, "1");
      }
    } catch (_) {}
  }

  function runSelectiveSurfaceDarkening() {
    try {
      const body = document.body;
      if (!body || typeof window.getComputedStyle !== "function") return;

      const inputs = document.querySelectorAll("input, textarea, select");
      for (let i = 0; i < inputs.length && i < 250; i++) {
        const inp = inputs[i];
        if (!inp || inp.type === "hidden" || inp.type === "checkbox" || inp.type === "radio") continue;
        const bg = parseRgb(window.getComputedStyle(inp).backgroundColor);
        if (bg && luminanceOf(bg) > 0.56) {
          inp.setAttribute(ATTR_FD_INPUT, "1");
        }
      }

      const containers = document.querySelectorAll(
        "main, section, article, aside, header, footer, nav, div, form, table, thead, tbody, tr, td, th, ul, ol, dialog, details, pre, blockquote"
      );
      const maxCheck = Math.min(containers.length, 900);
      for (let i = 0; i < maxCheck; i++) {
        const el = containers[i];
        if (!el || el.nodeType !== 1 || el.hasAttribute(ATTR_FD_BG)) continue;
        const style = window.getComputedStyle(el);
        if (style.display === "none" || style.visibility === "hidden") continue;
        const bg = parseRgb(style.backgroundColor);
        const bgImg = style.backgroundImage || "";
        const hasPhotoUrl = /url\(/i.test(bgImg) && !/data:image\/svg\+xml/i.test(bgImg);
        if (hasPhotoUrl) continue;
        const isLightGradient = /gradient\(/i.test(bgImg);
        if (!bg && !isLightGradient) continue;
        if (bg && luminanceOf(bg) <= 0.56) continue;

        const rect = el.getBoundingClientRect();
        const tag = el.tagName;
        const isSemanticBlock =
          tag === "TABLE" ||
          tag === "TR" ||
          tag === "TD" ||
          tag === "TH" ||
          tag === "FORM" ||
          tag === "DIALOG" ||
          tag === "DETAILS" ||
          tag === "PRE" ||
          tag === "MAIN" ||
          tag === "ARTICLE";
        if (!isSemanticBlock && (rect.width < 96 || rect.height < 36)) continue;

        const parentLight =
          el.parentElement && el.parentElement.closest("[" + ATTR_FD_BG + "]") !== null;
        el.setAttribute(ATTR_FD_BG, parentLight ? "elevated" : "surface");
        if (isLightGradient) {
          el.setAttribute(ATTR_FD_NOGRAD, "1");
        }
        markLightDescendantText(el);
      }
    } catch (_) {}
  }

  function ensureObserver() {
    if (observer || !document.documentElement || typeof MutationObserver !== "function") return;
    observer = new MutationObserver(function () {
      if (!isDarkMode || !forceDarkEnabled) return;
      if (mutationTimer) return;
      mutationTimer = setTimeout(function () {
        mutationTimer = null;
        if (!isDarkMode || !forceDarkEnabled) return;
        if (currentAppliedMode === "root" || currentAppliedMode === "iframe-child") {
          markLeafPhotoBackgrounds();
        } else if (currentAppliedMode === "selective") {
          runSelectiveSurfaceDarkening();
        }
      }, 260);
    });
    try {
      observer.observe(document.documentElement, {
        childList: true,
        subtree: true
      });
    } catch (_) {}
  }

  const ROOT_INVERT_CSS =
    'html[' + ATTR_ROOT_MODE + '="root"] {' +
    '  filter: invert(0.92) hue-rotate(180deg) contrast(0.96) !important;' +
    '  background-color: #ffffff !important;' +
    '  color-scheme: light !important;' +
    '  min-height: 100vh !important;' +
    '}\n' +
    'html[' + ATTR_ROOT_MODE + '="root"] img,' +
    'html[' + ATTR_ROOT_MODE + '="root"] video,' +
    'html[' + ATTR_ROOT_MODE + '="root"] picture,' +
    'html[' + ATTR_ROOT_MODE + '="root"] canvas,' +
    'html[' + ATTR_ROOT_MODE + '="root"] embed,' +
    'html[' + ATTR_ROOT_MODE + '="root"] object,' +
    'html[' + ATTR_ROOT_MODE + '="root"] svg:has(image),' +
    'html[' + ATTR_ROOT_MODE + '="root"] [' + ATTR_PHOTO_BG + '="1"] {' +
    '  filter: invert(1) hue-rotate(180deg) !important;' +
    '}\n' +
    'html[' + ATTR_ROOT_MODE + '="root"] picture > img,' +
    'html[' + ATTR_ROOT_MODE + '="root"] video img,' +
    'html[' + ATTR_ROOT_MODE + '="root"] svg image,' +
    'html[' + ATTR_ROOT_MODE + '="root"] [' + ATTR_PHOTO_BG + '="1"] img,' +
    'html[' + ATTR_ROOT_MODE + '="root"] [' + ATTR_PHOTO_BG + '="1"] video,' +
    'html[' + ATTR_ROOT_MODE + '="root"] [' + ATTR_PHOTO_BG + '="1"] svg:has(image) {' +
    '  filter: none !important;' +
    '}';

  const IFRAME_CHILD_CSS =
    'html[' + ATTR_ROOT_MODE + '="iframe-child"] img,' +
    'html[' + ATTR_ROOT_MODE + '="iframe-child"] video,' +
    'html[' + ATTR_ROOT_MODE + '="iframe-child"] picture,' +
    'html[' + ATTR_ROOT_MODE + '="iframe-child"] canvas,' +
    'html[' + ATTR_ROOT_MODE + '="iframe-child"] embed,' +
    'html[' + ATTR_ROOT_MODE + '="iframe-child"] object,' +
    'html[' + ATTR_ROOT_MODE + '="iframe-child"] svg:has(image),' +
    'html[' + ATTR_ROOT_MODE + '="iframe-child"] [' + ATTR_PHOTO_BG + '="1"] {' +
    '  filter: invert(1) hue-rotate(180deg) !important;' +
    '}\n' +
    'html[' + ATTR_ROOT_MODE + '="iframe-counter"] {' +
    '  filter: invert(1) hue-rotate(180deg) !important;' +
    '  background-color: transparent !important;' +
    '}';

  const SELECTIVE_CSS =
    'html[' + ATTR_ROOT_MODE + '="selective"] [' + ATTR_FD_BG + '="surface"] {' +
    '  background-color: #19191f !important;' +
    '  border-color: #32323d !important;' +
    '}\n' +
    'html[' + ATTR_ROOT_MODE + '="selective"] [' + ATTR_FD_BG + '="elevated"] {' +
    '  background-color: #23232b !important;' +
    '  border-color: #3c3c48 !important;' +
    '}\n' +
    'html[' + ATTR_ROOT_MODE + '="selective"] [' + ATTR_FD_NOGRAD + '="1"] {' +
    '  background-image: none !important;' +
    '}\n' +
    'html[' + ATTR_ROOT_MODE + '="selective"] [' + ATTR_FD_FG + '="1"] {' +
    '  color: #e8e8ef !important;' +
    '}\n' +
    'html[' + ATTR_ROOT_MODE + '="selective"] a[' + ATTR_FD_FG + '="1"] {' +
    '  color: #8ab4f8 !important;' +
    '}\n' +
    'html[' + ATTR_ROOT_MODE + '="selective"] [' + ATTR_FD_INPUT + '="1"] {' +
    '  background-color: #202028 !important;' +
    '  color: #f1f1f6 !important;' +
    '  border-color: #444452 !important;' +
    '}';

  function applyForceDarkState(darkActive, forceActive) {
    isDarkMode = Boolean(darkActive);
    forceDarkEnabled = Boolean(forceActive);
    removeLegacySchemeMeta();

    if (!isDarkMode || !forceDarkEnabled) {
      clearForceDark();
      return;
    }

    const root = document.documentElement;
    if (!root) return;

    if (!IS_TOP) {
      const parentMode = getTopFrameModeSync();
      if (parentMode === "root") {
        // Parent frame already inverted everything; do NOT re-invert this iframe unless the
        // iframe itself is natively dark.
        const selfDark = detectSelfDarkness();
        const mode = selfDark ? "iframe-counter" : "iframe-child";
        if (currentAppliedMode !== mode) {
          clearTaggedAttributes();
        }
        currentAppliedMode = mode;
        root.setAttribute(ATTR_ROOT_MODE, mode);
        upsertStyle(IFRAME_CHILD_CSS);
        if (!selfDark) {
          markLeafPhotoBackgrounds();
        }
        ensureObserver();
        return;
      }
      // Parent did NOT apply root inversion (it was "selective" or "off"):
      // darken light subframes directly via root invert, or selectively darken mixed ones.
      const selfDark = detectSelfDarkness();
      if (!selfDark) {
        if (currentAppliedMode !== "root") clearTaggedAttributes();
        currentAppliedMode = "root";
        root.setAttribute(ATTR_ROOT_MODE, "root");
        upsertStyle(ROOT_INVERT_CSS);
        markLeafPhotoBackgrounds();
      } else {
        if (currentAppliedMode !== "selective") clearTaggedAttributes();
        currentAppliedMode = "selective";
        root.setAttribute(ATTR_ROOT_MODE, "selective");
        upsertStyle(SELECTIVE_CSS);
        runSelectiveSurfaceDarkening();
      }
      ensureObserver();
      return;
    }

    const alreadyDark = detectSelfDarkness();
    if (!alreadyDark) {
      if (currentAppliedMode !== "root") {
        clearTaggedAttributes();
      }
      currentAppliedMode = "root";
      root.setAttribute(ATTR_ROOT_MODE, "root");
      upsertStyle(ROOT_INVERT_CSS);
      markLeafPhotoBackgrounds();
      reportTopModeIfNeeded("root");
    } else {
      if (currentAppliedMode !== "selective") {
        clearTaggedAttributes();
      }
      currentAppliedMode = "selective";
      root.setAttribute(ATTR_ROOT_MODE, "selective");
      upsertStyle(SELECTIVE_CSS);
      runSelectiveSurfaceDarkening();
      reportTopModeIfNeeded("selective");
    }
    ensureObserver();
  }

  function scheduleReevaluate(delayMs) {
    if (settleTimer) clearTimeout(settleTimer);
    settleTimer = setTimeout(function () {
      applyForceDarkState(isDarkMode, forceDarkEnabled);
    }, typeof delayMs === "number" ? delayMs : 180);
  }

  try {
    browser.runtime.onMessage.addListener((msg) => {
      if (!msg || typeof msg !== "object") return;
      if (msg.type === "apply_dark_mode") {
        isDarkMode = Boolean(msg.isDark);
        forceDarkEnabled = Boolean(msg.forceDark);
        applyForceDarkState(isDarkMode, forceDarkEnabled);
        scheduleReevaluate(140);
      } else if (msg.type === "top_frame_fd_mode" && !IS_TOP) {
        topFrameMode = String(msg.mode || "unknown");
        applyForceDarkState(isDarkMode, forceDarkEnabled);
      }
    });
  } catch (_) {}

  try {
    browser.runtime
      .sendMessage({ type: "get_dark_mode_state" })
      .then((res) => {
        if (res && typeof res === "object") {
          if (res.topMode) topFrameMode = String(res.topMode);
          applyForceDarkState(Boolean(res.isDark), Boolean(res.forceDark));
        }
      })
      .catch(() => {});
  } catch (_) {}

  if (typeof window.matchMedia === "function") {
    try {
      const mq = window.matchMedia("(prefers-color-scheme: dark)");
      if (typeof mq.addEventListener === "function") {
        mq.addEventListener("change", function () {
          scheduleReevaluate(120);
        });
      }
    } catch (_) {}
  }

  window.addEventListener("popstate", function () {
    scheduleReevaluate(180);
  });
  window.addEventListener("hashchange", function () {
    scheduleReevaluate(150);
  });

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", function () {
      applyForceDarkState(isDarkMode, forceDarkEnabled);
      scheduleReevaluate(220);
    });
  }
  window.addEventListener("load", function () {
    applyForceDarkState(isDarkMode, forceDarkEnabled);
    scheduleReevaluate(350);
  });
})();
