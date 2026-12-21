# Accessibility

Bansify Browser should work for people who use a screen reader, a keyboard, a TV remote, or a larger
font — not as an afterthought, but because a browser that only works for one kind of user is a broken
browser.

This document states what works today, what does not, how we test, and what we expect from
contributors.

## Our target

- **WCAG 2.2 Level AA** for the app's own interface, where it applies to a native Android app.
- **Android accessibility guidance** for touch targets, labels, focus order and text scaling.
- **Android TV / D-Pad guidance** for remote-only navigation, because the browser ships on TV.

Content rendered by the GeckoView engine is the web platform's responsibility; our job is to expose
it correctly to Android's accessibility tree and not to break it.

## What works today

| Area | Status |
|---|---|
| **TalkBack labels** | 472 `contentDescription` usages across the Compose UI — buttons, icons, toolbars and cards are labelled |
| **TV navigation** | Full D-Pad spatial navigation plus the virtual pointer cursor, with adjustable speed, size and acceleration |
| **Keyboard navigation** | Desktop mode supports `Ctrl+T`, `Ctrl+W`, `Ctrl+Shift+T`, `Ctrl+L`, `F5`, `Ctrl+F` and a right-click context menu |
| **Text scaling** | Text follows the system font scale; the app also has its own text zoom and a font style picker |
| **Zoom** | Per-site zoom, plus a forced user-scalable option for pages that block pinch-zoom |
| **Themes** | Multiple themes including a pure OLED black, so contrast can be chosen per preference |
| **Focus handling** | Web input focus, dialog dismissal and overlay focus release were fixed explicitly; alerts return focus to the page |
| **Notifications** | Web notifications respect the system's notification settings and can be turned off per site |

## Known gaps

We would rather list these than pretend they do not exist:

1. **No formal audit yet.** There has been no third-party accessibility review, and no published
   VPAT/ACR. Anything claimed above is based on implementation, not certification.
2. **Live regions are thin.** Only a handful of `semantics { liveRegion }` annotations exist, so
   state changes (sync finished, download complete, tracker count updated) are not always announced.
3. **Screen-reader testing on web content is limited.** TalkBack reading of Gecko-rendered pages has
   not been systematically tested across layouts.
4. **No reduced-motion setting.** Animations follow the system setting where Compose does it
   automatically, but there is no in-app switch and no audit of custom animations.
5. **Contrast is not verified per theme.** Each theme should be checked for 4.5:1 body text contrast;
   that check is not automated yet.
6. **Switch Access and Voice Access** have not been tested.
7. **Custom-drawn UI** (the expressive cards, scallop headers, petal shapes) relies on drawn Canvas
   elements; their semantics are declared manually and need a pass to confirm nothing is silent.

## How we test

Before any release that touches UI, run this checklist on a real device:

1. **TalkBack on** — walk the main flows: new tab, address bar, tab switcher, settings, downloads,
   password manager, extensions. Every control must be reachable and announced with a useful label.
2. **Font size 200%** — no clipped text, no overlapping controls, no truncated buttons.
3. **Display size large** — the same, at the largest setting.
4. **Keyboard only** — desktop mode: reach every control with Tab, activate with Enter/Space, and
   confirm the focus ring is always visible.
5. **TV remote only** — D-Pad through the whole app without the virtual cursor, then again with it.
6. **Contrast spot check** — body text and icon buttons in each theme, in light and dark.
7. **Reduced motion** — turn on the system setting and confirm nothing becomes unusable.

A release is blocked if a control is unreachable, unlabelled, or unreadable at 200% text size.

## Reporting an accessibility issue

Open an issue with the **Bug report** form and add these details in the description:

- what you were trying to do, and which screen;
- the assistive technology you use (TalkBack, Switch Access, keyboard, TV remote) and its version;
- the Android version and device;
- whether it is a blocker (you cannot complete the task) or an annoyance.

Label it `accessibility`. Blockers are triaged first.

## What we expect from contributors

- Every interactive element gets a meaningful label — the action, not the icon name
  ("Reload page", not "refresh icon").
- Touch targets are at least **48dp × 48dp**, even when the icon is smaller.
- Never convey meaning by colour alone; pair it with text or an icon shape.
- Body text meets **4.5:1** contrast, large text **3:1**.
- Custom-drawn components declare `contentDescription` or `semantics`, and decorative shapes are
  marked `invisibleToUser`.
- State changes that matter to the user (saved, synced, failed, blocked) get a `liveRegion`.
- Keyboard and D-Pad focus order follows the visual order, and focus is never trapped.
- If you add an animation, respect the system's reduced-motion setting.

## Roadmap

1. Add live-region announcements for sync, download and blocking events.
2. Automated contrast check per theme in CI.
3. An in-app reduced-motion toggle.
4. A Switch Access and Voice Access pass.
5. Publish a short accessibility statement in the app (Settings → About) once items 1–4 are done.
6. Commission an external audit before claiming any conformance level publicly.

_Last updated: 21 December 2026._
