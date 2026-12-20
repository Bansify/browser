import {
  MAX_REPORT_BODY_BYTES,
  RATE_WINDOW_MS,
  REPORT_ACTIVE_ENGINES,
  REPORT_CATEGORIES,
  REPORT_CATEGORY_SET,
  REPORT_ENGINE_VARIANTS,
  REPORT_KINDS,
  REPORT_STATUSES,
  REPORT_SUBMIT_MAX_BUCKETS,
  REPORT_SUBMIT_MAX_REQUESTS,
  REPORT_SUBMIT_WINDOW_MS
} from './config.js';
import {
  escapeLikeQuery,
  generateReportId,
  getClientIp,
  json,
  readJsonObject,
  sanitizeMetaToken,
  sanitizeReportText,
  sha256Hex
} from './http.js';
import {
  checkWindowBucketLimit,
  isWindowBucketLimited,
  pruneExpiringMap,
  recentReportFingerprints,
  recentUpvotes,
  reportSubmitBuckets,
  reportUpvoteBuckets
} from './rateLimit.js';
import { optionalWhoami } from './adminAuth.js';
import { ensureCommunityReportsSchema } from './schema.js';

export function isPublicReportsRoute(pathname) {
  return pathname === '/v1/reports' || /^\/v1\/reports\/rep_[a-z0-9_]{6,40}\/upvote$/i.test(pathname);
}

