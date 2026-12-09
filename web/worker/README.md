# browser worker — sync and backup API

Live at `https://api.browser.bansify.com`, D1 binding `DB`, database `browser`.

This folder lives here, in `Bansify/browser` -> `web/worker/`, next to the site in `web/`.
The Android app repository used to be client-only and the worker lived in the separate
`Bansify/browserweb` repository; that repository is retired and everything it held now
lives under `web/` here.

## Endpoints

| Method | Path | Purpose |
|---|---|---|
| GET | `/health` | deploy check, no auth |
| GET | `/v1/me` | user, devices, and what has been backed up |
| POST | `/v1/sync/push` | upsert bookmarks, tabs, credentials |
| GET | `/v1/sync/pull?since=<ms>` | changes since a cursor |
| GET | `/v1/backup` | list backups (kind, version, chunks, bytes, updated_at) |
| PUT | `/v1/backup/<kind>` | upload a snapshot; body `{ version, data }` |
| GET | `/v1/backup/<kind>` | download and reassemble a snapshot |
| DELETE | `/v1/backup/<kind>` | remove one kind |

`kind` is one of `settings`, `bookmarks`, `tabs`, `shortcuts`.

## Why chunking

D1 caps a row at 1 MB. A backup is split into 200 KB chunks in `backups`, with one row in
`backup_meta` holding the version, chunk count, byte size and timestamp. Restore reads the
chunks in order and joins them.

## Encryption

The worker never sees plaintext. `data` is base64 of a payload the app encrypts on the
device, with the same scheme already used for synced credentials. A database leak therefore
exposes ciphertext, not bookmarks or passwords.

## Deploying

Workers Builds is not connected to this worker yet, so it is deployed by hand:

```bash
cd web/worker
npx wrangler deploy
```

Once Workers Builds is connected for the `browser` worker, a push to `main` deploys it and
this command is no longer needed.

That is the documented exception in `AGENTS.md` rule 1: until Workers Builds is wired up, a
manual deploy is the only path, and the source must stay in the repository — which it does,
under `web/worker/`.

## Migration

`web/worker/migrations/0001_backups.sql` creates `backups`, `backup_meta` and an index. Applied to the
`browser` D1 database on 2026-12-06.

## Deploy check

This line exists to verify that a push to `main` rebuilds the worker through Workers Builds.

## Workers Builds settings

The worker is built by Cloudflare from this folder, so these settings matter:

| Field | Value |
|---|---|
| Repository | `Bansify/browser` |
| Branch | `main` |
| Root directory | `web/worker` |
| Build command | `npm install` |
| Deploy command | `npx wrangler deploy` |

If the root directory is left at the repository root, the build fails with
`Could not find wrangler.toml`, because `wrangler.toml` lives here in `web/worker/`.
