# PHASE 1 — Foundation (Workstream W1)

**Goal:** GeckoView dependency + runtime init + smoke test.
**Exit criteria:** GeckoView ek web page load kare, existing app bilkul same chale.

## Tasks

| # | Task | File | Status |
|---|------|------|--------|
| 1.1 | Gradle dependency + build config | `1.1-dependency-setup.md` | ⬜ |
| 1.2 | GeckoRuntime singleton init | `1.2-runtime-init.md` | ⬜ |
| 1.3 | ProGuard/R8 rules + size baseline | `1.3-proguard-size.md` | ⬜ |
| 1.4 | Smoke test: GeckoView page load | `1.4-smoke-test.md` | ⬜ |

## Phase Exit Criteria

- [ ] `./gradlew assembleDebug` CI pe green
- [ ] APK size record karo (baseline for Phase 5)
- [ ] App normal chale — WebView tabs untouched
- [ ] Hidden debug screen se GeckoView page load ho (test URL: example.com)
- [ ] No crash on GeckoRuntime init (logcat clean)

## Notes

- GeckoView version: **latest stable** (Maven: `org.mozilla.geckoview:geckoview`)
- Version check: https://maven.mozilla.org/ — ya Firefox release cycle se match karo
- Dependency sirf `implementation` — koi API exposure nahi
- Size is phase me badhega (~+40MB) — Phase 5 me optimize hoga, abhi tension mat lo
