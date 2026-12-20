export const REPORTS_API_BASE = 'https://api.browser.bansify.com'

export const REPORT_CATEGORIES = [
  { slug: 'geckoview', label: 'GeckoView Engine', short: 'GeckoView' },
  { slug: 'webview', label: 'WebView Engine', short: 'WebView' },
  { slug: 'extensions', label: 'Extensions & Add-ons', short: 'Extensions' },
  { slug: 'ui_home', label: 'Home & UI', short: 'Home & UI' },
  { slug: 'downloads', label: 'Downloads & Media', short: 'Downloads' },
  { slug: 'privacy_adblock', label: 'Privacy & Ad Blocker', short: 'Privacy' },
  { slug: 'sync_account', label: 'Sync & Account', short: 'Sync' },
  { slug: 'performance', label: 'Performance & Crashes', short: 'Performance' },
  { slug: 'other', label: 'Other', short: 'Other' }
]

export const REPORT_CATEGORY_MAP = Object.fromEntries(
  REPORT_CATEGORIES.map((cat) => [cat.slug, cat])
)

export const REPORT_STATUS_META = {
  open: { label: 'Open', tone: 'open' },
  in_progress: { label: 'In Progress', tone: 'progress' },
  planned: { label: 'Planned', tone: 'planned' },
  fixed: { label: 'Fixed', tone: 'fixed' },
  closed: { label: 'Closed', tone: 'closed' }
}

export function categoryLabel(slug) {
  return REPORT_CATEGORY_MAP[slug]?.label || 'Other'
}

export function statusMeta(status) {
  return REPORT_STATUS_META[status] || REPORT_STATUS_META.open
}

export function formatRelativeTime(timestampMs) {
  const ts = Number(timestampMs)
  if (!Number.isFinite(ts) || ts <= 0) return 'Just now'
  const diffSec = Math.max(0, Math.floor((Date.now() - ts) / 1000))
  if (diffSec < 60) return 'Just now'
  const diffMin = Math.floor(diffSec / 60)
  if (diffMin < 60) return `${diffMin}m ago`
  const diffHr = Math.floor(diffMin / 60)
  if (diffHr < 24) return `${diffHr}h ago`
  const diffDay = Math.floor(diffHr / 24)
  if (diffDay < 30) return `${diffDay}d ago`
  return new Date(ts).toLocaleDateString('en-IN', {
    day: 'numeric',
    month: 'short',
    year: 'numeric'
  })
}

export async function fetchReports({
  kind = 'all',
  category = 'all',
  status = 'all',
  q = '',
  sort = 'newest',
  limit = 60,
  offset = 0,
  signal
} = {}) {
  const params = new URLSearchParams()
  if (kind && kind !== 'all') params.set('kind', kind)
  if (category && category !== 'all') params.set('category', category)
  if (status && status !== 'all') params.set('status', status)
  if (q && q.trim()) params.set('q', q.trim())
  if (sort) params.set('sort', sort)
  params.set('limit', String(limit))
  params.set('offset', String(offset))

  const res = await fetch(`${REPORTS_API_BASE}/v1/reports?${params.toString()}`, {
    method: 'GET',
    headers: { Accept: 'application/json' },
    cache: 'no-store',
    signal
  })

  const data = await res.json().catch(() => null)
  if (!res.ok || !data?.ok) {
    throw new Error(data?.message || `Unable to load reports (${res.status})`)
  }
  return data
}

const TRACKED_REPORTS_KEY = 'bansify_tracked_reports_v1'
const MAX_TRACKED_REPORTS = 50

function base64UrlRandom(byteCount = 24) {
  const bytes = new Uint8Array(byteCount)
  crypto.getRandomValues(bytes)
  let binary = ''
  for (const b of bytes) binary += String.fromCharCode(b)
  return btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '')
}

export function generateFollowToken() {
  return base64UrlRandom(32)
}

export function loadTrackedReports() {
  try {
    const raw = window.localStorage.getItem(TRACKED_REPORTS_KEY)
    const parsed = raw ? JSON.parse(raw) : []
    return Array.isArray(parsed)
      ? parsed.filter((x) => x && typeof x.id === 'string' && typeof x.followToken === 'string')
      : []
  } catch {
    return []
  }
}

export function saveTrackedReport(id, followToken, title = '') {
  if (!id || !followToken) return
  try {
    const current = loadTrackedReports().filter((x) => x.id !== id)
    const next = [{ id, followToken, title: String(title || '').slice(0, 120), createdAt: Date.now() }, ...current]
      .slice(0, MAX_TRACKED_REPORTS)
    window.localStorage.setItem(TRACKED_REPORTS_KEY, JSON.stringify(next))
  } catch {
    // Ignore storage quota or private mode failures
  }
}

export function getFollowTokenFor(id) {
  return loadTrackedReports().find((x) => x.id === id)?.followToken || ''
}

export function getTrackedFollowTokens() {
  return loadTrackedReports().map((x) => x.followToken).slice(0, MAX_TRACKED_REPORTS)
}

export async function submitReport({
  kind,
  category,
  title,
  description,
  appVersion = '',
  engineVariant = '',
  activeEngine = '',
  website = '',
  followToken = '',
  accessToken = ''
}) {
  const headers = {
    'Content-Type': 'application/json',
    Accept: 'application/json'
  }
  if (accessToken) headers.Authorization = `Bearer ${accessToken}`

  const res = await fetch(`${REPORTS_API_BASE}/v1/reports`, {
    method: 'POST',
    headers,
    body: JSON.stringify({
      kind,
      category,
      title,
      description,
      source: 'web',
      appVersion,
      engineVariant,
      activeEngine,
      website,
      ...(followToken ? { followToken } : {})
    })
  })

  const data = await res.json().catch(() => null)
  if (!res.ok || !data?.ok) {
    throw new Error(data?.message || data?.error || `Failed to submit report (${res.status})`)
  }
  return data
}

