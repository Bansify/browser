# Prompt: Developer Mode for Bansify Browser — one phase, ship-ready

Copy everything below into the AI you are using.

---

## Your task

Add a **Developer Mode** to **`Bansify/browser`**, an Android browser built on WebView (Kotlin + Jetpack Compose). Ship it in **one phase**: one branch, one pull request, complete and production-quality. No half-features, no placeholder screens, no "coming soon" rows.

This mode is for developers using the browser, not for us debugging the app. It must be small, fast, honest about what WebView can and cannot do, and safe to ship on Google Play.

## Repository facts (verify, do not assume)

- Repo `Bansify/browser`, branch `main`, latest release v1.0.162.
- Package **and** namespace are `com.bansify.browser` — never change either.
- Stack: Kotlin, Compose (Material 3 Expressive), Room (DB v3, migrations `MIGRATION_1_2`, `MIGRATION_2_3`), DataStore Preferences, ViewModel + StateFlow, Gradle KTS with a version catalog.
- **R8 is on for release** (`isMinifyEnabled`, `isShrinkResources`), rules in `app/proguard-rules.pro`. Any code reached by reflection or by name needs a keep rule — a feature that works in debug and crashes in release is a failed feature.
- `ndk.abiFilters` = `arm64-v8a`, `armeabi-v7a` (universal APK, ~43 MB). Do not add native dependencies.
- CI: `quality.yml` runs rules-grep, unit tests, `assembleDebug` **and** `assembleRelease` (R8), plus lint. `build_apk.yml` builds and signs the release and prints artifact sizes.

Files you will touch (read them first):

- `app/src/main/java/com/bansify/browser/browser/WebViewPool.kt` — WebView lifecycle, clients, settings, downloads, ad blocking, permissions, errors, state save/restore
- `app/src/main/java/com/bansify/browser/viewmodel/BrowserViewModel.kt`
- `app/src/main/java/com/bansify/browser/ui/BrowserApp.kt`
- `app/src/main/java/com/bansify/browser/ui/screens/SettingsSubScreens.kt` (the `ABOUT` block is where the unlock lives)
- `app/src/main/java/com/bansify/browser/data/` — `BrowserModels.kt`, `BrowserPreferences.kt`, `SitePermissions.kt`
- `app/src/main/res/values/strings.xml`, `values-hi/strings.xml`, `values-mr/strings.xml`

## Hard rules

1. **Do not edit anything under `.github/workflows/`.**
2. **No new native dependencies.** This mode is pure Kotlin + WebView APIs.
3. **No Room schema change.** Store developer settings in DataStore, like the existing site-permission store.
4. **Every user-facing string goes into `strings.xml`** plus the existing Hindi and Marathi files. No hardcoded UI text.
5. **Accessibility:** `contentDescription` on every icon, touch targets ≥ 48dp, no colour-only meaning.
6. **R8-safe:** if you add a `@JavascriptInterface` bridge or any class reached by name, add the keep rule and verify the release build on the PR (CI builds it).
7. **Privacy:** nothing in this mode may upload data. Logs are local, in memory, and cleared on exit unless the user exports them.
8. **Security:** remote debugging is **off** by default, is switched off whenever the user leaves Developer Mode, and is never enabled in a release build unless the toggle is on.
9. **No secrets, no analytics, no telemetry.**
10. Use your own judgement on edge cases: empty states, long values, rotation, process death, dark theme, RTL, 200% font scale, no network.

## Unlock and gating

- Tapping **"Application version"** in Settings → About **7 times within 5 seconds** unlocks Developer Mode.
- Show a short snackbar on tap 4 onwards ("4 taps to go…"), and a confirmation when unlocked.
- Once unlocked, a **"Developer options"** row appears in Settings (in the existing list, near About).
- Settings → Developer options has a **master switch**. Turning it off hides the entry, disables remote debugging and clears in-memory logs.
- Persist `developerModeUnlocked` and `developerOptionsEnabled` in DataStore.
- Add a **"Reset developer settings"** action that clears every developer preference and locks the mode again.
- Developer Mode is available in **all** builds (Play and sideload). It is user-initiated and Play-compliant.

