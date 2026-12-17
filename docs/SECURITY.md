# Security Policy & Architecture

## 1. HTTPS-First, Opt-in Strict HTTPS-Only & Safe Browsing (Mozilla GeckoView)
Top-level omnibox/search navigations upgrade to HTTPS via `httpsFirstEnabled` (`true` by default), while optional Strict HTTPS-Only mode (`geckoHttpsOnlyMode`, `false` by default; `GeckoRuntimeSettings.HTTPS_ONLY`) upgrades/blocks all subresource requests when enabled, alongside differentiated Gecko Safe Browsing (`Enhanced`: `DEFAULT` including `HARMFUL` + strict anti-tracking/social protection; `Standard`: `MALWARE | UNWANTED | PHISHING`) and Enhanced Tracking Protection (`Strict`, `Standard`, or `Off` with Total Cookie Protection dFPI). Mixed/insecure requests are governed by Gecko's native transport security without weakening TLS verification.

## 2. Cloud Backup Exclusion for Credentials & OAuth Tokens
Saved website passwords live in the `credentials` table inside `bansify_browser.db` (encrypted with a 256-bit AES-GCM key in `AndroidKeyStore`), and Bansify Account OAuth tokens live in `datastore/bansify_account_store.preferences_pb` (also encrypted via `AndroidKeyStore`).

Because Keystore keys are hardware-bound and non-exportable—and because user credentials, browsing history, and session cookies must never be silently uploaded to third-party cloud storage—both `res/xml/backup_rules.xml` (API ≤ 30) and `res/xml/data_extraction_rules.xml` (API ≥ 31) explicitly exclude:
- `bansify_browser.db`, `bansify_browser.db-shm`, and `bansify_browser.db-wal` (`database` domain)
- `datastore/bansify_account_store.preferences_pb` (`file` domain)
- `mozilla` and `app_mozilla` (`root` / `file` domains holding Gecko profile state, cookies, and browsing cache)

Non-sensitive user preferences (`datastore/bansify_browser_settings.preferences_pb`) remain eligible for preference backup, while profile-scoped bookmarks, tabs, settings, and encrypted credentials sync exclusively through end-to-end encrypted Bansify Account sync when the user opts in.

## 3. Built-in WebExtension Bridge Origin & Tab Isolation
Credential detection, user-initiated autofill, DOM snapshots, and HTML5 media telemetry communicate through the built-in system WebExtension (`assets/extensions/bansify-cookie-sync/` → `EngineCookieSyncBridge`) over a private `WebExtension.Port` channel (`bansifyCookieBridge`), never exposing global native interfaces to untrusted third-party scripts:
- Credential capture messages are accepted strictly for non-incognito `https://` origins matched to their owning `geckoTabId`.
- Autofill payloads are dispatched only in response to an explicit user tap in `PasswordFillSuggestionBar` for the exact active tab & origin via `EngineCookieSyncBridge.fillCredentialInGecko(...)` and `GeckoJsBridge.fillCredentialInTab(...)`.
- Offline HTML documents opened in `InAppDocumentViewerOverlay` Full-Page mode run inside an isolated private, JavaScript-disabled `GeckoSession` that blocks external `http(s)` requests.

## 4. URL Authority Normalization, Transport Padlock Integrity & Extension Popup Sandboxing
- `UrlUtils.normalizeAuthoritySeparators` strips ASCII control whitespace (`\t`, `\r`, `\n`) and normalizes backslashes in web URLs prior to `Uri.parse(...)`, preventing `https://evil.com\@trusted.com` authority spoofing in Omnibox host pills, bookmark normalization, and credential origin matching (`PasswordCrypto.extractOrigin`).
- Tab security badge state (`BrowserTab.isSecure`) tracks actual GeckoView `ProgressDelegate.SecurityInformation.isSecure` per origin so mixed-content or TLS downgrades cannot be overwritten back to secure by subsequent `onLocationChange` / SPA route updates.
- Extension action popups (`ExtensionActionController`) restrict internal popup frames to extension-owned URLs (`moz-extension://`, `about:`, `data:`, `blob:`, `javascript:`), block un-gestured `http(s)` redirects and `file://`/`content://` URIs, and route external intents strictly on explicit user gestures.

