# Changelog

All notable changes to this project are recorded here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added
- **Default uBlock Origin Extension:** Pre-installs official Firefox **uBlock Origin**
  (`uBlock0@raymondhill.net`) on first GeckoView startup (`assets/extensions/ublock_origin.xpi`
  via `ExtensionManager`, with user uninstall/disable/private-browsing control), replacing
  custom in-engine ad-blocker plans while keeping native GeckoView Enhanced Tracking Protection.
- **Website Dark Theme & Optional Force Dark (`forceDarkWebsites`):** Enabling Dark Mode (or
  System dark) reliably enforces native website dark theme (`prefers-color-scheme: dark`) across
  GeckoView via explicit `resolveEffectivePreferredColorScheme`, live `uiMode` configuration
  forwarding (`AndroidManifest.xml`, `BansifyApplication`, `MainActivity`), and
  `browserSettings.overrideContentColorScheme`; an optional **Force dark theme on websites**
  toggle (`Settings → Appearance` and `Settings → Theme`, off by default) applies full-viewport
  darkening across all frames (`all_frames: true`), uses `#ffffff` pre-invert canvas (avoiding
  inverted gray `#dcdcdc`), preserves gradients/monochrome SVG icons, and selectively darkens
  stubborn light cards/modals/inputs on mixed dark pages via `dark_mode.js`.

### Changed
- **Pure Mozilla GeckoView Engine:** Migrated the entire browser exclusively to Mozilla
  GeckoView (`GeckoSessionRegistry`, `GeckoRuntimeProvider`, `GeckoSessionSettingsMapper`,
  `GeckoEngineController`), removing engine-switching UI and Android System WebView fallback.
