import { useEffect } from 'react'
import {
  BansifyIcon,
  PageContextHeader,
  ScallopWatermark
} from '../components/BansifyPrimitives.jsx'

const UPDATED = '30 December 2026'
const CONTACT = 'gothwadtech@gmail.com'

function Section({ title, children }) {
  return (
    <section className="legal-card">
      <h2>{title}</h2>
      {children}
    </section>
  )
}

function PrivacyPolicy() {
  return (
    <>
      <div className="legal-summary-card">
        <ScallopWatermark className="card-watermark" />
        <p className="legal-lead">
          Bansify Browser is a free, privacy-first Mozilla GeckoView browser. This page explains what
          this website and the app do with your data. Short version: zero analytics or tracking on this
          website, your browsing history never leaves your device, and signing in is completely optional.
        </p>
      </div>

      <div className="legal-sections-stack">
        <Section title="This website">
          <ul>
            <li>
              No tracking accounts, no newsletter, no advertising pixels. Your chosen Dark or Light
              theme preference is saved only in local browser storage (<code className="mono-code">localStorage</code>).
            </li>
            <li>
              If you submit an anonymous bug report or feature request on <code className="mono-code">/reports</code>{' '}
              (or inside the app), only the report title, description, category and optional app/engine version
              are stored — never your name, email, or account identity.
            </li>
            <li>
              No third-party analytics or ad scripts are loaded. Hosting infrastructure (Cloudflare)
              processes standard network requests for security and routing.
            </li>
          </ul>
        </Section>

        <Section title="Downloading the app">
          <p>
            Every download link points directly to a signed asset published in the public GitHub repository{' '}
            <code className="mono-code">Bansify/browser</code>. To display the newest version tag and file sizes,
            this page reads the public GitHub Releases API straight from your browser, subject to GitHub&apos;s{' '}
            <a href="https://docs.github.com/en/site-policy/privacy-policies/github-privacy-statement" target="_blank" rel="noopener">
              privacy statement
            </a>
            .
          </p>
        </Section>

        <Section title="The Android app">
          <ul>
            <li>
              <strong>No account required</strong> to browse, use uBlock Origin, install Firefox add-ons, or manage tabs.
            </li>
            <li>
              <strong>Browsing history never leaves your device.</strong> History and downloaded files stay strictly in local app storage.
            </li>
            <li>
              <strong>Optional encrypted Bansify Sync:</strong> If you choose to sign in with{' '}
              <code className="mono-code">accounts.bansify.com</code> via OAuth 2.0 + PKCE, bookmarks, shortcuts, open tabs
              and saved credentials are encrypted client-side with AES-GCM before syncing.
            </li>
            <li>
              <strong>Incognito tabs</strong> do not save browsing history and drop their session storage when closed.
            </li>
            <li>
              <strong>Zero telemetry:</strong> No hidden usage analytics or automatic tracking SDKs are bundled.
            </li>
          </ul>
        </Section>

        <Section title="Deleting your account & data">
          <div id="account-deletion">
            <p>
              Signing in with a Bansify account is completely optional. If you created an account or enabled
              cloud sync, you can permanently delete your account and all synced data at any time:
            </p>
            <ul>
              <li>
                <strong>In the app:</strong> Open <em>Bansify Account</em> (or <em>Settings → About Bansify</em>)
                → <em>Delete account &amp; synced data</em> to open this deletion guide and your account portal.
              </li>
              <li>
                <strong>Via web / email:</strong> Manage or remove your account at{' '}
                <a href="https://accounts.bansify.com" target="_blank" rel="noopener">accounts.bansify.com</a>,
                or email <a href={`mailto:${CONTACT}?subject=Bansify%20Browser%20Account%20Deletion`}>{CONTACT}</a>{' '}
                from your registered address with the subject <em>&ldquo;Bansify Browser Account Deletion&rdquo;</em>.
              </li>
              <li>
                <strong>What gets deleted:</strong> Your account profile, active OAuth sessions, and all
                end-to-end encrypted synced data (bookmarks, shortcuts, open tabs, saved addresses, and
                credentials) are permanently deleted within <strong>30 days</strong> (immediately for active sync tokens).
                Browsing history and downloaded files are never uploaded and can be erased locally via{' '}
                <em>Settings → Privacy &amp; security → Delete browsing data</em>.
              </li>
            </ul>
          </div>
        </Section>

        <Section title="Your choices & contact">
          <p>
            You can clear browsing history, cookies, site storage, extensions or automatic exit cleanup data
            anytime inside Settings → Privacy &amp; security. Questions about this policy:{' '}
            <a href={`mailto:${CONTACT}`}>{CONTACT}</a>.
          </p>
        </Section>
      </div>

      <p className="legal-note">
        Written in plain language for transparency. Last updated {UPDATED}.
      </p>
    </>
  )
}

