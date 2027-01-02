# Releasing Bansify Browser

The CI/CD pipeline under `.github/workflows/` is split into focused workflows with strict path filters so `web/` and `server/` changes never trigger Android Gradle builds:

1. **`quality.yml` (Android Quality Gate — PRs & Pushes)**
   - Triggered on `pull_request` and `push` to `main`/`master` **only** when Android files (`app/**`, Gradle configs, or `quality.yml`) change, plus `workflow_dispatch`.
   - Cancels superseded runs on the same branch (`concurrency`).
   - Runs:
     - **`rules`**: Fast `AGENTS.md` grep gate (fixed identity `com.bansify.browser`, no destructive Room migrations, no tracked keystores, main-frame ETP rule in `GeckoEngineController.kt`, no history in sync).
     - **`test`**: JVM unit & Robolectric tests (`./gradlew :app:testDebugUnitTest`).
     - **`build`**: Compiles Debug & Per-ABI Release APKs (R8 + APK size budget gate) on PRs without uploading release assets.
     - **`lint`**: Parallel Android Lint job (`./gradlew :app:lintDebug --no-daemon --no-configuration-cache`).

2. **`build_apk.yml` (Push Release Pre-Releases — Android Pushes & Manual Dispatch)**
   - Triggered automatically on pushes to `main`/`master` **only** when Android runtime/build files (`app/src/main/**`, `app/build.gradle.kts`, `app/proguard-rules.pro`, Gradle files, or `build_apk.yml`) change, and via `workflow_dispatch`.
   - Runs the `AGENTS.md` safety gate, then builds and signs per-ABI GeckoView **Release APKs** (`arm64-v8a`, `armeabi-v7a`).
   - Publishes **4 assets** (2 signed `BansifyBrowser-v{version}-{ABI}-Release.apk` + 2 matching `.apk.sha256` checksums required by `UpdateInstaller.kt`) as a **GitHub Pre-release (`prerelease: true`)**.
   - Automatically extracts release notes from **`CHANGELOG.md`** via `scripts/extract_release_notes.py` (exact version heading if present, otherwise **`## [Unreleased]`** with a pre-release version banner, followed by GitHub's auto-generated commit/compare link) so every pre-release and the in-app **Updates & Alerts** catalog (`ChangelogCatalogFormatter`) automatically stay in sync with `CHANGELOG.md`.
   - Because it is a pre-release, end users' in-app `UpdateChecker`, `browser.bansify.com`, Obtainium, and Zapstore are **not** spammed on every commit.
   - **1-Click Promotion to Stable:** If a pre-release tests cleanly, open it on GitHub → **Edit** → uncheck **Set as a pre-release** → check **Set as the latest release** → **Update release**. No rebuild is required because the APKs are already R8-minified and signed with the production release keystore.

3. **`release.yml` (Manual Stable Release — `workflow_dispatch` Only)**
   - Triggered manually from **Actions → Publish Release (Manual Dispatch) → Run workflow** when you want a custom version tag/notes directly.
   - Inputs:
     - `version_name`: e.g. `v1.0.221` (or `1.0.221`)
     - `version_code`: e.g. `221`
     - `notes`: Markdown release notes for the GitHub Release body (optional; if blank, `scripts/extract_release_notes.py` automatically pulls the matching version heading or `## [Unreleased]` from `CHANGELOG.md`)
   - Runs the `AGENTS.md` gate and `./gradlew :app:testDebugUnitTest`, creates and pushes git tag `v{version_name}`, extracts release notes via `scripts/extract_release_notes.py`, and publishes the **4 signed Release APK + `.apk.sha256` assets** (`arm64-v8a` and `armeabi-v7a`) as a stable GitHub Release (`prerelease: false`).

4. **`build_playstore_aab.yml` (Manual Play Store Bundle — `workflow_dispatch` Only)**
   - Triggered manually when preparing a Google Play upload.
   - Inputs (all optional):
     - `version_name` & `version_code`: pass the matching release version/code (must be higher than previous Play uploads; blank uses automatic `100 + run_number` / `1.0.<code>`).
   - Strictly enforces `-PselfUpdateEnabled=false` (no toggle to enable self-updater).
   - Builds, signs, verifies signatures, and asserts manifest stripping (`REQUEST_INSTALL_PACKAGES`, `moe.shizuku.privileged.api`, `rikka.shizuku.ShizukuProvider`, `INTERACT_ACROSS_USERS_FULL`) for **1 Multi-ABI AAB** (`BansifyBrowser-v{version}-PlayStore.aab`) and **2 Per-ABI APKs** (`arm64-v8a` & `armeabi-v7a`, no universal APK) plus `.sha256` checksums.
   - Uploads all 6 files as a **GitHub Actions artifact only** and pushes an annotated git tag `play-v{version}` (**no** GitHub Release is created, so `v*` release tags and end-user `UpdateChecker` are untouched).

5. **`build_debug_apks.yml` (Manual Debug APKs — `workflow_dispatch` Only)**
   - Triggered manually when debug builds are needed for testing.
   - Builds per-ABI Debug APKs (`arm64-v8a`, `armeabi-v7a`), signs them with the org/repo release keystore (when configured, allowing seamless Debug → Debug and Debug → Release upgrades without uninstalling), and uploads them as **GitHub Actions artifacts only** (never published to GitHub Releases).

6. **`web_server_ci.yml` (Web & Worker CI — `web/` & `server/` Changes Only)**
   - Triggered on `push` and `pull_request` when `web/**` or `server/**` change.
   - Runs `node --check server/worker.js` and `npm --prefix web run build` to catch syntax or Vite build errors before Cloudflare Pages / Workers deploys.

---

## Required GitHub Secrets

Set the signing secrets at the org or repository level in **Settings → Secrets and variables → Actions** (workflows accept either `ANDROID_KEYSTORE_*` or `RELEASE_KEYSTORE_*` names):

| Secret | Fallback Name | Value |
|---|---|---|
| `ANDROID_KEYSTORE_BASE64` | `RELEASE_KEYSTORE_BASE64` | `base64 -w0 release.keystore` |
| `ANDROID_KEYSTORE_PASSWORD` | `RELEASE_KEYSTORE_PASSWORD` | Keystore password |
| `ANDROID_KEYSTORE_ALIAS` | `RELEASE_KEY_ALIAS` | Key alias inside the keystore |
| `ANDROID_KEY_PASSWORD` | `RELEASE_KEY_PASSWORD` | Password for that key alias |

Generate the keystore once, on a trusted machine, and back it up outside git:

```sh
keytool -genkeypair -v \
  -keystore release.keystore \
  -alias bansify \
  -keyalg RSA -keysize 4096 -validity 9125
base64 -w0 release.keystore > release.keystore.b64
```

Never commit `release.keystore` or `release.keystore.b64` (`AGENTS.md` §6).

---

## Publishing a Stable Release

**Option A — 1-Click Promote from an automatic Pre-release (fastest):**
1. Verify the latest pre-release built by `build_apk.yml` on `main`.
2. Open that Pre-release on GitHub → **Edit** → uncheck **Set as a pre-release** → check **Set as the latest release** → **Update release**.

**Option B — Manual Release with custom version/notes:**
1. Ensure `Quality Gate` is green on `main`.
2. Open **Actions → Publish Release (Manual Dispatch) → Run workflow**.
3. Enter `version_name`, `version_code`, and optional `notes`, then click **Run workflow**.

**Uploading to Google Play (Play + GitHub + FOSS Checklist):**
1. **One-time signing setup:** During Play App Signing setup, choose *"Upload your own existing app signing key"* and upload the same `release.keystore` used by GitHub Actions so users can cleanly switch between Play Store and GitHub APKs (same key + higher `versionCode`).
2. **Release a stable version on GitHub first (optional):** Run **Actions → Publish Release (Manual Dispatch)** with e.g. `version_name = 1.1.0` and `version_code = 300` (must be higher than the latest Play upload and GitHub pre-release).
3. **Build the matching Play Store bundle on the same commit:** Run **Actions → Build Play Store Bundle (Manual)** with the exact same `version_name` and `version_code` (or leave blank to auto-pick higher than existing `play-v*` and `v1.0.*` tags; explicit `version_code <= last play-v*` fails fast).
4. **Upload & distribute:** Download the artifact (`1 AAB + 2 APKs + 3 SHA-256`). Upload `.aab` to Play Console; use the 2 Play-compliant APKs (`selfUpdateEnabled=false`) for testing or FOSS channels. An annotated `play-v{version}` git tag is pushed automatically with **no** GitHub Release created.

---

## FOSS / third-party store builds

The in-app updater (downloading an APK from GitHub Releases) is controlled by a Gradle property that defaults to `true`:

```sh
./gradlew assembleRelease -PselfUpdateEnabled=false
```

When `SELF_UPDATE_ENABLED` is `false`, `UpdateInstaller.download` refuses to run and the *About* screen opens the release page in a tab instead. Play Store installs are detected at runtime through `PackageManager.getInstallSourceInfo` and always route to the Play listing regardless of this flag.

---

## Monthly GeckoView engine bump

Mozilla ships a new stable GeckoView release roughly every four weeks. Keeping the engine current delivers security fixes and web-compat updates without risking unverified jumps:

1. **Check the latest stable version on Mozilla Maven:**
   ```sh
   curl -sS https://maven.mozilla.org/maven2/org/mozilla/geckoview/geckoview-arm64-v8a/maven-metadata.xml | grep -E '<release>|<lastUpdated>'
   ```
   Confirm **both** `geckoview-arm64-v8a` and `geckoview-armeabi-v7a` return HTTP 200 for that exact version (and inspect `AndroidManifest.xml` inside one AAR to confirm `minSdkVersion` has not increased above `app/build.gradle.kts`'s `minSdk = 26`).
2. **Bump the pinned version:**
   - Update `geckoview = "<version>"` in `gradle/libs.versions.toml` (all per-ABI artifacts share this version ref).
   - Update `GECKO_RELEASE_VERSION` and fallback UAs in `GeckoEngineController.kt` to match the major version (e.g. `162.0` → `163.0`).
   - Keep `implementation(libs.geckoview)` (multi-ABI AAR) — per-ABI `omni.ja` files omit other ABIs' `<abi>/greprefs.js` and `defaults/pref/<abi>/geckoview-prefs.js`, so extracting only `jni/armeabi-v7a/**` onto `geckoview-arm64-v8a` causes an instant native crash on 32-bit `armeabi-v7a` devices/TVs without triggering the crash screen. `splits.abi` and `ndk.abiFilters` strip unused native `.so` libraries automatically (only `+34 KB` in `omni.ja`).
3. **Verify compilation, tests, R8, and APK size:**
   ```sh
   ./gradlew :app:testDebugUnitTest :app:assembleDebug
   ./gradlew :app:assembleRelease :app:verifyReleaseApkSize -PsplitAbis=true
   ```
   Confirm only `arm64-v8a` and `armeabi-v7a` release APKs are produced, no `x86`/`x86_64` `.so` slipped in, `verifyReleaseApkSize` confirms both ABIs' prefs inside `assets/omni.ja`, and both APKs stay within budget.
4. **Update `CHANGELOG.md`** under `[Unreleased]` with the old/new GeckoView versions, any API/R8 fixes, and both APK sizes.
5. **Ship as a pre-release first:** push to `main` so `build_apk.yml` publishes a GitHub **pre-release** (`prerelease: true`). Do **not** promote to stable until a real-device tester passes the checklist below on **both** `arm64-v8a` and `armeabi-v7a`:
   - Cold launch speed & zero crash on launch
   - Heavy JS sites & interactive web editors (typing in Google AI Studio)
   - Bot checks (Cloudflare Turnstile / Google reCAPTCHA)
   - ETP tracker blocking without breaking normal page loads (Rule 8)
   - Desktop mode toggle, viewport, and mouse-wheel scrolling
   - File upload picker (images + general files delivered to site)
   - Downloads & Downloads screen
   - DRM / media playback & foreground audio controls
   - WebExtension install/update/popup & permission prompts (e.g. uBlock Origin)
   - Userscripts (`.user.js`) execution
   - `SessionState` restore after background kill / restart
   - Incognito isolation & Clear Data on Exit
   - Website notifications (`WebNotificationDelegate`) & mute action
   - Save as PDF
   - Dark theme (`prefers-color-scheme: dark`) & optional Force Dark
6. **Promote to stable** (1-click in GitHub Releases) and clean up superseded pre-releases once verified.

---

## Automated Changelog & Release Notes System

Every GitHub Pre-release (`build_apk.yml`) and manual Release (`release.yml`) runs **`scripts/extract_release_notes.py`** so release notes stay clean, accurate, and formatted directly for the in-app **Updates & Alerts** card (`ChangelogCatalogFormatter.kt`).

### How each push knows what is new (even if `[Unreleased]` wasn't rolled yet)

Resolution runs in this exact order:

1. **Exact version heading** in `CHANGELOG.md` (e.g. `## [1.0.221]` or `## [v1.0.221]`).
2. **Per-release delta (`git diff <prev-tag>..HEAD -- CHANGELOG.md`)**: if you added new bullets under `## [Unreleased]` since the last `v*` tag, **only those newly added bullets** are published under their parent `### Category` heading — earlier releases are **never** repeated, even if you forgot to move them out of `[Unreleased]`.
3. **Commit fallback (`git log <prev-tag>..HEAD`)**: if `CHANGELOG.md` was not edited in that push, commits are automatically grouped (`feat:` → `Added`, `fix:` → `Fixed`, `sec:` → `Security`, `remove:` → `Removed`, others → `Changed`).
4. **Full `## [Unreleased]`** only when no previous `v*` tag exists in git history.

Each release also appends a clickable `**Full Changelog**: https://github.com/<repo>/compare/<prev>...<tag>` pill.

### When starting the next version / chat

- When you have **already published** a version (e.g. `v1.0.221`), move the previous bullets from `## [Unreleased]` into `## [1.0.221] — YYYY-MM-DD` and write the new version's changes fresh inside `## [Unreleased]`.
- Even if you forget to mention that you pushed, CI's `git diff <prev-tag>..HEAD` automatically isolates only the newly added lines for the next pre-release.

### Writing template (optimized for in-app UI)

Keep every user-facing entry **short, scannable, and free of internal Kotlin class/file dumps** so `ChangelogCatalogFormatter.kt` renders crisp pastel pills, rounded callout cards, and clean bullets:

```markdown
## [Unreleased]

### Highlights
- **Short Feature Name**: One clean sentence describing the user benefit.

### Added
- **Feature**: What users can now do in `Settings → Section`.

### Changed
- **Improvement**: What feels faster, cleaner, or safer.

### Fixed
- **Bug fix**: Plain-language description of what was fixed.

### Security
- **Privacy/Security**: Protection or permission improvement.

### Removed
- **Cleanup**: Old option or deprecated behavior removed.
```

Rules for best UI appearance:
- Use only `### Highlights`, `### Added`, `### Changed`, `### Fixed`, `### Security`, or `### Removed` headings (matched to pastel badge pills in `ChangelogCatalogFormatter.kt`).
- Keep bullets to **1–2 lines** starting with **`**Bold Title**:`**. Use nested bullets (2-space indent) only for compact sub-details.
- Avoid Markdown tables (`| col | col |`) in `CHANGELOG.md` release sections — use bullets instead so mobile in-app rendering stays clean.
- Use `> ...` sparingly for important notices/banners (rendered as a tinted Material 3 info card).