## The eight features

### 1. Remote debugging toggle
- Switch inside Developer options: *"Enable remote debugging (chrome://inspect)"*.
- When on: call `WebView.setWebContentsDebuggingEnabled(true)` **before** any WebView is created, and again when toggled at runtime.
- When off, or when Developer Mode is switched off, call `setWebContentsDebuggingEnabled(false)`.
- Show the exact instructions inline: connect USB, open `chrome://inspect` on a desktop, select this device.
- **Done when:** toggling on makes the running WebView appear in `chrome://inspect`, toggling off removes it, and a fresh launch with the toggle off never enables it.

### 2. JavaScript console
- Two parts in one screen: an **input** (run JS on the active tab) and an **output** list.
- Capture page console output with `WebChromeClient.onConsoleMessage`: level, message, source file and line.
- Each entry: level badge (log/warn/error), message, source, timestamp. Errors tinted, monospace, selectable text.
- Actions: clear, copy all, filter by level.
- Running a snippet shows the returned value (JSON-decoded when possible).
- Cap the buffer at 500 entries (ring buffer), so a noisy page cannot exhaust memory.
- **Done when:** `console.log("hi")` on a page appears within a second, a thrown error appears as an error entry, running `document.title` prints the title, and the buffer never exceeds 500.

### 3. Page source viewer
- Shows the current page's HTML (`document.documentElement.outerHTML`), monospace, scrollable.
- Search inside the source with match count, plus "copy all".
- Loading state while fetching, and a clear message when the page is a new-tab page or has no document.
- **Done when:** the source matches what the page actually rendered (not the network response), search jumps between matches, and a 5 MB page opens without freezing the UI.

### 4. Device and WebView info
A read-only list, grouped:

| Group | Values |
|---|---|
| App | version name, version code, package, install source (Play / sideload), signature SHA-256 (first 16 chars), ABI list |
| Engine | WebView package and version, Chromium major version, default user agent |
| Screen | width × height in dp, density, DPR, refresh rate if available, current orientation |
| Device | manufacturer, model, Android version, SDK level |
| Features | result of `WebViewFeature.isFeatureSupported` for the features we use (dark mode, force dark, service worker basics, proxy controller) |

- Every value copyable with a long press; one "copy all as text" action.
- **Done when:** every value is real (no placeholders), nothing crashes on API 24, and the block can be pasted into a bug report and read clearly.

### 5. User-agent switcher
- Applies to the **active tab only**, immediately, without a reload prompt.
- Presets: *Default (device)*, *Chrome Android*, *Desktop Chrome*, *Custom…*.
- Custom field with validation (must look like a UA) and a "reset to device default" action.
- Show the effective UA under the switcher so the user can confirm.
- Reuse the existing per-tab UA mechanism in `WebViewPool` (`defaultUserAgents`, `setDesktopSite`); do not create a second parallel path.
- **Done when:** switching changes what the page sees on the next request (verify with a UA-echo page), the default restores exactly the original UA, and the choice survives tab switch.

### 6. Site data (cookies + localStorage)
For the **current site only**:
- **Cookies:** list name and value from `CookieManager.getCookie(url)`, with a per-cookie delete and "delete all for this site".
- **localStorage:** list keys and values (truncated to 200 characters with expand), delete single key, clear all.
- **One-tap "Clear this site's data"** that removes cookies, localStorage, sessionStorage and the cache for that origin.
- Warn before clearing, and show what was removed.
- **Done when:** a cookie set by the page appears in the list, deleting it makes the site treat the user as logged out, and clearing leaves other sites untouched.

