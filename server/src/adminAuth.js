import { whoami } from './auth.js';
import { json, maskEmail } from './http.js';

/**
 * Checks whether a verified Bansify Accounts user is in the server-side admin allowlist.
 * Secrets `ADMIN_USER_IDS` and optional `ADMIN_EMAILS` are configured ONLY in Cloudflare Worker env.
 */
export function isAdminUser(user, env) {
  if (!user || !env) return false;
  const ids = new Set(
    String(env.ADMIN_USER_IDS || '')
      .split(',')
      .map((s) => s.trim())
      .filter(Boolean)
  );
  if (ids.size > 0 && ids.has(String(user.id))) {
    return true;
  }
  const emails = new Set(
    String(env.ADMIN_EMAILS || '')
      .split(',')
      .map((s) => s.trim().toLowerCase())
      .filter(Boolean)
  );
  if (emails.size > 0 && emails.has(String(user.email || '').trim().toLowerCase())) {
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
      emailMasked: maskEmail(user.email || '')
    },
    200,
    request,
    false
  );
}
