<p align="center">
  <img src="docs/assets/hero.png" alt="Bansify Browser" width="100%">
</p>

<p align="center">
  <b>A privacy-first Android browser with ad blocking, real tab previews and encrypted sync.</b><br>
  No trackers. No analytics. No account needed to browse.
</p>

<p align="center">
  <img alt="License" src="https://img.shields.io/badge/license-GPL--3.0-4B46C8">
  <img alt="Platform" src="https://img.shields.io/badge/platform-Android%2024%2B-3DDC84">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.4-7F52FF">
  <img alt="Compose" src="https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4">
  <img alt="Release" src="https://img.shields.io/github/v/release/Bansify/browser?color=4B46C8">
</p>

<h3 align="center">Download for Android</h3>

<p align="center">
  <a href="https://github.com/Bansify/browser/releases/latest">
    <img src="https://img.shields.io/badge/GitHub-Download-1F2226?style=for-the-badge&logo=github&logoColor=white" height="42">
  </a>
  <a href="https://apps.obtainium.imranr.dev/redirect?r=https://github.com/Bansify/browser">
    <img src="https://img.shields.io/badge/Obtainium-Add%20app-4B46C8?style=for-the-badge&logo=android&logoColor=white" height="42">
  </a>
  <a href="https://browser.bansify.com">
    <img src="https://img.shields.io/badge/Website-browser.bansify.com-0C5166?style=for-the-badge&logo=googlechrome&logoColor=white" height="42">
  </a>
</p>

<p align="center">
  <a href="https://rookieenough.github.io/Orion-Data/app/?id=com.bansify.browser">
    <img src="https://raw.githubusercontent.com/RookieEnough/Orion-Store/main/assets/orion-badge.png" alt="Get it on Orion Store" height="42">
  </a>
</p>

<p align="center">
  <sub>IzzyOnDroid and Zapstore listings are being prepared. Every source ships the same
  signing key, so switching between them never needs an uninstall.</sub>
</p>

## About

Bansify Browser is a Kotlin and Jetpack Compose browser for Android phones, tablets and TVs.
It blocks ads and trackers from a host list, keeps a real preview of every open tab, and syncs
bookmarks, open tabs and encrypted passwords through a Bansify account — while never syncing
browsing history.

## Features

- **Chrome-style UI** — toolbar with omnibox, page actions and overflow menu; the address
  bar can sit at the top or the bottom.
- **Tabs** — tab switcher with tab groups of one, incognito tabs, recent tabs, saved tabs.
- **New tab page** — shortcuts, most-visited tiles and a search box.
- **Reading mode** — strips a page down to readable text.
- **Bookmarks, history, downloads** — stored locally in Room, searchable and deletable.
- **Privacy controls** — incognito, safe browsing level, HTTPS-first, Do Not Track,
  third-party cookie policy, JavaScript and pop-up switches, "delete browsing data".
- **Bansify account** — real OAuth 2.0 + PKCE sign-in against `accounts.bansify.com`;
  sync preferences for bookmarks, open tabs and encrypted credentials (history never
  syncs, see [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md#accounts)).
- **Material 3 Expressive** components with a Chrome-like colour system.

## Install

| Source | How |
|---|---|
| GitHub releases | download `BansifyBrowser-<version>-Release.apk` from [Releases](https://github.com/Bansify/browser/releases) |
| Obtainium | [add this app](https://apps.obtainium.imranr.dev/redirect?r=https://github.com/Bansify/browser) — updates itself from the release feed |
| Zapstore | listed as `Bansify Browser` (dev-signed, same key as the GitHub APK) |
| JioStore | search "Bansify Browser" |

Every source above ships the **same signing key**, so updates work whichever one you start
with. An F-Droid build would be signed by F-Droid instead, which is why it is not listed yet.

## Quick start

```bash
git clone https://github.com/Bansify/browser.git
cd browser
./gradlew :app:assembleDebug          # debug APK in app/build/outputs/apk/debug/
./gradlew :app:installDebug           # install on a connected device/emulator
```

Requirements: JDK 17+ (CI uses 21), Android SDK with platform 36, and the committed Gradle
wrapper (9.3.1). No keystore is needed for debug builds.

Full instructions: [docs/BUILD.md](docs/BUILD.md).

## Project structure

```text
app/src/main/java/com/bansify/browser/
├── MainActivity.kt              # single activity, edge-to-edge, handles VIEW intents
├── browser/                     # WebViewPool (tabs), UrlUtils
├── data/                        # Room (bookmarks/history/downloads/shortcuts/saved tabs),
│                                # DataStore settings, repository, account state
├── ui/                          # BrowserApp, components (toolbar, omnibox, menus),
│                                # screens (new tab, history, bookmarks, settings, …), theme
└── viewmodel/                   # BrowserViewModel: tabs, navigation, settings, history
```

## Documentation

| Document | What is inside |
|---|---|
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | Layers, data flow, Room schema, tab/WebView model |
| [docs/BUILD.md](docs/BUILD.md) | Prerequisites, build commands, variants, troubleshooting |
| [docs/RELEASING.md](docs/RELEASING.md) | Versioning, signing secrets, store checklist |
| [docs/BRANDING.md](docs/BRANDING.md) | Colour tokens, launcher icon, typography |
| [docs/CODE_STYLE.md](docs/CODE_STYLE.md) | Kotlin/Compose conventions for this repo |
| [docs/TESTING.md](docs/TESTING.md) | Test layers and the manual QA checklist |
| [docs/ROADMAP.md](docs/ROADMAP.md) | What is done, next and later |
| [docs/TROUBLESHOOTING.md](docs/TROUBLESHOOTING.md) | Common build and runtime problems |
| [docs/FAQ.md](docs/FAQ.md) | Product and contributor questions |
| [CHANGELOG.md](CHANGELOG.md) | Release history |
| [CONTRIBUTING.md](CONTRIBUTING.md) | How to propose and land a change |
| [SECURITY.md](SECURITY.md) | How to report a vulnerability |

## Status

The app compiles and produces a debug APK on every pull request. The signed release
pipeline and the store listing are not wired yet — see [docs/RELEASING.md](docs/RELEASING.md).

## License

Bansify Browser is free software under the **GNU General Public License, version 3**
(`GPL-3.0-only`). See [LICENSE](LICENSE) for the full text.

What that means in practice:

- you may use, study, modify and redistribute this code
- if you distribute a modified version, it must stay under the GPL and you must make the
  source available
- **no closed or paid fork is permitted** — a distributed fork must ship its source too

### Trademark

The **Bansify** name, the Bansify Browser logo and the app icon are **not** covered by the
GPL and remain the property of the owner. A fork may exist under the GPL, but it must use a
different name and a different icon. Do not publish a derivative under the Bansify name.
