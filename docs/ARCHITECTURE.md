# Architecture

Single-module Android app (`minSdk 26` / Android 8.0+) powered natively by **Mozilla GeckoView** (`org.mozilla.geckoview:geckoview`, filtered to `arm64-v8a` / `armeabi-v7a` via `splits.abi` and `ndk.abiFilters` so each APK ships its own ABI prefs inside `assets/omni.ja`) and built-in **Firefox WebExtensions**. One activity (`MainActivity`) hosts all Jetpack Compose UI; `BrowserViewModel` owns browser state; Room and DataStore hold everything that survives a restart.

## Layers

```text
┌─────────────────────────────────────────────────────────────┐
│ ui/          Compose screens and components (stateless)     │
│              BrowserApp → Toolbar, Omnibox, GeckoView,      │
│              Tab Switcher, Extensions, Settings, Discover   │
├─────────────────────────────────────────────────────────────┤
│ viewmodel/   BrowserViewModel — tabs, navigation, settings, │
│              profiles, alerts, reader mode & discover feed; │
│              exposes StateFlow, performs no I/O on UI       │
├─────────────────────────────────────────────────────────────┤
│ data/        BrowserRepository (Room + DataStore),           │
│              BrowserPreferences, BrowserProfileStore,       │
│              BansifyAccountStore, DiscoverFeedRepository    │
├─────────────────────────────────────────────────────────────┤
│ browser/     GeckoSessionRegistry, GeckoRuntimeProvider,    │
│              GeckoEngineController, ExtensionManager,       │
│              EngineCookieSyncBridge, ExitDataCleaner        │
└─────────────────────────────────────────────────────────────┘
```

## Entry point

`MainActivity` is the only activity. It calls `enableEdgeToEdge()`, forwards `ACTION_VIEW`
intents to the ViewModel (`openUrlInActiveTab` or `createNewTab`, depending on the
"open external links in new tab" setting) and renders `BrowserApp`. `onNewIntent` handles
links that arrive while the app is already running; `launchMode` is `singleTask`.

## Mozilla GeckoView Engine & Tabs

Bansify Browser renders every normal and Incognito tab inside Mozilla GeckoView:

- **`browser/gecko/GeckoRuntimeProvider.kt`**: Thread-safe singleton managing Mozilla
  `GeckoRuntime` (`org.mozilla.geckoview:geckoview` with per-ABI native library filtering and multi-ABI `assets/omni.ja`). Applies runtime privacy defaults
  (`remoteDebuggingEnabled`, `autoplayDefault`, Safe Browsing, `ContentBlocking` levels,
  English-only `en-US`/`en` `locales`), handles scoped profile context clearing (`clearDataForSessionContext`), and
  binds the built-in `bansify-cookie-sync` WebExtension bridge on startup.
- **`browser/gecko/GeckoSessionRegistry.kt`, `GeckoMediaSessionController.kt` & `ui/gecko/GeckoViewContainer.kt`**: Manages
  per-tab `GeckoSession` lifecycles (`NavigationDelegate`, `ContentDelegate`,
  `ProgressDelegate`, `ContentBlocking.Delegate`, `PermissionDelegate` including
  `PERMISSION_STORAGE_ACCESS`/`PERMISSION_TRACKING`/`PERMISSION_AUTOPLAY_*`, `HistoryDelegate`,
  FIFO-queued `PromptDelegate` with `popupsAllowed` support, multi-tab `MediaSession.Delegate` +
  `MediaPlaybackForegroundService` media controls, and
  `SessionFinder`), gates session restore and navigation on `GeckoRuntimeProvider.whenClearComplete`,
  pauses background rendering via `session.setActive(false)` on hidden tabs, renders primary web viewports
  with `BACKEND_SURFACE_VIEW` + `forceDarkAllowed = false` and automatic resume surface recovery
  (`requestNewSurface()` + 240 ms `rebindSessionToView` fallback) to avoid ColorOS/OEM viewport dimming or black frames, preserves
  `SessionState` across LRU background eviction and `Application.onTrimMemory` (only under genuine running-critical or background memory pressure,
  never on normal `TRIM_MEMORY_UI_HIDDEN` app switching) cleanup, isolates
  secondary profiles via GeckoView `contextId` (`BrowserProfileStore` & `ServiceScreenGecko`), and isolates Incognito
  tabs via `usePrivateMode(true)`.
- **`ui/components/UpdateAvailableSheet.kt`, `ChangelogCatalogFormatter.kt` & `ui/screens/BrowserAlertsScreen.kt`**:
  Presents app/beta updates via a compact two-pill modal (`Download & Install` and `About This Update`)
  that deep-links directly into the in-app **Updates & Alerts** center with rich parsed Markdown
  changelog catalogs categorized by `Added`, `Changed`, `Fixed`, `Security`, `Removed`, and `Highlights`,
  plus 10-by-10 paginated release browsing (`UpdateChecker.releasesPage` + `Load more releases (10)`).
