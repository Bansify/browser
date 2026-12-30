# Changelog

All notable changes to this project are recorded here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

> **Automated release notes:** `scripts/extract_release_notes.py` automatically
> attaches the matching version section — or `## [Unreleased]` when no version
> heading matches yet — to GitHub Pre-releases (`build_apk.yml`) and manual
> Releases (`release.yml`). See [`docs/RELEASING.md`](docs/RELEASING.md).

## [Unreleased]

### Changed
- **Chrome-style Bansify Simple theme, Desktop tab strip, persistent Desktop Home header & App Lock relocation (`Theme.kt`, `ChromeToolbar.kt`, `ChromeToolbarStyle.kt`, `ChromeToolbarModels.kt`, `ChromeToolbarNewTabRow.kt`, `TabletTabStrip.kt`, `TabletTabStripItem.kt`, `BrowserAppMainScaffold.kt`, `BrowserAppToolbarBinder.kt`, `DesktopHomeScreen.kt`, `DesktopHomeShortcutsStrip.kt`, `ProfileSwitcherBottomSheet.kt`, `SettingsHomeScreen.kt`, `SettingsScreen.kt`):**
  - Updated **Bansify Simple** Light & Dark palettes to authentic Chrome neutral grays (`#202124`/`#292A2D`/`#35363A`/`#3C4043` dark; `#F8F9FA`/`#FFFFFF`/`#F1F3F4`/`#DEE1E6`/`#DADCE0` light) with clean borderless circular toolbar buttons and neutral security pill.
  - Redesigned Desktop `TabletTabStrip` with Chrome-style connected folder tabs (smooth concave bottom shoulder fillets merging into the toolbar surface), hairline vertical separators on inactive tabs, borderless `+` button, and instant `scrollBy` wheel scrolling.
  - Kept the exact same pinned omnibox/navigation header bar on Desktop/Tablet Home as active webpages (`toolbarComposable(false)` in `topBar`, matching `52.dp` height and `10.dp` padding) and replaced Desktop Home's mobile-style centered wordmark/search hero with a single full-width `"Bansify Browser"` + inline shortcuts strip above the 2-part **Bansify Services** & **Quick Shortcuts** layout.
  - Added `toolbar_app_lock_button` on Home immediately left of `tab_switcher_button` (locks immediately when enabled, otherwise opens `AppLockSettingsSheet`), removed `ProfileLockAndStartupSection` from `ProfileSwitcherBottomSheet`, and added a top-level **App lock** row inside **Settings → Privacy & security** opening the exact same `AppLockSettingsSheet` UI.
- **App Lock overlay (`ui/components/AppLockOverlay.kt`):** status messages are now resource references resolved with `stringResource()` during composition instead of `LocalContext.current.getString()` in callbacks. Fixes the Android Lint error `LocalContextGetResourceValueCall` that failed the Quality Gate lint job. No behaviour change.
- **Updated file-size policy to 250–500L target / 500–700L cohesive / 700L hard ceiling (`AGENTS.md`, `docs/AI_PLAYBOOK.md`, `docs/CODE_STYLE.md`, `.github/PULL_REQUEST_TEMPLATE.md`, `scripts/check_ai_guardrails.py`, `DevErrorLogScreen.kt`, `AppCrashLogScreen.kt`):**
  - Tightened `check_ai_guardrails.py`'s `HARD_LINE_LIMIT` from `800` to `700` while clarifying that `500–700` lines is acceptable when cohesive and `250–500` remains the preferred target.
  - Extracted `AppCrashLogScreen` (+ `CrashGuardianStatusCard` and `CrashReportItemCard`) out of `DevErrorLogScreen.kt` (`725L → 335L`) into `AppCrashLogScreen.kt` (`434L`) so zero Kotlin files exceed 700 lines.
- **Hardened & parallelized PR CI pipeline and AI guardrails (`.github/workflows/quality.yml`, `.github/workflows/web_server_ci.yml`, `.github/PULL_REQUEST_TEMPLATE.md`, `scripts/check_ai_guardrails.py`, `server/package.json`, `AGENTS.md`):**
  - Added least-privilege `permissions: contents: read` and `timeout-minutes` across PR checks; replaced the brittle `grep -rn "history"` check (which could false-positive on comments) with comment-aware `check_ai_guardrails.py`.
  - Added parallel `pr_safety_audit` (highlights modified high-risk files like `passkey_bridge.js`, `backup_rules.xml`, `BrowserDatabase.kt`, `UserAgentUtils.kt`, `GeckoEngineController.kt`, `.github/workflows/*`, missing `CHANGELOG.md` edits, and new `object` declarations), parallel `store_permission_check` (verifies `REQUEST_INSTALL_PACKAGES` is stripped when `-PselfUpdateEnabled=false`), and PR Debug APK artifact uploads (`retention-days: 7`) for device testing before merge.
  - Added bundled extension JS syntax checks in `quality.yml`, extension `manifest.json` JSON validity and hardcoded secret pattern scans in `scripts/check_ai_guardrails.py`, and split `web_server_ci.yml` into parallel `server_check` (all `server/**/*.js`) and cached `npm ci` `web_build` jobs.
  - Added missing `src/syncKey.js` to `server/package.json`'s `check` script and updated `AGENTS.md` §2 to reflect all seven existing workflows.
