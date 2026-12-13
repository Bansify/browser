# Architecture

Single-module Android app. One activity hosts all Compose UI; a single `BrowserViewModel`
owns browser state; Room and DataStore hold everything that survives a restart.

## Layers

```text
┌─────────────────────────────────────────────────────────────┐
│ ui/          Compose screens and components (stateless)     │
│              BrowserApp → Toolbar, Omnibox, Screens         │
├─────────────────────────────────────────────────────────────┤
│ viewmodel/   BrowserViewModel — tabs, navigation, settings   │
│              exposes StateFlow, performs no I/O on the UI   │
├─────────────────────────────────────────────────────────────┤
│ data/        BrowserRepository (Room + DataStore),           │
│              BrowserPreferences, BansifyAccountStore         │
├─────────────────────────────────────────────────────────────┤
│ browser/     WebViewPool — one WebView per tab, chrome       │
│              client, download and permission plumbing,       │
│              PageTranslator (on-device ML Kit translation)   │
└─────────────────────────────────────────────────────────────┘
```

## Entry point

`MainActivity` is the only activity. It calls `enableEdgeToEdge()`, forwards `ACTION_VIEW`
intents to the ViewModel (`openUrlInActiveTab` or `createNewTab`, depending on the
"open external links in new tab" setting) and renders `BrowserApp`. `onNewIntent` handles
links that arrive while the app is already running; `launchMode` is `singleTask`.

## Tabs and WebViews

`browser/WebViewPool.kt` keeps the live `WebView` instances:

- one `WebView` per tab, created lazily and cached by tab id;
- saved WebView state bundles are keyed by `"wv_state_${tab.id}"` across activity recreation;
- a `WebChromeClient` for progress, title, favicons, JS dialogs, file chooser and
  `target=_blank` pop-ups;
- a `WebViewClient` that maps URL loading, SSL errors, safe-browsing hits and download
  requests into the ViewModel;
- downloads go through Android's `DownloadManager`, so they survive the app being closed,
  and feed a live download progress chip in `ChromeToolbar`.

Incognito tabs are separate `WebView` instances with their own (cleared) data directory
behaviour and are dropped when the last incognito tab closes.

## Dual Engine Architecture (WebView + Mozilla GeckoView & WebExtensions)

Bansify Browser supports a dual-engine architecture while keeping Android System `WebView` as
the default engine so existing users experience zero change or startup overhead:

- **`browser/engine/EngineSession.kt` & `EngineRouter.kt`**: Common reactive tab session
  contract (`loadUrl`, `goBack`, `goForward`, `reload`, `stopLoading`, `setDesktopSite`,
  `findInPage`, `findNext`, `clearFindResults`, `captureThumbnail`, `destroy`) backed by
  either `WebViewEngineSession` (wrapping `WebViewPool`) or `GeckoEngineSession` (wrapping
  `GeckoSessionRegistry`). Each tab resolves its engine via `tab.effectiveEngine(settings)`.
- **`browser/gecko/GeckoRuntimeProvider.kt`**: Thread-safe, strictly lazy singleton for
  Mozilla `GeckoRuntime` (`org.mozilla.geckoview:geckoview`). Never initialized during
  `BansifyApplication.onCreate()`; created only when the first GeckoView tab or extension
  action is opened, with graceful fallback to `WebView` if native initialization fails.
- **`browser/gecko/GeckoSessionRegistry.kt` & `ui/gecko/GeckoViewContainer.kt`**: Manages
  per-tab `GeckoSession` lifecycles (`NavigationDelegate`, `ContentDelegate`,
  `ProgressDelegate`, `ContentBlocking.Delegate`, `PermissionDelegate`, and `SessionFinder`),
  pauses background rendering via `session.setActive(false)` on hidden tabs, enforces an
  8-session LRU background cap, and releases unattached background sessions on
  `Application.onTrimMemory`.
