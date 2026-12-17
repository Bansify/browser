# web — Bansify Browser website and sync worker

The official website for **Bansify Browser** — live at **https://browser.bansify.com**.

This folder lives inside [`Bansify/browser`](https://github.com/Bansify/browser) under `web/`.
It used to be the separate `Bansify/browserweb` repository, which is now retired: the site
and the sync worker (now in `server/` at the repository root) both moved here.

React + Vite single-page site. It reads the newest published release of
[`Bansify/browser`](https://github.com/Bansify/browser) from the GitHub API at load time, so
every download button always points at the latest signed APK, `.deb`, `.tar.gz`, Windows
`.zip` and macOS `.zip` without anyone editing the site.

## What is here

- **Bansify Expressive UI** — unified tokens (`#121118` / `#F7F5FA` canvas, Indigo `#4B46C8` / `#C2C0FF`
  primary, 6 pastel bento tokens, 12-petal scalloped badges, `Space Grotesk` / `Instrument Sans` /
  `Source Code Pro`), floating pill bar, slide-out navigation drawer, Dark/Light toggle, and `Ctrl+K` quick jump.
- **Hero** — live GitHub release badge, platform-aware primary download, copyable `com.bansify.browser`
  package badge, and 2×2 pastel spec grid.
- **Features** — Mozilla GeckoView engine, built-in uBlock Origin + Firefox WebExtensions (AMO & `.xpi`),
  multi-profile container isolation, Android TV D-Pad + Virtual Cursor, Chrome gestures, and Expressive/Force Dark theme.
- **Bansify Ecosystem Hub** — Mail, Drive, Notes, and Account AES-GCM encrypted sync.
- **Platforms & Downloads** — signed GitHub release assets with size and download counts.
- **Community Tracker (`/reports`) & Legal (`/privacy`, `/terms`)** — categorized anonymous bug/feature tracker
  and plain-language policies in the same expressive theme.
- **SEO** — canonical URL, Open Graph and Twitter cards, `SoftwareApplication`, `Organization`
  and `WebSite` JSON-LD, `sitemap.xml`, `robots.txt`, PWA manifest and `_headers`.

If the GitHub API is rate-limited or unreachable, the page falls back to
`https://github.com/Bansify/browser/releases/latest` and says so instead of showing dead links.

## Local development

```bash
npm install
npm run dev      # http://localhost:5173
npm run build    # production build in dist/
npm run preview  # serve the built site
```

## Deploy

Hosted on Cloudflare Pages as the project `browserweb` (production branch `main`,
`browserweb.pages.dev`), with the custom domain `browser.bansify.com` and a proxied CNAME
record in the `bansify.com` zone.

The Pages project is connected to `Bansify/browser`, so every push to `main` that touches
`web/` deploys automatically. Settings:

| Field | Value |
|---|---|
| Repository | `Bansify/browser` |
| Branch | `main` |
| Root directory | `web` |
| Build command | `npm run build` |
| Output directory | `dist` |

### Previewing UI changes without touching `main` or Android

Because the repository root is an Android Gradle project (`build.gradle.kts`), keep `web/`
self-contained (do not add a `package.json` at the repo root). To verify and preview `web/`
changes safely:

1. Validate locally or in CI with `npm --prefix web run build` (and `node --check server/worker.js`
   if touching the worker). Pushing only `web/` or `server/` runs `web_server_ci.yml` and never
   triggers Android builds.
2. Push your changes to a non-`main` branch (for example `web-preview`): Cloudflare Pages
   automatically builds a live preview URL at `https://<branch>.browserweb.pages.dev`.
3. Once verified, merge the branch into `main` to deploy to `https://browser.bansify.com`.

Deploy the current build by hand:

```bash
npm run build
npx wrangler pages deploy dist --project-name=browserweb
```

The sync worker is a separate Cloudflare Worker named `browser`, deployed from `server/`
at the repository root; see [../server/README.md](../server/README.md).

## Assets

Icons, the web manifest and the social image come from the Bansify Browser icon kit
(`favicon.ico`, `icon-192.png`, `icon-512.png`, maskable variants, `apple-touch-icon.png`,
`og-image.png`). Keep them in `public/` so the site and the app always show the same mark.
