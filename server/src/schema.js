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
    ),
    db.prepare(
      'CREATE TABLE IF NOT EXISTS sync_key_vault (' +
      'user_id TEXT PRIMARY KEY,' +
      'wrapped_key TEXT NOT NULL,' +
      'salt TEXT NOT NULL,' +
      'iv TEXT NOT NULL,' +
      'verifier_hash TEXT NOT NULL,' +
      'version INTEGER NOT NULL DEFAULT 1,' +
      "kdf_algo TEXT NOT NULL DEFAULT 'pbkdf2-sha256'," +
      'kdf_iterations INTEGER NOT NULL DEFAULT 210000,' +
      'verifier_version INTEGER NOT NULL DEFAULT 1,' +
      'failed_attempts INTEGER NOT NULL DEFAULT 0,' +
      'max_attempts INTEGER NOT NULL DEFAULT 10,' +
      'locked_until INTEGER NOT NULL DEFAULT 0,' +
      'permanently_locked INTEGER NOT NULL DEFAULT 0,' +
      'updated_at INTEGER NOT NULL DEFAULT 0)'
    ),
    db.prepare(
      'CREATE TABLE IF NOT EXISTS sync_key_audit_log (' +
      'id TEXT PRIMARY KEY,' +
      'user_id TEXT NOT NULL,' +
      'action TEXT NOT NULL,' +
      "ip_hash TEXT NOT NULL DEFAULT ''," +
      'created_at INTEGER NOT NULL)'
    ),
    db.prepare(
      'CREATE INDEX IF NOT EXISTS idx_sync_key_audit_user_created ' +
      'ON sync_key_audit_log(user_id, created_at DESC)'
    )
  ]);

  // Upgrade existing sync_key_vault tables created before migration 0008.
  const vaultInfo = await db.prepare('PRAGMA table_info(sync_key_vault)').all();
  const vaultCols = new Set((vaultInfo.results || []).map((col) => String(col.name)));
  const vaultAlters = [];
  if (!vaultCols.has('kdf_algo')) {
    vaultAlters.push("ALTER TABLE sync_key_vault ADD COLUMN kdf_algo TEXT NOT NULL DEFAULT 'pbkdf2-sha256'");
  }
  if (!vaultCols.has('kdf_iterations')) {
    vaultAlters.push('ALTER TABLE sync_key_vault ADD COLUMN kdf_iterations INTEGER NOT NULL DEFAULT 210000');
  }
  if (!vaultCols.has('verifier_version')) {
    vaultAlters.push('ALTER TABLE sync_key_vault ADD COLUMN verifier_version INTEGER NOT NULL DEFAULT 1');
  }
  for (const sql of vaultAlters) {
    await db.prepare(sql).run();
  }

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
      'created_at INTEGER NOT NULL,' +
      'reporter_user_id TEXT,' +
      'reporter_token_hash TEXT,' +
      "resolution_note TEXT NOT NULL DEFAULT ''," +
      "fixed_in_version TEXT NOT NULL DEFAULT ''," +
      'comment_count INTEGER NOT NULL DEFAULT 0,' +
      'updated_at INTEGER NOT NULL DEFAULT 0)'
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

  // Upgrade existing community_reports tables created before migration 0006.
  const infoRes = await db.prepare('PRAGMA table_info(community_reports)').all();
  const existingCols = new Set((infoRes.results || []).map((col) => String(col.name)));
  const alterStatements = [];
  if (!existingCols.has('reporter_user_id')) {
    alterStatements.push('ALTER TABLE community_reports ADD COLUMN reporter_user_id TEXT');
  }
  if (!existingCols.has('reporter_token_hash')) {
    alterStatements.push('ALTER TABLE community_reports ADD COLUMN reporter_token_hash TEXT');
  }
  if (!existingCols.has('resolution_note')) {
    alterStatements.push("ALTER TABLE community_reports ADD COLUMN resolution_note TEXT NOT NULL DEFAULT ''");
  }
  if (!existingCols.has('fixed_in_version')) {
    alterStatements.push("ALTER TABLE community_reports ADD COLUMN fixed_in_version TEXT NOT NULL DEFAULT ''");
  }
  if (!existingCols.has('comment_count')) {
    alterStatements.push('ALTER TABLE community_reports ADD COLUMN comment_count INTEGER NOT NULL DEFAULT 0');
  }
  if (!existingCols.has('updated_at')) {
    alterStatements.push('ALTER TABLE community_reports ADD COLUMN updated_at INTEGER NOT NULL DEFAULT 0');
  }
  for (const sql of alterStatements) {
    await db.prepare(sql).run();
  }

  await db.batch([
    db.prepare(
      'CREATE INDEX IF NOT EXISTS idx_community_reports_reporter_user ' +
      'ON community_reports(reporter_user_id, updated_at DESC)'
    ),
    db.prepare(
      'CREATE TABLE IF NOT EXISTS report_comments (' +
      'id TEXT PRIMARY KEY,' +
      'report_id TEXT NOT NULL,' +
      'author_role TEXT NOT NULL,' +
      'author_label TEXT NOT NULL,' +
      'author_user_id TEXT,' +
      'body TEXT NOT NULL,' +
      'is_internal INTEGER NOT NULL DEFAULT 0,' +
      'created_at INTEGER NOT NULL,' +
      'FOREIGN KEY (report_id) REFERENCES community_reports(id) ON DELETE CASCADE)'
    ),
    db.prepare(
      'CREATE INDEX IF NOT EXISTS idx_report_comments_report_created ' +
      'ON report_comments(report_id, created_at ASC)'
    ),
    db.prepare(
      'CREATE TABLE IF NOT EXISTS report_notifications (' +
      'id TEXT PRIMARY KEY,' +
      'report_id TEXT NOT NULL,' +
      'recipient_user_id TEXT,' +
      'recipient_token_hash TEXT,' +
      'event_type TEXT NOT NULL,' +
      'title TEXT NOT NULL,' +
      'message TEXT NOT NULL,' +
      "new_status TEXT NOT NULL DEFAULT ''," +
      "fixed_in_version TEXT NOT NULL DEFAULT ''," +
      'is_read INTEGER NOT NULL DEFAULT 0,' +
      'created_at INTEGER NOT NULL)'
    ),
    db.prepare(
      'CREATE INDEX IF NOT EXISTS idx_report_notif_user ' +
      'ON report_notifications(recipient_user_id, created_at DESC)'
    ),
    db.prepare(
      'CREATE INDEX IF NOT EXISTS idx_report_notif_token ' +
      'ON report_notifications(recipient_token_hash, created_at DESC)'
    ),
    db.prepare(
      'CREATE TABLE IF NOT EXISTS report_audit_log (' +
      'id TEXT PRIMARY KEY,' +
      'report_id TEXT NOT NULL,' +
      'actor_user_id TEXT NOT NULL,' +
      'action TEXT NOT NULL,' +
      "old_value TEXT NOT NULL DEFAULT ''," +
      "new_value TEXT NOT NULL DEFAULT ''," +
      'created_at INTEGER NOT NULL)'
    ),
    db.prepare(
      'CREATE INDEX IF NOT EXISTS idx_report_audit_report_created ' +
      'ON report_audit_log(report_id, created_at DESC)'
    )
  ]);

  reportsSchemaReady = true;
}
