/**
 * Bansify Browser sync, backup, and community reports API — Worker entry point.
 *
 * Deployed as the Cloudflare Worker named `browser` (D1 binding: `DB`) via
 * Cloudflare Workers Builds on push to `main` (root directory: `server`).
 * Route handlers and shared utilities live under `server/src/`.
 */

import { handleAdminMe, requireAdmin } from './src/adminAuth.js';
import { whoami } from './src/auth.js';
import { handleBackupItem, handleBackupList } from './src/backup.js';
import { corsHeaders, json } from './src/http.js';
import { handleNotifications, isNotificationsRoute } from './src/notifications.js';
import { checkPreAuthRateLimit, checkRateLimit } from './src/rateLimit.js';
import {
  handleAdminDeleteComment,
  handleAdminDeleteReport,
  handleAdminPatchReport,
  handleAdminPostComment,
  handleGetReportDetail,
  handleReporterReply,
  isAdminReportsRoute,
  isReportDetailRoute
} from './src/reportComments.js';
import { handleCommunityReports, isPublicReportsRoute } from './src/reports.js';
import { ensureSyncSchema } from './src/schema.js';
import { handleMe, handleSyncPull, handleSyncPush, handleSyncVaultWipe } from './src/sync.js';
import { handleSyncKeyRoute, isSyncKeyRoute } from './src/syncKey.js';

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const isHealth = url.pathname === '/health';
    const isReports = isPublicReportsRoute(url.pathname);
    const isReportDetail = isReportDetailRoute(url.pathname);
    const isNotif = isNotificationsRoute(url.pathname);
    const isAdminRoute = isAdminReportsRoute(url.pathname);
    const isPublicCors = isHealth || isReports;

    if (request.method === 'OPTIONS') {
      return new Response(null, { status: 204, headers: corsHeaders(request, isPublicCors) });
    }

    if (isHealth) {
      return json({ ok: true, service: 'browser-sync-backup' }, 200, request, true);
    }

    if (!env || !env.DB) {
      return json(
        { error: 'server_misconfigured', message: 'Sync database binding is unavailable.' },
        503,
        request,
        isPublicCors
      );
    }

    const preAuthNow = Date.now();
    const preAuthRate = checkPreAuthRateLimit(request, preAuthNow);
    if (!preAuthRate.allowed) {
      return json(
        { error: 'rate_limited', message: 'Too many requests. Please wait a moment and try again.' },
        429,
        request,
        isPublicCors,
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

    if (isReportDetail) {
      try {
        const commentMatch = url.pathname.match(/^\/v1\/reports\/(rep_[a-z0-9_]{6,40})\/comments$/i);
        if (commentMatch && request.method === 'POST') {
          return await handleReporterReply(request, env, commentMatch[1], preAuthNow);
        }
        const detailMatch = url.pathname.match(/^\/v1\/reports\/(rep_[a-z0-9_]{6,40})$/i);
        if (detailMatch && request.method === 'GET') {
          return await handleGetReportDetail(request, env, detailMatch[1]);
        }
        return json({ error: 'method_not_allowed' }, 405, request, false);
      } catch (err) {
        console.error('report_detail_error', err && err.message ? err.message : 'unknown');
        return json(
          { error: 'server_error', message: 'Temporary server error. Please try again.' },
          500,
          request,
          false
        );
      }
    }

    if (isNotif) {
      try {
        return await handleNotifications(request, env, url);
      } catch (err) {
        console.error('notifications_error', err && err.message ? err.message : 'unknown');
        return json(
          { error: 'server_error', message: 'Temporary server error. Please try again.' },
          500,
          request,
          false
        );
      }
    }

    if (isAdminRoute) {
      try {
        const adminCheck = await requireAdmin(request, env);
        if (!adminCheck.ok) return adminCheck.response;
        const adminUser = adminCheck.user;

        if (url.pathname === '/v1/admin/me' && request.method === 'GET') {
          return handleAdminMe(request, adminUser);
        }
        const delCommentMatch = url.pathname.match(/^\/v1\/admin\/reports\/(rep_[a-z0-9_]{6,40})\/comments\/(cmt_[a-z0-9_]{6,40})$/i);
        if (delCommentMatch && request.method === 'DELETE') {
          return await handleAdminDeleteComment(request, env, adminUser, delCommentMatch[1], delCommentMatch[2], preAuthNow);
        }
        const addCommentMatch = url.pathname.match(/^\/v1\/admin\/reports\/(rep_[a-z0-9_]{6,40})\/comments$/i);
        if (addCommentMatch && request.method === 'POST') {
          return await handleAdminPostComment(request, env, adminUser, addCommentMatch[1], preAuthNow);
        }
        const reportMatch = url.pathname.match(/^\/v1\/admin\/reports\/(rep_[a-z0-9_]{6,40})$/i);
        if (reportMatch && request.method === 'PATCH') {
          return await handleAdminPatchReport(request, env, adminUser, reportMatch[1], preAuthNow);
        }
        if (reportMatch && request.method === 'DELETE') {
          return await handleAdminDeleteReport(request, env, adminUser, reportMatch[1], preAuthNow);
        }
        return json({ error: 'method_not_allowed' }, 405, request, false);
      } catch (err) {
        console.error('admin_route_error', url.pathname, err && err.message ? err.message : 'unknown');
        return json(
          { error: 'server_error', message: 'Temporary server error. Please try again.' },
          500,
          request,
          false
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
      if (url.pathname === '/v1/sync/vault' && request.method === 'DELETE') {
        return await handleSyncVaultWipe(request, env, user, now);
      }
      // Deprecated during Option 2 cutover: account-level Sync PIN vault now lives on accounts.bansify.com/api/sync/key/*
      if (isSyncKeyRoute(url.pathname)) {
        return await handleSyncKeyRoute(request, env, url, user, now);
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
