# Bansify Services Hub — prompt (Mail first)

Scope for this round: **Mail only**. Drive is not deployed yet and Notes is not ready, so the
code must be written so they can be added later without restructuring.

## Ready on the web side

`mail.bansify.com` already supports `?embed=1`: it hides its own header, mobile header and
sidebar, and keeps only status-bar padding. Deployed and verified (Pages, commit `141beb1`).
`drive.bansify.com` has the same code merged but is **not deployed yet** — do not add Drive to
the UI until it is.

---

# Prompt — paste into the AI

You are working on **Bansify Browser** (`https://github.com/Bansify/browser`), Kotlin +
Jetpack Compose, package `com.bansify.browser`, GPL-3.0, minSdk 24. Read `AGENTS.md` and
`docs/` first. The codebase was recently modularised: keep new files under ~500 lines and put
each concern in its own file.

Build a **chrome-less service container** so that **Bansify Mail** opens inside the browser
and feels like a native screen of the app, not a website. Structure it so Drive and Notes can
be added later by adding one enum entry.

## The web side is already done

`https://mail.bansify.com/?embed=1` hides the site's own header, mobile header and sidebar,
and keeps only `env(safe-area-inset-top)` padding. Your job is only the browser side. Do not
change the web app.

## 1. Model

In `data/BrowserModels.kt`, next to the existing `BrowserOverlay` entries:

```kotlin
enum class ServiceId(val title: String, val url: String) {
    MAIL("Mail", "https://mail.bansify.com/?embed=1")
    // DRIVE and NOTES are added when their embed mode is deployed.
}
```

Add `data class Service(val id: ServiceId) : BrowserOverlay`.

## 2. Screen — `ui/screens/ServiceScreen.kt`

- `Scaffold` with **our own top bar**: back arrow, service title, a refresh action, and an
  overflow with "Open in a tab" and "Reload". Use `BansifyTokens` colours and the same top-bar
  style as the sub-settings screens.
- Body: a single full-screen `WebView`, created with `AndroidView`, wrapped in
  `DisposableEffect` so it is destroyed when the container closes.
- **No address bar, no tab strip, ever.** That single rule is what makes it feel native.

### WebView configuration

- reuse the same settings the browser uses for tabs (JavaScript, DOM storage, no file access)
- keep the normalised user agent from `UserAgentUtils` so the site does not detect a WebView
- `setSupportMultipleWindows(true)` with an `onCreateWindow` that opens the popup in a real tab
- `CookieManager.setAcceptThirdPartyCookies(webView, true)` for this host — the session comes
  from `accounts.bansify.com` and is shared through `*.bansify.com` cookies

### Navigation rules

- `*.bansify.com` stays inside the container
- **any other host** opens in a real browser tab (`viewModel.createNewTab(url)`) and the
  container closes — never trap the user inside
- `mailto:` and `tel:` go to the system handler

### Native states — this is what sells the illusion

- **Loading**: a skeleton in our canvas colour, never a white page
- **Error**: our own card — "Can't reach Mail" with a Retry button. Never the WebView's
  `net::ERR_*` page
- **Pull to refresh**: swipe gesture, accent-coloured indicator
- Back: `WebView.canGoBack()` first, then close the container

## 3. Entry points

- **Settings → Bansify services**: the row already exists (`SettingsSubScreen.BANSIFY_SERVICES`).
  Render a single large card for Mail; leave room for two more.
- **Overflow menu**: add a "Mail" entry that opens the container.
- **Home screen**: one shortcut tile, using the same visual style as the existing tiles.

## 4. Do not

- Do not add a new dependency. No Coil, no okhttp — the last dependency added this way
  (`coil-compose`) pulled okhttp into a minified release build and stopped the app starting.
- Do not build a second auth path. The cookie session already exists.
- Do not show a URL anywhere inside the container.
- Do not touch `.github/workflows/*`.
- Do not add Drive or Notes to the UI yet; their embed mode is not deployed.

## 5. Before merging

- unit tests pass
- lint passes (it fails on missing translations — if you add strings, add them to the default
  locale first, then to `hi` and `mr`)
- **build and install a minified release APK** and confirm the app starts. A debug build
  proves nothing about R8; that is exactly how the Coil crash shipped.

## Definition of done

- Tapping Mail opens it full screen with our top bar and no address bar.
- A link inside Mail to a non-Bansify site opens a normal tab and the container closes.
- Airplane mode shows our error card with Retry, not a browser error page.
- Back returns to the browser in one press.
- Nothing else in the app changes behaviour.
