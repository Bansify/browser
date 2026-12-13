# Bansify Browser — GeckoView + Firefox Extensions Integration Plan

> **Goal:** Single APK (max 70MB) with WebView (default) + GeckoView (extensions engine).
> Firefox/AMO extension support: browse, install, .xpi import, manage.
> **Execution:** Google AI Studio se is plan ko phase-by-phase execute karo.

## How to Use (Google AI Studio)

1. `00-MASTER-PLAN.md` padho — poora overview yahan hai
2. Current phase ka folder kholo → README + task files
3. Har task file me "AI PROMPT" section copy karo → AI Studio me paste karo
4. Task complete → checklist tick → next task
5. Phase khatam → phase README ka "Phase Exit Criteria" verify karo
6. **Phase 5 end me = SAB COMPLETE** (release-ready)

## Folder Structure

```
geckoview-plan/
├── README.md                    ← tum yahan ho (index)
├── 00-MASTER-PLAN.md            ← overview, architecture, rules
├── phase-1-foundation/          ← PHASE 1: Engine add karo
├── phase-2-engine-bridge/       ← PHASE 2: Dual-engine bridge
├── phase-3-extensions/          ← PHASE 3: Extension system
├── phase-4-feature-parity/      ← PHASE 4: Sab features Gecko pe
├── phase-5-complete/            ← PHASE 5: Polish + size + release (SAB DONE)
├── references/                  ← Firefox code map, APIs, risks
├── prompts/                     ← Master prompts for AI Studio
└── snippets/                    ← Ready-to-use Kotlin code
```

## 5 Phases → 7 Major Workstreams

| Phase | Name | Major Workstreams |
|-------|------|-------------------|
| 1 | Foundation | **W1** GeckoView dependency + runtime |
| 2 | Engine Bridge | **W2** Engine abstraction + **W3** Gecko session/tab integration |
| 3 | Extensions | **W4** Extension system (AMO + .xpi + manager) |
| 4 | Feature Parity | **W5** Feature bridges + **W6** Settings/UI integration |
| 5 | Complete | **W7** Size + testing + CI + release (SAB COMPLETE) |

## Hard Rules (kabhi mat todna)

1. **APK size ≤ 70MB** (target 55-65MB optimized)
2. **WebView = default engine** — existing users unaffected
3. **Existing features kabhi break nahi** — har phase ke end pe regression check
4. **Max file size: 500-600 lines** — bada file todo
5. **AGENTS.md rules:** identity `com.bansify.browser`, adblock main-frame kabhi block nahi, history kabhi sync nahi, real Room migrations, no secrets
6. **Single APK** — koi 2-APK split nahi
7. **CI = only build gate** — local gradle nahi chalega, GitHub Actions hi verify karega

## Current State (repo: Bansify/browser)

- WebView-only browser, ~19MB APK
- `GeckoEngineController.kt` = **NAKLI** (sirf UA spoof + ETP host lists, no real GeckoView)
- `isNativeGeckoArtifactPresent` = false hamesha (dependency hai hi nahi)
- Existing: adblock, password bridge, video bridge, sync, accounts, crash guardian
- PR #56 merged; main pe continuous updates
