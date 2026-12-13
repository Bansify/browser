# Fix prompt — Bansify/browser, 3 failing GitHub Actions checks on `main`

Copy everything below the line into Google AI Studio (or any coding assistant) as-is.

---

## Role

You are a senior Android + GitHub Actions engineer. Fix the three failing CI checks in the
repository `Bansify/browser` described below. Return **complete, ready-to-commit file contents**
(not diffs, not fragments) for every file you change.

## Project facts (do not change these)

- Android app in Kotlin + Jetpack Compose, Gradle Kotlin DSL (`app/build.gradle.kts`).
- `compileSdk = 36` (release 36, minorApiLevel 1), `minSdk = 24`, `targetSdk = 36`.
- JDK 17 (`temurin`), build via `./gradlew`.
- Workflows live in `.github/workflows/`: `build_apk.yml`, `quality.yml`, `release.yml`.
- `AGENTS.md` at repo root contains project rules — respect them; do not add keystore files,
  do not reference "history" inside `app/src/main/java/com/bansify/browser/sync/`.
- **Do not raise `minSdk`.** The app must keep supporting Android 7.0 (API 24).
- Do not refactor or reformat code unrelated to these three failures.

## Failing run

- Branch: `main`, commit `1ac956d` — "refactor(ci): restructure GitHub Actions workflows and update AdBlocker support".
- The same workflows passed on the previous commit `9e87dd6`, so the regressions came in with `1ac956d`.
- Three red checks:
  1. `Quality Gate` → job **Unit Tests** → step **Run JVM unit tests**
  2. `Quality Gate` → job **Android Lint (Non-blocking)** → step **Run Android Lint**
  3. `Build APKs (Push)` → job **Build Debug & Signed Release APKs** → step **Setup Android SDK**

---

## Failure 1 — Unit Tests: Kotlin compile error

Exact log output:

```
e: file:///home/runner/work/browser/browser/app/src/test/java/com/bansify/browser/UpdateCheckerTest.kt:69:44 No value passed for parameter 'currentVersion'.
e: file:///home/runner/work/browser/browser/app/src/test/java/com/bansify/browser/UpdateCheckerTest.kt:77:42 No value passed for parameter 'currentVersion'.
> Task :app:compileDebugUnitTestKotlin FAILED
FAILURE: Build failed with an exception.
* Execution failed for task ':app:compileDebugUnitTestKotlin'.
Caused by: org.jetbrains.kotlin.gradle.tasks.CompilationErrorException: No value passed for parameter 'currentVersion'.
BUILD FAILED in 1m 27s
```

Cause: the production API gained a new required parameter but the tests were not updated.

Current signature in `app/src/main/java/com/bansify/browser/updater/UpdateChecker.kt`:

```kotlin
internal fun parseLatestRelease(
    rawJson: String,
    currentVersion: String,
    currentVersionCode: Int = 0,
    isDebugBuild: Boolean = BuildConfig.DEBUG
): RemoteRelease?
```

`parseLatestRelease` returns `null` unless the release tag is newer than `currentVersion`
(or newer by versionCode when `currentVersionCode > 0`). The sample JSON in the test uses
tag `v1.0.221`, so the test must pass an **older** version or it will get `null` back and the
assertions will fail.

Offending test lines in `app/src/test/java/com/bansify/browser/UpdateCheckerTest.kt`:

```kotlin
val releaseVariant = UpdateChecker.parseLatestRelease(sampleJson, isDebugBuild = false)   // line 69
...
val debugVariant = UpdateChecker.parseLatestRelease(sampleJson, isDebugBuild = true)      // line 77
```

Fix: pass an explicit older baseline in both calls, e.g. `currentVersion = "1.0.0"`, keeping the
existing assertions valid. Do not weaken the assertions and do not add a default value to the
production parameter just to make the test compile.

---

## Failure 2 — Build APKs: Setup Android SDK step fails

Exact log output (from `android-actions/setup-android@v3`):

