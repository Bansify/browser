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

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const isHealth = url.pathname === '/health';
    if (request.method === 'OPTIONS') {
      return new Response(null, { status: 204, headers: corsHeaders(request, isHealth) });
    }
    if (isHealth) return json({ ok: true, service: 'browser-sync-backup' }, 200, request, true);

    const preAuthNow = Date.now();
    const preAuthRate = checkPreAuthRateLimit(request, preAuthNow);
    if (!preAuthRate.allowed) {
      return json(
        { error: 'rate_limited' },
        429,
        request,
        false,
        { 'Retry-After': String(preAuthRate.retryAfterSec) }
      );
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

    const backupPath = url.pathname.match(/^\/v1\/backup\/([a-z_]+)$/);
    if (backupPath) {
      const kind = backupPath[1];
      if (!['settings', 'bookmarks', 'tabs', 'shortcuts'].includes(kind)) {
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