- **`data/GitHubCommunityRepository.kt` & `ui/screens/support/CommunityCreditsScreen.kt`**:
  Fetches, ranks, and caches (15 min TTL, offline fallback) two equal **Creator** profiles displayed as
  separate matching cards (`@BansifyOfficial` and `Pawan Kumar Meena` / `@PawanGothwaad`, both badged
  `CREATOR` with no repo/star/follower/commit counters), ranked repository contributors (bots excluded),
  and ranked issue reporters (PRs excluded; raw bottom issue list omitted), reusing `DiscoverImageCache`
  for avatars without adding Coil.
- **`ui/components/ChromeToolbar.kt`, `ChromeToolbarGesturesAndMenus.kt`, `TabSwipePeek.kt` & `ChromeOverflowMenu.kt`**:
  Places the **Updates & Alerts** bell (with unread red dot) in the Home header between **Profile** and **Tabs**
  while **Quick Access** links to **Community**. Supports full-header horizontal tab swiping with adjacent header/page
  peek (`AdjacentTabPeekCard`), Chrome-style tab button distinction (tap/immediate vertical slide opens Tab Switcher;
  hold opens Tab Quick Options), and exact `boundsInRoot()` / screen-coordinate drag-to-select hit-testing
  (`OverflowMenuDragCoordinator` / `TabQuickMenuDragCoordinator`) so leaving menu bounds clears highlight and executes
  nothing. On desktop/tablet widths (`>= 600dp`), `DesktopLayoutHelpers` and `DesktopToolbarExtras` switch the webpage
  header to `Home → Back → Reload/Stop → Forward → [URL pill] → prioritized actions → inline Extensions → Extensions manager → 3-dot`,
  add hover/focus rings and right-click context menus, and `TabletTabStrip` provides a grouped all-tabs dropdown with
  move/close/close-others actions. Desktop mouse-wheel scrolling and click-drag panning run in `BansifyGeckoView`
  (`TOOL_TYPE_MOUSE` only) and `desktopMouseDragAndWheelScroll` on Home `LazyColumn`, where shortcuts support
  long-press drag-to-reorder persisted via `ShortcutEntity.sortOrder`. On phones, the webpage header omits the standalone
  Extensions button (Extensions lives in the 3-dot overflow menu).
- **`browser/gecko/GeckoSessionSettingsMapper.kt` & `browser/GeckoEngineController.kt`**:
  Maps `BrowserSettings` to live Gecko `ContentBlocking` (native `EtpLevel` Strict/Standard/Off
  with Firefox WebCompat shims, Total Cookie Protection dFPI, independent normal and private-mode
  cookie behaviors, cookie purging, strict social tracking protection, SafeBrowsing `Enhanced` vs `Standard`), explicit
  `prefers-color-scheme` dark-mode resolution (`resolveEffectivePreferredColorScheme` + live `uiMode`
  `configurationChanged` forwarding), native `setGlobalPrivacyControl` (`Sec-GPC` + DOM),
  native `setFingerprintingProtection`, English-only runtime `locales`, per-session `allowJavascript`, opt-in Strict
  HTTPS-Only mode (`geckoHttpsOnlyMode`, off by default alongside top-level `httpsFirstEnabled`),
  user-toggled per-host ETP shield bypasses and uniform `PERMISSION_STORAGE_ACCESS` /
  `PERMISSION_TRACKING` handling across all sites, text/page zoom, desktop mode, User-Agent
  presets/overrides, and RFP-only `GeckoJsBridge`.
- **`browser/gecko/EngineCookieSyncBridge.kt` & `assets/extensions/bansify-cookie-sync/`**:
  Built-in system WebExtension connected via `WebExtension.Port` native messaging for smooth
  real-time page zoom scaling (`page_zoom.js`), `browserSettings.overrideContentColorScheme`
  enforcement (`background.js`, which also hosts the sandboxed `UserscriptManager` runner with
  `==UserScript==` metadata matching and scoped `GM_*` APIs), non-filter dynamic/selective website force-dark styling
  (`dark_mode.js`), rendered DOM snapshots & authenticated Web App Manifest inspection (`GeckoPageHelper`),
  HTML5 `<video>` bridge telemetry/controls, and tab-scoped HTTPS login-form detection/autofill (`password_bridge.js`).
