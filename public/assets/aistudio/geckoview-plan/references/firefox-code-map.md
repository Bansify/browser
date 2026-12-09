# Firefox Android Code Map — Kahan Se Reference Lo

> Mozilla ka code MPL 2.0 licensed hai — reference/learn kar sakte ho,
> modified Mozilla files share karne padenge. Apni nayi files proprietary rehti hain.
> Repo: `github.com/mozilla-mobile/firefox-android`

## Kya Kab Reference Karna Hai

| Task | Firefox File/Dir | Kya Milega |
|------|------------------|------------|
| Runtime init (1.2) | `android-components/components/browser/engine-gecko/` | GeckoRuntime lifecycle patterns |
| Session mgmt (2.2) | `android-components/components/browser/session/` | Session state management |
| GeckoView usage (2.2-2.3) | `android-components/components/browser/engine-gecko/src/main/java/.../GeckoEngine.kt` | Session settings, delegates wiring |
| Extension install (3.1) | `android-components/components/feature/addons/` | WebExtensionController usage, install flow |
| Extension UI (3.4) | `android-components/components/feature/addons/ui/` | Manager list, permission dialogs |
| AMO integration (3.2) | `android-components/components/service/addons/` | AMO API, addon search |
| Permissions (3.5) | `android-components/components/feature/permissions/` | Extension permission prompts |
| Settings patterns (4.5) | `fenix/app/src/main/java/org/mozilla/fenix/settings/` | Settings screen structure (pattern only) |
| Private browsing (4.3) | `GeckoSessionSettings.PRIVATE_MODE` usage anywhere | Incognito session config |
| ETP settings (4.3) | `android-components/components/browser/engine-gecko/.../GeckoSessionSettings` | antiTracking constants |

## Direct GeckoView Docs (pehle ye padho)

1. **https://mozilla.github.io/geckoview-javadoc/** — API reference (most important)
2. **https://firefox-source-docs.mozilla.org/mobile/android/geckoview/consumer/geckoview.html** — consumer guide
3. GeckoView examples: `github.com/mozilla-mobile/geckoview` (sample app!)

## Key APIs Cheat Sheet (zara dekh lo)

```kotlin
// Runtime
GeckoRuntime.create(context)

// Session
val session = GeckoSession()
session.open(runtime)
session.loadUri(url)
geckoView.setSession(session)

// Settings
session.settings.allowJavascript = true
session.settings.antiTracking = GeckoSessionSettings.ANTI_TRACKING_STRICT
session.settings.cookiePolicy = GeckoSessionSettings.COOKIE_POLICY_REJECT_FOREIGN
session.settings.privateMode = true  // incognito

// Delegates
session.navigationDelegate = object : GeckoSession.NavigationDelegate { ... }
session.contentDelegate = object : GeckoSession.ContentDelegate { ... }
session.progressDelegate = object : GeckoSession.ProgressDelegate { ... }
session.securityDelegate = object : GeckoSession.SecurityDelegate { ... }

// Extensions
runtime.webExtensionController.install(uri)
runtime.webExtensionController.getExtensions(): Flow<List<WebExtension>>
extension.setEnabled(true)
extension.uninstall()
```

## Caution

- Firefox code me unka architecture (middleware, feature components) hai — copy-paste mat karo, PATTERNS samjho
- Hamara app Compose-first, unka alag structure — apne engine layer me fit karo
- Version mismatch: hamari GeckoView version ke API docs hi source of truth