- **Android TV performance & hardware-acceleration pass (`GeckoPrefsConfig.kt`, `GeckoRuntimeProvider.kt`, `GeckoViewContainer.kt`, `SessionSecurityAndPolicy.kt`, `GeckoSessionRegistry.kt`, `ThumbnailStore.kt`, `BrowserViewModelPageEvents.kt`, `BrowserAppMainScaffold.kt`):**
  - Renamed `MouseScrollConfig.kt` (`geckoview-scroll-config.yaml`) to `GeckoPrefsConfig.kt` (`geckoview-prefs.yaml`) and added GeckoView 162-verified hardware video decode (`media.hardware-video-decoding.enabled`, `media.hardware-video-decoding.force-enabled`) and process/eMMC prefs (`dom.ipc.processCount: 1`, `browser.sessionstore.interval: 60000`), applied on next cold runtime start. Excluded `gfx.webrender.*` (already active), `gfx.canvas.accelerated` (kept at default), and `browser.tabs.unloadOnLowMemory` (absent from GeckoView 162 `libxul.so` and `omni.ja`).
  - Removed `browser.low_commit_space_threshold_mb: 512` (restoring Gecko's `200` MiB default so global cache-purge signals don't fire constantly on 1.9 GB TV boxes alongside `resolvePressureAdjustedSessionCapacity`) and removed `browser.cache.memory.capacity: 65536` (restoring Gecko's `-1` dynamic sizing default).
  - Added immutable `WheelScrollPreset` (`CHROMIUM_LIKE` default hypothesis using deterministic cubic-Bezier `msdPhysics.enabled: false`, `durationMinMS: 90`, `durationMaxMS: 160`, `durationToIntervalRatio: 150`, `currentVelocityWeighting: "0.1"`, `stopDecelerationWeighting: "0.5"`; `GECKO_MSD` preserving all 13 previous MSD prefs) for A/B feel testing on Android TV / desktop-mode devices. Excluded `apz.android.chrome_fling_physics.*` (touch-fling curve; no `.enabled` gate in GeckoView 162 `libxul.so`).
  - Added dynamic live-session capacity scaling (`SessionSecurityAndPolicy.resolvePressureAdjustedSessionCapacity`) driven by live `ActivityManager.MemoryInfo` (`availMem` / `lowMemory`) with a 2s TTL cache in `GeckoSessionRegistry`.
  - Skipped unnecessary bottom-edge `capturePixels()` GPU readbacks on TV and Desktop (`BrowserAppMainScaffold`), compressed thumbnail JPEGs once per save instead of four times (`ThumbnailStore`), and skipped redundant disk writes on the 550ms early capture when a tab preview already exists (`BrowserViewModelPageEvents`).
- **Moved Sync PIN vault target to account-level Bansify Accounts (Option 2) (`SyncKeyApi.kt`, `BrowserViewModelSyncPin.kt`, `server/src/config.js`, `server/src/sync.js`, `server/src/syncKey.js`, `server/worker.js`, `docs/INFRASTRUCTURE.md`):**
  - Switched `SyncKeyApi` to `https://accounts.bansify.com/api/sync/key/*` as the single source of truth for the shared account-level 6-digit Sync PIN so `SYNC_PIN_PEPPER` and `sync_key_vault` live solely in the `accounts` Worker for all Bansify apps.
  - Added rate-limited `DELETE /v1/sync/vault` (requiring `X-Confirm-Vault-Wipe: WIPE_MY_SYNC_VAULT`) on the `browser` Worker to wipe only encrypted `credentials` and `autofill_entries` during a 2-step vault reset (never history).
  - Kept legacy `/v1/sync/key/*` routes on the `browser` Worker temporarily as deprecated during cutover so older installs continue working until retirement.

### Fixed
- **Cold-start Desktop User-Agent default on Android TV (`BrowserViewModel.kt`, `BrowserViewModelInit.kt`, `BrowserViewModelServices.kt`, `BrowserAppOverlaysHost.kt`, `GeckoSessionFactory.kt`, `GeckoSessionRegistry.kt`, `BrowserAppCallbacksBinder.kt`):**
  - Initialized `isTvFormFactorActive` synchronously via `detectAutoDeviceFormFactor(...)` inside `BrowserViewModel` so initial cold-start tabs inherit Desktop mode immediately on TV instead of starting Mobile until Compose's `LaunchedEffect` ran.
  - Aligned drifted `settings.defaultDesktopSite` fallbacks (`setSiteDesktopOverride`, `openBansifyService`, `BrowserOverlay.Service`, `switchToNormalTabFromIncognitoLock`, and extension tab creation) with `effectiveDefaultDesktopSite()` while keeping phone/tablet defaults and normalized GeckoView UAs unchanged.
- **Native desktop mouse behavior on Android TV & Desktop (`GeckoMouseInputCompat.kt`, `GeckoViewContainer.kt`, `GeckoRuntimeProvider.kt`, `EdgeSwipeTabZones.kt`, `TvRemoteKeyHandler.kt`, `TvPointerController.kt`, `MainActivity.kt`, `MouseScrollConfigTest.kt`):**
  - Disabled GeckoView 162's TV-only `PanZoomController.sTreatMouseAsTouch` static override (`GeckoMouseInputCompat.ensureDesktopMouseMode()`), which forced real hardware mouse clicks/drags into touch emulation on Android TV boxes even when Bansify Browser was switched to Desktop mode (restoring click-and-drag text selection, scrollbar dragging, hover, and secondary right-click context menus).
  - Normalized `SOURCE_MOUSE` events reporting `TOOL_TYPE_UNKNOWN` to `TOOL_TYPE_MOUSE` before forwarding to GeckoView, and skipped pull-to-refresh interception for hardware mouse events while keeping touchscreen and synthetic TV-remote `SOURCE_TOUCHSCREEN` taps untouched.
  - Ignored `PointerType.Mouse` inside `EdgeSwipeTabZones` so the 24 dp right-edge swipe overlay never intercepts vertical webpage scrollbar dragging, and automatically dismissed the virtual TV pointer on real physical mouse movement/scroll/clicks (`deviceId > 0`).
- **Sync PIN 401 token refresh, ISO-8601 timestamp parsing & 6-digit hint (`SyncKeyApi.kt`, `BrowserViewModelSyncPin.kt`, `SyncPinEntryCard.kt`, `SyncPinDialogs.kt`, `SyncPinCryptoTest.kt`):**
  - Added automatic single-retry OAuth access token refresh (`resolveAccessToken(failedToken = ...)`) across all five Sync PIN calls so expired tokens no longer silently fall back to `"Set PIN"` or fail with `"Invalid or expired access token."`.
  - Parsed `lockedUntil` and `updatedAt` from both ISO-8601 strings (returned by `accounts.bansify.com`) and numeric epoch milliseconds, with `Retry-After` header/`retryAfterSec` fallback for accurate cooldown countdowns.
  - Displayed status/session errors directly on `SyncPinEntryCard`, enabled `announceOnResult = true` on post-unlock/setup auto-sync so users see immediate completion or error feedback, and added a helper hint in `SyncPinUnlockDialog` when typing more than 6 digits.

### Added
- **Sync PIN Option A server & client hardening (`server/migrations/0008_sync_key_hardening.sql`, `server/src/syncKey.js`, `server/src/http.js`, `server/src/schema.js`, `SyncPinCrypto.kt`, `SyncKeyApi.kt`, `BrowserViewModelSyncPin.kt`, `docs/INFRASTRUCTURE.md`):**
  - Replaced non-atomic read-then-write lockout updates with atomic D1 attempt reservation (`claimAttemptAtomically`) so parallel unlock/change requests cannot race past the 10-attempt limit.
  - Added optional Cloudflare Worker secret **`SYNC_PIN_PEPPER`** (HMAC-SHA256 verifier v2 with automatic lazy upgrade from v1 on successful unlock), plus `pepperProtected` status reporting.
  - Added KDF versioning columns (`kdf_algo`, `kdf_iterations`) with strict server/client bounds validation, per-user/IP rate limits on Sync PIN endpoints, `salt` suppression during cooldown/permanent lock, hashed-IP `sync_key_audit_log`, and explicit `X-Confirm-Vault-Wipe: WIPE_MY_SYNC_VAULT` header required for `DELETE /v1/sync/key?wipeVault=1`.
- **Inbuilt Browser App Lock, per-profile protection, Main profile badge & startup profile mode (`AppLockStore.kt`, `BrowserProfileStore.kt`, `BrowserViewModelAppLock.kt`, `AppLockOverlay.kt`, `AppLockDialogs.kt`, `AppLockSettingsSheet.kt`, `ProfileLockAndStartupSection.kt`, `ProfileSwitcherBottomSheet.kt`, `AppLockAndProfileStartupTest.kt`):**
  - Added local 4- or 6-digit numeric PIN **App lock** backed by salted PBKDF2-HMAC-SHA256 (210k iterations, constant-time compare, zero plaintext stored) in `bansify_app_lock_prefs.xml` (excluded from Auto Backup and Device Transfer), kept completely separate from the 6-digit cloud Sync PIN.
  - Added persisted brute-force cooldown (5 wrong tries → 30s, 8 → 2m, 10+ → 5m), configurable auto-lock timeout (`Immediately`, `30 sec`, `1 min`, `5 min`), optional device-credential/biometric unlock via `KeyguardManager`, `FLAG_SECURE` screenshot blocking while locked, and PIN verification before disabling or weakening lock protections.
  - Enabled **Apply to all profiles** by default (`true`) so new profiles are automatically protected, while allowing per-profile lock toggles and one-tap switching to an unlocked profile directly from `AppLockOverlay`.
  - Added a **Main** badge (`isDefault`) with single-default enforcement and selector to switch the Main profile, plus a **When app reopens** startup preference (`Last opened profile` vs `Main profile`) inside both the Profile sheet and unified `AppLockSettingsSheet` (also accessible from **Settings → Privacy & security**).
- **Signal/WhatsApp-style 6-digit Sync PIN E2EE vault (`server/migrations/0007_sync_key_vault.sql`, `server/src/syncKey.js`, `server/src/schema.js`, `server/worker.js`, `SyncPinCrypto.kt`, `SyncKeyApi.kt`, `RealBansifyAccountProvider.kt`, `BrowserViewModelSyncPin.kt`, `SyncPinDialogs.kt`, `BansifyAccountScreen.kt`, `SyncPinCryptoTest.kt`):**
  - Added a random 256-bit Master Sync Key (`kSync`) wrapped client-side with a simple 6-digit Sync PIN using domain-separated PBKDF2-HMAC-SHA256 (210k iterations) and AES-256-GCM with account-bound AAD — no 24-word recovery key required and unaffected by Bansify account password resets.
  - Added server-side `sync_key_vault` (`/v1/sync/key/*`) with double-hashed verifier, constant-time comparison, and strict brute-force lockout (5 wrong tries → 15 min cooldown, 8 → 1 hr, 10 → permanent lock with vault reset).
  - Completely removed the legacy 24-word recovery key system (`RecoveryKeyCrypto`, `RecoveryKeyDeviceStore`, `VaultStateMachine`, `RecoveryKeyScreens`, `RecoveryKeyComponents`, `recovery_key_*` strings, and `RECOVERY_KEY_COPY_DECK.md`) and removed the **Custom passphrase** UI card/dialog from **Bansify Account**.
  - Added unified `SyncPinEntryCard` across both **Bansify Account** and **Settings → Autofill and passwords**, hardened `SyncPinDialogs` (`FLAG_SECURE` screenshot blocking, live cooldown countdown timer, 6-box visual PIN indicator with show/hide toggle, explicit reset confirmation checkbox, sequential weak-PIN detection, and 409/404 server state reconciliation), and upgraded `.csv.enc` encrypted backup export/import to `pin1:` 6-digit PIN encryption (`SyncPinCrypto.encryptBackupBlob` / `decryptBackupBlob`).
- **Low-end device performance mode, live RAM trimmer & private on-device Screen Time / Usage Report (`PerformancePreferences.kt`, `UsageInsightsStore.kt`, `BrowserViewModelPerformanceAndInsights.kt`, `PerformanceSettingsScreen.kt`, `UsageInsightsScreen.kt`, `UsageInsightsCharts.kt`, `GeckoSessionRegistry.kt`, `GeckoRuntimeProvider.kt`, `ExpressiveArtworkCanvas.kt`, `PerformanceAndInsightsTest.kt`):**
  - Added **Settings → Performance & memory** (`SettingsSubScreen.PERFORMANCE`) with live RAM stats (`ActivityManager.MemoryInfo` + live/hibernated GeckoView session counts), one-tap **Free up RAM now** (`trimAllBackgroundSessions` + service pool clear), `Auto / Balanced / Lite / Max` modes (auto-enabling Lite on `<= 4 GB` / `isLowRamDevice`), configurable idle tab hibernation delay and live session cap, **Reduce decorative UI effects** (skips ambient Canvas artwork drawing for lower GPU overdraw), Lite background media pause hint, and experimental custom web-font toggle.
  - Added **Settings → Screen time & usage** (`SettingsSubScreen.USAGE_INSIGHTS`) powered by strictly device-local `UsageInsightsStore` (30-day rolling retention, zero cloud sync per `AGENTS.md` §9, zero Incognito tracking, zero extra Android permissions). Shows `Today / 7 Days / 30 Days` totals, average & peak activity, pure-Compose 7-day bar chart, most visited domains with visit counts and tap-to-open, Morning/Afternoon/Evening/Night breakdown, browser snapshot grid (pages visited, unique sites, trackers blocked, open tabs, bookmarks, downloads), tracking ON/OFF switch, and confirmation reset dialog.
  - Excluded `bansify_performance_prefs.xml` and `bansify_usage_insights.xml` across `backup_rules.xml` and `data_extraction_rules.xml` (`<cloud-backup>` and `<device-transfer>`).
- **Shared Rust core blueprint — deferred long-term (`docs/RUST_CORE_PLAN.md`, `docs/ROADMAP.md`, `docs/CODE_MAP.md`):**
  - Documented an on-hold, phased future plan for extracting pure backend/sync/crypto/parsing logic into a `rust-core/` (`bansify-core`) crate with UniFFI Kotlin bindings. No Rust work will start until Android achieves strong user adoption and performance.

### Fixed
- **Prevented Bansify Browser from hijacking `browser.bansify.com/oauth/callback` web admin login (`BansifyOAuth.kt`, `GeckoNavigationDelegateBinder.kt`, `RealBansifyAccountProvider.kt`, `SecurityHardeningRegressionTest.kt`):**
  - Restricted `BansifyOAuth.isCallback` / `isAppSchemeCallback` strictly to the app-exclusive `com.bansify.browser:/oauth/callback` (and `://oauth/callback`) scheme so web portal admin sign-in callbacks load normally in their tab instead of triggering the Android app's sign-in handler.
  - Enforced `PENDING_FLOW_TTL_MS` on OAuth callback completion and cleared stale pending flow state when expired.
- **Hardened server admin authorization & strict email verification (`server/src/adminAuth.js`, `server/src/auth.js`):**
  - Required explicit `email_verified === true` instead of treating missing `email_verified` as verified.
  - Removed hardcoded default admin usernames and stopped default emails from bypassing explicit `ADMIN_USER_IDS` / `ADMIN_EMAILS` / `ADMIN_USERNAMES` allowlists.
- **Fixed sync clock-skew data loss & missing credential cipher guard (`server/src/sync.js`):**
  - Stamped pushed rows with server receive time (`now`) across all five sync tables so slow device clocks can never fall behind another device's pull cursor and silently hide edits or deletions.
  - Rejected non-deleted credential pushes with empty `passwordCipher` or `iv`, matching the existing autofill guard.
- **Enforced true E2EE passphrase requirement for password sync (`SyncEngine.kt`, `SyncCrypto.kt`, `BrowserViewModelAccountAndVault.kt`, `strings.xml`):**
  - Gated password sync on `hasPassphrase` (matching autofill sync) so credentials are never uploaded encrypted with a key derivable from server-known `accountId`/`email`; shows a clear snackbar when skipped.
- **Expanded autofill public suffix list against cross-tenant leakage (`CredentialOriginMatcher.kt`, `AutofillAndPasskeyHardeningTest.kt`):**
  - Added missing regional and shared cloud-hosting suffixes (`vercel.app`, `netlify.app`, `web.app`, `firebaseapp.com`, `appspot.com`, `azurewebsites.net`, `amazonaws.com`, `cloudfront.net`, `onrender.com`, `herokuapp.com`, `gitlab.io`, `blogspot.com`, `com.cn`, `co.kr`, etc.) so unrelated tenant sites never share saved password matches.
- **Blocked HTTPS→HTTP downgrade redirects in userscript downloads (`UserscriptManager.kt`, `ExtensionsAndUserscriptsTest.kt`):**
  - Disabled automatic `HttpURLConnection` redirects and validated `https://` on every redirect hop (max 5 redirects) via `resolveHttpsRedirectTarget`.

### Changed
- **Bottom Settings Support section, clean action-free headers, real overlay back stack & left-side Home notification bell (`SettingsHomeScreen.kt`, `SettingsSubScreens.kt`, `SettingsAboutSubScreen.kt`, `CommunityCreditsScreen.kt`, `DevDeviceAndUserAgentScreens.kt`, `DevPageSourceScreen.kt`, `DevJsConsoleScreen.kt`, `DevErrorLogScreen.kt`, `BrowserAlertsScreen.kt`, `DownloadsScreen.kt`, `HistoryScreen.kt`, `BookmarksScreen.kt`, `ReadingListScreen.kt`, `ChromeToolbarNewTabRow.kt`, `OverlayBackStack.kt`, `BrowserViewModel.kt`, `BrowserViewModelDataAndOverlays.kt`, `BrowserAppOverlaysHost.kt`, `SettingsHeaderPinnedTest.kt`, `HomeAndToolbarComposeTest.kt`, `OverlayBackStackTest.kt`):**
  - Moved **Help & support** out of the top of Settings into the bottom **Support & feedback** section (after **Advanced**).
  - Removed all right-side action buttons from `ExpressiveTopHeader` across 12 screens (`About Bansify`, `Community credits`, `Device info`, `Page source`, `JS console`, `Network log`, `Crash logs`, `Browser alerts`, `Downloads`, `History`, `Bookmarks`, `Reading list`), relocating unique actions cleanly into each screen body (`Copy build info`, `Refresh`, `Copy all`, `Clear`, `Download settings`) while removing duplicates already exposed by FABs/banners.
  - Added a pure `OverlayBackStack` state machine in `BrowserViewModel` so hardware Back and in-UI back buttons always return to the exact caller screen (including direct Home/Omnibox shortcuts to Settings sub-screens, nested Settings paths like `Performance → Usage Insights`, and cross-overlay jumps like `TabSwitcher → Settings`, `History → DeleteBrowsingData`, `Bookmarks → Sync`, `Downloads → Downloads Settings`, and `BrowserAlerts → Notifications`).
  - Moved the mobile Home notification bell (`toolbar_browser_notifications_button`) from the right side to the left side right beside the Profile switcher icon when `searchBarPosition == BOTTOM`.
- **Pinned headers across Settings & Support screens & removed header `?` icon (`SettingsHomeScreen.kt`, `SettingsHomeComponents.kt`, `SettingsSubScreens.kt`, `PerformanceSettingsScreen.kt`, `UsageInsightsScreen.kt`, `BansifyServicesSettingsScreen.kt`, `BansifyAccountScreen.kt`, `ExtensionsScreen.kt`, `DeleteBrowsingDataScreen.kt`, `DeveloperOptionsScreens.kt`, `DevDeviceAndUserAgentScreens.kt`, `DevErrorLogScreen.kt`, `HelpSupportScreen.kt`, `FeedbackRatingScreen.kt`, `BugReportContributionScreen.kt`, `MyReportsScreen.kt`, `SettingsHeaderPinnedTest.kt`):**
  - Removed the right-side `?` (`settings_help_button`) icon from the main Settings header.
  - Pinned the header above the scrollable list across main Settings (where the search bar scrolls away cleanly under the fixed header) and all Settings, Account, Extensions, Performance, Usage Insights, Developer, and Support sub-screens while preserving the seamless ambient canvas background.
- **Bansify AI service, dedicated Bansify Services settings with warm cache, top-down mobile search suggestions & widget lint fix (`BrowserModels.kt`, `BansifyServicesPreferences.kt`, `BansifyServicesSettingsScreen.kt`, `ServiceGeckoSessionPool.kt`, `BrowserViewModelServices.kt`, `ChromeHomeServicesAndBookmarks.kt`, `ChromeHomeScreen.kt`, `DesktopHomeScreen.kt`, `OmniboxOverlay.kt`, `widget_search_bar.xml`, `ic_widget_*.xml`, `BansifyServicesSettingsTest.kt`, `ServiceHubTest.kt`, `HomeAndToolbarComposeTest.kt`):**
  - Replaced **Files** in the Home Bansify Services dock with **AI** (`https://ai.bansify.com/?embed=1`) and swapped **AI** and **Notes** so the dock displays `Mail · Drive · Accounts · AI · Pay · Notes`.
  - Replaced the Home Services card **"Learn More"** action with **"Service Settings"**, opening the dedicated `BansifyServicesScreen` with **warm in-memory session caching** (`ServiceGeckoSessionPool`, configurable limit `1/2/3/6`), **Open apps in** (`App mode` vs `Browser tab`), **Default & per-app Mobile / Desktop display mode**, **per-app Home dock visibility**, **Pull-to-refresh** toggle, **Clear Bansify app cache** (`clearCacheOnlyForHost` preserving sign-in cookies), and **Reset service settings** (plus existing cloud search switches). Excluded `bansify_services_prefs.xml` across `backup_rules.xml` & `data_extraction_rules.xml`.
  - Kept the mobile search pill anchored at the bottom above the keyboard (`imePadding()`) while switching `OmniboxOverlay` suggestions back to natural top-to-bottom scrollable order (`reverseLayout = false`).
  - Fixed the GitHub Actions `lintDebug` `UseAppTint` error in `widget_search_bar.xml` by replacing all three `android:tint` attributes with dedicated pre-tinted vector drawables (`ic_widget_search`, `ic_widget_mic`, `ic_widget_incognito`) that also render properly inside launcher `RemoteViews`.
- **Removed floating TV quick control pill, defaulted mobile Home search bar to bottom, reversed mobile Search screen above keyboard & refined Home header (`TvPointerOverlay.kt`, `TvSettingsScreen.kt`, `BrowserModels.kt`, `BrowserPreferences.kt`, `BrowserPreferencesFastBoot.kt`, `OmniboxOverlay.kt`, `ChromeToolbarNewTabRow.kt`, `ChromeHomeScreen.kt`, `SettingsPersistenceTest.kt`, `HomeAndToolbarComposeTest.kt`):**
  - Removed the persistent floating bottom TV pill (`TvQuickControlHud` / `Pointer`, arrows, TV settings shortcut) and its obsolete `"Show TV quick control bar"` toggle in `TvSettingsScreen.kt` (defaulting `tvShowQuickBar = false` while keeping DataStore/sync compatibility). Android TV settings remain cleanly accessible under **Settings → Device & display** when Android TV mode is active/selected.
  - Changed the default mobile Home search bar placement from `SearchBarPosition.TOP` to `SearchBarPosition.BOTTOM` (existing user-saved preferences continue to be respected).
  - Reversed the mobile search overlay (`OmniboxOverlay.kt`) so the rounded omnibox pill anchors at the bottom directly above the keyboard (`imePadding()`), while the scrollable suggestion list (`reverseLayout = true`) stacks upward with the best match closest to the pill and inverted card outer corner rounding (`DesktopOmniboxPopup` unchanged).
  - Updated the mobile Home header (`ChromeToolbarNewTabRow.kt`) when `searchBarPosition == BOTTOM` to drop the redundant Home button, place **Profile** on the left (or the Incognito badge in Incognito) and **Notifications** on the right, and added vertical breathing space (`28 dp` / `18 dp`) between the header and the `Bansify Browser` wordmark in `ChromeHomeScreen.kt`.

### Fixed
- **Header back button & title alignment on Performance & Usage Insights screens (`PerformanceSettingsScreen.kt`, `UsageInsightsScreen.kt`):**
  - Passed `inScrollableList = true` to `ExpressivePastelHeroHeader` and matched `LazyColumn` `contentPadding` (`start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp`) to remove double status-bar and horizontal inset padding, matching all other Settings sub-screens.
- **GitHub Actions `lintDebug` `StateFlowValueCalledInComposition` fix & automated CI lint pre-checks (`PerformanceAndInsightsTest.kt`, `scripts/check_ai_guardrails.py`):**
  - Replaced direct `store.version.value` inside `composeRule.setContent` with `store.version.collectAsState()` in `PerformanceAndInsightsTest.kt`.
  - Added Check 7 (`check_ci_lint_prechecks`) to `scripts/check_ai_guardrails.py` to catch `android:tint` in XML layouts (`UseAppTint`), missing `inScrollableList = true` on `ExpressivePastelHeroHeader`/`ExpressiveTopHeader` inside `LazyColumn` items, `@Config(sdk >= 35)` (JDK 17 Robolectric compatibility), and `StateFlow.value` reads inside `setContent { ... }` in `< 1s` before pushing.
- **GitHub Actions `Unit Tests` JDK 17 compatibility & Omnibox key safety (`UpdateInstallMethodComposeTest.kt`, `HomeAndToolbarComposeTest.kt`, `BookmarksAndRecoveryComposeTest.kt`, `DownloadFileHelperTest.kt`, `OmniboxState.kt`):**
  - Pinned the four `@Config(sdk = [36])` Robolectric test suites down to `@Config(sdk = [34])` to match `robolectric.properties` and the other 18 Robolectric suites. Android SDK 36 sandboxes require Java 21, which caused `Quality Gate / Unit Tests` on GitHub Actions (JDK 17) to fail even though local JDK 21 runs passed.
  - Deduplicated `recentSearches` in `OmniboxState.kt` before building `LazyColumn` items so duplicate entries cannot trigger duplicate-key runtime exceptions.

### Added
- **Six zero-bloat competitive browser features (`ReaderTtsController.kt`, `SiteViewPreferencesStore.kt`, `GeckoResumableDownloadHelper.kt`, `UrlUtils.kt`, `BansifySearchWidgetProvider.kt`, `QrCodeMatrix.kt`, `ShareQrDialog.kt`, `QrCodeMatrixTest.kt`, `CompetitiveFeaturesUnitTest.kt`, `CompetitiveFeaturesComposeTest.kt`):**
  - **Listen to Page (Reading Mode TTS):** offline Android `TextToSpeech` playback controls (play/pause/prev/next/stop, speed `0.75x–2.0x`), active paragraph highlight, tap-to-seek, and auto-scroll inside `ReadingModeOverlay.kt`.
  - **Per-site Desktop Mode & Force Dark exemptions:** device-local `SiteViewPreferencesStore` (excluded in `backup_rules.xml` & `data_extraction_rules.xml`) with tri-state (`Default / On / Off`) chips in `PageInfoBottomSheet`, applied live to GeckoView `dark_mode.js` and navigation.
  - **Downloads pause/resume & category filters:** expanded filter chips (`All`, `Pages`, `Images`, `Videos`, `Audio`, `Documents`, `APKs`, `Archives`, `Other`) and HTTP `Range: bytes=<offset>-` `.part` resume with MediaStore promotion (`GeckoResumableDownloadHelper.kt`, no Room schema change).
  - **Auto-strip tracking links:** pure `UrlUtils.stripTrackingParameters(url)` with persisted **Privacy & Security** toggle (`stripTrackingParamsEnabled`, default `false`) applied to Copy, Share, and navigation without breaking functional/OAuth query parameters.
  - **Home Screen Search Widget:** zero-dependency `BansifySearchWidgetProvider` AppWidget with Search, Voice Search, and Incognito shortcuts.
  - **Share page as QR code:** pure-Kotlin ISO/IEC 18004 QR encoder (`QrCodeMatrix.kt`, Byte mode, ECC M, Versions 1–12) and Compose `Canvas` `ShareQrDialog` launched from the overflow menu and `PageInfoBottomSheet`.
- **Built-in on-device page translation via GeckoView 162 `TranslationsController` (`GeckoTranslationModels.kt`, `GeckoTranslationController.kt`, `BrowserViewModelTranslation.kt`, `TranslatePageSheet.kt`, `TranslationSettingsScreen.kt`, `TranslationPlannerTest.kt`, `TranslateUiComposeTest.kt`):**
  - Integrated Mozilla GeckoView's native `TranslationsController` (`RuntimeTranslation` + `SessionTranslation` + `SessionTranslation.Delegate`) with **zero APK bloat, zero extra permissions, and zero cloud uploads** — language packs download lazily on first use and run completely on-device.
  - Added a **Translate** action in the 3-dot overflow menu (`ChromeOverflowMenu`), opening the Material 3 `TranslatePageSheet` with auto-detected source language, searchable target language picker + quick chips, language swap, estimated offline download size, live progress bar, **Show original** restore, error retry, and a direct shortcut to offline packs.
  - Added **Settings → Page translation** (`SettingsSubScreen.TRANSLATION_MODELS`) to inspect local storage usage, search available languages, and download/delete individual or all offline language packs.
- **User-selectable update install method with Shizuku support (`IShizukuApkInstaller.aidl`, `ShizukuInstallerUserService.kt`, `ShizukuInstaller.kt`, `UpdateInstallPlanner.kt`, `UpdatePreferences.kt`, `UpdateInstallMethodSelector.kt`, `UpdateSection.kt`, `UpdateAvailableSheet.kt`, `BrowserViewModelUpdates.kt`, `UpdateInstallPlannerTest.kt`, `UpdateInstallMethodComposeTest.kt`):**
  - Added a persisted `UpdateInstallMethod` choice (**Auto**, **System**, **Shizuku**, **GitHub**) under **Settings → About → Updates** and in the **Update Available** sheet (gated behind `BuildConfig.SELF_UPDATE_ENABLED` for Play policy compliance), complete with live Shizuku status badge, one-tap permission prompt, and TV D-pad focus support (`48 dp` minimum touch targets).
  - Implemented real **Shizuku 13.1.5** APK installation via `Shizuku.bindUserService` + AIDL (`IShizukuApkInstaller`) streaming the verified APK over `ParcelFileDescriptor` directly into `ProcessBuilder("pm", "install", "-r", "-S", ...)` — no private `newProcess` reflection, no shell command injection, and full `NonCancellable` unbind cleanup.
  - Added `UpdateInstallPlanner` pure decision logic: **Auto** prefers Shizuku when running on Android TV or when direct "Install unknown apps" is disabled, falls back cleanly to the system installer otherwise, and never discards a downloaded APK if Shizuku fails or needs permission.
  - Parked **Phase 9B.2+** refactoring in `docs/AI_ARCHITECTURE_PLAN.md` while shifting focus to Android TV.
- **Android Desktop dashboard homepage & floating omnibox suggestions (`DesktopHomeScreen.kt`, `DesktopOmniboxPopup.kt`, `OmniboxState.kt`, `OmniboxSuggestionsHelper.kt`, `OmniboxOverlay.kt`, `OmniboxSuggestionRows.kt`, `BrowserApp.kt`, `BrowserAppMainScaffold.kt`, `BrowserAppOverlaysHost.kt`, `DesktopOmniboxAndHomeTest.kt`):**
  - Added a dedicated `DesktopHomeScreen` layout when `DeviceFormFactor.DESKTOP` is active, keeping Bansify's existing header bar and Material 3 design system while organizing the body into a centered hero + constrained search pill (`680 dp` max), a responsive two-column workspace grid (Shortcuts & Bookmarks on the left; Bansify Services & Quick Access on the right, collapsing cleanly below `900 dp`), and a multi-column Daily Discover news grid (`2/3/4` columns) with smooth mouse-wheel scrolling.
  - Added a floating `DesktopOmniboxPopup` dropdown anchored directly below `TabletTabStrip` with a soft dismissible scrim over the active webpage/homepage instead of a full-screen opaque overlay, plus `↑↓` / `Enter` / `Esc` keyboard navigation and highlighted suggestion rows. Extracted shared input state, inline domain autocomplete, and live suggestion ranking into `OmniboxState.kt` and pure-Kotlin `OmniboxSuggestionsHelper.kt`.
- **Phase 6 continuous 9.0+ AI engineering protocol (`docs/AI_PLAYBOOK.md`, `AGENTS.md` §§16–17, `docs/README.md`, `docs/CODE_MAP.md`, `docs/CODE_STYLE.md`, `docs/AI_ARCHITECTURE_PLAN.md`, `.github/PULL_REQUEST_TEMPLATE.md`):** codified the 6-step feature/fix loop, **auto-fix vs ask-first triage matrix** (minor bugs & rule breaches fixed automatically; serious/security/protected changes escalated honestly with impact + recommendation), **autonomous file-splitting protocol** (no waiting for approval on > 800L breaches), zero-regression checklist, and mandatory pre-finish verification gate (`check_ai_guardrails.py` + compile + tests + doc sync).
- **Phase 5 automated AI guardrails (`scripts/check_ai_guardrails.py`, `AGENTS.md`, `docs/CODE_MAP.md`, `docs/AI_ARCHITECTURE_PLAN.md`):** added a standalone stdlib verification script (**PASS in 0.94s**) enforcing file-size ceilings (`0` > 800L across `263` Kotlin files), `catch (Throwable)` cancellation/VM-error safety (`24` blocks, `3` documented allowlist entries, `0` unguarded), Room DB migration completeness (`version = 9`, `MIGRATION_1_2`..`MIGRATION_8_9`, zero `fallbackToDestructiveMigration`), sync history exclusion (`8` `sync/` files, `0` violations), backup/device-transfer 3-way XML parity (`22` excludes, all `11` SharedPreferences & `5` DataStore stores classified), and UA/ETP invariants. Left `.github/workflows/*` untouched pending explicit approval (`AGENTS.md` §2).

### Changed
- **Phase 9B.1 AI-readiness hardening — cancellation-safe `suspendRunCatching` & first Compose/Robolectric UI tests (`SuspendRunCatching.kt`, `BansifyOAuth.kt`, `RealBansifyAccountProvider.kt`, `CommunityReportApi.kt`, `BrowserPreferences.kt`, `DiscoverFeedRepository.kt`, `GitHubCommunityRepository.kt`, `SuspendRunCatchingTest.kt`, `HomeAndToolbarComposeTest.kt`, `BookmarksAndRecoveryComposeTest.kt`, `docs/CODE_MAP.md`, `docs/AI_ARCHITECTURE_PLAN.md`):**
  - Added `util/SuspendRunCatching.kt` (`suspendRunCatching`) that rethrows `CancellationException` and `VirtualMachineError` while wrapping normal exceptions as `Result.failure`, and replaced **15** critical `runCatching` calls inside `suspend` functions across OAuth, Account, Reports, Preferences, Discover feed, and GitHub community flows (`runCatching: 904→889`).
  - Added the repo's first Robolectric Compose UI tests (`HomeAndToolbarComposeTest.kt` for mobile & TV Toolbar/Home, `BookmarksAndRecoveryComposeTest.kt` for Recovery Key badges, 24-word TalkBack grid, and Bookmarks) plus `SuspendRunCatchingTest.kt` (**41 suites, 249/249 passing**).
  - Verified `python3 scripts/check_ai_guardrails.py` (**PASS in 1.10s** — `files=291, over_800=0, over_700=0, over_500=49, avg_lines=344, inline_fqn=0, runCatching=889, catch(Throwable)=25/25 guarded`), `compile_applet`, and `:app:testDebugUnitTest`; updated honest scorecard to **8.9/10**.
- **Phase 9A AI-readiness refactor — zero `>700L` files, zero inline FQNs & expanded contract tests (`BrowserPreferences.kt`, `BrowserPreferencesFastBoot.kt`, `UrlUtils.kt`, `ExternalAppLinkResolver.kt`, `FilePickerHelper.kt`, `FilePickerStagingAndMeta.kt`, `CrashRecoveryActivity.kt`, `CrashRecoveryScreen.kt`, `CrashRecoveryStackViewer.kt`, `SyncApi.kt`, `SyncApiJsonCodec.kt`, `UserscriptManager.kt`, `UserscriptStoreAndParser.kt`, `BansifyCrashGuardian.kt`, `ArchitectureInvariantsContractTest.kt`, `scripts/check_ai_guardrails.py`, `docs/CODE_MAP.md`, `docs/AI_ARCHITECTURE_PLAN.md`):**
  - Split all 6 remaining `>700L` files into focused collaborators with zero public API breaks: `BrowserPreferences.kt` (`763→482L`, + `BrowserPreferencesFastBoot.kt` `286L`), `UrlUtils.kt` (`404L`, + `ExternalAppLinkResolver.kt` `353L`), `FilePickerHelper.kt` (`479L`, + `FilePickerStagingAndMeta.kt` `285L`), `CrashRecoveryActivity.kt` (`89L`, + `CrashRecoveryScreen.kt` `529L`, `CrashRecoveryStackViewer.kt` `134L`), `SyncApi.kt` (`497L`, + `SyncApiJsonCodec.kt` `223L`), and `UserscriptManager.kt` (`526L`, + `UserscriptStoreAndParser.kt` `203L`).
  - Replaced all remaining **139** inline `com.bansify.browser.*` code FQNs across 46 files (`inline_fqn: 164→0`), updated `scripts/check_ai_guardrails.py` to strip quoted string literals so Intent action/extra strings are not false positives, restored full class names inside `BansifyCrashGuardian.kt`'s sample stack trace raw string, and expanded `ArchitectureInvariantsContractTest.kt` to cover `SyncApiJsonCodec.kt`, `UserscriptStoreAndParser.kt`, and `FilePickerStagingAndMeta.kt`.
  - Metrics improved to `files=290, over_800=0, over_700=0, over_500=49, avg_lines=345, max=698L (DevErrorLogScreen.kt), inline_fqn=0, runCatching=904`. Verified `python3 scripts/check_ai_guardrails.py` (**PASS in 1.20s**), `compile_applet`, and `:app:testDebugUnitTest` (**38 suites, 238/238 passing, 0 failures, 0 errors, 0 skipped**); updated honest scorecard to **8.7/10**.
- **Phase 8 AI-readiness refactor — `HomeScreen` prop-bundling, `>700L` UI splits & top FQN cleanup (`HomeScreenModels.kt`, `ChromeHomeScreen.kt`, `DesktopHomeScreen.kt`, `BrowserAppMainScaffold.kt`, `RecoveryKeyScreens.kt`, `RecoveryKeyComponents.kt`, `BookmarksScreen.kt`, `BookmarksDragOverlay.kt`, `MainActivity.kt`, `BrowserAppDialogsHost.kt`, `BrowserViewModel.kt`, `BrowserViewModelInit.kt`, `SettingsScreen.kt`, `BrowserAppOverlaysHost.kt`, `BrowserApp.kt`, `docs/CODE_MAP.md`, `docs/AI_ARCHITECTURE_PLAN.md`):**
  - Bundled shared `ChromeHomeScreen` (`488L`) and `DesktopHomeScreen` (`497L`) callbacks and discover props into `@Immutable` `HomeScreenActions` and `HomeScreenDiscoverProps` (`HomeScreenModels.kt`, `45L`), eliminating duplication in `BrowserAppMainScaffold.kt` (`605L`).
  - Split `RecoveryKeyScreens.kt` (`757→604L`, + `RecoveryKeyComponents.kt` `173L`; reused shared `ui.tv.findActivity()`) and `BookmarksScreen.kt` (`726→562L`, + `BookmarksDragOverlay.kt` `233L`; removed 6 unused imports).
  - Replaced **150** inline `com.bansify.browser.*` FQNs with explicit sorted imports across the top 7 hotspot files (`MainActivity.kt`, `BrowserAppDialogsHost.kt`, `BrowserViewModel.kt`, `BrowserViewModelInit.kt`, `SettingsScreen.kt`, `BrowserAppOverlaysHost.kt`, `BrowserApp.kt`), dropping `inline_fqn` from **314→164 (-47.8%)**, `over_700` from **8→6**, `over_500` from **55→53**, and `avg_lines` from **356→353L** (`283` files, `0` > 800L). Verified `check_ai_guardrails.py` (**PASS in 1.57s**), `compile_applet`, and `:app:testDebugUnitTest` (**38 suites, 238/238 passing**); updated honest scorecard to **8.5/10**.
- **Phase 7 AI-readiness refactor — `ChromeToolbar` prop-bundling, top-file splits & guardrail telemetry (`ChromeToolbarModels.kt`, `ChromeToolbar.kt`, `ChromeToolbarNewTabRow.kt`, `ChromeToolbarWebPageRow.kt`, `ChromeToolbarGesturesAndMenus.kt`, `ChromeToolbarPopupMenus.kt`, `BrowserAppMainScaffold.kt`, `BrowserAppToolbarBinder.kt`, `ChromeHomeScreen.kt`, `ChromeHomeDiscoverSection.kt`, `ChromeHomeDialogs.kt`, `TabSwitcherScreen.kt`, `TabSwitcherDragOverlay.kt`, `scripts/check_ai_guardrails.py`, `docs/AI_ARCHITECTURE_PLAN.md`, `docs/CODE_MAP.md`):**
  - Bundled `ChromeToolbar`'s ~58 parameters into `@Immutable` `ChromeToolbarState`, `ChromeToolbarSwipeState`, `ChromeToolbarActions`, and internal `ChromeToolbarRowChrome` (`ChromeToolbar`: 8 params, `ChromeToolbarNewTabRow`: 5 params, `ChromeToolbarWebPageRow`: 10 params), and extracted scaffold callback wiring into `BrowserAppToolbarBinder.kt` while replacing inline FQNs in touched files.
  - Decomposed the 4 largest UI files: `ChromeHomeScreen.kt` (`797→512L`, + `ChromeHomeDiscoverSection.kt`, `ChromeHomeDialogs.kt`), `ChromeToolbarGesturesAndMenus.kt` (`764→426L`, + `ChromeToolbarPopupMenus.kt`), `BrowserAppMainScaffold.kt` (`762→612L`), and `TabSwitcherScreen.kt` (`774→696L`, + `TabSwitcherDragOverlay.kt`), dropping `>700L` files from `12→8`, max file size from `797L→763L`, and average file size to `356L` (`280` files, `0` > 800L).
  - Added non-failing `[INFO]` health metrics (`avg_lines`, `over_700`, `inline_fqn`, `runCatching`) to `scripts/check_ai_guardrails.py` and updated `docs/AI_ARCHITECTURE_PLAN.md` with an honest scorecard (`7.4 → 8.1/10`).
- **CI guardrail gate & `ChromeToolbar.kt` decomposition (`.github/workflows/quality.yml`, `ChromeToolbar.kt`, `ChromeToolbarNewTabRow.kt`, `ChromeToolbarWebPageRow.kt`):** wired `python3 scripts/check_ai_guardrails.py` into the `rules` job and `push`/`pull_request` path filters of `.github/workflows/quality.yml` (explicitly approved per `AGENTS.md` §2), and split `ChromeToolbar.kt` (`799→378L`) into `ChromeToolbarNewTabRow.kt` (`242L`) and `ChromeToolbarWebPageRow.kt` (`456L`) with zero API, gesture, `testTag`, or UI behavior changes (`265` Kotlin files, `0` > 800L, `56` > 500L, max `795L`). Verified `python3 scripts/check_ai_guardrails.py` (**PASS in 1.42s**), `compile_applet`, and `:app:testDebugUnitTest` (**33 suites, 206/206 passing, 0 failures, 0 errors, 0 skipped**).
- **Phase 4 architecture refactor — eliminated all remaining 15 files > 800 lines (`0` left repo-wide across `263` Kotlin files, `OVER500=57`):** split `WebNotificationManager.kt` (`923→440L`), `ExtensionActionController.kt` (`896→512L`), `GeckoDownloadHelper.kt` (`824→327L`), `BrowserApp.kt` (`891→514L`), `TabletTabStrip.kt` (`922→379L`), `FileUploadChooserSheet.kt` (`887→511L`), `NativeVideoPlayerOverlay.kt` (`856→475L`), `InAppDocumentViewerOverlay.kt` (`825→449L`), `ChromeHomeWidgets.kt` (`1,247→350L`), `ExtensionsScreen.kt` (`1,233→428L`), `BrowserAlertsScreen.kt` (`1,111→488L`), `CommunityCreditsScreen.kt` (`1,031→370L`), `SettingsAppearanceSubScreens.kt` (`1,049→491L`), `SettingsBasicsSubScreens.kt` (`922→362L`), and `SettingsGeneralSubScreens.kt` (`848→440L`) into `38` cohesive same-package files (`126–515L` each) with zero public API or UI behavior changes. Expanded `ArchitectureInvariantsContractTest` to cover `GeckoDownloadStreamWriter.kt`, updated `docs/CODE_MAP.md` & `docs/AI_ARCHITECTURE_PLAN.md`, and verified `compile_applet` + `:app:testDebugUnitTest` (**33 suites, 206/206 passing, 0 failures, 0 errors, 0 skipped**).

### Fixed
- **Android TV hybrid navigation & mobile Home layout with header search bar (`TvFocusAndMotion.kt`, `TvRemoteKeyHandler.kt`, `TvPointerController.kt`, `TvPointerOverlay.kt`, `BrowserApp.kt`, `BrowserAppMainScaffold.kt`, `ChromeToolbar.kt`, `ChromeToolbarNewTabRow.kt`, `ChromeToolbarWebPageRow.kt`, `ChromeHomeScreen.kt`, `TvModeHelpersTest.kt`):**
  - Switched Android TV mode off the PC-style `TabletTabStrip` (`isTabletLayout = false` for `ANDROID_TV`) so TV uses the mobile layout without top tabs, while keeping the chrome bar at the top.
  - Added a focusable rounded-pill Search bar inside the TV Home header right between **Home** and **Profile** (with optional voice search button), and hid the duplicate inline/bottom Home search pill via `hideInlineSearchBar = isTvMode`.
  - Implemented hybrid D-pad + pointer navigation: Home, overlays, IME, and the top header stay in crisp native D-pad focus mode with the pointer hidden; pressing `DPAD_DOWN` on an active webpage spawns the virtual pointer cleanly below the header with edge scrolling; pressing/holding `DPAD_UP` at the top edge scrolls the webpage up while `scrollY > 0`, and returns focus to the header URL pill only once the page reaches the top (`scrollY <= 0`).
- **Downloaded video MIME persistence, stale `content://` fallback & in-app local playback (`DownloadFileHelper.kt`, `GeckoDownloadHelper.kt`, `GeckoDownloadStreamWriter.kt`, `BrowserViewModelDownloadFiles.kt`, `NativeVideoPlayerOverlay.kt`, `DownloadFileHelperTest.kt`):**
  - Resolved concrete extension-based storage MIME types (`DownloadFileHelper.resolveStorageMimeType`) before writing downloads to `DownloadManager` or `MediaStore.Downloads`, preventing videos served with blank/`application/octet-stream` headers from being saved unplayable in external Files/Downloads apps.
  - Verified `content://` URI readability (`canOpenReadableUri`) before returning cached `localPath` entries or `DownloadManager` candidates so stale/inaccessible URIs fall through to `DownloadManager` or public `Downloads/` recovery, and updated Room `localPath` whenever recovery yields a new path.
  - Enabled local `content://`/`file://` playback inside `NativeVideoPlayerOverlay` (without attaching HTTP headers or touching active tab DOM video controls) as an automatic fallback when no external video player app can open a downloaded video.
- **Bug report `FlowRow` `NoSuchMethodError` crash & Firefox-style smooth mouse-wheel scrolling (`gradle/libs.versions.toml`, `MouseScrollConfig.kt`, `GeckoRuntimeProvider.kt`, `GeckoViewContainer.kt`, `DesktopToolbarExtras.kt`, `MouseScrollConfigTest.kt`):**
  - Fixed the `NoSuchMethodError` when opening **Report bug** (`BugReportContributionScreen`) and other `FlowRow` screens by upgrading `composeBom` from `2024.09.00` to `2026.04.01`. Previously, `geckoview:162` transitively pulled `androidx.lifecycle:2.11.0` → `compose.ui/runtime:1.11.0` (and `foundation-layout:1.10.0` in debug runtime), causing code compiled against `foundation-layout:1.7.0`'s removed `FlowRow(...)` signature to crash at runtime. All compile/runtime classpaths now align on Compose `1.11.0` / Material3 `1.4.0`.
  - Enabled Gecko's native Mass-Spring-Damper (MSD) smooth mouse-wheel scrolling physics via `geckoview-scroll-config.yaml` (`configFilePath` in `GeckoRuntimeProvider`) and applied a density-aware `PanZoomController.setScrollFactor(...)` in `BansifyGeckoView.setSession` / `onAttachedToWindow` (`MouseScrollConfig.computeGeckoWheelScrollFactorPx`, preventing GeckoView's ~12 dp fallback while matching desktop wheel step travel).
  - Upgraded `Modifier.desktopMouseDragAndWheelScroll` for Compose screens (Home, lists) to accumulate wheel deltas through a frame-synced `SmoothWheelAccumulator` exponential-damping loop instead of jumping instantaneously with raw `dispatchRawDelta`.