- **`browser/ExitDataCleaner.kt` & `browser/ExitCleanupService.kt`**: Opt-in Clear Data on Exit
  across Back-exit, Recents swipe-away, `MainActivity.onDestroy()`, cold boot, and warm-process
  fresh relaunch after `MainActivity.onStop()` background reclaim; closes active `GeckoSession`s
  on cookie/cache exit wipes and keeps disk pending flags durable until `storageController.clearData()`
  confirms completion.
- **`browser/gecko/ExtensionManager.kt`, `UserscriptManager.kt` & `ui/screens/ExtensionsScreen.kt`**:
  Wraps `GeckoRuntime.webExtensionController` with a dedicated **Default Extensions** catalog
  (`DEFAULT_EXTENSIONS`, currently **uBlock Origin** `uBlock0@raymondhill.net`) that is **not**
  bundled inside the APK, instead auto-downloading and activating directly from `addons.mozilla.org`
  on first launch (with connectivity-callback retry when offline and AMO v5 API fallback,
  respecting user removal/disable choices). Also supports browsing and one-tap installation from
  `addons.mozilla.org` (AMO), direct `https://.../addon.xpi` URLs anywhere on the web, local
  `.xpi` package import with ZIP + `manifest.json` validation & clear `.crx`/unsigned guidance,
  install permission prompt (`ExtensionInstallDialog`), extension action popups, enable/disable
  toggles, private-browsing allowance, and removal, plus full `.user.js` Userscript import/paste/edit/toggle
  management (`UserscriptInstallDialog`, `UserscriptEditorDialog`).

## Theming & Localization

- **Material You Dynamic Color (`ui/theme/Theme.kt`)**: Controlled by `BrowserSettings.useDynamicColor`
  (default `true`). On Android 12+ (`API 31+`), `dynamicLightColorScheme` / `dynamicDarkColorScheme`
  is applied in normal mode while Incognito tabs always retain the dark Incognito palette.
- **Theme Styles & Independent Fonts (`ui/theme/Theme.kt`, `ui/theme/Type.kt`, `res/font/`):**
  **Bansify Expressive** delivers pastel bento cards & floral artwork, while **Bansify Simple** uses a
  refined palette with selectable accent color presets & Material You Wallpaper support, a palette-tinted
  radial glow & precision dot-matrix background cover (`drawSimpleAmbientCanvas`), bordered rounded-squircle
  toolbar buttons, elevated Home dock cards, and a crisp elevated 3-dot menu. Typography (`AppFontStyle`) is
  decoupled from theme style with bundled local fonts and defaults to **`Bansify Expressive Font`**
  (`Space Grotesk`) across both themes (`Bansify Simple` / `Inter` + `Plus Jakarta Sans`, `Outfit`, `DM Sans`,
  `Manrope`, `Lora`, and `JetBrains Mono` also available).
- **Tablet/Desktop Layout & Seamless Home (`ui/components/TabletTabStrip.kt`, `ui/screens/ChromeHomeScreen.kt`, `ui/components/DiscoverSection.kt`):**
  `TabletTabStrip` adapts its backdrop, active/inactive tab cards, borders, accents, `+` shape, and font to
  **Expressive**, **Simple**, and **Incognito** modes. `ChromeHomeScreen` extends its canvas and ambient glow
  behind the transparent Android status bar (`topSystemBarPadding` applied inside the screen rather than an
  opaque bar shield) and renders the Discover feed in a responsive 1/2/3/4-column grid (`BoxWithConstraints` +
  chunked `Row`s inside `LazyColumn`).
- **English-Only Localization (`res/values/strings.xml`)**:
  All user-facing UI strings are externalized in English-only `strings.xml` with `localeFilters`
  restricted to `"en"` (no regional `values-*` locale folders or language-switching settings).

## State

`BrowserViewModel` exposes `StateFlow`s, so the UI recomposes without holding business
logic:

| Flow | Meaning |
|---|---|
| `tabs` | open tabs with title, url, favicon, incognito flag, desktop flag, active tab id |
| `settings` | every user preference (see `BrowserPreferences`) |
| `account` | Bansify account state and sync toggles |
| `profiles` / `activeProfile` | multi-profile browser isolation (`BrowserProfileStore`) |
| `addressBar` | omnibox text, focus, editing state |
| `pageState` | loading progress, title, url, canGoBack/canGoForward, ETP blocked count |
| `downloadProgress` / `downloadChipSavedVisible` | active download progress map and 3s completion chip state |
| `discoverState` | homepage Discover news/articles feed (`DiscoverFeedRepository`) |
| `credentials` / `pendingPasswordCapture` / `activeTabFillableCredentials` | encrypted credentials list, user-confirmed save/update prompt state, and origin-matched fill chips |
| `readingList` | offline-saved Reading List items with extracted article text, thumbnail, and read/unread status |
| `pendingHomeScreenShortcut` | inspected Web App Manifest (`<link rel="manifest">`) metadata for Add to Home screen confirmation |

