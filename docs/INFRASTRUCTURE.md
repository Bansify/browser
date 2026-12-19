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
| Worker | **`browser`** | **Browser sync, backup & anonymous community reports API**. D1 binding `DB`. Custom domain **`api.browser.bansify.com`** |
| Pages | `browserweb` | Static site for **browser.bansify.com** including `/reports` Bug & Feature portal (source: `Bansify/browser` → `web/`) |
| D1 | `browser` | Sync tables, chunked backups, and anonymous `community_reports` table |
| D1 | `accounts` | Accounts + `ecosystem_apps` (the OAuth client registry) |

### D1 `browser`

`9fdaa39c-e02b-4987-95b8-4be8d68b2e32`

```
users              id, email, created_at
devices            id, user_id, name, platform, last_seen
bookmarks          id (<user_id>:<id>), user_id, url, title, folder, sort_order, updated_at, deleted
shortcut_entries   id (<user_id>:<id>), user_id, url, title, accent_color, position, updated_at, deleted
tab_sessions       id (<user_id>:<device_id>:<id>), user_id, device_id, url, title, position, updated_at, deleted
autofill_entries   id (<user_id>:<id>), user_id, label, value_cipher, iv, kind, updated_at, deleted
credentials        id (<user_id>:<id>), user_id, origin, username, password_cipher, iv, updated_at, deleted
backup_meta        user_id, kind, version, chunks, bytes, updated_at
backups            user_id, kind, chunk_index, data
community_reports  id, kind, category, title, description, status, source, app_version, engine_variant, active_engine, android_version, upvotes, created_at
```

No history table, by design: history never leaves the device. All sync `ON CONFLICT(id)` upserts
enforce `WHERE user_id = excluded.user_id` and prefix IDs with `<user_id>:` so accounts can never
collide or overwrite each other's rows. `shortcut_entries` and `autofill_entries` (plus composite
`(user_id, updated_at)` indexes across all five sync tables) are defined in
`server/migrations/0004_shortcuts_and_autofill.sql` and auto-bootstrapped via `server/src/schema.js`.
`autofill_entries` stores strictly E2E-encrypted payloads (`value_cipher`, `iv`, generic non-PII
`label`). `community_reports` is defined in
`server/migrations/0002_community_reports.sql` (and auto-bootstrapped with `CREATE TABLE IF NOT EXISTS`
on first hit) and stores strictly anonymous bug reports & feature requests with no account ID, email,
or raw IP address.

### Worker `browser` — sync, backup & community reports API

Base URL: **`https://api.browser.bansify.com`** (Workers custom domain; the
`browser.bansify.workers.dev` host still answers but is not used by the app)

| Endpoint | Auth | Purpose |
|---|---|---|
| `GET /health` | none | `{ok:true}` deploy check (public CORS) |
| `GET /v1/reports` | none | Public categorized listing of anonymous bug reports & feature requests (`?kind=`, `?category=`, `?status=`, `?q=`, `?sort=newest\|top`, `?limit=`, `?offset=`) + live counts |
| `POST /v1/reports` | none | Anonymous bug report / feature request submission (strict allowlist validation, 8 req/10 min per IP hash, duplicate guard) |
| `POST /v1/reports/:id/upvote` | none | Anonymous community upvote increment (rate-limited per IP hash) |
| `GET /v1/me` | Bearer | user + device list + backup metadata |
| `POST /v1/sync/push` | Bearer | user-scoped upsert of bookmarks (max 500) / shortcuts (max 500) / tabs (max 200) / E2E-encrypted autofill (max 500) / E2E-encrypted credentials (max 500) |
| `GET /v1/sync/pull?since=<ms>` | Bearer | changes since a cursor (bookmarks, shortcuts, tabs, autofill, credentials, devices) |
| `GET /v1/backup` | Bearer | list backup kinds (`settings`, `bookmarks`, `tabs`, `shortcuts`, plus profile-scoped `settings__<profile>` / `shortcuts__<profile>`) |
| `GET/PUT/DELETE /v1/backup/<kind>` | Bearer | atomic chunked E2E-encrypted snapshot storage in a single D1 batch (used for profile-scoped settings sync and legacy shortcut migration) |

Every authenticated request verifies the bearer token against
`https://accounts.bansify.com/api/oauth/userinfo` (cached for 15s in isolate memory keyed by
SHA-256 token digest, with a `User-Agent` header and 8s `AbortController` timeout; returns HTTP
`503 auth_service_unavailable` on upstream outage/network errors instead of falsely returning
`401 unauthorized`), ensures the sync/backup D1 tables and lookup indexes exist via
`CREATE TABLE IF NOT EXISTS` (`server/src/schema.js`, matching `server/migrations/0003_sync_schema.sql`),
chunks `/v1/sync/push` D1 batches in groups of 80 statements, batches `/v1/sync/pull` queries,
verifies backup chunk completeness on `GET`, wraps all routes in clean JSON error handling
with `X-Content-Type-Options: nosniff` and `Cache-Control: no-store`, enforces per-user isolate
rate limiting (60 req/min), validates payload sizes, and restricts CORS to official Bansify origins
(`browser.bansify.com`, `accounts.bansify.com`, `bansify.com`, `www.bansify.com`). Worker source
is split across `server/worker.js` (router) and `server/src/{config,http,rateLimit,auth,schema,sync,backup,reports}.js`.
Public `/v1/reports` routes enforce pre-auth and IP-hashed rate limits, payload size caps (8 KB),
strict field allowlists, and parameterized D1 statements. Bindings: `DB` →
D1 `browser` (optional `ACCOUNTS` Service Binding → Worker `accounts` is supported by
`server/src/auth.js` for zero-latency token checks). Compatibility date `2026-11-01`,
compatibility flags `["global_fetch_strictly_public"]` (required so same-zone `fetch()`
from `browser` to `accounts.bansify.com` does not fail with Cloudflare Error 1042).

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
3. **The consent page ends on a custom scheme**, which the browser engine cannot render as
   an HTTP document. The app must intercept and close the consent tab itself once the callback lands.
4. **Workers Builds watches this repo's `server/` folder.** The worker source used to live
   in the separate `Bansify/browserweb` repository; it now lives in `Bansify/browser` →
   `server/`, and the Builds project's root directory is `server`. A Builds check pointed
   anywhere else fails with `Could not find wrangler.toml` (see AGENTS.md rule 1).
5. **Same-zone Worker-to-Worker `fetch()` (Cloudflare Error 1042).** `browser` and `accounts`
   both live on `bansify.com`. Without `compatibility_flags = ["global_fetch_strictly_public"]`
   in `server/wrangler.toml` (or an `ACCOUNTS` Service Binding), calling
   `https://accounts.bansify.com/api/oauth/userinfo` fails inside the worker and makes **every**
   authenticated route return HTTP `503 auth_service_unavailable` before anything can be written
   to D1 `browser`. Verify after deploy with `curl -i -H "Authorization: Bearer invalid_test" https://api.browser.bansify.com/v1/me` (must return `401`, not `503`).

## Deploying the sync worker

**Deploy through GitHub only.** Worker source lives in this repo under `server/` and ships
with Cloudflare Workers Builds on push (AGENTS.md rule 1). Never
upload with the Cloudflare API, `wrangler deploy` from a laptop, or the dashboard — the
next automatic build silently overwrites a hand-uploaded script (that is how the sync API
was lost once already).

Verify any deploy with:

```bash
curl https://api.browser.bansify.com/health
```

The legacy `browser.bansify.workers.dev/health` host still answers but is not used by
the app.