- **Edge-swipe tab switching, undistorted previews, Chrome-style nav bar & card badge wrapping (`EdgeSwipeTabZones.kt`, `ThumbnailAndColorHelpers.kt`, `GeckoSessionDisplayControls.kt`, `BrowserAppMainScaffold.kt`, `TabSwitcherScreen.kt`, `TabSwitcherCards.kt`, `TabThumbnailFallback.kt`, `SoundVibrationCategoriesSection.kt`, `ExtensionCards.kt`, `UserscriptDialogs.kt`, `BrowserModels.kt`, `BrowserPreferences.kt`, `SettingsBasicsSubScreens.kt`, `UiPolishHelpersTest.kt`):**
  - Added dual left/right inward edge-swipe zones (`EdgeSwipeTabZones`, subtle pull-pill indicator) on both Home and webpages to open the Tab Switcher, plus non-conflicting edge-swipe and top-bar horizontal swipe inside the Tab Switcher to return to the last active tab without interfering with tab card swipe-to-dismiss; added a persistent `edgeSwipeTabsEnabled` toggle (default **ON**) under Settings → Address bar.
  - Fixed vertically squished tab previews on tall phones (e.g., 20:9) by top-cropping before uniform scaling via `computeThumbnailCropPlan` and switching thumbnail rendering to `ContentScale.Crop` (`Alignment.TopCenter`).
  - Matched the Android system navigation bar background and light/dark icon contrast to the rendered webpage's bottom edge color when the address bar sits at the top (Chrome-style), restoring theme icons whenever an overlay opens.
  - Fixed vertically wrapping `HAPTIC: ...` / `AUDIO ONLY`, `Default`, and `vX.Y` badges inflating card heights on the Sounds & Haptics, Extensions, and Userscripts screens by adding `Modifier.weight(1f, fill = false)` on titles and `maxLines = 1, softWrap = false` on badges.
