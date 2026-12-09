# FAQ

## Product

**Does it need an account?**
No. Browsing, tabs, bookmarks, history, downloads and every setting work without signing in.
Signing in with a Bansify Account enables two-way sync of bookmarks, open tabs and
already-encrypted credentials (`sync/SyncEngine.kt`). History never syncs, account or not.

**Does it block ads?**
Yes — a host-list based blocker (`browser/AdBlocker.kt`) ships with the app and works
offline from `res/raw/adblock_hosts.txt`. It matches host names only, never blocks the
main frame, and is a curated starter list rather than a full EasyList replacement.
Safe browsing, HTTPS-first, Do Not Track and third-party cookie controls are also in.

**Where is my history stored?**
In a local Room database inside the app's private storage. Nothing is uploaded. Incognito
tabs never write history.

**Can I set it as the default browser?**
Yes on Android 7+ once the app declares the HTTP/HTTPS intent filters for its build. If the
system picker does not offer it, the build is missing those filters — check
`AndroidManifest.xml` before filing a bug.

**Does it work on a TV?**
The UI is built for touch and D-pad; a remote can drive the toolbar and page focus. TV polish
is on the roadmap.

**Does it support Firefox Extensions (Add-ons)?**
Yes. Switch the browser engine to **GeckoView (Firefox Quantum)** in **Settings → Browser Engine**
(or open **Overflow Menu → Extensions**). You can browse and install extensions directly from
`addons.mozilla.org` (such as uBlock Origin, Dark Reader, and Privacy Badger) or import a local
`.xpi` package from device storage. Extensions execute inside Mozilla GeckoView tabs; Android
System WebView remains the default engine and does not run WebExtensions.

## Development

**Which Gradle/JDK do I need?**
Use the committed wrapper (9.3.1) and JDK 17–21. See [BUILD.md](BUILD.md).

**Why is `namespace` the same as `applicationId`?**
Both are `com.bansify.browser`; the sources live in `com/bansify/browser/**`, so the
generated `R` class matches the package.

**Why do debug builds not need a keystore?**
Debug builds are signed with the standard `~/.android/debug.keystore` that AGP creates on
first use. Release builds take the keystore from `KEYSTORE_PATH` (see [RELEASING.md](RELEASING.md)).

**Can I change a workflow file?**
No. `.github/workflows/**` is maintainer-owned; open an issue with the change you need. See
[../CONTRIBUTING.md](../CONTRIBUTING.md).

**Where do new strings go?**
`app/src/main/res/values/strings.xml`. English only, sentence case.

## Can I reuse this code?

Yes, under the **GNU GPL v3** — see [../LICENSE](../LICENSE). You may use, study, modify and
redistribute it; a distributed fork must stay under the GPL and ship its source. The
**Bansify** name, logo and app icon are not covered by the GPL and stay with the owner, so
a fork must use a different name and icon.