- **`browser/gecko/GeckoSessionSettingsMapper.kt`**: Maps `BrowserSettings` to live Gecko
  `ContentBlocking` (Enhanced Tracking Protection Strict/Standard/Off, Total Cookie Protection
  dFPI, third-party cookie policies, SafeBrowsing, per-host ETP bypasses, text zoom, and
  `usePrivateMode(true)` for Incognito tabs).
- **`browser/gecko/ExtensionManager.kt` & `ui/screens/ExtensionsScreen.kt`**: Wraps
  `GeckoRuntime.webExtensionController` to support browsing and one-tap installation from
  `addons.mozilla.org` (AMO), local `.xpi` file import with ZIP + `manifest.json` validation,
  install permission prompt (`ExtensionInstallDialog`), enable/disable toggles, private-browsing
  allowance, and removal.

## On-Device ML Features

- **QR Code Scanner (`ui/components/QrScannerBottomSheet.kt`)**: Uses CameraX (`PreviewView` +
  `ImageAnalysis`) and ML Kit Barcode Scanning (`com.google.mlkit:barcode-scanning`). Accessible
  from both the omnibox and the overflow menu. HTTP/HTTPS results open in a new tab; other
  payloads run as a search.
- **Page Translation (`browser/PageTranslator.kt`)**: Uses ML Kit Language Identification
  (`com.google.mlkit:language-id`) and On-Device Translation (`com.google.mlkit:translate`).
  Walks visible DOM text nodes via injected JavaScript (skipping `<script>`, `<style>`,
  `<code>`, `<pre>`, `<textarea>`, `<input>`, and `contenteditable` elements), caches original
  node values in `window.__bansifyOrigNodes`, applies batched translations, and restores the
  original page byte-for-byte on demand.

## Theming & Localization

- **Material You Dynamic Color (`ui/theme/Theme.kt`)**: Controlled by `BrowserSettings.useDynamicColor`
  (default `true`). On Android 12+ (`API 31+`), `dynamicLightColorScheme` / `dynamicDarkColorScheme`
  is applied in normal mode while Incognito tabs always retain the dark Incognito palette.
- **Localization (`res/values/strings.xml`, `res/values-hi/strings.xml`, `res/values-mr/strings.xml`)**:
  All user-facing UI strings are externalized in `strings.xml` with complete Hindi (`hi`) and
  Marathi (`mr`) translations.

## State

`BrowserViewModel` exposes `StateFlow`s, so the UI recomposes without holding business
logic:

| Flow | Meaning |
|---|---|
| `tabs` | open tabs with title, url, favicon, incognito flag, active tab id |
| `settings` | every user preference (see `BrowserPreferences`) |
| `account` | Bansify account state and sync toggles |
| `addressBar` | omnibox text, focus, editing state |
| `pageState` | loading progress, title, url, canGoBack/canGoForward |
| `downloadProgress` / `downloadChipSavedVisible` | active download progress map and 3s completion chip state |
| `activeTabTranslationState` | per-tab ML Kit language detection, model download, and translation progress |
| `credentials` / `pendingPasswordCapture` / `activeTabFillableCredentials` | encrypted credentials list, user-confirmed save/update prompt state, and origin-matched fill chips |
| `readingList` | offline-saved Reading List items with extracted article text, thumbnail, and read/unread status |
| `pendingHomeScreenShortcut` | inspected Web App Manifest (`<link rel="manifest">`) metadata for Add to Home screen confirmation |

## Persistence

**Room** (`BrowserDatabase`, version 3 with explicit `MIGRATION_1_2` and `MIGRATION_2_3`, no destructive fallback) — seven tables, all with a DAO in `BrowserDao`:

