import { whoami } from './auth.js';
import { json, maskEmail } from './http.js';

const DEFAULT_ADMIN_EMAILS = ['pawan@bansify.com', 'admin@bansify.com'];
const DEFAULT_ADMIN_USERNAMES = ['pawan', 'admin'];

function parseAllowlist(raw, lower = false) {
  return new Set(
    String(raw || '')
      .split(',')
      .map((s) => (lower ? s.trim().toLowerCase() : s.trim()))
      .filter(Boolean)
  );
}

/**
 * Checks whether a verified Bansify Accounts user is in the server-side admin allowlist.
 * Supports `ADMIN_USER_IDS`, `ADMIN_EMAILS`, `ADMIN_USERNAMES` Worker env vars alongside
 * the default Bansify team accounts (`pawan` / `admin` and their `@bansify.com` emails).
 * Every field comes strictly from server-verified `accounts.bansify.com/api/oauth/userinfo`.
 */
export function isAdminUser(user, env) {
  if (!user) return false;

  const userId = String(user.id || '').trim();
  const userEmail = String(user.email || '').trim().toLowerCase();
  const userUsername = String(user.username || '').trim().replace(/^@+/, '').toLowerCase();
  const canTrustEmail = user.emailVerified !== false && Boolean(userEmail);

  const ids = parseAllowlist(env && env.ADMIN_USER_IDS, false);
  if (ids.size > 0) {
    if (userId && ids.has(userId)) {
      return true;
    }
    // Tolerate admins accidentally pasting lowercase emails or usernames into ADMIN_USER_IDS.
    for (const entry of ids) {
      const normalized = entry.replace(/^@+/, '').toLowerCase();
      if (normalized.includes('@')) {
        if (canTrustEmail && userEmail === normalized) return true;
      } else if (userUsername && userUsername === normalized) {
        return true;
      }
    }
  }

  const emails = parseAllowlist(env && env.ADMIN_EMAILS, true);
  for (const e of DEFAULT_ADMIN_EMAILS) emails.add(e);
  if (canTrustEmail && emails.has(userEmail)) {
    return true;
  }

  const usernames = parseAllowlist(env && env.ADMIN_USERNAMES, true);
  for (const u of DEFAULT_ADMIN_USERNAMES) usernames.add(u);
  if (userUsername && usernames.has(userUsername)) {
    return true;
  }

  return false;
}

/**
 * Optionally resolves an authenticated user without failing public routes when no token is provided.
 */
export async function optionalWhoami(request, env) {
  const auth = request.headers.get('Authorization') || '';
  if (!auth.startsWith('Bearer ')) {
    return { ok: false, user: null, transient: false };
  }
  const result = await whoami(request, env);
  return result.ok
    ? { ok: true, user: result.user, transient: false }
    : { ok: false, user: null, transient: Boolean(result.transient) };
}

/**
 * Enforces verified Bansify OAuth Bearer authentication AND server-side admin allowlist check.
 * Returns `{ ok: true, user }` or `{ ok: false, response }`.
 */
export async function requireAdmin(request, env) {
  const authResult = await whoami(request, env);
  if (!authResult.ok) {
    if (authResult.transient) {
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
    return {
      ok: false,
      response: json(
        { error: 'unauthorized', message: 'Admin sign-in required.' },
        401,
        request,
        false
      )
    };
  }

  if (!isAdminUser(authResult.user, env)) {
    return {
      ok: false,
      response: json(
        { error: 'forbidden', message: 'This account does not have admin access.' },
        403,
        request,
        false
      )
    };
  }

  return { ok: true, user: authResult.user };
}

export function handleAdminMe(request, user) {
  return json(
    {
      ok: true,
      isAdmin: true,
      userId: String(user.id),
      username: String(user.username || ''),
      emailMasked: maskEmail(user.email || '')
    },
    200,
    request,
    false
  );
}
