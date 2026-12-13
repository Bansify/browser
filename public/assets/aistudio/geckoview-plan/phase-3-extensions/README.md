# PHASE 3 — Extension System (Workstream W4)

**Goal:** Firefox extensions — AMO store browse/install, .xpi import, full manager UI.
**Exit criteria:** User AMO se extension install kar sake, .xpi file import kare, manager se enable/disable/remove kare — sab Gecko tabs pe chale.

## Tasks

| # | Task | File | Status |
|---|------|------|--------|
| 3.1 | Extension core (WebExtensionController) | `3.1-extension-core.md` | ⬜ |
| 3.2 | AMO store browse + install | `3.2-amo-store.md` | ⬜ |
| 3.3 | .xpi file import | `3.3-xpi-import.md` | ⬜ |
| 3.4 | Extension manager UI | `3.4-manager-ui.md` | ⬜ |
| 3.5 | Permissions + error handling | `3.5-permissions-errors.md` | ⬜ |

## Data Flow

```
                    ┌─────────────────────┐
  AMO website ────► │                     │
  (.xpi file) ────► │  ExtensionManager   │ ───► GeckoRuntime
  (manager UI) ───► │  (single source)    │      .webExtensionController
                    └─────────────────────┘            │
                                                       ▼
                                            installed extensions list
                                            (enable/disable/remove)
```

## Phase Exit Criteria

- [ ] AMO (addons.mozilla.org) in-app browse ho
- [ ] "Add to Firefox" tap → install prompt → extension install
- [ ] File manager se .xpi select → permission dialog → install
- [ ] Manager screen: installed list, toggle, remove, detail
- [ ] Installed extension Gecko tab me ACTUALLY kaam kare (test: uBlock Origin ya simple extension)
- [ ] Install fail pe clear error message
- [ ] WebView tabs pe extension effect NAHI (expected — Gecko only)

## Test Extensions (verify ke liye)

1. **uBlock Origin Lite** — content blocking (AMO)
2. **Dark Reader** — content script + CSS inject
3. **Simple .xpi** — custom test extension (manifest v2, background + content script)

## Rules

- Extension install = user consent hamesha (permission dialog mandatory)
- No auto-install, no silent permissions
- Uninstall = complete cleanup (storage, content scripts, sessions)
