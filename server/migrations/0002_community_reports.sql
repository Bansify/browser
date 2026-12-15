-- Anonymous community bug reports & feature requests for Bansify Browser.
-- Stored in the browser worker's D1 database (name: browser, binding: DB).
-- Completely anonymous: no user account, email, device identifier, or raw IP is stored.

CREATE TABLE IF NOT EXISTS community_reports (
  id              TEXT    PRIMARY KEY,
  kind            TEXT    NOT NULL,                    -- 'bug' | 'feature'
  category        TEXT    NOT NULL,                    -- fixed allowlist slug
  title           TEXT    NOT NULL,
  description     TEXT    NOT NULL,
  status          TEXT    NOT NULL DEFAULT 'open',     -- 'open' | 'in_progress' | 'planned' | 'fixed' | 'closed'
  source          TEXT    NOT NULL DEFAULT 'android',  -- 'android' | 'web'
  app_version     TEXT    NOT NULL DEFAULT '',
  engine_variant  TEXT    NOT NULL DEFAULT '',         -- 'dual' | 'webview' | ''
  active_engine   TEXT    NOT NULL DEFAULT '',         -- 'GECKOVIEW' | 'WEBVIEW' | ''
  android_version TEXT    NOT NULL DEFAULT '',
  upvotes         INTEGER NOT NULL DEFAULT 0,
  created_at      INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_community_reports_created
  ON community_reports(created_at DESC);

CREATE INDEX IF NOT EXISTS idx_community_reports_kind_created
  ON community_reports(kind, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_community_reports_category_created
  ON community_reports(category, created_at DESC);
