/**
 * Idempotent D1 schema bootstrapping.
 * History is intentionally absent — browsing history never leaves the device.
 */

let syncSchemaReady = false;
let reportsSchemaReady = false;

export async function ensureSyncSchema(db) {
  if (syncSchemaReady) return;
  await db.batch([
    db.prepare(
      'CREATE TABLE IF NOT EXISTS users (' +
      'id TEXT PRIMARY KEY,' +
      "email TEXT NOT NULL DEFAULT ''," +
      'created_at INTEGER NOT NULL DEFAULT 0)'
    ),
    db.prepare(
      'CREATE TABLE IF NOT EXISTS devices (' +
      'id TEXT PRIMARY KEY,' +
      'user_id TEXT NOT NULL,' +
      "name TEXT NOT NULL DEFAULT ''," +
      "platform TEXT NOT NULL DEFAULT 'android'," +
      'last_seen INTEGER NOT NULL DEFAULT 0)'
    ),
    db.prepare(
      'CREATE INDEX IF NOT EXISTS idx_devices_user ON devices(user_id, last_seen DESC)'
    ),
    db.prepare(
      'CREATE TABLE IF NOT EXISTS bookmarks (' +
      'id TEXT PRIMARY KEY,' +
      'user_id TEXT NOT NULL,' +
      "url TEXT NOT NULL DEFAULT ''," +
      "title TEXT NOT NULL DEFAULT ''," +
      "folder TEXT NOT NULL DEFAULT ''," +
      'sort_order INTEGER NOT NULL DEFAULT 0,' +
      'updated_at INTEGER NOT NULL DEFAULT 0,' +
      'deleted INTEGER NOT NULL DEFAULT 0)'
    ),
    db.prepare(
      'CREATE INDEX IF NOT EXISTS idx_bookmarks_user_updated ON bookmarks(user_id, updated_at)'
    ),
    db.prepare(
      'CREATE TABLE IF NOT EXISTS tab_sessions (' +
      'id TEXT PRIMARY KEY,' +
      'user_id TEXT NOT NULL,' +
      "device_id TEXT NOT NULL DEFAULT ''," +
      "url TEXT NOT NULL DEFAULT ''," +
      "title TEXT NOT NULL DEFAULT ''," +
      'position INTEGER NOT NULL DEFAULT 0,' +
      'updated_at INTEGER NOT NULL DEFAULT 0,' +
      'deleted INTEGER NOT NULL DEFAULT 0)'
    ),
    db.prepare(
      'CREATE INDEX IF NOT EXISTS idx_tab_sessions_user_updated ON tab_sessions(user_id, updated_at)'
    ),
    db.prepare(
      'CREATE TABLE IF NOT EXISTS credentials (' +
      'id TEXT PRIMARY KEY,' +
      'user_id TEXT NOT NULL,' +
      "origin TEXT NOT NULL DEFAULT ''," +
      "username TEXT NOT NULL DEFAULT ''," +
      "password_cipher TEXT NOT NULL DEFAULT ''," +
      "iv TEXT NOT NULL DEFAULT ''," +
      'updated_at INTEGER NOT NULL DEFAULT 0,' +
      'deleted INTEGER NOT NULL DEFAULT 0)'
    ),
    db.prepare(
      'CREATE INDEX IF NOT EXISTS idx_credentials_user_updated ON credentials(user_id, updated_at)'
    ),
    db.prepare(
      'CREATE TABLE IF NOT EXISTS shortcut_entries (' +
      'id TEXT PRIMARY KEY,' +
      'user_id TEXT NOT NULL,' +
      "url TEXT NOT NULL DEFAULT ''," +
      "title TEXT NOT NULL DEFAULT ''," +
      'accent_color INTEGER NOT NULL DEFAULT 0,' +
      'position INTEGER NOT NULL DEFAULT 0,' +
      'updated_at INTEGER NOT NULL DEFAULT 0,' +
      'deleted INTEGER NOT NULL DEFAULT 0)'
    ),
    db.prepare(
      'CREATE INDEX IF NOT EXISTS idx_shortcut_entries_user_updated ON shortcut_entries(user_id, updated_at)'
    ),
    db.prepare(
      'CREATE TABLE IF NOT EXISTS autofill_entries (' +
      'id TEXT PRIMARY KEY,' +
      'user_id TEXT NOT NULL,' +
      "label TEXT NOT NULL DEFAULT ''," +
      "value_cipher TEXT NOT NULL DEFAULT ''," +
      "iv TEXT NOT NULL DEFAULT ''," +
      "kind TEXT NOT NULL DEFAULT 'address'," +
      'updated_at INTEGER NOT NULL DEFAULT 0,' +
      'deleted INTEGER NOT NULL DEFAULT 0)'
    ),
    db.prepare(
      'CREATE INDEX IF NOT EXISTS idx_autofill_entries_user_updated ON autofill_entries(user_id, updated_at)'
    ),
    db.prepare(
      'CREATE TABLE IF NOT EXISTS backup_meta (' +
      'user_id TEXT NOT NULL,' +
      'kind TEXT NOT NULL,' +
      'version INTEGER NOT NULL DEFAULT 1,' +
      'chunks INTEGER NOT NULL DEFAULT 0,' +
      'bytes INTEGER NOT NULL DEFAULT 0,' +
      'updated_at INTEGER NOT NULL DEFAULT 0,' +
      'PRIMARY KEY (user_id, kind))'
    ),
    db.prepare(
      'CREATE TABLE IF NOT EXISTS backups (' +
      'user_id TEXT NOT NULL,' +
      'kind TEXT NOT NULL,' +
      'chunk_index INTEGER NOT NULL,' +
      'data TEXT NOT NULL,' +
      'PRIMARY KEY (user_id, kind, chunk_index))'
    ),
    db.prepare(
      'CREATE TABLE IF NOT EXISTS passkey_entries (' +
      'user_id TEXT NOT NULL,' +
      'credential_id TEXT NOT NULL,' +
      'rp_id_hash TEXT NOT NULL,' +
      'payload_cipher TEXT NOT NULL,' +
      'iv TEXT NOT NULL,' +
      'sign_count INTEGER NOT NULL DEFAULT 0,' +
      'updated_at INTEGER NOT NULL,' +
      'deleted_at INTEGER DEFAULT NULL,' +
      'PRIMARY KEY (user_id, credential_id))'
    ),
    db.prepare(
      'CREATE INDEX IF NOT EXISTS idx_passkey_entries_user_updated ON passkey_entries(user_id, updated_at)'
    )
  ]);
  syncSchemaReady = true;
}

