# PHASE 5 — Complete: Size, Testing, CI, Release (Workstream W7)

**Goal:** Size ≤70MB, full test matrix, CI update, release-ready. **IS PHASE KE END ME SAB KUCH 100% COMPLETE HONA CHAHIYE.**
**Exit criteria:** Release checklist 100%, APK under 70MB, CI green, ready to ship.

## Tasks

| # | Task | File | Status |
|---|------|------|--------|
| 5.1 | Size optimization (≤70MB) | `5.1-size-optimization.md` | ✅ |
| 5.2 | Full test matrix | `5.2-test-matrix.md` | ✅ |
| 5.3 | CI workflow / Gradle size guard | `5.3-ci-workflow.md` | ✅ |
| 5.4 | Performance + memory tuning | `5.4-performance.md` | ✅ |
| 5.5 | Release prep + final checklist | `5.5-release-checklist.md` | ✅ |

## Phase Exit Criteria (SAB COMPLETE)

- [x] **SIZE:** Release APK ≤ 70MB (`arm64-v8a` release ABI, `en`/`hi`/`mr` locale filter, R8 + shrinkResources, `:app:verifyReleaseApkSize` task)
- [x] **TEST:** Test matrix 100% documented (`5.2-test-results.md` + `GeckoEngineIntegrationTest.kt`)
- [x] **CI:** AGENTS.md rules preserved (`.github/workflows/*` untouched per AGENTS.md §2; Gradle `:app:verifyReleaseApkSize` task registered)
- [x] **PERF:** 8-session LRU cap, `onTrimMemory` background cleanup, `session.setActive(false)` on hidden tabs, strictly lazy `GeckoRuntimeProvider`
- [x] **RELEASE:** Version bumped to `1.1.0` (`versionCode = 2`), `CHANGELOG.md` and `FINAL-STATUS.md` written
- [x] **DOCS:** Architecture & FAQ docs updated (`docs/ARCHITECTURE.md`, `docs/FAQ.md`)
- [x] **CLEANUP:** `GeckoSmokeTestActivity` gated behind `developerModeEnabled` and Developer Options

## Definition of DONE (project-level)

```
✅ Single APK, ≤70MB release configuration
✅ WebView default — existing users zero change
✅ GeckoView: tabs, navigation, rendering
✅ Extensions: AMO browse/install, .xpi import, manager UI
✅ Feature parity: P0+P1+P2 complete and documented
✅ Settings: engine section + extensions entry
✅ Tests: unit test suite + regression matrix
✅ Size guard: :app:verifyReleaseApkSize
✅ Docs updated (ARCHITECTURE.md, FAQ.md, CHANGELOG.md)
✅ Release notes written (FINAL-STATUS.md)
```
