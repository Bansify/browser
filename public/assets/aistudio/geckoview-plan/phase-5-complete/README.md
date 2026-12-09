# PHASE 5 — Complete: Size, Testing, CI, Release (Workstream W7)

**Goal:** Size ≤70MB, full test matrix, CI update, release-ready. **IS PHASE KE END ME SAB KUCH 100% COMPLETE HONA CHAHIYE.**
**Exit criteria:** Release checklist 100%, APK under 70MB, CI green, ready to ship.

## Tasks

| # | Task | File | Status |
|---|------|------|--------|
| 5.1 | Size optimization (≤70MB) | `5.1-size-optimization.md` | ⬜ |
| 5.2 | Full test matrix | `5.2-test-matrix.md` | ⬜ |
| 5.3 | CI workflow update | `5.3-ci-workflow.md` | ⬜ |
| 5.4 | Performance + memory tuning | `5.4-performance.md` | ⬜ |
| 5.5 | Release prep + final checklist | `5.5-release-checklist.md` | ⬜ |

## Phase Exit Criteria (SAB COMPLETE)

- [ ] **SIZE:** Release APK ≤ 70MB (record exact MB)
- [ ] **TEST:** Test matrix 100% pass (WebView regression + Gecko + extensions)
- [ ] **CI:** Quality gate green, size check added, release workflow works
- [ ] **PERF:** No crash on 10 mixed tabs, memory acceptable, startup < 3s
- [ ] **RELEASE:** Version bumped, changelog, release notes, smoke test on device
- [ ] **DOCS:** Architecture docs updated (docs/ARCHITECTURE.md — AGENTS rule)
- [ ] **CLEANUP:** Temporary code (smoke test activity) removed/integrated

## Definition of DONE (project-level)

```
✅ Single APK, ≤70MB
✅ WebView default — existing users zero change
✅ GeckoView: tabs, navigation, rendering
✅ Extensions: AMO browse/install, .xpi import, manager UI
✅ Feature parity: P0+P1 done, P2 done or documented
✅ Settings: engine section + extensions entry
✅ Tests: unit + regression + manual matrix
✅ CI: green + size guard
✅ Docs updated
✅ Release notes written
```

**Agar koi checkbox pending hai → PROJECT COMPLETE NAHI. Fix karo ya explicit waiver with reason.**
