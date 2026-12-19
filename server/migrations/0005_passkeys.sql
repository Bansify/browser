-- D1 schema for end-to-end encrypted passkey sync blobs (Part D).
-- Private keys never leave Android Keystore unencrypted; only opaque client-encrypted
-- ciphertext blobs are stored here. History is never synced (AGENTS.md §9).

CREATE TABLE IF NOT EXISTS passkey_entries (
  user_id TEXT NOT NULL,
  credential_id TEXT NOT NULL,
  rp_id_hash TEXT NOT NULL,
  payload_cipher TEXT NOT NULL,
  iv TEXT NOT NULL,
  sign_count INTEGER NOT NULL DEFAULT 0,
  updated_at INTEGER NOT NULL,
  deleted_at INTEGER DEFAULT NULL,
  PRIMARY KEY (user_id, credential_id)
);

CREATE INDEX IF NOT EXISTS idx_passkey_entries_user_updated
  ON passkey_entries (user_id, updated_at);
