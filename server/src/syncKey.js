import { json, readJsonObject, sha256Hex } from './http.js';

const MAX_KEY_BODY_BYTES = 4 * 1024;
const MAX_ATTEMPTS_DEFAULT = 10;
const SOFT_LOCK_THRESHOLD = 5;
const SOFT_LOCK_MS = 15 * 60 * 1000;
const HARD_LOCK_THRESHOLD = 8;
const HARD_LOCK_MS = 60 * 60 * 1000;

function isValidToken(value, minLen, maxLen) {
  if (typeof value !== 'string') return false;
  const trimmed = value.trim();
  return trimmed.length >= minLen && trimmed.length <= maxLen && /^[A-Za-z0-9+/_=-]+$/.test(trimmed);
}

function timingSafeEqualHex(a, b) {
  if (typeof a !== 'string' || typeof b !== 'string' || a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) {
    diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  }
  return diff === 0;
}

async function computeServerVerifier(userId, clientPinAuthHash) {
  return sha256Hex(`sync_pin_v1:${userId}:${clientPinAuthHash.trim()}`);
}

function lockState(row, now) {
  const maxAttempts = Number(row.max_attempts) || MAX_ATTEMPTS_DEFAULT;
  const failedAttempts = Number(row.failed_attempts) || 0;
  const lockedUntil = Number(row.locked_until) || 0;
  const permanentlyLocked = Number(row.permanently_locked) === 1;
  const inCooldown = !permanentlyLocked && lockedUntil > now;
  return {
    maxAttempts,
    failedAttempts,
    attemptsRemaining: Math.max(0, maxAttempts - failedAttempts),
    lockedUntil: inCooldown ? lockedUntil : 0,
    retryAfterSec: inCooldown ? Math.max(1, Math.ceil((lockedUntil - now) / 1000)) : 0,
    permanentlyLocked
  };
}

async function readVaultRow(env, userId) {
  return env.DB.prepare(
    'SELECT user_id, wrapped_key, salt, iv, verifier_hash, version, failed_attempts, ' +
    'max_attempts, locked_until, permanently_locked, updated_at ' +
    'FROM sync_key_vault WHERE user_id = ?'
  ).bind(userId).first();
}

async function recordFailedAttempt(env, userId, row, now) {
  const maxAttempts = Number(row.max_attempts) || MAX_ATTEMPTS_DEFAULT;
  const nextFailed = (Number(row.failed_attempts) || 0) + 1;
  let nextLockedUntil = 0;
  let nextPermLocked = 0;
  if (nextFailed >= maxAttempts) {
    nextPermLocked = 1;
  } else if (nextFailed >= HARD_LOCK_THRESHOLD) {
    nextLockedUntil = now + HARD_LOCK_MS;
  } else if (nextFailed >= SOFT_LOCK_THRESHOLD) {
    nextLockedUntil = now + SOFT_LOCK_MS;
  }
  await env.DB.prepare(
    'UPDATE sync_key_vault SET failed_attempts = ?, locked_until = ?, permanently_locked = ?, updated_at = ? ' +
    'WHERE user_id = ?'
  ).bind(nextFailed, nextLockedUntil, nextPermLocked, now, userId).run();

  return lockState(
    {
      max_attempts: maxAttempts,
      failed_attempts: nextFailed,
      locked_until: nextLockedUntil,
      permanently_locked: nextPermLocked
    },
    now
  );
}

export function isSyncKeyRoute(pathname) {
  return pathname === '/v1/sync/key' ||
    pathname === '/v1/sync/key/status' ||
    pathname === '/v1/sync/key/params' ||
    pathname === '/v1/sync/key/unlock' ||
    pathname === '/v1/sync/key/change';
}

