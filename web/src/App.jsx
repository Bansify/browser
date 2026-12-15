import { useEffect, useMemo, useState } from 'react'
import {
  PLATFORMS,
  REPO,
  RELEASES_PAGE,
  LATEST_PAGE,
  detectPlatform,
  downloadUrlFor,
  fetchLatestRelease
} from './lib/release.js'
import LegalPage, { legalPath } from './pages/Legal.jsx'
import ReportsPage, { isReportsPath } from './pages/Reports.jsx'

const NAV = [
  { href: '/#features', label: 'Features' },
  { href: '/#platforms', label: 'Platforms' },
  { href: '/#downloads', label: 'Downloads' },
  { href: '/reports', label: 'Reports', isRoute: true },
  { href: '/#faq', label: 'FAQ' }
]

const FEATURES = [
  {
    title: 'Built for a TV remote',
    body: 'D-Pad navigation moves between links, scrolls pages and controls video, so the whole browser works from a standard remote. Keyboard and mouse work exactly as on a desktop.',
    icon: 'remote'
  },
  {
    title: 'Chromium WebView engine',
    body: 'Pages render in the system Chromium WebView, so modern sites, video playback and web apps behave the way they do on a phone.',
    icon: 'engine'
  },
  {
    title: 'Ad blocker included',
    body: 'Network-level ad and tracker blocking is on by default, which keeps pages lighter and faster on low-power TV hardware.',
    icon: 'shield'
  },
  {
    title: 'File manager and downloads',
    body: 'Browse storage, rename and delete files, and track every download with progress and resume — without leaving the browser.',
    icon: 'folder'
  },
  {
    title: 'Notepad and clipboard',
    body: 'A TV notepad and a clipboard history sit next to your tabs, which makes typing on a remote far less painful.',
    icon: 'note'
  },
  {
    title: 'Small and fast',
    body: 'No bundled engine, no background services you did not ask for. The APK stays light so it installs on TVs with very little free storage.',
    icon: 'bolt'
  }
]

const PLATFORM_CARDS = [
  {
    id: 'android',
    name: 'Android TV, Google TV, phone and tablet',
    detail: 'Android 8.0 and newer · signed APK',
    note: 'Install from Google Play, or side-load the APK from the latest release.'
  },
  {
    id: 'windows',
    name: 'Windows 10 and 11',
    detail: 'Portable .zip with Install.bat',
    note: 'Creates Desktop and Start Menu shortcuts with the browser icon.'
  },
  {
    id: 'linux',
    name: 'Linux',
    detail: '.deb for Ubuntu, Debian and Mint',
    note: 'Adds the launcher, icon and desktop entry automatically. A universal .tar.gz is also published.'
  },
  {
    id: 'macos',
    name: 'macOS',
    detail: 'Apple Silicon and Intel .zip',
    note: 'Unzip and drag Bansify Browser.app into Applications.'
  }
]

const FAQ = [
  {
    q: 'Is Bansify Browser free?',
    a: 'Yes. Bansify Browser is free to download and use on Android TV, phones, tablets, Linux, Windows and macOS.'
  },
  {
    q: 'How do I install the APK on Android TV?',
    a: 'Download the latest APK from this site or from the GitHub releases page, allow Install unknown apps for your file manager in Android TV settings, then open the APK and install it. Bansify Browser is also published on Google Play.'
  },
  {
    q: 'Which Android versions are supported?',
    a: 'Android 8.0 and newer, including Android TV and Google TV devices, phones and tablets.'
  },
  {
    q: 'Does it work with a TV remote?',
    a: 'Yes. The browser is built around D-Pad navigation, so a standard remote can move between links, scroll pages and control video playback. Physical keyboards and mice are supported too.'
  },
  {
    q: 'Where does the download come from?',
    a: 'Every download button points at the newest release published in the public GitHub repository Bansify/browser, so you always get the latest signed build.'
  }
]

