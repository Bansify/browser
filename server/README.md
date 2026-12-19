# browser worker — sync, backup, and community reports API

Live at `https://api.browser.bansify.com`, D1 binding `DB`, database `browser`.

This folder lives at the root of `Bansify/browser`, next to the site in `web/`.
It is deployed by **Cloudflare Workers Builds** on push to `main` with root directory `server`.

## Layout

| File | Responsibility |
|---|---|
| `worker.js` | Thin entry point and request router (`fetch`) |
| `src/config.js` | Limits, timeouts, CORS allowlist, and report enums |
| `src/http.js` | CORS headers, JSON response helper (`nosniff`, `no-store`), hashing, sanitization, bounded JSON body reader |
| `src/rateLimit.js` | Isolate-local rate limiting, deduplication, and map pruning |
| `src/auth.js` | Bearer token check against `accounts.bansify.com` (optional `ACCOUNTS` Service Binding, `global_fetch_strictly_public`, `api.bansify.com` fallback, 15s SHA-256 digest cache, 8s timeout, safe upstream error logging, `503` vs `401` distinction) |
| `src/schema.js` | Idempotent `CREATE TABLE IF NOT EXISTS` bootstrapping for sync, backup, and reports tables (no history table) |
| `src/sync.js` | `/v1/me`, `/v1/sync/push` (chunked D1 batches of 80 for bookmarks, shortcuts, tabs, E2E autofill, credentials), and `/v1/sync/pull` (batched indexed reads) |
| `src/backup.js` | `/v1/backup` and atomic `GET`/`PUT`/`DELETE /v1/backup/<kind>` with chunk completeness checks |
| `src/reports.js` | Public anonymous `/v1/reports` listing, submission, and upvote handlers |

## Endpoints

| Method | Path | Auth | Purpose |
|---|---|---|---|
| GET | `/health` | none | deploy check |
| GET | `/v1/reports` | none | public categorized bug reports & feature requests |
| POST | `/v1/reports` | none | anonymous bug report / feature request submission |
| POST | `/v1/reports/:id/upvote` | none | anonymous community upvote |
| GET | `/v1/me` | Bearer | user, devices, and backup metadata |
| POST | `/v1/sync/push` | Bearer | user-scoped upsert of bookmarks (max 500), shortcuts (max 500), tabs (max 200), E2E autofill (max 500), encrypted credentials (max 500) |
| GET | `/v1/sync/pull?since=<ms>` | Bearer | changes since a cursor (bookmarks, shortcuts, tabs, autofill, credentials, devices) |
| GET | `/v1/backup` | Bearer | list backups (`kind`, `version`, `chunks`, `bytes`, `updated_at`) |
| PUT | `/v1/backup/<kind>` | Bearer | upload a chunked encrypted snapshot; body `{ version, data }` |
| GET | `/v1/backup/<kind>` | Bearer | download and reassemble a snapshot |
| DELETE | `/v1/backup/<kind>` | Bearer | remove one kind |

`kind` is `settings`, `bookmarks`, `tabs`, `shortcuts`, or profile-scoped `<kind>__<profileId>`.
History is never synced or stored on the server.

## Migrations

- `migrations/0001_backups.sql` — `backups`, `backup_meta`, and lookup index
- `migrations/0002_community_reports.sql` — anonymous `community_reports` table and indexes
- `migrations/0003_sync_schema.sql` — canonical `users`, `devices`, `bookmarks`, `tab_sessions`, `credentials` schema (also auto-bootstrapped by `src/schema.js`)
- `migrations/0004_shortcuts_and_autofill.sql` — `shortcut_entries`, `autofill_entries`, and `(user_id, updated_at)` composite indexes on all sync tables (also auto-bootstrapped by `src/schema.js`)

## Local check

```bash
npm run check
```

## Workers Builds settings

| Field | Value |
|---|---|
| Repository | `Bansify/browser` |
| Branch | `main` |
| Root directory | `server` |
| Build command | `npm install` |
| Deploy command | `npx wrangler deploy` |

If the root directory is left at the repository root, the build fails with `Could not find wrangler.toml`.
