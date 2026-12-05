# Publishing on FOSS app stores

Status of getting Bansify Browser into the free-software stores, what each one needs, and
what is still blocking us.

## Where we are

| Store | Status | Blocker |
|---|---|---|
| **Obtainium** | Works today, no submission | none |
| **IzzyOnDroid** | Metadata ready, not submitted | **LICENSE** |
| **F-Droid** | Metadata ready, not submitted | **LICENSE**, and the in-app updater |

## 1. Obtainium — nothing to do

Obtainium is not a store; it is an installer that follows a GitHub releases page. Users add
`https://github.com/Bansify/browser` and it picks up each release APK automatically.

What makes it work well, and what we already do:
- one release per version, with a stable asset name (`BansifyBrowser-v<version>-Release.apk`)
- an APK that installs over the previous one (same signing key)

No listing, no review, no account. Mention it in the README and on the website.

## 2. IzzyOnDroid — easiest real store

IzzyOnDroid republishes FOSS APKs that are built elsewhere, so our GitHub release build is
used as-is. That means **the in-app updater is fine here** — this store does not build the app.

Requirements:
- a FOSS licence in the repository — **missing today**
- the fastlane metadata we already added (`fastlane/metadata/android/en-US/`)
- an icon at `fastlane/metadata/android/en-US/images/icon.png` (512×512)
- phone screenshots at `.../images/phoneScreenshots/1.png`, `2.png`, …
- no trackers or ads in the APK (we have none)

Submission: open an issue at `https://gitlab.com/IzzyOnDroid/repo/-/issues` with the request
template, linking `https://github.com/Bansify/browser`. The metadata in this repository is
picked up from the release tag.

## 3. F-Droid — the big one, and the strict one

F-Droid **builds from source** and then signs the APK itself. Two consequences:

1. **The licence is mandatory.** F-Droid only lists software that grants the four freedoms.
   Without a `LICENSE` file the request is closed without review.
2. **The in-app updater has to go.** F-Droid's inclusion policy does not allow an app to
   update itself; updating is the client's job. Our `UpdateChecker` / `UpdateInstaller`
   download and install a new APK, which fails this rule.

### The clean way to satisfy rule 2

Add a `foss` product flavour where the update check only **opens the release page** in a
browser instead of downloading an APK:

```kotlin
productFlavors {
    create("standard") { /* current behaviour: download + install */ }
    create("foss") { dimension = "store"; buildConfigField("boolean", "SELF_UPDATE", "false") }
}
```

`UpdateSection` reads `BuildConfig.SELF_UPDATE`: when false the button opens
`https://github.com/Bansify/browser/releases/latest` and the "auto update" switch is hidden.
F-Droid builds the `foss` flavour; GitHub and Play keep the current behaviour.

This was previously cancelled as a flavour split. It comes back only if F-Droid is wanted,
because it is the single change that policy actually requires.

### Submission

Open an RFP (Request For Packaging) at `https://gitlab.com/fdroid/rfp/-/issues` with the
repository URL, or send a merge request to `fdroid/fdroiddata` with a build recipe.

## Checklist before either submission

- [ ] **LICENSE file** — the one hard blocker for both stores
- [ ] `fastlane/metadata/android/en-US/images/icon.png` (512×512)
- [ ] `fastlane/metadata/android/en-US/images/phoneScreenshots/*.png`
- [ ] `README.md` section: what it is, how to install, Obtainium link
- [ ] `foss` flavour with the updater reduced to a link (F-Droid only)

## What we deliberately do not claim

The app blocks ads and trackers from a host list. It is not a network-level blocker, and the
store listing must not say it is.
