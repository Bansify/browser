# Security Policy & Architecture

## 1. Mixed Content Blocking (`MIXED_CONTENT_NEVER_ALLOW`)
All `WebView` instances configure `WebSettings.MIXED_CONTENT_NEVER_ALLOW`. When loading an `https://` page, subresources served over cleartext `http://` are strictly blocked so trackers and third-party scripts cannot bypass HTTPS-first upgrades by downgrading subrequests.

## 2. Cloud Backup Exclusion for Credentials & OAuth Tokens
Saved website passwords live in the `credentials` table inside `bansify_browser.db` (encrypted with a 256-bit AES-GCM key in `AndroidKeyStore`), and Bansify Account OAuth tokens live in `datastore/bansify_account_store.preferences_pb` (also encrypted via `AndroidKeyStore`).

Because Keystore keys are hardware-bound and non-exportable—and because user credentials, browsing history, and session cookies must never be silently uploaded to third-party cloud storage—both `res/xml/backup_rules.xml` (API ≤ 30) and `res/xml/data_extraction_rules.xml` (API ≥ 31) explicitly exclude:
- `bansify_browser.db`, `bansify_browser.db-shm`, and `bansify_browser.db-wal` (`database` domain)
- `datastore/bansify_account_store.preferences_pb` (`file` domain)
- `app_webview` (`root` domain)

Non-sensitive user preferences (`datastore/bansify_browser_settings.preferences_pb`) remain eligible for preference backup, while credentials and tokens sync exclusively through end-to-end encrypted Bansify Account sync when the user opts in.

## 3. JavaScript Bridge Origin Isolation
The `@JavascriptInterface` bridge (`BansifyPasswordBridge`) is restricted strictly to Bansify internal pages (`bansify://`, `about:blank`) and first-party Bansify origins (`https://bansify.com`, `https://*.bansify.com`) via `isInternalBridgeAllowedOrigin(url)` and `syncPasswordBridgeForOrigin(...)`. On every third-party host, `webView.removeJavascriptInterface("BansifyPasswordBridge")` is invoked prior to page execution, ensuring foreign origins never have access to a native JavaScript bridge.
