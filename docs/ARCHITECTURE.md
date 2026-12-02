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
│              client, download and permission plumbing        │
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
- a `WebChromeClient` for progress, title, favicons, JS dialogs, file chooser and
  `target=_blank` pop-ups;
- a `WebViewClient` that maps URL loading, SSL errors, safe-browsing hits and download
  requests into the ViewModel;
- downloads go through Android's `DownloadManager`, so they survive the app being closed.

Incognito tabs are separate `WebView` instances with their own (cleared) data directory
behaviour and are dropped when the last incognito tab closes.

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

## Persistence

**Room** (`BrowserDatabase`, version 1) — five tables, all with a DAO in `BrowserDao`:

| Table | Holds |
|---|---|
| `bookmarks` | title, url, created timestamp |
| `history` | title, url, visited timestamp |
| `downloads` | file name, url, path, status, size, timestamp |
| `shortcuts` | new-tab page tiles |
| `saved_tabs` | tabs the user parked for later |

**DataStore** (`BrowserPreferences`) — search engine, address-bar position, theme mode,
homepage, safe-browsing level, HTTPS-first, Do Not Track, third-party cookie policy,
JavaScript/cookies/pop-ups/images switches, desktop-site default, media autoplay, text zoom,
force-enable zoom, download notifications, preferred language, offer-to-translate and the
incognito-on-leave lock. Every key is a typed `Preferences.Key`.

## Accounts

`data/BansifyAccount.kt` stores a **local** account state (display name, email, avatar
colour, sync toggles) in its own DataStore. It is a UI placeholder: it does not talk to the
Gothwad Accounts service and it does not sync anything yet. Real SSO is tracked in
[ROADMAP.md](ROADMAP.md).

## Conventions that keep the architecture honest

- Screens take state and callbacks; they never construct a repository or a `WebView`.
- The ViewModel never touches `Context` beyond what it is given at construction.
- Anything that must survive process death goes to Room or DataStore, never to a field.
- No network client of its own: pages are rendered by the platform `WebView`.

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

## Checking for updates

The Settings > About screen has a "Check for updates" button. What it does depends on where
this copy came from, because Google Play's Device and Network Abuse policy says an app
distributed via Play may not update itself by any method other than Play's update mechanism.

| Installed from | Path |
|---|---|
| Google Play (`com.android.vending`) | Opens the Play listing. No APK is ever downloaded. |
| Anywhere else (sideload, GitHub, website) | Downloads the release APK, verifies it, installs it |

The sideload path refuses to install anything it cannot prove is ours:

1. The APK's signing certificate must match the running app's certificate byte for byte
   (`UpdateInstaller.verifySignature`). A mismatch deletes the file.
2. The APK's `versionCode` must be newer than the installed one.
3. If the release publishes a `.apk.sha256` asset, the download is checked against it.

`UpdateChecker` reads `https://api.github.com/repos/Bansify/browser/releases/latest` and
compares dotted versions numerically, so `1.0.99` is correctly older than `1.0.100`.

One practical trap: a sideloaded build with a higher `versionCode` than the Play build cannot
be updated by Play until Play's version code catches up. Keep the Play version ahead.
