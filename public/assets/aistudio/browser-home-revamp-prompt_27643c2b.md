# Prompt — Bansify Browser: Home page revamp, tab/bookmark flows, two-panel browser menu

Paste everything below the line into Google AI Studio / any coding agent, along with the repository
`Bansify/browser` (or the specific files listed under "Files you will touch").

---

## Role

You are a senior Android engineer working on **Bansify Browser**, a Kotlin + Jetpack Compose
browser (Material 3 Expressive). Implement the changes below exactly. Do not redesign anything that
is not listed here. Return complete file contents for every file you change.

## Repo facts (do not change)

- `minSdk = 24`, `targetSdk = 36`, `compileSdk = 36`, JDK 17, Gradle Kotlin DSL.
- Compose only, no XML layouts for these screens.
- Strings must go through `stringResource(...)`; add new strings to `app/src/main/res/values/strings.xml`.
- Settings are a data class `BrowserSettings` in `app/src/main/java/com/bansify/browser/data/BrowserModels.kt`,
  persisted through `BrowserPreferences.kt` (keys + defaults + writer). Any new setting must be added
  in all three places and must default to today's behaviour.
- Read `AGENTS.md` before writing code and follow it.

## Files you will touch

- `app/src/main/java/com/bansify/browser/ui/screens/ChromeHomeScreen.kt` — home/New Tab page, the bento grid and the feed sections
- `app/src/main/java/com/bansify/browser/ui/screens/ChromeHomeWidgets.kt`, `ChromeHomeFeedSections.kt`
- `app/src/main/java/com/bansify/browser/ui/components/ExpressiveHeadersAndSearch.kt` — the header + search bar
- `app/src/main/java/com/bansify/browser/ui/screens/SettingsGeneralSubScreens.kt`, `SettingsAppearanceSubScreens.kt` — settings rows
- `app/src/main/java/com/bansify/browser/data/BrowserModels.kt`, `BrowserPreferences.kt` — settings plumbing
- `app/src/main/java/com/bansify/browser/ui/components/ChromeOverflowMenu.kt`, `ChromeMenuPanel.kt` — browser menu
- `app/src/main/java/com/bansify/browser/ui/screens/BookmarksScreen.kt`, `BookmarksComponents.kt` — bookmark drag/drop
- `app/src/main/java/com/bansify/browser/ui/screens/TabSwitcherScreen.kt`, `TabSwitcherCards.kt`, `TabSwitcherGroupHeader.kt` — tab groups

---

# PART A — HOME PAGE

## 1. Search bar position setting (top / bottom)

Today the search bar sits at the top of the New Tab page, directly under the "Bansify Browser" title.

- Add a new setting, e.g. `searchBarPosition: SearchBarPosition = SearchBarPosition.TOP` where
  `enum class SearchBarPosition { TOP, BOTTOM }`, wired through `BrowserModels.kt`,
  `BrowserPreferences.kt` (new key + default `TOP` + writer) and exposed as a two-option control in
  **Settings → Appearance** (radio rows or a segmented control: "Top" / "Bottom").
- When set to `BOTTOM`, the search bar renders pinned at the bottom of the New Tab page — above the
  system navigation bar, inside the same padding the toolbar uses so it never collides with the tab
  bar or edge-to-edge insets. It must stay fully visible while the page scrolls (not scroll away with
  the content).
- The header title ("Bansify Browser") stays at the top in both modes; only the search field moves.
- Switching the setting must apply immediately without restarting the activity.

## 2. Remove the three cards at the top of the home page

Delete the top bento tile row(s) that show **Bookmarks**, **Reading list** and **Incognito**
(the `ExpressiveBentoQuickTile` row inside `item(key = "ntp_quick_pills_and_shortcuts")`, and the
second bento row if it is part of the same block). Remove the now-dead composables, imports and
`testTag`s for those tiles. Do not leave unused parameters in `ChromeHomeScreen(...)`.

## 3. Remove the feed sections from the home page

The home page must no longer show **Recently visited**, **Bookmarks**, **Downloads** or
**Reading list** feed sections (`feedSectionRecentlyVisited`, `feedSectionBookmarks`,
`feedSectionDownloads`, `feedSectionReadingList` and the `settings.showRecentCardsOnNtp` block).

The home page becomes, top to bottom, only:

1. the header (see item 7),
2. the search bar (top or bottom, per item 1),
3. one thin quick-action icon row (item 4),
4. one horizontally scrollable Most visited row (item 5),
5. the recently opened tabs row with previews (item 6).

Keep the `showFeed*` settings keys in the data model for compatibility, but they must no longer
affect the New Tab page. Do not delete the feed composables if they are used by other screens —
just stop calling them from home.

## 4. One thin quick-action icon row — 6 icons, no labels

Directly under the search bar, a single horizontal row of **6 icons**, evenly spaced, no text labels
underneath, no card background, no badge text.

- Icons in the same filled/expressive style the app already uses (`ChromeIcons.kt` / `Icons.Filled.*`),
  sized consistently (~24 dp icon inside a ~44–48 dp touch target).
- Order: **Bookmarks, Reading List, History, Downloads, Safe Browsing, Incognito.**
  (Confirm the final six with the product owner; keep the row data-driven — a `List<QuickAction>` —
  so the set and order can change without touching layout code.)
