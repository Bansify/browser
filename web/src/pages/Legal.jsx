import { useEffect } from 'react'

/**
 * Privacy policy and terms for the site and the app.
 *
 * Everything here describes what the build actually does: no accounts, no analytics, no
 * cookies, downloads straight from the public GitHub release, and browsing data that never
 * leaves the device. Keep it that way — if the app ever adds telemetry or an account, this
 * page must change in the same pull request.
 */

const UPDATED = '23 November 2026'
const CONTACT = 'gothwadtech@gmail.com'

function Section({ title, children }) {
  return (
    <section className="legal-section">
      <h2>{title}</h2>
      {children}
    </section>
  )
}

function PrivacyPolicy() {
  return (
    <>
      <p className="legal-meta">Last updated {UPDATED}</p>

      <p className="legal-lead">
        Bansify Browser is a free Android browser. This page explains what this website and
        the app do with your information. Short version: the website does not track you, the
        app keeps your browsing data on your device, and neither needs an account.
      </p>

      <Section title="This website">
        <ul>
          <li>
            No accounts, no sign-in, no newsletter. If you choose to submit a bug report or feature
            request on <code>/reports</code> (or from the app), only the report text, category, and
            optional app/engine version are stored — never an account, email, or personal identity.
          </li>
          <li>
            No analytics, no advertising, no tracking pixels, no third-party scripts. The page
            ships its own JavaScript and nothing else.
          </li>
          <li>
            No cookies are set by this site. Your browser may store a small cache of the page,
            which is normal behaviour for any website.
          </li>
          <li>
            Like every site on the internet, the host (Cloudflare) processes the request that
            delivers the page, including the IP address, for security and abuse prevention.
            We do not receive or store that data ourselves.
          </li>
        </ul>
      </Section>

      <Section title="Downloading the app">
        <p>
          Every download button points at a file published in the public GitHub repository{' '}
          <code>Bansify/browser</code>. To show the newest version and its file sizes, this
          page asks the public GitHub API for the latest release. That request goes from your
          browser to GitHub, so GitHub sees your IP address and applies its own{' '}
          <a href="https://docs.github.com/en/site-policy/privacy-policies/github-privacy-statement" target="_blank" rel="noopener">
            privacy statement
          </a>
          . Nothing about that request is forwarded to us.
        </p>
        <p>
          Installing an APK outside a store means Android will warn you about installing apps
          from an unknown source. That warning comes from Android, not from this site.
        </p>
      </Section>

      <Section title="The app">
        <ul>
          <li>
            <strong>No account is required</strong> to browse, and none is created for you.
          </li>
          <li>
            <strong>Your browsing data stays on your device.</strong> History, bookmarks,
            downloads, saved tabs and settings are stored in the app's private storage. They
            are not uploaded anywhere.
          </li>
          <li>
            <strong>Incognito tabs</strong> do not write history, and their data is dropped
            when you close them.
          </li>
          <li>
            <strong>Websites you visit</strong> receive the same information any browser sends
            them — your IP address, the pages you request and whatever those sites collect
            themselves. Their privacy policies apply, not this one.
          </li>
          <li>
            <strong>No telemetry and no crash reporting</strong> are built in. The app does not
            send usage data to us.
          </li>
          <li>
            <strong>Permissions</strong> are limited to what browsing needs: internet access,
            network state, and storage access when you download a file. The app does not ask
            for your location, contacts, camera or microphone.
          </li>
        </ul>
      </Section>

      <Section title="Children">
        <p>
          The app is general-purpose software and is not directed at children. Because no data
          is collected, there is nothing to delete on our side.
        </p>
      </Section>

      <Section title="Your choices">
        <p>
          You can clear history, bookmarks, downloads and site data from the app's settings at
          any time, and uninstalling the app removes everything it stored.
        </p>
      </Section>

      <Section title="Changes">
        <p>
          If this policy changes, the date at the top changes with it. A change that affects
          what the app collects will also be listed in the release notes.
        </p>
      </Section>

      <Section title="Contact">
        <p>
          Questions about this policy: <a href={`mailto:${CONTACT}`}>{CONTACT}</a>
        </p>
      </Section>

      <p className="legal-note">
        This page is written in plain language so it is readable, not to create legal
        obligations beyond what is stated. If you need a formal legal opinion, consult a
        lawyer.
      </p>
    </>
  )
}

