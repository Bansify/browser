import { useCallback, useEffect, useMemo, useState } from 'react'
import {
  PLATFORMS,
  REPO,
  RELEASES_PAGE,
  LATEST_PAGE,
  detectPlatform,
  downloadUrlFor,
  fetchLatestRelease
} from './lib/release.js'
import {
  BansifyDrawer,
  BansifyIcon,
  PageContextHeader,
  QuickJumpModal,
  ScallopBadge,
  ScallopWatermark,
  TopPillBar
} from './components/BansifyPrimitives.jsx'
import LegalPage, { legalPath } from './pages/Legal.jsx'
import ReportsPage, { isReportsPath } from './pages/Reports.jsx'
import { completeOAuthCallbackIfPresent } from './lib/adminAuth.js'

const THEME_KEY = 'bansify-web-theme'

const SPEC_TILES = [
  {
    tone: 'rose',
    icon: 'engine',
    tag: 'RUNTIME',
    title: 'GeckoView',
    subtitle: 'Mozilla Firefox Engine'
  },
  {
    tone: 'mint',
    icon: 'extension',
    tag: 'ADD-ONS',
    title: 'uBlock + .xpi',
    subtitle: 'AMO & Local Import'
  },
  {
    tone: 'peach',
    icon: 'tv',
    tag: 'BIG SCREEN',
    title: 'Android TV',
    subtitle: 'D-Pad + Virtual Cursor'
  },
  {
    tone: 'purple',
    icon: 'lock',
    tag: 'E2EE SYNC',
    title: 'Zero History',
    subtitle: 'Bookmarks & Passwords'
  }
]

const FEATURES = [
  {
    tone: 'blue',
    icon: 'engine',
    tag: 'GECKOVIEW',
    title: 'Pure Mozilla GeckoView',
    body: 'Powered exclusively by GeckoView so site sessions, OAuth popups, cookies, Enhanced Tracking Protection and Total Cookie Protection (dFPI) stay rock solid.'
  },
  {
    tone: 'mint',
    icon: 'extension',
    tag: 'EXTENSIONS',
    title: 'uBlock Origin + Firefox AMO',
    body: 'Ships with uBlock Origin ready out of the box. Install add-ons straight from addons.mozilla.org or import local .xpi bundles from storage.'
  },
  {
    tone: 'purple',
    icon: 'account',
    tag: 'ISOLATION',
    title: 'Multi-Profile Containers',
    body: 'Keep Personal, Work, Study or custom profiles isolated with separate tabs, cookies, themes and per-profile encrypted cloud sync.'
  },
  {
    tone: 'peach',
    icon: 'tv',
    tag: 'LIVING ROOM',
    title: 'Android TV & Virtual Cursor',
    body: 'Automatically detects Android TV and Google TV hardware to unlock D-Pad spatial focus plus an adjustable remote virtual mouse pointer.'
  },
  {
    tone: 'cyan',
    icon: 'gesture',
    tag: 'GESTURES',
    title: 'Chrome-Class Gestures',
    body: 'Swipe left or right on the address bar to switch tabs, drag the 3-dot or tab button in one stroke, or hold URLs for tracker-free clean copy.'
  },
  {
    tone: 'rose',
    icon: 'palette',
    tag: 'EXPRESSIVE',
    title: 'Expressive & Force Dark Mode',
    body: 'Switch between Bansify Expressive and Simple palettes across Light and Dark modes, with automatic native dark web and optional Force Dark.'
  }
]

