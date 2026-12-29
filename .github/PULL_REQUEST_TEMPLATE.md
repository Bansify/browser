## What this changes

<!-- One or two sentences. Link the issue it closes, e.g. "Closes #65". -->

## Why

<!-- The problem this solves, or the bug it fixes. If it changes behaviour, say what users will notice. -->

## How it was tested

- [ ] `python3 scripts/check_ai_guardrails.py` (< 2s)
- [ ] `./gradlew :app:testDebugUnitTest`
- [ ] `./gradlew :app:assembleDebug`
- [ ] `./gradlew :app:assembleRelease` (R8 path)
- [ ] Extension / Worker JS syntax checked (`node --check` on touched `.js` files)
- [ ] Installed on a real device (or downloaded the PR Debug APK CI artifact) and walked the affected flow
- [ ] Tested on both `arm64-v8a` and `armeabi-v7a` if native code or the engine changed

Device / Android version used:

## Screenshots or screen recording

<!-- Required for any UI change. Before / after is best. -->

## Checklist

- [ ] `AGENTS.md` and `docs/AI_PLAYBOOK.md` rules are respected (`applicationId` unchanged, no secrets in code, history never synced)
- [ ] No `.github/workflows/*` file was edited without explicit permission
- [ ] Any CI warning from `High-Risk File Audit` (e.g. `passkey_bridge.js`, `backup_rules.xml`, `BrowserDatabase.kt`, `UserAgentUtils.kt`, `GeckoEngineController.kt`, or new `object` singletons) is explained below
- [ ] New user-facing strings are in `strings.xml`, not hardcoded
- [ ] No new dependency was added without a reason in the description
- [ ] Source files aim for **250–500 lines** (**500–700** okay when cohesive) and never exceed the **700-line hard ceiling** (split automatically if needed)
- [ ] `docs/CODE_MAP.md` and `CHANGELOG.md` updated if files, tests, or behavior changed
- [ ] Tests were added or updated, and none were deleted or weakened