- **Android TV mode navigation, virtual pointer, desktop default & D-pad focus polish (`ui/tv/*`, `viewmodel/BrowserViewModel*.kt`, `ui/BrowserApp.kt`, `ui/screens/settings/TvSettingsScreen.kt`, `TvSettingsCustomizationCards.kt`, `TvModeHelpersTest.kt`):**
  - Wired the previously unused `tvForceDesktopSite` toggle via `shouldDefaultToDesktopSite` / `effectiveDefaultDesktopSite` so new, fallback, and live-toggled tabs load desktop layouts automatically in Android TV mode without affecting phone/tablet/desktop.
  - Fixed stuck pressed states by sending `ACTION_CANCEL` when cancelling pending pointer taps/long-presses, added `ACTION_HOVER_MOVE` mouse events for CSS `:hover` menus, replaced tiny per-frame wheel deltas with `TvScrollAccumulator` for smooth edge auto-scrolling, and added `Context.findActivity()` unwrapping for `ContextWrapper` safety.
  - Fixed stuck keyboard-paused pointer state by syncing `WindowInsets.isImeVisible` reactively, prevented orphan `KEYCODE_ENTER` `ACTION_UP` ghost clicks after soft-keyboard submit, added `KEYCODE_BUTTON_SELECT` mapping, and replaced idle 60fps `withFrameNanos` polling with an event-driven physics loop + `delay()` auto-hide timer.
  - Added `48.dp` minimum interactive touch targets and crisp TV D-pad focus rings across the TV Quick Control HUD, pointer style cards, color swatches, and choice chips; updated `TvSettingsScreen` copy/legend and added `TvModeHelpersTest`.
