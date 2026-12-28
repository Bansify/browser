-- Signal/WhatsApp-style 6-digit Sync PIN vault storing a client-wrapped master sync key (kSync).
-- Server never sees the plaintext PIN, the wrapping key, or kSync.
-- Brute-force protection is enforced server-side via strict attempt limits and cooldowns.

CREATE TABLE IF NOT EXISTS sync_key_vault (
  user_id TEXT PRIMARY KEY,
  wrapped_key TEXT NOT NULL,
  salt TEXT NOT NULL,
  iv TEXT NOT NULL,
  verifier_hash TEXT NOT NULL,
  version INTEGER NOT NULL DEFAULT 1,
  failed_attempts INTEGER NOT NULL DEFAULT 0,
  max_attempts INTEGER NOT NULL DEFAULT 10,
  locked_until INTEGER NOT NULL DEFAULT 0,
  permanently_locked INTEGER NOT NULL DEFAULT 0,
  updated_at INTEGER NOT NULL DEFAULT 0
);
