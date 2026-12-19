# Bansify Browser — GeckoView engine upgrade (133 → latest stable)

## Goal

Move the engine from a **November 2024 build** to the **current stable** GeckoView, on `main`, ship
it as a **pre-release first**, test it properly, then publish it as a stable release.

| | Current | Target |
|---|---|---|
| Version | `133.0.20241121140525` | `162.0.20261214154921` (latest stable at the time of writing — re-check before starting) |
| Build date | 21 Nov 2024 | 15 Dec 2026 |
| Gap | — | 29 major versions, ~2 years of security fixes |

Mozilla ships a new GeckoView major every 4 weeks on Firefox's release calendar, and the maven repo
is updated accordingly. The maven group is `org.mozilla.geckoview`, repository
`https://maven.mozilla.org/maven2/`.

**Why this matters more than any feature:** every GeckoView release carries the security fixes
published in Mozilla's advisories. A two-year-old engine has two years of known CVEs, and no amount
of UI polish compensates for that.

## Ground rules

- Obey `AGENTS.md`: `applicationId`/`namespace` stay `com.bansify.browser`; never edit
  `.github/workflows/*` without explicit permission; worker code deploys only through GitHub;
  history is never synced; no secrets in code.
- Work on `main`. No long-lived branch — but keep the commits small and reversible.
- **Do not publish a stable release** until the pre-release has been installed and tested on a real
  device by a human.
- Release output must stay two APKs: `arm64-v8a` and `armeabi-v7a`.

## Step 1 — Pin the target and read the AAR before touching code

1. Check the maven repo for the newest stable `geckoview` version and its date. Do not guess.
2. Confirm the matching **per-ABI artifacts** exist for the same version:
   `geckoview-arm64-v8a` and `geckoview-armeabi-v7a`. Both are published today; verify for the exact
   version you pick. If the v7a artifact is missing for that version, stop and report it — the 32-bit
   APK cannot be built without it.
3. **Check the AAR's `minSdkVersion`** (unzip the AAR and read its `AndroidManifest.xml`). Mozilla
   documents Android 8.0 / API 26 as the requirement for current GeckoView. The project currently
   declares `minSdk = 24`.
   - If the new AAR requires 26, this is a **product decision**, not a code fix: raising it drops
     Android 7 users. Measure first — state how many current users that affects before changing it.
   - If it still accepts 24, keep 24 and say so explicitly in the report.
4. Consider switching from the fat `geckoview` AAR to the **per-ABI artifacts** in the same change:
   it reduces AAR size and build time, and makes an accidental extra ABI impossible. If you do this,
   explain the Gradle setup in the plan.

## Step 2 — Bump and compile

Change only `gradle/libs.versions.toml`, then build and collect the full error list before editing
any Kotlin. Report the error count first, then fix.

This repo touches GeckoView in **23 Kotlin files**. The API surface in use — verify each of these
still exists with the same shape in the new version:

| API | Where it matters |
|---|---|
| `GeckoRuntime`, `GeckoRuntimeSettings.Builder` | `GeckoRuntimeProvider.kt` — flags in use: `aboutConfigEnabled`, `consoleOutput`, `extensionsWebAPIEnabled`, `extensionsProcessEnabled`, `javaScriptEnabled`, `webFontsEnabled`, `automaticFontSizeAdjustment`, `fontSizeFactor`, `forceUserScalableEnabled`, `allowInsecureConnections`, `preferredColorScheme` |
| `GeckoSession`, `GeckoSessionSettings`, `PanZoomController` | session registry, view containers, zoom |
| `ContentBlocking` (`AntiTracking.STRICT/STP/DEFAULT`, `CookieBehavior.*`, `SafeBrowsing`) | `GeckoSessionSettingsMapper.kt` — the ETP and cookie policy that the login fixes depend on |
| `GeckoSession.PromptDelegate` (+ `FilePrompt`) | `GeckoPromptBridge.kt`, `GeckoPromptDialogHost.kt` — file uploads |
| `WebExtension`, `WebExtensionController` | `ExtensionManager.kt`, `ExtensionActionController.kt` — uBlock Origin and the extension panel |
| `WebNotification`, `WebNotificationDelegate` | the notifications feature |
| `StorageController.clearData` | `ExitDataCleaner.kt`, clear-on-exit |
| `GeckoSession.saveAsPdf`, `GeckoSession.Loader` | PDF save, session restore |
| `MediaSession`, `GeckoResult`, `WebResponse`, `WebRequestError`, `AllowOrDeny` | media, downloads, error pages |

