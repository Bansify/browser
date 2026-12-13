# AI Studio Master Prompt

> Google AI Studio me is project ke liye ek baar ye prompt paste karo —
> phir har task ka AI PROMPT use karo. Ye prompt context set karta hai.

---

## PASTE THIS:

```
You are working on Bansify Browser (Android, Kotlin, Jetpack Compose) — a WebView-based
browser at github.com/Bansify/browser that is adding Mozilla GeckoView as a second
engine for Firefox extension support.

PROJECT RULES (never violate):
1. Single APK, hard limit 70MB release size. WebView stays the DEFAULT engine.
2. Existing WebView code must NEVER be rewritten — only wrapped/delegated.
   Files: WebViewPool, WebViewClientFactory, WebViewJsScripts, PullRefreshWebViewContainer
   are READ-ONLY references. New Gecko code goes in browser/gecko/ and browser/engine/.
3. geckoEngineEnabled defaults FALSE — zero behavior change for existing users.
4. AGENTS.md: identity com.bansify.browser; adblock NEVER blocks main frame;
   history NEVER synced; real Room migrations; no secrets; no main-frame ETP block.
5. Max 600 lines per file — split larger files.
6. Every change must compile (CI is the build gate: GitHub Actions quality.yml).
7. After each task, verify: existing WebView features unchanged (regression),
   then move to next task.

ARCHITECTURE (already decided, follow it):
- EngineSession interface (browser/engine/) with WebViewEngineSession (delegates to
  WebViewPool) and GeckoEngineSession (GeckoSession wrapper)
- GeckoRuntimeProvider: lazy singleton runtime
- GeckoSessionRegistry: tabId -> GeckoSession lifecycle
- ExtensionManager: WebExtensionController wrapper (install/uninstall/enable/list)
- EngineRouter: routes tab operations by engine
- GeckoView rendered via AndroidView in Compose (ui/gecko/GeckoViewContainer.kt)

REFERENCE MATERIAL (in geckoview-plan/ folder):
- references/geckoview-api-cheatsheet.md — all GeckoView APIs
- references/existing-bansify-files.md — what each existing file does
- references/firefox-code-map.md — Mozilla source patterns
- snippets/ — ready Kotlin skeletons

WORKFLOW: I will give you ONE task at a time from the plan files.
For each task: implement exactly what's asked, do not expand scope,
do not touch WebView core files, report files changed + how to verify.
Ask before any deviation from the task file.
```

---

## Usage Flow

```
1. Ye master prompt paste karo (session start me ek baar)
2. Phase folder kholo → task file padho
3. Task file ka "AI PROMPT" section paste karo
4. AI code dega → verify checklist → CI run
5. Green? → next task. Red? → fix, repeat
6. Phase exit criteria → next phase
7. Phase 5 end → SAB COMPLETE 🎉
```

## Tips

- Ek time me ek task — mix mat karo
- Agar AI WebView core file change kare to **reject karo** (rule 2)
- Compile error aaye to error paste karo, fix maango
- Doubt ho to references/ folder ka relevant file paste karo context me
- Bada task → khud 2 parts me todo (max 600 lines rule)