const ECOSYSTEM_APPS = [
  {
    name: 'Bansify Mail',
    host: 'mail.bansify.com',
    href: 'https://mail.bansify.com',
    description: 'Clean custom Bansify inbox integrated right inside the browser home dock and quick sheet.',
    badge: 'Integrated',
    tone: 'blue',
    icon: 'mail'
  },
  {
    name: 'Bansify Drive',
    host: 'drive.bansify.com',
    href: 'https://drive.bansify.com',
    description: 'Back up files, photos and browser downloads directly on your Bansify cloud storage.',
    badge: 'Unlimited',
    tone: 'mint',
    icon: 'drive'
  },
  {
    name: 'Bansify Notes',
    host: 'notes.bansify.com',
    href: 'https://notes.bansify.com',
    description: 'Capture links, research snippets and quick ideas without leaving the browser.',
    badge: 'Built In',
    tone: 'rose',
    icon: 'notes'
  },
  {
    name: 'Bansify Account & Sync',
    host: 'accounts.bansify.com',
    href: 'https://accounts.bansify.com',
    description: 'OAuth 2.0 + PKCE sync for bookmarks, open tabs and AES-GCM encrypted passwords — history never leaves your device.',
    badge: 'AES-GCM',
    tone: 'purple',
    icon: 'lock'
  }
]

const PLATFORM_CARDS = [
  {
    id: 'android',
    tone: 'mint',
    icon: 'download',
    name: 'Android TV, Phone & Tablet',
    detail: 'Android 7.0+ · Signed Release APK',
    note: 'Direct APK from GitHub Releases, or auto-update via Obtainium and Orion Store with the same signing key.'
  },
  {
    id: 'windows',
    tone: 'blue',
    icon: 'terminal',
    name: 'Windows 10 & 11',
    detail: 'Portable .zip package',
    note: 'Desktop release archive published automatically on GitHub when desktop builds ship.'
  },
  {
    id: 'linux',
    tone: 'purple',
    icon: 'layers',
    name: 'Linux',
    detail: '.deb & universal .tar.gz',
    note: 'Debian/Ubuntu package and archive builds when included in the active GitHub release.'
  },
  {
    id: 'macos',
    tone: 'peach',
    icon: 'engine',
    name: 'macOS',
    detail: 'Apple Silicon & Intel .zip',
    note: 'Unzip and move Bansify Browser.app into your Applications folder when published.'
  }
]

const FAQ = [
  {
    q: 'Which browser engine does Bansify Browser use?',
    a: 'Bansify Browser is powered exclusively by Mozilla GeckoView. Removing the dual Chromium WebView engine eliminated cookie/OAuth login mismatches and brought full Firefox WebExtension support, Strict Enhanced Tracking Protection and Total Cookie Protection.'
  },
  {
    q: 'Do Firefox extensions and uBlock Origin work out of the box?',
    a: 'Yes. uBlock Origin ships pre-installed as the default extension, and you can browse addons.mozilla.org (AMO) or import local .xpi files with per-extension Private Browsing permissions.'
  },
  {
    q: 'Is Bansify Browser free and open source?',
    a: 'Yes. Bansify Browser is free software under GNU GPL v3.0. All release binaries come directly from the public GitHub repository Bansify/browser.'
  },
  {
    q: 'What if I want the legacy lightweight WebView edition?',
    a: 'A separate legacy edition called Bansify Browser Lite (Bansify/BrowserLite on GitHub) exists for users who specifically need a small system WebView APK, though everyday users should choose this main GeckoView browser for reliability and active updates.'
  },
  {
    q: 'How does Bansify Sync handle privacy?',
    a: 'Signing in with Bansify Account uses OAuth 2.0 + PKCE and client-side AES-GCM encryption for bookmarks, open tabs, shortcuts and saved credentials. Your browsing history is never synced and never leaves your device.'
  }
]

function useTheme() {
  const [theme, setTheme] = useState(() => {
    try {
      const saved = window.localStorage.getItem(THEME_KEY)
      return saved === 'light' || saved === 'dark' ? saved : 'dark'
    } catch {
      return 'dark'
    }
  })

  useEffect(() => {
    document.documentElement.setAttribute('data-theme', theme)
    const meta = document.head.querySelector('meta[name="theme-color"]')
    if (meta) {
      meta.setAttribute('content', theme === 'light' ? '#F7F5FA' : '#121118')
    }
    try {
      window.localStorage.setItem(THEME_KEY, theme)
    } catch {
      /* ignore private mode storage error */
    }
  }, [theme])

  const toggleTheme = useCallback(() => {
    setTheme((prev) => (prev === 'dark' ? 'light' : 'dark'))
  }, [])

  return { theme, toggleTheme }
}