- **Phase 5 cancellation & `VirtualMachineError` catch hardening (`GeckoFaviconFetcher.kt`, `SearchSuggestionsClient.kt`, `DeveloperModeTools.kt`, `GeckoActivityDelegateBridge.kt`, `ServiceScreenGecko.kt`):** prevented cancelled favicon fetches from being poisoned into `failedOrigins` and rethrew `CancellationException` / `VirtualMachineError` cleanly (`GeckoActivityDelegateBridge.kt` keeps `CancellationException` routed to `GeckoResult` as `CANCELLED` while rethrowing `VirtualMachineError`). Verified `python3 scripts/check_ai_guardrails.py` (**PASS in 0.94s**), `compile_applet`, and `:app:testDebugUnitTest` (**33 suites, 206/206 passing, 0 failures, 0 errors, 0 skipped**).
- **Backup privacy exclusions, engine error safety & passkey protection (`backup_rules.xml`, `data_extraction_rules.xml`, `GeckoSessionRegistry.kt`, `GeckoRuntimeProvider.kt`, `GeckoDownloadHelper.kt`, `UserscriptManager.kt`, `ExtensionManager.kt`, `SyncEngine.kt`, `BrowserViewModelAccountAndVault.kt`, `PasskeyCrypto.kt`, `SettingsPasskeysSection.kt`, `password_bridge.js`, `background.js`, `manifest.json`, `EngineCookieSyncBridge.kt`):**
  - Excluded `bansify_recovery_vault_v1.xml`, `bansify_report_tracking.xml`, `bansify_boot_cache.xml`, `bansify_recent_uploads.xml`, `bansify_support_store.xml`, `bansify_gecko_ext_prefs.xml`, and `datastore/site_permissions.preferences_pb` from Android Auto Backup and device-to-device transfer rules.
  - Guarded `catch (t: Throwable)` blocks across GeckoView session/runtime/download/extension/userscript helpers, `SyncEngine`, and `BrowserViewModelAccountAndVault` so `CancellationException` and `VirtualMachineError` are never swallowed and failures log cleanly.
  - Set `setInvalidatedByBiometricEnrollment(false)` for newly created hardware passkeys (keeping `setUserAuthenticationRequired(true)` intact) so enrolling an extra fingerprint no longer wipes non-exportable passkeys; added a device-only backup notice and inline unavailable-key badge in `SettingsPasskeysSection`.
  - Enabled password capture/autofill on loopback HTTP (`http://localhost`, `http://127.0.0.1`) matching `passkey_bridge.js` secure-context rules while keeping public HTTP strictly blocked.
- **Autofill, Password Manager & Passkey hardening (`CredentialOriginMatcher.kt`, `BansifyAutofillService.kt`, `AutofillAuthActivity.kt`, `BansifyCredentialProviderService.kt`, `CredentialProviderTrampolineActivity.kt`, `PasskeyVaultBridge.kt`, `PasskeyPromptSheet.kt`, `BrowserDao.kt`, `BrowserProfileStore.kt`):**
  - Added `www.` / subdomain-safe website matching (rejecting bare public suffixes like `github.io`), exact `androidapp://<package>` native-app matching (preventing website password leakage to lookalike apps), and `neverSavePasswordOrigins` enforcement in `BansifyAutofillService`.
  - Scoped all passkey and password reads/writes across `PasskeyVaultBridge`, `BansifyCredentialProviderService`, `CredentialProviderTrampolineActivity`, and `BansifyAutofillService` to the active browser profile via `BrowserProfileStore.getActiveProfileId`.
  - Replaced full-table Flow scans with a direct `BrowserDao.getCredentialById` query, gated `ACTION_CREATE_PASSWORD` behind device unlock when screen lock is enabled, and added clear cancellation feedback when unlock is dismissed in `PasskeyPromptSheet`.
- **Android Lint blocker & 5 reliability bug fixes (`ReportNotificationHelper.kt`, `CommunityReportApi.kt`, `ReportReplyCheckJobService.kt`, `BansifyApplication.kt`, `server/src/reportComments.js`, `ReportAndCrashHelpersTest.kt`):**
  - Fixed `[MissingPermission]` Android Lint error on `nm.notify(...)` and moved the `POST_NOTIFICATIONS` check *before* marking notification IDs as notified so unread alerts aren't permanently dropped, plus widened notification ID hash mask to reduce collisions and caught `SecurityException`.
  - Rethrew `CancellationException` before generic `Exception` catches in all 4 `CommunityReportApi` suspend calls so cancelled coroutines stop cleanly instead of surfacing false errors.
  - Fixed `ReportReplyCheckJobService` so `onStopJob` cancels only the active job (instead of permanently killing the service `CoroutineScope`), and re-scheduled background checks in `BansifyApplication.onCreate()` when enabled (since `setPersisted(false)` clears jobs after reboot/force-stop).
  - Updated `handleAdminPatchReport` (`server/src/reportComments.js`) so adding or changing `fixedInVersion` notifies the reporter even when `status` stays the same.
  - Added Robolectric unit tests (`ReportAndCrashHelpersTest.kt`) covering crash report sanitization and `ReportTrackingStore` CRUD, deduplication, capping, and poll intervals.
- **Unified HTTPS-Only mode & invalid IPv4 search fallback (`UrlUtils.kt`, `BrowserViewModelTabs.kt`, `SettingsPrivacyAndSiteSubScreens.kt`, `UrlUtilsTest.kt`):** collapsed the two overlapping HTTPS switches into a single unified HTTPS-Only control routed through GeckoView's native fallback prompt, and validated IPv4 octets (`0..255`) so invalid dotted quads (e.g., `999.999.999.999`) run a web search instead of opening an error page.
- **HTTPS-First broke loopback, LAN and mDNS addresses (`browser/UrlUtils.kt`):** typing `http://localhost:3000`, `http://192.168.1.1/admin`, `http://10.0.0.5:9090`, `http://[::1]:3000` or `http://nas.local` with HTTPS-First on (the default) silently rewrote the scheme to `https://`, so the router page, NAS or local dev server never loaded and there was no way back to `http` except turning the setting off. `resolveInputToUrl` now leaves loopback (`localhost`, `127.0.0.0/8`, `::1`), link-local (`169.254.0.0/16`, `fe80::/10`), private ranges (`10/8`, `172.16/12`, `192.168/16`), IPv6 unique-local (`fc00::/7`) and `.local` / `.lan` / `.internal` / `.home.arpa` hosts on `http`, while every public host is still upgraded. The implicit scheme guess uses the same rule, so `192.168.1.1` and `router.local` typed without a scheme open over `http` too. Covered by new `UrlUtilsTest` cases.
- **Instant native crash on `armeabi-v7a` devices & Android TV (`app/build.gradle.kts`, `BansifyApplication.kt`):**
  - Switched from extracting only `jni/armeabi-v7a/**` onto `geckoview-arm64-v8a` to the official multi-ABI `org.mozilla.geckoview:geckoview` artifact (with `splits.abi` and `ndk.abiFilters` keeping release APKs/AABs strictly `arm64-v8a` / `armeabi-v7a`). Previously, `armeabi-v7a` (and `x86_64`) builds shipped `arm64-v8a`'s `assets/omni.ja`, missing `armeabi-v7a/greprefs.js` and `defaults/pref/armeabi-v7a/geckoview-prefs.js`, causing GeckoView to close silently before the crash recovery screen could run. `assets/omni.ja` grows by only ~34 KB and `verifyReleaseApkSize` now verifies both ABIs' prefs are present.
  - Wrapped `GeckoSessionRegistry.onTrimMemory` forwarding in `runCatching` for low-RAM TV resilience.
- **GitHub CI compile & lint failures (`BrowserApp.kt`, `BrowserAppOverlaysHost.kt`, `SettingsAutofillHardeningSection.kt`, `NativeVideoPlayerOverlay.kt`):**
  - Fixed `Unresolved reference 'settings'` in `BrowserApp.kt` (moved `val settings` declaration above `voiceSearchPrompt`) plus 7 Android Lint errors (`LocalContextGetResourceValueCall` and `StateFlowValueCalledInComposition`).

### Added
- **Phase 1 safety-net contract tests (`ArchitectureInvariantsContractTest.kt`, `CoreRefactorSafetyNetTest.kt`, `UserAgentUtils.kt`):** locked backup/device-transfer exclusion parity, non-destructive Room DB migrations (`version = 9`), sync history privacy, `CancellationException` / `VirtualMachineError` safety, ETP main-frame safety, bot-verification UA/viewport parity, and pure helper contracts for `GeckoSessionRegistry`, `ExtensionManager`, `SyncEngine`, and `BrowserViewModelTabs` (**33 suites / 206 tests passing**); fixed a subtle `UserAgentUtils.toDesktop()` bug where a leading `Mobile` token stayed behind after stripping `Version/4.0 `.
- **AI-readiness docs & engineering guardrails (`AGENTS.md` §§11–15, `docs/CODE_MAP.md`, `docs/AI_ARCHITECTURE_PLAN.md`, `docs/README.md`, `docs/CODE_STYLE.md`):** completed Phase 0 of the 5.8/10 → 9.0+/10 AI-readiness roadmap — upgraded the file-size rule to a **250–500 line** sweet spot (**800** hard ceiling, banning fake splits), added mandatory read-before-edit routing via `docs/CODE_MAP.md`, test-lock-before-refactor and singleton/cancellation/backup hygiene rules, and tracked all 23 legacy files > 800 lines in `docs/AI_ARCHITECTURE_PLAN.md`.
- **1-tap anonymous crash report submit (`CrashRecoveryActivity.kt`, `CrashReportSubmitHelper.kt`):** sends sanitized app frames, exception class, and version metadata directly to `POST /v1/reports` from the isolated `:crash_recovery` process (URLs/emails/tokens stripped, zero third-party SDKs).
- **Optional zero-Firebase report reply checks (`ReportReplyCheckJobService.kt`, `BrowserModels.kt`, `BrowserPreferences.kt`, `SettingsNotificationPrivacyCard.kt`):** opt-in periodic (~6h) Android `JobScheduler` checker (default **OFF**, non-exported `BIND_JOB_SERVICE`) for replies and status updates on anonymously tracked reports — no Firebase, Play Services, or push tokens.
- **Upgraded community discussion & website UI (`MyReportsScreen.kt`, `MyReportDetailDialog.kt`, `web/src/components/ReportCard.jsx`, `ReportDetailModal.jsx`, `AdminAuthBar.jsx`, `Reports.jsx`, `styles.css`):** redesigned Android and web threads with status indicator pills, distinct `Bansify Team` vs Reporter chat bubbles with avatars, copyable report IDs, live character counters, unread dots, clamped card previews, and mobile bottom-sheet modal layout.
- **500–800 line source file rule (`AGENTS.md` §11, `docs/CODE_STYLE.md`)**: Documented the ≤500-line target and 800-line hard limit for source files.
- **Passkeys Provider & Password Manager Hardening (Parts B, C1–C5, D & E)**:
  - **Passkey provider on Android 14+ (Part B)**: Bansify now registers as an Android `CredentialProviderService` storing device-bound passkeys in Android Keystore (preferring StrongBox with TEE fallback, requiring screen lock verification, invalidated on new biometric enrollment, monotonic `signCount`).
  - **Smarter login saving & auto-save (C1–C2)**: Added an **Auto-save logins** switch that defaults **OFF** everywhere (never prompted during onboarding). When ON, confirmed logins save silently with an **Undo** snackbar. Login capture now tracks a SHA-256 hash only, waits for navigation or form removal without error markers, re-arms after failed attempts, ignores cross-origin redirects, skips `autocomplete="new-password"` until navigation, and separates **Not now** from **Never** (with a manageable blocked-sites list).
  - **Bottom-anchored autofill sheet (C3)**: Saved login suggestions now sit cleanly at the bottom above the keyboard (`imePadding`), showing up to 3 logins with visible origin plus **Use another password** and **Open password manager** actions.
  - **System-wide AutofillService (C4)**: Fill saved logins in other apps behind device unlock verification, independent of the default browser setting.
  - **CSV import & encrypted export (C5)**: Import logins from Chrome, Bitwarden, LastPass, or 1Password (deduplicated keeping newer entries, with summary counts). Export either as an encrypted `.csv.enc` backup locked with your recovery key or as plain CSV after typing `EXPORT`.
  - **24-word recovery key & UI flow (Parts D & E)**: Added local-only 24-word recovery key crypto (192-bit entropy, salted PBKDF2 verifier, Keystore device wrap, zero server-side universal key), passphrase-to-recovery-key migration, Room `MIGRATION_8_9` (`passkeys` table), D1 `0005_passkeys.sql` schema, and a calm 7-screen recovery key flow (`FLAG_SECURE`, TalkBack word numbering, 2/4-column responsive grid, 60-second auto-clearing clipboard, skip allowed while local saved passwords keep working).
- **WebAuthn / Passkeys Support (Part A)**:
  - Enabled Android 14+ Credential Manager permissions and GeckoView's `ActivityDelegate` bridge so passkey creation and sign-in work on Android 8.0–16+ (including the GMS FIDO2 fallback on Android 13 and below).
  - Added plain-language messages for common passkey errors (missing screen lock, single-device passkey requirement, no matching passkey, missing permission, timeout) instead of silent failures.

### Changed
- **Phase 3 decomposition of `BrowserViewModel` (`viewmodel/`, `ArchitectureInvariantsContractTest`):**
  - Split all 5 oversized `viewmodel/` files into 18 cohesive same-package files (`104–456` lines each, **0 files > 500L**, total `5,454 → 5,239` lines) with zero public API, import, or UI breaks: `BrowserViewModel.kt` (**836 → 439L**), `BrowserViewModelDownloadsAndData.kt` (**1,278 → 419L**), `BrowserViewModelAccountAndVault.kt` (**1,130 → 357L**), `BrowserViewModelTabs.kt` (**957 → 437L**), and `BrowserViewModelDevAndUpdates.kt` (**887 → 284L**).
  - Reduced repository files > 800 lines from **20 → 15** and expanded `ArchitectureInvariantsContractTest` to scan `BrowserViewModelProfiles.kt`, `BrowserViewModelPasswords.kt`, and `BrowserViewModelDownloadFiles.kt`. Verified `compile_applet` and full unit tests (**33 suites / 206 tests passing, 0 failures, 0 skipped**).