| Table | Holds |
|---|---|
| `bookmarks` | title, url, folder, created timestamp |
| `history` | title, url, visited timestamp |
| `downloads` | file name, url, path, status, size, mimeType, downloadManagerId, timestamp |
| `shortcuts` | new-tab page tiles |
| `saved_tabs` | open tabs persisted across restarts, including `groupName`, `groupColor`, and `sortOrder` |
| `credentials` | origin, username, AES-GCM `passwordCipher`, `iv`, `createdAt` (encrypted via Android Keystore `PasswordCrypto`; never stores plaintext passwords) |
| `reading_list` | title, url, domain, extracted offline `articleText`, `thumbnailBase64`, `isRead`, `savedAt` |

**DataStore** (`BrowserPreferences`) — search engine, address-bar position, theme mode,
dynamic color (`useDynamicColor`), homepage, New Tab Page feed section switches
(`showFeedRecentlyVisited`, `showFeedBookmarks`, `showFeedDownloads`, `showFeedReadingList`),
safe-browsing level, HTTPS-first, Do Not Track, third-party cookie policy,
JavaScript/cookies/pop-ups/images switches, desktop-site default, media autoplay, text zoom,
force-enable zoom, download notifications, preferred language, offer-to-translate and the
incognito-on-leave lock. Every key is a typed `Preferences.Key`.

## Accounts

Sign-in is real OAuth 2.0 + PKCE (S256) against `accounts.bansify.com`:

- `data/BansifyOAuth.kt` — authorize/token/userinfo/revoke endpoints, PKCE generation.
- `data/RealBansifyAccountProvider.kt` — begins/completes the flow, stores profile in
  DataStore, encrypts access/refresh tokens with Android Keystore before they touch disk.
- `sync/SyncEngine.kt` + `sync/SyncApi.kt` — two-way push/pull of bookmarks, open tabs and
  already-encrypted credentials against the `browser` worker (`api.browser.bansify.com`),
  last-write-wins on the server clock. History is never read by the engine.
- `data/BansifyAccount.kt` — account state model and per-category sync toggles.

**Cross-device credential limitation:** each device stores website passwords with its own
Android Keystore AES-GCM key (`PasswordCrypto`). Sync ships the ciphertext unchanged, so
the receiving device cannot decrypt passwords synced from another device until a shared
key (or server-side re-encryption) is implemented. Do not describe credential sync as
usable across devices until then.

The consent page opens in a tab; the redirect returns to
`com.bansify.browser:/oauth/callback` (single slash, no authority) which
`MainActivity` forwards to `completeSignIn`. See
[INFRASTRUCTURE.md](INFRASTRUCTURE.md) for the registered OAuth client.

## Conventions that keep the architecture honest

- Screens take state and callbacks; they never construct a repository or a `WebView`.
- The ViewModel never touches `Context` beyond what it is given at construction.
- Anything that must survive process death goes to Room or DataStore, never to a field.
- Pages are rendered by the platform `WebView`; the only HTTP client of its own is
  `sync/SyncApi` (OkHttp) for the signed-in sync endpoints — never for page loads.

## Bot verification, cookies and the user agent

Three details decide whether Cloudflare Turnstile, reCAPTCHA and hCaptcha let a visitor
through. All three were wrong once, and the symptoms were "verification failed" and endless
captcha prompts.

1. **The user agent must look like a browser.** WebView's stock UA carries `; wv)` and
   `Version/4.0`, both of which mark an embedded app view. `UserAgentUtils.normalize()`
   removes exactly those two tokens and keeps the real engine version, so the UA still
   matches what is actually rendering the page. Desktop mode is derived from the same UA
   (`toDesktop()`), never hardcoded, for the same reason.
2. **`CookieManager.setAcceptCookie` is process-wide.** It is set from the user's cookie
   preference only — never from a single tab. Driving it from the current tab meant opening
   an incognito tab silently disabled cookies for every tab, and every challenge then failed.
3. **The viewport must agree with the UA.** A mobile UA with a 980 px overview viewport is an
   inconsistency challenge scripts flag, so `useWideViewPort`/`loadWithOverviewMode` are only
   on in desktop mode.

Cookies are flushed after each page finishes so a passed challenge survives the next launch.
