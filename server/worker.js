/**
 * Bansify Browser sync and backup API.
 *
 * Deployed as the Cloudflare Worker named `browser`, with a D1 binding named DB.
 * Auth: every request except /health carries a Bansify access token, which is verified
 * against the accounts service before anything is read or written.
 *
 * Sync keeps bookmarks, open tabs and encrypted credentials in step across devices.
 * Backup stores a full snapshot of one kind at a time, chunked because D1 caps a row at 1 MB.
 */

// Build check: proves a push to worker/ rebuilds and redeploys this worker.
const USERINFO = 'https://accounts.bansify.com/api/oauth/userinfo';
const CHUNK_BYTES = 200 * 1024;
const MAX_BACKUP_BYTES = 8 * 1024 * 1024;

const MAX_BOOKMARKS_PUSH = 500;
const MAX_TABS_PUSH = 200;
const MAX_CREDENTIALS_PUSH = 500;
const MAX_ID_LEN = 256;
const MAX_URL_LEN = 2048;
const MAX_TEXT_LEN = 512;
const MAX_CIPHER_LEN = 8192;

const WHOAMI_CACHE_TTL_MS = 15 * 1000;
const WHOAMI_NEG_CACHE_TTL_MS = 5 * 1000;
const WHOAMI_CACHE_MAX_ENTRIES = 500;
const whoamiCache = new Map(); // sha256(token) -> { user | null, expiresAt }

const RATE_WINDOW_MS = 60 * 1000;
const RATE_MAX_REQUESTS = 60;
const RATE_MAX_BUCKETS = 2000;
const userRateBuckets = new Map(); // userId -> { count, resetAt }

const PREAUTH_RATE_MAX_REQUESTS = 120;
const PREAUTH_RATE_MAX_BUCKETS = 4000;
const preAuthRateBuckets = new Map(); // clientIp -> { count, resetAt }