- **Privacy Controls End-to-End Wiring:** Exposed Gecko ETP level selector (`Standard` /
  `Strict`), Total Cookie Protection (dFPI), and Resist Fingerprinting (RFP) under
  `Settings → Blocking & permissions`; separated `httpsFirstEnabled` ("Always use secure
  connections" for top-level navigations) from opt-in `geckoHttpsOnlyMode` ("Strict
  HTTPS-Only mode", off by default so passive `http://` images on HTTPS pages display);
  switched Global Privacy Control (`Sec-GPC` + `navigator.globalPrivacyControl`) to native
  `GeckoRuntimeSettings.setGlobalPrivacyControl`; restricted `GeckoJsBridge` DOM overrides to
  explicit RFP mode; removed hardcoded SSO/CDN domain allowlists in favor of Mozilla Firefox's
  universal model (`ContentBlocking.setEnhancedTrackingProtectionLevel`, `setCookiePurging`,
  `setStrictSocialTrackingProtection`, independent `setCookieBehavior` + `setCookieBehaviorPrivateMode`,
  and uniform `PERMISSION_STORAGE_ACCESS` / `PERMISSION_TRACKING` + user-controlled per-site shield
  bypasses so login/OAuth flows work on all websites equally).
- **Desktop Site, Page Zoom & Exit Cleanup Fixes:** Improved GeckoView Desktop Site mode with
  custom desktop UA preset support, real-time page zoom sync across open tabs via
  `bansify-cookie-sync`, and durable Clear-browsing-data-on-Exit cleanup (tracks
  `MainActivity.onStop()` background state for warm-process relaunches, closes live
  `GeckoSession`s when wiping cookies/cache, gates tab restore/load on `whenClearComplete`, and
  retains durable pending flags until `storageController.clearData()` confirms completion).
- **Unified Release & CI Pipelines:** Consolidated release APK builds to per-ABI GeckoView builds
  (`arm64-v8a` and `armeabi-v7a`) in `.github/workflows/build_apk.yml` and `release.yml`,
  removed the separate WebView workflow, and updated GitHub & docs to match pure GeckoView.

### Fixed
- **Per-Profile GeckoView Session Isolation (`contextId`):** Replaced destructive cookie wiping
  on profile switch (`BrowserProfileStore.swapCookieJarToProfile`) with native GeckoView
  `GeckoSessionSettings.Builder.contextId(...)` isolation for secondary profiles (preserving
  Profile 1 logins across upgrades and Incognito's private mode) and scoped storage deletion
  (`StorageController.clearDataForSessionContext`) when deleting a profile.
- **Download Lifecycle, Cancellations & Notifications:** Closed active `InputStream` handles on
  stream download cancellation for immediate abort, surfaced DownloadManager enqueue failures
  instead of false `Completed` records, resolved external DownloadManager removals and fast
  MediaStore display filenames accurately, and fixed `StreamDownloadForegroundService` concurrent
  start counting and notification completion wording.
- **Full-Stream Article/Manifest Extraction & Extension/Prompt Reliability:** Upgraded
  `GeckoPageHelper` to loop multi-chunk HTML streams up to 512 KB, follow redirects, honor HTTP
  response `charset`, forward active Desktop UA, and parse `<link rel="manifest">` regardless of
  attribute order; queued concurrent GeckoView `PromptDelegate` dialogs FIFO instead of
  dropping earlier prompts and dismissed prompts when a tab/popup closes; preserved Incognito
  mode across extension tabs and options pages.
- **Background Tab SessionState Preservation:** Retained `GeckoSession.SessionState` across
  background LRU evictions and `onTrimMemory()` releases so returning to an evicted background
  tab restores scroll position and back/forward history without full cold reload loss.
- **Runtime Settings Wiring (`allowJavascript`, `popupsAllowed`, `locales`):** Wired `allowJavascript`
  into per-session `GeckoSessionSettings`, `popupsAllowed` auto-confirmation into
  `GeckoPromptBridge.onPopupPrompt`, and `preferredLanguage` BCP-47 locale fallback lists into
  `GeckoRuntimeSettings.setLocales()`.

### Removed
- Android System `WebView` plumbing (`WebViewPool`, `EngineRouter`, dual-engine settings/selectors,
  legacy WebView JavaScript interfaces, dead `loadImagesEnabled` site toggle, and unused
  `GeckoEngineController.buildGeckoRequestHeaders`).

## [1.1.0] — 2026-12-09

### Added
- **Mozilla GeckoView Dual-Engine Architecture:** Integrated real `org.mozilla.geckoview:geckoview`
  alongside Android System `WebView` behind `EngineSession` and `EngineRouter`, with per-tab and
  global engine selection (`Settings → Browser Engine`) and automatic fallback to `WebView`.
- **Firefox WebExtensions Support (`ExtensionManager` & `ExtensionsScreen`):**
  - Browse and install Firefox add-ons directly from `addons.mozilla.org` (AMO `.xpi` interception).
  - Import local `.xpi` extension packages with size, PK-ZIP header, and `manifest.json` validation.
  - Permission prompt (`ExtensionInstallDialog`) with human-readable permissions and private-browsing opt-in.
  - Full extension manager UI to enable, disable, toggle private-browsing access, and remove extensions.
- **Gecko Enhanced Tracking Protection & Privacy Mapper (`GeckoSessionSettingsMapper`):**
  Live mapping of `BrowserSettings` to Gecko `ContentBlocking` (Strict/Standard ETP, Total Cookie
  Protection dFPI, third-party cookie policies, SafeBrowsing, per-domain ETP exemptions, and
  isolated private-mode sessions for Incognito tabs).
- **Feature Parity & Performance Guardrails:** Native Gecko downloads via `DownloadManager`,
  site permission prompts, find-in-page match counters, credential autofill via `GeckoJsBridge`,
  tab switcher engine badges (`GECKO` / `WV`), lazy `GeckoRuntimeProvider` initialization, 8-session
  LRU background management, and `onTrimMemory` cleanup.
- `docs/` with architecture, build, releasing, branding, style, testing, roadmap,
  troubleshooting and FAQ pages.
- `CONTRIBUTING.md`, `SECURITY.md`, `CODE_OF_CONDUCT.md` and this changelog.
- **Ecosystem documentation:** `docs/ECOSYSTEM.md` (master map of the whole Bansify org —
  products, domains, sign-in flow, Cloudflare footprint, brand, people) and
  `docs/ECOSYSTEM_REPOS.md` (per-repo context for all 34 Bansify repositories).

### Changed
- Release APK configured with `arm64-v8a` ABI filter, `en`/`hi`/`mr` locale filters, R8 minification,
  and `:app:verifyReleaseApkSize` task to keep the dual-engine release APK under the 70 MB ceiling.
- `.github/workflows/quality.yml`, `build_apk.yml` and `release.yml` adapted to the
  single-module layout: `app/common` tasks removed, the missing `scripts/` steps replaced
  with inline equivalents, desktop packaging steps dropped.
- `versionCode`/`versionName` now read `-PversionCode`/`-PversionName` from CI, with local
  fallbacks of `2` and `1.1.0`.
- Docs corrected against the current code: FAQ (GPL licence, host-list ad blocker,
  account sync scope, Firefox extensions), TESTING, ROADMAP, ARCHITECTURE (Dual Engine & Accounts),
  README, INFRASTRUCTURE.

## [1.0.0] — 2026-11-23

First build of the rewritten app.

### Added
- New Compose browser: Chrome-style toolbar and omnibox, tab switcher, new tab page,
  reading mode, overflow menu, Material 3 Expressive components.
- Bookmarks, history, downloads, shortcuts and saved tabs in Room.
- Settings surface for search, appearance, privacy, content, downloads and language.
- Bansify account screen with sync preferences (local state only).
- Chrome-style launcher icon: white mark on the brand blue `#0494F4`, every density plus
  adaptive and monochrome layers.

### Changed
- Package and namespace are `com.bansify.browser`.
- The previous TV-Bro-derived multi-module code base was replaced with this single-module
  project.

### Removed
- `app/common` module, `buildSrc` convention plugin, `packaging/` desktop scripts and the
  `scripts/` CI helpers that belonged to the old layout.