- **Phase 2 decomposition of Top 3 God Objects (`GeckoSessionRegistry`, `SyncEngine`, `ExtensionManager`, `ArchitectureInvariantsContractTest`):**
  - Split `GeckoSessionRegistry.kt` (**2,983 → 612** lines) into 10 focused helpers under `browser/gecko/session/` (`176–437` lines each), `SyncEngine.kt` (**1,864 → 511** lines) into 6 focused helpers under `sync/engine/` (`88–362` lines each), and `ExtensionManager.kt` (**1,450 → 492** lines) into 5 focused helpers under `browser/gecko/extensions/` (`74–462` lines each) with zero public API breaks and lazy `Handler`/`Looper` access preserved for pure-JVM tests.
  - Expanded `ArchitectureInvariantsContractTest` to scan all extracted collaborator packages for history-sync exclusion and `CancellationException`/`VirtualMachineError` guards. Verified `compile_applet` and full unit tests (**33 suites / 206 tests passing, 0 failures, 0 skipped**).
- **GeckoView Engine Upgrade `133.0.20241121140525` → `162.0.20261214154921` (`gradle/libs.versions.toml`, `app/build.gradle.kts`, `ExtensionManager`, `ExtensionsScreen`, `GeckoEngineController`, `DevDeviceAndUserAgentScreens`, `docs/RELEASING.md`):**
  - Upgraded Mozilla GeckoView by 29 major releases to **`162.0.20261214154921`** (built 15 Dec 2026), raised `minSdk` from `24` → `26` (Android 8.0+, required by GeckoView 145+), and bumped `compileSdk` from `36.1` → `37` (keeping `targetSdk` at `36`) as required by GeckoView 162 and its transitive AndroidX libraries.
  - Switched from the fat `geckoview` AAR to **per-ABI artifacts** (`geckoview-arm64-v8a` + extracted `jni/armeabi-v7a/**` via `ExtractGeckoJniLibsTask` for `-PsplitAbis=true` / `-PallAbis=true`, and `jni/x86_64/**` for local debug only) — preserving existing CI workflows with zero duplicate classes or accidental x86 release payloads.
  - Updated `ExtensionManager` (`WebExtensionController.PromptDelegate` / `PermissionPromptResponse`) and `ExtensionsScreen` (`WebExtension.MetaData`) for GeckoView 162's data-collection permission APIs, defaulting `isTechnicalAndInteractionDataGranted` to `false` (privacy-first).
  - Updated `GeckoEngineController.GECKO_RELEASE_VERSION`, fallback User-Agent strings, and Developer Mode UA preset labels from `133.0` → `162.0`, and documented the **Monthly GeckoView engine bump** runbook in `docs/RELEASING.md`.
  - Verified R8 split-ABI release APKs: `arm64-v8a` **`93.36 MB`** (`97,900,186` bytes; baseline `79.0 MB`), `armeabi-v7a` **`90.56 MB`** (`94,961,172` bytes; baseline `76.1 MB`), both within the `110.00 MB` budget with zero `x86`/`x86_64` libraries; all 154 unit tests pass (22 suites, 0 failures).
  - Added `scripts/extract_release_notes.py` and wired it into `build_apk.yml` and `release.yml` so GitHub Pre-releases and manual Releases automatically attach the matching `CHANGELOG.md` version section (or `## [Unreleased]` with a pre-release version banner).
- **Six-Category Sync & Delta Push (`BansifyAccountScreen`, `BansifyAccount`, `RealBansifyAccountProvider`, `SyncEngine`, `SyncApi`, `BrowserDatabase`, `SavedAddressStore`, `server/`):**
  - Finalized sync UI to exactly 6 rows (`Sync everything`, `Home shortcuts`, `Bookmarks`, `Settings & preferences`, `Autofills`, `Passwords`), removing `Open tabs & groups` and keeping all 5 individual switches enabled with `Sync everything` ON only when all 5 are ON.
  - Added dedicated D1 tables `shortcut_entries` and `autofill_entries` plus composite `(user_id, updated_at)` indexes (`server/migrations/0004_shortcuts_and_autofill.sql`, auto-bootstrapped by `server/src/schema.js`), one-time legacy `/v1/backup/shortcuts` migration, Room `ShortcutEntity.updatedAt` with real `MIGRATION_7_8`, and `SavedAddressStore` ViewModel wiring.
  - Made `Autofills` default **OFF** with device-side E2E encryption (`SyncCrypto`, generic non-PII `label = "Address"`) that skips cleanly with a snackbar when no passphrase is configured instead of failing the full sync.
  - Implemented per-category delta push (`updated_at > lastPushAt` plus tombstones, excluding freshly pulled rows) and updated `SyncMergeTest` / `SyncErrorHandlingTest`.

### Fixed
- **File Uploads Delivery Root-Cause Fix & Compact Horizontal Chooser (`FileUploadChooserSheet`, `FilePickerHelper`, `GeckoPromptBridge`, `FilePickerHelperTest`):**
  - Fixed the root cause of websites not receiving uploaded files: GeckoView 133's `PromptDelegate.FilePrompt.getFile()` only accepts `file://` URIs or `content://` cursors exposing `_data` (which `FileProvider` omits). External camera intents still use `FileProvider`, while chosen files are staged into `cacheDir/upload_staging/<token>/<cleanName>` and passed to GeckoView as readable `file://` URIs with clean original filenames and inferred extensions.
  - Redesigned `FileUploadChooserSheet` from a tall vertical list into a tight, compact horizontal Material 3 sheet: single-line header with filter pills, horizontal rounded source tiles (`Photos`, `Camera`, `Video`, `Files`, `Paste`), horizontal **Recent** thumbnail carousel (persisted across restarts for normal tabs, skipped in Incognito, with one-tap **Clear**), and horizontal multi-select chip preview strip.
- **Cloud Sync HTTP `503 auth_service_unavailable` / Empty D1 Fix (`server/wrangler.toml`, `server/src/auth.js`, `server/src/config.js`, `server/worker.js`):**
  - Enabled `compatibility_flags = ["global_fetch_strictly_public"]` in `server/wrangler.toml` so the `browser` Cloudflare Worker can reach `accounts.bansify.com/api/oauth/userinfo` on the same `bansify.com` zone without triggering Cloudflare Error 1042 (which blocked every authenticated request with HTTP `503` before any user/sync rows could be written to D1).
  - Updated `whoami(request, env)` to prefer an optional `env.ACCOUNTS` Service Binding when bound, fall back to `api.bansify.com/api/oauth/userinfo` on transient upstream errors, avoid negative-caching non-JSON edge `403` challenge pages, and log non-PII upstream status/`cf-ray`/error codes (`cf_1042`, etc.) for diagnostics.
- **Desktop Scrolling, Web Editor Focus (Google AI Studio), Toolbar Download UI & Tab-Swipe Header Parity (`GeckoViewContainer`, `GeckoSessionRegistry`, `DesktopToolbarExtras`, `ChromeToolbar`, `TabSwipePeek`):**
  - Fixed laggy, short desktop mouse-wheel scrolling by delegating `MotionEvent.ACTION_SCROLL` natively to GeckoView's `PanZoomController` instead of canceling/restarting `SCROLL_BEHAVIOR_SMOOTH` animations on each wheel tick, and replacing competing `animateScrollBy(tween(120))` calls in `Modifier.desktopMouseDragAndWheelScroll` with immediate `dispatchRawDelta` (140.dp wheel step).
  - Fixed unresponsive typing/input in complex web editors like Google AI Studio (`aistudio.google.com`) by explicitly synchronizing `GeckoSession.setFocused(...)` across `BansifyGeckoView.onFocusChanged`, `onWindowFocusChanged`, `ACTION_DOWN` (touch and mouse), Compose `AndroidView.onFocusChanged`, and session attach/resume, and removing the primary-button mouse-drag `ACTION_CANCEL` hijack that disrupted clicks and text selection.
  - Removed the inline download progress/saved chip (`ToolbarDownloadChip`) from both New Tab and Webpage address bars while keeping downloads, notifications, and the Downloads screen intact.
  - Rebuilt `AdjacentHeaderPeekStrip` so left/right tab-swipe headers match the real `ChromeToolbar` across Home and Webpage tabs, Expressive/Simple themes, Light/Dark modes, Incognito, and Phone/Desktop layouts (matching background, gradient border brush, `ScallopSecurityBadge`, action icons, tab count badge, and overflow menu icon).
- **Cloud Sync Reliability, Auto-Sync & Worker Hardening (`server/worker.js`, `SyncApi`, `BansifyOAuth`, `RealBansifyAccountProvider`, `BrowserViewModelAccountAndVault`, `BrowserViewModelDevAndUpdates`, `BrowserViewModelDownloadsAndData`):**
  - Fixed misleading `"Sync could not reach Bansify. Check your connection and try again."` snackbars that hid non-network failures (expired/revoked OAuth tokens, HTTP `401`/`403`/`413`/`429`/`5xx`, or disabled categories) behind a single offline message. Added typed `SyncApiException` / `OAuthHttpException` / `TokenResult` classification with accurate user-facing messages and `User-Agent: BansifyBrowser/Android` headers across Sync and OAuth requests.
  - Fixed token refresh retrying blindly on any sync error — it now refreshes once specifically on HTTP `401`, and stops stamping a fake `LAST_SYNCED_AT` timestamp at sign-in before a real sync has completed.
  - Added throttled, debounced **auto-sync** (`scheduleAutoSync`) on sign-in completion, toggling sync categories/Sync everything, opening **Bansify Account & sync**, returning to foreground (5 min interval), and adding/updating/deleting bookmarks, shortcuts, credentials, or settings (while staying silent on transient offline errors). History remains strictly local and is never synced.
  - Added automatic client-side chunking in `SyncApi.pushEntries` so large bookmark/tab/credential lists never trigger HTTP `413`.
  - Hardened and modularized `server/` (deploys via Cloudflare Workers Builds on push to `main`): split the monolithic `server/worker.js` into focused ES modules under `server/src/` (`config.js`, `http.js`, `rateLimit.js`, `auth.js`, `schema.js`, `sync.js`, `backup.js`, `reports.js`) with `worker.js` as a thin router, added `migrations/0003_sync_schema.sql`, added an 8s upstream `AbortController` timeout on token checks, batched `/v1/sync/pull` D1 reads, verified backup chunk completeness on `GET`, added `X-Content-Type-Options: nosniff` / `Cache-Control: no-store` headers, distinguished upstream outages (`503 auth_service_unavailable`) from invalid tokens (`401 unauthorized`), added idempotent `CREATE TABLE IF NOT EXISTS` bootstrapping, wrapped routes in clean JSON `500` error handling, and chunked D1 `push` batches (80 statements per batch).
  - Added `SyncErrorHandlingTest` unit tests covering JSON/HTML error parsing, error classification, and push chunking.
- **Account Sync Per-Category Status & Last-Synced Timestamps (`BansifyAccountScreen`, `BansifyAccountComponents`, `RealBansifyAccountProvider`, `SyncEngine`, `BrowserViewModelAccountAndVault`, `UrlUtils`):**
  - Replaced the static `"Syncing…"` badge shown on every enabled sync row with real per-category status (`Syncing…` only while syncing, `Synced` once completed, `Pending` before first sync, `Not syncing` when disabled) and an individual `"Last synced: Today, h:mm a"` / date + time timestamp persisted per browser profile in DataStore strictly for categories that succeeded.
  - Separated `shortcutDecryptionFailed` and `settingsDecryptionFailed` inside `SyncEngine.Summary` so one backup decryption error no longer suppresses the other category's status or shortcut tombstone cleanup.
  - Fixed the hero sync count display from `/6` to `/5` (matching the 5 real synced categories; History is never synced), removed stale `"history"` copy from sign-in strings, and prevented the **Sync now** / **Sign out** buttons from wrapping to two lines on narrow phones.

### Added
- **Desktop Mode Improvements (R1–R8) (`ChromeToolbar`, `DesktopLayoutHelpers`, `DesktopToolbarExtras`, `TabletTabStrip`, `GeckoViewContainer`, `ChromeHomeScreen`, `ChromeHomeWidgets`, `BrowserKeyboardShortcuts`):**
  - **Desktop Navigation & Responsive Actions (R1, R3):** Ordered desktop webpage toolbar `Home → Back → Reload/Stop → Forward → [URL pill] → actions` with live `Reload`/`Stop` toggling and disabled Back/Forward states; content-sized toolbar/pill height (`heightIn(min = ...)`). Prioritized `Bookmark`, `Reader mode`, `Share` (omitted in Incognito), `Desktop site`, and `Site info` after the URL pill, collapsing overflow into the 3-dot menu progressively across `600dp`–`1200dp+`. Phone layout unchanged.
  - **Desktop Extensions Cluster (R2):** Replaced the duplicate `+` New Tab button inside the desktop address bar with the **Extensions** button plus inline active extension action buttons (live badges, deduplicated by extension id). Tap opens the existing popup/options path; long-press or right-click opens extension options/panel.
  - **Chrome-Style Tab Strip All-Tabs Dropdown (R4):** Added a far-right dropdown button on `TabletTabStrip` listing open tabs with favicons, grouped by `groupName`, with active check, switch without losing scroll position, Move up/down reorder, Close, and Close other tabs.
  - **Seamless Home Background Across Themes (R5):** Aligned `expressiveCanvasColor()`, `expressiveCardColor()`, and `drawAmbientSettingsCanvas()` with the active theme's `colorScheme.background` / `primaryContainer` / `tertiaryContainer` so Home matches the tab strip and outer chrome across Expressive palettes, Simple, and Incognito.
  - **Desktop Mouse Scrolling (R6):** Added smooth mouse-wheel scrolling (`ACTION_SCROLL` / `SCROLL_BEHAVIOR_SMOOTH`) and click-drag panning for `TOOL_TYPE_MOUSE` in `BansifyGeckoView` (ignoring mouse inside `PullRefreshGeckoLayout`) plus `desktopMouseDragAndWheelScroll` on the Home `LazyColumn`. Touch scrolling is untouched.
  - **Draggable Home Shortcuts (R7):** Added long-press drag-to-reorder on `HomeShortcutsDockCard` persisting through existing Room `ShortcutEntity.sortOrder` (no schema migration), plus Add/Edit/Remove and right-click context menu.
  - **Desktop Essentials (R8):** Added `Ctrl+Shift+E` / `Alt+Shift+E` shortcut to open Extensions Manager, subtle hover fills and visible keyboard focus rings (`desktopHoverAndFocus`), and right-click context menus (`desktopRightClick`) on URL pill, tabs, inline extensions, and shortcuts.
  - **Unit Tests:** Added `DesktopLayoutHelpersTest` (pure JVM, zero Android imports) covering toolbar action plans, tab-dropdown grouping, shortcut reordering math, and extension deduplication.