export async function handleSyncKeyRoute(request, env, url, user, now) {
  const path = url.pathname;

  if (path === '/v1/sync/key/status' && request.method === 'GET') {
    const row = await readVaultRow(env, user.id);
    if (!row) {
      return json({ ok: true, exists: false, maxAttempts: MAX_ATTEMPTS_DEFAULT }, 200, request, false);
    }
    const state = lockState(row, now);
    return json(
      {
        ok: true,
        exists: true,
        version: Number(row.version) || 1,
        updatedAt: Number(row.updated_at) || 0,
        ...state
      },
      200,
      request,
      false
    );
  }

  if (path === '/v1/sync/key/params' && request.method === 'GET') {
    const row = await readVaultRow(env, user.id);
    if (!row) {
      return json({ error: 'key_not_found', message: 'No Sync PIN vault found.' }, 404, request, false);
    }
    const state = lockState(row, now);
    return json(
      {
        ok: true,
        salt: String(row.salt),
        version: Number(row.version) || 1,
        ...state
      },
      200,
      request,
      false
    );
  }

  if (path === '/v1/sync/key' && request.method === 'PUT') {
    const existing = await readVaultRow(env, user.id);
    if (existing) {
      return json(
        { error: 'key_already_exists', message: 'Sync PIN is already configured. Use change or reset.' },
        409,
        request,
        false
      );
    }
    const parsed = await readJsonObject(request, MAX_KEY_BODY_BYTES);
    if (!parsed.ok) {
      return json({ error: parsed.error, message: parsed.message }, parsed.status, request, false);
    }
    const body = parsed.body;
    const wrappedKey = String(body.wrappedKey || '').trim();
    const salt = String(body.salt || '').trim();
    const iv = String(body.iv || '').trim();
    const pinAuthHash = String(body.pinAuthHash || '').trim();
    if (
      !isValidToken(wrappedKey, 32, 512) ||
      !isValidToken(salt, 16, 128) ||
      !isValidToken(iv, 12, 64) ||
      !isValidToken(pinAuthHash, 32, 128)
    ) {
      return json({ error: 'invalid_payload', message: 'Invalid encrypted key envelope.' }, 400, request, false);
    }
    const verifierHash = await computeServerVerifier(user.id, pinAuthHash);
    await env.DB.prepare(
      'INSERT INTO sync_key_vault ' +
      '(user_id, wrapped_key, salt, iv, verifier_hash, version, failed_attempts, max_attempts, locked_until, permanently_locked, updated_at) ' +
      'VALUES (?, ?, ?, ?, ?, 1, 0, ?, 0, 0, ?)'
    ).bind(user.id, wrappedKey, salt, iv, verifierHash, MAX_ATTEMPTS_DEFAULT, now).run();

    return json(
      { ok: true, version: 1, maxAttempts: MAX_ATTEMPTS_DEFAULT, updatedAt: now },
      200,
      request,
      false
    );
  }

  if (path === '/v1/sync/key/unlock' && request.method === 'POST') {
    const row = await readVaultRow(env, user.id);
    if (!row) {
      return json({ error: 'key_not_found', message: 'No Sync PIN vault found.' }, 404, request, false);
    }
    const current = lockState(row, now);
    if (current.permanentlyLocked) {
      return json(
        { error: 'pin_permanently_locked', message: 'Too many wrong attempts. Reset Sync PIN vault to start fresh.', ...current },
        423,
        request,
        false
      );
    }
    if (current.lockedUntil > 0) {
      return json(
        { error: 'pin_cooldown', message: 'Too many wrong attempts. Please wait before trying again.', ...current },
        429,
        request,
        false,
        { 'Retry-After': String(current.retryAfterSec) }
      );
    }
    const parsed = await readJsonObject(request, MAX_KEY_BODY_BYTES);
    if (!parsed.ok) {
      return json({ error: parsed.error, message: parsed.message }, parsed.status, request, false);
    }
    const pinAuthHash = String(parsed.body.pinAuthHash || '').trim();
    if (!isValidToken(pinAuthHash, 32, 128)) {
      return json({ error: 'invalid_payload', message: 'Invalid PIN proof.' }, 400, request, false);
    }
    const computed = await computeServerVerifier(user.id, pinAuthHash);
    if (!timingSafeEqualHex(computed, String(row.verifier_hash || ''))) {
      const next = await recordFailedAttempt(env, user.id, row, now);
      return json(
        {
          error: next.permanentlyLocked ? 'pin_permanently_locked' : (next.lockedUntil > 0 ? 'pin_cooldown' : 'wrong_pin'),
          message: next.permanentlyLocked
            ? 'Sync PIN locked after too many wrong attempts. Reset vault to create a new PIN.'
            : 'Incorrect Sync PIN.',
          ...next
        },
        next.permanentlyLocked ? 423 : (next.lockedUntil > 0 ? 429 : 403),
        request,
        false,
        next.retryAfterSec > 0 ? { 'Retry-After': String(next.retryAfterSec) } : {}
      );
    }

    await env.DB.prepare(
      'UPDATE sync_key_vault SET failed_attempts = 0, locked_until = 0, updated_at = ? WHERE user_id = ?'
    ).bind(now, user.id).run();

    return json(
      {
        ok: true,
        wrappedKey: String(row.wrapped_key),
        salt: String(row.salt),
        iv: String(row.iv),
        version: Number(row.version) || 1
      },
      200,
      request,
      false
    );
  }

  if (path === '/v1/sync/key/change' && request.method === 'POST') {
    const row = await readVaultRow(env, user.id);
    if (!row) {
      return json({ error: 'key_not_found', message: 'No Sync PIN vault found.' }, 404, request, false);
    }
    const current = lockState(row, now);
    if (current.permanentlyLocked) {
      return json(
        { error: 'pin_permanently_locked', message: 'Sync PIN is permanently locked. Reset vault first.', ...current },
        423,
        request,
        false
      );
    }
    if (current.lockedUntil > 0) {
      return json(
        { error: 'pin_cooldown', message: 'Too many wrong attempts. Please wait before trying again.', ...current },
        429,
        request,
        false,
        { 'Retry-After': String(current.retryAfterSec) }
      );
    }
    const parsed = await readJsonObject(request, MAX_KEY_BODY_BYTES);
    if (!parsed.ok) {
      return json({ error: parsed.error, message: parsed.message }, parsed.status, request, false);
    }
    const body = parsed.body;
    const currentPinAuthHash = String(body.currentPinAuthHash || '').trim();
    const wrappedKey = String(body.wrappedKey || '').trim();
    const salt = String(body.salt || '').trim();
    const iv = String(body.iv || '').trim();
    const newPinAuthHash = String(body.newPinAuthHash || '').trim();
    if (
      !isValidToken(currentPinAuthHash, 32, 128) ||
      !isValidToken(wrappedKey, 32, 512) ||
      !isValidToken(salt, 16, 128) ||
      !isValidToken(iv, 12, 64) ||
      !isValidToken(newPinAuthHash, 32, 128)
    ) {
      return json({ error: 'invalid_payload', message: 'Invalid PIN change payload.' }, 400, request, false);
    }
    const computed = await computeServerVerifier(user.id, currentPinAuthHash);
    if (!timingSafeEqualHex(computed, String(row.verifier_hash || ''))) {
      const next = await recordFailedAttempt(env, user.id, row, now);
      return json(
        {
          error: next.permanentlyLocked ? 'pin_permanently_locked' : (next.lockedUntil > 0 ? 'pin_cooldown' : 'wrong_pin'),
          message: 'Current Sync PIN is incorrect.',
          ...next
        },
        next.permanentlyLocked ? 423 : (next.lockedUntil > 0 ? 429 : 403),
        request,
        false,
        next.retryAfterSec > 0 ? { 'Retry-After': String(next.retryAfterSec) } : {}
      );
    }
    const newVerifier = await computeServerVerifier(user.id, newPinAuthHash);
    const nextVersion = (Number(row.version) || 1) + 1;
    await env.DB.prepare(
      'UPDATE sync_key_vault SET wrapped_key = ?, salt = ?, iv = ?, verifier_hash = ?, version = ?, ' +
      'failed_attempts = 0, locked_until = 0, permanently_locked = 0, updated_at = ? WHERE user_id = ?'
    ).bind(wrappedKey, salt, iv, newVerifier, nextVersion, now, user.id).run();

    return json({ ok: true, version: nextVersion, updatedAt: now }, 200, request, false);
  }

  if (path === '/v1/sync/key' && request.method === 'DELETE') {
    const wipeVault = url.searchParams.get('wipeVault') === '1';
    const stmts = [
      env.DB.prepare('DELETE FROM sync_key_vault WHERE user_id = ?').bind(user.id)
    ];
    if (wipeVault) {
      stmts.push(env.DB.prepare('DELETE FROM credentials WHERE user_id = ?').bind(user.id));
      stmts.push(env.DB.prepare('DELETE FROM autofill_entries WHERE user_id = ?').bind(user.id));
    }
    await env.DB.batch(stmts);
    return json({ ok: true, wipedVault: wipeVault }, 200, request, false);
  }

  return json({ error: 'method_not_allowed' }, 405, request, false);
}