function Terms() {
  return (
    <>
      <p className="legal-meta">Last updated {UPDATED}</p>

      <p className="legal-lead">
        These terms cover this website and the Bansify Browser app. By using either, you agree
        to them. If you do not agree, do not use the site or install the app.
      </p>

      <Section title="What Bansify Browser is">
        <p>
          A free web browser for Android phones, tablets and TVs, distributed as an APK and a
          Play Store bundle. The source is public in the GitHub repository{' '}
          <code>Bansify/browser</code>.
        </p>
      </Section>

      <Section title="Licence">
        <p>
          The app is provided for your personal use, free of charge. The repository does not
          currently carry an open-source licence, so no right to copy, modify, redistribute or
          resell the code is granted. If you want to reuse part of it, ask first: {' '}
          <a href={`mailto:${CONTACT}`}>{CONTACT}</a>.
        </p>
        <p>
          Third-party components bundled in the app keep their own licences, which are listed
          with those components.
        </p>
      </Section>

      <Section title="Acceptable use">
        <p>You agree not to use the app or this site to:</p>
        <ul>
          <li>break any law that applies to you;</li>
          <li>infringe someone else's copyright, trademark or privacy;</li>
          <li>attack, overload or probe services you do not own;</li>
          <li>distribute malware or use the browser to harm other people's devices;</li>
          <li>misrepresent a modified build as an official Bansify release.</li>
        </ul>
      </Section>

      <Section title="Third-party websites and services">
        <p>
          The browser displays pages served by other people. We do not control those sites,
          their content, their availability or their terms. Following a link or loading a page
          is between you and that site.
        </p>
      </Section>

      <Section title="Downloads and updates">
        <p>
          Builds are published on GitHub. We may change, pause or stop publishing builds at any
          time, and older builds are not supported. Always install from this site or the
          official GitHub repository — a build from anywhere else is not ours.
        </p>
      </Section>

      <Section title="No warranty">
        <p>
          The app and this site are provided <strong>as is</strong>, without warranties of any
          kind, express or implied, including fitness for a particular purpose and
          non-infringement. Browsers are complex software; a page may render incorrectly, a
          download may fail, or the app may crash.
        </p>
      </Section>

      <Section title="Limitation of liability">
        <p>
          To the extent the law allows, Bansify is not liable for indirect or consequential
          loss, lost data, lost profit, or damage arising from your use of the app or this site.
          Nothing here limits rights you have under mandatory consumer law.
        </p>
      </Section>

      <Section title="Changes to these terms">
        <p>
          These terms may be updated; the date at the top shows the current version. Continuing
          to use the site or the app after a change means you accept the updated terms.
        </p>
      </Section>

      <Section title="Governing law">
        <p>
          These terms are governed by the laws of India, and the courts of India have
          jurisdiction over any dispute arising from them.
        </p>
      </Section>

      <Section title="Contact">
        <p>
          <a href={`mailto:${CONTACT}`}>{CONTACT}</a>
        </p>
      </Section>

      <p className="legal-note">
        This is a plain-language document written for a free, no-account product. It is not a
        substitute for legal advice.
      </p>
    </>
  )
}

const DOCS = {
  '/privacy': {
    title: 'Privacy policy — Bansify Browser',
    description:
      'What the Bansify Browser website and app do with your information: no accounts, no analytics, no tracking, and browsing data that stays on your device.',
    heading: 'Privacy policy',
    body: <PrivacyPolicy />
  },
  '/terms': {
    title: 'Terms of service — Bansify Browser',
    description:
      'The terms that cover the Bansify Browser website and app: licence, acceptable use, downloads, warranty and liability.',
    heading: 'Terms of service',
    body: <Terms />
  }
}

export function legalPath(pathname) {
  const clean = pathname.replace(/\/+$/, '') || '/'
  return DOCS[clean] ? clean : null
}

export default function LegalPage({ path }) {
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
    <article className="legal wrap">
      <a className="legal-back" href="/">
        ← Back to home
      </a>
      <h1>{doc.heading}</h1>
      {doc.body}
    </article>
  )
}
