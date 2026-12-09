# PHASE 2 — Engine Bridge (Workstreams W2 + W3)

**Goal:** Engine abstraction layer + Gecko tab integration. User toggle se Gecko tab khule, WebView features untouched.
**Exit criteria:** Settings toggle ON → new tab GeckoView pe load ho, existing WebView tabs 100% same chalein.

## Tasks

| # | Task | File | Workstream | Status |
|---|------|------|------------|--------|
| 2.1 | Engine abstraction interface | `2.1-engine-interface.md` | W2 | ⬜ |
| 2.2 | GeckoSession lifecycle per tab | `2.2-gecko-session.md` | W3 | ⬜ |
| 2.3 | GeckoView in Compose (interop) | `2.3-compose-interop.md` | W3 | ⬜ |
| 2.4 | Engine routing + tab switch | `2.4-engine-routing.md` | W2+W3 | ⬜ |
| 2.5 | Navigation + back/forward bridge | `2.5-navigation-bridge.md` | W3 | ⬜ |

## Architecture (Phase 2 ke baad)

```
BrowserTab
  └── engine: WEBVIEW | GECKO     ← tab metadata me field add

WebViewPool (existing)  →  WebView tabs (default)
GeckoSessionRegistry (NEW) → Gecko tabs

EngineRouter (NEW):
  tab.engine == WEBVIEW  → WebViewPool handle kare
  tab.engine == GECKO    → GeckoSessionRegistry handle kare
```

## Phase Exit Criteria

- [ ] Settings → Engine toggle visible aur functional
- [ ] Toggle ON + "New Gecko Tab" → GeckoView page load
- [ ] Toggle OFF → sirf WebView tabs (default behavior bilkul same)
- [ ] Tab switcher dono engines ke tabs dikhaye
- [ ] Back/forward dono engines pe kaam kare
- [ ] WebView regression: sab existing features same
- [ ] Memory: Gecko tab close pe session destroy (leak nahi)

## Rules

- **WebView code (WebViewPool, WebViewClientFactory etc.) MECHANICALLY mat badlo** — sirf engine routing alag layer me
- Gecko tab = OPTIONAL feature — OFF rahe to zero Gecko memory
- Har Gecko session ka paired `GeckoSession` + `GeckoView` lifecycle match karo (open/close/destroy)
