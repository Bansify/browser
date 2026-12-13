# Testing

## Layers

| Layer | Location | Runs |
|---|---|---|
| JVM unit tests | `app/src/test/java/com/bansify/browser/` | `./gradlew :app:testDebugUnitTest` |
| Robolectric | same folder (`ExampleRobolectricTest`) | part of the unit test task |
| Instrumented | `app/src/androidTest/java/com/bansify/browser/` | `./gradlew :app:connectedDebugAndroidTest` (device needed) |
| CI | `.github/workflows/quality.yml` | rules gate, unit tests, debug assemble, lint |

Thirteen JVM test classes ship today (the two `Example*` files remain as templates):

| Test | Covers |
|---|---|
| `UrlUtilsTest` | search-vs-URL detection, scheme handling, display URL |
| `UserAgentUtilsTest` | UA normalisation (no `; wv`, no `Version/4.0`) |
| `AdBlockerTest` | host-list matching, subdomains, main-frame never blocked |
| `SyncMergeTest` | bookmark/credential merge plans, tombstones, last-write-wins |
| `SettingsPersistenceTest` | DataStore defaults and round-trips |
| `Phase1FeaturesTest` / `Phase2FeaturesTest` | dynamic colour, tab groups, password vault, reading list |
| `SoundThrottleTest` | download/notification sound throttling |
| `UpdateCheckerTest` | release-feed parsing and version comparison |
| `ServiceHubTest` / `DeveloperModeTest` | service hub routing and dev tools |

## What is worth testing next

1. Room DAOs — bookmark and history insert, delete, ordering (Robolectric).
2. `BrowserViewModel` tab operations — new/close/switch, incognito isolation.
3. `PageTranslator` DOM-walk guards (skipped elements, restore path).
4. OAuth/PKCE helpers in `BansifyOAuth` (pure functions).

## Manual QA checklist

Run this on a phone and, where possible, on a TV/tablet before a release.

**Startup**
- [ ] Cold start shows the new tab page, no flicker, no crash
- [ ] Rotating the device keeps the page and the tab strip state

**Browsing**
- [ ] Type a URL → loads; type a search term → goes to the configured search engine
- [ ] Back / forward / reload / stop behave correctly
- [ ] Long press a link → open in new tab, copy link, download
- [ ] `target=_blank` pop-up opens as a new tab, not a dead page
- [ ] File chooser (upload) opens and returns a file
- [ ] Video plays inline and in fullscreen; audio stops when the tab closes

**Tabs**
- [ ] Open several tabs, switch, close; the correct tab stays active
- [ ] Incognito tab does not appear in history and is gone after closing all incognito tabs
- [ ] Saved tabs restore after a restart

**Data**
- [ ] Bookmark / unbookmark from the toolbar menu
- [ ] History records visits and can be cleared
- [ ] Download completes, appears in Downloads, opens from there
- [ ] "Delete browsing data" clears what it says it clears

**Settings**
- [ ] Address bar position switches top/bottom and survives a restart
- [ ] Theme mode (system/light/dark) applies immediately
- [ ] JavaScript, images, pop-ups and cookies switches take effect on the next load
- [ ] Text zoom and force-enable-zoom affect page rendering

**Account surface**
- [ ] Sign-in screen opens, back works, no crash with no network

**Platform**
- [ ] `ACTION_VIEW` from another app opens the link in this browser
- [ ] Back gesture at the start of history leaves the app instead of looping
- [ ] TV remote D-pad can move through the toolbar and page links (TV builds)
