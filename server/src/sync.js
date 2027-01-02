import {
  AUTOFILL_KINDS,
  DEFAULT_PULL_LIMIT,
  MAX_AUTOFILL_LABEL_LEN,
  MAX_AUTOFILL_PUSH,
  MAX_BOOKMARKS_PUSH,
  MAX_CIPHER_LEN,
  MAX_CREDENTIALS_PUSH,
  MAX_ID_LEN,
  MAX_PULL_LIMIT,
  MAX_SHORTCUTS_PUSH,
  MAX_SYNC_BODY_BYTES,
  MAX_TABS_PUSH,
  MAX_TEXT_LEN,
  MAX_URL_LEN,
  SYNC_BATCH_CHUNK_SIZE,
  TOMBSTONE_TTL_MS,
  VAULT_WIPE_MAX_BUCKETS,
  VAULT_WIPE_MAX_REQUESTS,
  VAULT_WIPE_WINDOW_MS,
  WIPE_CONFIRM_HEADER,
  WIPE_CONFIRM_VALUE
} from './config.js';
import {
  clampString,
  json,
  readJsonObject,
  scopeRecordId
} from './http.js';
import { checkWindowBucketLimit } from './rateLimit.js';

const vaultWipeBuckets = new Map();

function recordRejected(rejected, category, reason) {
  rejected.total += 1;
  rejected[category] += 1;
  rejected.reasons[reason] = (rejected.reasons[reason] || 0) + 1;
}

function parseSinceParam(url, name, fallback) {
  const raw = url.searchParams.get(name);
  if (raw === null || raw === '') return fallback;
  const parsed = parseInt(raw, 10);
  return Number.isFinite(parsed) && parsed >= 0 ? parsed : fallback;
}

export async function handleMe(request, env, user) {
  const devices = await env.DB.prepare(
    'SELECT id,name,platform,last_seen FROM devices WHERE user_id=? ORDER BY last_seen DESC'
  ).bind(user.id).all();
  const backups = await env.DB.prepare(
    'SELECT kind,version,chunks,bytes,updated_at FROM backup_meta WHERE user_id=?'
  ).bind(user.id).all();
  return json(
    { user, devices: devices.results || [], backups: backups.results || [] },
    200,
    request,
    false
  );
}

