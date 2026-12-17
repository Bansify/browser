import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import {
  REPORT_CATEGORIES,
  categoryLabel,
  fetchReports,
  formatRelativeTime,
  statusMeta,
  submitReport,
  upvoteReport
} from '../lib/reports.js'
import {
  BansifyIcon,
  PageContextHeader,
  ScallopWatermark
} from '../components/BansifyPrimitives.jsx'

const PAGE_SIZE = 60
const VOTED_STORAGE_KEY = 'bansify_upvoted_reports_v1'

function loadVotedSet() {
  try {
    const raw = window.localStorage.getItem(VOTED_STORAGE_KEY)
    const parsed = raw ? JSON.parse(raw) : []
    return new Set(Array.isArray(parsed) ? parsed : [])
  } catch {
    return new Set()
  }
}

function saveVotedSet(set) {
  try {
    window.localStorage.setItem(VOTED_STORAGE_KEY, JSON.stringify([...set].slice(-200)))
  } catch {
    // Ignore storage quota / private mode failures
  }
}

export function isReportsPath(pathname, hash) {
  const clean = (pathname || '/').replace(/\/+$/, '') || '/'
  if (clean === '/reports' || clean === '/issues' || clean === '/feedback') return true
  if ((clean === '/' || clean === '') && (hash === '#reports' || hash === '#feedback')) return true
  return false
}

function ReportCard({ report, hasVoted, upvoting, onUpvote }) {
  const status = statusMeta(report.status)
  const isBug = report.kind === 'bug'
  const engineTag = report.active_engine === 'GECKOVIEW'
    ? 'GeckoView'
    : report.active_engine === 'WEBVIEW'
      ? 'WebView'
      : ''
  const variantTag = report.engine_variant === 'dual'
    ? 'Legacy Dual APK'
    : report.engine_variant === 'webview'
      ? 'WebView APK'
      : ''

  return (
    <article className="report-card">
      <div className="report-card-top">
        <div className="report-badges">
          <span className={`report-badge ${isBug ? 'badge-bug' : 'badge-feature'}`}>
            {isBug ? 'Bug / Issue' : 'Feature Request'}
          </span>
          <span className="report-badge badge-category">
            {categoryLabel(report.category)}
          </span>
          <span className={`report-badge badge-status-${status.tone}`}>
            {status.label}
          </span>
        </div>

        <button
          type="button"
          className={`upvote-btn ${hasVoted ? 'is-voted' : ''}`}
          disabled={upvoting || hasVoted}
          onClick={() => onUpvote(report.id)}
          title={hasVoted ? 'Already upvoted' : 'Upvote this report'}
          aria-label={`Upvote report (${report.upvotes || 0})`}
        >
          <span className="upvote-arrow" aria-hidden="true">▲</span>
          <span>{report.upvotes || 0}</span>
        </button>
      </div>

      <h3 className="report-title">{report.title}</h3>
      <p className="report-desc">{report.description}</p>

      <div className="report-meta">
        <span>{formatRelativeTime(report.created_at)}</span>
        <span>·</span>
        <span>{report.source === 'web' ? 'Web Portal' : 'Android App'}</span>
        {report.app_version && (
          <>
            <span>·</span>
            <span>v{report.app_version}</span>
          </>
        )}
        {variantTag && (
          <>
            <span>·</span>
            <span>{variantTag}</span>
          </>
        )}
        {engineTag && (
          <>
            <span>·</span>
            <span>{engineTag}</span>
          </>
        )}
        {report.android_version && (
          <>
            <span>·</span>
            <span>{report.android_version}</span>
          </>
        )}
      </div>
    </article>
  )
}

