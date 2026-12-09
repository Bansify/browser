# MASTER PLAN — GeckoView Integration + Firefox Extensions

## 1. Vision

Bansify Browser = **single APK** jo do engines support kare:
- **WebView (Chromium)** — default, fast, lightweight, sab existing features
- **GeckoView (Firefox)** — extension tabs ke liye, Firefox/AMO extensions + .xpi import

User ko choice: Settings → Engine → "Enable Firefox Extensions" ON kare to Gecko available.

## 2. Decisions (LOCKED — ye mat badlo)

| Decision | Value |
|----------|-------|
| APK count | **Single APK** |
| Size limit | **≤ 70MB** (hard), target 55-65MB |
| Default engine | **WebView** |
| Extension engine | **GeckoView** (org.mozilla.geckoview) |
| Firefox fork | **NO** — sirf GeckoView library |
| Chrome Web Store | **NO** — sirf Firefox/AMO + .xpi |
| 2-APK Lite/Pro | **NO** |
| Extension sources | addons.mozilla.org + .xpi file import |

## 3. Architecture

```
┌──────────────────────────────────────────────────────────┐
│                  Bansify Browser (Single APK)             │
│                                                          │
│  ┌────────────────────────────────────────────────────┐  │
│  │              EngineManager (NEW - W2)              │  │
│  │   decide: WebView tab  vs  GeckoView tab           │  │
│  └──────────────┬──────────────────┬──────────────────┘  │
│                 │                  │                      │
│     ┌───────────▼──────┐  ┌───────▼──────────────┐      │
│     │  WebView (existing)│  │ GeckoView (NEW - W1) │      │
│     │  - default tabs   │  │  - extension tabs     │      │
│     │  - all features   │  │  - WebExtension API   │      │
│     │  - 19MB base      │  │  - ETP built-in       │      │
│     └──────────────────┘  └───────────┬──────────┘      │
│                                       │                  │
│                          ┌────────────▼─────────────┐   │
│                          │ ExtensionSystem (NEW - W4)│   │
│                          │  - AMO browse/install     │   │
│                          │  - .xpi import            │   │
│                          │  - manager UI             │   │
│                          │  - WebExtensionController │   │
│                          └──────────────────────────┘   │
│                                                          │
│  Existing (SAFE, kabhi mat todo):                        │
│  accounts, sync, adblock, passwords, video, crash guard  │
└──────────────────────────────────────────────────────────┘
```

## 4. Size Budget (70MB limit)

```
Component                          Size
─────────────────────────────────────────
Current app (WebView, optimized)   ~19MB
GeckoView (arm64, trimmed)         ~35-40MB
Extension system code              ~1-2MB
R8/shrink slack                    ~2-3MB
─────────────────────────────────────────
TOTAL TARGET                       ~55-62MB  ✅ under 70MB
```

Optimizations (Phase 5):
- ABI split: arm64-only (-8MB vs universal)
- R8 full mode + resource shrinking (-4MB)
- GeckoView locale trim: sirf en, hi (-3MB)
- Remove unused Gecko codecs if possible (-2MB)

## 5. The 7 Major Workstreams

### W1 — GeckoView Foundation (Phase 1)
- Gradle dependency add
- GeckoRuntime singleton init
- Build config, proguard rules
- Smoke test: GeckoView page load

### W2 — Engine Abstraction (Phase 2)
- `BrowserEngine` interface (WebView + Gecko implementations)
- EngineManager: tab → engine routing
- Existing WebView code untouched behind interface

### W3 — Gecko Session & Tab Integration (Phase 2)
- GeckoSession lifecycle per tab
- Compose interop: GeckoView as Android View in Compose
- Navigation, back/forward, thumbnails
- Tab switch WebView ↔ Gecko

### W4 — Extension System (Phase 3)
- WebExtensionController wiring
- AMO store browse (in-app, addons.mozilla.org)
- One-tap install from AMO
- .xpi file import (file picker)
- Extension manager UI (list, enable/disable, remove, permissions)

### W5 — Feature Bridges (Phase 4)
- Har existing feature Gecko pe chalaye:
  - Adblock → Gecko ETP ya WebRequest intercept
  - Password bridge → Gecko form autofill ya JS inject
  - Video bridge → Gecko media controls
  - Find-in-page, thumbnails, downloads, pull-refresh
- Feature parity matrix banao + verify karo

### W6 — Settings & UI Integration (Phase 4)
- Settings → Engine section (WebView/Gecko toggle)
- Settings → Extensions screen (manager entry)
- Per-tab engine indicator
- Onboarding: extension feature highlight
- Overflow menu: "Extensions" entry

### W7 — Size, Testing, CI, Release (Phase 5)
- Size optimization (70MB verify)
- Test matrix: WebView regression + Gecko functionality
- CI workflow update (build + size check)
- Manual QA checklist (sab complete)
- Release notes + version bump
- **PHASE 5 END = SAB KUCH COMPLETE** ✅

## 6. Phase Flow & Exit Criteria

```
Phase 1 → GeckoView loads ek page (smoke test pass)
Phase 2 → User toggle se Gecko tab khulta hai, existing features intact
Phase 3 → AMO extension install + .xpi import + manager works
Phase 4 → Feature parity matrix 100%, settings UI complete
Phase 5 → Size ≤70MB, CI green, QA checklist 100%, RELEASE READY
```

**Regression rule har phase pe:** Phase start se pehle WebView-only build green tha → phase end pe bhi green hona chahiye. Kuch todo = wapas fix karo, aage mat badho.

## 7. Key References

- `references/firefox-code-map.md` — Firefox Android ka kaunsa code kahan se dekhna hai
- `references/geckoview-api-cheatsheet.md` — essential APIs
- `references/existing-bansify-files.md` — hamari existing files kya kya karti hain
- `references/risks-and-mitigations.md` — known risks
- `prompts/ai-studio-master-prompt.md` — AI Studio ke liye master prompt
- `snippets/` — ready Kotlin code (GeckoRuntime, EngineInterface, ExtensionManager)

## 8. Execution Notes (AI Studio ke liye)

- Ek baar me EK task file uthao, uska AI PROMPT paste karo
- Task ka output = code changes + verification steps
- Har task ke baad: compile check (CI) → next task
- Bada feature? Task file ko 2-3 sub-tasks me todo (max 600 lines per file rule yahan bhi)
- Kabhi bhi doubt ho → `references/` check karo, ya phase README wapas padho
