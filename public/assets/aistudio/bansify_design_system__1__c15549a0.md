---
name: "Bansify Mobile Browser"
description: "A crisp, dark-first Material-inspired mobile browser design system built around Bansify Blue, tonal charcoal surfaces, and high-legibility neo-grotesque typography."
---

## Overview

Bansify is a fast, expressive, privacy-focused mobile web browser. Inspired by Material 3 Expressive, its interface pairs a crisp, airy off-white canvas (`#F7F5FA`) with deep Indigo-Violet (`#4B46C8`) primary controls, soft pastel Bento cards (periwinkle, lavender, sky, peach, mint, rose), organic scalloped icon badges, and **Space Grotesk** geometric typography.

## Colors

The palette anchors on **Indigo-Violet** (`#4B46C8`) for active toggles, section labels, and primary CTAs, paired with soft neutral pill surfaces (`#ECEAF3`) and six expressive pastel card containers (`card-blue`, `card-purple`, `card-cyan`, `card-peach`, `card-mint`, `card-rose`) with high-contrast matching foregrounds.

```yaml
colors:
  success: "#1A7F42"
  on-success: "#FFFFFF"
  card-blue: "#D3E2FC"
  on-card-blue: "#0D3D7A"
  card-purple: "#E8D5FC"
  on-card-purple: "#4B1C80"
  card-cyan: "#CDEAF4"
  on-card-cyan: "#0C5166"
  card-peach: "#F3DDC4"
  on-card-peach: "#63380A"
  card-mint: "#CDEFD8"
  on-card-mint: "#115C2D"
  card-rose: "#F6D4E3"
  on-card-rose: "#741945"
  light:
    primary: "#4B46C8"
    on-primary: "#FFFFFF"
    primary-container: "#4B46C8"
    on-primary-container: "#FFFFFF"
    secondary: "#5B5887"
    on-secondary: "#FFFFFF"
    secondary-container: "#E4E1F7"
    on-secondary-container: "#2D2A5E"
    tertiary: "#7D4E2D"
    on-tertiary: "#FFFFFF"
    tertiary-container: "#F3DDC4"
    on-tertiary-container: "#63380A"
    error: "#BA1A1A"
    on-error: "#FFFFFF"
    error-container: "#FFDAD6"
    on-error-container: "#93000A"
    background: "#F7F5FA"
    on-background: "#1C1B22"
    surface: "#F7F5FA"
    surface-dim: "#E8E5F0"
    surface-bright: "#FFFFFF"
    surface-container-lowest: "#FFFFFF"
    surface-container-low: "#F1EFF7"
    surface-container: "#ECEAF3"
    surface-container-high: "#E4E1EC"
    surface-container-highest: "#DDD9E7"
    on-surface: "#1C1B22"
    surface-variant: "#E4E1EC"
    on-surface-variant: "#53515E"
    outline: "#7A7787"
    outline-variant: "#D0CCD9"
    inverse-surface: "#312F38"
    inverse-on-surface: "#F4F1FA"
    inverse-primary: "#C2C0FF"
  dark:
    primary: "#C2C0FF"
    on-primary: "#1D1779"
    primary-container: "#4B46C8"
    on-primary-container: "#FFFFFF"
    secondary: "#C6C3F0"
    on-secondary: "#2D2A54"
    secondary-container: "#3D3A69"
    on-secondary-container: "#E4E1F7"
    tertiary: "#FFB885"
    on-tertiary: "#4E2605"
    tertiary-container: "#6A3912"
    on-tertiary-container: "#FFE1CC"
    error: "#FFB4AB"
    on-error: "#690005"
    error-container: "#93000A"
    on-error-container: "#FFDAD6"
    background: "#121118"
    on-background: "#E6E3EE"
    surface: "#121118"
    surface-dim: "#121118"
    surface-bright: "#383641"
    surface-container-lowest: "#0D0C12"
    surface-container-low: "#1B1A22"
    surface-container: "#201E28"
    surface-container-high: "#2A2833"
    surface-container-highest: "#35333E"
    on-surface: "#E6E3EE"
    surface-variant: "#464452"
    on-surface-variant: "#C7C4D3"
    outline: "#918E9E"
    outline-variant: "#464452"
    inverse-surface: "#E6E3EE"
    inverse-on-surface: "#312F38"
    inverse-primary: "#4B46C8"
```

## Typography

**Space Grotesk** delivers expressive, geometric character for screen headers, Bento card titles, and quick-toggle labels, paired with **Instrument Sans** for crisp body descriptions and **Source Code Pro** for technical identifiers.