### 7. Error log
- Ring buffer (200 entries) of:
  - `onReceivedError` (main frame and subresources), with URL, error code and description
  - `onReceivedSslError`, with host and the certificate problem
  - `onRenderProcessGone`, with whether it crashed and the tab title
  - blocked ad requests are **not** here (they live in the ad-block counter)
- Each entry: type, URL (truncated, expandable), code, timestamp.
- Actions: clear, copy all.
- **Done when:** loading a dead host, a bad-certificate host and a crash-test page each produce exactly one correct entry.

### 8. Developer options screen (the container)
- Sections in this order: *Remote debugging*, *JavaScript console*, *Page source*, *Device and WebView info*, *User agent*, *Site data*, *Error log*, then a red *Reset developer settings*.
- Each row: icon, title, one-line description, chevron.
- A persistent banner at the top: "Developer options are on. These tools expose page data — turn them off when you are done."
- Sub-screens are full screens with a back arrow, consistent with the existing Settings sub-screens.
- **Done when:** every row opens something real, back navigation works, and the screen looks native next to the rest of Settings.

## Technical notes you must respect

- **Capture point for console messages:** the existing `WebChromeClient` in `WebViewPool` already has `onConsoleMessage` overridden (check it). Extend the callback interface; do not add a second client.
- **JS execution:** reuse the existing coroutine helper that wraps `evaluateJavascript` (used by the translator). Do not block the main thread waiting for results.
- **Large results:** cap what you render. A 5 MB page source must not be put into a Compose `Text` as one string — virtualise or truncate with an explicit "showing first N KB" notice.
- **Logging:** keep buffers in the ViewModel (not in Compose state) so rotation does not lose them, and clear them when Developer Mode is switched off.
- **Do not break existing behaviour:** ad blocking, per-site permissions, downloads, popups, incognito isolation, bot-verification fixes (UA normalisation, global cookie flag, viewport rule), state restore.
- **R8:** verify the release build compiles and that no new class is stripped. CI builds `assembleRelease` on the PR — a green compile there is your proof.

## Tests you must add

Pure logic, JVM unit tests (no Robolectric unless you need Android APIs; if you do, `sdk=34` is pinned):

1. Unlock counter: 7 taps inside the window unlocks; 7 taps spread over 6 seconds does not.
2. UA presets resolve to the expected strings, and "Default" restores the device UA.
3. Console ring buffer: adding 600 entries keeps the newest 500 in order.
4. Error log ring buffer behaves the same way.
5. Source truncation: a value over the limit is cut and reports the original size.
6. Cookie parsing: `"a=1; b=2"` becomes two entries; empty and malformed input return an empty list.

## Definition of done

- [ ] `./gradlew :app:assembleDebug :app:assembleRelease` passes (release proves R8)
- [ ] `./gradlew :app:testDebugUnitTest` passes with the new tests
- [ ] `./gradlew :app:lintDebug` passes with no new errors
- [ ] Strings added to `values`, `values-hi`, `values-mr`
- [ ] Every icon has `contentDescription`; touch targets ≥ 48dp
- [ ] Remote debugging defaults to off and is disabled when Developer Mode is off
- [ ] No new dependency, no Room change, no workflow change
- [ ] Logs are in-memory only and cleared when the mode is switched off
- [ ] Existing features still work (smoke list: ad block, permissions dialog, download progress, popups, incognito, error overlay, update check)
- [ ] CI `Quality Gate & Tests` green **before** merging

## What you must not build

Proxy configuration, custom request headers, a `chrome://flags`-style feature-flag page, WebView tracing, certificate-error override, screenshots, crash-test buttons, HAR export. They are out of scope for this phase — do not add them "while you are there".

## Report when done

1. A table: feature → what shipped → files → how you verified it.
2. Anything you could not do as specified, and why (be specific about WebView API limits).
3. Any bug you found in the surrounding code and fixed.
4. The new release APK size compared to the previous one (the CI job summary prints it).

Do not summarise this prompt back. Do the work.