Also re-check:

- `app/proguard-rules.pro` — GeckoView keep rules are version-sensitive; missing rules show up only
  in release builds. Test an **R8 release** build, not just debug.
- `buildEngineDomBridgeJs()` in `GeckoEngineController.kt` — the `navigator` overrides
  (`buildID`, `oscpu`, `globalPrivacyControl`) may interact differently with a newer engine.
- The `about:gecko` diagnostics page — it prints engine version and settings; it is your fastest
  sanity check after the bump.

## Step 3 — Behaviour regression list (test all of these)

Compiling is not done. These are the flows this app has already fixed or customised on top of the
engine, and each one can silently change:

1. **Login / SSO** — Google, GitHub, Microsoft. Cookie behaviour constants may shift between
   versions; the whole "Cookies are disabled" class of bug lives here.
2. **ETP + Total Cookie Protection** — Standard and Strict levels, per-site bypass.
3. **Images on sites** (the open issue) — third-party images, CDN-hosted images.
4. **File uploads** — camera, gallery, files, multi-select, and that the picked file actually reaches
   the page.
5. **Extensions** — uBlock Origin install from AMO, its panel and dashboard, `.xpi` import, the
   inline extension actions, incognito access toggle.
6. **Downloads** — start, progress, cancel, open, share; background download service.
7. **Media** — video playback, PiP, background audio via the foreground service.
8. **Notifications** — Web Notifications permission and delivery.
9. **Clear data on exit** — all four categories, all three exit paths.
10. **Session restore** — kill the app, reopen, tabs come back with state.
11. **PDF** — open a PDF, save as PDF.
12. **TV mode** — D-Pad and virtual cursor.
13. **Dark mode** — engine pages and extension pages follow the theme.
14. **Sync** — bookmarks and passwords push/pull against the worker (the D1 rows must appear).
15. **APK size** — record the new size for both ABIs and compare with the current 79.0 MB / 76.1 MB.

## Step 4 — Ship it as a pre-release

1. Push to `main`. The push build creates a pre-release automatically.
2. Keep it as a **pre-release** (`prerelease: true`) — do not mark it stable yet.
3. Install that exact pre-release APK on a real device and walk the Step 3 list. Also install on a
   32-bit device or emulator if possible, since the v7a artifact is a separate download.
4. Only after that passes, publish it as a stable release with the usual note format: what changed,
   download table for both ABIs, update channel section, upgrade note. Mention the engine version
   bump in the first line — users deserve to know the engine moved two years forward.
5. Delete any leftover pre-releases afterwards so the releases page stays clean.

## Step 5 — Make this a habit

After the upgrade lands, add a short section to `docs/` (or the release checklist) describing the
**monthly engine bump**: check maven, bump the version, run tests, ship a pre-release, test, release.
A browser that updates its engine once every two years is a security liability no matter how good the
features are.

## Rollback plan

- Keep the version bump in its own commit. If the pre-release shows regressions you cannot fix
  quickly, revert that single commit, rebuild, and publish the previous engine as a patch release.
- Do not mix the engine bump with feature work in the same commit — that makes rollback impossible.

## Verify before declaring done

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease        # proves the R8/proguard path too
```

Then confirm:

- both APKs exist and are signed;
- the `about:gecko` page reports the new engine version;
- Step 3's list has been walked and its results written into the release note;
- no leftover pre-releases remain on the releases page.

## Report back with

1. The exact version you pinned, its date, and whether the per-ABI artifacts existed.
2. The AAR's `minSdkVersion` and the decision taken about `minSdk = 24`.
3. The compile-error count before and after the fixes, and which APIs broke.
4. APK sizes for both ABIs before and after.
5. The Step 3 checklist with pass/fail per item, and anything you could not test and why.
