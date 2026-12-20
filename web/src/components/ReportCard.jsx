import { categoryLabel, formatRelativeTime, statusMeta } from '../lib/reports.js'

export function ReportCard({ report, hasVoted, upvoting, isTracked, onUpvote, onOpen }) {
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
  const commentCount = Number(report.comment_count) || 0

  return (
    <article
      className={`report-card report-card-interactive ${isTracked ? 'is-tracked' : ''}`}
      onClick={() => onOpen(report.id)}
      role="button"
      tabIndex={0}
      onKeyDown={(e) => {
        if (e.key === 'Enter' || e.key === ' ') {
          e.preventDefault()
          onOpen(report.id)
        }
      }}
      aria-label={`Open discussion for ${report.title}`}
    >
      <div className="report-card-top">
        <div className="report-badges">
          <span className={`report-badge ${isBug ? 'badge-bug' : 'badge-feature'}`}>
            {isBug ? 'Bug / Issue' : 'Feature'}
          </span>
          <span className={`report-badge badge-status-${status.tone}`}>
            <span className="status-dot" aria-hidden="true" />
            {status.label}
          </span>
          <span className="report-badge badge-category">
            {categoryLabel(report.category)}
          </span>
          {report.fixed_in_version && (
            <span className="report-badge badge-fixed-ver">
              v{report.fixed_in_version}
            </span>
          )}
          {isTracked && (
            <span className="report-badge badge-yours">
              Yours
            </span>
          )}
        </div>

        <button
          type="button"
          className={`upvote-btn ${hasVoted ? 'is-voted' : ''}`}
          disabled={upvoting || hasVoted}
          onClick={(e) => {
            e.stopPropagation()
            onUpvote(report.id)
          }}
          title={hasVoted ? 'Already upvoted' : 'Upvote this report'}
          aria-label={`Upvote report (${report.upvotes || 0})`}
        >
          <span className="upvote-arrow" aria-hidden="true">▲</span>
          <span>{report.upvotes || 0}</span>
        </button>
      </div>

      <h3 className="report-title">{report.title}</h3>
      <p className="report-desc report-desc-clamp">{report.description}</p>

      <div className="report-meta">
        <div className="report-meta-facts">
          <span>{formatRelativeTime(report.created_at)}</span>
          <span aria-hidden="true">·</span>
          <span>{report.source === 'web' ? 'Web' : 'Android'}</span>
          {report.app_version && (
            <>
              <span aria-hidden="true">·</span>
              <span>v{report.app_version}</span>
            </>
          )}
          {variantTag && (
            <>
              <span aria-hidden="true">·</span>
              <span>{variantTag}</span>
            </>
          )}
          {engineTag && (
            <>
              <span aria-hidden="true">·</span>
              <span>{engineTag}</span>
            </>
          )}
          {report.android_version && (
            <>
              <span aria-hidden="true">·</span>
              <span>{report.android_version}</span>
            </>
          )}
        </div>

        <span className={`report-comment-pill ${commentCount > 0 ? 'has-replies' : ''}`}>
          <svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
            <path d="M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z" />
          </svg>
          <span>{commentCount}</span>
        </span>
      </div>
    </article>
  )
}
