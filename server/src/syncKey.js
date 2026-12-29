import { generatePrefixedId, getClientIp, hmacSha256Hex, json, readJsonObject, sha256Hex } from './http.js';
import { checkWindowBucketLimit } from './rateLimit.js';

const MAX_KEY_BODY_BYTES = 4 * 1024;
const MAX_ATTEMPTS_DEFAULT = 10;
const SOFT_LOCK_THRESHOLD = 5;
const SOFT_LOCK_MS = 15 * 60 * 1000;
const HARD_LOCK_THRESHOLD = 8;
const HARD_LOCK_MS = 60 * 60 * 1000;
const DEFAULT_KDF_ALGO = 'pbkdf2-sha256';
const DEFAULT_KDF_ITERATIONS = 210_000;
const MIN_KDF_ITERATIONS = 100_000;
const MAX_KDF_ITERATIONS = 1_000_000;
const ALLOWED_KDF_ALGOS = new Set([DEFAULT_KDF_ALGO]);
const WIPE_CONFIRM_HEADER = 'X-Confirm-Vault-Wipe';
const WIPE_CONFIRM_VALUE = 'WIPE_MY_SYNC_VAULT';

const SYNC_KEY_WINDOW_MS = 60 * 1000;
const SYNC_KEY_MAX_BUCKETS = 5_000;
const SYNC_KEY_MAX_ATTEMPTS_PER_MIN = 15;
const SYNC_KEY_RESET_WINDOW_MS = 10 * 60 * 1000;
const SYNC_KEY_MAX_RESETS_PER_WINDOW = 3;

const syncKeyUserBuckets = new Map();
const syncKeyIpBuckets = new Map();
const syncKeyResetBuckets = new Map();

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

function resolvePepper(env) {
  const raw = env && typeof env.SYNC_PIN_PEPPER === 'string' ? env.SYNC_PIN_PEPPER.trim() : '';
  return raw.length > 0 ? raw : '';
}

function normalizeKdfAlgo(raw) {
  const clean = String(raw || DEFAULT_KDF_ALGO).trim().toLowerCase();
  return ALLOWED_KDF_ALGOS.has(clean) ? clean : null;
}

function normalizeKdfIterations(raw) {
  if (raw == null || raw === '') return DEFAULT_KDF_ITERATIONS;
  const n = Number(raw);
  if (!Number.isInteger(n) || n < MIN_KDF_ITERATIONS || n > MAX_KDF_ITERATIONS) return null;
  return n;
}

async function computeLegacyVerifierV1(userId, clientPinAuthHash) {
  return sha256Hex(`sync_pin_v1:${userId}:${clientPinAuthHash.trim()}`);
}

async function computePepperedVerifierV2(pepper, userId, clientPinAuthHash) {
  return hmacSha256Hex(pepper, `sync_pin_v2:${userId}:${clientPinAuthHash.trim()}`);
}

async function computeNewVerifier(env, userId, clientPinAuthHash) {
  const pepper = resolvePepper(env);
  if (pepper) {
    return {
      verifierHash: await computePepperedVerifierV2(pepper, userId, clientPinAuthHash),
      verifierVersion: 2
    };
  }
  return {
    verifierHash: await computeLegacyVerifierV1(userId, clientPinAuthHash),
    verifierVersion: 1
  };
}

