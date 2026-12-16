# Releasing Bansify Browser

The CI/CD pipeline under `.github/workflows/` is split into focused workflows with strict path filters so `web/` and `server/` changes never trigger Android Gradle builds:

1. **`quality.yml` (Android Quality Gate — PRs & Pushes)**
   - Triggered on `pull_request` and `push` to `main`/`master` **only** when Android files (`app/**`, Gradle configs, or `quality.yml`) change.
   - Cancels superseded runs on the same branch (`concurrency`).
   - Runs:
     - **`rules`**: Fast `AGENTS.md` grep gate (fixed identity `com.bansify.browser`, no destructive Room migrations, no tracked keystores, main-frame adblock rule, no history in sync).
     - **`test`**: JVM unit & Robolectric tests (`./gradlew :app:testDebugUnitTest`).
     - **`build`**: Compiles Dual-Engine and WebView-Only builds on PRs without uploading release assets.
     - **`lint`**: Parallel non-blocking Android Lint job (`continue-on-error: true`).

2. **`build_apk.yml` + `build_webview_apk.yml` (Push Release Pre-Releases — Android Pushes & Manual Dispatch)**
   - Triggered automatically on pushes to `main`/`master` **only** when Android runtime/build files (`app/src/main/**`, `app/build.gradle.kts`, Gradle files, or these two workflows) change, and via `workflow_dispatch`.
   - Runs the `AGENTS.md` safety gate, then builds and signs **Release APKs only** in parallel:
     - **Dual-Engine:** per-ABI only (`arm64-v8a`, `armeabi-v7a`) — no oversized multi-ABI universal GeckoView APK.
     - **WebView-Only:** per-ABI + universal (`arm64-v8a`, `armeabi-v7a`, `universal`) as a lightweight fallback for all architectures.
   - Publishes **10 assets** (5 signed `*-Release.apk` + 5 matching `*.apk.sha256` checksums required by `UpdateInstaller.kt`) as a **GitHub Pre-release (`prerelease: true`)**.
   - Because it is a pre-release, end users' in-app `UpdateChecker`, `browser.bansify.com`, Obtainium, and Zapstore are **not** spammed on every commit.
   - **1-Click Promotion to Stable:** If a pre-release tests cleanly, open it on GitHub → **Edit** → uncheck **Set as a pre-release** → check **Set as the latest release** → **Update release**. No rebuild is required because the APKs are already R8-minified and signed with the production release keystore.

3. **`release.yml` (Manual Stable Release — `workflow_dispatch` Only)**
   - Triggered manually from **Actions → Publish Release (Manual Dispatch) → Run workflow** when you want a custom version tag/notes directly.
   - Inputs:
     - `version_name`: e.g. `v1.0.221` (or `1.0.221`)
     - `version_code`: e.g. `221`
     - `notes`: Markdown release notes for the GitHub Release body (optional; falls back to auto-generated notes if blank)
   - Runs the `AGENTS.md` gate and `./gradlew :app:testDebugUnitTest`, creates and pushes git tag `v{version_name}`, and publishes the **10 signed Release APK + `.apk.sha256` assets** (Dual-Engine `arm64-v8a`/`armeabi-v7a` + WebView-Only `arm64-v8a`/`armeabi-v7a`/`universal`) as a stable GitHub Release (`prerelease: false`).

4. **`build_playstore_aab.yml` (Manual Play Store AAB — `workflow_dispatch` Only)**
   - Triggered manually when preparing a Google Play upload.
   - Inputs (all optional):
     - `version_name` & `version_code`: pass the matching release version/code (or leave blank for automatic `100 + run_number` / `1.0.<code>`).
     - `self_update_enabled`: defaults to `false`, stripping `REQUEST_INSTALL_PACKAGES` for Google Play policy compliance.
   - Builds and signs **one** Dual-Engine Multi-ABI `BansifyBrowser-v{version}-DualEngine-PlayStore.aab` (+ `.sha256`) and uploads it as a **GitHub Actions artifact only** (never attached to public GitHub Releases).

5. **`build_debug_apks.yml` (Manual Debug APKs — `workflow_dispatch` Only)**
   - Triggered manually when debug builds are needed for testing.
   - Builds Dual-Engine (`arm64-v8a`, `armeabi-v7a`) and WebView-Only (`arm64-v8a`, `armeabi-v7a`, `universal`) Debug APKs, signs them with the org/repo release keystore (when configured, allowing seamless Debug → Debug and Debug → Release upgrades without uninstalling), and uploads them as **GitHub Actions artifacts only** (never published to GitHub Releases).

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
| `ANDROID_KEY_ALIAS` | `RELEASE_KEY_ALIAS` | Key alias inside the keystore |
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

**Uploading to Google Play:**
1. Open **Actions → Build Play Store AAB (Manual) → Run workflow**.
2. Enter the matching `version_name` and `version_code` (keep `self_update_enabled` unchecked/`false`).
3. Download the signed `.aab` from the workflow run's **Artifacts** and upload it to Play Console.

---

## FOSS / third-party store builds

The in-app updater (downloading an APK from GitHub Releases) is controlled by a Gradle property that defaults to `true`:

```sh
./gradlew assembleRelease -PselfUpdateEnabled=false
```

When `SELF_UPDATE_ENABLED` is `false`, `UpdateInstaller.download` refuses to run and the *About* screen opens the release page in a tab instead. Play Store installs are detected at runtime through `PackageManager.getInstallSourceInfo` and always route to the Play listing regardless of this flag.
