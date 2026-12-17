/*
 * Bansify GeckoView Native Bridge (Page Zoom, Native/Force Dark Mode & Autofill).
 * Uses `browser.runtime.connectNative` + `browser.browserSettings.overrideContentColorScheme`
 * so GeckoView content always honors active dark/light preference and coordinates subframes.
 */
(function () {
  "use strict";

  const NATIVE_APP = "bansifyCookieBridge";
  let port = null;
  let pageZoomPercent = 100;
  let websiteDarkMode = false;
  let forceDarkWebsites = false;
  const topFrameModeByTab = Object.create(null);

  function syncNativeContentColorScheme(isDark) {
    try {
      const api =
        browser.browserSettings &&
        browser.browserSettings.overrideContentColorScheme;
      if (api && typeof api.set === "function") {
        const result = api.set({ value: isDark ? "dark" : "light" });
        if (result && typeof result.catch === "function") {
          result.catch(() => {});
        }
      }
    } catch (_) {}
  }

  async function fillGeckoCredential(msg) {
    try {
      const origin = String(msg.origin || "");
      if (!origin.startsWith("https://")) return;
      const tabs = await browser.tabs.query({});
      for (let i = 0; i < tabs.length; i++) {
        const tab = tabs[i];
        if (!tab || tab.incognito || typeof tab.id !== "number" || !tab.url) continue;
        let tabOrigin = "";
        try {
          tabOrigin = new URL(tab.url).origin;
        } catch (_) {
          continue;
        }
        if (tabOrigin === origin) {
          try {
            await browser.tabs.sendMessage(tab.id, {
              type: "fill_gecko_credential",
              origin: origin,
              username: String(msg.username || ""),
              password: String(msg.password || "")
            });
          } catch (_) {}
        }
      }
    } catch (_) {}
  }

  async function broadcastPageZoom(percent) {
    const numeric = Number(percent);
    pageZoomPercent = Number.isFinite(numeric)
      ? Math.max(50, Math.min(200, Math.round(numeric)))
      : 100;
    try {
      const tabs = await browser.tabs.query({});
      for (let i = 0; i < tabs.length; i++) {
        const tab = tabs[i];
        if (!tab || typeof tab.id !== "number") continue;
        try {
          await browser.tabs.sendMessage(tab.id, {
            type: "apply_page_zoom",
            zoomPercent: pageZoomPercent
          });
        } catch (_) {}
      }
    } catch (_) {}
  }

  async function broadcastDarkMode(isDark, forceDark) {
    websiteDarkMode = Boolean(isDark);
    forceDarkWebsites = Boolean(forceDark);
    syncNativeContentColorScheme(websiteDarkMode);
    try {
      const tabs = await browser.tabs.query({});
      for (let i = 0; i < tabs.length; i++) {
        const tab = tabs[i];
        if (!tab || typeof tab.id !== "number") continue;
        try {
          await browser.tabs.sendMessage(tab.id, {
            type: "apply_dark_mode",
            isDark: websiteDarkMode,
            forceDark: forceDarkWebsites
          });
        } catch (_) {}
      }
    } catch (_) {}
  }

  function connectNativePort() {
    try {
      port = browser.runtime.connectNative(NATIVE_APP);
      port.onMessage.addListener((msg) => {
        if (!msg || typeof msg !== "object") return;
        if (msg.type === "fill_gecko_credential") {
          fillGeckoCredential(msg);
        } else if (msg.type === "update_zoom_percent") {
          broadcastPageZoom(msg.zoomPercent);
        } else if (msg.type === "update_dark_mode") {
          broadcastDarkMode(msg.isDark, msg.forceDark);
        }
      });
      port.onDisconnect.addListener(() => {
        port = null;
        setTimeout(connectNativePort, 1500);
      });
    } catch (e) {
      setTimeout(connectNativePort, 2000);
    }
  }

  try {
    if (browser.tabs && browser.tabs.onRemoved) {
      browser.tabs.onRemoved.addListener((tabId) => {
        delete topFrameModeByTab[tabId];
      });
    }
  } catch (_) {}

  browser.runtime.onMessage.addListener((msg, sender) => {
    if (!msg || typeof msg !== "object") return undefined;
    if (msg.type === "get_zoom_percent") {
      return Promise.resolve({ zoomPercent: pageZoomPercent });
    }
    if (msg.type === "get_dark_mode_state") {
      const tabId = sender && sender.tab ? sender.tab.id : undefined;
      const topMode =
        typeof tabId === "number" && topFrameModeByTab[tabId]
          ? topFrameModeByTab[tabId]
          : "unknown";
      return Promise.resolve({
        isDark: websiteDarkMode,
        forceDark: forceDarkWebsites,
        topMode: topMode
      });
    }
    if (msg.type === "report_top_frame_mode") {
      if (sender && sender.tab && typeof sender.tab.id === "number" && sender.frameId === 0) {
        const mode = String(msg.mode || "off");
        const tabId = sender.tab.id;
        topFrameModeByTab[tabId] = mode;
        try {
          const p = browser.tabs.sendMessage(tabId, {
            type: "top_frame_fd_mode",
            mode: mode
          });
          if (p && typeof p.catch === "function") p.catch(() => {});
        } catch (_) {}
      }
      return undefined;
    }
    if (!port) return undefined;
    if (!sender || !sender.tab || sender.tab.incognito) return undefined;
    const senderUrl = String(sender.url || sender.tab.url || "");
    if (!senderUrl.startsWith("https://")) return undefined;
    let verifiedOrigin = "";
    try {
      verifiedOrigin = new URL(senderUrl).origin;
    } catch (_) {
      return undefined;
    }
    if (String(msg.origin || "") !== verifiedOrigin) return undefined;

    if (msg.type === "gecko_password_field") {
      try {
        port.postMessage({
          type: "gecko_password_field",
          origin: verifiedOrigin,
          hasPasswordField: Boolean(msg.hasPasswordField)
        });
      } catch (_) {}
    } else if (msg.type === "gecko_password_submitted") {
      const password = String(msg.password || "");
      const username = String(msg.username || "").trim();
      if (!password || password.length > 512 || username.length > 256) return undefined;
      try {
        port.postMessage({
          type: "gecko_password_submitted",
          origin: verifiedOrigin,
          username: username,
          password: password
        });
      } catch (_) {}
    }
    return undefined;
  });

  connectNativePort();
})();