export default function ReportsPage({ onNavigateHome }) {
  const [kind, setKind] = useState('all')
  const [category, setCategory] = useState('all')
  const [statusFilter, setStatusFilter] = useState('all')
  const [sort, setSort] = useState('newest')
  const [searchInput, setSearchInput] = useState('')
  const [debouncedQ, setDebouncedQ] = useState('')
  const [viewMode, setViewMode] = useState('grouped')

  const [items, setItems] = useState([])
  const [total, setTotal] = useState(0)
  const [counts, setCounts] = useState({
    total: 0,
    byKind: { bug: 0, feature: 0 },
    byCategory: {},
    byCategoryByKind: { all: {}, bug: {}, feature: {} },
    byStatus: { open: 0, in_progress: 0, planned: 0, fixed: 0, closed: 0 }
  })
  const [loading, setLoading] = useState(true)
  const [loadingMore, setLoadingMore] = useState(false)
  const [error, setError] = useState('')
  const abortRef = useRef(null)
  const reqSeqRef = useRef(0)

  const [votedIds, setVotedIds] = useState(() => loadVotedSet())
  const [upvotingId, setUpvotingId] = useState('')

  const [showForm, setShowForm] = useState(false)
  const [formKind, setFormKind] = useState('bug')
  const [formCategory, setFormCategory] = useState('geckoview')
  const [formTitle, setFormTitle] = useState('')
  const [formDesc, setFormDesc] = useState('')
  const [formVersion, setFormVersion] = useState('')
  const [formEngine, setFormEngine] = useState('GECKOVIEW')
  const [honeypot, setHoneypot] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const [submitError, setSubmitError] = useState('')
  const [submitSuccess, setSubmitSuccess] = useState('')

  useEffect(() => {
    const previousTitle = document.title
    document.title = 'Bug Reports & Feature Requests — Bansify Browser'
    window.scrollTo(0, 0)
    return () => {
      document.title = previousTitle
    }
  }, [])

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebouncedQ(searchInput.trim())
    }, 260)
    return () => window.clearTimeout(timer)
  }, [searchInput])

  const loadReports = useCallback(async (append = false, nextOffset = 0) => {
    if (abortRef.current) abortRef.current.abort()
    const controller = new AbortController()
    abortRef.current = controller
    const seq = ++reqSeqRef.current

    if (append) {
      setLoadingMore(true)
    } else {
      setLoading(true)
    }
    setError('')
    try {
      const data = await fetchReports({
        kind,
        category,
        status: statusFilter,
        q: debouncedQ,
        sort,
        limit: PAGE_SIZE,
        offset: nextOffset,
        signal: controller.signal
      })
      if (seq !== reqSeqRef.current) return
      const fetched = Array.isArray(data.items) ? data.items : []
      setItems((prev) => {
        if (!append) return fetched
        const seen = new Set(prev.map((x) => x.id))
        return [...prev, ...fetched.filter((x) => !seen.has(x.id))]
      })
      setTotal(Number(data.total) || fetched.length)
      if (data.counts) setCounts(data.counts)
    } catch (err) {
      if (err?.name === 'AbortError' || seq !== reqSeqRef.current) return
      setError(err?.message || 'Could not load community reports right now.')
    } finally {
      if (seq === reqSeqRef.current) {
        setLoading(false)
        setLoadingMore(false)
      }
    }
  }, [kind, category, statusFilter, debouncedQ, sort])

  useEffect(() => {
    loadReports(false, 0)
    return () => {
      if (abortRef.current) abortRef.current.abort()
    }
  }, [loadReports])

  const handleUpvote = async (id) => {
    if (upvotingId || votedIds.has(id)) return
    setUpvotingId(id)
    try {
      const res = await upvoteReport(id)
      setItems((prev) =>
        prev.map((item) => (item.id === id ? { ...item, upvotes: res.upvotes } : item))
      )
      setVotedIds((prev) => {
        const next = new Set(prev)
        next.add(id)
        saveVotedSet(next)
        return next
      })
    } catch {
      // Silently ignore transient upvote error
    } finally {
      setUpvotingId('')
    }
  }

  const handleSubmit = async (e) => {
    e.preventDefault()
    setSubmitError('')
    setSubmitSuccess('')

    const cleanTitle = formTitle.trim()
    const cleanDesc = formDesc.trim()
    if (cleanTitle.length < 4) {
      setSubmitError('Please write a short title (at least 4 characters).')
      return
    }
    if (cleanDesc.length < 10) {
      setSubmitError('Please add a few details (at least 10 characters).')
      return
    }

    setSubmitting(true)
    try {
      await submitReport({
        kind: formKind,
        category: formCategory,
        title: cleanTitle,
        description: cleanDesc,
        appVersion: formVersion.trim(),
        activeEngine: formEngine,
        website: honeypot
      })
      setFormTitle('')
      setFormDesc('')
      setSubmitSuccess(
        formKind === 'bug'
          ? 'Bug report submitted anonymously. Thank you for helping improve Bansify Browser!'
          : 'Feature request submitted anonymously. Thank you for your suggestion!'
      )
      await loadReports(false, 0)
    } catch (err) {
      setSubmitError(err?.message || 'Could not submit report. Please try again.')
    } finally {
      setSubmitting(false)
    }
  }

  const activeCategoryCounts = useMemo(() => {
    if (counts.byCategoryByKind && counts.byCategoryByKind[kind]) {
      return counts.byCategoryByKind[kind]
    }
    return counts.byCategory || {}
  }, [counts, kind])

  const activeCategoryTotal = kind === 'bug'
    ? (counts.byKind?.bug || 0)
    : kind === 'feature'
      ? (counts.byKind?.feature || 0)
      : (counts.total || 0)

  const groupedByCategory = useMemo(() => {
    const groups = new Map()
    for (const cat of REPORT_CATEGORIES) {
      groups.set(cat.slug, [])
    }
    for (const item of items) {
      const key = groups.has(item.category) ? item.category : 'other'
      groups.get(key).push(item)
    }
    return REPORT_CATEGORIES
      .map((cat) => ({ ...cat, reports: groups.get(cat.slug) || [] }))
      .filter((group) => group.reports.length > 0)
  }, [items])

  const shouldShowGrouped = viewMode === 'grouped' && category === 'all'

  return (
    <section className="reports-page">
      <div className="wrap">
        <PageContextHeader
          tone="rose"
          icon="bug"
          title="Bug Reports & Feature Requests"
          subtitle="Anonymous community tracker synced with the Bansify Browser home screen — no login needed"
          action={
            <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8 }}>
              <a
                className="btn btn-tonal"
                href="/"
                onClick={(e) => {
                  if (onNavigateHome) {
                    e.preventDefault()
                    onNavigateHome()
                  }
                }}
              >
                <BansifyIcon name="chevronLeft" size={16} />
                <span>Home</span>
              </a>
              <button
                type="button"
                className="btn btn-primary"
                onClick={() => {
                  setShowForm((v) => !v)
                  setSubmitSuccess('')
                  setSubmitError('')
                }}
              >
                {showForm ? 'Close Form' : '+ Submit Anonymously'}
              </button>
              <button
                type="button"
                className="btn btn-tonal"
                onClick={() => loadReports(false, 0)}
                disabled={loading}
                aria-label="Refresh reports"
              >
                <BansifyIcon name="refresh" size={16} />
              </button>
            </div>
          }
        />

        {/* Expressive Pastel Bento KPI Strip */}
        <div className="reports-stats-grid">
          <button
            type="button"
            className={`report-stat-tile tone-purple ${kind === 'all' && statusFilter === 'all' && category === 'all' ? 'is-active' : ''}`}
            onClick={() => { setKind('all'); setStatusFilter('all'); setCategory('all'); setSearchInput('') }}
          >
            <span className="report-stat-label">Total Reports</span>
            <strong className="report-stat-value">{counts.total || 0}</strong>
          </button>
          <button
            type="button"
            className={`report-stat-tile tone-rose ${kind === 'bug' ? 'is-active' : ''}`}
            onClick={() => { setKind('bug'); setStatusFilter('all') }}
          >
            <span className="report-stat-label">Bugs &amp; Issues</span>
            <strong className="report-stat-value">{counts.byKind?.bug || 0}</strong>
          </button>
          <button
            type="button"
            className={`report-stat-tile tone-blue ${kind === 'feature' ? 'is-active' : ''}`}
            onClick={() => { setKind('feature'); setStatusFilter('all') }}
          >
            <span className="report-stat-label">Feature Requests</span>
            <strong className="report-stat-value">{counts.byKind?.feature || 0}</strong>
          </button>
          <button
            type="button"
            className={`report-stat-tile tone-mint ${statusFilter === 'fixed' ? 'is-active' : ''}`}
            onClick={() => { setKind('all'); setStatusFilter('fixed') }}
          >
            <span className="report-stat-label">Fixed</span>
            <strong className="report-stat-value">{counts.byStatus?.fixed || 0}</strong>
          </button>
        </div>

        {/* Anonymous Submit Form */}
        {showForm && (
          <form className="report-form-card" onSubmit={handleSubmit}>
            <div className="report-form-head">
              <h2>Submit Anonymously</h2>
              <p className="muted small">No account, email, or personal info is collected.</p>
            </div>

            <div className="form-kind-row" role="radiogroup" aria-label="Report type">
              <button
                type="button"
                className={`kind-toggle ${formKind === 'bug' ? 'is-selected is-bug' : ''}`}
                onClick={() => setFormKind('bug')}
              >
                Report a Bug / Issue
              </button>
              <button
                type="button"
                className={`kind-toggle ${formKind === 'feature' ? 'is-selected is-feature' : ''}`}
                onClick={() => setFormKind('feature')}
              >
                Request a Feature
              </button>
            </div>

            <div className="form-grid">
              <label className="form-field">
                <span>Category</span>
                <select
                  value={formCategory}
                  onChange={(e) => setFormCategory(e.target.value)}
                >
                  {REPORT_CATEGORIES.map((cat) => (
                    <option key={cat.slug} value={cat.slug}>
                      {cat.label}
                    </option>
                  ))}
                </select>
              </label>

              <label className="form-field">
                <span>Engine (optional)</span>
                <select
                  value={formEngine}
                  onChange={(e) => setFormEngine(e.target.value)}
                >
                  <option value="GECKOVIEW">Mozilla GeckoView</option>
                  <option value="">Not specified</option>
                </select>
              </label>

              <label className="form-field">
                <span>App Version (optional)</span>
                <input
                  type="text"
                  maxLength={32}
                  placeholder="e.g. 1.1.0"
                  value={formVersion}
                  onChange={(e) => setFormVersion(e.target.value)}
                />
              </label>
            </div>

            <label className="form-field">
              <span>Short Title</span>
              <input
                type="text"
                required
                minLength={4}
                maxLength={120}
                placeholder={
                  formKind === 'bug'
                    ? 'e.g. uBlock Origin popup layout clips on small screen'
                    : 'e.g. Add custom wallpaper option on Home page'
                }
                value={formTitle}
                onChange={(e) => setFormTitle(e.target.value)}
              />
            </label>

            <label className="form-field">
              <span>Details &amp; Steps</span>
              <textarea
                required
                minLength={10}
                maxLength={2000}
                rows={4}
                placeholder={
                  formKind === 'bug'
                    ? 'Describe what happened, what site or screen you were on, and how to reproduce it…'
                    : 'Describe the feature you would like to see and how it helps your browsing…'
                }
                value={formDesc}
                onChange={(e) => setFormDesc(e.target.value)}
              />
            </label>

            <input
              type="text"
              name="website"
              tabIndex={-1}
              autoComplete="off"
              className="sr-only"
              aria-hidden="true"
              value={honeypot}
              onChange={(e) => setHoneypot(e.target.value)}
            />

            {submitError && <p className="form-alert form-alert-error">{submitError}</p>}
            {submitSuccess && <p className="form-alert form-alert-ok">{submitSuccess}</p>}

            <div className="form-actions">
              <button type="submit" className="btn btn-primary" disabled={submitting}>
                {submitting ? 'Submitting…' : 'Submit Anonymously'}
              </button>
            </div>
          </form>
        )}

        {/* Filter Bar */}
        <div className="reports-controls">
          <div className="reports-tabs" role="tablist" aria-label="Filter by report type">
            <button
              type="button"
              role="tab"
              aria-selected={kind === 'all'}
              className={`tab-pill ${kind === 'all' ? 'is-active' : ''}`}
              onClick={() => setKind('all')}
            >
              All <span>{counts.total || 0}</span>
            </button>
            <button
              type="button"
              role="tab"
              aria-selected={kind === 'bug'}
              className={`tab-pill ${kind === 'bug' ? 'is-active' : ''}`}
              onClick={() => setKind('bug')}
            >
              Bugs &amp; Issues <span>{counts.byKind?.bug || 0}</span>
            </button>
            <button
              type="button"
              role="tab"
              aria-selected={kind === 'feature'}
              className={`tab-pill ${kind === 'feature' ? 'is-active' : ''}`}
              onClick={() => setKind('feature')}
            >
              Feature Requests <span>{counts.byKind?.feature || 0}</span>
            </button>
          </div>

          <div className="reports-toolbar-right">
            <input
              type="search"
              className="reports-search"
              placeholder="Search issues or ideas…"
              value={searchInput}
              onChange={(e) => setSearchInput(e.target.value)}
              aria-label="Search reports"
            />
            <select
              className="reports-select"
              value={statusFilter}
              onChange={(e) => setStatusFilter(e.target.value)}
              aria-label="Filter by status"
            >
              <option value="all">All Statuses</option>
              <option value="open">Open</option>
              <option value="in_progress">In Progress</option>
              <option value="planned">Planned</option>
              <option value="fixed">Fixed</option>
              <option value="closed">Closed</option>
            </select>
            <select
              className="reports-select"
              value={sort}
              onChange={(e) => setSort(e.target.value)}
              aria-label="Sort reports"
            >
              <option value="newest">Newest First</option>
              <option value="top">Most Upvoted</option>
            </select>
            {category === 'all' && (
              <div className="view-switch" role="group" aria-label="Layout mode">
                <button
                  type="button"
                  className={viewMode === 'grouped' ? 'is-active' : ''}
                  onClick={() => setViewMode('grouped')}
                >
                  By Category
                </button>
                <button
                  type="button"
                  className={viewMode === 'list' ? 'is-active' : ''}
                  onClick={() => setViewMode('list')}
                >
                  Timeline
                </button>
              </div>
            )}
          </div>
        </div>

        {/* Category Filter Strip */}
        <div className="category-strip" role="group" aria-label="Filter by category">
          <button
            type="button"
            className={`cat-chip ${category === 'all' ? 'is-active' : ''}`}
            onClick={() => setCategory('all')}
          >
            All Categories <span className="cat-count">{activeCategoryTotal}</span>
          </button>
          {REPORT_CATEGORIES.map((cat) => (
            <button
              key={cat.slug}
              type="button"
              className={`cat-chip ${category === cat.slug ? 'is-active' : ''}`}
              onClick={() => setCategory(cat.slug)}
            >
              {cat.short}
              <span className="cat-count">{activeCategoryCounts[cat.slug] || 0}</span>
            </button>
          ))}
        </div>

        {/* Content Body */}
        {loading && (
          <div className="reports-empty">
            <p className="muted">Loading community bug reports and feature requests…</p>
          </div>
        )}

        {!loading && error && (
          <div className="notice-card">
            <p>{error}</p>
            <button type="button" className="btn btn-tonal" onClick={() => loadReports(false, 0)}>
              Try Again
            </button>
          </div>
        )}

        {!loading && !error && items.length === 0 && (
          <div className="reports-empty">
            <h3>No reports found for this filter</h3>
            <p className="muted">
              Be the first to share a bug report or feature idea anonymously — right here or from the
              Bansify Browser home screen.
            </p>
            <button
              type="button"
              className="btn btn-primary"
              onClick={() => setShowForm(true)}
            >
              + Submit First Report
            </button>
          </div>
        )}

        {!loading && !error && items.length > 0 && shouldShowGrouped && (
          <div className="category-sections">
            {groupedByCategory.map((group) => (
              <div className="category-section" key={group.slug}>
                <div className="category-section-head">
                  <h2>{group.label}</h2>
                  <span className="status-pill status-pill-purple">{group.reports.length}</span>
                </div>
                <div className="reports-grid">
                  {group.reports.map((report) => (
                    <ReportCard
                      key={report.id}
                      report={report}
                      hasVoted={votedIds.has(report.id)}
                      upvoting={upvotingId === report.id}
                      onUpvote={handleUpvote}
                    />
                  ))}
                </div>
              </div>
            ))}
          </div>
        )}

        {!loading && !error && items.length > 0 && !shouldShowGrouped && (
          <div className="reports-grid">
            {items.map((report) => (
              <ReportCard
                key={report.id}
                report={report}
                hasVoted={votedIds.has(report.id)}
                upvoting={upvotingId === report.id}
                onUpvote={handleUpvote}
              />
            ))}
          </div>
        )}

        {!loading && !error && items.length > 0 && items.length < total && (
          <div className="reports-load-more">
            <p className="muted small">
              Showing {items.length} of {total} reports
            </p>
            <button
              type="button"
              className="btn btn-tonal"
              disabled={loadingMore}
              onClick={() => loadReports(true, items.length)}
            >
              {loadingMore ? 'Loading more…' : 'Load more reports'}
            </button>
          </div>
        )}

        <ScallopWatermark className="canvas-ambient" />
      </div>
    </section>
  )
}
