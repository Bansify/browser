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
community_reports  id, kind, category, title, description, status, source, app_version, engine_variant, active_engine, android_version, upvotes, created_at, reporter_user_id, reporter_token_hash, resolution_note, fixed_in_version, comment_count, updated_at
report_comments    id, report_id, author_role, author_label, author_user_id, body, is_internal, created_at
report_notifications id, report_id, recipient_user_id, recipient_token_hash, event_type, title, message, new_status, fixed_in_version, is_read, created_at
report_audit_log   id, report_id, actor_user_id, action, old_value, new_value, created_at
sync_key_vault     user_id, wrapped_key, salt, iv, verifier_hash, version, kdf_algo, kdf_iterations, verifier_version, failed_attempts, max_attempts, locked_until, permanently_locked, updated_at
sync_key_audit_log id, user_id, action, ip_hash, created_at
```

No history table, by design: history never leaves the device. All sync `ON CONFLICT(id)` upserts
enforce `WHERE user_id = excluded.user_id` and prefix IDs with `<user_id>:` so accounts can never
collide or overwrite each other's rows. `shortcut_entries` and `autofill_entries` (plus composite
`(user_id, updated_at)` indexes across all five sync tables) are defined in
`server/migrations/0004_shortcuts_and_autofill.sql` and auto-bootstrapped via `server/src/schema.js`.
`autofill_entries` stores strictly E2E-encrypted payloads (`value_cipher`, `iv`, generic non-PII
`label`). `community_reports` is defined in
`server/migrations/0002_community_reports.sql` (and auto-bootstrapped with `CREATE TABLE IF NOT EXISTS`
on first hit). Migration `server/migrations/0006_report_comments_and_notifications.sql` (also
idempotently ensured by `server/src/schema.js`) adds optional `reporter_user_id`, SHA-256 hashed
`reporter_token_hash` (for anonymous follow tokens), `resolution_note`, `fixed_in_version`,
`comment_count`, `updated_at`, plus `report_comments`, `report_notifications`, and `report_audit_log`.
Raw follow tokens and raw IP addresses are never stored.

### Worker `browser` — sync, backup & community reports API

Base URL: **`https://api.browser.bansify.com`** (Workers custom domain; the
`browser.bansify.workers.dev` host still answers but is not used by the app)

| Endpoint | Auth | Purpose |
|---|---|---|
| `GET /health` | none | `{ok:true}` deploy check (public CORS) |
| `GET /v1/reports` | none | Public categorized listing of anonymous bug reports & feature requests (`?kind=`, `?category=`, `?status=`, `?q=`, `?sort=newest\|top`, `?limit=`, `?offset=`) + live counts, `resolution_note`, `fixed_in_version`, `comment_count`, `updated_at` |
| `POST /v1/reports` | optional Bearer / `followToken` | Anonymous bug report / feature request submission (strict allowlist validation, 8 req/10 min per IP hash, duplicate guard; stores optional `reporter_user_id` or `sha256('follow:' + followToken)`) |
| `POST /v1/reports/:id/upvote` | none | Anonymous community upvote increment (rate-limited per IP hash) |
| `GET /v1/reports/:id` | optional Bearer / `x-report-follow-token` | Report detail + public discussion thread (`is_internal = 1` visible only to admins; `canReply` derived server-side) |
| `POST /v1/reports/:id/comments` | Bearer or `x-report-follow-token` | Reporter reply on their own report (rate-limited, strict CORS) |
| `GET /v1/notifications` | Bearer or `x-report-follow-tokens` | Fetch report status/reply notifications for signed-in user or anonymous follow-token hashes |
| `POST /v1/notifications/read` | Bearer or `x-report-follow-tokens` | Mark user/device notifications as read |
| `GET /v1/admin/me` | Admin Bearer | Verify server-side admin allowlist status (`ADMIN_USER_IDS` / `ADMIN_EMAILS` / `ADMIN_USERNAMES` + defaults) |
| `PATCH /v1/admin/reports/:id` | Admin Bearer | Update `status`, `fixedInVersion`, `resolutionNote`; writes `report_audit_log` + reporter notification |
| `POST /v1/admin/reports/:id/comments` | Admin Bearer | Post public `Bansify Team` reply (notifies reporter) or internal team note |
| `DELETE /v1/admin/reports/:id/comments/:commentId` | Admin Bearer | Delete a comment and update `comment_count` (audited) |
| `DELETE /v1/admin/reports/:id` | Admin Bearer | Delete a report and its thread/notifications (audited) |
| `GET /v1/me` | Bearer | user + device list + backup metadata |
| `POST /v1/sync/push` | Bearer | user-scoped upsert of bookmarks (max 500) / shortcuts (max 500) / tabs (max 200) / E2E-encrypted autofill (max 500) / E2E-encrypted credentials (max 500); returns `{ok, pushed, rejected: {total, bookmarks, tabs, credentials, shortcuts, autofill, reasons}, at}` and opportunistically prunes tombstones older than 90 days |
| `GET /v1/sync/pull?since=<ms>` | Bearer | paginated changes (`limit` default 500, max 1000) with optional per-category `since_bookmarks`, `since_tabs`, `since_credentials`, `since_shortcuts`, `since_autofill`; returns `hasMore` and `nextCursors` |
| `DELETE /v1/sync/vault` | Bearer | Wipes only this user's encrypted `credentials` and `autofill_entries` during an account-level Sync PIN reset (rate-limited 3/10m per user; requires `X-Confirm-Vault-Wipe: WIPE_MY_SYNC_VAULT`; never touches history) |
| `GET /v1/sync/key/status` / `params` / `PUT /v1/sync/key` / `POST /v1/sync/key/unlock` / `change` / `DELETE /v1/sync/key` | Bearer | *(Deprecated during Option 2 cutover)* Legacy Browser-hosted Sync PIN vault kept temporarily for older clients; account-level vault and `SYNC_PIN_PEPPER` are moving to `accounts.bansify.com/api/sync/key/*` |
| `GET /v1/backup` | Bearer | list backup kinds (`settings`, `bookmarks`, `tabs`, `shortcuts`, plus profile-scoped `settings__<profile>` / `shortcuts__<profile>`) |
| `GET/PUT/DELETE /v1/backup/<kind>` | Bearer | atomic chunked E2E-encrypted snapshot storage in a single D1 batch; `PUT` accepts optional `expectedUpdatedAt` / `If-Unmodified-Since` for optimistic concurrency (`409` `{error:'conflict', currentUpdatedAt}`) |

