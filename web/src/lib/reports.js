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

export async function submitReport({
  kind,
  category,
  title,
  description,
  appVersion = '',
  engineVariant = '',
  activeEngine = '',
  website = ''
}) {
  const res = await fetch(`${REPORTS_API_BASE}/v1/reports`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Accept: 'application/json'
    },
    body: JSON.stringify({
      kind,
      category,
      title,
      description,
      source: 'web',
      appVersion,
      engineVariant,
      activeEngine,
      website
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