function useRelease() {
  const [release, setRelease] = useState(null)
  const [status, setStatus] = useState('loading')

  useEffect(() => {
    let cancelled = false
    fetchLatestRelease()
      .then((data) => {
        if (cancelled) return
        setRelease(data)
        setStatus('ready')
      })
      .catch(() => {
        if (!cancelled) setStatus('fallback')
      })
    return () => {
      cancelled = true
    }
  }, [])

  return { release, status }
}

function Hero({ release, status, platform, onNavigate }) {
  const [copiedId, setCopiedId] = useState(false)

  const primaryLabel = release
    ? `Download for ${PLATFORMS[platform]?.short ?? 'Android'}`
    : 'Download Latest APK'

  const copyPackageId = () => {
    navigator.clipboard?.writeText('com.bansify.browser').then(
      () => {
        setCopiedId(true)
        window.setTimeout(() => setCopiedId(false), 1800)
      },
      () => {}
    )
  }

  return (
    <section className="hero-section" id="top">
      <div className="wrap">
        <PageContextHeader
          tone="blue"
          icon="engine"
          title="Bansify Browser"
          subtitle="Mozilla GeckoView · Firefox Extensions · Zero Telemetry · Made in India ❤️ Made for the World"
          action={
            <a
              className="mini-pill-link"
              href={`https://github.com/${REPO}`}
              target="_blank"
              rel="noopener"
            >
              <BansifyIcon name="github" size={16} />
              <span>Bansify/browser</span>
            </a>
          }
        />

        <div className="hero-bento-grid">
          {/* Primary Expressive Hero Card */}
          <article className="expressive-card hero-main-card">
            <ScallopWatermark className="card-watermark" />

            <div className="hero-status-row">
              <span className="status-pill status-pill-mint">
                <span className="status-dot" aria-hidden="true" />
                {release ? (
                  <>
                    Latest {release.tag}
                    {release.publishedLabel ? ` · ${release.publishedLabel}` : ''}
                  </>
                ) : status === 'fallback' ? (
                  'Signed GitHub Releases'
                ) : (
                  'Checking latest release…'
                )}
              </span>

              <span className="status-pill status-pill-purple">
                Mozilla GeckoView
              </span>
            </div>

            <div>
              <h2 className="hero-headline">
                Privacy-first browser with{' '}
                <span className="hero-headline-accent">real Firefox add-ons</span>.
              </h2>
              <p className="hero-lede" style={{ marginTop: 12 }}>
                Built exclusively on Mozilla GeckoView for Android phones, tablets and Android TV.
                Enjoy uBlock Origin pre-installed, multi-profile container isolation, Chrome-grade
                gestures and end-to-end encrypted Bansify Sync — with zero trackers.
              </p>
            </div>

            <div className="hero-actions">
              <a
                className="btn btn-primary btn-lg"
                href={release ? downloadUrlFor(release, platform) : LATEST_PAGE}
                data-download={platform}
              >
                <BansifyIcon name="download" size={19} />
                <span>{primaryLabel}</span>
              </a>

              <a className="btn btn-tonal btn-lg" href="#downloads">
                Release Assets
              </a>

              <button
                type="button"
                className="package-copy-chip"
                onClick={copyPackageId}
                aria-label="Copy Android package identifier com.bansify.browser"
              >
                <span>com.bansify.browser</span>
                <BansifyIcon name={copiedId ? 'check' : 'copy'} size={15} />
              </button>
            </div>

            <div className="hero-badges-strip">
              <a
                className="mini-pill-link"
                href={`https://apps.obtainium.imranr.dev/redirect?r=https://github.com/${REPO}`}
                target="_blank"
                rel="noopener"
              >
                <BansifyIcon name="refresh" size={15} />
                <span>Obtainium Auto-Updates</span>
              </a>
              <a
                className="mini-pill-link"
                href="https://rookieenough.github.io/Orion-Data/app/?id=com.bansify.browser"
                target="_blank"
                rel="noopener"
              >
                <BansifyIcon name="extension" size={15} />
                <span>Orion Store</span>
              </a>
              <a
                className="mini-pill-link"
                href="/reports"
                onClick={(e) => {
                  e.preventDefault()
                  onNavigate('/reports')
                }}
              >
                <BansifyIcon name="bug" size={15} />
                <span>Community Reports</span>
              </a>
            </div>
          </article>

          {/* Right Identity + 2x2 Pastel Bento Grid (Matches Account / About Screens) */}
          <aside className="expressive-card hero-spec-card" aria-label="Browser highlights">
            <div className="identity-banner">
              <div className="identity-icon-shell">
                <ScallopBadge tone="purple" size="lg" letter="" />
                <img
                  src="/icon-512.png"
                  alt="Bansify Browser emblem"
                  width="54"
                  height="54"
                  style={{ position: 'absolute' }}
                />
              </div>
              <div className="identity-copy">
                <h2>Bansify Mobile &amp; TV</h2>
                <p>Free · GNU GPL v3.0 · No account required</p>
              </div>
            </div>

            <div className="pastel-grid-2x2">
              {SPEC_TILES.map((tile) => (
                <div key={tile.title} className={`pastel-tile tone-${tile.tone}`}>
                  <div className="pastel-tile-head">
                    <span className="pastel-tile-icon">
                      <BansifyIcon name={tile.icon} size={18} />
                    </span>
                    <span className="pastel-tile-tag">{tile.tag}</span>
                  </div>
                  <strong>{tile.title}</strong>
                  <span>{tile.subtitle}</span>
                </div>
              ))}
            </div>
          </aside>
        </div>
      </div>
    </section>
  )
}

