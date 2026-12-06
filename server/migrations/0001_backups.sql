-- Backup storage for the browser worker's D1 database (name: browser).
-- D1 caps a row at 1 MB, so a backup is split into chunks of 200 KB and reassembled on read.

CREATE TABLE IF NOT EXISTS backups (
  user_id     TEXT    NOT NULL,
  kind        TEXT    NOT NULL,   -- settings | bookmarks | tabs | shortcuts
  chunk_index INTEGER NOT NULL,
  data        TEXT    NOT NULL,   -- base64 of the encrypted payload
  PRIMARY KEY (user_id, kind, chunk_index)
);

CREATE TABLE IF NOT EXISTS backup_meta (
  user_id    TEXT    NOT NULL,
  kind       TEXT    NOT NULL,
  version    INTEGER NOT NULL DEFAULT 1,
  chunks     INTEGER NOT NULL,
  bytes      INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  PRIMARY KEY (user_id, kind)
);

CREATE INDEX IF NOT EXISTS idx_backups_user ON backups(user_id, kind);
