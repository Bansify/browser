import { isAdminUser, optionalWhoami } from './adminAuth.js';
import {
  ADMIN_MUTATION_MAX_BUCKETS,
  ADMIN_MUTATION_MAX_REQUESTS,
  MAX_COMMENT_BODY_BYTES,
  MAX_COMMENT_LEN,
  RATE_WINDOW_MS,
  REPORT_COMMENT_MAX_BUCKETS,
  REPORT_COMMENT_MAX_REQUESTS,
  REPORT_COMMENT_WINDOW_MS,
  REPORT_STATUSES
} from './config.js';
import {
  generatePrefixedId,
  getClientIp,
  json,
  readJsonObject,
  sanitizeMetaToken,
  sanitizeReportText,
  sha256Hex
} from './http.js';
import {
  adminMutationBuckets,
  checkWindowBucketLimit,
  reportCommentBuckets
} from './rateLimit.js';
import { ensureCommunityReportsSchema } from './schema.js';

const STATUS_LABELS = {
  open: 'Open',
  in_progress: 'In Progress',
  planned: 'Planned',
  fixed: 'Fixed',
  closed: 'Closed'
};

export function isReportDetailRoute(pathname) {
  return /^\/v1\/reports\/rep_[a-z0-9_]{6,40}(?:\/comments)?$/i.test(pathname);
}

export function isAdminReportsRoute(pathname) {
  return pathname === '/v1/admin/me' ||
    /^\/v1\/admin\/reports\/rep_[a-z0-9_]{6,40}(?:\/comments(?:\/cmt_[a-z0-9_]{6,40})?)?$/i.test(pathname);
}

function normalizeFollowToken(raw) {
  const token = String(raw || '').trim();
  if (token.length < 16 || token.length > 160) return '';
  return token;
}

async function createNotification(db, {
  reportRow,
  eventType,
  title,
  message,
  newStatus = '',
  fixedInVersion = '',
  now
}) {
  if (!reportRow.reporter_user_id && !reportRow.reporter_token_hash) return;
  const notifId = generatePrefixedId('ntf', now);
  await db.prepare(
    'INSERT INTO report_notifications ' +
    '(id, report_id, recipient_user_id, recipient_token_hash, event_type, title, message, new_status, fixed_in_version, is_read, created_at) ' +
    'VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?)'
  ).bind(
    notifId,
    reportRow.id,
    reportRow.reporter_user_id || null,
    reportRow.reporter_token_hash || null,
    eventType,
    sanitizeReportText(title, 140, false),
    sanitizeReportText(message, 400, false),
    newStatus,
    fixedInVersion,
    now
  ).run();
}

export async function handleGetReportDetail(request, env, reportId) {
  await ensureCommunityReportsSchema(env.DB);
  const auth = await optionalWhoami(request, env);
  const isAdmin = Boolean(auth.ok && isAdminUser(auth.user, env));
  const followToken = normalizeFollowToken(request.headers.get('X-Report-Follow-Token'));
  const followHash = followToken ? await sha256Hex('follow:' + followToken) : '';

  const report = await env.DB.prepare(
    'SELECT id, kind, category, title, description, status, source, app_version, ' +
    'engine_variant, active_engine, android_version, upvotes, resolution_note, ' +
    'fixed_in_version, comment_count, created_at, updated_at, ' +
    'reporter_user_id, reporter_token_hash ' +
    'FROM community_reports WHERE id = ?'
  ).bind(reportId).first();

  if (!report) {
    return json({ error: 'not_found', message: 'Report not found.' }, 404, request, !auth.ok);
  }

  const isReporter = Boolean(
    (auth.ok && report.reporter_user_id && String(report.reporter_user_id) === String(auth.user.id)) ||
    (followHash && report.reporter_token_hash && report.reporter_token_hash === followHash)
  );

  const commentsQuery = isAdmin
    ? env.DB.prepare(
      'SELECT id, report_id, author_role, author_label, body, is_internal, created_at ' +
      'FROM report_comments WHERE report_id = ? ORDER BY created_at ASC LIMIT 200'
    ).bind(reportId)
    : env.DB.prepare(
      'SELECT id, report_id, author_role, author_label, body, is_internal, created_at ' +
      'FROM report_comments WHERE report_id = ? AND is_internal = 0 ORDER BY created_at ASC LIMIT 200'
    ).bind(reportId);

  const commentsRes = await commentsQuery.all();

  const publicReport = {
    id: report.id,
    kind: report.kind,
    category: report.category,
    title: report.title,
    description: report.description,
    status: report.status,
    source: report.source,
    app_version: report.app_version,
    engine_variant: report.engine_variant,
    active_engine: report.active_engine,
    android_version: report.android_version,
    upvotes: Number(report.upvotes) || 0,
    resolution_note: report.resolution_note || '',
    fixed_in_version: report.fixed_in_version || '',
    comment_count: Number(report.comment_count) || 0,
    created_at: Number(report.created_at) || 0,
    updated_at: Number(report.updated_at) || Number(report.created_at) || 0
  };

  return json(
    {
      ok: true,
      report: publicReport,
      comments: (commentsRes.results || []).map((c) => ({
        id: c.id,
        report_id: c.report_id,
        author_role: c.author_role,
        author_label: c.author_label,
        body: c.body,
        is_internal: Boolean(c.is_internal),
        created_at: Number(c.created_at) || 0
      })),
      canReply: isAdmin || isReporter,
      isAdmin,
      isReporter
    },
    200,
    request,
    !auth.ok
  );
}