async function verifyProofAgainstRow(env, userId, row, clientPinAuthHash) {
  const storedHash = String(row.verifier_hash || '');
  const storedVersion = Number(row.verifier_version) || 1;
  const pepper = resolvePepper(env);
  if (storedVersion === 2) {
    if (!pepper) {
      return { ok: false, missingPepper: true, shouldUpgradeToV2: false };
    }
    const candidate = await computePepperedVerifierV2(pepper, userId, clientPinAuthHash);
    return {
      ok: timingSafeEqualHex(candidate, storedHash),
      missingPepper: false,
      shouldUpgradeToV2: false
    };
  }
  const legacyCandidate = await computeLegacyVerifierV1(userId, clientPinAuthHash);
  const ok = timingSafeEqualHex(legacyCandidate, storedHash);
  return {
    ok,
    missingPepper: false,
    shouldUpgradeToV2: ok && Boolean(pepper)
  };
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

function kdfMeta(row) {
  return {
    kdfAlgo: String(row.kdf_algo || DEFAULT_KDF_ALGO),
    kdfIterations: Number(row.kdf_iterations) || DEFAULT_KDF_ITERATIONS,
    verifierVersion: Number(row.verifier_version) || 1
  };
}

async function readVaultRow(env, userId) {
  return env.DB.prepare(
    'SELECT user_id, wrapped_key, salt, iv, verifier_hash, version, kdf_algo, kdf_iterations, ' +
    'verifier_version, failed_attempts, max_attempts, locked_until, permanently_locked, updated_at ' +
    'FROM sync_key_vault WHERE user_id = ?'
  ).bind(userId).first();
}

/**
 * Atomically claims one verification attempt in D1 BEFORE checking the PIN proof.
 * Prevents parallel unlock/change requests from racing past the 10-attempt limit.
 */
async function claimAttemptAtomically(env, userId, now) {
  const res = await env.DB.prepare(
    'UPDATE sync_key_vault ' +
    'SET failed_attempts = failed_attempts + 1, ' +
    'locked_until = CASE ' +
    '  WHEN (failed_attempts + 1) >= max_attempts THEN 0 ' +
    `  WHEN (failed_attempts + 1) >= ${HARD_LOCK_THRESHOLD} THEN ? ` +
    `  WHEN (failed_attempts + 1) >= ${SOFT_LOCK_THRESHOLD} THEN ? ` +
    '  ELSE 0 ' +
    'END, ' +
    'permanently_locked = CASE WHEN (failed_attempts + 1) >= max_attempts THEN 1 ELSE 0 END, ' +
    'updated_at = ? ' +
    'WHERE user_id = ? ' +
    '  AND permanently_locked = 0 ' +
    '  AND locked_until <= ? ' +
    '  AND failed_attempts < max_attempts'
  ).bind(now + HARD_LOCK_MS, now + SOFT_LOCK_MS, now, userId, now).run();
  const changes = Number((res && res.meta && res.meta.changes) || 0);
  return changes === 1;
}

async function writeAuditEvent(env, userId, action, request, now) {
  try {
    const ipHash = (await sha256Hex('sync_key_ip:' + getClientIp(request))).slice(0, 24);
    await env.DB.prepare(
      'INSERT INTO sync_key_audit_log (id, user_id, action, ip_hash, created_at) VALUES (?, ?, ?, ?, ?)'
    ).bind(generatePrefixedId('sk', now), userId, action, ipHash, now).run();
  } catch (err) {
    console.error('sync_key_audit_error', action, err && err.message ? err.message : 'unknown');
  }
}

function checkSyncKeyRate(userId, request, now) {
  const userRate = checkWindowBucketLimit(
    syncKeyUserBuckets,
    SYNC_KEY_MAX_BUCKETS,
    SYNC_KEY_MAX_ATTEMPTS_PER_MIN,
    SYNC_KEY_WINDOW_MS,
    userId,
    now
  );
  if (!userRate.allowed) return userRate;
  return checkWindowBucketLimit(
    syncKeyIpBuckets,
    SYNC_KEY_MAX_BUCKETS,
    SYNC_KEY_MAX_ATTEMPTS_PER_MIN,
    SYNC_KEY_WINDOW_MS,
    getClientIp(request),
    now
  );
}

function lockDeniedResponse(row, now, request) {
  const state = lockState(row, now);
  if (state.permanentlyLocked) {
    return json(
      { error: 'pin_permanently_locked', message: 'Too many wrong attempts. Reset Sync PIN vault to start fresh.', ...state },
      423,
      request,
      false
    );
  }
  return json(
    { error: 'pin_cooldown', message: 'Too many wrong attempts. Please wait before trying again.', ...state },
    429,
    request,
    false,
    state.retryAfterSec > 0 ? { 'Retry-After': String(state.retryAfterSec) } : {}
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
  const pepperProtected = Boolean(resolvePepper(env));

  if (path === '/v1/sync/key/status' && request.method === 'GET') {
    const row = await readVaultRow(env, user.id);
    if (!row) {
      return json(
        { ok: true, exists: false, maxAttempts: MAX_ATTEMPTS_DEFAULT, pepperProtected },
        200,
        request,
        false
      );
    }
    return json(
      {
        ok: true,
        exists: true,
        version: Number(row.version) || 1,
        updatedAt: Number(row.updated_at) || 0,
        pepperProtected,
        ...kdfMeta(row),
        ...lockState(row, now)
      },
      200,
      request,
      false
    );
  }

  if (path === '/v1/sync/key/params' && request.method === 'GET') {
    const rate = checkSyncKeyRate(user.id, request, now);
    if (!rate.allowed) {
      return json(
        { error: 'rate_limited', message: 'Too many Sync PIN requests. Please wait and try again.' },
        429,
        request,
        false,
        { 'Retry-After': String(rate.retryAfterSec) }
      );
    }
    const row = await readVaultRow(env, user.id);
    if (!row) {
      return json({ error: 'key_not_found', message: 'No Sync PIN vault found.' }, 404, request, false);
    }
    const state = lockState(row, now);
    if (state.permanentlyLocked || state.lockedUntil > 0) {
      return lockDeniedResponse(row, now, request);
    }
    return json(
      {
        ok: true,
        salt: String(row.salt),
        version: Number(row.version) || 1,
        pepperProtected,
        ...kdfMeta(row),
        ...state
      },
      200,
      request,
      false
    );
  }

  if (path === '/v1/sync/key' && request.method === 'PUT') {
    const rate = checkSyncKeyRate(user.id, request, now);
    if (!rate.allowed) {
      return json(
        { error: 'rate_limited', message: 'Too many Sync PIN requests. Please wait and try again.' },
        429,
        request,
        false,
        { 'Retry-After': String(rate.retryAfterSec) }
      );
    }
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
    const kdfAlgo = normalizeKdfAlgo(body.kdfAlgo);
    const kdfIterations = normalizeKdfIterations(body.kdfIterations);
    if (
      !isValidToken(wrappedKey, 32, 512) ||
      !isValidToken(salt, 16, 128) ||
      !isValidToken(iv, 12, 64) ||
      !isValidToken(pinAuthHash, 32, 128) ||
      !kdfAlgo ||
      kdfIterations === null
    ) {
      return json({ error: 'invalid_payload', message: 'Invalid encrypted key envelope.' }, 400, request, false);
    }
    const { verifierHash, verifierVersion } = await computeNewVerifier(env, user.id, pinAuthHash);
    await env.DB.prepare(
      'INSERT INTO sync_key_vault ' +
      '(user_id, wrapped_key, salt, iv, verifier_hash, version, kdf_algo, kdf_iterations, verifier_version, ' +
      'failed_attempts, max_attempts, locked_until, permanently_locked, updated_at) ' +
      'VALUES (?, ?, ?, ?, ?, 1, ?, ?, ?, 0, ?, 0, 0, ?)'
    ).bind(
      user.id, wrappedKey, salt, iv, verifierHash, kdfAlgo, kdfIterations,
      verifierVersion, MAX_ATTEMPTS_DEFAULT, now
    ).run();
    await writeAuditEvent(env, user.id, 'create', request, now);

    return json(
      { ok: true, version: 1, maxAttempts: MAX_ATTEMPTS_DEFAULT, kdfAlgo, kdfIterations, verifierVersion, pepperProtected, updatedAt: now },
      200,
      request,
      false
    );
  }

  if (path === '/v1/sync/key/unlock' && request.method === 'POST') {
    const rate = checkSyncKeyRate(user.id, request, now);
    if (!rate.allowed) {
      return json(
        { error: 'rate_limited', message: 'Too many unlock attempts. Please wait and try again.' },
        429,
        request,
        false,
        { 'Retry-After': String(rate.retryAfterSec) }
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
    const row = await readVaultRow(env, user.id);
    if (!row) {
      return json({ error: 'key_not_found', message: 'No Sync PIN vault found.' }, 404, request, false);
    }
    const claimed = await claimAttemptAtomically(env, user.id, now);
    if (!claimed) {
      const latest = await readVaultRow(env, user.id);
      if (!latest) {
        return json({ error: 'key_not_found', message: 'No Sync PIN vault found.' }, 404, request, false);
      }
      return lockDeniedResponse(latest, now, request);
    }
    const check = await verifyProofAgainstRow(env, user.id, row, pinAuthHash);
    if (check.missingPepper) {
      return json(
        { error: 'server_misconfigured', message: 'Sync PIN verification secret is temporarily unavailable.' },
        503,
        request,
        false
      );
    }
    if (!check.ok) {
      const after = await readVaultRow(env, user.id);
      const next = lockState(after || row, now);
      await writeAuditEvent(env, user.id, 'unlock_fail', request, now);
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

    if (check.shouldUpgradeToV2) {
      const upgraded = await computeNewVerifier(env, user.id, pinAuthHash);
      await env.DB.prepare(
        'UPDATE sync_key_vault SET verifier_hash = ?, verifier_version = ?, ' +
        'failed_attempts = 0, locked_until = 0, permanently_locked = 0, updated_at = ? WHERE user_id = ?'
      ).bind(upgraded.verifierHash, upgraded.verifierVersion, now, user.id).run();
    } else {
      await env.DB.prepare(
        'UPDATE sync_key_vault SET failed_attempts = 0, locked_until = 0, permanently_locked = 0, updated_at = ? WHERE user_id = ?'
      ).bind(now, user.id).run();
    }
    await writeAuditEvent(env, user.id, 'unlock_ok', request, now);

    return json(
      {
        ok: true,
        wrappedKey: String(row.wrapped_key),
        salt: String(row.salt),
        iv: String(row.iv),
        version: Number(row.version) || 1,
        pepperProtected,
        ...kdfMeta(row)
      },
      200,
      request,
      false
    );
  }

  if (path === '/v1/sync/key/change' && request.method === 'POST') {
    const rate = checkSyncKeyRate(user.id, request, now);
    if (!rate.allowed) {
      return json(
        { error: 'rate_limited', message: 'Too many PIN change attempts. Please wait and try again.' },
        429,
        request,
        false,
        { 'Retry-After': String(rate.retryAfterSec) }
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
    const kdfAlgo = normalizeKdfAlgo(body.kdfAlgo);
    const kdfIterations = normalizeKdfIterations(body.kdfIterations);
    if (
      !isValidToken(currentPinAuthHash, 32, 128) ||
      !isValidToken(wrappedKey, 32, 512) ||
      !isValidToken(salt, 16, 128) ||
      !isValidToken(iv, 12, 64) ||
      !isValidToken(newPinAuthHash, 32, 128) ||
      !kdfAlgo ||
      kdfIterations === null
    ) {
      return json({ error: 'invalid_payload', message: 'Invalid PIN change payload.' }, 400, request, false);
    }
    const row = await readVaultRow(env, user.id);
    if (!row) {
      return json({ error: 'key_not_found', message: 'No Sync PIN vault found.' }, 404, request, false);
    }
    const claimed = await claimAttemptAtomically(env, user.id, now);
    if (!claimed) {
      const latest = await readVaultRow(env, user.id);
      if (!latest) {
        return json({ error: 'key_not_found', message: 'No Sync PIN vault found.' }, 404, request, false);
      }
      return lockDeniedResponse(latest, now, request);
    }
    const check = await verifyProofAgainstRow(env, user.id, row, currentPinAuthHash);
    if (check.missingPepper) {
      return json(
        { error: 'server_misconfigured', message: 'Sync PIN verification secret is temporarily unavailable.' },
        503,
        request,
        false
      );
    }
    if (!check.ok) {
      const after = await readVaultRow(env, user.id);
      const next = lockState(after || row, now);
      await writeAuditEvent(env, user.id, 'change_fail', request, now);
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
    const { verifierHash, verifierVersion } = await computeNewVerifier(env, user.id, newPinAuthHash);
    const nextVersion = (Number(row.version) || 1) + 1;
    await env.DB.prepare(
      'UPDATE sync_key_vault SET wrapped_key = ?, salt = ?, iv = ?, verifier_hash = ?, version = ?, ' +
      'kdf_algo = ?, kdf_iterations = ?, verifier_version = ?, ' +
      'failed_attempts = 0, locked_until = 0, permanently_locked = 0, updated_at = ? WHERE user_id = ?'
    ).bind(
      wrappedKey, salt, iv, verifierHash, nextVersion,
      kdfAlgo, kdfIterations, verifierVersion, now, user.id
    ).run();
    await writeAuditEvent(env, user.id, 'change_ok', request, now);

    return json(
      { ok: true, version: nextVersion, kdfAlgo, kdfIterations, verifierVersion, pepperProtected, updatedAt: now },
      200,
      request,
      false
    );
  }

  if (path === '/v1/sync/key' && request.method === 'DELETE') {
    const resetRate = checkWindowBucketLimit(
      syncKeyResetBuckets,
      SYNC_KEY_MAX_BUCKETS,
      SYNC_KEY_MAX_RESETS_PER_WINDOW,
      SYNC_KEY_RESET_WINDOW_MS,
      user.id,
      now
    );
    if (!resetRate.allowed) {
      return json(
        { error: 'rate_limited', message: 'Too many vault reset attempts. Please try again later.' },
        429,
        request,
        false,
        { 'Retry-After': String(resetRate.retryAfterSec) }
      );
    }
    const wipeVault = url.searchParams.get('wipeVault') === '1';
    if (wipeVault) {
      const confirmHeader = String(request.headers.get(WIPE_CONFIRM_HEADER) || '').trim();
      if (confirmHeader !== WIPE_CONFIRM_VALUE) {
        return json(
          { error: 'confirmation_required', message: 'Explicit confirmation is required to wipe your encrypted sync vault.' },
          400,
          request,
          false
        );
      }
    }
    const stmts = [
      env.DB.prepare('DELETE FROM sync_key_vault WHERE user_id = ?').bind(user.id)
    ];
    if (wipeVault) {
      stmts.push(env.DB.prepare('DELETE FROM credentials WHERE user_id = ?').bind(user.id));
      stmts.push(env.DB.prepare('DELETE FROM autofill_entries WHERE user_id = ?').bind(user.id));
    }
    await env.DB.batch(stmts);
    await writeAuditEvent(env, user.id, wipeVault ? 'wipe_vault' : 'reset', request, now);
    return json({ ok: true, wipedVault: wipeVault }, 200, request, false);
  }

  return json({ error: 'method_not_allowed' }, 405, request, false);
}
