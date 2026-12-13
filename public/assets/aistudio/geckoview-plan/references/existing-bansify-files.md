# Existing Bansify Files — Map (Kya Kya Hai)

> Ye file batati hai current repo me kaunsa file kya karta hai —
> Gecko integration ke liye kahan touch karna hai aur kahan BILKUL NAHI.

## 🔴 TOUCH MAT KARO (WebView core — regression risk)

| File | Role |
|------|------|
| `browser/WebViewPool.kt` | WebView lifecycle, tabs — sirf READ for wrapper |
| `browser/WebViewClientFactory.kt` | Navigation, adblock intercept, SSL — READ |
| `browser/WebViewJsScripts.kt` | JS injections (password/video) — READ for port |
| `browser/PullRefreshWebViewContainer.kt` | Pull refresh — READ |
| `browser/AdBlocker.kt` | Host-based blocking — Gecko path alag (ETP) |
| `data/BrowserDao.kt`, `BrowserDatabase.kt` | Room — engine fields ke liye sirf entity defaults |

## 🟡 MINIMAL EDITS (defaults/fields add only)

| File | Edit Allowed |
|------|-------------|
| `data/BrowserModels.kt` | + `BrowserEngine` enum, + `BrowserTab.engine`, + `BrowserSettings.geckoEngineEnabled` |
| `data/BrowserPreferences.kt` | + read/write naye settings fields (runCatching pattern follow) |
| `viewmodel/BrowserViewModelTabs.kt` | + `createGeckoTab()`, engine param (default WEBVIEW) |
| `ui/BrowserAppWebViewPoolHost.kt` | + engine branch (when) — existing path untouched |
| `ui/BrowserApp.kt` | + BackHandler engine branch |
| `res/values/strings.xml` | + new strings |
| `app/build.gradle.kts` | + geckoview dep, ABI, size config |
| `app/proguard-rules.pro` | + GeckoView keep rules |
| `AndroidManifest.xml` | + smoke test activity (temporary), native libs |

## 🟢 NAYI FILES (yahan sab naya bane)

```
browser/gecko/GeckoRuntimeProvider.kt       ← 1.2
browser/gecko/GeckoSessionRegistry.kt       ← 2.2
browser/gecko/ExtensionManager.kt           ← 3.1
browser/gecko/GeckoSessionSettingsMapper.kt ← 4.3
browser/gecko/GeckoJsBridge.kt              ← 4.4
browser/engine/EngineSession.kt             ← 2.1
browser/engine/WebViewEngineSession.kt      ← 2.1
browser/engine/GeckoEngineSession.kt        ← 2.1
browser/engine/EngineRouter.kt              ← 2.1
ui/gecko/GeckoViewContainer.kt             ← 2.3
ui/screens/ExtensionsScreen.kt             ← 3.4
ui/components/ExtensionInstallDialog.kt     ← 3.5
ui/screens/settings/EngineSettingsSection.kt ← 4.5
ui/dev/GeckoSmokeTestActivity.kt           ← 1.4 (temporary)
```

## ⚠️ Legacy Note

`browser/GeckoEngineController.kt` — **NAKLI Gecko** (UA spoof + ETP host lists).
- Isko mat delete abhi — `isHostEtpBypassed` reuse hoga (4.3)
- `isNativeGeckoArtifactPresent` — ab true hoga dependency se, but code legacy hai
- Phase 5: rename/comment clarify karo ("legacy host lists, not engine")

## Data Flow (existing — engine fields add hote hain)

```
BrowserPreferences (DataStore)
  → BrowserSettings (+ geckoEngineEnabled)
  → BrowserViewModel
  → BrowserApp / Scaffold
  → EngineRouter → WebViewEngineSession | GeckoEngineSession
```

## AGENTS.md Rules (repo hard rules — hamesha)

1. Identity: `com.bansify.browser`
2. Adblock: main frame NEVER blocked (Gecko ETP me inherent — verify)
3. History NEVER synced (Gecko history bhi local)
4. Real Room migrations (engine fields = defaults, migration nahi chahiye defaults ke liye)
5. No secrets in code
6. UA/cookie/viewport bot-verification invariants intact
7. Worker deploys via GitHub only
8. No workflow edits without permission (master prompt me permission hai)
9. Infra changes → docs same PR
