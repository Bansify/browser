# Bansify Browser — Desktop Mode Improvements (Task Prompt)

You are working on **Bansify Browser** (GitHub: `Bansify/browser`, branch `main`): an Android
browser written in Kotlin + Jetpack Compose whose only engine is Mozilla GeckoView
(`org.mozilla.geckoview:geckoview:133.0.20241121140525`, see `gradle/libs.versions.toml`).
`minSdk` 24, `targetSdk` 36.

Read `AGENTS.md` first and obey it:

- `applicationId` / `namespace` stay `com.bansify.browser`
- never edit `.github/workflows/*` without explicit permission
- never block main-frame navigation
- no telemetry, no analytics, no secrets in code

**Scope:** Desktop mode only. "Desktop mode" means the desktop/tablet layout in a wide window,
used with a mouse, trackpad or keyboard. The phone layout must stay exactly as it is today
unless a requirement says otherwise.

Likely files — verify before editing, do not assume:
`ui/components/ChromeToolbar.kt`, `ChromeToolbarGesturesAndMenus.kt`, `ChromeOverflowMenu.kt`,
`ChromeIcons.kt`, `ExpressiveComponents.kt`, `ui/BrowserApp.kt`, `ui/screens/NewTabScreen.kt`,
`ui/gecko/GeckoViewContainer.kt`, `browser/gecko/GeckoSessionRegistry.kt`,
`browser/gecko/GeckoSessionSettingsMapper.kt`, `data/BrowserModels.kt`,
`data/BrowserPreferences.kt`.

---

## R1 — Back / Reload / Forward in the address bar

Today the address bar starts with the Home icon and has no Back, Reload or Forward controls.

Required order, left to right, inside the address bar row:

`Home → Back → Reload → Forward → [address pill] → actions`

- Reload becomes **Stop** while a page is loading, and returns to Reload when loading ends.
- Back and Forward show a disabled state when history has no entry in that direction.
- Phone layout stays unchanged; this arrangement applies to desktop mode.

**Acceptance:** in a wide window all three controls are visible to the left of the pill, each
drives the live `GeckoSession`, and the row does not overflow at 600dp width.

---

## R2 — Replace the bottom-bar "+" with Extensions

The "+" (new tab) already exists in the top tab strip, so the bottom bar's "+" is a duplicate in
desktop mode.

- Remove the "+" from the bottom address bar in desktop mode only.
- Put an **Extensions** icon in that slot, opening the existing Extensions screen.
- **Active extension functions must appear inline in a row**, not hidden behind a menu: for every
  installed add-on that exposes a browser action or page action (for example uBlock Origin's power
  toggle and blocked counter), render its action inline next to the Extensions icon, with a badge
  where the extension provides one.
- Tapping an inline action must use the same path as the existing extension popup sheet
  (`ExtensionPopupSheet.kt` / `ExtensionToolbarBottomSheet.kt`); long-press or overflow opens the
  extension's own panel.

**Acceptance:** with uBlock Origin installed, its toggle and counter are reachable in one tap from
the address bar; the "+" is gone from the desktop bottom bar; no extension action is rendered twice.

---

## R3 — Address bar height and desktop-only actions

The address pill holds the main URL. The row must size itself to the pill instead of clipping it.

- Let the address bar take its height from the pill's content — do not hardcode a height that cuts
  descenders or the security chip.
- Add the desktop-relevant actions that are missing today: site information / permissions, reader
  mode, bookmark, share, and a desktop-mode toggle. Place them after the pill, most-used first, and
  collapse the remainder into the existing 3-dot menu rather than adding a second menu.
- Everything added must be driven by existing settings/state flows — no new globals.

**Acceptance:** at 600dp and at 1200dp the bar renders without clipping, and every action calls an
existing ViewModel method.

---

## R4 — Tab strip dropdown at the far right

The top tab strip must end with a dropdown, matching Chrome's tab-strip dropdown.