function Features() {
  return (
    <section className="section" id="features">
      <div className="wrap">
        <div className="section-header-row">
          <div>
            <p className="section-eyebrow">Architecture &amp; Capabilities</p>
            <h2 className="section-title">Designed like every Bansify app — built for real browsing</h2>
            <p className="section-lede">
              Unified Material 3 Expressive craft meets full desktop-grade Mozilla GeckoView power,
              real Firefox add-ons and privacy defaults that protect you automatically.
            </p>
          </div>
        </div>

        <div className="feature-bento-grid">
          {FEATURES.map((feature) => (
            <article className="feature-bento-card" key={feature.title}>
              <ScallopWatermark className="card-watermark" />
              <div className="feature-card-top">
                <ScallopBadge tone={feature.tone} size="md" icon={feature.icon} />
                <span className="feature-chip">{feature.tag}</span>
              </div>
              <h3>{feature.title}</h3>
              <p>{feature.body}</p>
            </article>
          ))}
        </div>
      </div>
    </section>
  )
}

function Ecosystem() {
  return (
    <section className="section" id="ecosystem">
      <div className="wrap">
        <div className="section-header-row">
          <div>
            <p className="section-eyebrow">Bansify Suite</p>
            <h2 className="section-title">One design language, one encrypted ecosystem</h2>
            <p className="section-lede">
              Reach Mail, Drive, Notes and Bansify Account sync straight from the browser Home Hub —
              styled identically across every Bansify web and mobile app.
            </p>
          </div>
          <a
            className="btn btn-tonal"
            href="https://bansify.com"
            target="_blank"
            rel="noopener"
          >
            <span>Explore bansify.com</span>
            <BansifyIcon name="arrowUpRight" size={16} />
          </a>
        </div>

        <div className="grouped-stack">
          {ECOSYSTEM_APPS.map((app) => (
            <a
              key={app.name}
              href={app.href}
              target="_blank"
              rel="noopener"
              className="grouped-row grouped-row-interactive"
            >
              <div className="grouped-row-main">
                <ScallopBadge tone={app.tone} size="md" icon={app.icon} />
                <div className="grouped-row-copy">
                  <div className="grouped-row-title-line">
                    <h3>{app.name}</h3>
                    <span className="host-mono">{app.host}</span>
                  </div>
                  <p>{app.description}</p>
                </div>
              </div>

              <div className="grouped-row-trailing">
                <span className={`status-pill status-pill-${app.tone}`}>{app.badge}</span>
                <BansifyIcon name="arrowUpRight" size={17} />
              </div>
            </a>
          ))}
        </div>
      </div>
    </section>
  )
}

