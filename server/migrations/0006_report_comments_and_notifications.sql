-- 0006_report_comments_and_notifications.sql
-- Adds report discussions, resolution metadata, hashed follow-token notifications, and admin audit log.
-- Safe to apply alongside server/src/schema.js idempotent bootstrapping.

ALTER TABLE community_reports ADD COLUMN reporter_user_id    TEXT;
ALTER TABLE community_reports ADD COLUMN reporter_token_hash TEXT;
ALTER TABLE community_reports ADD COLUMN resolution_note     TEXT NOT NULL DEFAULT '';
ALTER TABLE community_reports ADD COLUMN fixed_in_version    TEXT NOT NULL DEFAULT '';
ALTER TABLE community_reports ADD COLUMN comment_count       INTEGER NOT NULL DEFAULT 0;
ALTER TABLE community_reports ADD COLUMN updated_at          INTEGER NOT NULL DEFAULT 0;

CREATE INDEX IF NOT EXISTS idx_community_reports_reporter_user
  ON community_reports(reporter_user_id, updated_at DESC);

CREATE TABLE IF NOT EXISTS report_comments (
  id             TEXT    PRIMARY KEY,
  report_id      TEXT    NOT NULL,
  author_role    TEXT    NOT NULL,
  author_label   TEXT    NOT NULL,
  author_user_id TEXT,
  body           TEXT    NOT NULL,
  is_internal    INTEGER NOT NULL DEFAULT 0,
  created_at     INTEGER NOT NULL,
  FOREIGN KEY (report_id) REFERENCES community_reports(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_report_comments_report_created
  ON report_comments(report_id, created_at ASC);

CREATE TABLE IF NOT EXISTS report_notifications (
  id                   TEXT    PRIMARY KEY,
  report_id            TEXT    NOT NULL,
  recipient_user_id    TEXT,
  recipient_token_hash TEXT,
  event_type           TEXT    NOT NULL,
  title                TEXT    NOT NULL,
  message              TEXT    NOT NULL,
  new_status           TEXT    NOT NULL DEFAULT '',
  fixed_in_version     TEXT    NOT NULL DEFAULT '',
  is_read              INTEGER NOT NULL DEFAULT 0,
  created_at           INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_report_notif_user
  ON report_notifications(recipient_user_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_report_notif_token
  ON report_notifications(recipient_token_hash, created_at DESC);

CREATE TABLE IF NOT EXISTS report_audit_log (
  id            TEXT    PRIMARY KEY,
  report_id     TEXT    NOT NULL,
  actor_user_id TEXT    NOT NULL,
  action        TEXT    NOT NULL,
  old_value     TEXT    NOT NULL DEFAULT '',
  new_value     TEXT    NOT NULL DEFAULT '',
  created_at    INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_report_audit_report_created
  ON report_audit_log(report_id, created_at DESC);
