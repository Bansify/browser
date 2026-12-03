# Prompt: Chrome UI parity for Bansify Browser — 12 features in 2 phases

Copy everything below into the AI you are using.

---

## Your task

You are working on **`Bansify/browser`**, an Android browser built on WebView, written in Kotlin + Jetpack Compose. Add the **12 missing Chrome-Android UI features** listed below, in **exactly 2 phases**. Nothing may be removed — every change is additive.

Work like a senior Android engineer on a production app: read the code before you change it, keep the existing architecture, write tests, and do not fake a feature to make a checkbox green.

## Repository facts (verify these first, do not assume)

- Repo: `Bansify/browser`, branch `main`. Package **and** namespace are both `com.bansify.browser` — never change them.
- Stack: Kotlin, Jetpack Compose (Material 3 Expressive), Room (DB version 2, migration `MIGRATION_1_2` exists), DataStore Preferences, ViewModel + StateFlow, Gradle KTS, version catalog `gradle/libs.versions.toml`.
- Key files you will touch (read them first):
  - `app/src/main/java/com/bansify/browser/browser/WebViewPool.kt` — WebView lifecycle, clients, settings, downloads, ad blocking, permissions, state save/restore
  - `app/src/main/java/com/bansify/browser/browser/AdBlocker.kt`, `UserAgentUtils.kt`, `UrlUtils.kt`
  - `app/src/main/java/com/bansify/browser/data/` — `BrowserModels.kt`, `BrowserPreferences.kt`, `BrowserEntities.kt`, `BrowserDao.kt`, `BrowserRepository.kt`, `BrowserDatabase.kt`, `SitePermissions.kt`
  - `app/src/main/java/com/bansify/browser/viewmodel/BrowserViewModel.kt`
  - `app/src/main/java/com/bansify/browser/ui/BrowserApp.kt`
  - `app/src/main/java/com/bansify/browser/ui/components/` — `ChromeToolbar.kt`, `ChromeOverflowMenu.kt`, `ReadingModeOverlay.kt`
  - `app/src/main/java/com/bansify/browser/ui/screens/` — `NewTabScreen.kt`, `OmniboxOverlay.kt`, `TabSwitcherScreen.kt`, `SettingsScreen.kt`, `SettingsSubScreens.kt`, `DownloadsScreen.kt`, `BookmarksScreen.kt`, `HistoryScreen.kt`
  - `app/src/main/java/com/bansify/browser/ui/theme/` — `Color.kt`, `Theme.kt`, `Type.kt`
- CI: `.github/workflows/quality.yml` runs `AGENTS.md rules`, unit tests and `assembleDebug` + lint on every PR.

## Hard rules — do not break these

1. **Never edit or add files under `.github/workflows/`.** The three existing workflows stay as they are.
2. **Never change** `applicationId` or `namespace` (`com.bansify.browser`).
3. **Room:** any schema change needs a version bump **and** a real `Migration`. `fallbackToDestructiveMigration` must never be the path a user update takes — existing bookmarks, history and downloads must survive.
4. **Do not regress the bot-verification work** (this cost a release to fix):
   - `UserAgentUtils.normalize()` stays applied to every WebView UA.
   - `CookieManager.setAcceptCookie` is set **only** from the user's cookie setting, never per tab.
   - `useWideViewPort` / `loadWithOverviewMode` stay desktop-mode only.
5. **Do not regress ad blocking:** `shouldInterceptRequest` never blocks main-frame requests; the per-site allowlist keeps working.
6. **Do not regress incognito:** no DOM storage, no cache, `FLAG_SECURE` while open, cookie wipe on last close.
7. **No secrets in the repo or in chat.** No keystore, token or password ever printed.
8. **All user-facing text goes into `res/values/strings.xml`.** Zero hardcoded UI strings in new code.
9. **Accessibility:** every icon needs `contentDescription`, touch targets ≥ 48dp, use `Icons.AutoMirrored.*` where direction matters.
10. **Tests:** pure logic → JVM unit tests. Android-dependent → Robolectric with `sdk=34` (pinned in `app/src/test/resources/robolectric.properties`; SDK 36 has no runtime). Add tests for anything you build that has logic.
11. **Honesty over green checkmarks.** If a feature cannot be implemented as described (e.g. a real PWA install inside a WebView), implement the closest honest version and document the limit in the PR body. Never ship a menu item that does nothing.
12. **Use your own judgement** on edge cases: empty states, permission denial, offline, rotation, process death, RTL, large font sizes, low-RAM devices. If you find a bug in the surrounding code while working, fix it in the same PR and say so.