- **Independent Font Style Picker (`AppFontStyle`, `Type.kt`, `Theme.kt`, `SettingsAppearanceSubScreens`):**
  - Added a standalone **Font style** selector under `Settings → Appearance` that works independently of both **Bansify Expressive** and **Bansify Simple** themes, persisted via `app_font_style` in DataStore and the fast-boot cache.
  - Bundled 5 additional local Google Fonts (`Outfit`, `DM Sans`, `Manrope`, `Lora`, `JetBrains Mono`) alongside the defaults in `res/font/`. Made **`Bansify Expressive Font`** (`Space Grotesk`) the default font for both **Bansify Expressive** and **Bansify Simple** themes (with `Bansify Simple` / `Inter & Plus Jakarta Sans` selectable), each shown with a live `Aa` specimen preview.
- **Built-in Userscripts (`.user.js`) Manager & Sandboxed Runner (`UserscriptManager`, `EngineCookieSyncBridge`, `ExtensionsScreen`, `ExtensionToolbarBottomSheet`):**
  - Added full support for importing `.user.js` / `.js` files from the Android document picker, pasting/authoring custom scripts in an in-app code editor (`UserscriptEditorDialog`), and one-tap installing direct `https://.../*.user.js` links via an interactive confirmation dialog (`UserscriptInstallDialog`) with match preview, code inspection, and opt-in Incognito execution.
  - Wired `==UserScript==` metadata parsing (`@name`, `@namespace`, `@version`, `@description`, `@author`, `@match`, `@include`, `@exclude`, `@run-at`), `GM_info`/`GM_addStyle`/scoped `GM_getValue`/`GM_setValue`/`GM_deleteValue` helpers inside `bansify-cookie-sync`'s isolated GeckoView tab runner, per-script enable/Incognito toggles, and live script removal.
  - Added direct **Import .xpi File** and **Import .user.js** quick-action buttons to `ExtensionToolbarBottomSheet`, plus direct `https://.../*.xpi` link interception anywhere on the web (not only `addons.mozilla.org`), extensionless DocumentProvider URI inspection, and clear guidance when uploading unsupported Chrome `.crx` or unsigned `.xpi` packages.
- **External App Links Handling Preference (`externalAppLinksMode`):** Added an **Open links in external apps** setting under `Settings → Tabs and groups` (`Always open links`, `Always ask` default, `Never open links`) plus an interactive confirmation sheet (`ExternalAppHandoffDialog`) with a quick **"Always open links in external apps"** option and **Stay in browser** support for web App Links.
- **Chrome-Parity Website & Browser Notifications (`WebNotificationManager`, `GeckoRuntime.setWebNotificationDelegate`):**
  - Wired Mozilla GeckoView's `WebNotificationDelegate` (`onShowNotification` / `onCloseNotification`) with O+ channels (`CHANNEL_WEB_HIGH`, `CHANNEL_WEB_SILENT`, `CHANNEL_APP_UPDATES`), Web Notifications API `tag` replacement, `BigTextStyle` / `BigPictureStyle` rich image & `FaviconCache` loading (SSRF-safe + base64 data URI decoding), `silent` mode, `requireInteraction`, bounded custom `vibrate` patterns, `rtl`/`ltr` text direction markers, 1-tap **"Mute site"** & **"Site settings"** quick action buttons, swipe-dismiss (`notification.dismiss()`), and tap-to-focus (`notification.click()` + open/switch to tab).
  - Enforced Android 13+ (`API 33+`) runtime `POST_NOTIFICATIONS` permission flow when websites request notification access, Incognito lock-screen redaction (`setPublicVersion`) with automatic cleanup (`clearPrivateNotifications()`) on closing private tabs, and Chrome-style **"Use quieter notification prompts"** (`quietNotificationPrompts`) snackbar mode.
  - Upgraded `Settings → Notifications` and `Updates & Alerts` (`BrowserAlertsScreen`) with a live Android permission status banner, sound/vibration/incognito redaction/update toggles, **Send test notification** preview, per-site notification rule manager, and recent website notifications feed.
- **GitHub Creator & Ranked Community Leaderboard (`GitHubCommunityRepository`, `CommunityCreditsScreen`):**
  - Added a dedicated **Creator & Community** screen (accessible from the Home **Quick Access** card, `Settings`, `Settings → About`, and `Help & Support`) displaying two separate, matching **Creator** cards at the top for **`@BansifyOfficial`** and **Pawan Kumar Meena (`@PawanGothwaad`)** with live GitHub avatars, uniform `CREATOR` badges, bios, and direct profile links (no repo/star/follower/commit counters and no `Founder` / `Managed by` / `Maintainer` labels).
  - Added ranked **Contributors** (`#1`, `#2`, `#3` badges, `CREATOR` pill, commit counts, share progress bars, bot filtering) and **Issues** summary metrics + ranked **Top Issue Reporters** (raw bottom issue list removed for a cleaner profile-focused leaderboard), cached locally for 15 minutes with offline fallback.
- **Paginated Release Updates Catalog (`UpdateChecker.releasesPage`, `BrowserAlertsScreen`):**
  - Added **10-by-10 pagination** (`Load more releases (10)` full-pill button + `Showing N` count badge) using GitHub Releases `page`/`per_page` and `Link: rel="next"` headers so users can browse older releases all the way back.
- **Home Header Alerts Bell & Quick Access Community Tile (`ChromeToolbar`, `HomeReportFeedbackCard`):**
  - Moved the **Updates & Alerts** bell icon (with unread red dot) out of the Quick Access dock card into the **Home toolbar header**, placed directly between the **Profile** and **Tab Switcher** buttons, and replaced the vacated Quick Access slot with **Community** (`Creator & Community`).
- **Chrome-Style Full-Header Horizontal Tab Swipe & Adjacent Page Peek (`ChromeToolbar`, `TabSwipePeek`, `BrowserAppMainScaffold`):**
  - Enabled horizontal swiping across the **entire header/toolbar** (address bar, buttons, or blank space, on both Home and webpages) so the whole header translates smoothly alongside the viewport while the adjacent tab's header pill and page preview (`thumbnail` bitmap or branded card) peek in from the side.
  - Separated **Tab Switcher button** gestures to match Chrome: a quick tap **or** immediate vertical tap-and-slide opens the Tab Switcher screen, whereas holding past the long-press timeout opens the Tab Quick Options popup (`Close tab`, `New tab`, `New Incognito tab`, `Add tab to new group`).
- **Beta Channel, Compact Update Prompt & Rich Release Catalog (`UpdateChecker`, `UpdateAvailableSheet`, `ChangelogCatalogFormatter`, `BrowserAlertsScreen`):**
  - Added a **Beta updates** toggle (`includeBetaUpdates`) in `Settings → About` that opts into GitHub Releases marked `prerelease: true` alongside stable releases with `"BETA"` badges.
  - Redesigned `UpdateAvailableSheet` into a compact, uncluttered Material 3 prompt with **only two onboarding-style full-pill (`CircleShape`) buttons**: a primary **Download & Install** / **Install Update** pill and a secondary **About This Update** pill that opens `Updates & Alerts` (`BrowserAlertsScreen`) directly focused on that release's catalog.
  - Built `ChangelogCatalogFormatter` to parse GitHub Release Markdown into categorized pastel badge sections (`Added`, `Changed`, `Fixed`, `Security`, `Removed`, `Highlights`), cleanly indented bullets/sub-bullets, inline styled code & bold spans, and clickable compare links inside `BrowserAlertsScreen`.
- **Firefox-Parity Tab Performance, Unlimited Open Tabs & Room `SessionState` Persistence (Schema v7):**
  - Replaced `fallbackToDestructiveMigration`-free Room schema v6 with real **`MIGRATION_6_7`** (`saved_tabs.sessionStateJson`) so open tabs can hibernate or survive cold process kills with full back/forward history intact.
  - Preserved **unlimited open user tabs** (no hard cap on how many tabs a user can open) while dynamically sizing the active in-RAM `GeckoSession` concurrency pool (`4` / `6` / `8` / `12` sessions based on device RAM) and auto-hibernating >3 min idle background tabs while keeping the active tab, playing media tabs, and 2 MRU background tabs hot.
  - Kept the cached `ImageBitmap` tab thumbnail gently visible until `ContentDelegate.onFirstComposite` fires (with bounded fade-out watchdog) so switching tabs never flashes blank frames, added post-first-frame GeckoRuntime pre-warming (`MainActivity`), and diffed `GeckoRuntimeSettings` / `GeckoSessionSettings` / dark mode / zoom / cookie sync calls.
  - Wired live `GeckoSessionRegistry` telemetry (RAM session pool capacity, hibernations, kills, crashes, restores, switch-to-paint timing) and engine/SSL/crash errors into Developer Mode (`DevDeviceInfoScreen`, `DevErrorLogScreen`, and `about:gecko`).
- **Default Extensions Category & Lightweight Auto-Install (uBlock Origin):** Removed the
  6.2 MB `assets/extensions/ublock_origin.xpi` payload from the APK and added a dedicated
  **Default Extensions** category in `ExtensionsScreen` & `ExtensionManager` (`DEFAULT_EXTENSIONS`)
  that automatically downloads, verifies, and enables **uBlock Origin** (`uBlock0@raymondhill.net`)
  from `addons.mozilla.org` on first launch (with offline connectivity-callback retry, AMO v5
  API fallback, and full user control to toggle, configure, remove, or one-tap reinstall).
- **Website Dark Theme & Optional Force Dark (`forceDarkWebsites`):** Enabling Dark Mode (or
  System dark) reliably enforces native website dark theme (`prefers-color-scheme: dark`) across
  GeckoView via explicit `resolveEffectivePreferredColorScheme`, live `uiMode` configuration
  forwarding (`AndroidManifest.xml`, `BansifyApplication`, `MainActivity`), and
  `browserSettings.overrideContentColorScheme`; an optional **Force dark theme on websites**
  toggle (`Settings → Appearance` and `Settings → Theme`, off by default) applies non-filter
  dynamic dark palette remapping across all frames (`all_frames: true`), preserving
  `position: fixed`/`sticky` bars, CSS `background-image: url(...)` photography, and
  selectively darkening stubborn light cards/modals/inputs on mixed dark pages via `dark_mode.js`.

### Changed
- **Desktop Tab Strip Theming (`TabletTabStrip`):** Styled the tablet/desktop top tab strip backdrop, active/inactive tab cards, top accent indicators, borders, corner badges, `+` button (rounded square in Simple/Incognito, scallop in Expressive), and tab count pill to follow the active **Expressive**, **Simple**, or **Incognito** theme, accent palette, and selected font.
- **Responsive Desktop Discover Grid (`ChromeHomeScreen`, `DiscoverSection`):** Switched the Home Discover feed from a single phone-width column to a responsive multi-column layout (`2` cols at `>= 560.dp`, `3` cols at `>= 820.dp`, `4` cols at `>= 1120.dp`) with equal-height compact cards, proportional `16:9` thumbnails, centered pull-more footer, and active font styling (`resolveDisplayFontFamily` / `resolveFontFamily`).
- **Simple Theme Accent Palettes & Material You (`Theme.kt`, `ExpressiveArtworkCanvas`, `SettingsAppearanceSubScreens`):** Unlocked all 7 accent color palettes and Android 12+ Material You Wallpaper colors inside **Bansify Simple** mode (without switching back to Expressive), dynamically tinting Simple's color scheme, theme preview swatches, and radial glow/dot-matrix ambient canvas (`primaryGlowColor`, `secondaryGlowColor`, `dotColor`).
- **Refined Bansify Simple Theme Upgrade (`Theme.kt`, `ExpressiveArtworkCanvas`, `ChromeToolbar`, `ChromeToolbarStyle`, `ChromeHomeWidgets`, `HomeReportFeedbackCard`, `ChromeOverflowMenu`, `ChromeOverflowMenuComponents`):** Upgraded the minimal theme with a cool slate-blue light/dark palette, a subtle top radial atmospheric glow & fading precision dot-matrix background cover (`drawSimpleAmbientCanvas`), bordered rounded-squircle toolbar buttons, softly tinted HTTPS security pills, elevated Home search pill & dock cards with crisp hairline borders and blue-tinted squircle icon wells, and a sharper elevated 3-dot browser menu with a pill-framed top quick-action strip and rounded-square icon wells.
- **Cleaner Webpage Header (`ChromeToolbar`):** Removed the standalone puzzle-piece **Extensions** button from the webpage address bar header; Extensions remains directly accessible inside the 3-dot overflow menu.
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

### Removed
- **English-Only Cleanup (All Regional Locales & Languages Setting):** Deleted all non-English resource directories (`values-bn`, `values-gu`, `values-hi`, `values-kn`, `values-mr`, `values-ta`, `values-te`), restricted `localeFilters` to `["en"]`, re-enabled `MissingTranslation` lint checks, removed `SettingsSubScreen.LANGUAGES` / `settingsLanguagesItems` / `BrowserSettings.preferredLanguage` / `preferred_language` DataStore & boot-cache keys, and locked GeckoView runtime locales to `DEFAULT_LOCALES = ["en-US", "en"]`.
- **Built-in QR Code Scanner & CameraX/ML Kit Dependencies:** Deleted `QrScannerBottomSheet.kt`, removed QR entry points from `OmniboxOverlay`, `ChromeOverflowMenu`, `ChromeMenuPanel`, `ChromeToolbar`, `BrowserViewModel`, and `BrowserApp*` hosts, removed QR strings and `Phase1FeaturesTest` QR tests, dropped ML Kit ProGuard rules, and commented out `androidx.camera.*` and `mlkit-barcode-scanning` in `app/build.gradle.kts` (`CAMERA` permission remains solely for user-approved website permissions like video calls).
- **Local Translation Leftovers:** Removed leftover commented `mlkit.translate` and `mlkit.language.id` dependency lines from `app/build.gradle.kts`, renamed `"FOSS / Translation Contribution"` to `"Open-Source Contribution"`, and removed page translation claims from store listings and docs.

