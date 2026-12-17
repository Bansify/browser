# Troubleshooting

## Build

**`SDK location not found`**
Export `ANDROID_HOME` (or `ANDROID_SDK_ROOT`) before the first build.

**`Unsupported class file major version`**
The JDK is too new or too old for the Gradle/AGP pair. Use JDK 17–21; CI uses 21.

**`Could not resolve …` / timeouts**
Check the network/proxy, then `./gradlew --refresh-dependencies`. Corporate proxies need
`gradle.properties` entries, not shell variables.

**`Execution failed for task ':app:processDebugGoogleServices'`**
No `google-services.json`. The build is configured to warn instead of fail, so if it does
fail, check that `googleServices { missingGoogleServicesStrategy = … }` is still in
`app/build.gradle.kts`.

**KSP / Room errors after a dependency bump**
`./gradlew clean` then rebuild. Room's generated code lives in `app/build/generated/ksp/`.

## Runtime

**Blank page, missing site images, or TLS / blocked request error**
Usually Strict HTTPS-Only mode (`geckoHttpsOnlyMode`, off by default — check `Settings → Privacy & security → Strict HTTPS-Only mode`), TLS, or Enhanced Tracking Protection (`ETP`). Check logcat for
`GeckoSessionRegistry` or `GeckoEngineController` entries; the app surfaces SSL and
navigation errors through the ViewModel.

**Downloads do not start**
Android 10+ needs a writable location and, on some OEM builds, the storage permission for
the chosen folder. Check `GeckoDownloadHelper` and `DownloadManager` in logcat.

**Incognito tab keeps state or Clear on Exit skips after background kill**
Closing the last incognito tab should release its private `GeckoSession` and wipe private
Gecko storage via `ExitDataCleaner`. On OEM ROMs that kill `ExitCleanupService` in the
background, `MainActivity.onStop()` marks the foreground flag false so the next fresh launch
completes pending `ExitDataCleaner` wipes before tabs restore (`whenClearComplete`).

**Settings do not stick**
Every preference goes through DataStore. If one resets, check that its key exists in
`BrowserPreferences.Keys` and that the flow is collected with
`collectAsStateWithLifecycle()`.

## CI

**`quality.yml` red on the rules gate**
The gate greps for `com.example` and requires `namespace`/`applicationId` to be
`com.bansify.browser`, along with intact ETP main-frame bypass in `GeckoEngineController.kt`.
Fix the source; do not relax the gate.

**`build_apk.yml` / `release.yml` red at signing**
The four signing secrets are missing or the alias does not exist in the keystore. The
workflow prints the detected alias — compare it with `KEY_ALIAS`.

**Workflow changes**
Workflow files are owned by the maintainer. Do not edit them in a feature pull request; open
an issue instead.
