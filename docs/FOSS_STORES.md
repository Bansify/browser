# Publishing on FOSS app stores

F-Droid is deliberately out of scope for now. These three are the targets.

| Store | Who signs | Submission | Status |
|---|---|---|---|
| **Obtainium** | us | none | works today |
| **Zapstore** | us | `zapstore.yaml` + one claim | manifest committed |
| **IzzyOnDroid** | us | Codeberg issue | metadata committed (notes below on GeckoView APK size) |

All three ship the **same signing key** as our GitHub release APK, so a user can move between
them without uninstalling. That is the whole reason F-Droid is deferred: it signs with its own
key, which would make a second, incompatible install.

---

## 1. Obtainium — nothing to submit

Obtainium is an installer, not a store. It watches a release page.

The link users need:

```
https://apps.obtainium.imranr.dev/redirect?r=https://github.com/Bansify/browser
```

It is already in the README. Nothing else to do — every release we publish is picked up
automatically.

---

## 2. Zapstore — manifest is committed, one claim needed

`zapstore.yaml` is in the repository root. It points at our GitHub releases and pulls name,
summary and description from the fastlane folder.

**What is already done:** the manifest, the 512×512 icon at
`fastlane/metadata/android/en-US/images/icon.png`, the GPL-3.0 licence.

**What only the owner can do — the claim.** Zapstore needs proof that the app's signing
certificate belongs to the publisher's Nostr key. That is signed with the release keystore,
so it must be done once, by hand, on a machine that has the keystore:

```
zsp            # the wizard, no arguments
```

The wizard asks three things: where the APK comes from (answer: the GitHub repository), the
keystore (once, to sign the claim), and how new releases arrive (choose: let the catalogue
publish from the public release source). It writes/refreshes `zapstore.yaml` — keep the
committed copy, it is already correct.

The claim lasts about two years. `zsp publish` never reads the keystore.

**Requirements the catalogue relay checks on every release:**
- an `arm64-v8a` APK (our `BansifyBrowser-v*-arm64-v8a-Release.apk` per-ABI build qualifies)
- a `versionCode` higher than the last published one
- the APK asset name matching `.*Release\.apk$` — that is what `match` in the manifest does

**Never paste the keystore, its password or the alias into a chat, an issue or a commit.**

---

## 3. IzzyOnDroid — metadata ready, issue not filed

IzzyOnDroid republishes developer-signed APKs and scans them before listing. Our release APK
is used as-is, so the in-app updater must be disabled (`-PselfUpdateEnabled=false`) for store builds.

**Done:** `fastlane/metadata/android/en-US/` (title, short description, full description,
icon), GPL-3.0 licence, no trackers or ad libraries in the APK.

**Still needed from the owner:** the request itself, because it needs a Codeberg account.

Open an issue here: **`https://codeberg.org/IzzyOnDroid/repodata/issues`**

The tracker moved from GitLab to Codeberg; the old GitLab project is archived and answers 404.
Pick the **"App Inclusion Request"** template — requests filed without it are closed.

Use this text:

```
App name: Bansify Browser
Package: com.bansify.browser
Repository: https://github.com/Bansify/browser
Releases: https://github.com/Bansify/browser/releases
Licence: GPL-3.0-only
APK pattern: BansifyBrowser-*-arm64-v8a-Release.apk
Metadata: fastlane/metadata/android/en-US/ in the repository
Anti-features: none known — no ads, no trackers, no analytics
```

Known constraints we meet and monitor:

- **APK size vs 30 MB soft limit.** Because the app embeds **Mozilla GeckoView** (`libxul.so` +
  `omni.ja`) directly with `useLegacyPackaging = true`, even a split `arm64-v8a` APK is larger
  than a minimal platform-view app (well under CI's 110 MB per-ABI budget, though above 30 MB
  unless IzzyOnDroid grants a browser-engine exception).
- **Metadata must include** short description, full description, icon and screenshots — all
  present.
- **No self-updater.** Our app can download and install its own updates when built with default flags,
  which IzzyOnDroid's criteria disallow. Pass `-PselfUpdateEnabled=false` (`BuildConfig.SELF_UPDATE_ENABLED = false`)
  when building for stores that prohibit self-updaters: the updater card switches to an
  **"Open release page"** link instead of downloading and installing APKs in-app.
- **Dependencies metadata block.** `dependenciesInfo { includeInApk = false }` is configured in
  `app/build.gradle.kts` so Google's encrypted dependency block is omitted from the APK.

---

## 4. Accrescent — wait

Security-focused, developer-signed, keys pinned on first install. Developer sign-up is not
open at the moment, so there is nothing to submit yet. Worth revisiting.

---

## Checklist

- [x] GPL-3.0 `LICENSE`
- [x] fastlane metadata + 512×512 icon
- [x] `zapstore.yaml`
- [x] Obtainium link in the README
- [ ] Phone screenshots for the listings (need a device run)
- [ ] Zapstore claim (`zsp` wizard, once, with the keystore)
- [ ] IzzyOnDroid issue

## What we do not claim

Tracking protection combines **Mozilla GeckoView Enhanced Tracking Protection** (`Standard` /
`Strict`) and **Total Cookie Protection (dFPI)**. For full ad and cosmetic filtering, Bansify
Browser features a **Default Extensions** category that automatically downloads and enables signed
**uBlock Origin** (`uBlock0@raymondhill.net`) from Mozilla Add-ons on first launch without bundling
binary `.xpi` assets inside the APK.