Every authenticated request verifies the bearer token against
`https://accounts.bansify.com/api/oauth/userinfo` (cached for 15s in isolate memory keyed by
SHA-256 token digest, with a `User-Agent` header and 8s `AbortController` timeout; returns HTTP
`503 auth_service_unavailable` on upstream outage/network errors instead of falsely returning
`401 unauthorized`), ensures the sync/backup D1 tables and lookup indexes exist via
`CREATE TABLE IF NOT EXISTS` (`server/src/schema.js`, matching `server/migrations/0003_sync_schema.sql`
and `0006_report_comments_and_notifications.sql`),
chunks `/v1/sync/push` D1 batches in groups of 80 statements, batches `/v1/sync/pull` queries,
verifies backup chunk completeness on `GET`, wraps all routes in clean JSON error handling
with `X-Content-Type-Options: nosniff` and `Cache-Control: no-store`, enforces per-user isolate
rate limiting (60 req/min), validates payload sizes, and restricts CORS to official Bansify origins
(`browser.bansify.com`, `accounts.bansify.com`, `bansify.com`, `www.bansify.com`). Worker source
is split across `server/worker.js` (router) and `server/src/{config,http,rateLimit,auth,adminAuth,schema,sync,backup,reports,reportComments,notifications}.js`.
Public `/v1/reports` (list/submit/upvote) routes enforce pre-auth and IP-hashed rate limits, payload size caps (8 KB),
strict field allowlists, and parameterized D1 statements. Detail/reply/notification/admin routes restrict
CORS to official Bansify origins; admin endpoints verify the Bansify OAuth Bearer token server-side
against explicit encrypted Worker secrets **`ADMIN_USER_IDS`** (preferred immutable IDs), **`ADMIN_EMAILS`**
(requires `email_verified === true`), and **`ADMIN_USERNAMES`** (only when explicitly configured and paired
with `email_verified === true`), falling back to verified default team emails (`pawan@bansify.com`,
`admin@bansify.com`) **only** when none of those env vars are set. **Account-level Sync PIN (Option 2):**
the authoritative `sync_key_vault`, `sync_key_audit_log`, `/api/sync/key/*` endpoints, and encrypted secret
**`SYNC_PIN_PEPPER`** belong in the **`accounts`** Worker (`accounts.bansify.com`) so all Bansify apps share
one PIN and `browser` D1 stores only encrypted app blobs (`credentials`, `autofill_entries`). On `browser`,
optional `SYNC_PIN_PEPPER` only applies to the deprecated legacy `/v1/sync/key/*` routes until retired. Sync pushes stamp `updated_at` with
server receive time and reject non-deleted credentials missing `passwordCipher`/`iv`. Bindings: `DB` →
D1 `browser` (optional `ACCOUNTS` Service Binding → Worker `accounts` is supported by
`server/src/auth.js` for zero-latency token checks). Compatibility date `2026-11-01`,
compatibility flags `["global_fetch_strictly_public"]` (required so same-zone `fetch()`
from `browser` to `accounts.bansify.com` does not fail with Cloudflare Error 1042), and
`[observability] enabled = true` in `server/wrangler.toml` for live sync/API diagnostics.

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
