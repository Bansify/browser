# Testing

## Layers

| Layer | Location | Runs |
|---|---|---|
| JVM unit tests | `app/src/test/java/com/bansify/browser/` | `./gradlew :app:testDebugUnitTest` |
| Robolectric | same folder (`ExampleRobolectricTest`) | part of the unit test task |
| Instrumented | `app/src/androidTest/java/com/bansify/browser/` | `./gradlew :app:connectedDebugAndroidTest` (device needed) |
| CI | `.github/workflows/quality.yml` | rules gate, unit tests, debug + release ABI assemble, lint |

Fourteen JVM test classes ship today (the two `Example*` files remain as templates):

| Test | Covers |
|---|---|
| `UrlUtilsTest` | search-vs-URL detection, scheme handling, extension/internal URL guards, display URL |
| `UserAgentUtilsTest` | Gecko/Android UA normalisation (no `; wv`, no `Version/4.0`), desktop UA transformation |
| `GeckoEngineIntegrationTest` | Native ETP level & `AntiTracking` mapping, cookie purging, separate normal/private cookie behavior, per-profile `contextId` isolation & English-only `DEFAULT_LOCALES`, `GeckoPromptBridge` popup/queue handling, `GeckoPageHelper` full-stream/charset/manifest parsing, native GPC & RFP-only DOM bridge, website dark mode, HTTPS-Only default off, uniform `StorageAccess` & per-site ETP shield bypasses, AMO & Default Extensions catalog/API validation |
| `ExitDataCleanerTest` | Opt-in Clear-on-Exit defaults, warm-relaunch cleanup after `onStop`, durable pending flags, config-change safety |
| `SyncMergeTest` | bookmark/credential merge plans, tombstones, last-write-wins |
| `SettingsPersistenceTest` | DataStore defaults, `forceDarkWebsites` + privacy round-trips, Default Extensions seeding & status prefs |
| `Phase1FeaturesTest` / `Phase2FeaturesTest` | dynamic colour, tab groups, password vault, reading list |
| `SoundThrottleTest` | download/notification sound throttling |
| `UpdateCheckerTest` | release-feed parsing, ABI asset matching, and version comparison |
| `ServiceHubTest` / `DeveloperModeTest` | service hub routing and developer diagnostics/UA tools |

## What is worth testing next

1. Room DAOs — bookmark, history, and profile-isolated inserts, deletes, and ordering (Robolectric).
2. `BrowserViewModel` tab operations — new/close/switch, incognito isolation.
3. `GeckoSessionSettingsMapper` desktop mode and custom UA preset mapping.
4. OAuth/PKCE helpers in `BansifyOAuth` (pure functions).

## Manual QA checklist

Run this on a phone and, where possible, on a TV/tablet before a release.

**Startup**
- [ ] Cold start shows the new tab page, no flicker, no crash
- [ ] Rotating the device keeps the page and the tab strip state

**Browsing (GeckoView)**
- [ ] Type a URL → loads; type a search term → goes to the configured search engine
- [ ] Back / forward / reload / stop behave correctly
- [ ] Desktop Site toggle loads full desktop layout and preserves zoom behavior
- [ ] Long press a link → open in new tab, copy link, download
- [ ] `target=_blank` pop-up opens as a new tab, not a dead page
- [ ] File chooser (upload) opens and returns a file
- [ ] Video plays inline and in fullscreen; media notification stops when the tab closes

**Extensions & Privacy**
- [ ] **uBlock Origin** is not bundled inside the APK, appears in the **Default Extensions** category, auto-installs and activates on first run (with offline retry when connectivity returns), and respects user disable/uninstall across restarts
- [ ] Install an add-on from `addons.mozilla.org` or local `.xpi` and open its extension action
- [ ] ETP Standard/Strict/Off, Total Cookie Protection (dFPI), Resist Fingerprinting (RFP), & custom allowlist persist and update live
- [ ] Pages containing embedded `http://` images on HTTPS sites render all images cleanly with default settings (Strict HTTPS-Only off)
- [ ] Cross-site OAuth/SSO logins (popups, redirects, and embedded `requestStorageAccess()` frames) complete cleanly across any provider without hardcoded domain allowlists
- [ ] Clear browsing data on exit (opt-in) removes selected history, cookies, and cache reliably across Back-exit, Recents swipe, and background kill + relaunch

**Tabs**
- [ ] Open several tabs, switch, close; the correct tab stays active
- [ ] Incognito tab uses private mode, writes no history, and clears state after closing all incognito tabs
- [ ] Saved tabs restore after a restart

**Data**
- [ ] Bookmark / unbookmark from the toolbar menu
- [ ] History records visits and can be cleared
- [ ] Download completes, appears in Downloads, opens from there
- [ ] "Delete browsing data" clears what it says it clears

**Settings**
- [ ] Address bar position switches top/bottom and survives a restart
- [ ] Theme mode (system/light/dark) applies immediately to browser chrome & dark-capable websites (`prefers-color-scheme: dark`)
- [ ] Force dark theme on websites (off by default) toggles darkening on light-only sites without breaking already-dark websites
- [ ] JavaScript, pop-ups, HTTPS-Only, and third-party cookie switches take effect on live sessions
- [ ] Page zoom scale (50%–200%) updates open GeckoView tabs immediately

**Account surface**
- [ ] Sign-in screen opens, back works, no crash with no network

**Platform**
- [ ] `ACTION_VIEW` from another app opens the link in this browser
- [ ] Back gesture at the start of history leaves the app instead of looping
- [ ] TV remote D-pad can move through the toolbar and page links (TV builds)
