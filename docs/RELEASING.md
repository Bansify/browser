# Releasing Bansify Browser

The CI/CD pipeline is split into three focused workflows under `.github/workflows/`:

1. **`quality.yml` (Quality Gate — PRs & Code Pushes)**
   - Triggered on `pull_request` and `push` to `main`/`master` whenever code changes (automatically skipped for `docs/**`, `**.md`, `web/**`, and `server/**`).
   - Cancels superseded runs on the same branch (`concurrency`).
   - Uses `gradle/actions/setup-gradle@v4` caching.
   - Runs:
     - **`rules`**: Fast `AGENTS.md` grep gate (fixed identity `com.bansify.browser`, no destructive Room migrations, no tracked keystores, main-frame adblock rule, no history in sync).
     - **`test`**: JVM unit & Robolectric tests (`./gradlew :app:testDebugUnitTest`).
     - **`build`**: Compiles Debug and Release (R8) without uploading APK artifacts on PRs.
     - **`lint`**: Parallel non-blocking Android Lint job (`continue-on-error: true`).

2. **`build_apk.yml` (Push APK Builder — Every Code Push to `main`/`master`)**
   - Triggered automatically on pushes to `main`/`master` (never on tags) and via `workflow_dispatch`.
   - Runs the `AGENTS.md` safety gate first, then builds and uploads **2 workflow artifacts only**:
     - `BansifyBrowser-v{version}-Debug.apk`
     - `BansifyBrowser-v{version}-Release.apk` (signed with the release keystore)
   - Does **not** build an AAB and does **not** publish a GitHub Release.

3. **`release.yml` (Manual Release — `workflow_dispatch` Only)**
   - Triggered manually from **Actions → Publish Release (Manual Dispatch) → Run workflow**.
   - Required inputs:
     - `version_name`: e.g. `v1.0.221` (or `1.0.221`)
     - `version_code`: e.g. `221`
     - `notes`: Markdown release notes for the GitHub Release body (optional; falls back to auto-generated notes if blank)
   - Runs the `AGENTS.md` grep gate and `./gradlew :app:testDebugUnitTest` before building.
   - Creates and pushes the git tag `v{version_name}`.
   - Builds, signs, checksums, and attaches all **3 release assets** to the GitHub Release:
     - `BansifyBrowser-v{version}-Debug.apk` (+ `.sha256`)
     - `BansifyBrowser-v{version}-Release.apk` (+ `.sha256`)
     - `BansifyBrowser-v{version}-PlayStore.aab` (+ `.sha256`)

---

## Required GitHub Secrets

All four secrets must be set in **Settings → Secrets and variables → Actions**. Both `build_apk.yml` and `release.yml` refuse to fall back to a temporary keystore when any of them is missing, so a release is never signed with the wrong key.

| Secret | Value |
|---|---|
| `RELEASE_KEYSTORE_BASE64` | `base64 -w0 release.keystore` |
| `RELEASE_KEYSTORE_PASSWORD` | Keystore password |
| `RELEASE_KEY_ALIAS` | Key alias inside the keystore |
| `RELEASE_KEY_PASSWORD` | Password for that key alias |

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

## Publishing a Release

1. Ensure `Quality Gate` and `Build APKs` are green on `main`.
2. Open **Actions → Publish Release (Manual Dispatch) → Run workflow**.
3. Enter:
   - `version_name`: e.g. `v1.0.221`
   - `version_code`: e.g. `221`
   - `notes`: What changed in this release.
4. Click **Run workflow**.

---

## FOSS / third-party store builds

The in-app updater (downloading an APK from GitHub Releases) is controlled by a Gradle property that defaults to `true`:

```sh
./gradlew assembleRelease -PselfUpdateEnabled=false
```

When `SELF_UPDATE_ENABLED` is `false`, `UpdateInstaller.download` refuses to run and the *About* screen opens the release page in a tab instead. Play Store installs are detected at runtime through `PackageManager.getInstallSourceInfo` and always route to the Play listing regardless of this flag.
