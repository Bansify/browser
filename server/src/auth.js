import {
  AUTH_FETCH_TIMEOUT_MS,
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

/**
 * Verifies the Bearer token against Bansify Accounts (`userinfo`).
 * Distinguishes invalid/revoked tokens (`transient: false` -> HTTP 401) from
 * upstream outages, timeouts, or 5xx responses (`transient: true` -> HTTP 503).
 * Never logs raw tokens or email addresses.
 */
export async function whoami(request) {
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

  const controller = typeof AbortController !== 'undefined' ? new AbortController() : null;
  const timeoutId = controller
    ? setTimeout(() => controller.abort(), AUTH_FETCH_TIMEOUT_MS)
    : null;

  let res;
  try {
    res = await fetch(USERINFO_URL, {
      headers: {
        Authorization: auth,
        Accept: 'application/json',
        'User-Agent': WORKER_USER_AGENT
      },
      signal: controller ? controller.signal : undefined
    });
  } catch (err) {
    console.error('whoami_fetch_error', err && err.name ? err.name : 'network_error');
    whoamiCache.delete(cacheKey);
    return { ok: false, transient: true };
  } finally {
    if (timeoutId !== null) clearTimeout(timeoutId);
  }

  if (!res.ok) {
    if (res.status === 401 || res.status === 403) {
      cacheWhoami(cacheKey, null, now + WHOAMI_NEG_CACHE_TTL_MS);
      return { ok: false, transient: false };
    }
    whoamiCache.delete(cacheKey);
    return { ok: false, transient: true };
  }

  let body;
  try {
    body = await res.json();
  } catch (e) {
    whoamiCache.delete(cacheKey);
    return { ok: false, transient: true };
  }

  const id = body && (body.sub || body.id || body.user_id);
  if (!id) return { ok: false, transient: false };
  const user = { id: String(id), email: String(body.email || '') };

  cacheWhoami(cacheKey, user, now + WHOAMI_CACHE_TTL_MS);
  return { ok: true, user };
}