- Each opens its existing destination (`onOpenBookmarks`, `onOpenReadingList`, `onOpenHistory`,
  `onOpenDownloads`, safe-browsing settings, new incognito tab).
- The row must never wrap to a second line; if width is tight, shrink spacing, not icon count.

## 5. Most visited sites — exactly one row, horizontally scrollable

Below the icon row: a single row of Most visited site tiles, **horizontally scrollable**
(`LazyRow`), one row only — never two rows, never a wrapping grid.

- Circular favicon + site name under it, matching the existing shortcut tile look
  (`ShortcutBentoCard` styling) at a smaller scale.
- Keep the add/edit shortcut behaviour and `AddOrEditShortcutDialog` working, including long-press
  to edit/remove a shortcut.

## 6. Second row — recently opened tabs with previews

Below the Most visited row: a horizontally scrollable row of **recently opened tabs**, each showing
a **tab preview thumbnail** plus the tab title, reusing the existing preview composables in
`TabPreviewComponents.kt`. Tapping opens that tab; long-press offers the existing close/group actions.
If there are no recent tabs, hide the row entirely (no empty header, no placeholder).

## 7. Header icon sizing

The top header contains the **home icon, profile picture, tabs icon and the three-dot overflow
icon**. All four must be **exactly the same visual size as the settings icon** used elsewhere in the
app — same icon box, same glyph size, same optical weight, same alignment baseline. Fix any icon
that is currently larger, smaller or misaligned. The profile avatar must be scaled so its visible
circle matches the icon height rather than its own default size.

---

# PART B — BOOKMARK AND TAB-GROUP FLOWS (Chrome-like)

## 8. Drag one bookmark into another to create a folder

In the Bookmarks screen, enable Chrome-style drag and drop:

- Long-press a bookmark to pick it up; it lifts with a slight elevation/scale.
- Dragging it onto **another bookmark** creates a new folder containing both, named e.g.
  "New folder" and opened for renaming.
- Dragging it onto an **existing folder** moves it into that folder.
- Dragging onto the folder header / breadcrumb moves it up a level.
- Auto-scroll the list when the dragged item hovers near the top or bottom edge.
- Drop outside any target = cancel, nothing changes.
- Persist the result through the existing bookmark repository; folders are already modelled, so this
  is a UI + repository-move change, not a schema rewrite.

## 9. Tab groups like Chrome

- Long-press a tab card in the tab switcher and drag it **onto another tab** to create a group of the
  two; drag onto an existing group to add to it.
- Grouped tabs render in a collapsible group container with a coloured header, the group title
  (editable), a tab count and a close-group action (`TabSwitcherGroupHeader.kt` already exists —
  extend it rather than duplicating it).
- Support: rename group, change group colour, remove a tab from a group, close the whole group.
- Dragging a tab out of a group removes it from the group.
- Keep the existing single-tab behaviour when no drop target is hit.

---

# PART C — BROWSER MENU: TWO PANELS

## 10. Split the overflow menu into two swipeable panels

The overflow menu has grown too long (Mail was added; Drive, Accounts and Notes are coming).
Convert it into **two panels in a horizontally swipeable pager**, Chrome-style:

- Swipe left/right (and tap) to move between panels; vertical scroll inside each panel still works.
- **Two dots** at the bottom (or top) of the menu indicate the current panel and act as tappable
  indicators. The dot of the active panel is filled/emphasised; the other is muted.
- The menu height must follow the current panel's content, and the panel must not clip the last row.
- Keep the existing look, row spacing, dividers, icon size and typography of the current menu.

## 11. Panel 1 (default) — frequently used

Everything a user reaches for constantly: new tab, new incognito tab, bookmarks, history, downloads,
share, find in page, desktop site, refresh, settings, and the existing primary rows.

## 12. Panel 2 — "Other things"

The rest: reading list, tab groups / recently closed, translate, add to home screen, print, QR scanner,
save page, zoom, help & feedback, and the remaining secondary entries. Group them under clear
section headers so the panel reads as a list of categories, not a dump.

## 13. Add Drive, Accounts and Notes next to Mail

The Bansify service row currently offers **Mail** (`onOpenMail` in `ChromeMenuPanel.kt`). Add
**Drive**, **Accounts** and **Notes** alongside it, using the same row style, the same deep-link /
intent mechanism as Mail, and each with its own callback (`onOpenDrive`, `onOpenAccounts`,
`onOpenNotes`) wired from the caller. Add the strings and the app-not-installed fallback behaviour.

---

## Constraints and acceptance criteria

1. No regression in: incognito home page (`IncognitoCard`), search/omnibox, shortcuts, tab switcher,
   downloads, history, settings navigation.
2. `minSdk` stays 24 — any API used above 24 needs a `Build.VERSION.SDK_INT` guard.
3. No hardcoded strings, colours or dp values that already exist as theme tokens / string resources.
4. Every new setting round-trips: set it, kill the app, relaunch, the value is still applied.
5. The home page must render correctly at 320 dp width and on tablets, in light and dark theme,
   with edge-to-edge insets respected (nothing under the status bar or the gesture nav bar).
6. Add or update unit tests for the new settings plumbing and for any folder/group move logic.
7. Return: the complete contents of every changed file with its repo-relative path, a numbered
   summary of the changes grouped by the item numbers above (1–13), and a list of anything you could
   not implement from the information given — do not guess silently.
