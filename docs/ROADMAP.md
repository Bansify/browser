# Roadmap

Ordered by what unblocks the most work. Nothing here is a promise of a date.

## Done

- Single-module Compose app with Chrome-style toolbar, omnibox, tab switcher, reading mode.
- New tab page with shortcuts, bookmarks, history, downloads, saved tabs (Room).
- Settings surface covering privacy, content, appearance and downloads.
- Bansify package id (`com.bansify.browser`) and the white-on-#0494F4 launcher icon.
- Debug builds and CI on every pull request.
- **Phase 1 — Chrome UI Parity & Core Polish:**
  - Material You dynamic colour (`useDynamicColor`, Android 12+ wallpaper palette with brand fallback and Incognito override).
  - Full UI string externalisation in `res/values/strings.xml` with complete Hindi (`values-hi`) and Marathi (`values-mr`) translations.
  - Always-available voice search microphone and QR scanner action icons in the toolbar and omnibox overlay.
  - CameraX + ML Kit barcode/QR scanner bottom sheet (`QrScannerBottomSheet`) accessible from the omnibox and overflow menu.
  - Live toolbar download progress chip (`ToolbarDownloadChip`) with progress ring, percentage, and 3-second "Saved" completion state.
  - Real on-device web page translation (`PageTranslator`) using ML Kit language identification and translation with DOM text-node replacement and byte-for-byte "Show original" restoration.
- **Phase 2 — Deeper Chrome Parity:**
  - Full Tab Groups UI in `TabSwitcherScreen` (group cards with colour swatches, collapse/expand, rename, recolour, move tab into/out of group, ungroup all, close whole group with confirmation) persisted in Room (`MIGRATION_2_3`).
  - Tablet / foldable horizontal top tab strip (`TabletTabStrip` at `screenWidthDp >= 600`) with drag-to-reorder, close button, and `+` button while keeping the phone layout (`< 600dp`) unchanged.
  - Local Password Manager (`PasswordCrypto` with Android Keystore AES-GCM, `credentials` Room table, JS form/fetch/XHR capture with user-confirmed `SavePasswordBottomSheet`, user-tappable `PasswordFillSuggestionBar`, and Settings → Autofill and passwords management screen with `KeyguardManager` device-credential reveal).
  - Offline Reading List (`reading_list` Room table, "Add to reading list" menu action, `ReadingListScreen` with offline extracted article text, thumbnail, read/unread filters, and entry from menu, bookmarks, and new tab feed).
  - Sectioned `LazyColumn` New Tab Page feed (`ChromeHomeScreen`) with Recently visited, Bookmarks, Downloads, and Reading list sections plus per-section switches in Settings → Homepage.
  - Web App Manifest-aware "Add to Home screen" (`WebManifestParser` + `ShortcutManagerCompat` + `AddToHomeScreenDialog`).

## Next

1. **Signed release pipeline** — set the four signing secrets, tag a build, publish the APK
   and AAB from `release.yml`.
2. **Harden live sync** — `BansifyOAuth`, `RealBansifyAccountProvider` and `sync/SyncEngine`
   already sign in against `accounts.bansify.com` and push/pull bookmarks, open tabs and
   encrypted credentials; next is token-refresh edge cases, conflict UX and settings sync
   toggles wired end to end. History is never synced (see AGENTS.md rule 9).

## Later

- User-editable ad-block filter list (host-list blocking already ships via `AdBlocker`).
- Reader-mode typography controls and text-to-speech.
- Desktop-mode per site, remembered.
- Downloads: pause/resume, share sheet integration, storage-location choice.
- TV: focus ring polish, remote shortcuts, leanback launcher entry.

## Not planned

- Bundled ad-blocking engine that bypasses site paywalls.
- Any feature that requires collecting browsing history on a server without explicit opt-in.
