# Bansify Ecosystem — repo context

Deep context for every repository under
[github.com/Bansify](https://github.com/Bansify), so nothing has to be rediscovered.
The map is [ECOSYSTEM.md](ECOSYSTEM.md); this file is the per-repo notebook.

Conventions used below:

- **Stack** — primary languages/frameworks.
- **Live** — production surface if known.
- **Remember** — the non-obvious facts, traps and contracts.

Inventory snapshot: **34 public repos**, first created 2026-07, actively pushed through
2026-12. Org: Bansify (legacy Gothwad Tech / GothwadTech branding).

---

## 1. Identity & platform

### `accounts` — Bansify Accounts ★ spine

- **Stack:** vanilla HTML/CSS/JS (Cloudflare Pages) + Cloudflare Worker + D1. Node 22+.
- **Live:** `accounts.bansify.com` (widget: `/widget/account-menu.js`).
- **What:** Central identity for the whole ecosystem — native password auth,
  passwordless Google onboarding (one Google → up to 3 accounts, explicit link/unlink),
  optional authenticator MFA, recovery codes, passkeys. Six HttpOnly parent-domain
  account slots (`/u/0..5`). Username-only primary identities (3–24 lowercase alnum).
  OAuth 2.0 + S256 PKCE provider. Device revocation, export, account deletion.
- **D1 `accounts`** — users, sessions, OAuth clients table **`ecosystem_apps`**
  (migration `0017_browser_first_party.sql` registers first-party clients).
- **Key endpoints (app-facing):**
  - `GET /api/auth/me` — cookie session → authenticated + six slots
  - `GET /api/oauth/userinfo` — Bearer token verification (every worker calls this)
  - `POST /api/oauth/authorize`, `POST /api/oauth/token`, `POST /api/oauth/revoke`
  - `POST /api/mobile/auth/*` — native sign-in sheet (identifier, password, 2FA, signup,
    reset) used by Mail Android with **no browser installed**
  - `GET /api/auth/accounts` — direct identity fallback
- **Native Android:**
  - Peer silent SSO via Binder IPC `issue_peer_code` → one-time PKCE code (Mail, …).
  - Scoped Android Accounts APIs + atomic native revocation
    (see repo `docs/NATIVE_ACCOUNTS.md`).
- **Remember:**
  - No session/OAuth credentials in browser storage; secrets server-side only.
  - Google sign-in merged in PR #26; owner-confirmed, but source ≠ production deploy.
  - Local dev: `npm ci && npm run build && npm test && npm start` (port 3000);
    `npm run preview:ui` (port 3002) is a **simulated** backend for visual review only.
  - Migration 14 required for native/OAuth features; older schemas return
    `migration_required`.
  - Turnstile keys required for configured interactive verification.
  - Shared account menu is the only account UI any web product draws.

### `pay` — Bansify Pay

- **Stack:** Cloudflare Worker + D1 + Pages front end. TypeScript.
- **Live:** `pay.bansify.com` (Worker route `pay.bansify.com/api/*`).
- **D1 `payments`** — `83e2f480-33a9-4e76-825f-9f6096c1dd1c`; tables: products, prices,
  customers, subscriptions, payments, invoices, entitlements, webhook_events, audit_log.
- **What:** One billing service for the ecosystem. Products grant **entitlement keys**
  other services read:
  | Product | Key | Value |
  |---|---|---|
  | Bansify Plus | `bansify.plus` | `true` |
  | Verified badge | `accounts.verified_badge` | `true` |
  | Drive +100 GB | `drive.storage.extra_gb` | `100` |
- **API:** `GET /api/v1/products`, `GET /api/v1/entitlements/:userId`
  (service-to-service, `x-internal-token`), `GET /api/v1/me/entitlements`,
  `POST /api/v1/checkout`, `POST /api/v1/mock/pay`.
- **Remember:** money is integer paise; no card data stored. Provider = `mock` now,
  `razorpay` when keys installed. Consumers cache entitlements ≤60 s. Phase 2 = hosted
  checkout + webhooks (`payment.captured`, …).

### `design` — Bansify Design

- **Stack:** plain HTML + Tailwind build (`shared/tailwind.config.js` is the single
  token source). No build step to browse.
- **What:** Universal design system for Browser, Accounts, Drive, Mail, Notes, Pay.
  35 live screens, each a self-contained HTML file. Gallery: `index.html`.
- **Remember:** `design-system/bansify-design-system.md` is the source of truth;
  `tokens.json` / `tokens.css` are generated from it. Rebuild CSS with
  `npm run build:css`.

### `icons` — official icon library

- **What:** Android adaptive icon sets (background, foreground, monochrome) at every
  density + Play Store 512, plus web assets (favicon, maskable 192/512,
  apple-touch-icon) for Accounts, Mail, AI, Files. Drop-in `res/` folders.

### `bansifywrap` — TWA wrapper library

- **Stack:** Kotlin Android library (`com.bansify.wrap`), published via JitPack.
- **What:** Drop-in replacement for Bubblewrap-generated TWA projects. A wrapper app
  carries only package name, launch URL, icons and strings. Real branded splash View,
  one place for edge-to-edge insets / version gate / fallback.
- **Remember:** `tools/assetlinks.mjs` generates assetlinks; `tools/doctor.mjs`
  verifies a live origin. Reusable TWA release workflow in `.github`.

---

## 2. Communication

### `mail` — Bansify Mail (web + worker) ★

- **Stack:** React + Vite + Tailwind PWA (`src/`) + Cloudflare Worker (`worker/`) + D1.
- **Live:** `mail.bansify.com`; Worker serves `/api/*` + inbound Email handler.
- **D1 `mail`** — message bodies gzip-compressed (~250k emails / 500 MB free DB).
- **What:** Free webmail for `username@yourdomain`. Sign in with Bansify Accounts;
  address derived from username. Folders: Inbox, Starred, Sent, Drafts, Trash.
  Up to 6 accounts per browser (`/u/0/`…), shared account menu from Accounts.
- **Outbound:** pluggable provider in `worker/src/send/` — Resend default, Cloudflare
  Email Sending optional. Secrets: `ACCOUNTS_INTERNAL_TOKEN`, `RESEND_API_KEY`.
- **Retention:** per user — latest 500 (default) / 1,500 / Store All (50 MB fair use).
  Starred + drafts never auto-deleted; Trash empties after 30 days.
- **Startup rule:** `GET /api/session?meta=0` is identity-only (one Accounts call, no
  D1); counts/quota load later via `/api/session/meta`.
- **Remember:**
  - Config source of truth: `worker/wrangler.toml` (`APP_DOMAIN`, `AUTH_HUB_URL`,
    `AUTH_SIGNIN_URL`, `MAIL_URL`, `DAILY_SEND_LIMIT`, `MAX_INBOUND_BYTES`).
  - Local: `npm run preview:api` (Worker + real SQLite, port 8787) + `npm run dev`
    (Vite 3000, proxies `/api`).
  - Test matrix is large: worker, d1, auth, startup, routing, assets, widget,
    language (English-only hygiene), config, ui.
  - No demo data — mailbox ownership from verified Accounts session.

### `mailapp` — Bansify Mail (Android)

- **Stack:** Kotlin, Jetpack Compose, Material 3. Android 8.0+.
- **What:** Native mail client. **No demo data** — every message from Accounts OAuth +
  Mail Worker REST API.
- **Sign-in highlights:**
  - Native Compose sheet → `POST https://accounts.bansify.com/api/mobile/auth/*`
    (works with **zero browser** on device).
  - **Zero-browser silent SSO:** if `com.bansify.accounts` (or verified sibling) is
    signed in, request one-time PKCE code over Binder IPC (`issue_peer_code`), redeem
    via `/api/oauth/token`, auto-sign-in at startup. Copies **every** peer account.
  - Secondary: OAuth + PKCE in Custom Tabs (`S256`, 10-minute login window).
  - MFA `202 mfa_required` → 6-digit authenticator **or** recovery code.
- **Remember:** multi-account keyed by immutable `userId` (`sub`), stored in
  Android Keystore-backed AEAD file; single-flight token refresh <60 s left.

### `meet` — Gothwad Meet

- **Stack:** static SPA on Cloudflare Pages, WebRTC + PeerJS. Zero backend/database.
- **What:** Google Meet-style conferencing: green room, screen share, in-meeting chat,
  host controls, whiteboard, background blur, live captions, emoji reactions,
  tiled/spotlight/sidebar layouts, active-speaker detection.
- **Remember:** dark `#212121` / light theme; `public/_redirects` for SPA routing.

### `indogram` — Telegram Web A (fork)

- **Stack:** TypeScript, Teact framework, custom GramJS (MTProto). WebSockets, Workers,
  WASM, PWA. Won Telegram Lightweight Client Contest 🥇.
- **Live:** `indogram.gothwadtech.com`.
- **Remember:** needs `API_ID` / `API_HASH` from my.telegram.org in `.env`. Upstream
  is web.telegram.org/a; this fork is branded/hosted for the ecosystem.

### `indogramapp` — IndoGram (Android)

- **Stack:** Kotlin, Compose, Material 3, Room, FCM. Apache 2.0. MVVM + Clean.
- **What:** WebView shell around `indogram.gothwadtech.com` with native powers:
  bidirectional `AndroidBridge` JS interface, WebRTC call permissions, GitHub in-app
  auto-updates, push notifications.
- **Remember:** loads the web client; not a pure-native Telegram implementation.

---

## 3. Storage & files

### `drive` — Gothwad Drive v4 ★

- **Stack:** React SPA (`src/`, components ≤500 lines) + Cloudflare Worker
  (`worker/`) + D1 (`sql/01_drive_schema.sql`) + `@mtcute/web` (MTProto).
- **Live:** `drive.bansify.com` (route `drive.bansify.com/api/*`).
- **What:** "Unlimited zero-cost" cloud storage: **file bytes stream browser ↔ Telegram
  datacenters** over WebSocket MTProto (20 MB chunks). Worker + D1 only hold edge state:
  silent `.bansify.com` SSO, AES-256-GCM encrypted MTProto **session vaults**
  (HKDF-SHA256 versioned), cached folder trees, short share links `/s/:shareId`.
- **D1 schema:** `system_keys`, `drive_vaults`, `drive_shares`.
- **Remember:**
  - Runtime Telegram sessions live in `MemoryStorage`; legacy `localStorage` sessions
    scrubbed only after `PUT /api/drive/vault` succeeds.
  - IndexedDB folder cache `GothwadDriveDB` isolated by
    `${gothwadUserId}:${tgUserId}:${chatId}:${topicId}`; `X-Gothwad-Expect-User`
    verified on vault mutations (`409 account_mismatch`).
  - Local disconnect ≠ remote vault unlink (`DELETE /api/drive/vault` is explicit).
  - Tests: `npm test` → static/SQL/crypto/lifecycle + behavioural suite.
  - Worker files: `index.ts` (router), `auth.ts`, `crypto.ts`, `vault.ts`,
    `shares.ts`, `schema.ts` (cold-start idempotent ensureSchema).

### `files` — Bansify Files (Android)

- **Stack:** Kotlin, Compose, Material 3. `com.bansify.files`, minSdk 24, target 36.
- **What:** File manager — browse, clean (large/duplicate/junk), tools, collections,
  preview (image/text/media). Signed with the same Bansify Account as Mail/Drive.
- **Releases:** `BansifyFiles-v<version>-Release.apk` + `SHA256SUMS.txt`;
  Play build `…-PlayStore.aab`.

### `filesweb` — Bansify Files (web)

- **Live:** `files.bansify.com`. Browser surface for Files without installing the app.
  (README is a stub; purpose from org description.)

### `photosapp` — Bansify Photos

- **Stack:** (README stub only — `# Photosapp`).
- **What (from org description):** gallery app — keep, browse, back up photos/videos
  with the same Bansify Account. **Early stage.**

---

## 4. Browsing & desktop

### `browser` — Bansify Browser ★ (this repository)

- **Stack:** Kotlin 2.4, Jetpack Compose, single-module, minSdk 24 / target 36.
- **Live app:** `browser.bansify.com` (site), releases on GitHub, Zapstore/Obtainium/
  JioStore listings. Package `com.bansify.browser`.
- **What:** Privacy-first Android browser — Chrome-style UI, tabs + tab groups,
  host-list ad blocker, reading mode, bookmarks/history/downloads (Room),
  password vault (Keystore AES-GCM), reading list, ML Kit QR + on-device translation,
  OAuth sign-in + sync of bookmarks/tabs/credentials (**never history**).
- **Backend:** Worker `browser` → `https://api.browser.bansify.com` (source lives in
  **`Bansify/browserweb` → `worker/`**, NOT this repo). D1 `browser`
  `9fdaa39c-e02b-4987-95b8-4be8d68b2e32`.
- **Remember:**
  - AGENTS.md is binding: identity fixed, no workflow edits without permission,
    real Room migrations, secrets never committed, UA/cookie/viewport bot-verification
    rules, ad blocker never blocks main frame, **history never synced**.
  - OAuth client_id `browser`; redirect `com.bansify.browser:/oauth/callback`
    (**single slash, no authority** — intent filter must use `scheme` + `pathPrefix`).
  - Deploy workers only through GitHub (Workers Builds on `browserweb`), never API/
    dashboard (AGENTS.md rule 1).
  - Full local docs: [ARCHITECTURE.md](ARCHITECTURE.md), [BUILD.md](BUILD.md),
    [INFRASTRUCTURE.md](INFRASTRUCTURE.md), [TESTING.md](TESTING.md).

### `browserweb` — Browser site + sync worker source

- **Stack:** React + Vite SPA; `worker/` = sync API source for Cloudflare Workers Builds.
- **Live:** `browser.bansify.com` (Pages project `browserweb`).
- **What:** Marketing/download site that reads the **latest GitHub release** of
  `Bansify/browser` at load time (APK, .deb, .tar.gz, Windows/macOS zips) — never stale.
  FAQPage JSON-LD, sitemap, PWA manifest.
- **Remember:**
  - **This repo holds the `browser` worker source** (`worker/`) — the sync API.
  - Never create a second worker named `browserweb` (it once overwrote the sync API).
  - Deploy: `npm run build && npx wrangler pages deploy dist --project-name=browserweb`;
    worker deploys via Workers Builds on push to this repo.
  - Verify sync: `curl https://api.browser.bansify.com/health`.

### `computer` — Bansify Computer

- **Stack:** Kotlin, native Android Views (not Compose). `com.bansify.computer`.
- **What:** Windows 11-style **desktop launcher for Android TV / set-top boxes** —
  app grid, start menu, taskbar, notifications, search, floating windows (File Manager,
  Browser, Store). Set as default Home launcher.
- **Remember:** **keyboard + mouse strictly required** — no D-pad/remote support for
  desktop window management. Accessibility Service enables global F2–F12 shortcuts and
  hardware volume keys. ADB: `adb shell cmd package set-home-activity
  com.bansify.computer/.MainActivity`.

### `launcher` — Bansify Launcher

- **Stack:** Kotlin, native Views + ViewBinding + RecyclerView. minSdk 21, target 34.
  Apache 2.0.
- **What:** Ultra-fast Android TV launcher — D-pad focus, leanback cards, 5 gradient
  wallpapers + custom via SAF, scrim modes, fuzzy search, voice search
  (`RecognizerIntent`), background-media awareness.

### `remotedesk` — Gothwad Remote Desktop

- **Stack:** static SPA, Cloudflare Pages, **zero D1**. PeerJS WebRTC + STUN/TURN.
- **Live:** `remotedesktop.gothwadtech.com`.
- **What:** Chrome Remote Desktop clone — connect to Windows 11 in one tap. Remote
  Access / Remote Support / PowerShell setup. Native `GothwadRemoteHostSetup.exe`
  installer, 6-digit PIN (HMAC-SHA256 challenge-response, raw PIN never on network),
  mobile keyboard/touch, file transfer, admin PowerShell, live task manager,
  optional Hyper-V background VM (≤4 GB RAM, 60% CPU).
- **Remember:** deterministic PeerJS ids `grd-<username>-slot-1..6`; SSO via
  `.gothwadtech.com` cookies → `api.gothwadtech.com/api/auth/me`.

---

## 5. Apps & content

### `store` — Bansify Store platform ★

- **Stack:** one codebase, four web surfaces (`src/`) + Cloudflare Worker API
  (`worker/`) + D1 + Edge Cache.
- **Live:**
  | Surface | Host |
  |---|---|
  | Public store | `store.bansify.com` |
  | Developer console | `storeconsole.bansify.com` |
  | Admin moderation | `storeadmin.bansify.com` |
  | Landing (APK) | `store.bansify.com` |
- **What:** Android app/game store for India — F-Droid open-source catalogue merged
  with first-party Bansify apps, reviews, library, wishlist, direct APK downloads.
  Free developer registration, APK upload → GitHub Releases with auto-manifest
  inspection, WebP image uploads to D1+Edge Cache.
- **Remember:**
  - Brand/domain never hardcoded in components — `shared/brand.ts` +
    `VITE_APP_NAME` / `APP_DOMAIN` env overrides.
  - Fast identity startup: catalog and identity load **independently**; transient
    failures → `unavailable` + retry, never fake "signed out".
  - Universal account menu (`window.GothwadAccountMenu`) from Accounts widget.
  - Local: `npm run dev` (`?mode=store|console|admin|storeapp`), worker on 8787.
  - Docs: `docs/SETUP.md`, `docs/KIWI_MIGRATION.md`, `docs/DEVELOPER_GUIDE.md`,
    `sql/README.md`, `PLAN.md`, `TASK.md`, `HANDOVER.md`.

### `storeapp` — Bansify Store (Android)

- **Stack:** Kotlin, Compose. Application id `com.bansify.store` (replaces old Kiwi
  ids — separate app, no automatic data migration).
- **What:** Native store client — tabs Home | Apps | Bansify | Games | Profile.
  Merges Worker catalogue + F-Droid index (Gothwad listings win conflicts; F-Droid
  cache 6 h). Foreground download/install with resume, publisher checksums, four
  installer back-ends (PackageInstaller, APK intent, Shizuku/Sui, root `pm install`).
  Reviews, ratings, permissions, min-Android checks. **No demo fallback.**
- **OAuth:** client `bansify-store`, redirect `bansifystore://oauth/callback`
  (legacy `kiwistore://` still accepted). Wishlist/library/reviews live in Worker D1.

### `storefiles` — Store release assets

- **What:** signed APKs, store metadata, icons, bundles served to store web surfaces.
  Kept out of app source so downloads stay small/cache-friendly. (README stub.)

### `tubeapp` — PlusTube (Gothwad Tube)

- **Stack:** Kotlin, Jetpack Compose, Material 3, ExoPlayer/Media3. GPL-3.0.
  minSdk 26 (Android 8.0+).
- **Live site:** `tubeapp.gothwadtech.com`; releases on GitHub (nightly tag too).
- **What:** Privacy YouTube / YT Music client. **PlusTube Neuro** — on-device
  recommendation engine (no server, no account, no telemetry). SponsorBlock, DeArrow,
  Return-YouTube-Dislike, background play, PiP, casting, chapters, gestures,
  subtitles, downloads (VP9/AV1), music queue + lyrics. Formerly the open-source
  *Flow* client, continued under Gothwad/Bansify.

### `ai` — Bansify AI (web + one Worker) ★

- **Stack:** React 19 + Vite 6 + Tailwind 4 (`apps/web`) + one Cloudflare Worker
  (`worker/`). TypeScript.
- **Live:** `ai.bansify.com`.
- **Architecture:** Web **and** Android (`aiapp`) share **one Worker API**:
  ```text
  apps/web (static)  ─┐
                      ├→ worker/  ├── D1: users, providers, models, cache, usage,
  Android (Compose)  ─┘           │         feedback, user_memory
                                  ├── KV: answer cache (24 h) + rate limits
                                  └── Bansify Accounts (session JWT)
  ```
- **Providers:** Sarvam first, fallbacks OpenRouter / Groq / Gemini.
- **Free-tier reality:** ~2,500–3,000 req/day total → ~200–400 DAU.
- **Remember:** D1 chat history + per-user memory live on the **account**, not device.

### `aiapp` — Bansify AI (Android)

- **Stack:** Kotlin, Compose, Material 3. Shared `accountsapp` SDK, PKCE via Custom
  Tabs.
- **What:** Calm, roomy AI chat with Hinglish-flavoured UX. Chat is **live** — streams
  from `https://ai.bansify.com/api` (Sarvam → OpenRouter/Groq/Gemini). Same account as
  web; history in Worker D1.
- **Remember:** Studio / Workspace / model catalog intentionally "Coming soon" stubs —
  not mock screens. Structure: `core/`, `data/`, `feature/`, `nav/`, `state/`.

### `notes` — Bansify Notes ★

- **Stack:** React 19 + TypeScript + Vite 8 + Tailwind 4; Worker (D1-native) + Pages.
- **Live:** Pages `bansifynotes` → `notes.bansify.com`; Worker `notes` →
  `api.notes.bansify.com`. D1 `notes` (tables `notes`, `notes_settings`, legacy
  `vaults`).
- **What:** Pastel Bento notes — checklists, specs, voice notes. Local-first vault in
  `localStorage` (`bansify_notes_vault_v1`); full offline; sync when signed in.
  OAuth client `gothwad-notes`, scopes `profile email notes offline_access`.
- **Sync (Browser rules):** push full state `POST /api/sync/push` → pull
  `GET /api/sync/pull?since=cursor` → per-note last-write-wins on `updated_at`;
  tombstones; two-stage Trash with 7/30/90-day retention; demo seeds never upload.
- **Auth (Mail rules):** cookie path via `/api/session` → Accounts `api.bansify.com`;
  bearer path via `/oauth/userinfo` requiring `client_id` + `notes` scope (wrong app →
  **403**, never a session). **401 = signed out only**; all other failures → 503+code.
  Per-tab `X-Gothwad-Authuser` / `X-Bansify-Authuser` (0–5, a–f, or username).
  KV verification cache 60 s. Session rotation copied back to browser.
- **Remember:** identity-first boot `GET /api/session?meta=0` then deferred
  `/api/session/meta` — never block first paint (same as Mail). English-only hygiene
  test in CI.

### `gitplus` — GitPlus

- **Stack:** React, TypeScript, Vite, Tailwind. Cloudflare **Pages + Pages Functions**
  (no D1).
- **What:** Mobile-first GitHub workspace — repos, file edit, issues/PRs, Actions,
  releases, ZIP compare/upload.
- **Remember — two separate connections:**
  1. Sign in with Gothwad/Bansify Accounts (cookie verified by Pages Function).
  2. Connect GitHub separately (OAuth App or PAT) — bound to verified user id, **tab
     session only**, no cross-device token sync.
  - Silent SSO needs first-party HTTPS custom domain (proposed
    `gitplus.gothwadtech.com`); `pages.dev` / localhost / Arena previews cannot
    receive `.gothwadtech.com` cookies and show a setup message on purpose.
  - Needs runtime `GITHUB_CLIENT_ID` / encrypted `GITHUB_CLIENT_SECRET` for OAuth;
    PAT works without them.

---

## 6. Docs, meta & tools

### `docs` — developer documentation portal

- **Stack:** React 19, Vite, TypeScript, MDX, CSS. Node 22.13+.
- **What:** Source-based portal for the whole ecosystem — 12 product guides / 21 MDX
  pages: Accounts OAuth+PKCE deploy, Mail setup + REST, PlusTube web, Meet, GrixChat,
  etc. Ctrl+K full-text local search (no external service), category filters,
  public-repo inventory, light/dark, anchors, copyable code, content-integrity +
  Playwright tests + GitHub Actions.
- **Remember:** coverage is explicitly curated, not "everything documented" — see
  `SOURCES.md`. Client-rendered SPA; `public/_redirects` + `_headers`. No Worker/DB/
  secrets needed. Dev listens on `0.0.0.0` (e2b preview OK).

### `bansify` — official website

- **Stack:** React, Vite, TypeScript. Live: `bansify.com`.
- **Routes:** `/` home+shortcuts, `/ecosystem` full directory, `/products` flagships,
  `/solutions` (school ERP, POS, billing, enterprise), `/docs` (mirrors docs portal),
  `/company`, `/contact`. Brand: zinc + `#0494f4`, light/dark.

### `bansify.github.io` — GitHub Pages landing

- **What:** plain HTML/CSS zero-build pointer to bansify.com, ecosystem directory,
  docs and sources. Deploy anywhere.

### `leadership` — leadership.bansify.com

- **Stack:** static HTML + CSS. Five routes: `/` overview, `/founder/` Pawan Kumar
  Meena (Founder & CTO), `/cofounder/` Vishnu Meena (COO), `/ceo/` Krishna Namdev,
  `/cmo/` Gaurav, `/engineering/` Yuvkesh Meena (Founding Engineer).
- **Rules:** not a registered company (footer says so); no photos/analytics/cookies/
  contact form; no `@bansify.com` mail (zone has no MX); `/engineering/` is
  `noindex, follow` and out of sitemap but not robots-disallowed.

### `iconmaker` — Gothwad Icon Maker

- **Stack:** React + TypeScript + Vite + Tailwind, Gemini-powered assistant,
  Cloudflare Pages. (README still the AI Studio template — purpose from description.)
- **What:** describe/upload icon → pick shape → export Android adaptive icons,
  launcher PNGs, favicons, store-ready sizes.

### `keystore` — Gothwad Keystore & Secrets Generator

- **Stack:** same AI Studio / Pages pattern as iconmaker.
- **What:** browser tool producing Android signing keystore + secret values a Bansify
  release needs, **without keeping them inside a repository**.

---

## Cross-cutting contracts (never break)

| Contract | Applies to | Detail |
|---|---|---|
| One identity | all apps | OAuth + PKCE against `accounts` only; no app-local passwords |
| 6 account slots | web apps | `/u/0..5`, `?authuser=`, `X-Gothwad-Authuser` |
| Shared account menu | web apps | `accounts.bansify.com/widget/account-menu.js` only |
| Entitlements | Pay ↔ consumers | `GET /api/v1/entitlements/:userId` + `x-internal-token`, cache ≤60 s |
| 401 semantics | all workers | 401 = signed out only; else 503 + code |
| No history sync | Browser (+ stance elsewhere) | AGENTS.md rule 9 |
| Workers deploy via GitHub | all worker repos | never API/wrangler-from-laptop/dashboard |
| Secrets out of git | all repos | GitHub Secrets / Cloudflare bindings / `.env` ignored |
| Brand tokens | all UI | `Bansify/design` tokens; blue `#0494F4`; dark `#212121` |

---

## Maintenance

Update **[ECOSYSTEM.md](ECOSYSTEM.md) and this file together** when a repo, domain,
worker, D1 database or OAuth client changes. Never write secrets, tokens, passwords or
private URLs here — names and public endpoints only.
