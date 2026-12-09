# PHASE 4 — Feature Parity + Settings/UI (Workstreams W5 + W6)

**Goal:** Existing har feature Gecko tabs pe bhi kaam kare + Settings/UI integration complete.
**Exit criteria:** Feature parity matrix 100%, settings complete, user-facing polish done.

## Tasks

| # | Task | File | Workstream | Status |
|---|------|------|------------|--------|
| 4.1 | Feature parity matrix (audit) | `4.1-parity-matrix.md` | W5 | ⬜ |
| 4.2 | Core browsing features (nav, find, zoom) | `4.2-core-features.md` | W5 | ⬜ |
| 4.3 | Privacy features (adblock, cookies, ETP) | `4.3-privacy-features.md` | W5 | ⬜ |
| 4.4 | Data features (passwords, downloads, thumbnails) | `4.4-data-features.md` | W5 | ⬜ |
| 4.5 | Settings engine section + UI polish | `4.5-settings-ui.md` | W6 | ⬜ |

## Feature Parity Strategy

```
Har existing feature ke liye 3 options:
  A) Gecko built-in use karo     (ETP = adblock, Gecko autofill)
  B) JS injection se port karo   (same scripts, Gecko session pe)
  C) Phase 5 deferred标记 karo    (acceptable gap document karo)

Priority (user-visible pehle):
  P0: navigation, loading, find-in-page, back/forward
  P1: adblock (ETP), downloads, thumbnails, zoom
  P2: password bridge, video controls, pull-refresh
  P3: nice-to-have (defer to Phase 5 if needed)
```

## Phase Exit Criteria

- [ ] Parity matrix complete — har row: DONE / DEFERRED+reason
- [ ] P0 + P1 features Gecko tabs pe verified working
- [ ] P2 features working ya documented deferral
- [ ] Settings → Engine section polished (description, warning, toggle)
- [ ] Settings → Extensions entry complete
- [ ] Onboarding/first-run mention (optional, nice)
- [ ] WebView regression: FULL re-test, zero breakage
- [ ] Memory: 5 Gecko tabs + 5 WebView tabs stable on mid-range device

## Rules

- WebView features MECHANICALLY untouched — Gecko ports alag files me
- Adblock: **main frame kabhi block nahi** (AGENTS rule — Gecko ETP me bhi)
- History kabhi sync nahi (existing rule — Gecko history bhi local)
