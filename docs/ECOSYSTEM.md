# Bansify Ecosystem — master map

One place that answers **"where does what live?"** for the whole Bansify organisation
([github.com/Bansify](https://github.com/Bansify)). Written so nothing has to be
rediscovered. Repo-by-repo detail is in [ECOSYSTEM_REPOS.md](ECOSYSTEM_REPOS.md); this
file is the map.

> **Bansify** is India's sovereign software collective: open source, no ads, made in
> India. One **Bansify Account** unlocks Mail, Drive, Notes, Store, Browser, AI and the
> rest. Legacy **Gothwad** / **GothwadTech** names still appear in older repos, domains
> and code comments — they are the same ecosystem.

---

## Start here — where is X?

| I need… | Go to |
|---|---|
| Sign-in / identity / OAuth for any app | `Bansify/accounts` → `accounts.bansify.com` |
| Every repo in one line | [ECOSYSTEM_REPOS.md](ECOSYSTEM_REPOS.md) |
| Browser app source (this repo) | repository root, [ARCHITECTURE.md](ARCHITECTURE.md) |
| Browser sync API + D1 schema | [INFRASTRUCTURE.md](INFRASTRUCTURE.md) |
| Browser marketing site + sync worker | `Bansify/browser` → `web/` → `browser.bansify.com` |
| Webmail + Mail worker | `Bansify/mail` → `mail.bansify.com` |
| Android mail client | `Bansify/mailapp` |
| Cloud storage on Telegram MTProto | `Bansify/drive` → `drive.bansify.com` |
| Notes (Bento workspace) | `Bansify/notes` → `notes.bansify.com` |
| App store (web + console + admin) | `Bansify/store` → `store.bansify.com` |
| Store Android client | `Bansify/storeapp` |
| Developer docs portal | `Bansify/docs` |
| Payments / entitlements (Plus tier) | `Bansify/pay` → `pay.bansify.com` |
| Design tokens, colours, screens | `Bansify/design` |
| Icons (adaptive + web) | `Bansify/icons` |
| Official website | `Bansify/bansify` → `bansify.com` |
| Leadership pages | `Bansify/leadership` → `leadership.bansify.com` |
| Build infra: Workers Builds, secrets | each repo's own CI; never deploy workers by hand (AGENTS.md rule 1) |

---

## Product categories

### Identity & platform (the spine)

| Product | Repo | Surface | Role |
|---|---|---|---|
| **Bansify Accounts** | `accounts` | `accounts.bansify.com` | Password + Google sign-in, MFA, passkeys, 6 account slots, OAuth 2.0 + PKCE provider. Everything else authenticates here. |
| **Bansify Pay** | `pay` | `pay.bansify.com` | Subscriptions and entitlement keys (`bansify.plus`, `accounts.verified_badge`, `drive.storage.extra_gb`). No product bills itself. |
| **Bansify Design** | `design` | — (repo) | One token source: colours, type, spacing, motion. 35 live HTML screens. |
| **Icons** | `icons` | — (repo) | Android adaptive icon sets + web favicons for every product. |
| **bansifywrap** | `bansifywrap` | — (library) | Drop-in Android library that replaces Bubblewrap TWA projects for wrapper apps. |

### Communication

| Product | Repo(s) | Surface | Notes |
|---|---|---|---|
| **Bansify Mail** | `mail` (web + worker), `mailapp` (Android) | `mail.bansify.com` | Own-domain webmail. React PWA + Cloudflare Worker + D1. Folders: Inbox, Starred, Sent, Drafts, Trash. |
| **Gothwad Meet** | `meet` | Meet on Cloudflare Pages | Zero-backend WebRTC video calls (PeerJS), green room, whiteboard, captions. |
| **Indogram** | `indogram` (Telegram Web A fork), `indogramapp` (Android) | `indogram.gothwadtech.com` | Open-source Telegram client. Web + Compose WebView shell with native bridge. |

### Storage & files

| Product | Repo(s) | Surface | Notes |
|---|---|---|---|
| **Gothwad Drive** | `drive` | `drive.bansify.com` | File bytes stream browser ↔ Telegram MTProto datacenters (`@mtcute/web`). Worker + D1 for SSO, AES-256-GCM session vaults, share links `/s/:id`. |
| **Bansify Files** | `files` (Android), `filesweb` (web) | `files.bansify.com` | Local file manager: browse, clean, tools, collections, preview. |

### Browsing & desktop

| Product | Repo(s) | Surface | Notes |
|---|---|---|---|
| **Bansify Browser** | `browser` (**this repo**: app, plus `web/` site and sync worker) | `browser.bansify.com` | Privacy-first Android browser. Sync worker: `api.browser.bansify.com`. |
| **Bansify Computer** | `computer` | Android TV launcher | Windows 11-style desktop for TVs/set-top boxes. Keyboard + mouse required. |
| **Bansify Launcher** | `launcher` | Android TV launcher | Lightweight Compose TV launcher, minSdk 21. |
| **Gothwad Remote Desktop** | `remotedesk` | `remotedesktop.gothwadtech.com` | WebRTC P2P remote desktop to Windows 11, Chrome Remote Desktop style. |

### Apps & content

| Product | Repo(s) | Surface | Notes |
|---|---|---|---|
| **Bansify Store** | `store` (platform), `storeapp` (Android), `storefiles` (assets) | `store.bansify.com`, `storeconsole.bansify.com`, `storeadmin.bansify.com` | 4 surfaces in one codebase: store, developer console, admin, landing. F-Droid catalogue + first-party apps. |
| **PlusTube** | `tubeapp` | `tubeapp.gothwadtech.com` | YouTube/YT Music client. On-device "Neuro" recommendations, SponsorBlock, DeArrow. |
| **Bansify AI** | `ai` (web + worker), `aiapp` (Android) | `ai.bansify.com` | One Worker API for both clients. Sarvam first, OpenRouter/Groq/Gemini fallbacks. D1 history + KV answer cache. |
| **Bansify Notes** | `notes` | `notes.bansify.com` | Pastel Bento notes. Local-first `localStorage` vault, per-note sync (Browser rules), two-stage Trash. |
| **Photos** | `photosapp` | — | Gallery/backup app (README stub — early stage). |
| **GitPlus** | `gitplus` | (Pages) | Mobile-first GitHub workspace PWA. Two connections: Bansify Accounts + separate GitHub OAuth/PAT. |

### Docs, meta & tools

| Product | Repo | Surface | Notes |
|---|---|---|---|
| **Developer docs portal** | `docs` | (Pages) | React 19 + MDX. 12 product guides, 21 MDX pages, Ctrl+K search. |
| **Official site** | `bansify` | `bansify.com` | Product directory, solutions, company, contact. |
| **GitHub Pages landing** | `bansify.github.io` | `bansify.github.io` | Zero-build pointer into the ecosystem. |
| **Leadership** | `leadership` | `leadership.bansify.com` | Five people, five roles, static HTML/CSS. |
| **Icon Maker** | `iconmaker` | (Pages) | Browser tool: generate Android adaptive icons + favicons. |
| **Keystore tool** | `keystore` | (Pages) | Browser tool: generate Android signing keystores/secrets. |

---

## Domain map (`*.bansify.com` unless noted)

| Host | Serves | Built from |
|---|---|---|
| `bansify.com` | Official website | `Bansify/bansify` (Pages) |
| `accounts.bansify.com` | Sign-in, OAuth, account menu widget | `Bansify/accounts` |
| `api.bansify.com` | Accounts API host used by some workers (`/api/auth/me`, `/oauth/userinfo`) | Accounts worker routes |
| `browser.bansify.com` | Browser download site | `Bansify/browser` → `web/` (Pages) |
| `api.browser.bansify.com` | Browser sync API | Worker `browser` (source: `Bansify/browser` → `web/worker/`) |
| `mail.bansify.com` | Webmail | `Bansify/mail` (Pages + Worker) |
| `drive.bansify.com` | Drive SPA + `/api/*` | `Bansify/drive` (Pages + Worker `drive`) |
| `notes.bansify.com` | Notes SPA | `Bansify/notes` (Pages `bansifynotes`) |
| `api.notes.bansify.com` | Notes REST API | Worker `notes` |
| `store.bansify.com` | Public store | `Bansify/store` |
| `storeconsole.bansify.com` | Developer console | `Bansify/store` |
| `storeadmin.bansify.com` | Admin moderation | `Bansify/store` |
| `pay.bansify.com` | Payments API + checkout | `Bansify/pay` (Worker `pay`) |
| `ai.bansify.com` | AI Studio web + Worker API | `Bansify/ai` |
| `leadership.bansify.com` | Leadership pages | `Bansify/leadership` |
| `files.bansify.com` | Files web | `Bansify/filesweb` |
| `indogram.gothwadtech.com` | Telegram Web A fork | `Bansify/indogram` |
| `remotedesktop.gothwadtech.com` | Remote desktop | `Bansify/remotedesk` |
| `tubeapp.gothwadtech.com` | PlusTube site | (Gothwad-era domain) |

Gothwad-era hosts (`*.gothwadtech.com`, `accounts.gothwadtech.com`) still appear in older
apps (GitPlus, Remote Desktop, Tube, Indogram). New first-party work targets
`*.bansify.com`.

---

## How sign-in works everywhere

```text
Any Bansify app
      │  OAuth 2.0 + PKCE (S256)  —— or cookie session for web apps
      ▼
accounts.bansify.com  (Worker `accounts` + D1 `accounts`)
      │  issues tokens / sets .bansify.com HttpOnly cookies
      ▼
App calls its own backend with Bearer token or forwarded cookies
      │
      ▼
Backend verifies at  GET https://accounts.bansify.com/api/oauth/userinfo
                     (or GET https://api.bansify.com/api/auth/me for cookie path)
```

Hard rules that apply to every product:

1. **First-party OAuth clients only** — registered in D1 `accounts` → `ecosystem_apps`.
2. **PKCE S256 mandatory** for native clients; no client secrets in APKs.
3. **Six account slots** (`/u/0` … `/u/5`, `?authuser=N`, `X-Gothwad-Authuser`) — one
   browser can hold six signed-in accounts, Gmail-style.
4. **Universal Account Menu** — web apps load
   `https://accounts.bansify.com/widget/account-menu.js`; they never draw their own
   account sheet.
5. **401 means only "signed out"** — every other Accounts failure is a 503 with its own
   code (no redirect loops).
6. **History is never synced** for Browser (AGENTS.md rule 9); the same privacy stance
   applies ecosystem-wide — no product ships a server-side browsing/history log.

### Known OAuth clients (partial — lives in D1 `ecosystem_apps`)

| client_id | App | Redirects / notes |
|---|---|---|
| `browser` | Bansify Browser | `https://browser.bansify.com/oauth/callback`, `com.bansify.browser:/oauth/callback` (single slash!) |
| `gothwad-notes` / `bansify-notes` | Notes | scope includes `notes` |
| `bansify-store` | Store Android | `bansifystore://oauth/callback` (legacy `kiwistore://` still accepted) |
| (AI, Mail, Drive, …) | see D1 `ecosystem_apps` | each app registers its own package/origin |

---

## Cloudflare footprint (high level)

| Kind | Examples |
|---|---|
| **Workers** | `accounts`, `browser` (sync), `mail`, `notes`, `drive`, `pay`, `ai`, `store` |
| **Databases (D1)** | `accounts`, `browser`, `mail`, `notes`, `payments`, `drive`, `store` — one database per product, never shared |
| **Pages** | `browserweb`, `bansify`, `docs`, `meet`, `drive`, `notes`, `store`, `pay`, `filesweb`, `leadership`, tools |
| **KV / R2** | AI answer cache (KV), Store static assets pattern |

Storage philosophy: **zero Supabase, zero paid vendor lock-in** — Cloudflare free tier +
D1 + Pages wherever possible. Drive is the exception that uses Telegram MTProto as the
storage plane (still zero-cost).

Per-product deploy details live in each repo's README and, for Browser, in
[INFRASTRUCTURE.md](INFRASTRUCTURE.md).

---

## Brand & naming

| Token | Value |
|---|---|
| Brand blue | `#0494F4` |
| Zinc / dark base | `#212121` (dark surfaces), white light mode |
| Typography | Plus Jakarta Sans + Inter (Notes mirrors Browser) |
| Icon style | White mark on brand blue, adaptive + monochrome layers |
| Licence (apps) | Mostly GPL-3.0 (Browser, Tube); some Apache-2.0 (Launcher, IndoGram) |
| Collective | Bansify — India's sovereign software collective |

Design source of truth: [`Bansify/design`](https://github.com/Bansify/design) —
`design-system/bansify-design-system.md`, `tokens.json`, `tokens.css`.

---

## People (from `Bansify/leadership`)

| Person | Role |
|---|---|
| Pawan Kumar Meena | Founder & CTO |
| Vishnu Meena | Co-founder & COO |
| Krishna Namdev | CEO & Founding Engineer |
| Gaurav | CMO |
| Yuvkesh Meena | Founding Engineer |

Bansify is **not a registered company** (stated on every leadership page).

---

## Maintenance rule for this file

When a repo, domain, worker, D1 database or OAuth client is added, renamed or removed,
update **this file and [ECOSYSTEM_REPOS.md](ECOSYSTEM_REPOS.md) in the same change** —
same discipline as [INFRASTRUCTURE.md](INFRASTRUCTURE.md) rule for Browser infra.
Never paste secrets here; refer to secret *names* only.
