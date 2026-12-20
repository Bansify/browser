import { useEffect, useRef, useState } from 'react'
import { formatRelativeTime } from '../lib/reports.js'
import { BansifyIcon } from './BansifyPrimitives.jsx'

export function AdminAuthBar({
  session,
  authError,
  onSignIn,
  onSignOut,
  notifications,
  unreadCount,
  onOpenReport,
  onMarkAllRead
}) {
  const [notifOpen, setNotifOpen] = useState(false)
  const popoverRef = useRef(null)

  useEffect(() => {
    if (!notifOpen) return undefined
    const onDocClick = (e) => {
      if (popoverRef.current && !popoverRef.current.contains(e.target)) {
        setNotifOpen(false)
      }
    }
    const onKeyDown = (e) => {
      if (e.key === 'Escape') setNotifOpen(false)
    }
    document.addEventListener('mousedown', onDocClick)
    window.addEventListener('keydown', onKeyDown)
    return () => {
      document.removeEventListener('mousedown', onDocClick)
      window.removeEventListener('keydown', onKeyDown)
    }
  }, [notifOpen])

  return (
    <div className="admin-bar">
      <div className="admin-bar-left">
        {session.isAdmin ? (
          <div className="admin-session-pill">
            <span className="admin-dot" aria-hidden="true" />
            <strong>Bansify Team</strong>
            {session.emailMasked && <span className="muted small">({session.emailMasked})</span>}
          </div>
        ) : (
          <span className="muted small">
            Private, no-push updates · Check replies on your submitted reports right here.
          </span>
        )}
        {authError && <span className="admin-error-inline">{authError}</span>}
      </div>

      <div className="admin-bar-right">
        <div className="notif-wrap" ref={popoverRef}>
          <button
            type="button"
            className={`btn btn-tonal notif-bell-btn ${unreadCount > 0 ? 'has-unread' : ''}`}
            onClick={() => setNotifOpen((v) => !v)}
            aria-label={`Report updates (${unreadCount} unread)`}
            title="Report updates"
          >
            <BansifyIcon name="bell" size={16} />
            <span>Updates</span>
            {unreadCount > 0 && <span className="notif-count-badge">{unreadCount}</span>}
          </button>

          {notifOpen && (
            <div className="notif-popover" role="dialog" aria-label="Report notifications">
              <div className="notif-popover-head">
                <strong>Your report updates</strong>
                {unreadCount > 0 && (
                  <button
                    type="button"
                    className="notif-mark-btn"
                    onClick={onMarkAllRead}
                  >
                    Mark all read
                  </button>
                )}
              </div>

              {notifications.length === 0 ? (
                <p className="muted small notif-empty">
                  No replies or status updates yet. Submit a report to follow it here.
                </p>
              ) : (
                <ul className="notif-list">
                  {notifications.map((n) => (
                    <li key={n.id}>
                      <button
                        type="button"
                        className={`notif-item ${n.is_read ? '' : 'is-unread'}`}
                        onClick={() => {
                          setNotifOpen(false)
                          onOpenReport(n.report_id)
                        }}
                      >
                        <div className="notif-item-top">
                          <span className="notif-item-title-wrap">
                            {!n.is_read && <span className="notif-unread-dot" aria-hidden="true" />}
                            <strong>{n.title}</strong>
                          </span>
                          <span className="muted small">{formatRelativeTime(n.created_at)}</span>
                        </div>
                        <p className="notif-item-msg">{n.message}</p>
                      </button>
                    </li>
                  ))}
                </ul>
              )}
            </div>
          )}
        </div>

        {session.signedIn ? (
          <button type="button" className="btn btn-outline admin-auth-btn" onClick={onSignOut}>
            Sign out
          </button>
        ) : (
          <button type="button" className="btn btn-outline admin-auth-btn" onClick={onSignIn}>
            Admin sign in
          </button>
        )}
      </div>
    </div>
  )
}