function Platforms({ release }) {
  return (
    <section className="section" id="platforms">
      <div className="wrap">
        <div className="section-header-row">
          <div>
            <p className="section-eyebrow">Devices &amp; Packages</p>
            <h2 className="section-title">Get Bansify Browser for your device</h2>
            <p className="section-lede">
              Same signing key across GitHub Releases, Obtainium and Orion Store so upgrades install cleanly without losing data.
            </p>
          </div>
        </div>

        <div className="platform-bento-grid">
          {PLATFORM_CARDS.map((platform) => {
            const file = release?.byPlatform?.[platform.id]
            return (
              <article className="platform-bento-card" key={platform.id}>
                <div className="platform-bento-head">
                  <ScallopBadge tone={platform.tone} size="md" icon={platform.icon} />
                  {file && <span className="platform-size-pill">{file.sizeLabel}</span>}
                </div>

                <h3>{platform.name}</h3>

                <div className="platform-nested-box">
                  <span className="platform-detail-line">{platform.detail}</span>
                  <span className="platform-note-line">{platform.note}</span>
                </div>

                <a
                  className="btn btn-primary btn-block"
                  href={release ? downloadUrlFor(release, platform.id) : LATEST_PAGE}
                  data-download={platform.id}
                >
                  <BansifyIcon name="download" size={17} />
                  <span>{PLATFORMS[platform.id].fallbackLabel}</span>
                </a>
              </article>
            )
          })}
        </div>
      </div>
    </section>
  )
}