const REPORT_KINDS = new Set(['bug', 'feature']);
const REPORT_CATEGORIES = [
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
const REPORT_CATEGORY_SET = new Set(REPORT_CATEGORIES);
const REPORT_STATUSES = new Set(['open', 'in_progress', 'planned', 'fixed', 'closed']);
const REPORT_ENGINE_VARIANTS = new Set(['geckoview', 'dual', 'webview']);
const REPORT_ACTIVE_ENGINES = new Set(['GECKOVIEW', 'WEBVIEW']);
const MAX_REPORT_BODY_BYTES = 8 * 1024;
const REPORT_SUBMIT_WINDOW_MS = 10 * 60 * 1000;
const REPORT_SUBMIT_MAX_REQUESTS = 8;
const REPORT_SUBMIT_MAX_BUCKETS = 4000;
const reportSubmitBuckets = new Map(); // ipHash -> { count, resetAt }
const reportUpvoteBuckets = new Map(); // ipHash -> { count, resetAt }
const recentReportFingerprints = new Map(); // fingerprint -> expiresAt
const recentUpvotes = new Map(); // ipHash:reportId -> expiresAt
let reportsSchemaReady = false;

const ALLOWED_ORIGINS = new Set([
  'https://browser.bansify.com',
  'https://accounts.bansify.com',
  'https://bansify.com',
  'https://www.bansify.com'
]);

function corsHeaders(request, allowPublic) {
  const headers = {
    'Access-Control-Allow-Headers': 'authorization,content-type',
    'Access-Control-Allow-Methods': 'GET,PUT,POST,DELETE,OPTIONS',
    'Vary': 'Origin'
  };
  const origin = request ? (request.headers.get('Origin') || '') : '';
  if (allowPublic) {
    headers['Access-Control-Allow-Origin'] = '*';
  } else if (origin && ALLOWED_ORIGINS.has(origin)) {
    headers['Access-Control-Allow-Origin'] = origin;
  }
  return headers;
}

function json(data, status, request, allowPublic, extraHeaders) {
  return new Response(JSON.stringify(data), {
    status: status || 200,
    headers: Object.assign(
      { 'Content-Type': 'application/json' },
      corsHeaders(request, allowPublic),
      extraHeaders || {}
    )
  });
}

function clampString(value, maxLen) {
  return String(value || '').slice(0, maxLen);
}

function scopeRecordId(userId, rawId) {
  const clean = clampString(rawId, MAX_ID_LEN).trim();
  if (!clean) return '';
  const prefix = userId + ':';
  return clean.startsWith(prefix) ? clean : prefix + clean;
}

async function sha256Hex(text) {
  const data = new TextEncoder().encode(text);
  const digest = await crypto.subtle.digest('SHA-256', data);
  return Array.from(new Uint8Array(digest))
    .map(b => b.toString(16).padStart(2, '0'))
    .join('');
}

function checkBucketLimit(bucketMap, maxBuckets, maxRequests, key, now) {
  if (bucketMap.size > maxBuckets) {
    for (const [k, bucket] of bucketMap.entries()) {
      if (bucket.resetAt <= now) bucketMap.delete(k);
    }
  }
  let bucket = bucketMap.get(key);
  if (!bucket || bucket.resetAt <= now) {
    bucket = { count: 1, resetAt: now + RATE_WINDOW_MS };
    bucketMap.set(key, bucket);
    return { allowed: true, retryAfterSec: 0 };
  }
  bucket.count += 1;
  if (bucket.count > maxRequests) {
    return { allowed: false, retryAfterSec: Math.max(1, Math.ceil((bucket.resetAt - now) / 1000)) };
  }
  return { allowed: true, retryAfterSec: 0 };
}

function checkRateLimit(userId, now) {
  return checkBucketLimit(userRateBuckets, RATE_MAX_BUCKETS, RATE_MAX_REQUESTS, userId, now);
}

function checkPreAuthRateLimit(request, now) {
  const ip = (request.headers.get('CF-Connecting-IP') ||
    request.headers.get('X-Forwarded-For') ||
    'unknown').split(',')[0].trim() || 'unknown';
  return checkBucketLimit(preAuthRateBuckets, PREAUTH_RATE_MAX_BUCKETS, PREAUTH_RATE_MAX_REQUESTS, ip, now);
}

function normalizeClientTimestamp(rawTs, now) {
  const n = Number(rawTs);
  if (!Number.isFinite(n) || n <= 0) return now;
  return Math.min(Math.floor(n), now);
}

function cacheWhoami(cacheKey, user, expiresAt) {
  if (whoamiCache.size >= WHOAMI_CACHE_MAX_ENTRIES) {
    const firstKey = whoamiCache.keys().next().value;
    if (firstKey) whoamiCache.delete(firstKey);
  }
  whoamiCache.set(cacheKey, { user, expiresAt });
}

async function whoami(request) {
  const auth = request.headers.get('Authorization') || '';
  if (!auth.startsWith('Bearer ')) return null;
  const token = auth.slice(7).trim();
  if (!token) return null;

  const now = Date.now();
  const cacheKey = await sha256Hex(token);
  const cached = whoamiCache.get(cacheKey);
  if (cached && cached.expiresAt > now) {
    return cached.user;
  }

  const res = await fetch(USERINFO, { headers: { Authorization: auth, Accept: 'application/json' } });
  if (!res.ok) {
    if (res.status === 401 || res.status === 403) {
      cacheWhoami(cacheKey, null, now + WHOAMI_NEG_CACHE_TTL_MS);
    } else {
      whoamiCache.delete(cacheKey);
    }
    return null;
  }
  let body;
  try { body = await res.json(); } catch (e) { return null; }
  const id = body.sub || body.id || body.user_id;
  if (!id) return null;
  const user = { id: String(id), email: String(body.email || '') };

  cacheWhoami(cacheKey, user, now + WHOAMI_CACHE_TTL_MS);
  return user;
}

/** Splits a base64 string into chunk strings without decoding it. */
function chunkify(payload) {
  const chunks = [];
  for (let i = 0; i < payload.length; i += CHUNK_BYTES) {
    chunks.push(payload.slice(i, i + CHUNK_BYTES));
  }
  return chunks;
}

function isWindowBucketLimited(bucketMap, maxRequests, key, now) {
  const bucket = bucketMap.get(key);
  if (!bucket || bucket.resetAt <= now) {
    return { allowed: true, retryAfterSec: 0 };
  }
  if (bucket.count >= maxRequests) {
    return { allowed: false, retryAfterSec: Math.max(1, Math.ceil((bucket.resetAt - now) / 1000)) };
  }
  return { allowed: true, retryAfterSec: 0 };
}

function checkWindowBucketLimit(bucketMap, maxBuckets, maxRequests, windowMs, key, now) {
  if (bucketMap.size > maxBuckets) {
    for (const [k, bucket] of bucketMap.entries()) {
      if (bucket.resetAt <= now) bucketMap.delete(k);
    }
  }
  let bucket = bucketMap.get(key);
  if (!bucket || bucket.resetAt <= now) {
    bucket = { count: 1, resetAt: now + windowMs };
    bucketMap.set(key, bucket);
    return { allowed: true, retryAfterSec: 0 };
  }
  bucket.count += 1;
  if (bucket.count > maxRequests) {
    return { allowed: false, retryAfterSec: Math.max(1, Math.ceil((bucket.resetAt - now) / 1000)) };
  }
  return { allowed: true, retryAfterSec: 0 };
}

function getClientIp(request) {
  return (request.headers.get('CF-Connecting-IP') ||
    request.headers.get('X-Forwarded-For') ||
    'unknown').split(',')[0].trim() || 'unknown';
}

function sanitizeMetaToken(value, maxLen) {
  return String(value || '')
    .replace(/[^\w.\-+() /]/g, '')
    .replace(/\s+/g, ' ')
    .trim()
    .slice(0, maxLen);
}

function sanitizeReportText(value, maxLen, preserveNewlines) {
  let text = String(value || '').replace(/\r\n?/g, '\n');
  // Strip ASCII control chars other than newline/tab
  text = text.replace(/[\u0000-\u0008\u000B\u000C\u000E-\u001F\u007F]/g, '');
  if (!preserveNewlines) {
    text = text.replace(/\s+/g, ' ');
  } else {
    text = text.replace(/\n{4,}/g, '\n\n\n');
  }
  return text.trim().slice(0, maxLen);
}

function escapeLikeQuery(raw) {
  return raw.replace(/[\\%_]/g, '\\$&');
}

function generateReportId(now) {
  const bytes = new Uint8Array(4);
  crypto.getRandomValues(bytes);
  const randHex = Array.from(bytes).map(b => b.toString(16).padStart(2, '0')).join('');
  return 'rep_' + Math.floor(now).toString(36) + '_' + randHex;
}

function pruneExpiringMap(map, maxSize, now) {
  if (map.size <= maxSize) return;
  for (const [k, exp] of map.entries()) {
    if (exp <= now) map.delete(k);
  }
}

async function ensureCommunityReportsSchema(db) {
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

function isPublicReportsRoute(pathname) {
  return pathname === '/v1/reports' || /^\/v1\/reports\/rep_[a-z0-9_]{6,40}\/upvote$/i.test(pathname);
}

async function handleCommunityReports(request, env, url, now) {
  await ensureCommunityReportsSchema(env.DB);

  // GET /v1/reports — public categorized listing for browser.bansify.com and clients
  if (url.pathname === '/v1/reports' && request.method === 'GET') {
    const rawKind = (url.searchParams.get('kind') || 'all').trim().toLowerCase();
    const rawCategory = (url.searchParams.get('category') || 'all').trim().toLowerCase();
    const rawStatus = (url.searchParams.get('status') || 'all').trim().toLowerCase();
    const rawSort = (url.searchParams.get('sort') || 'newest').trim().toLowerCase();
    const rawQ = sanitizeReportText(url.searchParams.get('q') || '', 80, false);

    const limit = Math.min(100, Math.max(1, parseInt(url.searchParams.get('limit') || '40', 10) || 40));
    const offset = Math.min(5000, Math.max(0, parseInt(url.searchParams.get('offset') || '0', 10) || 0));

    const whereClauses = [];
    const params = [];

    if (rawKind !== 'all' && REPORT_KINDS.has(rawKind)) {
      whereClauses.push('kind = ?');
      params.push(rawKind);
    }
    if (rawCategory !== 'all' && REPORT_CATEGORY_SET.has(rawCategory)) {
      whereClauses.push('category = ?');
      params.push(rawCategory);
    }
    if (rawStatus !== 'all' && REPORT_STATUSES.has(rawStatus)) {
      whereClauses.push('status = ?');
      params.push(rawStatus);
    }
    if (rawQ) {
      const pattern = '%' + escapeLikeQuery(rawQ.toLowerCase()) + '%';
      whereClauses.push("(LOWER(title) LIKE ? ESCAPE '\\' OR LOWER(description) LIKE ? ESCAPE '\\')");
      params.push(pattern, pattern);
    }

    const whereSql = whereClauses.length ? (' WHERE ' + whereClauses.join(' AND ')) : '';
    const orderSql = rawSort === 'top'
      ? ' ORDER BY upvotes DESC, created_at DESC'
      : ' ORDER BY created_at DESC';

    const listQuery = env.DB.prepare(
      'SELECT id, kind, category, title, description, status, source, app_version, ' +
      'engine_variant, active_engine, android_version, upvotes, created_at ' +
      'FROM community_reports' + whereSql + orderSql + ' LIMIT ? OFFSET ?'
    ).bind(...params, limit, offset);

    const totalQuery = env.DB.prepare(
      'SELECT COUNT(*) AS total FROM community_reports' + whereSql
    ).bind(...params);

    const aggQuery = env.DB.prepare(
      'SELECT kind, category, status, COUNT(*) AS cnt FROM community_reports GROUP BY kind, category, status'
    );

    const [listRes, totalRes, aggRes] = await env.DB.batch([listQuery, totalQuery, aggQuery]);

    const byKind = { bug: 0, feature: 0 };
    const byCategory = {};
    const byCategoryBug = {};
    const byCategoryFeature = {};
    for (const cat of REPORT_CATEGORIES) {
      byCategory[cat] = 0;
      byCategoryBug[cat] = 0;
      byCategoryFeature[cat] = 0;
    }
    const byStatus = { open: 0, in_progress: 0, planned: 0, fixed: 0, closed: 0 };
    let grandTotal = 0;

    for (const row of (aggRes.results || [])) {
      const cnt = Number(row.cnt) || 0;
      grandTotal += cnt;
      if (Object.prototype.hasOwnProperty.call(byKind, row.kind)) byKind[row.kind] += cnt;
      if (Object.prototype.hasOwnProperty.call(byCategory, row.category)) {
        byCategory[row.category] += cnt;
        if (row.kind === 'bug') byCategoryBug[row.category] += cnt;
        if (row.kind === 'feature') byCategoryFeature[row.category] += cnt;
      }
      if (Object.prototype.hasOwnProperty.call(byStatus, row.status)) byStatus[row.status] += cnt;
    }

    const totalRow = (totalRes.results && totalRes.results[0]) || { total: 0 };

    return json({
      ok: true,
      items: listRes.results || [],
      total: Number(totalRow.total) || 0,
      limit,
      offset,
      counts: {
        total: grandTotal,
        byKind,
        byCategory,
        byCategoryByKind: {
          all: byCategory,
          bug: byCategoryBug,
          feature: byCategoryFeature
        },
        byStatus
      },
      categories: REPORT_CATEGORIES
    }, 200, request, true, { 'Cache-Control': 'no-store' });
  }

  // POST /v1/reports — anonymous bug report / feature request submission
  if (url.pathname === '/v1/reports' && request.method === 'POST') {
    const ipHash = await sha256Hex('report_submit:' + getClientIp(request));
    const preCheckRate = isWindowBucketLimited(
      reportSubmitBuckets,
      REPORT_SUBMIT_MAX_REQUESTS,
      ipHash,
      now
    );
    if (!preCheckRate.allowed) {
      return json(
        { error: 'rate_limited', message: 'Too many reports submitted. Please try again in a few minutes.' },
        429,
        request,
        true,
        { 'Retry-After': String(preCheckRate.retryAfterSec) }
      );
    }

    let rawText;
    try {
      rawText = await request.text();
    } catch (e) {
      return json({ error: 'invalid_body', message: 'Unable to read request body.' }, 400, request, true);
    }
    if (!rawText || !rawText.trim()) {
      return json({ error: 'invalid_body', message: 'Request body is required.' }, 400, request, true);
    }
    if (new TextEncoder().encode(rawText).byteLength > MAX_REPORT_BODY_BYTES) {
      return json({ error: 'payload_too_large', message: 'Report payload is too large.' }, 413, request, true);
    }

    let body;
    try {
      body = JSON.parse(rawText);
    } catch (e) {
      return json({ error: 'invalid_json', message: 'Invalid JSON payload.' }, 400, request, true);
    }
    if (!body || typeof body !== 'object' || Array.isArray(body)) {
      return json({ error: 'invalid_payload', message: 'Invalid report payload.' }, 400, request, true);
    }

    // Optional honeypot trap for automated spam bots (must stay empty)
    if (body.website && String(body.website).trim().length > 0) {
      return json({ ok: true, id: 'rep_ignored' }, 201, request, true);
    }

    const kind = String(body.kind || '').trim().toLowerCase();
    if (!REPORT_KINDS.has(kind)) {
      return json({ error: 'invalid_kind', message: 'Report type must be bug or feature.' }, 400, request, true);
    }

    const category = String(body.category || 'other').trim().toLowerCase();
    if (!REPORT_CATEGORY_SET.has(category)) {
      return json({ error: 'invalid_category', message: 'Invalid report category.' }, 400, request, true);
    }

    const title = sanitizeReportText(body.title, 120, false);
    if (title.length < 4) {
      return json({ error: 'title_too_short', message: 'Please enter a short summary (at least 4 characters).' }, 400, request, true);
    }

    const description = sanitizeReportText(body.description, 2000, true);
    if (description.length < 10) {
      return json({ error: 'description_too_short', message: 'Please describe the issue or idea (at least 10 characters).' }, 400, request, true);
    }

    const sourceRaw = String(body.source || 'android').trim().toLowerCase();
    const source = sourceRaw === 'web' ? 'web' : 'android';
    const appVersion = sanitizeMetaToken(body.appVersion, 32);
    const engineVariantRaw = String(body.engineVariant || '').trim().toLowerCase();
    const engineVariant = REPORT_ENGINE_VARIANTS.has(engineVariantRaw) ? engineVariantRaw : '';
    const activeEngineRaw = String(body.activeEngine || '').trim().toUpperCase();
    const activeEngine = REPORT_ACTIVE_ENGINES.has(activeEngineRaw) ? activeEngineRaw : '';
    const androidVersion = sanitizeMetaToken(body.androidVersion, 48);

    // Prevent accidental double-submit of identical title from the same client within 5 min
    pruneExpiringMap(recentReportFingerprints, 2000, now);
    const fingerprint = await sha256Hex(ipHash + ':' + kind + ':' + title.toLowerCase());
    const dupUntil = recentReportFingerprints.get(fingerprint);
    if (dupUntil && dupUntil > now) {
      return json(
        { error: 'duplicate_report', message: 'This report was already submitted recently.' },
        409,
        request,
        true
      );
    }

    const submitRate = checkWindowBucketLimit(
      reportSubmitBuckets,
      REPORT_SUBMIT_MAX_BUCKETS,
      REPORT_SUBMIT_MAX_REQUESTS,
      REPORT_SUBMIT_WINDOW_MS,
      ipHash,
      now
    );
    if (!submitRate.allowed) {
      return json(
        { error: 'rate_limited', message: 'Too many reports submitted. Please try again in a few minutes.' },
        429,
        request,
        true,
        { 'Retry-After': String(submitRate.retryAfterSec) }
      );
    }

    const id = generateReportId(now);
    await env.DB.prepare(
      'INSERT INTO community_reports ' +
      '(id, kind, category, title, description, status, source, app_version, engine_variant, active_engine, android_version, upvotes, created_at) ' +
      'VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?)'
    ).bind(
      id,
      kind,
      category,
      title,
      description,
      'open',
      source,
      appVersion,
      engineVariant,
      activeEngine,
      androidVersion,
      now
    ).run();

    recentReportFingerprints.set(fingerprint, now + 5 * 60 * 1000);

    return json({
      ok: true,
      id,
      report: {
        id,
        kind,
        category,
        title,
        description,
        status: 'open',
        source,
        app_version: appVersion,
        engine_variant: engineVariant,
        active_engine: activeEngine,
        android_version: androidVersion,
        upvotes: 0,
        created_at: now
      }
    }, 201, request, true);
  }

  // POST /v1/reports/:id/upvote — anonymous community upvote
  const upvoteMatch = url.pathname.match(/^\/v1\/reports\/(rep_[a-z0-9_]{6,40})\/upvote$/i);
  if (upvoteMatch && request.method === 'POST') {
    const reportId = upvoteMatch[1];
    const ipHash = await sha256Hex('report_upvote:' + getClientIp(request));
    const upvoteRate = checkWindowBucketLimit(
      reportUpvoteBuckets,
      REPORT_SUBMIT_MAX_BUCKETS,
      30,
      RATE_WINDOW_MS,
      ipHash,
      now
    );
    if (!upvoteRate.allowed) {
      return json(
        { error: 'rate_limited' },
        429,
        request,
        true,
        { 'Retry-After': String(upvoteRate.retryAfterSec) }
      );
    }

    pruneExpiringMap(recentUpvotes, 4000, now);
    const voteKey = ipHash + ':' + reportId;
    const existingVote = recentUpvotes.get(voteKey);
    if (existingVote && existingVote > now) {
      const current = await env.DB.prepare(
        'SELECT id, upvotes FROM community_reports WHERE id = ?'
      ).bind(reportId).first();
      if (!current) return json({ error: 'not_found' }, 404, request, true);
      return json({ ok: true, id: current.id, upvotes: Number(current.upvotes) || 0, alreadyVoted: true }, 200, request, true);
    }

    const updated = await env.DB.prepare(
      'UPDATE community_reports SET upvotes = upvotes + 1 WHERE id = ?'
    ).bind(reportId).run();
    const changes = (updated && updated.meta && updated.meta.changes) || 0;
    const row = await env.DB.prepare(
      'SELECT id, upvotes FROM community_reports WHERE id = ?'
    ).bind(reportId).first();
    if (!row || changes === 0) {
      return json({ error: 'not_found' }, 404, request, true);
    }
    recentUpvotes.set(voteKey, now + 60 * 60 * 1000);
    return json({ ok: true, id: row.id, upvotes: Number(row.upvotes) || 0, alreadyVoted: false }, 200, request, true);
  }

  return json({ error: 'method_not_allowed' }, 405, request, true);
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const isHealth = url.pathname === '/health';
    const isReports = isPublicReportsRoute(url.pathname);
    if (request.method === 'OPTIONS') {
      return new Response(null, { status: 204, headers: corsHeaders(request, isHealth || isReports) });
    }
    if (isHealth) return json({ ok: true, service: 'browser-sync-backup' }, 200, request, true);

    const preAuthNow = Date.now();
    const preAuthRate = checkPreAuthRateLimit(request, preAuthNow);
    if (!preAuthRate.allowed) {
      return json(
        { error: 'rate_limited' },
        429,
        request,
        isReports,
        { 'Retry-After': String(preAuthRate.retryAfterSec) }
      );
    }

    if (isReports) {
      try {
        return await handleCommunityReports(request, env, url, preAuthNow);
      } catch (err) {
        console.error('community_reports_error', err);
        return json(
          { error: 'server_error', message: 'Temporary server error. Please try again.' },
          500,
          request,
          true
        );
      }
    }

    const user = await whoami(request);
    if (!user) return json({ error: 'unauthorized' }, 401, request, false);

    const now = Date.now();
    const rate = checkRateLimit(user.id, now);
    if (!rate.allowed) {
      return json(
        { error: 'rate_limited' },
        429,
        request,
        false,
        { 'Retry-After': String(rate.retryAfterSec) }
      );
    }

    await env.DB.prepare(
      'INSERT INTO users (id,email,created_at) VALUES (?,?,?) ' +
      'ON CONFLICT(id) DO UPDATE SET email=excluded.email'
    ).bind(user.id, user.email, now).run();

    if (url.pathname === '/v1/me') {
      const devices = await env.DB.prepare(
        'SELECT id,name,platform,last_seen FROM devices WHERE user_id=? ORDER BY last_seen DESC'
      ).bind(user.id).all();
      const backups = await env.DB.prepare(
        'SELECT kind,version,chunks,bytes,updated_at FROM backup_meta WHERE user_id=?'
      ).bind(user.id).all();
      return json({ user, devices: devices.results || [], backups: backups.results || [] }, 200, request, false);
    }

    // ---- sync -------------------------------------------------------------

    if (url.pathname === '/v1/sync/push' && request.method === 'POST') {
      let body;
      try { body = await request.json(); } catch (e) {
        return json({ error: 'invalid_json' }, 400, request, false);
      }
      if (!body || typeof body !== 'object') {
        return json({ error: 'invalid_payload' }, 400, request, false);
      }

      const bookmarks = Array.isArray(body.bookmarks) ? body.bookmarks : [];
      const tabs = Array.isArray(body.tabs) ? body.tabs : [];
      const credentials = Array.isArray(body.credentials) ? body.credentials : [];
      if (bookmarks.length > MAX_BOOKMARKS_PUSH ||
          tabs.length > MAX_TABS_PUSH ||
          credentials.length > MAX_CREDENTIALS_PUSH) {
        return json({
          error: 'payload_too_large',
          limits: {
            bookmarks: MAX_BOOKMARKS_PUSH,
            tabs: MAX_TABS_PUSH,
            credentials: MAX_CREDENTIALS_PUSH
          }
        }, 413, request, false);
      }

      const device = body.device && typeof body.device === 'object' ? body.device : {};
      const cleanDeviceId = clampString(device.id, MAX_ID_LEN).trim();
      const scopedDeviceId = cleanDeviceId ? scopeRecordId(user.id, cleanDeviceId) : '';
      const stmts = [];
      if (scopedDeviceId) {
        stmts.push(
          env.DB.prepare(
            'INSERT INTO devices (id,user_id,name,platform,last_seen) VALUES (?,?,?,?,?) ' +
            'ON CONFLICT(id) DO UPDATE SET name=excluded.name, platform=excluded.platform, last_seen=excluded.last_seen ' +
            'WHERE devices.user_id = excluded.user_id'
          ).bind(
            scopedDeviceId,
            user.id,
            clampString(device.name || 'Browser', MAX_TEXT_LEN),
            clampString(device.platform || 'android', 64),
            now
          )
        );
      }
      for (const b of bookmarks) {
        if (!b || typeof b !== 'object') continue;
        const scopedId = scopeRecordId(user.id, b.id);
        if (!scopedId) continue;
        const itemTs = normalizeClientTimestamp(b.updatedAt, now);
        stmts.push(env.DB.prepare(
          'INSERT INTO bookmarks (id,user_id,url,title,folder,sort_order,updated_at,deleted) VALUES (?,?,?,?,?,?,?,?) ' +
          'ON CONFLICT(id) DO UPDATE SET url=excluded.url,title=excluded.title,folder=excluded.folder,' +
          'sort_order=excluded.sort_order,updated_at=excluded.updated_at,deleted=excluded.deleted ' +
          'WHERE bookmarks.user_id = excluded.user_id AND excluded.updated_at >= bookmarks.updated_at'
        ).bind(
          scopedId,
          user.id,
          clampString(b.url, MAX_URL_LEN),
          clampString(b.title, MAX_TEXT_LEN),
          clampString(b.folder, MAX_TEXT_LEN),
          Number(b.sortOrder) || 0,
          itemTs,
          b.deleted ? 1 : 0
        ));
      }
      for (const t of tabs) {
        if (!t || typeof t !== 'object') continue;
        const rawTabId = clampString(t.id, MAX_ID_LEN).trim();
        const scopedTabId = rawTabId ? scopeRecordId(user.id, (cleanDeviceId ? cleanDeviceId + ':' : '') + rawTabId) : '';
        if (!scopedTabId) continue;
        const itemTs = normalizeClientTimestamp(t.updatedAt, now);
        stmts.push(env.DB.prepare(
          'INSERT INTO tab_sessions (id,user_id,device_id,url,title,position,updated_at,deleted) VALUES (?,?,?,?,?,?,?,?) ' +
          'ON CONFLICT(id) DO UPDATE SET device_id=excluded.device_id,url=excluded.url,title=excluded.title,position=excluded.position,' +
          'updated_at=excluded.updated_at,deleted=excluded.deleted ' +
          'WHERE tab_sessions.user_id = excluded.user_id AND excluded.updated_at >= tab_sessions.updated_at'
        ).bind(
          scopedTabId,
          user.id,
          cleanDeviceId || 'unknown',
          clampString(t.url, MAX_URL_LEN),
          clampString(t.title, MAX_TEXT_LEN),
          Number(t.position) || 0,
          itemTs,
          t.deleted ? 1 : 0
        ));
      }
      for (const c of credentials) {
        if (!c || typeof c !== 'object') continue;
        const scopedCredId = scopeRecordId(user.id, c.id);
        if (!scopedCredId) continue;
        const itemTs = normalizeClientTimestamp(c.updatedAt, now);
        stmts.push(env.DB.prepare(
          'INSERT INTO credentials (id,user_id,origin,username,password_cipher,iv,updated_at,deleted) VALUES (?,?,?,?,?,?,?,?) ' +
          'ON CONFLICT(id) DO UPDATE SET origin=excluded.origin,username=excluded.username,' +
          'password_cipher=excluded.password_cipher,iv=excluded.iv,updated_at=excluded.updated_at,deleted=excluded.deleted ' +
          'WHERE credentials.user_id = excluded.user_id AND excluded.updated_at >= credentials.updated_at'
        ).bind(
          scopedCredId,
          user.id,
          clampString(c.origin, MAX_URL_LEN),
          clampString(c.username, MAX_TEXT_LEN),
          clampString(c.passwordCipher, MAX_CIPHER_LEN),
          clampString(c.iv, 256),
          itemTs,
          c.deleted ? 1 : 0
        ));
      }
      if (stmts.length) await env.DB.batch(stmts);
      const pushedItems = Math.max(0, stmts.length - (scopedDeviceId ? 1 : 0));
      return json({ ok: true, pushed: pushedItems, at: now }, 200, request, false);
    }

    if (url.pathname === '/v1/sync/pull') {
      const since = Math.max(0, parseInt(url.searchParams.get('since') || '0', 10) || 0);
      // Inclusive >= prevents dropping records pushed in the exact same millisecond as the previous cursor.
      const b = await env.DB.prepare('SELECT * FROM bookmarks WHERE user_id=? AND updated_at>=? ORDER BY updated_at').bind(user.id, since).all();
      const t = await env.DB.prepare('SELECT * FROM tab_sessions WHERE user_id=? AND updated_at>=? ORDER BY updated_at').bind(user.id, since).all();
      const c = await env.DB.prepare('SELECT * FROM credentials WHERE user_id=? AND updated_at>=? ORDER BY updated_at').bind(user.id, since).all();
      const d = await env.DB.prepare('SELECT id,name,platform,last_seen FROM devices WHERE user_id=? ORDER BY last_seen DESC').bind(user.id).all();
      return json({ bookmarks: b.results || [], tabs: t.results || [], credentials: c.results || [], devices: d.results || [], cursor: now }, 200, request, false);
    }

    // ---- backup -----------------------------------------------------------

    // List what this account has backed up, without the payloads.
    if (url.pathname === '/v1/backup' && request.method === 'GET') {
      const rows = await env.DB.prepare(
        'SELECT kind,version,chunks,bytes,updated_at FROM backup_meta WHERE user_id=? ORDER BY kind'
      ).bind(user.id).all();
      return json({ backups: rows.results || [] }, 200, request, false);
    }

    const backupPath = url.pathname.match(/^\/v1\/backup\/([a-zA-Z0-9._-]+)$/);
    if (backupPath) {
      const kind = backupPath[1];
      if (!/^(settings|bookmarks|tabs|shortcuts)(?:__[a-zA-Z0-9._-]{1,48})?$/.test(kind)) {
        return json({ error: 'unknown_backup_kind' }, 400, request, false);
      }

      if (request.method === 'PUT') {
        let body;
        try { body = await request.json(); } catch (e) {
          return json({ error: 'invalid_json' }, 400, request, false);
        }
        const data = body && typeof body.data === 'string' ? body.data : '';
        if (!data) return json({ error: 'data_required' }, 400, request, false);
        if (data.length > MAX_BACKUP_BYTES) return json({ error: 'backup_too_large' }, 413, request, false);

        const version = Number(body.version) || 1;
        const chunks = chunkify(data);

        // Atomic D1 transaction batch: delete old chunks, insert new chunks, and update metadata together.
        const stmts = [
          env.DB.prepare('DELETE FROM backups WHERE user_id=? AND kind=?').bind(user.id, kind)
        ];
        chunks.forEach((chunk, index) => {
          stmts.push(
            env.DB.prepare('INSERT INTO backups (user_id,kind,chunk_index,data) VALUES (?,?,?,?)')
              .bind(user.id, kind, index, chunk)
          );
        });
        stmts.push(
          env.DB.prepare(
            'INSERT INTO backup_meta (user_id,kind,version,chunks,bytes,updated_at) VALUES (?,?,?,?,?,?) ' +
            'ON CONFLICT(user_id,kind) DO UPDATE SET version=excluded.version, chunks=excluded.chunks,' +
            'bytes=excluded.bytes, updated_at=excluded.updated_at'
          ).bind(user.id, kind, version, chunks.length, data.length, now)
        );
        await env.DB.batch(stmts);
        return json({ ok: true, kind, version, chunks: chunks.length, bytes: data.length, at: now }, 200, request, false);
      }

      if (request.method === 'GET') {
        const meta = await env.DB.prepare(
          'SELECT version,chunks,bytes,updated_at FROM backup_meta WHERE user_id=? AND kind=?'
        ).bind(user.id, kind).first();
        if (!meta) return json({ error: 'not_found' }, 404, request, false);
        const rows = await env.DB.prepare(
          'SELECT chunk_index,data FROM backups WHERE user_id=? AND kind=? ORDER BY chunk_index'
        ).bind(user.id, kind).all();
        const data = (rows.results || []).map(r => r.data).join('');
        return json({ kind, version: meta.version, bytes: meta.bytes, updated_at: meta.updated_at, data }, 200, request, false);
      }

      if (request.method === 'DELETE') {
        await env.DB.batch([
          env.DB.prepare('DELETE FROM backups WHERE user_id=? AND kind=?').bind(user.id, kind),
          env.DB.prepare('DELETE FROM backup_meta WHERE user_id=? AND kind=?').bind(user.id, kind)
        ]);
        return json({ ok: true, deleted: kind }, 200, request, false);
      }
    }

    return json({ error: 'not_found' }, 404, request, false);
  }
};