export async function handleReporterReply(request, env, reportId, now) {
  await ensureCommunityReportsSchema(env.DB);
  const auth = await optionalWhoami(request, env);
  if (auth.transient) {
    return json(
      { error: 'auth_service_unavailable', message: 'Bansify Accounts is temporarily unavailable.' },
      503,
      request,
      false
    );
  }
  const followToken = normalizeFollowToken(request.headers.get('X-Report-Follow-Token'));
  if (!auth.ok && !followToken) {
    return json(
      { error: 'unauthorized', message: 'Reporter verification required to reply.' },
      401,
      request,
      false
    );
  }

  const ipHash = await sha256Hex('report_comment:' + getClientIp(request) + ':' + reportId);
  const rate = checkWindowBucketLimit(
    reportCommentBuckets,
    REPORT_COMMENT_MAX_BUCKETS,
    REPORT_COMMENT_MAX_REQUESTS,
    REPORT_COMMENT_WINDOW_MS,
    ipHash,
    now
  );
  if (!rate.allowed) {
    return json(
      { error: 'rate_limited', message: 'Too many replies posted recently. Please wait a few minutes.' },
      429,
      request,
      false,
      { 'Retry-After': String(rate.retryAfterSec) }
    );
  }

  const report = await env.DB.prepare(
    'SELECT id, reporter_user_id, reporter_token_hash FROM community_reports WHERE id = ?'
  ).bind(reportId).first();
  if (!report) {
    return json({ error: 'not_found', message: 'Report not found.' }, 404, request, false);
  }

  const followHash = followToken ? await sha256Hex('follow:' + followToken) : '';
  const isReporter = Boolean(
    (auth.ok && report.reporter_user_id && String(report.reporter_user_id) === String(auth.user.id)) ||
    (followHash && report.reporter_token_hash && report.reporter_token_hash === followHash)
  );
  if (!isReporter) {
    return json(
      { error: 'forbidden', message: 'Only the original reporter or an admin can reply here.' },
      403,
      request,
      false
    );
  }

  const parsed = await readJsonObject(request, MAX_COMMENT_BODY_BYTES);
  if (!parsed.ok) {
    return json({ error: parsed.error, message: parsed.message }, parsed.status, request, false);
  }
  const bodyText = sanitizeReportText(parsed.body.body, MAX_COMMENT_LEN, true);
  if (bodyText.length < 2) {
    return json({ error: 'comment_too_short', message: 'Reply must be at least 2 characters.' }, 400, request, false);
  }

  const commentId = generatePrefixedId('cmt', now);
  await env.DB.batch([
    env.DB.prepare(
      'INSERT INTO report_comments (id, report_id, author_role, author_label, author_user_id, body, is_internal, created_at) ' +
      'VALUES (?, ?, ?, ?, ?, ?, 0, ?)'
    ).bind(
      commentId,
      reportId,
      'reporter',
      'Reporter',
      auth.ok ? String(auth.user.id) : null,
      bodyText,
      now
    ),
    env.DB.prepare(
      'UPDATE community_reports SET comment_count = comment_count + 1, updated_at = ? WHERE id = ?'
    ).bind(now, reportId)
  ]);

  return json({
    ok: true,
    comment: {
      id: commentId,
      report_id: reportId,
      author_role: 'reporter',
      author_label: 'Reporter',
      body: bodyText,
      is_internal: false,
      created_at: now
    }
  }, 201, request, false);
}

function checkAdminRate(userId, now, request) {
  const rate = checkWindowBucketLimit(
    adminMutationBuckets,
    ADMIN_MUTATION_MAX_BUCKETS,
    ADMIN_MUTATION_MAX_REQUESTS,
    RATE_WINDOW_MS,
    String(userId),
    now
  );
  if (!rate.allowed) {
    return json(
      { error: 'rate_limited', message: 'Too many admin actions. Please slow down.' },
      429,
      request,
      false,
      { 'Retry-After': String(rate.retryAfterSec) }
    );
  }
  return null;
}

