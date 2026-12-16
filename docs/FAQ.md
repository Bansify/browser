# FAQ

## Product

**Does it need an account?**
No. Browsing, tabs, bookmarks, history, downloads and every setting work without signing in.
Signing in with a Bansify Account enables two-way sync of bookmarks, open tabs and
already-encrypted credentials (`sync/SyncEngine.kt`). History never syncs, account or not.

**Does it block ads and trackers?**
Yes — Bansify Browser pairs **Mozilla GeckoView Enhanced Tracking Protection** (`Strict`,
`Standard`, or `Off` with Total Cookie Protection) with an offline host-list blocker
(`browser/GeckoEngineController.kt` reading `res/raw/adblock_hosts.txt`) that never blocks the
main frame. You can also install **uBlock Origin**, **Privacy Badger**, or other Firefox
add-ons for full EasyList and cosmetic filtering. HTTPS-Only mode, Do Not Track, and
third-party cookie controls are built in.

**Where is my history stored?**
In a local Room database (`bansify_browser.db`, scoped by browser profile) inside the app's
private storage. Nothing is uploaded. Incognito tabs never write history.

**Can I set it as the default browser?**
Yes on Android 7+ once the app declares the HTTP/HTTPS intent filters for its build. If the
system picker does not offer it, open **Settings → Set as default browser** or check your
system Default Apps settings.

**Does it work on a TV?**
The UI supports both touch and Android TV D-pad navigation; a remote can drive the toolbar,
omnibox, and page focus.

**Does it support Firefox Extensions (Add-ons)?**
Yes — Mozilla GeckoView is the native engine across the whole browser. Open **Overflow Menu →
Extensions** (or **Settings → Extensions**) to browse and install extensions directly from
`addons.mozilla.org` (such as uBlock Origin, Dark Reader, and Privacy Badger) or import a local
`.xpi` package from device storage.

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
`app/src/main/res/values/strings.xml`. English only, sentence case (with regional translations
in `values-hi`, `values-mr`, `values-bn`, `values-gu`, `values-kn`, `values-ta`, `values-te`).

## Can I reuse this code?

Yes, under the **GNU GPL v3** — see [../LICENSE](../LICENSE). You may use, study, modify and
redistribute it; a distributed fork must stay under the GPL and ship its source. The
**Bansify** name, logo and app icon are not covered by the GPL and stay with the owner, so
a fork must use a different name and icon.