function Icon({ name, size = 22 }) {
  const common = {
    width: size,
    height: size,
    viewBox: '0 0 24 24',
    fill: 'none',
    stroke: 'currentColor',
    strokeWidth: 1.7,
    strokeLinecap: 'round',
    strokeLinejoin: 'round',
    'aria-hidden': 'true'
  }
  switch (name) {
    case 'remote':
      return (
        <svg {...common}>
          <rect x="7" y="2.5" width="10" height="19" rx="4" />
          <circle cx="12" cy="7" r="1.6" />
          <path d="M9.5 12.5h5M9.5 16.5h5" />
        </svg>
      )
    case 'engine':
      return (
        <svg {...common}>
          <circle cx="12" cy="12" r="9" />
          <path d="M3.2 9h17.6M3.2 15h17.6M12 3c2.6 2.4 4 5.6 4 9s-1.4 6.6-4 9c-2.6-2.4-4-5.6-4-9s1.4-6.6 4-9Z" />
        </svg>
      )
    case 'shield':
      return (
        <svg {...common}>
          <path d="M12 3 5 6v5.5c0 4.3 2.9 7.6 7 9.5 4.1-1.9 7-5.2 7-9.5V6l-7-3Z" />
          <path d="m9 12 2 2 4-4" />
        </svg>
      )
    case 'folder':
      return (
        <svg {...common}>
          <path d="M3 7a2 2 0 0 1 2-2h4l2 2.5h8a2 2 0 0 1 2 2V17a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7Z" />
          <path d="M12 11.5v5m0 0-2-2m2 2 2-2" />
        </svg>
      )
    case 'note':
      return (
        <svg {...common}>
          <rect x="4" y="3.5" width="16" height="17" rx="2.5" />
          <path d="M8 8h8M8 12h8M8 16h5" />
        </svg>
      )
    case 'bolt':
      return (
        <svg {...common}>
          <path d="M13.5 2.5 5 13.5h5.5L9.5 21.5 18 10.5h-5.5l1-8Z" />
        </svg>
      )
    case 'download':
      return (
        <svg {...common}>
          <path d="M12 3v11m0 0 4-4m-4 4-4-4M4 19.5h16" />
        </svg>
      )
    case 'github':
      return (
        <svg width={size} height={size} viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
          <path d="M12 .5a11.5 11.5 0 0 0-3.6 22.4c.6.1.8-.2.8-.6v-2c-3.2.7-3.9-1.5-3.9-1.5-.5-1.3-1.3-1.7-1.3-1.7-1-.7.1-.7.1-.7 1.1.1 1.7 1.1 1.7 1.1 1 1.8 2.7 1.3 3.4 1 .1-.8.4-1.3.7-1.6-2.6-.3-5.3-1.3-5.3-5.8 0-1.3.5-2.3 1.2-3.1-.1-.3-.5-1.5.1-3 0 0 1-.3 3.2 1.2a11 11 0 0 1 5.8 0c2.2-1.5 3.2-1.2 3.2-1.2.6 1.5.2 2.7.1 3 .8.8 1.2 1.8 1.2 3.1 0 4.5-2.7 5.5-5.3 5.8.4.4.8 1.1.8 2.2v3.3c0 .4.2.7.8.6A11.5 11.5 0 0 0 12 .5Z" />
        </svg>
      )
    case 'play':
      return (
        <svg width={size} height={size} viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
          <path d="M3.6 2.3a1 1 0 0 0-.6.9v17.6a1 1 0 0 0 .6.9l9.2-9.7L3.6 2.3Zm11 8.1 2.7-2.8-9-5.1a1 1 0 0 0-.3-.1l6.6 8Zm0 3.2-6.6 8c.1 0 .2 0 .3-.1l9-5.1-2.7-2.8Zm1.5-1.6 3.4-1.9a1 1 0 0 0 0-1.7l-3.4-1.9-2.9 2.7 2.9 2.8Z" />
        </svg>
      )
    default:
      return null
  }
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

function Header({ release, onNavigate }) {
  const [open, setOpen] = useState(false)
  const handleLink = (e, href, isRoute) => {
    if (isRoute && onNavigate) {
      e.preventDefault()
      setOpen(false)
      onNavigate(href)
    } else {
      setOpen(false)
    }
  }

  return (
    <header className="site-header">
      <div className="wrap header-inner">
        <a
          className="brand"
          href="/"
          aria-label="Bansify Browser home"
          onClick={(e) => {
            if (onNavigate && window.location.pathname !== '/') {
              e.preventDefault()
              onNavigate('/')
            }
          }}
        >
          <img src="/icon-192.png" alt="" width="36" height="36" />
          <span>Bansify Browser</span>
        </a>
        <nav className="nav-desktop" aria-label="Sections">
          {NAV.map((item) => (
            <a
              key={item.href}
              href={item.href}
              onClick={(e) => handleLink(e, item.href, item.isRoute)}
            >
              {item.label}
            </a>
          ))}
        </nav>
        <div className="header-actions">
          <a className="btn btn-ghost" href={`https://github.com/${REPO}`} target="_blank" rel="noopener">
            <Icon name="github" size={18} />
            <span>GitHub</span>
          </a>
          <a className="btn btn-primary" href={LATEST_PAGE} data-download="android">
            <Icon name="download" size={18} />
            <span>Download</span>
          </a>
          <button
            className="menu-toggle"
            type="button"
            aria-expanded={open}
            aria-controls="mobile-nav"
            aria-label="Toggle navigation"
            onClick={() => setOpen((value) => !value)}
          >
            <span />
            <span />
          </button>
        </div>
      </div>
      {open && (
        <nav id="mobile-nav" className="nav-mobile" aria-label="Sections">
          {NAV.map((item) => (
            <a
              key={item.href}
              href={item.href}
              onClick={(e) => handleLink(e, item.href, item.isRoute)}
            >
              {item.label}
            </a>
          ))}
          <a href={`https://github.com/${REPO}`} target="_blank" rel="noopener">
            GitHub
          </a>
          {release && <span className="nav-version">Latest {release.tag}</span>}
        </nav>
      )}
    </header>
  )
}

function Hero({ release, status, platform }) {
  const primaryLabel = release
    ? `Download for ${PLATFORMS[platform]?.short ?? 'Android'}`
    : 'Download the latest build'

  return (
    <section className="hero" id="top">
      <div className="glow" aria-hidden="true" />
      <div className="wrap hero-grid">
        <div className="hero-copy">
          <p className="eyebrow">
            <span className="dot" aria-hidden="true" />
            {release ? (
              <>
                Latest release <strong>{release.tag}</strong>
                {release.publishedLabel ? ` · ${release.publishedLabel}` : ''}
              </>
            ) : status === 'fallback' ? (
              'Free download · see all builds on GitHub'
            ) : (
              'Checking the latest release…'
            )}
          </p>

          <h1>
            A desktop-grade browser for your <span className="accent">TV, phone and desktop</span>
          </h1>

          <p className="lede">
            Bansify Browser runs on Android TV, Google TV, phones, tablets, Linux, Windows and macOS.
            Remote-friendly navigation, keyboard and mouse support, a built-in ad blocker, file manager
            and clipboard history — in one light install.
          </p>

          <div className="hero-cta">
            <a
              className="btn btn-primary btn-lg"
              href={release ? downloadUrlFor(release, platform) : LATEST_PAGE}
              data-download={platform}
            >
              <Icon name="download" size={20} />
              <span>{primaryLabel}</span>
            </a>
            <a className="btn btn-outline btn-lg" href="#downloads">
              All downloads
            </a>
          </div>

          <ul className="hero-points">
            <li>Free, no account needed</li>
            <li>Signed builds from GitHub</li>
            <li>Android 8.0+ and TV remotes</li>
          </ul>

          <div className="hero-store">
            <a
              className="store-link"
              href="https://play.google.com/store/apps/details?id=com.bansify.internet"
              target="_blank"
              rel="noopener"
            >
              <Icon name="play" size={18} />
              Get it on Google Play
            </a>
          </div>
        </div>

        <div className="hero-art">
          <div className="icon-frame">
            <img
              src="/icon-512.png"
              alt="Bansify Browser app icon: a white arch and bridge mark on a blue circle"
              width="512"
              height="512"
              fetchpriority="high"
            />
          </div>
          <div className="chips">
            <span className="chip">Android TV</span>
            <span className="chip">Google TV</span>
            <span className="chip">Phone</span>
            <span className="chip">Tablet</span>
            <span className="chip">Linux</span>
            <span className="chip">Windows</span>
            <span className="chip">macOS</span>
          </div>
        </div>
      </div>
    </section>
  )
}

function Features() {
  return (
    <section className="section" id="features">
      <div className="wrap">
        <p className="section-eyebrow">Features</p>
        <h2>Everything a TV browser should have</h2>
        <p className="section-lede">
          Bansify Browser is built for the devices people actually browse on in the living room —
          and it does not cut features to get there.
        </p>
        <div className="feature-grid">
          {FEATURES.map((feature) => (
            <article className="card feature" key={feature.title}>
              <span className="feature-icon">
                <Icon name={feature.icon} />
              </span>
              <h3>{feature.title}</h3>
              <p>{feature.body}</p>
            </article>
          ))}
        </div>
      </div>
    </section>
  )
}

function Platforms({ release }) {
  return (
    <section className="section section-alt" id="platforms">
      <div className="wrap">
        <p className="section-eyebrow">Platforms</p>
        <h2>One browser, every screen you own</h2>
        <p className="section-lede">
          Pick your device. Each button downloads the newest published build for that platform.
        </p>
        <div className="platform-grid">
          {PLATFORM_CARDS.map((platform) => {
            const file = release?.byPlatform?.[platform.id]
            return (
              <article className="card platform" key={platform.id}>
                <div className="platform-head">
                  <h3>{platform.name}</h3>
                  {file && <span className="size">{file.sizeLabel}</span>}
                </div>
                <p className="platform-detail">{platform.detail}</p>
                <p className="platform-note">{platform.note}</p>
                <a
                  className="btn btn-primary btn-block"
                  href={release ? downloadUrlFor(release, platform.id) : LATEST_PAGE}
                  data-download={platform.id}
                >
                  <Icon name="download" size={18} />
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
        <p className="section-eyebrow">Downloads</p>
        <h2>Latest release</h2>
        <p className="section-lede">
          Straight from <code>github.com/{REPO}</code>. No mirrors, no bundled installers.
        </p>

        {status === 'loading' && <p className="muted">Reading the latest release from GitHub…</p>}

        {status === 'fallback' && (
          <div className="notice">
            <p>
              Could not read the release list from GitHub just now (it may be rate-limited). The buttons
              still work: they open the latest release page.
            </p>
            <a className="btn btn-outline" href={LATEST_PAGE} target="_blank" rel="noopener">
              Open releases page
            </a>
          </div>
        )}

        {release && (
          <>
            <div className="release-meta">
              <span className="pill">{release.tag}</span>
              {release.publishedLabel && <span className="muted">Published {release.publishedLabel}</span>}
              <a className="muted link" href={release.pageUrl} target="_blank" rel="noopener">
                Release notes
              </a>
            </div>

            <div className="table-wrap">
              <table>
                <caption className="sr-only">Files in the {release.tag} release</caption>
                <thead>
                  <tr>
                    <th scope="col">File</th>
                    <th scope="col">Size</th>
                    <th scope="col">Downloads</th>
                    <th scope="col">
                      <span className="sr-only">Link</span>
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
                        <a className="link" href={file.url}>
                          Download
                        </a>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </>
        )}

        {!release && status !== 'loading' && (
          <a className="btn btn-primary" href={LATEST_PAGE} target="_blank" rel="noopener">
            <Icon name="download" size={18} />
            <span>Open the latest release</span>
          </a>
        )}
      </div>
    </section>
  )
}

function Faq() {
  return (
    <section className="section section-alt" id="faq">
      <div className="wrap narrow">
        <p className="section-eyebrow">FAQ</p>
        <h2>Common questions</h2>
        <div className="faq-list">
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
      <div className="wrap footer-grid">
        <div>
          <a
            className="brand"
            href="/"
            onClick={(e) => {
              if (onNavigate && window.location.pathname !== '/') {
                e.preventDefault()
                onNavigate('/')
              }
            }}
          >
            <img src="/icon-192.png" alt="" width="32" height="32" />
            <span>Bansify Browser</span>
          </a>
          <p className="muted small">
            Made in India by Bansify. {release ? `Latest build ${release.tag}.` : ''}
          </p>
        </div>
        <div className="footer-links">
          <a
            href="/reports"
            onClick={(e) => {
              if (onNavigate) {
                e.preventDefault()
                onNavigate('/reports')
              }
            }}
          >
            Bug &amp; Feature Reports
          </a>
          <a href={`https://github.com/${REPO}`} target="_blank" rel="noopener">
            Source and issues
          </a>
          <a href={RELEASES_PAGE} target="_blank" rel="noopener">
            All releases
          </a>
          <a href="https://bansify.com" target="_blank" rel="noopener">
            bansify.com
          </a>
          <a href="/privacy">Privacy</a>
          <a href="/terms">Terms</a>
        </div>
      </div>
    </footer>
  )
}

export default function App() {
  const { release, status } = useRelease()
  const platform = useMemo(() => detectPlatform(), [])
  const [route, setRoute] = useState(() => ({
    pathname: window.location.pathname,
    hash: window.location.hash
  }))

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

  const navigateTo = (targetPath) => {
    if (window.location.pathname !== targetPath || window.location.hash) {
      window.history.pushState({}, '', targetPath)
      setRoute({ pathname: targetPath, hash: '' })
      window.scrollTo(0, 0)
    }
  }

  const legal = legalPath(route.pathname)
  if (legal) {
    return (
      <>
        <Header release={release} onNavigate={navigateTo} />
        <main>
          <LegalPage path={legal} />
        </main>
        <Footer release={release} onNavigate={navigateTo} />
      </>
    )
  }

  if (isReportsPath(route.pathname, route.hash)) {
    return (
      <>
        <Header release={release} onNavigate={navigateTo} />
        <main>
          <ReportsPage onNavigateHome={() => navigateTo('/')} />
        </main>
        <Footer release={release} onNavigate={navigateTo} />
      </>
    )
  }

  return (
    <>
      <a className="skip-link" href="#features">
        Skip to content
      </a>
      <Header release={release} onNavigate={navigateTo} />
      <main>
        <Hero release={release} status={status} platform={platform} />
        <Features />
        <Platforms release={release} />
        <Downloads release={release} status={status} />
        <section className="section section-alt" id="community-feedback">
          <div className="wrap community-cta-banner card">
            <div>
              <p className="section-eyebrow">Community Feedback</p>
              <h2>Found a bug or want a new feature?</h2>
              <p className="section-lede">
                Browse all anonymous bug reports and feature requests organized by category, upvote
                ideas, or submit your own — no account needed.
              </p>
            </div>
            <div className="community-cta-actions">
              <a
                className="btn btn-primary btn-lg"
                href="/reports"
                onClick={(e) => {
                  e.preventDefault()
                  navigateTo('/reports')
                }}
              >
                Open Bug &amp; Feature Reports
              </a>
            </div>
          </div>
        </section>
        <Faq />
      </main>
      <Footer release={release} onNavigate={navigateTo} />
    </>
  )
}