```yaml
typography:
  display-lg:
    fontFamily: "Space Grotesk"
    fontSize: 36px
    fontWeight: 500
    lineHeight: 42px
    letterSpacing: -0.5px
  display-lg-mobile:
    fontFamily: "Space Grotesk"
    fontSize: 32px
    fontWeight: 500
    lineHeight: 38px
    letterSpacing: -0.35px
  headline-lg:
    fontFamily: "Space Grotesk"
    fontSize: 28px
    fontWeight: 500
    lineHeight: 34px
    letterSpacing: -0.25px
  headline-md:
    fontFamily: "Space Grotesk"
    fontSize: 22px
    fontWeight: 500
    lineHeight: 28px
    letterSpacing: -0.15px
  title-md:
    fontFamily: "Space Grotesk"
    fontSize: 16px
    fontWeight: 500
    lineHeight: 22px
    letterSpacing: 0px
  body-md:
    fontFamily: "Instrument Sans"
    fontSize: 14px
    fontWeight: 400
    lineHeight: 20px
    letterSpacing: 0.1px
  body-sm:
    fontFamily: "Instrument Sans"
    fontSize: 13px
    fontWeight: 400
    lineHeight: 18px
    letterSpacing: 0.1px
  label-lg:
    fontFamily: "Space Grotesk"
    fontSize: 14px
    fontWeight: 600
    lineHeight: 20px
    letterSpacing: 0.1px
  label-md:
    fontFamily: "Instrument Sans"
    fontSize: 12px
    fontWeight: 600
    lineHeight: 16px
    letterSpacing: 0.3px
  mono-sm:
    fontFamily: "Source Code Pro"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 16px
    letterSpacing: 0px
```

## Layout & Spacing

Mobile screens use a single-column fluid layout anchored at `390px` width with `16px` horizontal page margins and a `4px` base grid. Quick toggles and Bento feature cards use `12px` grid gaps (`gutter-md`), while grouped list rows use `2px` hairline gaps.

```yaml
spacing:
  gutter-2xs: 2px
  gutter-xs: 4px
  gutter-sm: 8px
  gutter-md: 12px
  gutter-lg: 16px
  gutter-xl: 24px
  section: 24px
  page-margin: 16px
```

## Elevation & Depth

Hierarchy is expressed through **Expressive Tonal Surfaces** and pastel color blocking rather than drop shadows. The base canvas sits on `surface` (`#F7F5FA`), inactive quick toggles and grouped pills sit on `surface-container` (`#ECEAF3`), active quick toggles step into vibrant `primary` (`#4B46C8`), and featured Bento cards use soft pastel tints (`card-blue`, `card-purple`, `card-cyan`, `card-peach`, `card-mint`, `card-rose`) with subtle organic corner shapes.

## Shapes

Containers use generous, pill-like Material 3 Expressive radii: `24px` (`xl`) for Bento feature cards and quick-toggle pills, `20px` (`lg`) for grouped card ends, `4px` (`sm`) for inner list row corners, and `9999px` (`full`) for search bars and action chips.

```yaml
rounded:
  sm: 4px
  DEFAULT: 16px
  md: 16px
  lg: 20px
  xl: 24px
  full: 9999px
```

## Motion & Micro-interaction

Interactions feel immediate and tactile. Row presses, icon color shifts, and toggle switches settle in `120ms`, while search filtering and modal sheets decelerate smoothly over `220ms`. Nothing loops or animates purely for decoration.

```yaml
motion:
  state-change:
    duration: 120ms
    delay: 0ms
    timingFunction: ease-out
  surface-enter:
    duration: 220ms
    delay: 0ms
    timingFunction: cubic-bezier(0.2, 0, 0, 1)
```

## Voice & Content Strategy

Copy is **concise, direct, and technical-friendly**:
- **Capitalisation:** Sentence case for all setting titles, section headers, and descriptions (e.g., "Privacy and security", "You and Bansify").
- **Subtitles:** Keep secondary descriptions to one short line showing either the current active value (`Google`, `Top`, `On`) or what the setting unlocks (`Sync your bookmarks, history, shortcuts & more`).
- **Terminology:** Always refer to the browser as **Bansify** and use consistent labels for core features.

## Components

Component implementations live as individual HTML sticker sheet files in
`components/`. Each file contains the canonical, styled HTML components with
`<!-- COMPONENT: name -->` comment markers. Read each file before use.

- **Badge** → `@components/badge.html` — `badge-numeric`, `badge-dot`
- **Button** → `@components/button.html` — `button-primary`, `button-icon`, `button-with-icon`
- **List** → `@components/list.html` — `list-single`, `list-two-line`, `list-leading-icon`, `list-trailing-action`, `list-interactive`, `list-interactive-2`
- **Searchbar** → `@components/searchbar.html` — `searchbar-standard`, `searchbar-with-suggestions`
- **Typography** → `@components/typography.html` — `typography-display`, `typography-body`, `typography-label`
