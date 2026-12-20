import { useCallback, useEffect, useState } from 'react'
import {
  REPORT_STATUS_META,
  adminDeleteComment,
  adminDeleteReport,
  adminPatchReport,
  adminPostComment,
  categoryLabel,
  fetchReportDetail,
  formatRelativeTime,
  getFollowTokenFor,
  postReporterReply,
  statusMeta
} from '../lib/reports.js'
import { BansifyIcon } from './BansifyPrimitives.jsx'

export function ReportDetailModal({
  reportId,
  accessToken,
  isAdminSession,
  onClose,
  onReportMutated,
  onReportDeleted
}) {
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [report, setReport] = useState(null)
  const [comments, setComments] = useState([])
  const [canReply, setCanReply] = useState(false)
  const [isAdmin, setIsAdmin] = useState(false)

  const [replyBody, setReplyBody] = useState('')
  const [replyInternal, setReplyInternal] = useState(false)
  const [postingReply, setPostingReply] = useState(false)
  const [actionError, setActionError] = useState('')
  const [actionOk, setActionOk] = useState('')

  const [statusValue, setStatusValue] = useState('open')
  const [fixedVersion, setFixedVersion] = useState('')
  const [resolutionNote, setResolutionNote] = useState('')
  const [savingStatus, setSavingStatus] = useState(false)
  const [confirmDeleteReport, setConfirmDeleteReport] = useState(false)

  const loadDetail = useCallback(async (signal) => {
    setLoading(true)
    setError('')
    try {
      const followToken = getFollowTokenFor(reportId)
      const data = await fetchReportDetail(reportId, { accessToken, followToken, signal })
      setReport(data.report)
      setComments(Array.isArray(data.comments) ? data.comments : [])
      setCanReply(Boolean(data.canReply))
      setIsAdmin(Boolean(data.isAdmin && isAdminSession))
      setStatusValue(data.report?.status || 'open')
      setFixedVersion(data.report?.fixed_in_version || '')
      setResolutionNote(data.report?.resolution_note || '')
    } catch (err) {
      if (err?.name === 'AbortError') return
      setError(err?.message || 'Unable to load report details.')
    } finally {
      setLoading(false)
    }
  }, [reportId, accessToken, isAdminSession])

  useEffect(() => {
    const controller = new AbortController()
    loadDetail(controller.signal)
    return () => controller.abort()
  }, [loadDetail])

  useEffect(() => {
    const onKeyDown = (e) => {
      if (e.key === 'Escape') onClose()
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [onClose])

  const handleSaveStatus = async (e) => {
    e.preventDefault()
    setActionError('')
    setActionOk('')
    setSavingStatus(true)
    try {
      const res = await adminPatchReport(
        reportId,
        {
          status: statusValue,
          fixedInVersion: fixedVersion.trim(),
          resolutionNote: resolutionNote.trim()
        },
        accessToken
      )
      setReport((prev) => (prev ? { ...prev, ...res.report } : prev))
      setActionOk('Report status updated.')
      onReportMutated()
    } catch (err) {
      setActionError(err?.message || 'Could not update status.')
    } finally {
      setSavingStatus(false)
    }
  }

  const handlePostComment = async (e) => {
    e.preventDefault()
    setActionError('')
    setActionOk('')
    const trimmed = replyBody.trim()
    if (trimmed.length < 2) {
      setActionError('Please write at least 2 characters.')
      return
    }
    setPostingReply(true)
    try {
      const followToken = getFollowTokenFor(reportId)
      const res = isAdmin
        ? await adminPostComment(reportId, { body: trimmed, isInternal: replyInternal }, accessToken)
        : await postReporterReply(reportId, trimmed, { accessToken, followToken })
      setComments((prev) => [...prev, res.comment])
      if (!res.comment.is_internal) {
        setReport((prev) => (prev ? { ...prev, comment_count: (Number(prev.comment_count) || 0) + 1 } : prev))
        onReportMutated()
      }
      setReplyBody('')
      setReplyInternal(false)
      setActionOk(res.comment.is_internal ? 'Internal note added.' : 'Reply posted.')
    } catch (err) {
      setActionError(err?.message || 'Could not post reply.')
    } finally {
      setPostingReply(false)
    }
  }

  const handleDeleteComment = async (commentId) => {
    setActionError('')
    try {
      await adminDeleteComment(reportId, commentId, accessToken)
      setComments((prev) => prev.filter((c) => c.id !== commentId))
      onReportMutated()
    } catch (err) {
      setActionError(err?.message || 'Could not delete comment.')
    }
  }

  const handleDeleteReport = async () => {
    setActionError('')
    try {
      await adminDeleteReport(reportId, accessToken)
      onReportDeleted(reportId)
    } catch (err) {
      setActionError(err?.message || 'Could not delete report.')
    }
  }

  const status = report ? statusMeta(report.status) : null

  return (
    <div
      className="report-modal-backdrop"
      role="presentation"
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose()
      }}
    >
      <div className="report-modal" role="dialog" aria-modal="true" aria-label="Report details">
        <div className="report-modal-head">
          <div className="report-badges">
            {report && (
              <>
                <span className={`report-badge ${report.kind === 'bug' ? 'badge-bug' : 'badge-feature'}`}>
                  {report.kind === 'bug' ? 'Bug / Issue' : 'Feature Request'}
                </span>
                <span className="report-badge badge-category">{categoryLabel(report.category)}</span>
                <span className={`report-badge badge-status-${status.tone}`}>{status.label}</span>
                {report.fixed_in_version && (
                  <span className="report-badge badge-fixed-ver">Fixed in v{report.fixed_in_version}</span>
                )}
              </>
            )}
          </div>
          <button type="button" className="scallop-icon-btn" onClick={onClose} aria-label="Close dialog">
            <span className="scallop-btn-fg">
              <BansifyIcon name="close" size={18} />
            </span>
          </button>
        </div>

        {loading && <p className="muted">Loading report and discussion…</p>}
        {!loading && error && <p className="form-alert form-alert-error">{error}</p>}

        {!loading && report && (
          <div className="report-modal-body">
            <h2 className="report-modal-title">{report.title}</h2>
            <p className="report-modal-desc">{report.description}</p>
            <div className="report-meta">
              <span>{report.id}</span>
              <span>·</span>
              <span>{formatRelativeTime(report.created_at)}</span>
              {report.app_version && (
                <>
                  <span>·</span>
                  <span>v{report.app_version}</span>
                </>
              )}
              {report.android_version && (
                <>
                  <span>·</span>
                  <span>{report.android_version}</span>
                </>
              )}
            </div>

            {report.resolution_note && (
              <div className="resolution-banner">
                <strong>Resolution note:</strong> {report.resolution_note}
              </div>
            )}

            {isAdmin && (
              <form className="admin-controls-box" onSubmit={handleSaveStatus}>
                <div className="admin-controls-head">
                  <strong>Admin Controls</strong>
                  <button
                    type="button"
                    className="btn-link-danger"
                    onClick={() => setConfirmDeleteReport((v) => !v)}
                  >
                    {confirmDeleteReport ? 'Cancel delete' : 'Delete report'}
                  </button>
                </div>

                {confirmDeleteReport && (
                  <div className="admin-confirm-bar">
                    <span className="small">Permanently delete this report and all comments?</span>
                    <button type="button" className="btn btn-danger-sm" onClick={handleDeleteReport}>
                      Confirm delete
                    </button>
                  </div>
                )}

                <div className="admin-form-grid">
                  <label className="form-field">
                    <span>Status</span>
                    <select value={statusValue} onChange={(e) => setStatusValue(e.target.value)}>
                      {Object.entries(REPORT_STATUS_META).map(([key, meta]) => (
                        <option key={key} value={key}>{meta.label}</option>
                      ))}
                    </select>
                  </label>
                  <label className="form-field">
                    <span>Fixed in version</span>
                    <input
                      type="text"
                      maxLength={32}
                      placeholder="e.g. 1.0.424"
                      value={fixedVersion}
                      onChange={(e) => setFixedVersion(e.target.value)}
                    />
                  </label>
                </div>

                <label className="form-field">
                  <span>Public resolution note (optional)</span>
                  <input
                    type="text"
                    maxLength={400}
                    placeholder="Short note shown to the reporter and community…"
                    value={resolutionNote}
                    onChange={(e) => setResolutionNote(e.target.value)}
                  />
                </label>

                <button type="submit" className="btn btn-primary" disabled={savingStatus}>
                  {savingStatus ? 'Saving…' : 'Save status'}
                </button>
              </form>
            )}

            <div className="comments-section">
              <h3>Discussion ({comments.length})</h3>
              {comments.length === 0 ? (
                <p className="muted small">No replies yet.</p>
              ) : (
                <ul className="comments-list">
                  {comments.map((c) => (
                    <li
                      key={c.id}
                      className={`comment-item ${c.author_role === 'admin' ? 'is-admin' : ''} ${c.is_internal ? 'is-internal' : ''}`}
                    >
                      <div className="comment-head">
                        <div className="comment-author">
                          <strong>{c.author_label}</strong>
                          {c.is_internal && <span className="report-badge badge-internal">Internal Note</span>}
                          <span className="muted small">{formatRelativeTime(c.created_at)}</span>
                        </div>
                        {isAdmin && (
                          <button
                            type="button"
                            className="btn-link-danger"
                            onClick={() => handleDeleteComment(c.id)}
                          >
                            Delete
                          </button>
                        )}
                      </div>
                      <p className="comment-body">{c.body}</p>
                    </li>
                  ))}
                </ul>
              )}

              {canReply ? (
                <form className="comment-composer" onSubmit={handlePostComment}>
                  <textarea
                    rows={3}
                    maxLength={1500}
                    placeholder={isAdmin ? 'Write an official Bansify Team reply…' : 'Reply with extra details or confirm if the fix worked…'}
                    value={replyBody}
                    onChange={(e) => setReplyBody(e.target.value)}
                  />
                  <div className="comment-composer-foot">
                    {isAdmin ? (
                      <label className="internal-check">
                        <input
                          type="checkbox"
                          checked={replyInternal}
                          onChange={(e) => setReplyInternal(e.target.checked)}
                        />
                        <span>Internal admin note (hidden publicly)</span>
                      </label>
                    ) : (
                      <span className="muted small">Posting as Reporter</span>
                    )}
                    <button type="submit" className="btn btn-primary" disabled={postingReply}>
                      {postingReply ? 'Posting…' : (replyInternal ? 'Save Note' : 'Post Reply')}
                    </button>
                  </div>
                </form>
              ) : (
                <p className="muted small">
                  Only the original reporter or the Bansify Team can reply to this thread.
                </p>
              )}

              {actionError && <p className="form-alert form-alert-error">{actionError}</p>}
              {actionOk && <p className="form-alert form-alert-ok">{actionOk}</p>}
            </div>
          </div>
        )}
      </div>
    </div>
  )
}