export async function handleSyncPush(request, env, user, now) {
  const parsed = await readJsonObject(request, MAX_SYNC_BODY_BYTES);
  if (!parsed.ok) {
    return json({ error: parsed.error, message: parsed.message }, parsed.status, request, false);
  }
  const body = parsed.body;

  const bookmarks = Array.isArray(body.bookmarks) ? body.bookmarks : [];
  const tabs = Array.isArray(body.tabs) ? body.tabs : [];
  const credentials = Array.isArray(body.credentials) ? body.credentials : [];
  const shortcuts = Array.isArray(body.shortcuts) ? body.shortcuts : [];
  const autofill = Array.isArray(body.autofill) ? body.autofill : [];
  if (
    bookmarks.length > MAX_BOOKMARKS_PUSH ||
    tabs.length > MAX_TABS_PUSH ||
    credentials.length > MAX_CREDENTIALS_PUSH ||
    shortcuts.length > MAX_SHORTCUTS_PUSH ||
    autofill.length > MAX_AUTOFILL_PUSH
  ) {
    return json(
      {
        error: 'payload_too_large',
        message: 'Sync batch exceeds server item limits.',
        limits: {
          bookmarks: MAX_BOOKMARKS_PUSH,
          tabs: MAX_TABS_PUSH,
          credentials: MAX_CREDENTIALS_PUSH,
          shortcuts: MAX_SHORTCUTS_PUSH,
          autofill: MAX_AUTOFILL_PUSH
        }
      },
      413,
      request,
      false
    );
  }

  const device = body.device && typeof body.device === 'object' ? body.device : {};
  const cleanDeviceId = clampString(device.id, MAX_ID_LEN).trim();
  const scopedDeviceId = cleanDeviceId ? scopeRecordId(user.id, cleanDeviceId) : '';
  const stmts = [];
  const rejected = {
    total: 0,
    bookmarks: 0,
    tabs: 0,
    credentials: 0,
    shortcuts: 0,
    autofill: 0,
    reasons: {}
  };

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
    if (!b || typeof b !== 'object') {
      recordRejected(rejected, 'bookmarks', 'invalid_item');
      continue;
    }
    const scopedId = scopeRecordId(user.id, b.id);
    if (!scopedId) {
      recordRejected(rejected, 'bookmarks', 'missing_id');
      continue;
    }
    // Stamp with server receive time so slow client clocks can never fall behind another device's pull cursor.
    const itemTs = now;
    stmts.push(
      env.DB.prepare(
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
      )
    );
  }

  for (const t of tabs) {
    if (!t || typeof t !== 'object') {
      recordRejected(rejected, 'tabs', 'invalid_item');
      continue;
    }
    const rawTabId = clampString(t.id, MAX_ID_LEN).trim();
    const scopedTabId = rawTabId
      ? scopeRecordId(user.id, (cleanDeviceId ? cleanDeviceId + ':' : '') + rawTabId)
      : '';
    if (!scopedTabId) {
      recordRejected(rejected, 'tabs', 'missing_id');
      continue;
    }
    const itemTs = now;
    stmts.push(
      env.DB.prepare(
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
      )
    );
  }

  for (const c of credentials) {
    if (!c || typeof c !== 'object') {
      recordRejected(rejected, 'credentials', 'invalid_item');
      continue;
    }
    const scopedCredId = scopeRecordId(user.id, c.id);
    if (!scopedCredId) {
      recordRejected(rejected, 'credentials', 'missing_id');
      continue;
    }
    const itemTs = now;
    const passwordCipher = clampString(c.passwordCipher, MAX_CIPHER_LEN);
    const iv = clampString(c.iv, 256);
    const deleted = c.deleted ? 1 : 0;
    if (!deleted && (!passwordCipher || !iv)) {
      recordRejected(rejected, 'credentials', 'missing_cipher_or_iv');
      continue;
    }
    stmts.push(
      env.DB.prepare(
        'INSERT INTO credentials (id,user_id,origin,username,password_cipher,iv,updated_at,deleted) VALUES (?,?,?,?,?,?,?,?) ' +
        'ON CONFLICT(id) DO UPDATE SET origin=excluded.origin,username=excluded.username,' +
        'password_cipher=excluded.password_cipher,iv=excluded.iv,updated_at=excluded.updated_at,deleted=excluded.deleted ' +
        'WHERE credentials.user_id = excluded.user_id AND excluded.updated_at >= credentials.updated_at'
      ).bind(
        scopedCredId,
        user.id,
        clampString(c.origin, MAX_URL_LEN),
        clampString(c.username, MAX_TEXT_LEN),
        passwordCipher,
        iv,
        itemTs,
        deleted
      )
    );
  }

  for (const s of shortcuts) {
    if (!s || typeof s !== 'object') {
      recordRejected(rejected, 'shortcuts', 'invalid_item');
      continue;
    }
    const scopedShortcutId = scopeRecordId(user.id, s.id);
    if (!scopedShortcutId) {
      recordRejected(rejected, 'shortcuts', 'missing_id');
      continue;
    }
    const itemTs = now;
    const accentColor = Number.isFinite(Number(s.accentColor)) ? Math.trunc(Number(s.accentColor)) : 0;
    stmts.push(
      env.DB.prepare(
        'INSERT INTO shortcut_entries (id,user_id,url,title,accent_color,position,updated_at,deleted) VALUES (?,?,?,?,?,?,?,?) ' +
        'ON CONFLICT(id) DO UPDATE SET url=excluded.url,title=excluded.title,accent_color=excluded.accent_color,' +
        'position=excluded.position,updated_at=excluded.updated_at,deleted=excluded.deleted ' +
        'WHERE shortcut_entries.user_id = excluded.user_id AND excluded.updated_at >= shortcut_entries.updated_at'
      ).bind(
        scopedShortcutId,
        user.id,
        clampString(s.url, MAX_URL_LEN),
        clampString(s.title, MAX_TEXT_LEN),
        accentColor,
        Number(s.position) || 0,
        itemTs,
        s.deleted ? 1 : 0
      )
    );
  }

  for (const a of autofill) {
    if (!a || typeof a !== 'object') {
      recordRejected(rejected, 'autofill', 'invalid_item');
      continue;
    }
    const scopedAutofillId = scopeRecordId(user.id, a.id);
    if (!scopedAutofillId) {
      recordRejected(rejected, 'autofill', 'missing_id');
      continue;
    }
    const rawKind = clampString(a.kind, 32).trim().toLowerCase();
    const kind = AUTOFILL_KINDS.has(rawKind) ? rawKind : 'address';
    const itemTs = now;
    // The server never receives plaintext names, phones, emails, or addresses — only E2E ciphertext + iv.
    const valueCipher = clampString(a.valueCipher, MAX_CIPHER_LEN);
    const iv = clampString(a.iv, 256);
    const deleted = a.deleted ? 1 : 0;
    if (!deleted && (!valueCipher || !iv)) {
      recordRejected(rejected, 'autofill', 'missing_cipher_or_iv');
      continue;
    }
    stmts.push(
      env.DB.prepare(
        'INSERT INTO autofill_entries (id,user_id,label,value_cipher,iv,kind,updated_at,deleted) VALUES (?,?,?,?,?,?,?,?) ' +
        'ON CONFLICT(id) DO UPDATE SET label=excluded.label,value_cipher=excluded.value_cipher,iv=excluded.iv,' +
        'kind=excluded.kind,updated_at=excluded.updated_at,deleted=excluded.deleted ' +
        'WHERE autofill_entries.user_id = excluded.user_id AND excluded.updated_at >= autofill_entries.updated_at'
      ).bind(
        scopedAutofillId,
        user.id,
        clampString(a.label, MAX_AUTOFILL_LABEL_LEN),
        valueCipher,
        iv,
        kind,
        itemTs,
        deleted
      )
    );
  }

  const pushedItems = Math.max(0, stmts.length - (scopedDeviceId ? 1 : 0));
  if (stmts.length) {
    for (let i = 0; i < stmts.length; i += SYNC_BATCH_CHUNK_SIZE) {
      await env.DB.batch(stmts.slice(i, i + SYNC_BATCH_CHUNK_SIZE));
    }
  }

  // Opportunistically prune tombstones older than 90 days for this user without blocking every push.
  if (pushedItems > 0 && Math.floor(now / 1000) % 20 === 0) {
    const cutoff = now - TOMBSTONE_TTL_MS;
    await env.DB.batch([
      env.DB.prepare('DELETE FROM bookmarks WHERE user_id=? AND deleted=1 AND updated_at<?').bind(user.id, cutoff),
      env.DB.prepare('DELETE FROM tab_sessions WHERE user_id=? AND deleted=1 AND updated_at<?').bind(user.id, cutoff),
      env.DB.prepare('DELETE FROM credentials WHERE user_id=? AND deleted=1 AND updated_at<?').bind(user.id, cutoff),
      env.DB.prepare('DELETE FROM shortcut_entries WHERE user_id=? AND deleted=1 AND updated_at<?').bind(user.id, cutoff),
      env.DB.prepare('DELETE FROM autofill_entries WHERE user_id=? AND deleted=1 AND updated_at<?').bind(user.id, cutoff)
    ]);
  }

  return json({ ok: true, pushed: pushedItems, rejected, at: now }, 200, request, false);
}

