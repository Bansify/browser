# Roadmap

Ordered by what unblocks the most work. Nothing here is a promise of a date.

## Done

- Single-module Compose app with Chrome-style toolbar, omnibox, tab switcher, reading mode.
- New tab page with shortcuts, bookmarks, history, downloads, saved tabs (Room), and Discover feed.
- Settings surface covering privacy, content, appearance, extensions, and downloads.
- Bansify package id (`com.bansify.browser`) and the white-on-#0494F4 launcher icon.
- Debug builds, Release split-ABI builds, and CI checks on pull requests and `main`.
- **Phase 1 — UI Parity & Core Polish:**
  - Material You dynamic colour (`useDynamicColor`, Android 12+ wallpaper palette with brand fallback and Incognito override).
  - Externalized English-only UI strings in `res/values/strings.xml` (`localeFilters = ["en"]`).
  - Voice search microphone action icon in the toolbar and omnibox overlay.
  - Live toolbar download progress chip (`ToolbarDownloadChip`) with progress ring, percentage, and completion state.
  - On-device reading mode (`GeckoPageHelper`) with typography and background theme controls.
- **Phase 2 — Deeper Browser Parity:**
  - Full Tab Groups UI in `TabSwitcherScreen` persisted in Room (`MIGRATION_2_3`).
  - Tablet / foldable horizontal top tab strip (`TabletTabStrip` at `screenWidthDp >= 600`) with drag-to-reorder, close button, and `+` button while keeping the phone layout (`< 600dp`) unchanged.
  - Local Password Manager (`PasswordCrypto` with Android Keystore AES-GCM, `credentials` Room table, built-in `bansify-cookie-sync` capture + autofill, `SavePasswordBottomSheet`, `PasswordFillSuggestionBar`, and `KeyguardManager` reveal).
  - Offline Reading List (`reading_list` Room table, `ReadingListScreen`).
  - Sectioned New Tab Page feed (`ChromeHomeScreen`) + Discover news feed (`DiscoverFeedRepository`).
  - Web App Manifest-aware "Add to Home screen" (`WebManifestParser` + `ShortcutManagerCompat`).
- **Phase 3 & 4 — Pure Mozilla GeckoView & WebExtensions Migration:**
  - Full migration to **Mozilla GeckoView** across every tab, removing legacy platform WebView plumbing and engine-switching clutter.
  - Firefox WebExtensions from `addons.mozilla.org` and local `.xpi` import (`ExtensionManager`, `ExtensionsScreen`, `ExtensionActionController`), with a dedicated **Default Extensions** category that auto-installs and activates **uBlock Origin** from AMO on first launch without adding weight to the APK.
  - Enhanced Tracking Protection (`Strict`, `Standard`, `Off`), Total Cookie Protection (dFPI), Resist Fingerprinting (RFP), synced HTTPS-Only mode, automatic website dark theme with optional Force Dark (`dark_mode.js`), and live page zoom (`page_zoom.js`).
  - Browser profiles isolation (`BrowserProfileStore`, Room `MIGRATION_4_5` & `MIGRATION_5_6`) and live anonymous community bug/feature reports (`CommunityReportApi`).

## Next

1. **Harden live sync** — `BansifyOAuth`, `RealBansifyAccountProvider` and `sync/SyncEngine`
   already sign in against `accounts.bansify.com` and push/pull bookmarks, open tabs and
   encrypted credentials; next is token-refresh edge cases, conflict UX and settings sync
   toggles wired end to end. History is never synced (see `AGENTS.md` rule 9).
2. **Play Store & FOSS distribution** — finalize store listings (`fastlane/`, Zapstore, Obtainium).

## Later

- Per-site dark mode exemptions and custom filter subscriptions via uBlock Origin / Firefox Extensions.
- Reader-mode text-to-speech controls.
- Desktop-mode per site, remembered.
- Downloads: pause/resume, share sheet integration, storage-location choice.
- TV: extra leanback launcher & remote-shortcut polish.
- Shared Rust core (`bansify-core` via UniFFI) & future Linux/Desktop port — **on hold** until Android has strong user adoption and performance (see [`RUST_CORE_PLAN.md`](RUST_CORE_PLAN.md)).

## Not planned

- Bundled ad-blocking engine that bypasses site paywalls.
- Any feature that requires collecting browsing history on a server without explicit opt-in.
