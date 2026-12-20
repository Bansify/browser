import { useEffect, useMemo, useRef, useState } from 'react'

export const SCALLOP_12_PATH =
  'M50,4 C57,4 60,11 67,13 C74,15 80,10 85,17 C90,24 86,31 89,38 C92,45 97,47 96,54 C95,61 88,63 85,70 C82,77 86,83 80,88 C74,93 67,89 60,92 C53,95 51,98 44,96 C37,94 36,88 29,86 C22,84 16,88 11,82 C6,76 10,69 7,62 C4,55 2,52 4,45 C6,38 12,37 14,30 C16,23 11,17 18,12 C25,7 32,11 39,8 C46,5 43,4 50,4 Z'

export function BansifyIcon({ name, size = 20, className = '' }) {
  const strokeProps = {
    width: size,
    height: size,
    viewBox: '0 0 24 24',
    fill: 'none',
    stroke: 'currentColor',
    strokeWidth: 1.85,
    strokeLinecap: 'round',
    strokeLinejoin: 'round',
    className,
    'aria-hidden': 'true'
  }

  switch (name) {
    case 'menu':
      return (
        <svg {...strokeProps}>
          <path d="M4 7h16M4 12h16M4 17h16" />
        </svg>
      )
    case 'home':
      return (
        <svg {...strokeProps}>
          <path d="M3 10.5 12 3l9 7.5V20a1 1 0 0 1-1 1h-5.5v-6h-5v6H4a1 1 0 0 1-1-1v-9.5Z" />
        </svg>
      )
    case 'search':
      return (
        <svg {...strokeProps}>
          <circle cx="11" cy="11" r="7" />
          <path d="m20 20-3.5-3.5" />
        </svg>
      )
    case 'sun':
      return (
        <svg {...strokeProps}>
          <circle cx="12" cy="12" r="4" />
          <path d="M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4" />
        </svg>
      )
    case 'moon':
      return (
        <svg {...strokeProps}>
          <path d="M20.5 14.5A8.5 8.5 0 0 1 9.5 3.5a8.5 8.5 0 1 0 11 11Z" />
        </svg>
      )
    case 'download':
      return (
        <svg {...strokeProps}>
          <path d="M12 3v12m0 0 4.5-4.5M12 15l-4.5-4.5M4 19.5h16" />
        </svg>
      )
    case 'shield':
      return (
        <svg {...strokeProps}>
          <path d="M12 3 5 6v5.5c0 4.3 2.9 7.6 7 9.5 4.1-1.9 7-5.2 7-9.5V6l-7-3Z" />
          <path d="m9 12 2 2 4-4" />
        </svg>
      )
    case 'extension':
      return (
        <svg {...strokeProps}>
          <path d="M10.5 4a2 2 0 1 1 3 0v1.5h3.5a1.5 1.5 0 0 1 1.5 1.5v3.5H20a2 2 0 1 1 0 3h-1.5V17a1.5 1.5 0 0 1-1.5 1.5H13.5V17a2 2 0 1 0-3 0v1.5H7A1.5 1.5 0 0 1 5.5 17v-3.5H7a2 2 0 1 0 0-3H5.5V7A1.5 1.5 0 0 1 7 5.5h3.5V4Z" />
        </svg>
      )
    case 'layers':
      return (
        <svg {...strokeProps}>
          <path d="m12 3 9 4.5-9 4.5-9-4.5L12 3Z" />
          <path d="m3 12 9 4.5 9-4.5M3 16.5 12 21l9-4.5" />
        </svg>
      )
    case 'engine':
      return (
        <svg {...strokeProps}>
          <circle cx="12" cy="12" r="9" />
          <path d="M3.2 9h17.6M3.2 15h17.6M12 3c2.6 2.4 4 5.6 4 9s-1.4 6.6-4 9c-2.6-2.4-4-5.6-4-9s1.4-6.6 4-9Z" />
        </svg>
      )
    case 'tv':
      return (
        <svg {...strokeProps}>
          <rect x="2.5" y="4" width="19" height="13" rx="2.5" />
          <path d="M8 20h8M12 17v3" />
        </svg>
      )
    case 'gesture':
      return (
        <svg {...strokeProps}>
          <path d="M5 12h14M13 6l6 6-6 6" />
        </svg>
      )
    case 'palette':
      return (
        <svg {...strokeProps}>
          <path d="M12 3a9 9 0 1 0 0 18 2.2 2.2 0 0 0 2.2-2.2c0-.6-.2-1.1-.6-1.5-.3-.4-.5-.8-.5-1.3a2 2 0 0 1 2-2h2.1A4.8 4.8 0 0 0 21 11.2 8.2 8.2 0 0 0 12 3Z" />
          <circle cx="7.5" cy="11.5" r="1" fill="currentColor" stroke="none" />
          <circle cx="10.5" cy="7.5" r="1" fill="currentColor" stroke="none" />
          <circle cx="15" cy="8.5" r="1" fill="currentColor" stroke="none" />
        </svg>
      )
    case 'mail':
      return (
        <svg {...strokeProps}>
          <rect x="3" y="5" width="18" height="14" rx="2.5" />
          <path d="m4 7 8 6 8-6" />
        </svg>
      )
    case 'drive':
      return (
        <svg {...strokeProps}>
          <path d="M6.5 19h11a4 4 0 0 0 .8-7.9A5.5 5.5 0 0 0 7.7 9.3 3.8 3.8 0 0 0 6.5 19Z" />
        </svg>
      )
    case 'notes':
      return (
        <svg {...strokeProps}>
          <rect x="4" y="3.5" width="16" height="17" rx="2.5" />
          <path d="M8 8h8M8 12h8M8 16h5" />
        </svg>
      )
    case 'account':
      return (
        <svg {...strokeProps}>
          <circle cx="12" cy="8" r="3.5" />
          <path d="M5 19.5a7 7 0 0 1 14 0" />
        </svg>
      )
    case 'lock':
      return (
        <svg {...strokeProps}>
          <rect x="5" y="10.5" width="14" height="10" rx="2.5" />
          <path d="M8 10.5V7.5a4 4 0 0 1 8 0v3" />
        </svg>
      )
    case 'terminal':
      return (
        <svg {...strokeProps}>
          <rect x="3" y="4.5" width="18" height="15" rx="2.5" />
          <path d="m7.5 9.5 3 2.5-3 2.5M12.5 14.5h4" />
        </svg>
      )
    case 'bug':
      return (
        <svg {...strokeProps}>
          <rect x="8" y="7" width="8" height="11" rx="4" />
          <path d="M9.5 7V5a2.5 2.5 0 0 1 5 0v2M5 10h3M16 10h3M4 14h4M16 14h4M5.5 18l2.8-1.5M18.5 18l-2.8-1.5" />
        </svg>
      )
    case 'help':
      return (
        <svg {...strokeProps}>
          <circle cx="12" cy="12" r="9" />
          <path d="M9.6 9.3a2.6 2.6 0 0 1 4.9.8c0 1.6-2.5 2.1-2.5 3.6" />
          <circle cx="12" cy="17" r=".9" fill="currentColor" stroke="none" />
        </svg>
      )
    case 'refresh':
      return (
        <svg {...strokeProps}>
          <path d="M20 11a8 8 0 0 0-14.6-4.5M4 4v4h4M4 13a8 8 0 0 0 14.6 4.5M20 20v-4h-4" />
        </svg>
      )
    case 'copy':
      return (
        <svg {...strokeProps}>
          <rect x="9" y="9" width="11" height="11" rx="2" />
          <path d="M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1" />
        </svg>
      )
    case 'check':
      return (
        <svg {...strokeProps}>
          <path d="m5 12.5 4.5 4.5L19 7.5" />
        </svg>
      )
    case 'chevronLeft':
      return (
        <svg {...strokeProps}>
          <path d="m15 6-6 6 6 6" />
        </svg>
      )
    case 'arrowUpRight':
      return (
        <svg {...strokeProps}>
          <path d="M7 17 17 7M9 7h8v8" />
        </svg>
      )
    case 'close':
      return (
        <svg {...strokeProps}>
          <path d="m6 6 12 12M18 6 6 18" />
        </svg>
      )
    case 'bell':
      return (
        <svg {...strokeProps}>
          <path d="M18 8a6 6 0 0 0-12 0c0 7-3 9-3 9h18s-3-2-3-9" />
          <path d="M13.73 21a2 2 0 0 1-3.46 0" />
        </svg>
      )
    case 'github':
      return (
        <svg width={size} height={size} viewBox="0 0 24 24" fill="currentColor" className={className} aria-hidden="true">
          <path d="M12 .5a11.5 11.5 0 0 0-3.6 22.4c.6.1.8-.2.8-.6v-2c-3.2.7-3.9-1.5-3.9-1.5-.5-1.3-1.3-1.7-1.3-1.7-1-.7.1-.7.1-.7 1.1.1 1.7 1.1 1.7 1.1 1 1.8 2.7 1.3 3.4 1 .1-.8.4-1.3.7-1.6-2.6-.3-5.3-1.3-5.3-5.8 0-1.3.5-2.3 1.2-3.1-.1-.3-.5-1.5.1-3 0 0 1-.3 3.2 1.2a11 11 0 0 1 5.8 0c2.2-1.5 3.2-1.2 3.2-1.2.6 1.5.2 2.7.1 3 .8.8 1.2 1.8 1.2 3.1 0 4.5-2.7 5.5-5.3 5.8.4.4.8 1.1.8 2.2v3.3c0 .4.2.7.8.6A11.5 11.5 0 0 0 12 .5Z" />
        </svg>
      )
    default:
      return null
  }
}