export async function handleSyncPull(request, env, url, user, now) {
  const since = Math.max(0, parseInt(url.searchParams.get('since') || '0', 10) || 0);
  const sinceBookmarks = parseSinceParam(url, 'since_bookmarks', since);
  const sinceTabs = parseSinceParam(url, 'since_tabs', since);
  const sinceCredentials = parseSinceParam(url, 'since_credentials', since);
  const sinceShortcuts = parseSinceParam(url, 'since_shortcuts', since);
  const sinceAutofill = parseSinceParam(url, 'since_autofill', since);
  const rawLimit = parseInt(url.searchParams.get('limit') || String(DEFAULT_PULL_LIMIT), 10);
  const limit = Math.min(MAX_PULL_LIMIT, Math.max(1, Number.isFinite(rawLimit) ? rawLimit : DEFAULT_PULL_LIMIT));
  const fetchLimit = limit + 1;

  // Inclusive >= prevents dropping records pushed in the exact same millisecond as the previous cursor.
  const [b, t, c, s, a, d] = await env.DB.batch([
    env.DB.prepare('SELECT * FROM bookmarks WHERE user_id=? AND updated_at>=? ORDER BY updated_at ASC, id ASC LIMIT ?')
      .bind(user.id, sinceBookmarks, fetchLimit),
    env.DB.prepare('SELECT * FROM tab_sessions WHERE user_id=? AND updated_at>=? ORDER BY updated_at ASC, id ASC LIMIT ?')
      .bind(user.id, sinceTabs, fetchLimit),
    env.DB.prepare('SELECT * FROM credentials WHERE user_id=? AND updated_at>=? ORDER BY updated_at ASC, id ASC LIMIT ?')
      .bind(user.id, sinceCredentials, fetchLimit),
    env.DB.prepare('SELECT * FROM shortcut_entries WHERE user_id=? AND updated_at>=? ORDER BY updated_at ASC, id ASC LIMIT ?')
      .bind(user.id, sinceShortcuts, fetchLimit),
    env.DB.prepare('SELECT * FROM autofill_entries WHERE user_id=? AND updated_at>=? ORDER BY updated_at ASC, id ASC LIMIT ?')
      .bind(user.id, sinceAutofill, fetchLimit),
    env.DB.prepare('SELECT id,name,platform,last_seen FROM devices WHERE user_id=? ORDER BY last_seen DESC').bind(user.id)
  ]);

  const slicePage = (res) => {
    const rows = res.results || [];
    const more = rows.length > limit;
    const page = more ? rows.slice(0, limit) : rows;
    const nextCursor = more && page.length > 0 ? Number(page[page.length - 1].updated_at) || now : now;
    return { page, more, nextCursor };
  };

  const bPage = slicePage(b);
  const tPage = slicePage(t);
  const cPage = slicePage(c);
  const sPage = slicePage(s);
  const aPage = slicePage(a);
  const hasMore = bPage.more || tPage.more || cPage.more || sPage.more || aPage.more;

  return json(
    {
      bookmarks: bPage.page,
      tabs: tPage.page,
      credentials: cPage.page,
      shortcuts: sPage.page,
      autofill: aPage.page,
      devices: d.results || [],
      cursor: now,
      hasMore,
      nextCursors: {
        bookmarks: bPage.nextCursor,
        tabs: tPage.nextCursor,
        credentials: cPage.nextCursor,
        shortcuts: sPage.nextCursor,
        autofill: aPage.nextCursor
      }
    },
    200,
    request,
    false
  );
}