export async function handleAdminPatchReport(request, env, user, reportId, now) {
  const limited = checkAdminRate(user.id, now, request);
  if (limited) return limited;
  await ensureCommunityReportsSchema(env.DB);

  const parsed = await readJsonObject(request, MAX_COMMENT_BODY_BYTES);
  if (!parsed.ok) {
    return json({ error: parsed.error, message: parsed.message }, parsed.status, request, false);
  }
  const existing = await env.DB.prepare(
    'SELECT id, title, status, fixed_in_version, resolution_note, reporter_user_id, reporter_token_hash ' +
    'FROM community_reports WHERE id = ?'
  ).bind(reportId).first();
  if (!existing) {
    return json({ error: 'not_found', message: 'Report not found.' }, 404, request, false);
  }

  const nextStatus = parsed.body.status !== undefined
    ? String(parsed.body.status || '').trim().toLowerCase()
    : existing.status;
  if (!REPORT_STATUSES.has(nextStatus)) {
    return json({ error: 'invalid_status', message: 'Invalid status value.' }, 400, request, false);
  }

  const nextFixedVersion = parsed.body.fixedInVersion !== undefined
    ? sanitizeMetaToken(parsed.body.fixedInVersion, 32)
    : (existing.fixed_in_version || '');
  const nextResolutionNote = parsed.body.resolutionNote !== undefined
    ? sanitizeReportText(parsed.body.resolutionNote, 400, false)
    : (existing.resolution_note || '');

  const prevFixedVersion = existing.fixed_in_version || '';
  const statusChanged = nextStatus !== existing.status;
  const fixedVersionChanged = Boolean(nextFixedVersion && nextFixedVersion !== prevFixedVersion);
  const auditId = generatePrefixedId('aud', now);

  await env.DB.batch([
    env.DB.prepare(
      'UPDATE community_reports SET status = ?, fixed_in_version = ?, resolution_note = ?, updated_at = ? WHERE id = ?'
    ).bind(nextStatus, nextFixedVersion, nextResolutionNote, now, reportId),
    env.DB.prepare(
      'INSERT INTO report_audit_log (id, report_id, actor_user_id, action, old_value, new_value, created_at) ' +
      'VALUES (?, ?, ?, ?, ?, ?, ?)'
    ).bind(
      auditId,
      reportId,
      String(user.id),
      'status_change',
      JSON.stringify({ status: existing.status, fixedInVersion: prevFixedVersion }),
      JSON.stringify({ status: nextStatus, fixedInVersion: nextFixedVersion }),
      now
    )
  ]);

  if (statusChanged || fixedVersionChanged) {
    const label = STATUS_LABELS[nextStatus] || nextStatus;
    const isFixed = nextStatus === 'fixed';
    const notifTitle = isFixed && nextFixedVersion
      ? `Fixed in v${nextFixedVersion}`
      : (!statusChanged && fixedVersionChanged
        ? `Fix version updated: v${nextFixedVersion}`
        : `Status updated to ${label}`);
    const notifMsg = nextResolutionNote ||
      (isFixed && nextFixedVersion
        ? `Your report "${existing.title}" has been marked Fixed in v${nextFixedVersion}.`
        : (!statusChanged && fixedVersionChanged
          ? `Your report "${existing.title}" now targets v${nextFixedVersion}.`
          : `Your report "${existing.title}" is now ${label}.`));

    await createNotification(env.DB, {
      reportRow: existing,
      eventType: isFixed ? 'fixed' : 'status_changed',
      title: notifTitle,
      message: notifMsg,
      newStatus: nextStatus,
      fixedInVersion: nextFixedVersion,
      now
    });
  }

  return json({
    ok: true,
    report: {
      id: reportId,
      status: nextStatus,
      fixed_in_version: nextFixedVersion,
      resolution_note: nextResolutionNote,
      updated_at: now
    }
  }, 200, request, false);
}