export function ScallopBadge({ tone = 'blue', size = 'md', icon, letter, className = '' }) {
  return (
    <span className={`scallop-badge scallop-${tone} scallop-${size} ${className}`}>
      <svg aria-hidden="true" viewBox="0 0 100 100" className="scallop-shape">
        <path fill="currentColor" d={SCALLOP_12_PATH} />
      </svg>
      <span className="scallop-inner">
        {icon ? <BansifyIcon name={icon} size={size === 'lg' ? 24 : size === 'sm' ? 16 : 20} /> : letter}
      </span>
    </span>
  )
}

export function ScallopWatermark({ className = '' }) {
  return (
    <svg aria-hidden="true" viewBox="0 0 100 100" className={`scallop-watermark ${className}`}>
      <path fill="currentColor" d={SCALLOP_12_PATH} />
    </svg>
  )
}

export function PageContextHeader({ tone = 'blue', icon, title, subtitle, action }) {
  return (
    <div className="page-context-bar">
      <div className="page-context-left">
        <ScallopBadge tone={tone} size="md" icon={icon} />
        <div className="page-context-copy">
          <h1 className="page-context-title">{title}</h1>
          {subtitle && <p className="page-context-sub">{subtitle}</p>}
        </div>
      </div>
      {action && <div className="page-context-action">{action}</div>}
    </div>
  )
}