## Working method

- Phase 1 → branch `feat/chrome-parity-p1`, one PR, wait for `Quality Gate & Tests` to be **green**, then squash-merge.
- Phase 2 → branch `feat/chrome-parity-p2`, same discipline, based on the merged Phase 1.
- Do **not** start Phase 2 before Phase 1 is merged.
- Every PR body: a table of what shipped per item, the files touched, how it was verified, and an explicit "honest limits" section.
- Update `docs/ARCHITECTURE.md` for anything architectural and `docs/` feature notes for user-visible behaviour.

---

# PHASE 1 — six features (visible, self-contained, low blast radius)

### 1. Dynamic colour (Material You)
- New setting `useDynamicColor` (default **on** for API 31+), in `BrowserSettings` + `BrowserPreferences`.
- `Theme.kt`: on API 31+ build the scheme from `dynamicLightColorScheme(context)` / `dynamicDarkColorScheme(context)` when the setting is on; otherwise keep the current brand palette. Below API 31 always use the brand palette.
- Settings → Appearance: "Use wallpaper colours (Android 12+)" switch, disabled (with a short explanation) on older versions.
- **Done when:** the app recolours to the wallpaper on API 31+, the brand palette is unchanged when the switch is off, nothing crashes on API 24–30, and the switch persists across restart.

### 2. Localisation baseline
- Extract **every** hardcoded user-facing string in `ui/` into `res/values/strings.xml` (grep for `Text("`, `label = "`, `title = "`, `subtitle = "`, snackbar messages).
- Ship **Hindi (`values-hi`) and Marathi (`values-mr`)** translations for all extracted strings. Other locales fall back to English.
- Check every screen with the long Hindi strings: nothing may truncate badly or overlap (test at 320dp width and 200% font scale).
- **Done when:** no user-facing literal remains in `ui/`, `values-hi` and `values-mr` build, and a system locale switch changes the app language.

### 3. Microphone in the omnibox
- Mic icon inside the omnibox (Chrome position: right side, before the tab counter), visible when the field is empty or has text.
- Reuse the existing `RecognizerIntent` voice flow already used on the new tab page. No new dependency, no new permission (`RECORD_AUDIO` is already declared).
- **Done when:** tapping the mic starts speech recognition, the recognised text lands in the omnibox and runs as a search, and a device without a mic or recogniser shows a message instead of crashing.

### 4. QR code scanner
- Entry points: the overflow menu **and** an icon in the omnibox.
- Use ML Kit barcode scanning (`com.google.mlkit:barcode-scanning`) with CameraX preview in a Compose sheet.
- On decode: `http`/`https` URL → open it in a new tab; anything else → search it.
- `CAMERA` is already in the manifest; request it at runtime with `ActivityResultContracts.RequestPermission` and explain on denial.
- **Done when:** a QR containing a URL opens that URL, a non-URL payload runs a search, denial shows an explanation, and the camera is released when the sheet closes.

### 5. Download chip in the toolbar
- While any download is active, show a compact chip in the toolbar area (progress ring or percentage) fed by the existing `viewModel.downloadProgress`.
- Tap → open the Downloads overlay. On completion, flip to a "Saved" state for ~3s then hide.
- **Done when:** the chip appears within a second of a download starting, updates live, disappears after completion, and never covers the omnibox or the security chip.

### 6. Real page translation
- On-device translation with ML Kit: `com.google.mlkit:translate` (translation) + `com.google.mlkit:language-id` (detection). No API key, no server, works offline after the model downloads.
- Flow: menu "Translate…" → sheet showing the detected source language and a target picker (at least Hindi, Marathi, English, Bengali, Tamil, Telugu, Gujarati, Kannada, Malayalam, Punjabi, Urdu) → "Translate" → inject JS that walks **text nodes** and replaces them with translated text, keeping the original in a map → "Show original" restores exactly.
- Never touch `<script>`, `<style>`, `<code>`, `<pre>`, or input values. Batch requests; never freeze the UI. Show model-download progress on first use.
- **Done when:** an English page translates to Hindi, "Show original" restores it byte-for-byte, layout survives, JS-disabled pages show a clear message, and a missing model degrades to a clear prompt instead of a crash.

---

# PHASE 2 — six features (bigger surfaces, own data model)

