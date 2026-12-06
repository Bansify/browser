# browser worker — sync and backup API

Live at `https://api.browser.bansify.com`, D1 binding `DB`, database `browser`.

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

Workers Builds is not connected to this repository, so this is deployed by hand:

```bash
cd server
npx wrangler deploy
```

That is the documented exception in `AGENTS.md` rule 1: until Workers Builds is wired up, a
manual deploy is the only path, and the source must stay in the repository — which it does.

## Migration

`migrations/0001_backups.sql` creates `backups`, `backup_meta` and an index. Applied to the
`browser` D1 database on 2026-12-06.