export const NAV_ITEMS = [
  { id: 'home', href: '/', label: 'Home', icon: 'home', tone: 'blue', isRoute: true },
  { id: 'features', href: '/#features', label: 'Features', icon: 'extension', tone: 'blue' },
  { id: 'ecosystem', href: '/#ecosystem', label: 'Ecosystem', icon: 'layers', tone: 'purple' },
  { id: 'platforms', href: '/#platforms', label: 'Platforms', icon: 'tv', tone: 'peach' },
  { id: 'downloads', href: '/#downloads', label: 'Downloads', icon: 'download', tone: 'rose' },
  { id: 'reports', href: '/reports', label: 'Reports', icon: 'bug', tone: 'cyan', isRoute: true },
  { id: 'faq', href: '/#faq', label: 'FAQ', icon: 'help', tone: 'mint' }
]

const DRAWER_ITEMS = [
  { id: 'home', href: '/', label: 'Home', icon: 'home', tone: 'primary', isRoute: true },
  { id: 'features', href: '/#features', label: 'Features & Engine', icon: 'extension', tone: 'blue' },
  { id: 'ecosystem', href: '/#ecosystem', label: 'Bansify Ecosystem', icon: 'layers', tone: 'purple' },
  { id: 'platforms', href: '/#platforms', label: 'Devices & Platforms', icon: 'tv', tone: 'mint' },
  { id: 'downloads', href: '/#downloads', label: 'Latest Downloads', icon: 'download', tone: 'peach' },
  { id: 'reports', href: '/reports', label: 'Bug & Feature Reports', icon: 'bug', tone: 'rose', isRoute: true },
  { id: 'faq', href: '/#faq', label: 'Questions & Help', icon: 'help', tone: 'cyan' },
  { id: 'privacy', href: '/privacy', label: 'Privacy & Terms', icon: 'shield', tone: 'primary', isRoute: true }
]