## Persistence

**Room** (`BrowserDatabase`, version 9 with explicit migrations `MIGRATION_1_2` through `MIGRATION_8_9`, no destructive fallback) — profile-scoped tables including `passkeys`, all with a DAO in `BrowserDao`:

| Table | Holds |
|---|---|
| `bookmarks` | title, url, folder, created timestamp, `profileId` |
| `history` | title, url, visited timestamp, `profileId` |
| `downloads` | file name, url, path, status, size, mimeType, downloadManagerId, timestamp, `profileId` |
| `shortcuts` | new-tab page tiles, `profileId` |
| `saved_tabs` | unlimited open tabs persisted across restarts, including `groupName`, `groupColor`, `sortOrder`, `profileId`, and bounded MRU serialized Gecko `sessionStateJson` |
| `credentials` | origin, username, AES-GCM `passwordCipher`, `iv`, `createdAt`, `profileId` (encrypted via Android Keystore `PasswordCrypto`; never stores plaintext passwords) |
| `reading_list` | title, url, domain, extracted offline `articleText`, `thumbnailBase64`, `isRead`, `savedAt`, `profileId` |

**DataStore / Preferences** (`BrowserPreferences`) — search engine, address-bar position, theme mode,
optional website force dark (`forceDarkWebsites`), dynamic color (`useDynamicColor`), homepage, New Tab Page feed section switches
(`showNtpShortcuts`, `showNtpBookmarks`, `showNtpBansifyServices`, `showNtpDiscover`),
ETP level (`geckoEtpLevel`), Total Cookie Protection (`geckoTotalCookieProtection`), HTTPS-Only mode (`geckoHttpsOnlyMode`),
Do Not Track, Resist Fingerprinting (`geckoResistFingerprinting`), third-party cookie policy,
JavaScript/cookies/pop-ups switches, desktop-site default, media autoplay, text zoom,
download notifications, Clear-on-Exit selections, and incognito lock.

## Accounts

Sign-in is real OAuth 2.0 + PKCE (S256) against `accounts.bansify.com`:

- `data/BansifyOAuth.kt` — authorize/token/userinfo/revoke endpoints, PKCE generation.
- `data/RealBansifyAccountProvider.kt` — begins/completes the flow, stores profile in
  DataStore, encrypts access/refresh tokens with Android Keystore before they touch disk.
- `sync/SyncEngine.kt` + `sync/SyncApi.kt` — two-way profile-scoped push/pull of bookmarks,
  open/closed tab tombstones, and portable PBKDF2 + AES-GCM end-to-end encrypted (`SyncCrypto`)
  credentials, shortcuts, and settings against the `browser` worker (`api.browser.bansify.com`),
  preserving passphrase mismatch safety. History is never read by the engine.
- `data/BansifyAccount.kt` — account state model and per-category sync toggles.

The consent page opens in a tab; the redirect returns to
`com.bansify.browser:/oauth/callback` (single slash, no authority) which
`MainActivity` forwards to `completeSignIn`. See
[INFRASTRUCTURE.md](INFRASTRUCTURE.md) for the registered OAuth client.

## Conventions that keep the architecture honest

- Screens take state and callbacks; they never construct a repository or a `GeckoSession`.
- The ViewModel never touches `Context` beyond what it is given at construction.
- Anything that must survive process death goes to Room or DataStore, never to a field.
- Web pages are rendered by Mozilla `GeckoView`; the app's own HTTP calls (`sync/SyncApi`,
  `UpdateChecker`, `DiscoverFeedRepository`, `CommunityReportApi`) never handle general web page navigation.

## Bot verification, cookies and the user agent

Three details decide whether Cloudflare Turnstile, reCAPTCHA and hCaptcha let a visitor
through:

1. **The user agent must look like a real browser.** `UserAgentUtils.normalize()` strips any
   embedded tokens (`; wv`, `Version/4.0`) and preserves the real Gecko/Firefox engine
   version (`toDesktop()` derives desktop mode from the normalized UA cleanly, and per-tab or
   developer UA presets apply cleanly via `GeckoSessionSettingsMapper`).
2. **Cookie policy is driven by user settings and Gecko Total Cookie Protection (dFPI).**
   Normal tabs isolate third-party storage per site without disabling first-party cookies, and
   Incognito tabs use isolated `usePrivateMode(true)` containers that clear on exit.
3. **Viewport and user agent mode stay synchronized.** Enabling Desktop Site toggles Gecko's
   `USER_AGENT_MODE_DESKTOP` along with `DISPLAY_MODE_BROWSER`, avoiding mobile-viewport/desktop-UA
   mismatches flagged by bot challenges.
