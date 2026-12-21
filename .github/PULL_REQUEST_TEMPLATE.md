## What this changes

<!-- One or two sentences. Link the issue it closes, e.g. "Closes #65". -->

## Why

<!-- The problem this solves, or the bug it fixes. If it changes behaviour, say what users will notice. -->

## How it was tested

- [ ] `./gradlew :app:testDebugUnitTest`
- [ ] `./gradlew :app:assembleDebug`
- [ ] `./gradlew :app:assembleRelease` (R8 path)
- [ ] Installed on a real device and walked the affected flow
- [ ] Tested on both `arm64-v8a` and `armeabi-v7a` if native code or the engine changed

Device / Android version used:

## Screenshots or screen recording

<!-- Required for any UI change. Before / after is best. -->

## Checklist

- [ ] `AGENTS.md` rules are respected (`applicationId` unchanged, no secrets in code, history never synced)
- [ ] No `.github/workflows/*` file was edited without explicit permission
- [ ] New user-facing strings are in `strings.xml`, not hardcoded
- [ ] No new dependency was added without a reason in the description
- [ ] Source files stay under 500–800 lines
- [ ] Tests were added or updated, and none were deleted or weakened