export function TopPillBar({
  activeId,
  theme,
  onToggleTheme,
  onOpenDrawer,
  onOpenCommand,
  onNavigate,
  primaryDownloadUrl
}) {
  return (
    <header className="bansify-topbar-wrap">
      <div className="wrap">
        <div className="top-pill-bar" role="navigation" aria-label="Primary navigation">
          <div className="top-pill-left">
            <button
              type="button"
              className="scallop-icon-btn"
              aria-label="Open Bansify navigation drawer"
              onClick={onOpenDrawer}
            >
              <svg aria-hidden="true" viewBox="0 0 100 100" className="scallop-btn-bg">
                <path fill="currentColor" d={SCALLOP_12_PATH} />
              </svg>
              <span className="scallop-btn-fg">
                <BansifyIcon name="menu" size={19} />
              </span>
            </button>

            <a
              className="top-brand"
              href="/"
              onClick={(e) => {
                if (onNavigate) {
                  e.preventDefault()
                  onNavigate('/')
                }
              }}
            >
              <img src="/icon-192.png" alt="Bansify Browser icon" width="32" height="32" />
              <span className="top-brand-text">
                Bansify <span className="top-brand-accent">Browser</span>
              </span>
            </a>
          </div>

          <nav className="top-nav-pills" aria-label="Sections">
            {NAV_ITEMS.map((item) => {
              const isActive = activeId === item.id
              return (
                <a
                  key={item.id}
                  href={item.href}
                  aria-current={isActive ? 'page' : undefined}
                  className={`nav-pill-link ${isActive ? 'is-active' : ''}`}
                  onClick={(e) => {
                    if (item.isRoute && onNavigate) {
                      e.preventDefault()
                      onNavigate(item.href)
                    } else if (item.href.startsWith('/#') && window.location.pathname !== '/' && onNavigate) {
                      e.preventDefault()
                      onNavigate('/')
                      const hashId = item.href.slice(2)
                      window.setTimeout(() => {
                        document.getElementById(hashId)?.scrollIntoView({ behavior: 'smooth' })
                      }, 40)
                    }
                  }}
                >
                  {item.label}
                </a>
              )
            })}
          </nav>

          <div className="top-pill-right">
            <button
              type="button"
              className="quick-jump-chip"
              onClick={onOpenCommand}
              aria-label="Quick search and navigation (Ctrl+K)"
              title="Search sections… (Ctrl+K)"
            >
              <BansifyIcon name="search" size={16} />
              <span className="quick-jump-text">Search sections…</span>
              <kbd className="quick-jump-kbd">Ctrl+K</kbd>
            </button>

            <button
              type="button"
              className="scallop-icon-btn"
              onClick={onToggleTheme}
              aria-label={theme === 'dark' ? 'Switch to light theme' : 'Switch to dark theme'}
              title={theme === 'dark' ? 'Switch to light theme' : 'Switch to dark theme'}
            >
              <svg aria-hidden="true" viewBox="0 0 100 100" className="scallop-btn-bg">
                <path fill="currentColor" d={SCALLOP_12_PATH} />
              </svg>
              <span className="scallop-btn-fg">
                <BansifyIcon name={theme === 'dark' ? 'sun' : 'moon'} size={18} />
              </span>
            </button>

            <a
              className="btn btn-primary btn-top-download"
              href={primaryDownloadUrl}
              data-download="android"
            >
              <BansifyIcon name="download" size={17} />
              <span>Download</span>
            </a>
          </div>
        </div>
      </div>
    </header>
  )
}