export async function ensureCommunityReportsSchema(db) {
  if (reportsSchemaReady) return;
  await db.batch([
    db.prepare(
      'CREATE TABLE IF NOT EXISTS community_reports (' +
      'id TEXT PRIMARY KEY,' +
      'kind TEXT NOT NULL,' +
      'category TEXT NOT NULL,' +
      'title TEXT NOT NULL,' +
      'description TEXT NOT NULL,' +
      "status TEXT NOT NULL DEFAULT 'open'," +
      "source TEXT NOT NULL DEFAULT 'android'," +
      "app_version TEXT NOT NULL DEFAULT ''," +
      "engine_variant TEXT NOT NULL DEFAULT ''," +
      "active_engine TEXT NOT NULL DEFAULT ''," +
      "android_version TEXT NOT NULL DEFAULT ''," +
      'upvotes INTEGER NOT NULL DEFAULT 0,' +
      'created_at INTEGER NOT NULL)'
    ),
    db.prepare(
      'CREATE INDEX IF NOT EXISTS idx_community_reports_created ON community_reports(created_at DESC)'
    ),
    db.prepare(
      'CREATE INDEX IF NOT EXISTS idx_community_reports_kind_created ON community_reports(kind, created_at DESC)'
    ),
    db.prepare(
      'CREATE INDEX IF NOT EXISTS idx_community_reports_category_created ON community_reports(category, created_at DESC)'
    )
  ]);
  reportsSchemaReady = true;
}