export async function handleAdminPostComment(request, env, user, reportId, now) {
  const limited = checkAdminRate(user.id, now, request);
  if (limited) return limited;
  await ensureCommunityReportsSchema(env.DB);

  const existing = await env.DB.prepare(
    'SELECT id, title, status, fixed_in_version, reporter_user_id, reporter_token_hash ' +
    'FROM community_reports WHERE id = ?'
  ).bind(reportId).first();
  if (!existing) {
    return json({ error: 'not_found', message: 'Report not found.' }, 404, request, false);
  }

  const parsed = await readJsonObject(request, MAX_COMMENT_BODY_BYTES);
  if (!parsed.ok) {
    return json({ error: parsed.error, message: parsed.message }, parsed.status, request, false);
  }
  const bodyText = sanitizeReportText(parsed.body.body, MAX_COMMENT_LEN, true);
  if (bodyText.length < 2) {
    return json({ error: 'comment_too_short', message: 'Comment must be at least 2 characters.' }, 400, request, false);
  }
  const isInternal = Boolean(parsed.body.isInternal);
  const commentId = generatePrefixedId('cmt', now);
  const auditId = generatePrefixedId('aud', now);

  const statements = [
    env.DB.prepare(
      'INSERT INTO report_comments (id, report_id, author_role, author_label, author_user_id, body, is_internal, created_at) ' +
      'VALUES (?, ?, ?, ?, ?, ?, ?, ?)'
    ).bind(
      commentId,
      reportId,
      'admin',
      'Bansify Team',
      String(user.id),
      bodyText,
      isInternal ? 1 : 0,
      now
    ),
    env.DB.prepare(
      'INSERT INTO report_audit_log (id, report_id, actor_user_id, action, old_value, new_value, created_at) ' +
      'VALUES (?, ?, ?, ?, ?, ?, ?)'
    ).bind(
      auditId,
      reportId,
      String(user.id),
      'comment_add',
      '',
      JSON.stringify({ commentId, isInternal }),
      now
    )
  ];

  if (!isInternal) {
    statements.push(
      env.DB.prepare(
        'UPDATE community_reports SET comment_count = comment_count + 1, updated_at = ? WHERE id = ?'
      ).bind(now, reportId)
    );
  } else {
    statements.push(
      env.DB.prepare('UPDATE community_reports SET updated_at = ? WHERE id = ?').bind(now, reportId)
    );
  }

  await env.DB.batch(statements);

  if (!isInternal) {
    await createNotification(env.DB, {
      reportRow: existing,
      eventType: 'admin_reply',
      title: 'Bansify Team replied',
      message: bodyText.slice(0, 220),
      newStatus: existing.status,
      fixedInVersion: existing.fixed_in_version || '',
      now
    });
  }

  return json({
    ok: true,
    comment: {
      id: commentId,
      report_id: reportId,
      author_role: 'admin',
      author_label: 'Bansify Team',
      body: bodyText,
      is_internal: isInternal,
      created_at: now
    }
  }, 201, request, false);
}

export async function handleAdminDeleteComment(request, env, user, reportId, commentId, now) {
  const limited = checkAdminRate(user.id, now, request);
  if (limited) return limited;
  await ensureCommunityReportsSchema(env.DB);

  const comment = await env.DB.prepare(
    'SELECT id, is_internal FROM report_comments WHERE id = ? AND report_id = ?'
  ).bind(commentId, reportId).first();
  if (!comment) {
    return json({ error: 'not_found', message: 'Comment not found.' }, 404, request, false);
  }

  const auditId = generatePrefixedId('aud', now);
  const statements = [
    env.DB.prepare('DELETE FROM report_comments WHERE id = ? AND report_id = ?').bind(commentId, reportId),
    env.DB.prepare(
      'INSERT INTO report_audit_log (id, report_id, actor_user_id, action, old_value, new_value, created_at) ' +
      'VALUES (?, ?, ?, ?, ?, ?, ?)'
    ).bind(auditId, reportId, String(user.id), 'comment_delete', commentId, '', now)
  ];
  if (!comment.is_internal) {
    statements.push(
      env.DB.prepare(
        'UPDATE community_reports SET comment_count = MAX(0, comment_count - 1), updated_at = ? WHERE id = ?'
      ).bind(now, reportId)
    );
  }
  await env.DB.batch(statements);
  return json({ ok: true, deletedId: commentId }, 200, request, false);
}

export async function handleAdminDeleteReport(request, env, user, reportId, now) {
  const limited = checkAdminRate(user.id, now, request);
  if (limited) return limited;
  await ensureCommunityReportsSchema(env.DB);

  const existing = await env.DB.prepare(
    'SELECT id, title FROM community_reports WHERE id = ?'
  ).bind(reportId).first();
  if (!existing) {
    return json({ error: 'not_found', message: 'Report not found.' }, 404, request, false);
  }

  const auditId = generatePrefixedId('aud', now);
  await env.DB.batch([
    env.DB.prepare('DELETE FROM report_comments WHERE report_id = ?').bind(reportId),
    env.DB.prepare('DELETE FROM report_notifications WHERE report_id = ?').bind(reportId),
    env.DB.prepare('DELETE FROM community_reports WHERE id = ?').bind(reportId),
    env.DB.prepare(
      'INSERT INTO report_audit_log (id, report_id, actor_user_id, action, old_value, new_value, created_at) ' +
      'VALUES (?, ?, ?, ?, ?, ?, ?)'
    ).bind(auditId, reportId, String(user.id), 'report_delete', sanitizeReportText(existing.title, 120, false), '', now)
  ]);
  return json({ ok: true, deletedId: reportId }, 200, request, false);
}