function Downloads({ release, status }) {
  const files = useMemo(() => {
    if (!release) return []
    return [...release.files].sort((a, b) => a.name.localeCompare(b.name))
  }, [release])

  return (
    <section className="section" id="downloads">
      <div className="wrap">
        <div className="section-header-row">
          <div>
            <p className="section-eyebrow">GitHub Releases</p>
            <h2 className="section-title">Latest signed release assets</h2>
            <p className="section-lede">
              Served straight from <code className="mono-code">github.com/{REPO}</code> with zero third-party mirrors.
            </p>
          </div>
        </div>

        {status === 'loading' && (
          <div className="notice-card">
            <p>Reading the latest published release from GitHub…</p>
          </div>
        )}

        {status === 'fallback' && (
          <div className="notice-card">
            <p>
              Could not fetch the live GitHub API asset table right now (rate limit or offline).
              Use the button to open the latest GitHub Releases page directly.
            </p>
            <a className="btn btn-pastel-peach" href={LATEST_PAGE} target="_blank" rel="noopener">
              <BansifyIcon name="arrowUpRight" size={16} />
              <span>Open GitHub Releases</span>
            </a>
          </div>
        )}

        {release && (
          <>
            <div className="release-bar">
              <span className="status-pill status-pill-mint">{release.tag}</span>
              {release.publishedLabel && (
                <span className="muted small">Published {release.publishedLabel}</span>
              )}
              <a className="link small" href={release.pageUrl} target="_blank" rel="noopener">
                Read release notes →
              </a>
            </div>

            <div className="release-table-shell">
              <div className="table-scroll">
                <table>
                  <caption className="sr-only">Files in the {release.tag} release</caption>
                  <thead>
                    <tr>
                      <th scope="col">Package File</th>
                      <th scope="col">Size</th>
                      <th scope="col">Downloads</th>
                      <th scope="col">
                        <span className="sr-only">Download link</span>
                      </th>
                    </tr>
                  </thead>
                  <tbody>
                    {files.map((file) => (
                      <tr key={file.name}>
                        <td className="file-name">{file.name}</td>
                        <td>{file.sizeLabel}</td>
                        <td>{file.downloads ?? 0}</td>
                        <td className="file-action">
                          <a className="btn btn-tonal" href={file.url}>
                            Download
                          </a>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          </>
        )}
      </div>
    </section>
  )
}

function CommunityBanner({ onNavigate }) {
  return (
    <section className="section" id="community-feedback">
      <div className="wrap">
        <div className="community-banner-card">
          <ScallopWatermark className="card-watermark" />
          <div className="community-banner-left">
            <ScallopBadge tone="peach" size="lg" icon="bug" />
            <div>
              <p className="section-eyebrow">Community Bug &amp; Idea Tracker</p>
              <h2>Found a bug or want a new feature?</h2>
              <p>
                Browse anonymous bug reports and feature requests grouped by category, upvote ideas,
                or submit your own straight from this portal — no account required.
              </p>
            </div>
          </div>

          <a
            className="btn btn-pastel-mint btn-lg"
            href="/reports"
            onClick={(e) => {
              e.preventDefault()
              onNavigate('/reports')
            }}
          >
            <BansifyIcon name="bug" size={18} />
            <span>Open Reports Tracker</span>
          </a>
        </div>
      </div>
    </section>
  )
}

function Faq() {
  return (
    <section className="section" id="faq">
      <div className="wrap narrow">
        <div className="section-header-row">
          <div>
            <p className="section-eyebrow">Answers</p>
            <h2 className="section-title">Frequently asked questions</h2>
          </div>
        </div>

        <div className="faq-group">
          {FAQ.map((item) => (
            <details className="faq-item" key={item.q}>
              <summary>{item.q}</summary>
              <p>{item.a}</p>
            </details>
          ))}
        </div>
      </div>
    </section>
  )
}

function Footer({ release, onNavigate }) {
  return (
    <footer className="site-footer">
      <div className="wrap">
        <div className="footer-card">
          <div className="footer-brand-col">
            <a
              className="top-brand"
              href="/"
              onClick={(e) => {
                if (onNavigate && window.location.pathname !== '/') {
                  e.preventDefault()
                  onNavigate('/')
                }
              }}
            >
              <img src="/icon-192.png" alt="" width="30" height="30" />
              <span className="top-brand-text">
                Bansify <span className="top-brand-accent">Browser</span>
              </span>
            </a>
            <p className="muted small">
              Made in India ❤️ Made for the World · GNU GPL v3.0
              {release ? ` · Latest ${release.tag}` : ''}
            </p>
          </div>

          <div className="footer-links">
            <a
              className="footer-pill"
              href="/reports"
              onClick={(e) => {
                e.preventDefault()
                onNavigate('/reports')
              }}
            >
              Reports
            </a>
            <a
              className="footer-pill"
              href={`https://github.com/${REPO}`}
              target="_blank"
              rel="noopener"
            >
              GitHub
            </a>
            <a
              className="footer-pill"
              href={RELEASES_PAGE}
              target="_blank"
              rel="noopener"
            >
              Releases
            </a>
            <a
              className="footer-pill"
              href="https://bansify.com"
              target="_blank"
              rel="noopener"
            >
              bansify.com
            </a>
            <a
              className="footer-pill"
              href="/privacy"
              onClick={(e) => {
                e.preventDefault()
                onNavigate('/privacy')
              }}
            >
              Privacy
            </a>
            <a
              className="footer-pill"
              href="/terms"
              onClick={(e) => {
                e.preventDefault()
                onNavigate('/terms')
              }}
            >
              Terms
            </a>
          </div>
        </div>
      </div>
    </footer>
  )
}

export default function App() {
  const { theme, toggleTheme } = useTheme()
  const { release, status } = useRelease()
  const platform = useMemo(() => detectPlatform(), [])
  const [drawerOpen, setDrawerOpen] = useState(false)
  const [commandOpen, setCommandOpen] = useState(false)

  const [authCallbackError, setAuthCallbackError] = useState('')
  const [route, setRoute] = useState(() => ({
    pathname: window.location.pathname,
    hash: window.location.hash
  }))

  useEffect(() => {
    let active = true
    completeOAuthCallbackIfPresent().then((result) => {
      if (!active || !result.handled) return
      setRoute({ pathname: result.returnPath || '/reports', hash: '' })
      setAuthCallbackError(result.ok ? '' : (result.error || 'Sign-in failed.'))
    })
    return () => { active = false }
  }, [])

  useEffect(() => {
    const syncRoute = () => {
      setRoute({
        pathname: window.location.pathname,
        hash: window.location.hash
      })
    }
    window.addEventListener('popstate', syncRoute)
    window.addEventListener('hashchange', syncRoute)
    return () => {
      window.removeEventListener('popstate', syncRoute)
      window.removeEventListener('hashchange', syncRoute)
    }
  }, [])

  useEffect(() => {
    const onGlobalKeyDown = (e) => {
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault()
        setCommandOpen((prev) => !prev)
      }
    }
    window.addEventListener('keydown', onGlobalKeyDown)
    return () => window.removeEventListener('keydown', onGlobalKeyDown)
  }, [])

  const navigateTo = useCallback((targetPath) => {
    if (window.location.pathname !== targetPath || window.location.hash) {
      window.history.pushState({}, '', targetPath)
      setRoute({ pathname: targetPath, hash: '' })
      window.scrollTo(0, 0)
    }
  }, [])

  const legal = legalPath(route.pathname)
  const reportsActive = isReportsPath(route.pathname, route.hash)
  const activeNavId = reportsActive
    ? 'reports'
    : legal
      ? 'privacy'
      : route.hash?.slice(1) || 'home'

  const primaryDownloadUrl = release ? downloadUrlFor(release, platform) : LATEST_PAGE

  return (
    <div className="app-shell">
      <ScallopWatermark className="canvas-ambient" />

      <a className="skip-link" href="#main-content">
        Skip to content
      </a>

      <TopPillBar
        activeId={activeNavId}
        theme={theme}
        onToggleTheme={toggleTheme}
        onOpenDrawer={() => setDrawerOpen(true)}
        onOpenCommand={() => setCommandOpen(true)}
        onNavigate={navigateTo}
        primaryDownloadUrl={primaryDownloadUrl}
      />

      <BansifyDrawer
        open={drawerOpen}
        onClose={() => setDrawerOpen(false)}
        activeId={activeNavId}
        theme={theme}
        onToggleTheme={toggleTheme}
        onNavigate={navigateTo}
        release={release}
      />

      <QuickJumpModal
        open={commandOpen}
        onClose={() => setCommandOpen(false)}
        onNavigate={navigateTo}
        onToggleTheme={toggleTheme}
        theme={theme}
        release={release}
        latestPage={LATEST_PAGE}
      />

      <main id="main-content">
        {legal ? (
          <LegalPage path={legal} onNavigateHome={() => navigateTo('/')} />
        ) : reportsActive ? (
          <ReportsPage
            onNavigateHome={() => navigateTo('/')}
            initialAuthError={authCallbackError}
            onClearAuthError={() => setAuthCallbackError('')}
          />
        ) : (
          <>
            <Hero release={release} status={status} platform={platform} onNavigate={navigateTo} />
            <Features />
            <Ecosystem />
            <Platforms release={release} />
            <Downloads release={release} status={status} />
            <CommunityBanner onNavigate={navigateTo} />
            <Faq />
          </>
        )}
      </main>

      <Footer release={release} onNavigate={navigateTo} />
    </div>
  )
}