```
with:
  cmdline-tools-version: 12266719
  accept-android-sdk-licenses: true
  log-accepted-android-sdk-licenses: true
  packages: tools platform-tools
...
Found preinstalled sdkmanager in /usr/local/lib/android/sdk/cmdline-tools/latest
Wrong version in preinstalled sdkmanager
Downloading commandline tools from https://dl.google.com/android/repository/commandlinetools-linux-12266719_latest.zip
Accepting Android SDK licenses
[command]/usr/local/lib/android/sdk/cmdline-tools/16.0/bin/sdkmanager --licenses
...
Warning: Failed to find package 'tools'
Error: The process '/usr/local/lib/android/sdk/cmdline-tools/16.0/bin/sdkmanager' failed with exit code 1
```

Cause: the step in `.github/workflows/build_apk.yml` is

```yaml
      - name: Setup Android SDK
        uses: android-actions/setup-android@v3
```

The action's default `packages` input is `tools platform-tools`. The legacy `tools` package has
been removed from Google's SDK repository, so `sdkmanager` exits 1 and the job dies before Gradle
even starts.

Fix: set `packages` explicitly and drop `tools`, e.g.

```yaml
      - name: Setup Android SDK
        uses: android-actions/setup-android@v3
        with:
          packages: "platform-tools"
```

Keep `cmdline-tools` available (the action installs it). Apply the same correction to
`release.yml`, which has the identical step, so the release workflow does not fail the same way.

---

## Failure 3 — Android Lint: build aborts on 643 errors

Exact log output:

```
Lint found 643 errors and 202 warnings. First failure:
/home/runner/work/browser/browser/app/src/main/java/com/bansify/browser/viewmodel/BrowserViewModelTabs.kt:180: Error: Call requires API level 27 (current min is 24): android.webkit.SafeBrowsingResponse#backToSafety [NewApi]
> Lint found errors in the project; aborting build.
FAILURE: Build failed with an exception.
##[error]Process completed with exit code 1.
```

The step in `.github/workflows/quality.yml` is:

```yaml
  lint:
    name: Android Lint (Non-blocking)
    continue-on-error: true
    steps:
      ...
      - name: Run Android Lint
        run: ./gradlew :app:lintDebug --no-daemon
```

The job is declared non-blocking at the job level, but the Gradle task itself aborts the build, so
the check still shows red.

Offending code — `app/src/main/java/com/bansify/browser/viewmodel/BrowserViewModelTabs.kt`:

```kotlin
fun BrowserViewModel.resolveSafeBrowsing(proceed: Boolean) {
    val warning = _safeBrowsingWarning.value ?: return
    _safeBrowsingWarning.value = null
    runCatching {
        if (proceed) warning.response.proceed(true) else warning.response.backToSafety(true)
    }
}
```

`SafeBrowsingResponse` and both `proceed()` / `backToSafety()` exist only from API 27
(`Build.VERSION_CODES.O_MR1`). `WebViewClientFactory.kt` (~line 205) receives the same callback.

Fix requirements:

1. Guard the API 27 calls with a runtime version check, e.g.
   `if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) { ... }`, and give API 24–26 a
   sensible fallback (`WebView.loadUrl`/`reload` or simply dismissing the warning). Annotate any
   helper that is only called from the guarded branch with `@RequiresApi(Build.VERSION_CODES.O_MR1)`.
   Do not silence `NewApi` with `@SuppressLint` on the call site itself.
2. Report which other `[NewApi]`, `[InlinedApi]`, `[UnsafeOptInUsageError]` and
   `[WebViewApiAvailability]` sites you can see in the repository and fix them the same way
   (version guard + fallback). The full 643-error list is in the `lint-report` artifact of the
   failing run; fix the ones visible in the code you are given.
3. Keep the lint job honest: the Gradle task must not fail the Quality Gate while the codebase
   still has known issues. Either add a lint baseline (`lint { baseline = file("lint-baseline.xml") }`
   in `app/build.gradle.kts`, generated with `./gradlew :app:updateLintBaseline`) or set
   `lint { abortOnError = false; checkReleaseBuilds = false }`. Prefer the baseline, and say which
   option you chose and why.

---

## What to return

1. Complete contents of every file you changed, with its full repo-relative path.
2. A one-line explanation of each change, grouped by the three failures.
3. Anything you could not fix from the information given, listed explicitly rather than guessed.
4. A short `git commit` message suggestion for the fix.
