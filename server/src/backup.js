import { BACKUP_KIND_PATTERN, CHUNK_BYTES, MAX_BACKUP_BYTES } from './config.js';
import { json, readJsonObject } from './http.js';

/** Splits a string payload into D1-safe chunk strings without decoding it. */
function chunkify(payload) {
  const chunks = [];
  for (let i = 0; i < payload.length; i += CHUNK_BYTES) {
    chunks.push(payload.slice(i, i + CHUNK_BYTES));
  }
  return chunks;
}

function parseExpectedUpdatedAt(body, request) {
  if (body && body.expectedUpdatedAt !== undefined && body.expectedUpdatedAt !== null) {
    const num = Number(body.expectedUpdatedAt);
    if (Number.isFinite(num) && num >= 0) return Math.trunc(num);
  }
  const header = request.headers.get('If-Unmodified-Since');
  if (!header) return null;
  const trimmed = header.trim();
  if (/^\d+$/.test(trimmed)) {
    const ms = Number(trimmed);
    if (Number.isFinite(ms) && ms >= 0) return Math.trunc(ms);
  }
  const parsedDate = Date.parse(trimmed);
  return Number.isFinite(parsedDate) && parsedDate >= 0 ? parsedDate : null;
}

export async function handleBackupList(request, env, user) {
  const rows = await env.DB.prepare(
    'SELECT kind,version,chunks,bytes,updated_at FROM backup_meta WHERE user_id=? ORDER BY kind'
  ).bind(user.id).all();
  return json({ backups: rows.results || [] }, 200, request, false);
}

export async function handleBackupItem(request, env, user, kind, now) {
  if (!BACKUP_KIND_PATTERN.test(kind)) {
    return json({ error: 'unknown_backup_kind', message: 'Unsupported backup kind.' }, 400, request, false);
  }

  if (request.method === 'PUT') {
    const parsed = await readJsonObject(request, MAX_BACKUP_BYTES + 4096);
    if (!parsed.ok) {
      return json({ error: parsed.error, message: parsed.message }, parsed.status, request, false);
    }
    const body = parsed.body;
    const data = typeof body.data === 'string' ? body.data : '';
    if (!data) {
      return json({ error: 'data_required', message: 'Backup data field is required.' }, 400, request, false);
    }
    if (data.length > MAX_BACKUP_BYTES) {
      return json({ error: 'backup_too_large', message: 'Backup payload exceeds the maximum size.' }, 413, request, false);
    }

    const expectedUpdatedAt = parseExpectedUpdatedAt(body, request);
    if (expectedUpdatedAt !== null) {
      const existing = await env.DB.prepare(
        'SELECT updated_at FROM backup_meta WHERE user_id=? AND kind=?'
      ).bind(user.id, kind).first();
      const currentUpdatedAt = existing ? Number(existing.updated_at) || 0 : 0;
      if (currentUpdatedAt !== expectedUpdatedAt) {
        return json(
          {
            error: 'conflict',
            message: 'Backup was modified by another device.',
            currentUpdatedAt
          },
          409,
          request,
          false
        );
      }
    }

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
    const chunkRows = rows.results || [];
    if (meta.chunks > 0 && chunkRows.length !== Number(meta.chunks)) {
      return json(
        { error: 'backup_corrupted', message: 'Backup snapshot is incomplete; please re-upload.' },
        500,
        request,
        false
      );
    }
    const data = chunkRows.map(r => r.data).join('');
    return json(
      { kind, version: meta.version, bytes: meta.bytes, updated_at: meta.updated_at, data },
      200,
      request,
      false
    );
  }

  if (request.method === 'DELETE') {
    await env.DB.batch([
      env.DB.prepare('DELETE FROM backups WHERE user_id=? AND kind=?').bind(user.id, kind),
      env.DB.prepare('DELETE FROM backup_meta WHERE user_id=? AND kind=?').bind(user.id, kind)
    ]);
    return json({ ok: true, deleted: kind }, 200, request, false);
  }

  return json({ error: 'method_not_allowed' }, 405, request, false);
}