export function BansifyDrawer({
  open,
  onClose,
  activeId,
  theme,
  onToggleTheme,
  onNavigate,
  release
}) {
  useEffect(() => {
    if (!open) return undefined
    const onKeyDown = (e) => {
      if (e.key === 'Escape') onClose()
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [open, onClose])

  if (!open) return null

  return (
    <div className="drawer-backdrop" onClick={onClose} role="presentation">
      <aside
        className="bansify-drawer"
        aria-label="Bansify Browser navigation"
        onClick={(e) => e.stopPropagation()}
      >
        <ScallopWatermark className="drawer-watermark" />

        <div className="drawer-top">
          {/* Brand Header (Exact match to Account Drawer) */}
          <div className="drawer-brand-row">
            <div className="drawer-brand-id">
              <span className="scallop-badge scallop-blue drawer-header-badge">
                <svg aria-hidden="true" viewBox="0 0 100 100" className="scallop-shape">
                  <path fill="currentColor" d={SCALLOP_12_PATH} />
                </svg>
                <span className="scallop-inner">
                  <BansifyIcon name="engine" size={20} />
                </span>
              </span>
              <span className="drawer-brand-title">
                Bansify <span className="text-pastel-blue">Browser</span>
              </span>
            </div>
            <button
              type="button"
              className="drawer-close-btn"
              onClick={onClose}
              aria-label="Close navigation drawer"
            >
              <BansifyIcon name="chevronLeft" size={20} />
            </button>
          </div>

          {/* Primary Navigation Pills (8 balanced rows, no divider clutter) */}
          <nav className="drawer-nav" aria-label="Browser website sections">
            {DRAWER_ITEMS.map((item) => {
              const isActive = activeId === item.id
              return (
                <a
                  key={item.id}
                  href={item.href}
                  aria-current={isActive ? 'page' : undefined}
                  className={`drawer-nav-item ${isActive ? 'is-active' : ''}`}
                  onClick={(e) => {
                    onClose()
                    if (item.isRoute && onNavigate) {
                      e.preventDefault()
                      onNavigate(item.href)
                    } else if (item.href.startsWith('/#') && window.location.pathname !== '/' && onNavigate) {
                      e.preventDefault()
                      onNavigate('/')
                      const hashId = item.href.slice(2)
                      window.setTimeout(() => {
                        document.getElementById(hashId)?.scrollIntoView({ behavior: 'smooth' })
                      }, 40)
                    }
                  }}
                >
                  <span className={`drawer-nav-icon ${isActive ? '' : `tone-${item.tone}`}`}>
                    <BansifyIcon name={item.icon} size={20} />
                  </span>
                  <span className="drawer-nav-label">{item.label}</span>
                </a>
              )
            })}
          </nav>
        </div>

        {/* Bottom Identity & Theme Footer Card (Exact match to Account Drawer) */}
        <div className="drawer-footer-card">
          <div className="drawer-footer-id">
            <span className="scallop-badge scallop-primary drawer-footer-scallop">
              <svg aria-hidden="true" viewBox="0 0 100 100" className="scallop-shape">
                <path fill="currentColor" d={SCALLOP_12_PATH} />
              </svg>
              <span className="scallop-inner drawer-footer-letter">B</span>
            </span>
            <div className="drawer-footer-copy">
              <div className="drawer-footer-name">Bansify Browser</div>
              <div className="drawer-footer-sub">
                {release ? `${release.tag} · browser.bansify.com` : 'browser.bansify.com'}
              </div>
            </div>
          </div>
          <button
            type="button"
            className="drawer-theme-btn"
            onClick={onToggleTheme}
            aria-label={theme === 'dark' ? 'Switch to light theme' : 'Switch to dark theme'}
            title={theme === 'dark' ? 'Switch to light theme' : 'Switch to dark theme'}
          >
            <BansifyIcon name={theme === 'dark' ? 'sun' : 'moon'} size={20} />
          </button>
        </div>
      </aside>
    </div>
  )
}

export function QuickJumpModal({
  open,
  onClose,
  onNavigate,
  onToggleTheme,
  theme,
  release,
  latestPage
}) {
  const [query, setQuery] = useState('')
  const inputRef = useRef(null)

  useEffect(() => {
    if (open) {
      setQuery('')
      window.setTimeout(() => inputRef.current?.focus(), 20)
    }
  }, [open])

  const entries = useMemo(() => [
    {
      title: 'Download Latest APK',
      subtitle: release ? `${release.tag} · Direct from GitHub Releases` : 'Latest signed Android build',
      icon: 'download',
      tone: 'mint',
      action: () => {
        window.location.href = release?.primary?.url || latestPage
      }
    },
    {
      title: 'Mozilla GeckoView & Firefox Extensions',
      subtitle: 'Built-in uBlock Origin, AMO add-ons & .xpi import',
      icon: 'extension',
      tone: 'blue',
      action: () => {
        onNavigate('/')
        window.setTimeout(() => document.getElementById('features')?.scrollIntoView({ behavior: 'smooth' }), 40)
      }
    },
    {
      title: 'Bansify Ecosystem Hub',
      subtitle: 'Mail, Drive, Notes & Encrypted Bansify Account Sync',
      icon: 'layers',
      tone: 'purple',
      action: () => {
        onNavigate('/')
        window.setTimeout(() => document.getElementById('ecosystem')?.scrollIntoView({ behavior: 'smooth' }), 40)
      }
    },
    {
      title: 'Platforms & Installation',
      subtitle: 'Android Phones, Tablets, Android TV & Desktop builds',
      icon: 'tv',
      tone: 'peach',
      action: () => {
        onNavigate('/')
        window.setTimeout(() => document.getElementById('platforms')?.scrollIntoView({ behavior: 'smooth' }), 40)
      }
    },
    {
      title: 'Release Assets & Checksums',
      subtitle: 'Browse all files in the latest GitHub release',
      icon: 'terminal',
      tone: 'cyan',
      action: () => {
        onNavigate('/')
        window.setTimeout(() => document.getElementById('downloads')?.scrollIntoView({ behavior: 'smooth' }), 40)
      }
    },
    {
      title: 'Bug Reports & Feature Requests',
      subtitle: 'Anonymous community tracker — no account required',
      icon: 'bug',
      tone: 'rose',
      action: () => onNavigate('/reports')
    },
    {
      title: 'Privacy Policy & Terms',
      subtitle: 'Zero telemetry, local browsing history & GPL v3.0',
      icon: 'shield',
      tone: 'mint',
      action: () => onNavigate('/privacy')
    },
    {
      title: theme === 'dark' ? 'Switch to Light Mode' : 'Switch to Dark Mode',
      subtitle: 'Toggle between Bansify Expressive Dark & Light surfaces',
      icon: theme === 'dark' ? 'sun' : 'moon',
      tone: 'peach',
      action: onToggleTheme
    }
  ], [release, latestPage, theme, onNavigate, onToggleTheme])

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase()
    if (!q) return entries
    return entries.filter(
      (item) =>
        item.title.toLowerCase().includes(q) ||
        item.subtitle.toLowerCase().includes(q)
    )
  }, [entries, query])

  if (!open) return null

  return (
    <div className="command-backdrop" onClick={onClose} role="presentation">
      <div
        className="command-dialog"
        role="dialog"
        aria-modal="true"
        aria-label="Quick navigation search"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="command-input-row">
          <BansifyIcon name="search" size={20} className="command-search-icon" />
          <input
            ref={inputRef}
            type="search"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Jump to features, APK, uBlock, reports, privacy…"
            aria-label="Search Bansify Browser site"
            onKeyDown={(e) => {
              if (e.key === 'Escape') onClose()
              if (e.key === 'Enter' && filtered[0]) {
                filtered[0].action()
                onClose()
              }
            }}
          />
          <button type="button" className="command-close-btn" onClick={onClose} aria-label="Close search">
            <BansifyIcon name="close" size={18} />
          </button>
        </div>

        <div className="command-list">
          {filtered.length === 0 ? (
            <p className="command-empty">No matching sections found.</p>
          ) : (
            filtered.map((item) => (
              <button
                key={item.title}
                type="button"
                className="command-item"
                onClick={() => {
                  item.action()
                  onClose()
                }}
              >
                <ScallopBadge tone={item.tone} size="sm" icon={item.icon} />
                <span className="command-item-copy">
                  <strong>{item.title}</strong>
                  <span>{item.subtitle}</span>
                </span>
              </button>
            ))
          )}
        </div>
      </div>
    </div>
  )
}