### 7. Tab groups (full UI)
- The model already has `groupName`/`groupColor` on `BrowserTab` and the menu has "Add tab to new group" — build the missing surface.
- Persist groups (Room table + migration, or persisted fields on the saved-tabs entity — your call, but survive restart).
- Tab switcher: group cards with colour, collapse/expand, rename, recolour, move a tab into/out of a group, ungroup, close whole group (with confirmation).
- **Done when:** two tabs can be grouped, coloured, collapsed, renamed, ungrouped and closed together, and all of it survives a restart.

### 8. Tablet / foldable tab strip
- At `screenWidthDp >= 600` (or WindowSizeClass Medium+), replace the tab-switcher entry point with a horizontal tab strip at the top: title + favicon, close button, "+" at the end, reorder by drag.
- Phone layout must stay byte-for-byte the same.
- **Done when:** the strip appears on a 600dp+ window, rotation and process death keep the state, and phones are untouched.

### 9. Local password manager
- New Room table `credentials` (origin, username, `passwordCipher`, `iv`, createdAt) — password encrypted with an **Android Keystore AES-GCM** key. **No plaintext password at rest, ever.** Verify by dumping the DB file and grepping for the password.
- Capture: injected JS detects a form submit or a same-origin `fetch`/XHR carrying a password field → show a "Save password for example.com?" sheet. **Never auto-save.** Update the entry when the password changes.
- Settings → Autofill and passwords: list grouped by site, reveal (device credential / biometric), copy username, edit, delete, delete all. The entry must stop being a dead screen.
- Fill: on a login page, offer the saved credential (a button or an in-page suggestion), never auto-fill without a user action.
- Stretch (only if everything else is green): expose an `AutofillService` so other apps can use it. Say clearly in the PR whether you did it.
- **Done when:** saving, filling, editing, deleting all work, the DB contains no plaintext password, and no password appears in logs.

### 10. Reading list
- Menu row "Add to reading list" (separate from the existing on-demand Reading mode), Room table `reading_list` with migration.
- A Reading list screen (entry from the menu and/or Bookmarks) showing title, site, thumbnail, saved date, read/unread, remove.
- Opening an item uses the existing reader extraction so it reads offline.
- **Done when:** a page can be added, listed, opened offline in reading mode, marked read and removed, and it survives restart.

### 11. New tab page feed
- Turn the new tab page into a scrollable, sectioned feed: **Recently visited**, **Bookmarks**, **Downloads**, **Reading list**.
- Per-section on/off switches in Settings → Homepage. Keep the existing shortcuts row and incognito page exactly as they are.
- No network feed, no third-party content — everything comes from the local database.
- **Done when:** sections render with real data, the switches hide/show them, empty states look intentional, and the page stays smooth with 200+ history entries (LazyColumn, no full-list composition).

### 12. Add to Home screen (honest PWA-lite)
- Fetch the page, parse `<link rel="manifest">` (name, short_name, icons, theme_color, start_url). If a manifest exists use its icon and name; otherwise fall back to the page title + favicon.
- Create a launcher shortcut with `ShortcutManager` that opens the URL in the browser.
- Label it **"Add to Home screen"**, not "Install app" — a WebView cannot install a real PWA, and pretending otherwise is the kind of dishonesty this project does not ship.
- **Done when:** the shortcut appears with the right icon and name, opens the URL in the browser, a missing manifest is handled, and the overflow menu entry ("Install and create shortcut") does something real instead of nothing.

---

# Definition of done for each phase

Before you open the PR, verify every line:

- [ ] `./gradlew :app:assembleDebug` passes
- [ ] `./gradlew :app:lintDebug` passes with no new errors
- [ ] `./gradlew :app:testDebugUnitTest` passes (Robolectric pinned to SDK 34)
- [ ] New logic has unit tests; new UI has at least a smoke path described in the PR
- [ ] No hardcoded user-facing strings; `strings.xml` + `values-hi` + `values-mr` updated
- [ ] Every icon has `contentDescription`; touch targets ≥ 48dp
- [ ] Room migrations are real; install-over-previous-version keeps bookmarks, history and downloads
- [ ] No regression in: ad blocking, per-site allowlist, incognito isolation, bot verification (UA + cookies), downloads progress/cancel/retry, site permissions
- [ ] `docs/` updated
- [ ] PR body has the per-item table and the "honest limits" section
- [ ] CI `Quality Gate & Tests` is green **before** merging

# Final report you must produce

After both phases are merged, reply with:

1. A table: item → what shipped → files → how verified → honest limit (if any).
2. The list of anything you deliberately did not build, and why.
3. Anything you found broken in the existing code and fixed along the way.
4. Two suggested next steps (not implemented), each with a one-line reason.

Do not summarise the prompt back. Do the work.
