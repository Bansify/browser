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

function json(data, status, request, allowPublic) {
  return new Response(JSON.stringify(data), {
    status: status || 200,
    headers: Object.assign({ 'Content-Type': 'application/json' }, corsHeaders(request, allowPublic))
  });
}

function scopeRecordId(userId, rawId) {
  const clean = String(rawId || '').trim();
  if (!clean) return '';
  const prefix = userId + ':';
  return clean.startsWith(prefix) ? clean : prefix + clean;
}

async function whoami(request) {
  const auth = request.headers.get('Authorization') || '';
  if (!auth.startsWith('Bearer ')) return null;
  const res = await fetch(USERINFO, { headers: { Authorization: auth, Accept: 'application/json' } });
  if (!res.ok) return null;
  let body;
  try { body = await res.json(); } catch (e) { return null; }
  const id = body.sub || body.id || body.user_id;
  if (!id) return null;
  return { id: String(id), email: body.email || '' };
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

    const user = await whoami(request);
    if (!user) return json({ error: 'unauthorized' }, 401, request, false);

    const now = Date.now();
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
      const body = await request.json();
      const device = body.device || {};
      const scopedDeviceId = device.id ? scopeRecordId(user.id, device.id) : '';
      if (scopedDeviceId) {
        await env.DB.prepare(
          'INSERT INTO devices (id,user_id,name,platform,last_seen) VALUES (?,?,?,?,?) ' +
          'ON CONFLICT(id) DO UPDATE SET name=excluded.name, platform=excluded.platform, last_seen=excluded.last_seen ' +
          'WHERE devices.user_id = excluded.user_id'
        ).bind(scopedDeviceId, user.id, device.name || 'Browser', device.platform || 'android', now).run();
      }
      const stmts = [];
      for (const b of (body.bookmarks || [])) {
        const scopedId = scopeRecordId(user.id, b.id);
        if (!scopedId) continue;
        stmts.push(env.DB.prepare(
          'INSERT INTO bookmarks (id,user_id,url,title,folder,sort_order,updated_at,deleted) VALUES (?,?,?,?,?,?,?,?) ' +
          'ON CONFLICT(id) DO UPDATE SET url=excluded.url,title=excluded.title,folder=excluded.folder,' +
          'sort_order=excluded.sort_order,updated_at=excluded.updated_at,deleted=excluded.deleted ' +
          'WHERE bookmarks.user_id = excluded.user_id'
        ).bind(scopedId, user.id, b.url || '', b.title || '', b.folder || '', b.sortOrder || 0, now, b.deleted ? 1 : 0));
      }
      for (const t of (body.tabs || [])) {
        const scopedTabId = scopeRecordId(user.id, (device.id ? device.id + ':' : '') + (t.id || ''));
        if (!scopedTabId) continue;
        stmts.push(env.DB.prepare(
          'INSERT INTO tab_sessions (id,user_id,device_id,url,title,position,updated_at,deleted) VALUES (?,?,?,?,?,?,?,?) ' +
          'ON CONFLICT(id) DO UPDATE SET device_id=excluded.device_id,url=excluded.url,title=excluded.title,position=excluded.position,' +
          'updated_at=excluded.updated_at,deleted=excluded.deleted ' +
          'WHERE tab_sessions.user_id = excluded.user_id'
        ).bind(scopedTabId, user.id, device.id || 'unknown', t.url || '', t.title || '', t.position || 0, now, t.deleted ? 1 : 0));
      }
      for (const c of (body.credentials || [])) {
        const scopedCredId = scopeRecordId(user.id, c.id);
        if (!scopedCredId) continue;
        stmts.push(env.DB.prepare(
          'INSERT INTO credentials (id,user_id,origin,username,password_cipher,iv,updated_at,deleted) VALUES (?,?,?,?,?,?,?,?) ' +
          'ON CONFLICT(id) DO UPDATE SET origin=excluded.origin,username=excluded.username,' +
          'password_cipher=excluded.password_cipher,iv=excluded.iv,updated_at=excluded.updated_at,deleted=excluded.deleted ' +
          'WHERE credentials.user_id = excluded.user_id'
        ).bind(scopedCredId, user.id, c.origin || '', c.username || '', c.passwordCipher || '', c.iv || '', now, c.deleted ? 1 : 0));
      }
      if (stmts.length) await env.DB.batch(stmts);
      return json({ ok: true, pushed: stmts.length, at: now }, 200, request, false);
    }

    if (url.pathname === '/v1/sync/pull') {
      const since = parseInt(url.searchParams.get('since') || '0', 10) || 0;
      const b = await env.DB.prepare('SELECT * FROM bookmarks WHERE user_id=? AND updated_at>? ORDER BY updated_at').bind(user.id, since).all();
      const t = await env.DB.prepare('SELECT * FROM tab_sessions WHERE user_id=? AND updated_at>? ORDER BY updated_at').bind(user.id, since).all();
      const c = await env.DB.prepare('SELECT * FROM credentials WHERE user_id=? AND updated_at>? ORDER BY updated_at').bind(user.id, since).all();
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
        const body = await request.json();
        const data = typeof body.data === 'string' ? body.data : '';
        if (!data) return json({ error: 'data_required' }, 400, request, false);
        if (data.length > MAX_BACKUP_BYTES) return json({ error: 'backup_too_large' }, 413, request, false);

        const version = Number(body.version) || 1;
        const chunks = chunkify(data);

        await env.DB.prepare('DELETE FROM backups WHERE user_id=? AND kind=?').bind(user.id, kind).run();
        const stmts = chunks.map((chunk, index) =>
          env.DB.prepare('INSERT INTO backups (user_id,kind,chunk_index,data) VALUES (?,?,?,?)')
            .bind(user.id, kind, index, chunk)
        );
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
        await env.DB.prepare('DELETE FROM backups WHERE user_id=? AND kind=?').bind(user.id, kind).run();
        await env.DB.prepare('DELETE FROM backup_meta WHERE user_id=? AND kind=?').bind(user.id, kind).run();
        return json({ ok: true, deleted: kind }, 200, request, false);
      }
    }

    return json({ error: 'not_found' }, 404, request, false);
  }
};
