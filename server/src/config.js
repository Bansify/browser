/**
 * Central configuration, limits, and allowlists for the Bansify Browser sync,
 * backup, and community reports Cloudflare Worker.
 */

export const USERINFO_URL = 'https://accounts.bansify.com/api/oauth/userinfo';
export const USERINFO_FALLBACK_URL = 'https://api.bansify.com/api/oauth/userinfo';
export const WORKER_USER_AGENT = 'BansifyBrowser-SyncWorker/1.0';
export const AUTH_FETCH_TIMEOUT_MS = 8 * 1000;

export const CHUNK_BYTES = 200 * 1024;
export const MAX_BACKUP_BYTES = 8 * 1024 * 1024;
export const MAX_SYNC_BODY_BYTES = 4 * 1024 * 1024;
export const SYNC_BATCH_CHUNK_SIZE = 80;

export const MAX_BOOKMARKS_PUSH = 500;
export const MAX_TABS_PUSH = 200;
export const MAX_CREDENTIALS_PUSH = 500;
export const MAX_SHORTCUTS_PUSH = 500;
export const MAX_AUTOFILL_PUSH = 500;
export const MAX_ID_LEN = 256;
export const MAX_URL_LEN = 2048;
export const MAX_TEXT_LEN = 512;
export const MAX_AUTOFILL_LABEL_LEN = 120;
export const MAX_CIPHER_LEN = 8192;
export const AUTOFILL_KINDS = new Set(['name', 'address', 'phone', 'email']);
export const DEFAULT_PULL_LIMIT = 500;
export const MAX_PULL_LIMIT = 1000;
export const TOMBSTONE_TTL_MS = 90 * 24 * 60 * 60 * 1000;

export const WHOAMI_CACHE_TTL_MS = 15 * 1000;
export const WHOAMI_NEG_CACHE_TTL_MS = 5 * 1000;
export const WHOAMI_CACHE_MAX_ENTRIES = 500;

export const RATE_WINDOW_MS = 60 * 1000;
export const RATE_MAX_REQUESTS = 60;
export const RATE_MAX_BUCKETS = 2000;

export const PREAUTH_RATE_MAX_REQUESTS = 120;
export const PREAUTH_RATE_MAX_BUCKETS = 4000;

export const BACKUP_KIND_PATTERN = /^(settings|bookmarks|tabs|shortcuts)(?:__[a-zA-Z0-9._-]{1,48})?$/;

export const ALLOWED_ORIGINS = new Set([
  'https://browser.bansify.com',
  'https://accounts.bansify.com',
  'https://bansify.com',
  'https://www.bansify.com'
]);

export const REPORT_KINDS = new Set(['bug', 'feature']);
export const REPORT_CATEGORIES = [
  'geckoview',
  'webview',
  'extensions',
  'ui_home',
  'downloads',
  'privacy_adblock',
  'sync_account',
  'performance',
  'other'
];
export const REPORT_CATEGORY_SET = new Set(REPORT_CATEGORIES);
export const REPORT_STATUSES = new Set(['open', 'in_progress', 'planned', 'fixed', 'closed']);
export const REPORT_ENGINE_VARIANTS = new Set(['geckoview', 'dual', 'webview']);
export const REPORT_ACTIVE_ENGINES = new Set(['GECKOVIEW', 'WEBVIEW']);

export const MAX_REPORT_BODY_BYTES = 8 * 1024;
export const REPORT_SUBMIT_WINDOW_MS = 10 * 60 * 1000;
export const REPORT_SUBMIT_MAX_REQUESTS = 8;
export const REPORT_SUBMIT_MAX_BUCKETS = 4000;

export const MAX_COMMENT_BODY_BYTES = 4 * 1024;
export const MAX_COMMENT_LEN = 1500;
export const REPORT_COMMENT_WINDOW_MS = 10 * 60 * 1000;
export const REPORT_COMMENT_MAX_REQUESTS = 5;
export const REPORT_COMMENT_MAX_BUCKETS = 4000;

export const ADMIN_MUTATION_MAX_REQUESTS = 30;
export const ADMIN_MUTATION_MAX_BUCKETS = 500;

export const MAX_FOLLOW_TOKENS_PER_REQ = 50;
export const MAX_NOTIF_READ_BODY_BYTES = 4 * 1024;

export const WIPE_CONFIRM_HEADER = 'X-Confirm-Vault-Wipe';
export const WIPE_CONFIRM_VALUE = 'WIPE_MY_SYNC_VAULT';
export const VAULT_WIPE_WINDOW_MS = 10 * 60 * 1000;
export const VAULT_WIPE_MAX_REQUESTS = 3;
export const VAULT_WIPE_MAX_BUCKETS = 2000;