### Fixed
- **MIUI / HyperOS Dark-OS + Light-App Text Inversion (`values-night/themes.xml`, `Theme.kt`, `MainActivity`):** Added missing `android:forceDarkAllowed="false"` to `res/values-night/themes.xml` (previously only set in `values/themes.xml`) and explicitly set `isForceDarkAllowed = false` at runtime on `window.decorView`, `view.rootView`, and the Compose host view on Android 10+ (`API 29+`) so MIUI/Redmi Force Dark (especially in Second Space) no longer flips dark Compose text to white/faded gray on light surfaces.
- **Seamless Home Android Status Bar (`BrowserAppMainScaffold`, `ChromeHomeScreen`):** Removed the opaque solid status bar shield above `ChromeHomeScreen` and passed `topSystemBarPadding` inside Home's toolbar/spacer so the themed Home canvas and top radial ambient glow extend continuously behind the Android status bar with no color seam.
- **Lint & Resource Hygiene (`strings.xml`, `values-hi/strings.xml`, `values-mr/strings.xml`, `BansifyCrashGuardian`, `MediaPlaybackForegroundService`, `NativeVideoPlayerOverlay`, `SettingsGeneralSubScreens`, `GitHubCommunityRepository`, `TabSwipePeek`):** Removed unused strings (`notifications_show_subtitle` from default, Hindi, and Marathi locales to fix `ExtraTranslation` CI failures, plus `home_add_shortcut`, `home_quick_alerts`, `community_top_issues_heading`), fixed `"add add-ons"` typo, removed obsolete `SDK_INT` checks below `minSdk = 24`, switched recent `SharedPreferences.edit` / `Uri.parse` calls to KTX extensions, and annotated intentional crash-safe synchronous `commit = true` writes in `BansifyCrashGuardian`.
- **Bansify Services Wide-Screen Alignment (`ChromeHomeWidgets`):** Added equal `Modifier.weight(1f)` to all 6 tiles (Mail, Drive, Accounts, Notes, Pay, Files) inside `BansifyWorkspaceSuiteSection` so the icons align symmetrically across the card on tablets and large screens, matching Home Shortcuts, Bookmarks, and Quick Access.
- **3-Dot & Tab Quick Menu Drag-to-Select Accuracy (`ChromeToolbarGesturesAndMenus`, `ChromeOverflowMenu`, `ChromeOverflowMenuComponents`):** Replaced hardcoded vertical index math with exact `boundsInRoot()` hit-testing for the 3-dot overflow menu and physical screen-coordinate hit-testing for the `DropdownMenu` Tab Quick Options popup. Dragging outside the menu bounds now immediately clears the highlight and selects nothing on release, and releasing inside always runs the exact enabled row under the finger.
- **Overlay-Hidden Extension & Settings Snackbars (`BrowserApp`, `BrowserAppMainScaffold`):** Moved `SnackbarHost` to the root `Box` above `BrowserAppOverlaysHost` and `BrowserAppDialogsAndSheetsHost` so `.xpi` / `.user.js` upload confirmations, validation errors, and settings feedback remain visible inside `ExtensionsScreen` and other full-screen overlays.
- **Black or Dimmed Browser Viewport After Backgrounding (`GeckoViewContainer`, `ServiceScreen`, `GeckoSessionRegistry`, `themes.xml`):**
  - Restored `GeckoView` Hardware Composer `BACKEND_SURFACE_VIEW` (`useTextureView = false`) on main & service tabs and disabled OS/OEM HWUI auto-dimming (`forceDarkAllowed = false` in `Theme.MyApplication`, `BansifyGeckoView`, and `PullRefreshGeckoLayout`) to eliminate ColorOS/Android 13 `TextureView` frame dimming while keeping `BACKEND_TEXTURE_VIEW` scoped only to extension bottom-sheet popups.
  - Bound foreground `Activity` `onStart`/`onStop`/`onResume`/`onDestroy` lifecycle state into `GeckoSessionRegistry`, requesting a fresh compositor surface (`requestNewSurface()`, `invalidate()`, `requestLayout()`) on return from `onStop` with a 240 ms fallback `rebindSessionToView(...)` if `onFirstComposite` does not arrive, and deferring `onCrash`/`onKill` recovery while paused or stopped so killed sessions rebind cleanly on resume without black frames.
- **External App Link Handoff (`UrlUtils`, `GeckoSessionRegistry`, `AndroidManifest.xml`, `ServiceScreenGecko`):**
  - Expanded `<queries>` intent declarations for Android 11+ package visibility and unified external app resolution (`resolveExternalAppCandidate` & `launchResolvedExternalApp`) across `intent://` URIs, custom schemes (`tel:`, `mailto:`, `tg:`, `upi://`, `whatsapp://`, etc.), and dedicated non-browser HTTP/HTTPS App Links (`shouldCheckHttpAppLinksForNavigation`) while honoring `browser_fallback_url` and `market://` fallbacks and protecting OAuth/SSO flows and same-host browsing.
  - Wired `onSubframeLoadRequest` and `onNewSession` (`target="_blank"`) external-scheme interception alongside `onLoadRequest`, launched external intents from the foreground `Activity` context, and routed `ServiceScreenGecko` external schemes through the same user preference.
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
- **Web Input Focus, Crisp DOM/Manifest Favicons, Bottom Bar Clearance & Play-Safe Tab Survival:**
  - Fixed `GeckoView` focus acquisition in Compose `AndroidView` (`BansifyGeckoView.onTouchEvent` /
    `PullRefreshGeckoLayout` focusability + `requestFocusFromTouch()`) and restricted APZ
    pull-to-refresh inspection strictly to eligible top-of-page drags so tapping prompts and inputs
    opens the soft keyboard reliably.
  - Upgraded the favicon pipeline (`page_zoom.js` / `background.js` / `EngineCookieSyncBridge` /
    `GeckoFaviconFetcher` / `FaviconCache` / `SiteAvatar`) to extract page `<link rel="icon">`,
    `apple-touch-icon`, and Web App Manifest icons up to `128px`, prevent smaller `.ico` icons from
    overwriting crisp artwork, render unclipped `ContentScale.Fit` avatars, and keep Incognito
    strictly same-origin & memory-only.
  - Zeroed `GeckoView.setDynamicToolbarMaxHeight(0)` and raised `FloatingNativeVideoPill` bottom
    clearance (`68.dp`) so mobile bottom navigation bars stay unobstructed.
  - Added Play-compliant background & tab-switch priority grace windows
    (`BACKGROUND_PAUSE_GRACE_MS = 75s`, `TAB_DETACH_PRIORITY_GRACE_MS = 45s`, `300s` idle
    hibernation) with immediate pause-time `SessionState` persistence in `GeckoSessionRegistry`, plus a
    **Background tab protection** battery settings card in `Settings → Tabs and tab groups` (using
    `PowerManager.isIgnoringBatteryOptimizations` + standard system settings intents without restricted
    permissions or fake persistent foreground services).
- **Background Tab Retention, Instant Recovery & Self-Healing Reload:** Increased live session
  cache capacity to 12, kept the 2 most-recent background tabs warm across transient memory
  pressure trims (`TRIM_MEMORY_RUNNING_CRITICAL` / `TRIM_MEMORY_BACKGROUND`), prioritized the
  active foreground compositor (`PRIORITY_HIGH`), fixed `getOrCreate`/`attachView`/`onActivityResumed`/
  `onCrash`/`onKill`/`ServiceScreenGecko` to validate and restore/reload closed or killed sessions
  with clean `GeckoView` surface rebinding and a 2.2 s `restoreState` watchdog instead of leaving
  `about:blank` surfaces, made `GeckoSessionRegistry.reload` fall back to full `loadUrl` / ViewModel
  recovery when a session is uncommitted or blank, and offloaded tab list persistence to `Dispatchers.IO`.
- **Sticky HTTPS Warning Badge Fix:** Ignored pre-commit `SECURITY_MODE_UNKNOWN`, empty-host, and
  transient `about:blank`/`data:` security callbacks in `GeckoSessionRegistry`, cleared per-origin
  security locks on navigation/reload, and prevented `BrowserViewModelTabs` from latching stale
  `isSecure = false` across same-origin HTTPS navigations.
- **Background Tab SessionState Preservation:** Retained `GeckoSession.SessionState` across
  background LRU evictions and `onTrimMemory()` releases so returning to an evicted background
  tab restores scroll position and back/forward history without full cold reload loss.
- **Runtime Settings Wiring (`allowJavascript`, `popupsAllowed`, `locales`):** Wired `allowJavascript`
  into per-session `GeckoSessionSettings`, `popupsAllowed` auto-confirmation into
  `GeckoPromptBridge.onPopupPrompt`, and `preferredLanguage` BCP-47 locale fallback lists into
  `GeckoRuntimeSettings.setLocales()`.
- **Profile-Scoped Cloud Sync & Portable Settings:** Replaced hardcoded `"profile_personal"` cloud
  sync calls with active-profile routing (`SyncEngine.syncForProfile`) and added encrypted/scoped
  settings sync alongside per-profile bookmarks, open tabs, and passwords.
- **Tab-Scoped Credential Autofill, Capture & Video Player Bridge:** Scoped `password_bridge.js`
  detection, form fill, and capture strictly to the requesting `geckoTabId`, rejected non-HTTPS and
  Incognito events in `EngineCookieSyncBridge` / `GeckoJsBridge`, and synchronized
  `NativeVideoPlayerOverlay` controls & live scrub progress over `EngineCookieSyncBridge` (`dom_video_query`
  / `dom_video_command`).
- **Multi-Tab Media Session & Background Audio Foreground Service:** Upgraded
  `GeckoMediaSessionController` from single-session tracking to multi-tab state with
  `MediaPlaybackForegroundService` (`mediaPlayback` FGS type + notification controls for Play/Pause,
  Seek, and Stop) respecting `backgroundMediaPlaybackEnabled`.
- **Incognito Downloads, Sub-Second FGS Suppression & Partial Site Data Clearing:** Preserved
  case-insensitive `Referer` / same-host `Cookie` headers on incognito stream downloads without
  `CookieHandler` persistence, suppressed the 250ms FGS notification flash on sub-second downloads,
  tracked non-incognito URLs in volatile memory (`sessionVisitedUrls`) when history saving is off,
  and cleared eTLD+1 registrable parent domains in `GeckoRuntimeProvider.clearSiteDataForHost`.
- **Zero-Leak Incognito Direct & Offline Downloads:** Routed `enqueueDirectDownload` in Incognito
  through `GeckoDownloadHelper.enqueueIncognitoDirectDownload` (private streaming with ephemeral negative
  IDs, bypassing `DownloadManager` and Room `downloads`), propagated `isIncognito` across all
  `GeckoSessionRegistry` download callbacks, and blocked Incognito raw `HttpURLConnection` fallbacks
  during offline page saves.
- **Secondary Profile Edit Preservation & Multi-Profile Cloud Sync Isolation:** Preserved existing
  `profileId` when editing bookmarks or saved passwords in secondary profiles, scoped bookmark/credential
  wire IDs (`p_<digest>_...`) and encrypted `settings__<profile>` / `shortcuts__<profile>` backups on
  both client (`SyncApi`/`SyncEngine`) and server (`server/worker.js`), and emitted `deleted = true`
  tombstones for closed tabs.
- **Passphrase Mismatch Protection & Background Session Retention:** Stopped advancing
  `credentialsCursor` or overwriting encrypted settings/shortcuts backups when decryption fails with
  a mismatched passphrase, reset sync cursors/timestamps cleanly in `SyncEngine.onPassphraseChanged`,
  and fixed `GeckoSessionRegistry.onTrimMemory` so `TRIM_MEMORY_UI_HIDDEN` (20) on normal app switches
  no longer evicts background or Incognito `GeckoSession`s.
- **In-Session Reader/Manifest Extraction, Backslash URL Anti-Spoofing & Popup Hardening:** Upgraded
  `GeckoPageHelper` to extract live DOM snapshots and authenticated manifests inside GeckoView via
  `EngineCookieSyncBridge` while enforcing `geckoHttpsOnlyMode` and active UA on non-incognito fallback;
  added backslash authority normalization in `UrlUtils`/`PasswordCrypto`; preserved GeckoView
  `SecurityInformation.isSecure` across SPA location changes; and blocked un-gestured redirects and
  `file://`/`content://` URIs inside extension popups (`ExtensionActionController`).
- **Service View Isolation, Offline Snapshots & HTML Charset Reader:** Bound `ServiceScreenGecko` to
  the active profile `contextId`, privacy settings, desktop mode, and hardware permission prompts;
  preserved Incognito mode on AMO & extension pages when private access is enabled; captured live
  rendered DOM snapshots cleanly for offline pages and added BOM/meta charset decoding + sandboxed
  offline Full-Page preview in `InAppDocumentViewerOverlay`.
- **Site Permissions, Safe Browsing Distinction & Real Safety Check Audit:** Persisted both
  `Allowed` and `Blocked` site permission decisions per permission, differentiated Safe Browsing
  `Standard` (`MALWARE|UNWANTED|PHISHING`) from `Enhanced` (`DEFAULT` + strict anti-tracking/social
  protection), and upgraded Safety Check to run a real asynchronous Password Vault (weak, reused,
  HTTP-only), tracking, and extension privacy audit.
- **Crash Safe-Mode Tab Cleanup & Extension Install Hardening:** Added durable Safe Mode tab wipe
  flags (`BansifyCrashGuardian`) clearing both `BrowserProfileStore` and Room `saved_tabs`, pinned
  default uBlock Origin auto-approval strictly to its expected seed URI, and ensured `ExtensionManager`
  callbacks always settle cleanly.
- **Atomic Profile Switching, Sync Isolation & Reliability Hardening:** Made profile switching and
  deletion atomic (canceling stale tab persistence and clearing/restoring Room & `SessionState` caches
  across an isolated placeholder tab); scoped all background Sync Room reads/writes strictly to the
  synced `profileId` and added v2 shortcut tombstones + semantic JSON equality; kept
  `MediaPlaybackForegroundService` alive with a 10-minute idle timeout when paused so Android 12+
  background media resume succeeds; queued overlapping `GeckoContextMenuBridge` Android runtime
  permission prompts FIFO and wired media/zoom/cleanup into `ServiceScreenGecko`; hydrated all
  boot-critical GeckoRuntime and browser preferences synchronously via `readFastBootSettings`;
  prevented stuck `INSTALLING` default extension states and allowed gestured/extension-originated
  `http(s)` links from extension popups; offloaded `watchDownloads` `DownloadManager` queries and
  `BansifyCrashGuardian` disk I/O off the main thread; enabled `StreamDownloadForegroundService`
  progress/cancellation for negative Incognito and fallback stream IDs alongside automatic filename
  deduplication and MediaStore fallback streaming on `DownloadManager` failures.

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
