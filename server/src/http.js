import { ALLOWED_ORIGINS, MAX_ID_LEN } from './config.js';

export function corsHeaders(request, allowPublic) {
  const headers = {
    'Access-Control-Allow-Headers': 'authorization,content-type,x-report-follow-token,x-report-follow-tokens,x-confirm-vault-wipe',
    'Access-Control-Expose-Headers': 'Retry-After',
    'Access-Control-Allow-Methods': 'GET,PUT,POST,PATCH,DELETE,OPTIONS',
    'Vary': 'Origin'
  };
  const origin = request ? (request.headers.get('Origin') || '') : '';
  if (allowPublic) {
    headers['Access-Control-Allow-Origin'] = '*';
  } else if (origin && ALLOWED_ORIGINS.has(origin)) {
    headers['Access-Control-Allow-Origin'] = origin;
  }
  return headers;
}

export function json(data, status, request, allowPublic, extraHeaders) {
  return new Response(JSON.stringify(data), {
    status: status || 200,
    headers: Object.assign(
      {
        'Content-Type': 'application/json',
        'X-Content-Type-Options': 'nosniff',
        'Cache-Control': 'no-store'
      },
      corsHeaders(request, allowPublic),
      extraHeaders || {}
    )
  });
}

export function clampString(value, maxLen) {
  return String(value == null ? '' : value).slice(0, maxLen);
}

export function scopeRecordId(userId, rawId) {
  const clean = clampString(rawId, MAX_ID_LEN).trim();
  if (!clean) return '';
  const prefix = userId + ':';
  return clean.startsWith(prefix) ? clean : prefix + clean;
}

export async function sha256Hex(text) {
  const data = new TextEncoder().encode(text);
  const digest = await crypto.subtle.digest('SHA-256', data);
  return Array.from(new Uint8Array(digest))
    .map(b => b.toString(16).padStart(2, '0'))
    .join('');
}

export async function hmacSha256Hex(secret, text) {
  const enc = new TextEncoder();
  const key = await crypto.subtle.importKey(
    'raw',
    enc.encode(secret),
    { name: 'HMAC', hash: 'SHA-256' },
    false,
    ['sign']
  );
  const sig = await crypto.subtle.sign('HMAC', key, enc.encode(text));
  return Array.from(new Uint8Array(sig))
    .map(b => b.toString(16).padStart(2, '0'))
    .join('');
}

export function getClientIp(request) {
  return (request.headers.get('CF-Connecting-IP') ||
    request.headers.get('X-Forwarded-For') ||
    'unknown').split(',')[0].trim() || 'unknown';
}

export function normalizeClientTimestamp(rawTs, now) {
  const n = Number(rawTs);
  if (!Number.isFinite(n) || n <= 0) return now;
  return Math.min(Math.floor(n), now);
}

export function sanitizeMetaToken(value, maxLen) {
  return String(value || '')
    .replace(/[^\w.\-+() /]/g, '')
    .replace(/\s+/g, ' ')
    .trim()
    .slice(0, maxLen);
}

export function sanitizeReportText(value, maxLen, preserveNewlines) {
  let text = String(value || '').replace(/\r\n?/g, '\n');
  // Strip ASCII control chars other than newline/tab
  text = text.replace(/[\u0000-\u0008\u000B\u000C\u000E-\u001F\u007F]/g, '');
  if (!preserveNewlines) {
    text = text.replace(/\s+/g, ' ');
  } else {
    text = text.replace(/\n{4,}/g, '\n\n\n');
  }
  return text.trim().slice(0, maxLen);
}

export function escapeLikeQuery(raw) {
  return raw.replace(/[\\%_]/g, '\\$&');
}

export function generatePrefixedId(prefix, now) {
  const bytes = new Uint8Array(6);
  crypto.getRandomValues(bytes);
  const randHex = Array.from(bytes).map(b => b.toString(16).padStart(2, '0')).join('');
  return prefix + '_' + Math.floor(now).toString(36) + '_' + randHex;
}

export function generateReportId(now) {
  const bytes = new Uint8Array(4);
  crypto.getRandomValues(bytes);
  const randHex = Array.from(bytes).map(b => b.toString(16).padStart(2, '0')).join('');
  return 'rep_' + Math.floor(now).toString(36) + '_' + randHex;
}

export function maskEmail(rawEmail) {
  const clean = String(rawEmail || '').trim();
  const at = clean.indexOf('@');
  if (at <= 0) return 'admin';
  const local = clean.slice(0, at);
  const domain = clean.slice(at + 1);
  const visible = local.length <= 2 ? local.slice(0, 1) : local.slice(0, 2);
  return `${visible}***@${domain}`;
}

/**
 * Safely reads and validates a JSON object body up to `maxBytes`.
 * Returns `{ ok: true, body }` or `{ ok: false, status, error, message }`.
 */
export async function readJsonObject(request, maxBytes) {
  const contentLength = Number(request.headers.get('Content-Length') || 0);
  if (Number.isFinite(contentLength) && maxBytes > 0 && contentLength > maxBytes) {
    return {
      ok: false,
      status: 413,
      error: 'payload_too_large',
      message: 'Request payload is too large.'
    };
  }
  let rawText;
  try {
    rawText = await request.text();
  } catch (e) {
    return {
      ok: false,
      status: 400,
      error: 'invalid_body',
      message: 'Unable to read request body.'
    };
  }
  if (!rawText || !rawText.trim()) {
    return {
      ok: false,
      status: 400,
      error: 'invalid_body',
      message: 'Request body is required.'
    };
  }
  if (maxBytes > 0 && new TextEncoder().encode(rawText).byteLength > maxBytes) {
    return {
      ok: false,
      status: 413,
      error: 'payload_too_large',
      message: 'Request payload is too large.'
    };
  }
  let body;
  try {
    body = JSON.parse(rawText);
  } catch (e) {
    return {
      ok: false,
      status: 400,
      error: 'invalid_json',
      message: 'Invalid JSON payload.'
    };
  }
  if (!body || typeof body !== 'object' || Array.isArray(body)) {
    return {
      ok: false,
      status: 400,
      error: 'invalid_payload',
      message: 'Invalid JSON object payload.'
    };
  }
  return { ok: true, body };
}