function Terms() {
  return (
    <>
      <div className="legal-summary-card">
        <ScallopWatermark className="card-watermark" />
        <p className="legal-lead">
          These terms cover the official Bansify Browser website (<code className="mono-code">browser.bansify.com</code>)
          and the Bansify Browser app. By using either, you agree to these terms.
        </p>
      </div>

      <div className="legal-sections-stack">
        <Section title="What Bansify Browser is">
          <p>
            A free, open-source web browser powered by Mozilla GeckoView for Android phones, tablets and Android TV.
            Official source and signed releases live in the public GitHub repository{' '}
            <code className="mono-code">Bansify/browser</code>.
          </p>
        </Section>

        <Section title="Licence & trademark">
          <p>
            Bansify Browser source code is licensed under the <strong>GNU General Public License, version 3 (GPL-3.0-only)</strong>.
            You may use, study, share and modify the source under GPL v3 terms (closed or paid forks are not permitted).
          </p>
          <p>
            The <strong>Bansify</strong> brand name, logo and app icon are excluded from the GPL source grant;
            modified forks must use a distinct name and icon.
          </p>
        </Section>

        <Section title="Acceptable use & third-party sites">
          <ul>
            <li>Do not use the app or community portal to break applicable laws, distribute malware, or abuse services you do not own.</li>
            <li>Websites and Firefox WebExtensions (.xpi / AMO add-ons) you visit or install remain governed by their own authors&apos; terms and policies.</li>
          </ul>
        </Section>

        <Section title="No warranty & liability">
          <p>
            The software and website are provided <strong>as is</strong>, without express or implied warranties to the
            maximum extent permitted by law. Governed by the laws of India. Contact:{' '}
            <a href={`mailto:${CONTACT}`}>{CONTACT}</a>.
          </p>
        </Section>
      </div>

      <p className="legal-note">
        Plain-language terms for a free open-source browser. Last updated {UPDATED}.
      </p>
    </>
  )
}

const DOCS = {
  '/privacy': {
    title: 'Privacy policy — Bansify Browser',
    description:
      'Zero tracking on browser.bansify.com, local-only browsing history, optional AES-GCM encrypted sync, and transparent anonymous community reports.',
    heading: 'Privacy policy',
    subtitle: `Last updated ${UPDATED} · Plain-language data & privacy commitments`,
    tone: 'mint',
    icon: 'shield',
    body: <PrivacyPolicy />
  },
  '/terms': {
    title: 'Terms of service — Bansify Browser',
    description:
      'GNU GPL v3.0 licence, trademark notice, acceptable use, and terms for Bansify Browser.',
    heading: 'Terms of service',
    subtitle: `Last updated ${UPDATED} · GNU GPL v3.0 & Trademark`,
    tone: 'blue',
    icon: 'lock',
    body: <Terms />
  }
}

export function legalPath(pathname) {
  const clean = pathname.replace(/\/+$/, '') || '/'
  return DOCS[clean] ? clean : null
}

export default function LegalPage({ path, onNavigateHome }) {
  const doc = DOCS[path]

  useEffect(() => {
    if (!doc) return
    document.title = doc.title
    const setMeta = (selector, attr, value) => {
      const el = document.head.querySelector(selector)
      if (el) el.setAttribute(attr, value)
    }
    setMeta('meta[name="description"]', 'content', doc.description)
    setMeta('meta[property="og:title"]', 'content', doc.title)
    setMeta('meta[property="og:description"]', 'content', doc.description)
    setMeta('link[rel="canonical"]', 'href', `https://browser.bansify.com${path}`)
    setMeta('meta[property="og:url"]', 'content', `https://browser.bansify.com${path}`)
  }, [doc, path])

  if (!doc) return null

  return (
    <article className="legal-page wrap narrow">
      <PageContextHeader
        tone={doc.tone}
        icon={doc.icon}
        title={doc.heading}
        subtitle={doc.subtitle}
        action={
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
            <span>Back to Home</span>
          </a>
        }
      />
      {doc.body}
    </article>
  )
}
