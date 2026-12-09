# GeckoView API Cheatsheet (Quick Reference)

## Setup

```gradle
implementation("org.mozilla.geckoview:geckoview:133.0.0")
```

## Runtime

```kotlin
val runtime = GeckoRuntime.create(context)  // once, lazy
// runtime.webExtensionController — extensions
// runtime.settings — global settings
```

## Session Lifecycle

```kotlin
val session = GeckoSession()
session.open(runtime)          // must open before use
geckoView.setSession(session)  // attach to view

session.loadUri("https://example.com")
session.reload()
session.goBack()               // returns GeckoResult<Boolean>
session.stop()
session.close()                // destroy
```

## Delegates (callbacks)

```kotlin
session.navigationDelegate = object : GeckoSession.NavigationDelegate {
    override fun onLocationChange(session: GeckoSession, url: String?) {}
    override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {}
    override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {}
    override fun onLoadRequest(session: GeckoSession, uri: String, ...) {}
    override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession>? { return null }
}

session.contentDelegate = object : GeckoSession.ContentDelegate {
    override fun onTitleChange(session: GeckoSession, title: String?) {}
    override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {}
    override fun onContextMenu(...) {}
}

session.progressDelegate = object : GeckoSession.ProgressDelegate {
    override fun onProgressChange(session: GeckoSession, progress: Int) {}  // 0-100
    override fun onPageStop(session: GeckoSession, success: Boolean) {}
}

session.securityDelegate = object : GeckoSession.SecurityDelegate {
    override fun onSecurityChange(session: GeckoSession, securityInfo: GeckoSession.SecurityInfo?) {}
    // securityInfo.isSecure, state (secure/insecure/mixed)
}
```

## Settings

```kotlin
session.settings.apply {
    allowJavascript = true
    allowPinchZoom = true
    displayMode = GeckoSessionSettings.DISPLAY_MODE_BROWSER
    fontSizeFactor = 1.0f           // zoom
    userAgentMode = GeckoSessionSettings.USER_AGENT_MODE_MOBILE
    antiTracking = GeckoSessionSettings.ANTI_TRACKING_STRICT  // adblock-ish
    cookiePolicy = GeckoSessionSettings.COOKIE_POLICY_REJECT_FOREIGN
    doNotTrack = true
    privateMode = true              // incognito
    httpsOnlyMode = GeckoSessionSettings.HTTPS_ONLY_MODE_ENABLED
}
```

## Find in Page

```kotlin
val options = GeckoSession.FindOptions("query", GeckoSession.FindOptions.FIND_FLAG_WHOLE_WORD)
session.find("query", options)  // GeckoResult<FindResults>
session.findNext(forward = true)
session.clearFindMatches()
// Results: session.findDelegate.onFindResult(session, result, count)
```

## Extensions

```kotlin
val controller = runtime.webExtensionController
controller.install("https://.../extension.xpi")  // or file:///path.xpi
controller.getExtensions(): GeckoResult<List<WebExtension>>
// WebExtension: id, metaData.name/description/permissions, isEnabled()
extension.setEnabled(enabled: Boolean)
extension.uninstall()
extension.isAllowedInPrivateBrowsing
```

## Screenshot/Thumbnail

```kotlin
// Method 1: view bitmap
val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
val canvas = Canvas(bitmap)
view.draw(canvas)

// Method 2: GeckoSession screenshot API (version-dependent — check docs)
```

## Evaluate JS

```kotlin
// Via loadUri:
session.loadUri("javascript:document.title='x'")
// Or session.evaluate(script) — check GeckoView version docs
```

## Common Patterns

```kotlin
// Error handling — GeckoResult:
session.goBack().accept { success -> ... }
session.goBack().exceptionally { e -> ... }

// Always:
// 1. open() before load
// 2. close() when done (leak otherwise!)
// 3. setSession(null) before view destroy
```

## Gotchas

- ⚠️ `GeckoSession.open()` call na ho to load crash — registry ensure kare
- ⚠️ Cookie store WebView se ALAG — sync ka expectation mat rakho
- ⚠️ `addJavascriptInterface` Gecko me NAHI — JS inject loadUri se
- ⚠️ Every GeckoSession = native memory — close hamesha
- ⚠️ Main frame ETP block nahi karta (inherent) — AGENTS rule safe
