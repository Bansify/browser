/*
 * Bansify Dual-Engine Cookie & Session Bridge (Mozilla GeckoView <-> Android WebView).
 * Uses privileged WebExtension `browser.cookies` and `browser.runtime.connectNative` APIs
 * to keep login sessions and cookies (including HttpOnly cookies) synchronized across engines
 * without corrupting host-only auth cookies, SameSite attributes, or active OAuth handshakes.
 */
(function () {
  "use strict";

  const NATIVE_APP = "bansifyCookieBridge";
  let port = null;
  let importDepth = 0;
  let adBlockConfig = { enabled: true, allowlist: [] };
  let pageZoomPercent = 100;
  const recentImportKeys = new Map();
  const IMPORT_ECHO_TTL_MS = 2500;

  function pruneRecentImports(now) {
    if (recentImportKeys.size < 128) return;
    for (const [k, ts] of recentImportKeys.entries()) {
      if (now - ts > IMPORT_ECHO_TTL_MS) {
        recentImportKeys.delete(k);
      }
    }
  }

  function markImportedKey(domain, name, value) {
    const now = Date.now();
    pruneRecentImports(now);
    const cleanDom = String(domain || "").replace(/^\./, "").toLowerCase();
    recentImportKeys.set(`${cleanDom}|${name}|${value}`, now);
  }

  function wasRecentlyImported(cookie) {
    if (importDepth > 0) return true;
    const cleanDom = String(cookie.domain || "").replace(/^\./, "").toLowerCase();
    const key = `${cleanDom}|${cookie.name}|${cookie.value || ""}`;
    const ts = recentImportKeys.get(key);
    if (!ts) return false;
    if (Date.now() - ts <= IMPORT_ECHO_TTL_MS) return true;
    recentImportKeys.delete(key);
    return false;
  }

  /**
   * Transient single-request CSRF / PKCE / nonce / pre-login handshake cookies bound to a
   * single browser engine's in-flight challenge flow.
   * NOTE: Persistent & session Google account cookies (LSID, __Host-1PLSID, __Host-3PLSID, OSID,
   * __Secure-OSID, OTZ, LSOLH, ACCOUNT_CHOOSER) MUST remain synced across engines so Google
   * Sign-In, regional domains (google.co.uk / google.co.in), and "Sign in with Google" work
   * seamlessly when switching between WebView and GeckoView.
   */
  function isTransientAuthHandshakeCookie(name) {
    const n = String(name || "");
    const lower = n.toLowerCase();
    if (
      n === "GAPS" ||
      n === "__Host-GAPS" ||
      n === "SMSV" ||
      lower.startsWith("checkconnectiontempcookie")
    ) {
      return true;
    }
    return (
      /^(csrf|xsrf|_csrf|__host-csrf|oauth_state|pkce|state|nonce|g_state|g_csrf_token)/.test(lower) ||
      /(csrf|xsrf|nonce|oauth_state|pkce)$/.test(lower)
    );
  }

  function isLikelySessionCookie(name) {
    const lower = String(name || "").toLowerCase();
    return (
      isTransientAuthHandshakeCookie(name) ||
      /^(phpsessid|jsessionid|aspsession|asp\.net_sessionid|connect\.sid|session_?id)/.test(lower) ||
      /session_?id$/.test(lower)
    );
  }

  function isCrossSiteSsoCookie(name, targetUrl) {
    const n = String(name || "");
    const u = String(targetUrl || "").toLowerCase();
    if (n.startsWith("__Secure-3P") || n.startsWith("__Secure-1P")) return true;
    if (n.startsWith("__Host-1P") || n.startsWith("__Host-3P")) return true;
    if (n.startsWith("__Secure-")) return true;
    if (/^(SAPISID|APISID|HSID|SSID|SID|SIDCC|LSID|OSID|OTZ|LSOLH|ACCOUNT_CHOOSER|NID|AEC|SOCS|LOGIN_INFO|ESTSAUTH|ESTSAUTHPERSISTENT)$/.test(n)) {
      return true;
    }
    return (
      u.indexOf("accounts.google.") !== -1 ||
      u.indexOf("accounts.youtube.com") !== -1 ||
      u.indexOf("ogs.google.com") !== -1 ||
      u.indexOf("apis.google.com") !== -1 ||
      u.indexOf("accounts.bansify.com") !== -1 ||
      u.indexOf("login.microsoftonline.com") !== -1 ||
      u.indexOf("login.live.com") !== -1 ||
      u.indexOf("appleid.apple.com") !== -1
    );
  }

  function serializeCookie(c) {
    if (!c || !c.name) return null;
    // Never export Total Cookie Protection partitioned (foreign) cookies into WebView's
    // unpartitioned first-party jar, or they overwrite real first-party login cookies.
    if (c.partitionKey && c.partitionKey.topLevelSite) return null;
    if (isTransientAuthHandshakeCookie(c.name)) return null;
    return {
      name: String(c.name),
      value: String(c.value || ""),
      domain: String(c.domain || ""),
      hostOnly: Boolean(c.hostOnly),
      path: String(c.path || "/"),
      secure: Boolean(c.secure),
      httpOnly: Boolean(c.httpOnly),
      sameSite: String(c.sameSite || "unspecified"),
      session: Boolean(c.session),
      expirationDate: typeof c.expirationDate === "number" ? c.expirationDate : 0
    };
  }

  async function dumpAllGeckoCookies(filterDomain, reason, requestId) {
    if (!port) return;
    try {
      const details = filterDomain ? { domain: filterDomain } : {};
      const all = await browser.cookies.getAll(details);
      const serialized = [];
      for (let i = 0; i < all.length; i++) {
        const c = all[i];
        if (!c || (c.storeId && String(c.storeId).includes("private"))) continue;
        const item = serializeCookie(c);
        if (item) serialized.push(item);
      }
      port.postMessage({
        type: "gecko_cookies_bulk",
        reason: reason || "sync",
        requestId: requestId ? String(requestId) : "",
        cookies: serialized
      });
    } catch (err) {
      if (port) {
        try {
          port.postMessage({
            type: "gecko_cookies_bulk",
            reason: reason || "sync",
            requestId: requestId ? String(requestId) : "",
            cookies: []
          });
        } catch (_) {}
      }
    }
  }

  async function importWebViewCookies(entries, isInitialBootstrap, requestId, exportAfterImport) {
    const nowSec = Math.floor(Date.now() / 1000);
    const defaultPersistentExpiry = nowSec + 90 * 24 * 3600;
    let appliedCount = 0;

    if (Array.isArray(entries) && entries.length > 0) {
      importDepth++;
      try {
        for (let i = 0; i < entries.length; i++) {
          const entry = entries[i];
          if (!entry || !entry.url || !Array.isArray(entry.cookies)) continue;
          const targetUrl = String(entry.url);
          const isHttps = targetUrl.toLowerCase().startsWith("https://");
          const explicitDomain = entry.domain ? String(entry.domain) : undefined;
          let targetHost = "";
          try {
            targetHost = new URL(targetUrl).hostname.toLowerCase();
          } catch (_) {
            continue;
          }

          for (let j = 0; j < entry.cookies.length; j++) {
            const pair = entry.cookies[j];
            if (!pair || !pair.name) continue;
            const cookieName = String(pair.name).trim();
            if (!cookieName || isTransientAuthHandshakeCookie(cookieName)) continue;
            const cookieValue = String(pair.value || "");
            const isHostPrefix = cookieName.startsWith("__Host-");
            const isHostOnlyHint = isHostPrefix || Boolean(pair.hostOnly);
            const isSecurePrefix = cookieName.startsWith("__Secure-") || isHostPrefix;

            let existing = null;
            try {
              const matching = await browser.cookies.getAll({
                url: targetUrl,
                name: cookieName
              });
              const unpartitioned = (matching || []).filter(
                (c) =>
                  c &&
                  !(c.storeId && String(c.storeId).includes("private")) &&
                  !(c.partitionKey && c.partitionKey.topLevelSite)
              );
              // Skip only when Gecko already holds the exact value with matching scope
              if (unpartitioned.some((c) => c.value === cookieValue && Boolean(c.hostOnly) === isHostOnlyHint)) {
                continue;
              }
              existing =
                unpartitioned.find((c) => Boolean(c.hostOnly) === isHostOnlyHint) ||
                unpartitioned[0] ||
                null;

              const hintedSameSite =
                typeof pair.sameSite === "string" &&
                (pair.sameSite === "no_restriction" || pair.sameSite === "lax" || pair.sameSite === "strict")
                  ? pair.sameSite
                  : null;
              const existingSameSite =
                existing && existing.sameSite && existing.sameSite !== "unspecified"
                  ? String(existing.sameSite)
                  : null;
              const inferredSameSite =
                existingSameSite
                  ? existingSameSite
                  : hintedSameSite
                    ? hintedSameSite
                    : isHttps && isCrossSiteSsoCookie(cookieName, targetUrl)
                      ? "no_restriction"
                      : "lax";
              const effectiveSecure =
                inferredSameSite === "no_restriction"
                  ? true
                  : existing
                    ? Boolean(existing.secure || isSecurePrefix)
                    : typeof pair.secure === "boolean"
                      ? Boolean(pair.secure || isSecurePrefix)
                      : isHttps || isSecurePrefix;

              const setDetails = {
                url: targetUrl,
                name: cookieName,
                value: cookieValue,
                path: isHostPrefix
                  ? "/"
                  : existing && existing.path
                    ? String(existing.path)
                    : typeof pair.path === "string" && pair.path
                      ? pair.path
                      : "/",
                secure: effectiveSecure,
                httpOnly: existing
                  ? Boolean(existing.httpOnly)
                  : typeof pair.httpOnly === "boolean"
                    ? Boolean(pair.httpOnly)
                    : false,
                sameSite: inferredSameSite
              };

              if (existing) {
                if (!existing.session && typeof existing.expirationDate === "number" && existing.expirationDate > nowSec) {
                  setDetails.expirationDate = existing.expirationDate;
                }
              } else if (!isLikelySessionCookie(cookieName)) {
                setDetails.expirationDate = defaultPersistentExpiry;
              }

              // Strictly preserve host-only vs domain-scoped cookies so we never create
              // duplicate cookies on both `accounts.google.com` and `.google.com`.
              if (!isHostPrefix && !isHostOnlyHint) {
                if (existing && existing.domain && !existing.hostOnly) {
                  setDetails.domain = String(existing.domain);
                } else if (explicitDomain && (!existing || !existing.hostOnly)) {
                  setDetails.domain = explicitDomain;
                }
              }

              markImportedKey(setDetails.domain || targetHost, cookieName, cookieValue);
              await browser.cookies.set(setDetails);
              appliedCount++;
            } catch (e) {
              try {
                const fallbackDetails = {
                  url: targetUrl,
                  name: cookieName,
                  value: cookieValue,
                  path: isHostPrefix ? "/" : existing && existing.path ? String(existing.path) : "/",
                  secure: isHttps || isSecurePrefix,
                  httpOnly: existing ? Boolean(existing.httpOnly) : false
                };
                if (existing && existing.sameSite && existing.sameSite !== "unspecified") {
                  fallbackDetails.sameSite = String(existing.sameSite);
                }
                if (!existing || !existing.session) {
                  if (!isLikelySessionCookie(cookieName)) {
                    fallbackDetails.expirationDate = defaultPersistentExpiry;
                  }
                }
                markImportedKey(targetHost, cookieName, cookieValue);
                await browser.cookies.set(fallbackDetails);
                appliedCount++;
              } catch (_) {}
            }
          }
        }
      } finally {
        importDepth = Math.max(0, importDepth - 1);
      }
    }

    if (port) {
      port.postMessage({
        type: "webview_cookies_imported",
        appliedCount: appliedCount,
        isInitialBootstrap: Boolean(isInitialBootstrap),
        requestId: requestId ? String(requestId) : ""
      });
      if (exportAfterImport) {
        await dumpAllGeckoCookies(null, "initial_connect", null);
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

  function connectNativePort() {
    try {
      port = browser.runtime.connectNative(NATIVE_APP);
      port.onMessage.addListener((msg) => {
        if (!msg || typeof msg !== "object") return;
        if (msg.type === "import_webview_cookies") {
          importWebViewCookies(
            msg.entries,
            msg.isInitialBootstrap,
            msg.requestId,
            Boolean(msg.exportAfterImport)
          );
        } else if (msg.type === "export_gecko_cookies") {
          dumpAllGeckoCookies(msg.domain || null, msg.reason || "manual", msg.requestId || null);
        } else if (msg.type === "fill_gecko_credential") {
          fillGeckoCredential(msg);
        } else if (msg.type === "update_adblock_config") {
          adBlockConfig = {
            enabled: Boolean(msg.enabled),
            allowlist: Array.isArray(msg.allowlist) ? msg.allowlist.map((h) => String(h || "")) : []
          };
        } else if (msg.type === "update_zoom_percent") {
          broadcastPageZoom(msg.zoomPercent);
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

  browser.runtime.onMessage.addListener((msg, sender) => {
    if (!msg || typeof msg !== "object") return undefined;
    if (msg.type === "get_adblock_config") {
      return Promise.resolve(adBlockConfig);
    }
    if (msg.type === "get_zoom_percent") {
      return Promise.resolve({ zoomPercent: pageZoomPercent });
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

  browser.cookies.onChanged.addListener((changeInfo) => {
    if (!port || !changeInfo || !changeInfo.cookie) return;
    // Skip private browsing cookies so incognito sessions stay isolated
    if (changeInfo.cookie.storeId && String(changeInfo.cookie.storeId).includes("private")) {
      return;
    }
    // CRITICAL: Firefox emits `removed: true, cause: "overwrite"` on EVERY cookie update/rotation!
    // Never forward overwrite removals to WebView or active login cookies get wiped with Max-Age=0.
    if (
      changeInfo.removed &&
      (changeInfo.cause === "overwrite" || changeInfo.cause === "expired_overwrite")
    ) {
      return;
    }
    // Suppress self-triggered echo events from our own importWebViewCookies() writes
    if (wasRecentlyImported(changeInfo.cookie)) {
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
