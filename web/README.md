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

- **Hero** with the browser icon, live version badge and a platform-aware primary download.
- **Features** — remote-first navigation, Mozilla GeckoView engine, Firefox WebExtensions,
  Enhanced Tracking Protection + ad blocker, file manager, notepad and clipboard.
- **Platforms** — Android TV/phone/tablet, Linux, Windows, macOS, each with its real file size.
- **Downloads** — every asset of the latest release with size and download count.
- **FAQ** — also emitted as `FAQPage` structured data.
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
