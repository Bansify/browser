# Risks & Mitigations

## Top Risks

### R1 — APK Size > 70MB ⚠️ HIGH
**Risk:** GeckoView ~40MB + app 19MB = ~60MB, optimizations se na utre.
**Mitigation:** ABI arm64-only, locale trim, R8 full. Agar phir bhi >70MB:
- Option: Dynamic Feature Module (Gecko on-demand) — complex
- Option: Older/smaller GeckoView version
- **Decision point Phase 5.1 end pe** — user ko report with numbers

### R2 — WebView Regression ⚠️ HIGH
**Risk:** Engine refactor se existing features toot jayein.
**Mitigation:**
- Wrapper pattern (WebView code untouched)
- Phase exit criteria me har baar WebView regression check
- Test matrix Section A = ship blocker
- Default engine = WebView, feature flag OFF = zero change

### R3 — Gecko Memory Pressure ⚠️ MEDIUM
**Risk:** Low-end devices pe OOM (dual engine + tabs).
**Mitigation:** Lazy runtime, session LRU limit (8), setSession(null) on hide,
trim-memory cleanup (5.4). Test D3 low-end device.

### R4 — Extension Compatibility ⚠️ MEDIUM
**Risk:** Kuch AMO extensions mobile pe kaam nahi karte (desktop UI).
**Mitigation:** AMO Android collection automatically filtered dikhata hai.
Docs me note: "mobile-compatible extensions". Test C-section popular extensions.

### R5 — Cookie Store Duality⚠️ MEDIUM
**Risk:** WebView + Gecko ke alag cookie stores → login state mismatch.
**Mitigation:** Document clearly. Extensions tab = Gecko store.
v1: accept difference (Firefox bhi apna store use karta hai).
Future: cookie sync bridge (backlog).

### R6 — GeckoSession Leak ⚠️ MEDIUM
**Risk:** Session close na ho → native memory leak → OOM.
**Mitigation:** Registry central destroy, leak test (D-section),
onTrimMemory cleanup. Every create() ka paired destroy().

### R7 — R8 Strips Gecko Internals ⚠️ MEDIUM
**Risk:** Minified release pe Gecko runtime crash.
**Mitigation:** Task 1.3 keep rules + RELEASE build mandatory test (R8 test A/B on release build).

### R8 — AMO Install URL Changes ⚠️ LOW
**Risk:** Mozilla install URL pattern badal de.
**Mitigation:** Intercept multiple patterns + fallback: user AMO page pe
"Add to Firefox" naturally use kare to Gecko default handler (extension install
delegation) — Firefox ka built-in flow.

### R9 — MPL License Contamination ⚠️ LOW
**Risk:** Mozilla code copy karke license mix ho jaye.
**Mitigation:** Patterns reference karo, code copy minimize.
Modified Mozilla files = MPL (share). Naya code = apna license.
NOTICE file me dependency credits (GeckoView MPL 2.0).

### R10 — CI Build Time ⚠️ LOW
**Risk:** GeckoView dependency download = pehla build slow.
**Mitigation:** Gradle cache (workflow already optimized in workflow task).

## Rollback Plan

```
Agar Phase 2/3/4 me kuch irreparable ho jaye:
1. geckoEngineEnabled flag OFF (default) → users unaffected
2. Gecko files delete (nayi files hain — WebView core safe)
3. Dependency remove → size wapas 19MB
→ WebView-only app wapas intact (isliye wrapper pattern = insurance)
```

## Open Questions (implementation ke time decide)

1. GeckoView exact version — latest stable ya Firefox ESR match? → latest stable
2. armeabi-v7a support chahiye ya arm64-only? → user decision Phase 5.1
3. Extension default private-browsing access? → OFF (secure default)
4. Gecko tab = separate default ya sirf extension tabs? → Phase 2 me user choice (New Gecko Tab)
