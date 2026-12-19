-- Separate storage for Home Shortcuts and end-to-end encrypted Autofill entries.
-- Both tables include (user_id, updated_at) composite indexes for low-read delta pulls.
-- History is intentionally absent — browsing history never leaves the device.

CREATE TABLE IF NOT EXISTS shortcut_entries (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL,
  url TEXT NOT NULL DEFAULT '',
  title TEXT NOT NULL DEFAULT '',
  accent_color INTEGER NOT NULL DEFAULT 0,
  position INTEGER NOT NULL DEFAULT 0,
  updated_at INTEGER NOT NULL DEFAULT 0,
  deleted INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_shortcut_entries_user_updated ON shortcut_entries(user_id, updated_at);

CREATE TABLE IF NOT EXISTS autofill_entries (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL,
  label TEXT NOT NULL DEFAULT '',
  value_cipher TEXT NOT NULL DEFAULT '',
  iv TEXT NOT NULL DEFAULT '',
  kind TEXT NOT NULL DEFAULT 'address',
  updated_at INTEGER NOT NULL DEFAULT 0,
  deleted INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_autofill_entries_user_updated ON autofill_entries(user_id, updated_at);

-- Ensure existing sync tables carry the matching delta-pull indexes.
CREATE INDEX IF NOT EXISTS idx_bookmarks_user_updated ON bookmarks(user_id, updated_at);
CREATE INDEX IF NOT EXISTS idx_tab_sessions_user_updated ON tab_sessions(user_id, updated_at);
CREATE INDEX IF NOT EXISTS idx_credentials_user_updated ON credentials(user_id, updated_at);
