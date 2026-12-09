# Infrastructure — what lives where

Written down because it has been forgotten twice. If something here is out of date, fix it
in the same PR that changes the infrastructure.

Scope: **this app's** Cloudflare footprint (sync worker, D1, OAuth client). The rest of
the Bansify org (Accounts, Mail, Drive, Notes, Store, Pay, …) is mapped in
[ECOSYSTEM.md](ECOSYSTEM.md) and [ECOSYSTEM_REPOS.md](ECOSYSTEM_REPOS.md).

## Cloudflare

Account: **The Bansify Org** (`53c7503cbecd6c548349980df2dc7b7f`)

| Thing | Name | Purpose |
|---|---|---|
| Worker | `accounts` | Bansify Accounts: sign-in, sessions, **OAuth 2.0 + PKCE provider** |
| Worker | **`browser`** | **Browser sync API** (bookmarks, tabs, credentials). D1 binding `DB`. Custom domain **`api.browser.bansify.com`** |
| Pages | `browserweb` | Static site for **browser.bansify.com** (source: `Bansify/browser` → `web/`) |
| D1 | `browser` | Sync tables for this app |
| D1 | `accounts` | Accounts + `ecosystem_apps` (the OAuth client registry) |

### D1 `browser`

`9fdaa39c-e02b-4987-95b8-4be8d68b2e32`

```
users          id, email, created_at
devices        id, user_id, name, platform, last_seen
bookmarks      id, user_id, url, title, folder, sort_order, updated_at, deleted
tab_sessions   id, user_id, device_id, url, title, position, updated_at, deleted
credentials    id, user_id, origin, username, password_cipher, iv, updated_at, deleted
```

No history table, by design: history never leaves the device.

### Worker `browser` — sync API

Base URL: **`https://api.browser.bansify.com`** (Workers custom domain; the
`browser.bansify.workers.dev` host still answers but is not used by the app)

| Endpoint | Auth | Purpose |
|---|---|---|
| `GET /health` | none | `{ok:true}` deploy check |
| `GET /v1/me` | Bearer | user + device list |
| `POST /v1/sync/push` | Bearer | upsert bookmarks / tabs / credentials |
| `GET /v1/sync/pull?since=<ms>` | Bearer | changes since a cursor |

Every request verifies the bearer token against
`https://accounts.bansify.com/api/oauth/userinfo`. Bindings: `DB` → D1 `browser`.
Compatibility date `2026-11-01`.

## OAuth client

Registered in D1 `accounts` → `ecosystem_apps` (migration `0017_browser_first_party.sql`):

| Field | Value |
|---|---|
| client_id | `browser` |
| android_package | `com.bansify.browser` |
| redirect_uris | `https://browser.bansify.com/oauth/callback`, `com.bansify.browser:/oauth/callback` |
| allowed_scopes | `profile`, `email`, `offline_access` |
| PKCE | S256 mandatory |

App side: `data/BansifyOAuth.kt` (endpoints, PKCE) and `data/RealBansifyAccountProvider.kt`
(token storage).

## Traps that already bit us

1. **Do not create a `browserweb` worker.** The sync API is the **`browser`** worker. A
   second worker by that name was created once and silently replaced the sync API with an
   empty script.
2. **The redirect has no authority.** `com.bansify.browser:/oauth/callback` — single slash.
   An intent filter with `android:host` will never match it; use `scheme` + `pathPrefix`.
3. **The consent page ends on a custom scheme**, which a WebView cannot load. The app must
   close the consent tab itself once the callback lands.
4. **Workers Builds must watch this repo's `web/worker/` folder.** The worker source used
   to live in the separate `Bansify/browserweb` repository; it now lives in
   `Bansify/browser` → `web/worker/`, and the Builds project's root directory must be
   `web/worker`. A Builds check pointed anywhere else fails with
   `Could not find wrangler.toml` (see AGENTS.md rule 1).

## Deploying the sync worker

**Deploy through GitHub only.** Worker source lives in this repo under `web/worker/` and
ships with Cloudflare Workers Builds on push (AGENTS.md rule 1). Never
upload with the Cloudflare API, `wrangler deploy` from a laptop, or the dashboard — the
next automatic build silently overwrites a hand-uploaded script (that is how the sync API
was lost once already).

Verify any deploy with:

```bash
curl https://api.browser.bansify.com/health
```

The legacy `browser.bansify.workers.dev/health` host still answers but is not used by
the app.