export async function upvoteReport(id) {
  const res = await fetch(`${REPORTS_API_BASE}/v1/reports/${encodeURIComponent(id)}/upvote`, {
    method: 'POST',
    headers: { Accept: 'application/json' }
  })
  const data = await res.json().catch(() => null)
  if (!res.ok || !data?.ok) {
    throw new Error(data?.message || `Failed to upvote (${res.status})`)
  }
  return data
}

export async function fetchReportDetail(id, { accessToken = '', followToken = '', signal } = {}) {
  const headers = { Accept: 'application/json' }
  if (accessToken) headers.Authorization = `Bearer ${accessToken}`
  if (followToken) headers['X-Report-Follow-Token'] = followToken
  const res = await fetch(`${REPORTS_API_BASE}/v1/reports/${encodeURIComponent(id)}`, {
    method: 'GET',
    headers,
    cache: 'no-store',
    signal
  })
  const data = await res.json().catch(() => null)
  if (!res.ok || !data?.ok) {
    throw new Error(data?.message || `Unable to load report (${res.status})`)
  }
  return data
}

export async function postReporterReply(id, body, { accessToken = '', followToken = '' } = {}) {
  const headers = { 'Content-Type': 'application/json', Accept: 'application/json' }
  if (accessToken) headers.Authorization = `Bearer ${accessToken}`
  if (followToken) headers['X-Report-Follow-Token'] = followToken
  const res = await fetch(`${REPORTS_API_BASE}/v1/reports/${encodeURIComponent(id)}/comments`, {
    method: 'POST',
    headers,
    body: JSON.stringify({ body })
  })
  const data = await res.json().catch(() => null)
  if (!res.ok || !data?.ok) {
    throw new Error(data?.message || `Failed to post reply (${res.status})`)
  }
  return data
}

export async function adminPatchReport(id, payload, accessToken) {
  const res = await fetch(`${REPORTS_API_BASE}/v1/admin/reports/${encodeURIComponent(id)}`, {
    method: 'PATCH',
    headers: {
      'Content-Type': 'application/json',
      Accept: 'application/json',
      Authorization: `Bearer ${accessToken}`
    },
    body: JSON.stringify(payload)
  })
  const data = await res.json().catch(() => null)
  if (!res.ok || !data?.ok) {
    throw new Error(data?.message || `Failed to update status (${res.status})`)
  }
  return data
}

export async function adminPostComment(id, { body, isInternal = false }, accessToken) {
  const res = await fetch(`${REPORTS_API_BASE}/v1/admin/reports/${encodeURIComponent(id)}/comments`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Accept: 'application/json',
      Authorization: `Bearer ${accessToken}`
    },
    body: JSON.stringify({ body, isInternal })
  })
  const data = await res.json().catch(() => null)
  if (!res.ok || !data?.ok) {
    throw new Error(data?.message || `Failed to post comment (${res.status})`)
  }
  return data
}

export async function adminDeleteComment(reportId, commentId, accessToken) {
  const res = await fetch(
    `${REPORTS_API_BASE}/v1/admin/reports/${encodeURIComponent(reportId)}/comments/${encodeURIComponent(commentId)}`,
    {
      method: 'DELETE',
      headers: { Accept: 'application/json', Authorization: `Bearer ${accessToken}` }
    }
  )
  const data = await res.json().catch(() => null)
  if (!res.ok || !data?.ok) {
    throw new Error(data?.message || `Failed to delete comment (${res.status})`)
  }
  return data
}

export async function adminDeleteReport(reportId, accessToken) {
  const res = await fetch(`${REPORTS_API_BASE}/v1/admin/reports/${encodeURIComponent(reportId)}`, {
    method: 'DELETE',
    headers: { Accept: 'application/json', Authorization: `Bearer ${accessToken}` }
  })
  const data = await res.json().catch(() => null)
  if (!res.ok || !data?.ok) {
    throw new Error(data?.message || `Failed to delete report (${res.status})`)
  }
  return data
}

export async function fetchNotifications({ accessToken = '', followTokens = [], signal } = {}) {
  if (!accessToken && followTokens.length === 0) {
    return { ok: true, items: [], unreadCount: 0 }
  }
  const headers = { Accept: 'application/json' }
  if (accessToken) headers.Authorization = `Bearer ${accessToken}`
  if (followTokens.length > 0) headers['X-Report-Follow-Tokens'] = followTokens.join(',')
  const res = await fetch(`${REPORTS_API_BASE}/v1/notifications`, {
    method: 'GET',
    headers,
    cache: 'no-store',
    signal
  })
  const data = await res.json().catch(() => null)
  if (!res.ok || !data?.ok) {
    return { ok: false, items: [], unreadCount: 0 }
  }
  return data
}

export async function markNotificationsRead({ ids = [], all = false, accessToken = '', followTokens = [] } = {}) {
  if (!accessToken && followTokens.length === 0) return { ok: true, updated: 0 }
  const headers = { 'Content-Type': 'application/json', Accept: 'application/json' }
  if (accessToken) headers.Authorization = `Bearer ${accessToken}`
  if (followTokens.length > 0) headers['X-Report-Follow-Tokens'] = followTokens.join(',')
  const res = await fetch(`${REPORTS_API_BASE}/v1/notifications/read`, {
    method: 'POST',
    headers,
    body: JSON.stringify(all ? { all: true } : { ids })
  })
  return res.json().catch(() => ({ ok: false, updated: 0 }))
}
