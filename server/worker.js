/**
 * Bansify Browser sync, backup, and community reports API — Worker entry point.
 *
 * Deployed as the Cloudflare Worker named `browser` (D1 binding: `DB`) via
 * Cloudflare Workers Builds on push to `main` (root directory: `server`).
 * Route handlers and shared utilities live under `server/src/`.
 */

import { whoami } from './src/auth.js';
import { handleBackupItem, handleBackupList } from './src/backup.js';
import { corsHeaders, json } from './src/http.js';
import { checkPreAuthRateLimit, checkRateLimit } from './src/rateLimit.js';
import { handleCommunityReports, isPublicReportsRoute } from './src/reports.js';
import { ensureSyncSchema } from './src/schema.js';
import { handleMe, handleSyncPull, handleSyncPush } from './src/sync.js';

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const isHealth = url.pathname === '/health';
    const isReports = isPublicReportsRoute(url.pathname);

    if (request.method === 'OPTIONS') {
      return new Response(null, { status: 204, headers: corsHeaders(request, isHealth || isReports) });
    }

    if (isHealth) {
      return json({ ok: true, service: 'browser-sync-backup' }, 200, request, true);
    }

    if (!env || !env.DB) {
      return json(
        { error: 'server_misconfigured', message: 'Sync database binding is unavailable.' },
        503,
        request,
        isReports
      );
    }

    const preAuthNow = Date.now();
    const preAuthRate = checkPreAuthRateLimit(request, preAuthNow);
    if (!preAuthRate.allowed) {
      return json(
        { error: 'rate_limited', message: 'Too many requests. Please wait a moment and try again.' },
        429,
        request,
        isReports,
        { 'Retry-After': String(preAuthRate.retryAfterSec) }
      );
    }

    if (isReports) {
      try {
        return await handleCommunityReports(request, env, url, preAuthNow);
      } catch (err) {
        console.error('community_reports_error', err && err.message ? err.message : 'unknown');
        return json(
          { error: 'server_error', message: 'Temporary server error. Please try again.' },
          500,
          request,
          true
        );
      }
    }

    const authResult = await whoami(request, env);
    if (!authResult.ok) {
      if (authResult.transient) {
        return json(
          { error: 'auth_service_unavailable', message: 'Bansify Accounts is temporarily unavailable. Please try again.' },
          503,
          request,
          false
        );
      }
      return json(
        { error: 'unauthorized', message: 'Your Bansify session is invalid or expired.' },
        401,
        request,
        false
      );
    }
    const user = authResult.user;

    const now = Date.now();
    const rate = checkRateLimit(user.id, now);
    if (!rate.allowed) {
      return json(
        { error: 'rate_limited', message: 'Too many sync requests. Please wait a moment and try again.' },
        429,
        request,
        false,
        { 'Retry-After': String(rate.retryAfterSec) }
      );
    }

    try {
      await ensureSyncSchema(env.DB);
      await env.DB.prepare(
        'INSERT INTO users (id,email,created_at) VALUES (?,?,?) ' +
        'ON CONFLICT(id) DO UPDATE SET email=excluded.email'
      ).bind(user.id, user.email, now).run();

      if (url.pathname === '/v1/me' && request.method === 'GET') {
        return await handleMe(request, env, user);
      }
      if (url.pathname === '/v1/sync/push' && request.method === 'POST') {
        return await handleSyncPush(request, env, user, now);
      }
      if (url.pathname === '/v1/sync/pull' && request.method === 'GET') {
        return await handleSyncPull(request, env, url, user, now);
      }
      if (url.pathname === '/v1/backup' && request.method === 'GET') {
        return await handleBackupList(request, env, user);
      }

      const backupPath = url.pathname.match(/^\/v1\/backup\/([a-zA-Z0-9._-]+)$/);
      if (backupPath) {
        return await handleBackupItem(request, env, user, backupPath[1], now);
      }

      return json({ error: 'not_found' }, 404, request, false);
    } catch (err) {
      console.error('sync_route_error', url.pathname, err && err.message ? err.message : 'unknown');
      return json(
        { error: 'server_error', message: 'Temporary sync server error. Please try again.' },
        500,
        request,
        false
      );
    }
  }
};
