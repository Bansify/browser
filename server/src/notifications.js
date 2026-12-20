import { optionalWhoami } from './adminAuth.js';
import { MAX_FOLLOW_TOKENS_PER_REQ, MAX_NOTIF_READ_BODY_BYTES } from './config.js';
import { json, readJsonObject, sha256Hex } from './http.js';
import { ensureCommunityReportsSchema } from './schema.js';

export function isNotificationsRoute(pathname) {
  return pathname === '/v1/notifications' || pathname === '/v1/notifications/read';
}

async function resolveCallerIdentity(request, env) {
  const auth = await optionalWhoami(request, env);
  if (auth.transient) {
    return {
      ok: false,
      response: json(
        { error: 'auth_service_unavailable', message: 'Bansify Accounts is temporarily unavailable.' },
        503,
        request,
        false
      )
    };
  }

  const rawTokensHeader = request.headers.get('X-Report-Follow-Tokens') || '';
  const singleToken = request.headers.get('X-Report-Follow-Token') || '';
  const rawTokens = [
    ...rawTokensHeader.split(','),
    ...(singleToken ? [singleToken] : [])
  ]
    .map((t) => t.trim())
    .filter((t) => t.length >= 16 && t.length <= 160);

  const uniqueTokens = [...new Set(rawTokens)].slice(0, MAX_FOLLOW_TOKENS_PER_REQ);
  const tokenHashes = [];
  for (const token of uniqueTokens) {
    tokenHashes.push(await sha256Hex('follow:' + token));
  }

  const userId = auth.ok ? String(auth.user.id) : '';
  if (!userId && tokenHashes.length === 0) {
    return { ok: true, userId: '', tokenHashes: [], empty: true };
  }

  return { ok: true, userId, tokenHashes, empty: false };
}

function buildScopeWhere(userId, tokenHashes) {
  const clauses = [];
  const params = [];
  if (userId) {
    clauses.push('recipient_user_id = ?');
    params.push(userId);
  }
  if (tokenHashes.length > 0) {
    const placeholders = tokenHashes.map(() => '?').join(', ');
    clauses.push(`recipient_token_hash IN (${placeholders})`);
    params.push(...tokenHashes);
  }
  return {
    sql: clauses.join(' OR '),
    params
  };
}

export async function handleNotifications(request, env, url) {
  await ensureCommunityReportsSchema(env.DB);
  const identity = await resolveCallerIdentity(request, env);
  if (!identity.ok) return identity.response;

  if (url.pathname === '/v1/notifications' && request.method === 'GET') {
    if (identity.empty) {
      return json({ ok: true, items: [], unreadCount: 0 }, 200, request, false);
    }

    const scope = buildScopeWhere(identity.userId, identity.tokenHashes);
    const listStmt = env.DB.prepare(
      'SELECT id, report_id, event_type, title, message, new_status, fixed_in_version, is_read, created_at ' +
      `FROM report_notifications WHERE (${scope.sql}) ORDER BY created_at DESC LIMIT 60`
    ).bind(...scope.params);

    const unreadStmt = env.DB.prepare(
      `SELECT COUNT(*) AS cnt FROM report_notifications WHERE (${scope.sql}) AND is_read = 0`
    ).bind(...scope.params);

    const [listRes, unreadRes] = await env.DB.batch([listStmt, unreadStmt]);
    const unreadRow = (unreadRes.results && unreadRes.results[0]) || { cnt: 0 };

    return json(
      {
        ok: true,
        items: (listRes.results || []).map((row) => ({
          id: row.id,
          report_id: row.report_id,
          event_type: row.event_type,
          title: row.title,
          message: row.message,
          new_status: row.new_status || '',
          fixed_in_version: row.fixed_in_version || '',
          is_read: Boolean(row.is_read),
          created_at: Number(row.created_at) || 0
        })),
        unreadCount: Number(unreadRow.cnt) || 0
      },
      200,
      request,
      false
    );
  }

  if (url.pathname === '/v1/notifications/read' && request.method === 'POST') {
    if (identity.empty) {
      return json({ ok: true, updated: 0 }, 200, request, false);
    }

    const parsed = await readJsonObject(request, MAX_NOTIF_READ_BODY_BYTES);
    if (!parsed.ok) {
      return json({ error: parsed.error, message: parsed.message }, parsed.status, request, false);
    }

    const scope = buildScopeWhere(identity.userId, identity.tokenHashes);
    const markAll = Boolean(parsed.body.all);

    if (markAll) {
      const res = await env.DB.prepare(
        `UPDATE report_notifications SET is_read = 1 WHERE (${scope.sql}) AND is_read = 0`
      ).bind(...scope.params).run();
      return json({ ok: true, updated: (res && res.meta && res.meta.changes) || 0 }, 200, request, false);
    }

    const ids = Array.isArray(parsed.body.ids)
      ? [...new Set(parsed.body.ids.map((id) => String(id || '').trim()).filter((id) => /^ntf_[a-z0-9_]{6,40}$/i.test(id)))].slice(0, 60)
      : [];
    if (ids.length === 0) {
      return json({ ok: true, updated: 0 }, 200, request, false);
    }

    const idPlaceholders = ids.map(() => '?').join(', ');
    const res = await env.DB.prepare(
      `UPDATE report_notifications SET is_read = 1 WHERE (${scope.sql}) AND id IN (${idPlaceholders})`
    ).bind(...scope.params, ...ids).run();

    return json({ ok: true, updated: (res && res.meta && res.meta.changes) || 0 }, 200, request, false);
  }

  return json({ error: 'method_not_allowed' }, 405, request, false);
}