- It lists open tabs (title + favicon), grouped by the existing tab groups, plus the same actions
  the tab switcher offers (close, close others, pin where supported).
- Same selection, reordering and dismissal behaviour as the rest of the app. Reuse the existing tab
  state — do not build a second tab model.

**Acceptance:** with 12 tabs open the dropdown opens from the right edge, shows every tab with the
correct title, and selecting one switches to that tab without losing scroll position.

---

## R5 — Home page background must match the theme

On the desktop-mode home (new tab) page the background does not match the tab strip / outer chrome,
so it reads as a different surface.

- Derive the home background from the same theme tokens as the surrounding chrome, for every theme:
  Bansify Expressive, Chrome Classic, Firefox Aurora, Indian Tricolor, Midnight Indigo,
  Pure OLED Black, and the simple theme.
- Where a theme has a gradient or textured surface, continue it on the home page instead of using a
  flat fill — no visible seam at the boundary.
- Adjust the theme tokens themselves if that is the cleaner fix; do not hardcode colours in the
  screen.

**Acceptance:** for each theme, desktop home and tab strip side by side show no colour seam, in both
light and dark.

---

## R6 — Smooth scrolling everywhere

Scrolling is not smooth, neither in web content nor in the app's own lists.

- **Desktop mouse behaviour:** press-and-drag up/down with a mouse must scroll the page the way a
  finger drag does on a phone (click-drag panning), and the mouse wheel must scroll with smooth,
  eased motion instead of stepped jumps. This does not work anywhere in the app today.
- **Web content:** make wheel and drag scrolling smooth inside GeckoView without breaking normal
  touch scrolling on phones.
- **Native Compose surfaces** (home, settings, tab switcher, downloads, extensions lists): smooth,
  fling-enabled scrolling; no jank when a long list is scrolled fast.
- Nothing may regress for touch users.

**Acceptance:** with a mouse attached, dragging on a long article scrolls continuously; the wheel
scrolls without visible stepping; native lists fling smoothly; phone touch behaviour is unchanged.

---

## R7 — Draggable home shortcuts

Home screen shortcuts are fixed in place today.

- Long-press a shortcut and drag to reorder it, like a phone launcher: other shortcuts shift aside
  while dragging, and the new order is persisted.
- Support removing a shortcut and adding one back from the same surface.
- Persist order through the existing preferences/Room layer, not a new store.

**Acceptance:** reorder three shortcuts, kill the app, reopen — the order is kept.

---

## R8 — Other things desktop mode obviously needs

Add what a desktop-class browser genuinely requires and is missing, for example:

- keyboard shortcuts: `Ctrl+T`, `Ctrl+W`, `Ctrl+Shift+T`, `Ctrl+L`, `F5`, `Ctrl+F`
- hover states and a visible focus ring for keyboard navigation
- a right-click context menu matching the long-press menu
- layout checks at wide/resizable window sizes

Do not add features outside the app's scope, and do not change the phone layout to fit them.

---

## What to deliver

1. **A short plan first:** which file changes for which requirement, and anything you could not do
   and why.
2. The implementation, with each requirement in its own commit or clearly separated block.
3. Unit tests where logic is testable (shortcut ordering, tab-dropdown ordering, address-bar action
   list). Do not delete or weaken existing tests. Never create
   `Handler(Looper.getMainLooper())` in an object initialiser — that broke JVM tests twice already
   (commits `ee9b2ec`, `4f0c59a`). Keep pure helpers free of Android imports.
4. A manual QA checklist per requirement, including one pass on a phone to prove nothing regressed.

## Verify before saying done

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

Release output must remain two APKs: `arm64-v8a` and `armeabi-v7a`.

## If you need input, ask for

- which desktop width to target first (600dp tablet, or Chromebook/wide window)
- whether the bottom bar should stay in desktop mode at all, or everything moves to the top strip
- the theme in which the home / tab-strip mismatch is worst, with a screenshot