export async function handleCommunityReports(request, env, url, now) {
  await ensureCommunityReportsSchema(env.DB);

  // GET /v1/reports — public categorized listing for browser.bansify.com and clients
  if (url.pathname === '/v1/reports' && request.method === 'GET') {
    const rawKind = (url.searchParams.get('kind') || 'all').trim().toLowerCase();
    const rawCategory = (url.searchParams.get('category') || 'all').trim().toLowerCase();
    const rawStatus = (url.searchParams.get('status') || 'all').trim().toLowerCase();
    const rawSort = (url.searchParams.get('sort') || 'newest').trim().toLowerCase();
    const rawQ = sanitizeReportText(url.searchParams.get('q') || '', 80, false);

    const limit = Math.min(100, Math.max(1, parseInt(url.searchParams.get('limit') || '40', 10) || 40));
    const offset = Math.min(5000, Math.max(0, parseInt(url.searchParams.get('offset') || '0', 10) || 0));

    const whereClauses = [];
    const params = [];

    if (rawKind !== 'all' && REPORT_KINDS.has(rawKind)) {
      whereClauses.push('kind = ?');
      params.push(rawKind);
    }
    if (rawCategory !== 'all' && REPORT_CATEGORY_SET.has(rawCategory)) {
      whereClauses.push('category = ?');
      params.push(rawCategory);
    }
    if (rawStatus !== 'all' && REPORT_STATUSES.has(rawStatus)) {
      whereClauses.push('status = ?');
      params.push(rawStatus);
    }
    if (rawQ) {
      const pattern = '%' + escapeLikeQuery(rawQ.toLowerCase()) + '%';
      whereClauses.push("(LOWER(title) LIKE ? ESCAPE '\\' OR LOWER(description) LIKE ? ESCAPE '\\')");
      params.push(pattern, pattern);
    }

    const whereSql = whereClauses.length ? (' WHERE ' + whereClauses.join(' AND ')) : '';
    const orderSql = rawSort === 'top'
      ? ' ORDER BY upvotes DESC, created_at DESC'
      : ' ORDER BY created_at DESC';

    const listQuery = env.DB.prepare(
      'SELECT id, kind, category, title, description, status, source, app_version, ' +
      'engine_variant, active_engine, android_version, upvotes, resolution_note, ' +
      'fixed_in_version, comment_count, created_at, updated_at ' +
      'FROM community_reports' + whereSql + orderSql + ' LIMIT ? OFFSET ?'
    ).bind(...params, limit, offset);

    const totalQuery = env.DB.prepare(
      'SELECT COUNT(*) AS total FROM community_reports' + whereSql
    ).bind(...params);

    const aggQuery = env.DB.prepare(
      'SELECT kind, category, status, COUNT(*) AS cnt FROM community_reports GROUP BY kind, category, status'
    );

    const [listRes, totalRes, aggRes] = await env.DB.batch([listQuery, totalQuery, aggQuery]);

    const byKind = { bug: 0, feature: 0 };
    const byCategory = {};
    const byCategoryBug = {};
    const byCategoryFeature = {};
    for (const cat of REPORT_CATEGORIES) {
      byCategory[cat] = 0;
      byCategoryBug[cat] = 0;
      byCategoryFeature[cat] = 0;
    }
    const byStatus = { open: 0, in_progress: 0, planned: 0, fixed: 0, closed: 0 };
    let grandTotal = 0;

    for (const row of (aggRes.results || [])) {
      const cnt = Number(row.cnt) || 0;
      grandTotal += cnt;
      if (Object.prototype.hasOwnProperty.call(byKind, row.kind)) byKind[row.kind] += cnt;
      if (Object.prototype.hasOwnProperty.call(byCategory, row.category)) {
        byCategory[row.category] += cnt;
        if (row.kind === 'bug') byCategoryBug[row.category] += cnt;
        if (row.kind === 'feature') byCategoryFeature[row.category] += cnt;
      }
      if (Object.prototype.hasOwnProperty.call(byStatus, row.status)) byStatus[row.status] += cnt;
    }

    const totalRow = (totalRes.results && totalRes.results[0]) || { total: 0 };

    return json({
      ok: true,
      items: listRes.results || [],
      total: Number(totalRow.total) || 0,
      limit,
      offset,
      counts: {
        total: grandTotal,
        byKind,
        byCategory,
        byCategoryByKind: {
          all: byCategory,
          bug: byCategoryBug,
          feature: byCategoryFeature
        },
        byStatus
      },
      categories: REPORT_CATEGORIES
    }, 200, request, true);
  }

  // POST /v1/reports — anonymous bug report / feature request submission
  if (url.pathname === '/v1/reports' && request.method === 'POST') {
    const ipHash = await sha256Hex('report_submit:' + getClientIp(request));
    const preCheckRate = isWindowBucketLimited(
      reportSubmitBuckets,
      REPORT_SUBMIT_MAX_REQUESTS,
      ipHash,
      now
    );
    if (!preCheckRate.allowed) {
      return json(
        { error: 'rate_limited', message: 'Too many reports submitted. Please try again in a few minutes.' },
        429,
        request,
        true,
        { 'Retry-After': String(preCheckRate.retryAfterSec) }
      );
    }

    const parsed = await readJsonObject(request, MAX_REPORT_BODY_BYTES);
    if (!parsed.ok) {
      return json({ error: parsed.error, message: parsed.message }, parsed.status, request, true);
    }
    const body = parsed.body;

    // Optional honeypot trap for automated spam bots (must stay empty)
    if (body.website && String(body.website).trim().length > 0) {
      return json({ ok: true, id: 'rep_ignored' }, 201, request, true);
    }

    const kind = String(body.kind || '').trim().toLowerCase();
    if (!REPORT_KINDS.has(kind)) {
      return json({ error: 'invalid_kind', message: 'Report type must be bug or feature.' }, 400, request, true);
    }

    const category = String(body.category || 'other').trim().toLowerCase();
    if (!REPORT_CATEGORY_SET.has(category)) {
      return json({ error: 'invalid_category', message: 'Invalid report category.' }, 400, request, true);
    }

    const title = sanitizeReportText(body.title, 120, false);
    if (title.length < 4) {
      return json({ error: 'title_too_short', message: 'Please enter a short summary (at least 4 characters).' }, 400, request, true);
    }

    const description = sanitizeReportText(body.description, 2000, true);
    if (description.length < 10) {
      return json({ error: 'description_too_short', message: 'Please describe the issue or idea (at least 10 characters).' }, 400, request, true);
    }

    const sourceRaw = String(body.source || 'android').trim().toLowerCase();
    const source = sourceRaw === 'web' ? 'web' : 'android';
    const appVersion = sanitizeMetaToken(body.appVersion, 32);
    const engineVariantRaw = String(body.engineVariant || '').trim().toLowerCase();
    const engineVariant = REPORT_ENGINE_VARIANTS.has(engineVariantRaw) ? engineVariantRaw : '';
    const activeEngineRaw = String(body.activeEngine || '').trim().toUpperCase();
    const activeEngine = REPORT_ACTIVE_ENGINES.has(activeEngineRaw) ? activeEngineRaw : '';
    const androidVersion = sanitizeMetaToken(body.androidVersion, 48);

    pruneExpiringMap(recentReportFingerprints, 2000, now);
    const fingerprint = await sha256Hex(ipHash + ':' + kind + ':' + title.toLowerCase());
    const dupUntil = recentReportFingerprints.get(fingerprint);
    if (dupUntil && dupUntil > now) {
      return json(
        { error: 'duplicate_report', message: 'This report was already submitted recently.' },
        409,
        request,
        true
      );
    }

    const submitRate = checkWindowBucketLimit(
      reportSubmitBuckets,
      REPORT_SUBMIT_MAX_BUCKETS,
      REPORT_SUBMIT_MAX_REQUESTS,
      REPORT_SUBMIT_WINDOW_MS,
      ipHash,
      now
    );
    if (!submitRate.allowed) {
      return json(
        { error: 'rate_limited', message: 'Too many reports submitted. Please try again in a few minutes.' },
        429,
        request,
        true,
        { 'Retry-After': String(submitRate.retryAfterSec) }
      );
    }

    const auth = await optionalWhoami(request, env);
    const reporterUserId = auth.ok ? String(auth.user.id) : null;
    const rawFollowToken = String(body.followToken || '').trim();
    const reporterTokenHash = (rawFollowToken.length >= 16 && rawFollowToken.length <= 160)
      ? await sha256Hex('follow:' + rawFollowToken)
      : null;

    const id = generateReportId(now);
    await env.DB.prepare(
      'INSERT INTO community_reports ' +
      '(id, kind, category, title, description, status, source, app_version, engine_variant, active_engine, android_version, upvotes, created_at, reporter_user_id, reporter_token_hash, updated_at) ' +
      'VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?, ?, ?, ?)'
    ).bind(
      id,
      kind,
      category,
      title,
      description,
      'open',
      source,
      appVersion,
      engineVariant,
      activeEngine,
      androidVersion,
      now,
      reporterUserId,
      reporterTokenHash,
      now
    ).run();

    recentReportFingerprints.set(fingerprint, now + 5 * 60 * 1000);

    return json({
      ok: true,
      id,
      report: {
        id,
        kind,
        category,
        title,
        description,
        status: 'open',
        source,
        app_version: appVersion,
        engine_variant: engineVariant,
        active_engine: activeEngine,
        android_version: androidVersion,
        upvotes: 0,
        resolution_note: '',
        fixed_in_version: '',
        comment_count: 0,
        created_at: now,
        updated_at: now
      }
    }, 201, request, true);
  }

  // POST /v1/reports/:id/upvote — anonymous community upvote
  const upvoteMatch = url.pathname.match(/^\/v1\/reports\/(rep_[a-z0-9_]{6,40})\/upvote$/i);
  if (upvoteMatch && request.method === 'POST') {
    const reportId = upvoteMatch[1];
    const ipHash = await sha256Hex('report_upvote:' + getClientIp(request));
    const upvoteRate = checkWindowBucketLimit(
      reportUpvoteBuckets,
      REPORT_SUBMIT_MAX_BUCKETS,
      30,
      RATE_WINDOW_MS,
      ipHash,
      now
    );
    if (!upvoteRate.allowed) {
      return json(
        { error: 'rate_limited' },
        429,
        request,
        true,
        { 'Retry-After': String(upvoteRate.retryAfterSec) }
      );
    }

    pruneExpiringMap(recentUpvotes, 4000, now);
    const voteKey = ipHash + ':' + reportId;
    const existingVote = recentUpvotes.get(voteKey);
    if (existingVote && existingVote > now) {
      const current = await env.DB.prepare(
        'SELECT id, upvotes FROM community_reports WHERE id = ?'
      ).bind(reportId).first();
      if (!current) return json({ error: 'not_found' }, 404, request, true);
      return json({ ok: true, id: current.id, upvotes: Number(current.upvotes) || 0, alreadyVoted: true }, 200, request, true);
    }

    const updated = await env.DB.prepare(
      'UPDATE community_reports SET upvotes = upvotes + 1 WHERE id = ?'
    ).bind(reportId).run();
    const changes = (updated && updated.meta && updated.meta.changes) || 0;
    const row = await env.DB.prepare(
      'SELECT id, upvotes FROM community_reports WHERE id = ?'
    ).bind(reportId).first();
    if (!row || changes === 0) {
      return json({ error: 'not_found' }, 404, request, true);
    }
    recentUpvotes.set(voteKey, now + 60 * 60 * 1000);
    return json({ ok: true, id: row.id, upvotes: Number(row.upvotes) || 0, alreadyVoted: false }, 200, request, true);
  }

  return json({ error: 'method_not_allowed' }, 405, request, true);
}
