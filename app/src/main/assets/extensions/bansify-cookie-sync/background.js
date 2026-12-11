/*
 * Bansify Dual-Engine Cookie & Session Bridge (Mozilla GeckoView <-> Android WebView).
 * Uses privileged WebExtension `browser.cookies` and `browser.runtime.connectNative` APIs
 * to keep login sessions and cookies (including HttpOnly cookies) synchronized across engines.
 */
(function () {
  "use strict";

  const NATIVE_APP = "bansifyCookieBridge";
  let port = null;

  function serializeCookie(c) {
    if (!c || !c.name) return null;
    return {
      name: String(c.name),
      value: String(c.value || ""),
      domain: String(c.domain || ""),
      path: String(c.path || "/"),
      secure: Boolean(c.secure),
      httpOnly: Boolean(c.httpOnly),
      sameSite: String(c.sameSite || "lax"),
      session: Boolean(c.session),
      expirationDate: typeof c.expirationDate === "number" ? c.expirationDate : 0
    };
  }

  async function dumpAllGeckoCookies(filterDomain, reason) {
    if (!port) return;
    try {
      const details = filterDomain ? { domain: filterDomain } : {};
      const all = await browser.cookies.getAll(details);
      const serialized = [];
      for (let i = 0; i < all.length; i++) {
        const item = serializeCookie(all[i]);
        if (item) serialized.push(item);
      }
      port.postMessage({
        type: "gecko_cookies_bulk",
        reason: reason || "sync",
        cookies: serialized
      });
    } catch (err) {
      // Ignore transient query errors
    }
  }

  function isLikelySessionCookie(name) {
    const lower = String(name || "").toLowerCase();
    return (
      /^(csrf|xsrf|_csrf|phpsessid|jsessionid|aspsession|asp\.net_sessionid|connect\.sid|session_?id|__host-csrf)/.test(lower) ||
      /(csrf|xsrf|nonce|oauth_state|pkce|session_?id)$/.test(lower)
    );
  }

  function isCrossSiteSsoCookie(name, targetUrl) {
    const n = String(name || "");
    const u = String(targetUrl || "").toLowerCase();
    if (n.startsWith("__Secure-")) return true;
    if (/^(SAPISID|APISID|HSID|SSID|SID|SIDCC|NID|LOGIN_INFO|ESTSAUTH|ESTSAUTHPERSISTENT)$/.test(n)) {
      return true;
    }
    return (
      u.indexOf("accounts.google.com") !== -1 ||
      u.indexOf("accounts.bansify.com") !== -1 ||
      u.indexOf("login.microsoftonline.com") !== -1 ||
      u.indexOf("login.live.com") !== -1
    );
  }

  async function importWebViewCookies(entries, isInitialBootstrap) {
    if (!Array.isArray(entries) || entries.length === 0) return;
    const nowSec = Math.floor(Date.now() / 1000);
    const defaultPersistentExpiry = nowSec + 90 * 24 * 3600;
    let appliedCount = 0;

    for (let i = 0; i < entries.length; i++) {
      const entry = entries[i];
      if (!entry || !entry.url || !Array.isArray(entry.cookies)) continue;
      const targetUrl = String(entry.url);
      const isHttps = targetUrl.toLowerCase().startsWith("https://");
      const explicitDomain = entry.domain ? String(entry.domain) : undefined;

      for (let j = 0; j < entry.cookies.length; j++) {
        const pair = entry.cookies[j];
        if (!pair || !pair.name) continue;
        const cookieName = String(pair.name).trim();
        if (!cookieName) continue;
        const cookieValue = String(pair.value || "");

        const isHostPrefix = cookieName.startsWith("__Host-");
        const isSecurePrefix = cookieName.startsWith("__Secure-") || isHostPrefix;
        let existing = null;
        try {
          existing = await browser.cookies.get({
            url: targetUrl,
            name: cookieName
          });
          if (existing && existing.value === cookieValue) {
            continue;
          }

          const inferredSameSite =
            existing && existing.sameSite
              ? String(existing.sameSite)
              : isHttps && isCrossSiteSsoCookie(cookieName, targetUrl)
                ? "no_restriction"
                : "lax";
          const effectiveSecure =
            inferredSameSite === "no_restriction"
              ? true
              : existing
                ? Boolean(existing.secure || isSecurePrefix)
                : isHttps || isSecurePrefix;

          const setDetails = {
            url: targetUrl,
            name: cookieName,
            value: cookieValue,
            path: existing && existing.path ? String(existing.path) : "/",
            secure: effectiveSecure,
            httpOnly: existing ? Boolean(existing.httpOnly) : false,
            sameSite: inferredSameSite
          };

          // Preserve session status and expiry from existing Gecko cookie; avoid forcing persistence on session/CSRF tokens
          if (existing) {
            if (!existing.session && typeof existing.expirationDate === "number" && existing.expirationDate > nowSec) {
              setDetails.expirationDate = existing.expirationDate;
            }
          } else if (!isLikelySessionCookie(cookieName)) {
            setDetails.expirationDate = defaultPersistentExpiry;
          }

          if (!isHostPrefix) {
            if (existing && existing.domain && !existing.hostOnly) {
              setDetails.domain = String(existing.domain);
            } else if (explicitDomain) {
              setDetails.domain = explicitDomain;
            }
          }

          await browser.cookies.set(setDetails);
          appliedCount++;
        } catch (e) {
          // Fallback without explicit domain if domain attribute was rejected for host-only cookie
          try {
            const fallbackDetails = {
              url: targetUrl,
              name: cookieName,
              value: cookieValue,
              path: existing && existing.path ? String(existing.path) : "/",
              secure: isHttps || isSecurePrefix,
              httpOnly: existing ? Boolean(existing.httpOnly) : false
            };
            if (existing && existing.sameSite) {
              fallbackDetails.sameSite = String(existing.sameSite);
            }
            if (!existing || !existing.session) {
              if (!isLikelySessionCookie(cookieName)) {
                fallbackDetails.expirationDate = defaultPersistentExpiry;
              }
            }
            await browser.cookies.set(fallbackDetails);
            appliedCount++;
          } catch (_) {}
        }
      }
    }

    if (port && appliedCount > 0) {
      port.postMessage({
        type: "webview_cookies_imported",
        appliedCount: appliedCount,
        isInitialBootstrap: Boolean(isInitialBootstrap)
      });
    }
  }

  async function removeWebViewCookies(entries) {
    if (!Array.isArray(entries) || entries.length === 0) return;
    for (let i = 0; i < entries.length; i++) {
      const entry = entries[i];
      if (!entry || !entry.url || !Array.isArray(entry.names)) continue;
      const targetUrl = String(entry.url);
      const baseDomain = entry.domain ? String(entry.domain) : "";
      for (let j = 0; j < entry.names.length; j++) {
        const cookieName = String(entry.names[j] || "").trim();
        if (!cookieName) continue;
        try {
          await browser.cookies.remove({ url: targetUrl, name: cookieName });
        } catch (_) {}
        if (baseDomain) {
          try {
            const matches = await browser.cookies.getAll({ name: cookieName, domain: baseDomain });
            for (let k = 0; k < matches.length; k++) {
              const c = matches[k];
              if (!c || (c.storeId && String(c.storeId).includes("private"))) continue;
              const cleanHost = String(c.domain || "").replace(/^\./, "");
              if (!cleanHost) continue;
              const scheme = c.secure ? "https://" : "http://";
              const path = c.path || "/";
              try {
                await browser.cookies.remove({
                  url: scheme + cleanHost + path,
                  name: cookieName,
                  storeId: c.storeId
                });
              } catch (_) {}
            }
          } catch (_) {}
        }
      }
    }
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

  function connectNativePort() {
    try {
      port = browser.runtime.connectNative(NATIVE_APP);
      port.onMessage.addListener((msg) => {
        if (!msg || typeof msg !== "object") return;
        if (msg.type === "import_webview_cookies") {
          importWebViewCookies(msg.entries, msg.isInitialBootstrap);
        } else if (msg.type === "remove_webview_cookies") {
          removeWebViewCookies(msg.entries);
        } else if (msg.type === "export_gecko_cookies") {
          dumpAllGeckoCookies(msg.domain || null, msg.reason || "manual");
        } else if (msg.type === "fill_gecko_credential") {
          fillGeckoCredential(msg);
        }
      });
      port.onDisconnect.addListener(() => {
        port = null;
        setTimeout(connectNativePort, 1500);
      });
      dumpAllGeckoCookies(null, "initial_connect");
    } catch (e) {
      setTimeout(connectNativePort, 2000);
    }
  }

  browser.runtime.onMessage.addListener((msg, sender) => {
    if (!port || !msg || typeof msg !== "object") return undefined;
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

  browser.cookies.onChanged.addListener((changeInfo) => {
    if (!port || !changeInfo || !changeInfo.cookie) return;
    // Skip private browsing cookies so incognito sessions stay isolated
    if (changeInfo.cookie.storeId && String(changeInfo.cookie.storeId).includes("private")) {
      return;
    }
    const serialized = serializeCookie(changeInfo.cookie);
    if (!serialized) return;
    try {
      port.postMessage({
        type: "gecko_cookie_changed",
        removed: Boolean(changeInfo.removed),
        cause: String(changeInfo.cause || ""),
        cookie: serialized
      });
    } catch (_) {}
  });

  connectNativePort();
})();