/**
 * Deletes only this user's encrypted Browser vault rows (`credentials` and
 * `autofill_entries`) during an account-level Sync PIN vault reset.
 * Requires explicit `X-Confirm-Vault-Wipe: WIPE_MY_SYNC_VAULT` header.
 */
export async function handleSyncVaultWipe(request, env, user, now) {
  const rate = checkWindowBucketLimit(
    vaultWipeBuckets,
    VAULT_WIPE_MAX_BUCKETS,
    VAULT_WIPE_MAX_REQUESTS,
    VAULT_WIPE_WINDOW_MS,
    user.id,
    now
  );
  if (!rate.allowed) {
    return json(
      { error: 'rate_limited', message: 'Too many vault reset attempts. Please try again later.' },
      429,
      request,
      false,
      { 'Retry-After': String(rate.retryAfterSec) }
    );
  }
  const confirmHeader = String(request.headers.get(WIPE_CONFIRM_HEADER) || '').trim();
  if (confirmHeader !== WIPE_CONFIRM_VALUE) {
    return json(
      { error: 'confirmation_required', message: 'Explicit confirmation is required to wipe your encrypted browser vault.' },
      400,
      request,
      false
    );
  }
  await env.DB.batch([
    env.DB.prepare('DELETE FROM credentials WHERE user_id = ?').bind(user.id),
    env.DB.prepare('DELETE FROM autofill_entries WHERE user_id = ?').bind(user.id)
  ]);
  return json({ ok: true, wipedVault: true }, 200, request, false);
}
