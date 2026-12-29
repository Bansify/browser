-- Hardens sync_key_vault with KDF versioning, server-pepper verifier versioning,
-- and an audit log table (never storing raw PINs, raw IPs, or key material).

ALTER TABLE sync_key_vault ADD COLUMN kdf_algo TEXT NOT NULL DEFAULT 'pbkdf2-sha256';
ALTER TABLE sync_key_vault ADD COLUMN kdf_iterations INTEGER NOT NULL DEFAULT 210000;
ALTER TABLE sync_key_vault ADD COLUMN verifier_version INTEGER NOT NULL DEFAULT 1;

CREATE TABLE IF NOT EXISTS sync_key_audit_log (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL,
  action TEXT NOT NULL,
  ip_hash TEXT NOT NULL DEFAULT '',
  created_at INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_sync_key_audit_user_created
  ON sync_key_audit_log(user_id, created_at DESC);
