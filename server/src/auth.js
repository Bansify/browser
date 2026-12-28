import {
  AUTH_FETCH_TIMEOUT_MS,
  USERINFO_FALLBACK_URL,
  USERINFO_URL,
  WHOAMI_CACHE_MAX_ENTRIES,
  WHOAMI_CACHE_TTL_MS,
  WHOAMI_NEG_CACHE_TTL_MS,
  WORKER_USER_AGENT
} from './config.js';
import { sha256Hex } from './http.js';

const whoamiCache = new Map(); // sha256(token) -> { user | null, expiresAt }

function cacheWhoami(cacheKey, user, expiresAt) {
  if (whoamiCache.size >= WHOAMI_CACHE_MAX_ENTRIES) {
    const firstKey = whoamiCache.keys().next().value;
    if (firstKey) whoamiCache.delete(firstKey);
  }
  whoamiCache.set(cacheKey, { user, expiresAt });
}

function extractSafeErrorCode(bodyText, contentType) {
  if (!bodyText) return '';
  if (contentType.includes('application/json')) {
    try {
      const parsed = JSON.parse(bodyText);
      const code = parsed && typeof parsed.error === 'string' ? parsed.error : '';
      return code.replace(/[^a-zA-Z0-9_.-]/g, '').slice(0, 48);
    } catch (_) {
      return 'invalid_json';
    }
  }
  const cfMatch = bodyText.match(/error\s+code:\s*(\d{3,5})/i);
  if (cfMatch) return `cf_${cfMatch[1]}`;
  return contentType ? contentType.split(';')[0].trim().slice(0, 40) : 'non_json';
}

async function fetchUserinfo(url, auth, env) {
  const controller = typeof AbortController !== 'undefined' ? new AbortController() : null;
  const timeoutId = controller
    ? setTimeout(() => controller.abort(), AUTH_FETCH_TIMEOUT_MS)
    : null;
  const init = {
    headers: {
      Authorization: auth,
      Accept: 'application/json',
      'User-Agent': WORKER_USER_AGENT
    },
    signal: controller ? controller.signal : undefined
  };

  try {
    // Prefer an optional Cloudflare Service Binding (`ACCOUNTS`) to bypass public routing completely.
    const useBinding = env && env.ACCOUNTS && typeof env.ACCOUNTS.fetch === 'function';
    const res = useBinding
      ? await env.ACCOUNTS.fetch(url, init)
      : await fetch(url, init);
    return { ok: true, res };
  } catch (err) {
    console.error('whoami_fetch_error', err && err.name ? err.name : 'network_error');
    return { ok: false, transient: true };
  } finally {
    if (timeoutId !== null) clearTimeout(timeoutId);
  }
}

async function verifyAgainstUrl(url, auth, env) {
  const fetchResult = await fetchUserinfo(url, auth, env);
  if (!fetchResult.ok) return { ok: false, transient: true };

  const res = fetchResult.res;
  if (!res.ok) {
    const contentType = (res.headers.get('content-type') || '').toLowerCase();
    // Only treat genuine JSON OAuth rejections (or HTTP 401) as invalid tokens;
    // HTML 403 challenge/error pages from edge protection are transient.
    if (res.status === 401 || (res.status === 403 && contentType.includes('application/json'))) {
      return { ok: false, transient: false };
    }
    const cfRay = res.headers.get('cf-ray') || '';
    let errorCode = '';
    try {
      const bodyText = await res.text();
      errorCode = extractSafeErrorCode(bodyText, contentType);
    } catch (_) {
      errorCode = 'unreadable_body';
    }
    // Never log tokens, headers, emails, or raw response bodies.
    console.error('whoami_upstream_error', res.status, cfRay, errorCode);
    return { ok: false, transient: true };
  }

  let body;
  try {
    body = await res.json();
  } catch (_) {
    console.error('whoami_parse_error', res.status);
    return { ok: false, transient: true };
  }

  const id = body && (body.sub || body.id || body.user_id);
  if (!id) return { ok: false, transient: false };
  const nestedUser = body && typeof body.user === 'object' && body.user ? body.user : null;
  const rawEmail = body.email || (nestedUser && nestedUser.email) || '';
  const rawUsername =
    body.preferred_username ||
    body.username ||
    body.handle ||
    (nestedUser && (nestedUser.preferred_username || nestedUser.username || nestedUser.handle)) ||
    '';
  const emailVerified =
    body.email_verified === true || Boolean(nestedUser && nestedUser.email_verified === true);
  return {
    ok: true,
    user: {
      id: String(id).trim(),
      email: String(rawEmail || '').trim().toLowerCase(),
      username: String(rawUsername || '').trim().replace(/^@+/, '').toLowerCase(),
      emailVerified
    }
  };
}

/**
 * Verifies the Bearer token against Bansify Accounts (`userinfo`).
 * Uses an optional `env.ACCOUNTS` Service Binding when configured, or standard
 * `fetch()` (requires `global_fetch_strictly_public` for same-zone calls).
 * Distinguishes invalid/revoked tokens (`transient: false` -> HTTP 401) from
 * upstream outages, timeouts, or 5xx/challenge responses (`transient: true` -> HTTP 503).
 * Never logs raw tokens or email addresses.
 */
export async function whoami(request, env) {
  const auth = request.headers.get('Authorization') || '';
  if (!auth.startsWith('Bearer ')) return { ok: false, transient: false };
  const token = auth.slice(7).trim();
  if (!token) return { ok: false, transient: false };

  const now = Date.now();
  const cacheKey = await sha256Hex(token);
  const cached = whoamiCache.get(cacheKey);
  if (cached && cached.expiresAt > now) {
    return cached.user
      ? { ok: true, user: cached.user }
      : { ok: false, transient: false };
  }

  let result = await verifyAgainstUrl(USERINFO_URL, auth, env);
  if (!result.ok && result.transient && USERINFO_FALLBACK_URL && USERINFO_FALLBACK_URL !== USERINFO_URL) {
    result = await verifyAgainstUrl(USERINFO_FALLBACK_URL, auth, env);
  }

  if (result.ok) {
    cacheWhoami(cacheKey, result.user, now + WHOAMI_CACHE_TTL_MS);
    return result;
  }

  if (!result.transient) {
    cacheWhoami(cacheKey, null, now + WHOAMI_NEG_CACHE_TTL_MS);
    return { ok: false, transient: false };
  }

  whoamiCache.delete(cacheKey);
  return { ok: false, transient: true };
}
