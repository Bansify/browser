# Bansify Browser — Pure GeckoView Migration Handoff Guide

> **Purpose of this document:** Complete, self-contained technical handoff for continuing the Pure **Mozilla GeckoView** migration across Phases 3 and 4. **Phase 1 and Phase 2 are COMPLETE and verified compiling**.

---

## 0. Critical Rules & Constraints (Read First)

Follow every rule in `AGENTS.md` and project instructions:
1. **Do NOT run unit/Robolectric tests (`./gradlew test*`) unless the user explicitly tells you to run them.** Verify compilation with `compile_applet` after each phase.
2. **Do NOT modify `.github/workflows/*`, `web/`, `server/`, `debug.keystore*`, or `signingConfigs`**.
3. **App identity is fixed:** `applicationId = "com.bansify.browser"`, `namespace = "com.bansify.browser"`. Keep `metadata.json` (`name`) synced with `strings.xml` (`app_name`).
4. **Confirm before starting each major phase** unless the user instructs you to run straight through; verify clean compilation at the end of every phase.
5. **Room migrations MUST be real (`AGENTS.md` #5):** Never use `fallbackToDestructiveMigration()`. `BrowserDatabase` is currently at **version `6`**, and `saved_tabs` contains `engineOverride TEXT DEFAULT NULL`. Either:
   - Leave `engineOverride` untouched in `SavedTabEntity` (unused/ignored column) to avoid unnecessary schema churn, **OR**
   - Bump `version = 7` and write an explicit `MIGRATION_6_7` recreating `saved_tabs` cleanly if you drop the column.
6. **Preserve SSO & Captcha Safety:** Keep `UrlUtils.isProtectedSsoHost` and UA normalization (`UserAgentUtils` without `; wv` or `Version/4.0`). Do NOT regress bot verification or Google/OAuth sign-in.
7. **Built-in WebExtension Pitfall (`app/src/main/assets/extensions/bansify-cookie-sync/`):**
   - Even after WebView is gone, `manifest.json` currently injects two **essential** content scripts on GeckoView pages:
     - `password_bridge.js` (autofill & password form capture)
     - `page_zoom.js` (text zoom scaling)
   - Do **NOT** blindly delete the entire extension directory! Remove only the WebView <-> GeckoView cookie sync logic in `background.js` and `EngineCookieSyncBridge.kt`, while preserving native messaging for `password_bridge.js` and `page_zoom.js` (or refactoring them into a clean `bansify-gecko-bridge` / `GeckoJsBridge`).

---

## 1. Confirmed User Decisions

1. **Feature Streamlining for Firefox Extensions:**
   - **Removed:** Built-in ML Kit Page Translation and Built-in Custom Ad Blocker (users install Firefox extensions such as uBlock Origin and translation add-ons + use Gecko ETP).
   - **Kept:** Built-in Reading Mode and Offline Reading List (must work cleanly on GeckoView).
2. **Bansify Services Container (`Mail`, `Accounts`, `Drive`, `Notes`, `Pay`):**
   - Migrate from `ServiceScreenWebView` (Android WebView) to a chrome-less **GeckoView** session container preserving host containment (`bansify.com`), file uploads, downloads, and back navigation.
3. **Engine Switcher UI & Settings:**
   - Remove all engine switchers (`WebView` vs `GeckoView`), `Browser engine` settings screen, per-site engine rules, tab `GECKO` override badges, dual-engine labels, and the Onboarding Engine selection step.
4. **Icon Housekeeping:**
   - Duplicate `ic_launcher_round` assets and unused `store-icon-512` cleanup completed in Phase 1.

---

## 2. Phase 1 Status — COMPLETE & COMPILED

Everything below is **already done and verified with `compile_applet`**:

- **Launcher Icons:**
  - `AndroidManifest.xml` points `android:roundIcon="@mipmap/ic_launcher"`.
  - Duplicate `ic_launcher_round` XML was cleaned up.
- **Removed Built-in ML Kit Page Translation:**
  - Deleted `PageTranslator.kt` and `BrowserViewModelTranslation.kt`.
  - Restored Reading Mode, QR Scanner, and Tab Group extension methods cleanly into `app/src/main/java/com/bansify/browser/viewmodel/BrowserViewModelReaderAndGroups.kt`.
  - Removed `TranslatePageBottomSheet` from `ReadingModeOverlay.kt`; moved `evaluateJs` into `DeveloperModeTools.kt`.
  - Removed `offerTranslatePages` / `OFFER_TRANSLATE` from `BrowserModels.kt` / `BrowserPreferences.kt`, and stripped translation menus/UI from `ChromeMenuPanel.kt`, `ChromeOverflowMenu.kt`, `SettingsGeneralSubScreens.kt`, `BrowserViewModel*.kt`, `BrowserApp*.kt`.
- **Removed Built-in Custom Ad Blocker:**
  - Deleted `AdBlocker.kt`, `res/raw/adblock_hosts.txt`, `assets/extensions/bansify-cookie-sync/adblock_cosmetic.js`, and `AdBlockerTest.kt`.
  - Moved `PROTECTED_SSO_EXACT_HOSTS` & `isProtectedSsoHost()` into `UrlUtils.kt`.
  - Removed `adBlockEnabled`, `AD_BLOCK_ENABLED`, `adBlockAllowlist`, `ADS_ALLOWED`, `adBlockedCount` from `BrowserModels.kt`, `BrowserPreferences.kt`, `SyncEngine.kt`, `SitePermissions.kt`, `WebViewPool.kt`, `WebViewClientFactory.kt`, `GeckoSessionSettingsMapper.kt`, `GeckoSessionRegistry.kt`, `ServiceScreen*.kt`, `ChromeOverflowMenu.kt`, `ChromeMenuPanel.kt`, `ChromeToolbar.kt`, `BrowserViewModel*.kt`, `BrowserApp*.kt`.
  - Updated `OnboardingStepCards.kt`, `SettingsScreen.kt`, `SettingsSubScreens.kt`, `SettingsSubScreenComponents.kt`, `SettingsPrivacyAndSiteSubScreens.kt`, `BrowserAlertsScreen.kt`, `SupportSharedComponents.kt`, `BugReportContributionScreen.kt`, `HelpSupportScreen.kt`, and `strings.xml` to surface **Gecko Enhanced Tracking Protection (`geckoEtpLevel` / `etpBlockedCount`)** + quick navigation to **Extensions (uBlock Origin)**.
- **Build Configuration (`app/build.gradle.kts`):**
  - Commented out `mlkit.translate` and `mlkit.language.id`.
  - Removed `webviewOnly` property & conditional `compileOnly(libs.geckoview)` branching; `HAS_GECKOVIEW = true`, `ENGINE_VARIANT = "\"geckoview\""`, unconditional `implementation(libs.geckoview)`.

---

## 3. Phase 2 Status — COMPLETE & COMPILED

Everything below is **already done and verified with `compile_applet`**:

- **Deleted WebView & Dual-Engine Core Files (11 files):**
  - `browser/WebViewPool.kt`, `browser/WebViewClientFactory.kt`, `browser/WebViewJsScripts.kt`, `browser/PullRefreshWebViewContainer.kt`
  - `ui/BrowserAppWebViewPoolHost.kt`
  - `browser/engine/EngineRouter.kt`, `EngineSession.kt`, `WebViewEngineSession.kt`, `GeckoEngineSession.kt`
  - `ui/screens/settings/BrowserEngineSettingsSection.kt`, `PerSiteEngineRulesCard.kt`
- **Data, State & Core Rewiring:**
  - Created `ui/BrowserAppHelpers.kt` (moved share, clipboard, standalone web-app shortcuts, and `PageErrorOverlay`); added `UrlUtils.sanitizeDownloadFileName`, `rewriteMobileHostToDesktop`, and `handleExternalBrowserScheme` in `UrlUtils.kt`.
  - Removed `BrowserEngine`, `browserEngine`, `siteEngineRules`, `resolveEngineForUrl`, `BrowserTab.engineOverride`, `effectiveEngine()`, `SettingsSubScreen.BROWSER_ENGINE`, and dual-engine preferences/sync fields across `BrowserModels.kt`, `BrowserPreferences.kt`, `BrowserRepository.kt`, `BrowserProfileStore.kt`, `CommunityReportApi.kt`, `SyncEngine.kt`, `UpdateChecker.kt`.
  - Stripped cookie-sync from `assets/extensions/bansify-cookie-sync/background.js` and `EngineCookieSyncBridge.kt` while **preserving** Gecko native messaging (`pageZoomPercent`, `fillCredentialInGecko`, `gecko_password_field`, `gecko_password_submitted`).
  - Rewired `MainActivity.kt`, `BansifyApplication.kt`, `BrowserViewModel*.kt`, `GeckoSessionRegistry.kt`, `GeckoRuntimeProvider.kt`, `GeckoDownloadHelper.kt`, `GeckoJsBridge.kt`, `GeckoEngineController.kt`, `BansifyCrashGuardian.kt`, and `ExitDataCleaner.kt` directly to GeckoView.
- **UI, Onboarding, Settings & Test Compilation Cleanup:**
  - Rewired `GeckoViewContainer.kt`, `BrowserApp.kt`, `BrowserAppMainScaffold.kt`, `BrowserAppOverlaysHost.kt`, `BrowserAppDialogsHost.kt`, `BrowserKeyboardShortcuts.kt`, `TvPointerOverlay.kt`, and `TvPointerController.kt` directly to `GeckoSessionRegistry` and `GeckoPageHelper`.
  - Removed engine switchers, `GECKO` badges, `HAS_GECKOVIEW` UI guards, and WebView prompts from `ChromeToolbar.kt`, `ChromeOverflowMenu.kt`, `ChromeDialogsAndSheets.kt`, `ExtensionToolbarBottomSheet.kt`, `OnboardingFlow.kt`, `OnboardingComponents.kt`, `OnboardingStepCards.kt`, `SettingsHomeScreen.kt`, `SettingsScreen.kt`, `SettingsSubScreens.kt`, `SettingsSubScreenComponents.kt`, `SettingsPrivacyAndSiteSubScreens.kt`, `DeveloperOptionsScreens.kt`, `TabSwitcherCards.kt`, `ExtensionsScreen.kt`, `BrowserAlertsScreen.kt`, `FeedbackRatingScreen.kt`, `BugReportContributionScreen.kt`, and `GeckoEngineIntegrationTest.kt`.
- **Phase 2 Exit Gate:** Verified with `compile_applet` (`Build succeeded`).

---

## 4. Phase 3 — Migrating Services, Printing, Reading Mode, Media & DevTools Off WebView

**Goal:** Replace every remaining secondary `WebView` / `android.webkit` subsystem with pure GeckoView or pure Kotlin implementations.

### A. Chrome-less Bansify Services Container
- **Delete:** `/app/src/main/java/com/bansify/browser/ui/screens/ServiceScreenWebView.kt`
- **Refactor:** `/app/src/main/java/com/bansify/browser/ui/screens/ServiceScreen.kt`
  - Replace the Android `WebView` container with an isolated chrome-less **GeckoView** container (via `GeckoSessionRegistry` dedicated service session or `GeckoView` bound to a transient/scoped `GeckoSession`).
  - Preserve:
    - Host scoping (`bansify.com` stays inside Service container; external links hand off via `onOpenInBrowser(url)` into a main browser tab).
    - Top progress indicator, reload/close controls, back navigation (`BackHandler` calls `session.goBack()` first).
    - File chooser / upload support & download handoff.

### B. Printing, Reading Mode, PWA Manifest, Find-in-Page & Video
- `GeckoPageHelper.kt` & `BrowserApp.kt` & `BrowserAppOverlaysHost.kt`:
  - **Printing:** Replace `wv.createPrintDocumentAdapter(jobName)` fallback with pure Gecko `session.saveAsPdf()` -> `PrintManager` PDF print adapter.
  - **Reading Mode & Add to Reading List:** Wire solely via `GeckoPageHelper.extractReadableArticle(...)` (remove `webViewPool.extractReadableArticle`).
  - **Add to Home Screen / PWA Manifest:** Extract page manifest/icons via Gecko DOM (`GeckoJsBridge`) instead of `activeWebView?.evaluateJavascript(...)`.
- `NativeVideoPlayerOverlay.kt`:
  - Remove `customFullscreenView: View?`, `activeWebView: WebView?`, `evaluateJavascript` fullscreen exit hooks; use `GeckoSession.ContentDelegate.onFullScreen` + Gecko media/video playback cleanly.
- `InAppDocumentViewerOverlay.kt` & `ChromeDialogsAndSheets.kt` & `ExtensionToolbarBottomSheet.kt`:
  - Inspect lines containing `android.webkit` (likely `MimeTypeMap`, `URLUtil`, or `WebView` in PDF/extension popup viewer) and replace any `WebView` usage (e.g., `InAppDocumentViewerOverlay` / `ChromeDialogsAndSheets`) with native `PdfRenderer` / GeckoView.

### C. Developer Tools Migration (`dev` & `Dev*` screens)
Update all files below to remove `activeWebView: WebView?` parameters and `WebView` package/feature checks:
- `/app/src/main/java/com/bansify/browser/browser/DeveloperModeTools.kt` (replace `WebSettings.getDefaultUserAgent`, `WebView.setWebContentsDebuggingEnabled`, `CookieManager`, `WebStorage`, `evaluateJs(WebView)` with GeckoView remote debugging pref `geckoRuntime.settings.remoteDebuggingEnabled`, Gecko DOM JS eval, and Gecko storage APIs).
- `/app/src/main/java/com/bansify/browser/ui/screens/DeveloperOptionsScreens.kt`
- `/app/src/main/java/com/bansify/browser/ui/screens/DevPageSourceScreen.kt`
- `/app/src/main/java/com/bansify/browser/ui/screens/DevDeviceAndUserAgentScreens.kt`
- `/app/src/main/java/com/bansify/browser/ui/screens/DevSiteDataScreen.kt`
- `/app/src/main/java/com/bansify/browser/viewmodel/BrowserViewModelDevAndUpdates.kt`
- `/app/src/main/java/com/bansify/browser/ui/screens/SettingsScreen.kt` / `SettingsSubScreens.kt` / `SettingsAboutSubScreen.kt` / `SettingsBasicsSubScreens.kt` / `support/HelpSupportScreen.kt` (show GeckoView engine version instead of `System WebView package`).

### D. Storage, Cookies, Cache & Exit Cleanup
- `ExitDataCleaner.kt`, `BrowserViewModelDownloadsAndData.kt`, `BrowserProfileStore.kt`:
  - Remove `CookieManager.getInstance()`, `WebStorage.getInstance()`, `WebViewDatabase`, and `app_webview/` directory references unless keeping one-time legacy cleanup of stale `app_webview` cache dirs on disk.
  - Route all cookies/cache/site-data clearing through `GeckoRuntimeProvider` + `StorageController`.
- Remaining files flagged by `android.webkit|WebView` grep (audit each one—some only use harmless `MimeTypeMap`/`ValueCallback`/`URLUtil`):
  - `GeckoRuntimeProvider.kt`, `GeckoDownloadHelper.kt`, `GeckoJsBridge.kt`, `ExtensionManager.kt`, `GeckoSessionRegistry.kt`, `GeckoEngineController.kt`
  - `UserAgentUtils.kt`, `WebManifestParser.kt`, `StreamDownloadForegroundService.kt`, `UpdateChecker.kt`, `BansifyCrashGuardian.kt`
  - `TvPointerOverlay.kt`, `TvPointerController.kt`, `BrowserKeyboardShortcuts.kt`, `CrashRecoveryActivity.kt`, `GeckoSmokeTestActivity.kt`, `StepScrollSound.kt`, `ChromeIcons.kt`

### E. Phase 3 Exit Gate
Run `compile_applet` and confirm clean build before starting Phase 4.

---

## 5. Phase 4 — Final Audit, Copy Cleanup, ProGuard & Polish

**Goal:** Leave zero dead WebView code/copy, verify clean compilation, and confirm upgrade & runtime safety.

1. **Full `android.webkit` & `WebView` Grep Audit:**
   - Run `grep -rnIE 'android\.webkit|WebView' app/src/main/java`.
   - Confirm **zero `android.webkit.WebView`**, `CookieManager`, `WebSettings`, `WebStorage`, `WebChromeClient`, or `WebViewClient` references remain anywhere.
   - Standard Android helpers like `android.webkit.MimeTypeMap` may stay or be documented cleanly.
2. **Resource & String Copy Audit (`strings.xml` + `values-hi`, `values-mr`, etc.):**
   - Clean up unused strings mentioning "WebView" (`delete_data_cached_images_summary`, `autofill_save_forms_subtitle`, `about_webview_engine_label`, `dev_row_device_info_title`, `privacy_clear_on_exit_cookies_subtitle_dual`, `privacy_clear_on_exit_cookies_subtitle_webview`, `onboarding_engine_*`, old `translate_*`, and old `blocking_ads_*` strings once verified unused).
3. **`proguard-rules.pro` Cleanup:**
   - Trim any obsolete WebView JS interface keep rules while preserving GeckoView (`org.mozilla.geckoview.**`), Room, Compose, and `GeckoJsBridge` rules.
4. **Update Existing Unit Test Files (compile cleanly, DO NOT run tests unless user instructs):**
   - Update `GeckoEngineIntegrationTest.kt`, `SettingsPersistenceTest.kt`, `Phase1FeaturesTest.kt`, `DeveloperModeTest.kt`, and `UserAgentUtilsTest.kt` to match removed `BrowserEngine`/`engineOverride`/`siteEngineRules` fields.
5. **Final Verification:**
   - Run `compile_applet` (and optionally check `:app:compileDebugUnitTestKotlin` only if requested) and confirm zero errors.
