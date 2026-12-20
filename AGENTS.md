# AGENTS.md — hard rules for this repository

These are not suggestions. A change that breaks one of them is rejected, however good it
looks, and however much time it saves.

## 1. Deploy workers through GitHub — never from the API or the dashboard

Worker code lives in **`server/`** at the root of this repository (moved here from the
retired `Bansify/browserweb` repository) and is deployed by **Cloudflare Workers Builds**
on push to `main`, with root directory `server`. The site in `web/` is unrelated and
deploys separately through Pages.

- Do **not** upload a worker with the Cloudflare API, `wrangler deploy` from a laptop, or the
  dashboard editor.
- Reason: the next automatic build deploys the repository's code and **silently overwrites**
  a hand-uploaded script. That is exactly how the sync API was lost once already — a manual
  upload of `browser` replaced the working script with a dashboard template.
- If an urgent hotfix really must go out directly, it is not done until the same change is in
  the repository, and `docs/INFRASTRUCTURE.md` records that a manual deploy happened and why.

## 2. Never edit `.github/workflows/*` without explicit permission

Six workflows exist: `quality.yml`, `build_apk.yml`, `release.yml`, `build_debug_apks.yml`,
`build_playstore_aab.yml`, and `web_server_ci.yml`. Adapt them; do not add new workflow files
and do not restructure them without being asked.

## 3. Identity is fixed

`applicationId` and `namespace` are both `com.bansify.browser`. The OAuth client id is
`browser`. Neither changes without a product decision, because installs and tokens depend on
them.

## 4. Every infrastructure change updates the documentation

`docs/INFRASTRUCTURE.md` lists the account, databases, workers, pages, endpoints and the
OAuth client. If you touch any of it, update that file **in the same PR**. Twice now the sync
API pointed at a worker that no longer existed because nothing recorded where it lived.

## 5. Room migrations must be real

Bump the version and add an explicit `Migration`. Never rely on
`fallbackToDestructiveMigration` to ship a schema change — it wipes the user's bookmarks,
history and downloads.

## 6. Secrets never touch the repository or the logs

Keystore material, passwords, tokens and aliases live in GitHub Secrets or Cloudflare
bindings. Never print them, never commit them, never paste them into a PR body.

## 7. Bot verification must not regress

The GeckoView user agent stays normalized (no `; wv`, no legacy WebView tokens), cookie policy
and storage permissions stay driven by user settings, and desktop mode / viewport follow the active
tab mode cleanly. Breaking any of these brings back Cloudflare and Google captcha loops.

## 8. The tracker blocker (ETP) never blocks the main frame

Blocking third-party tracking subresources in `GeckoEngineController.kt` is the feature. Blocking
the top-level page the user asked for is a bug.

## 9. History is never synced

Bookmarks, open tabs and encrypted credentials sync. History does not, for privacy and
storage cost. Do not add it because a schema makes it convenient.

## 10. Monorepo layout — keep Android at the root; preview `web/` via Cloudflare Pages branches

This repository's primary build target at the root is the **Android app** (`app/`,
`build.gradle.kts`). `web/` (Cloudflare Pages, root directory `web`) and `server/` (Cloudflare
Workers Builds, root directory `server`) are self-contained subfolders.

- Do **not** add a root `package.json` or alter the Android root layout to try to run a web dev
  server in Android-mode workspaces (such as AI Studio), and do not touch Android files when
  working only on `web/` or `server/`.
- Validate `web/` and `server/` changes with `npm --prefix web run build` and
  `node --check server/worker.js` (also run automatically by `.github/workflows/web_server_ci.yml`
  without triggering Android Gradle builds).
- To preview `web/` UI changes live before merging to `main`, push to a feature branch (e.g.
  `web-preview`): Cloudflare Pages (`browserweb`) automatically generates a live preview URL at
  `https://<branch>.browserweb.pages.dev` without affecting `main` or Android. Locally, run
  `cd web && npm install && npm run dev`.

## 11. Keep source files within 500–800 lines

Every new or substantially edited source file must stay within **500–800 lines** (aim for **≤ 500 lines**; **800 lines** is the hard ceiling).

- Split large files cleanly by responsibility (e.g. screen shell vs sections/dialogs, engine facade vs helpers, ViewModel slices) instead of growing monoliths.
- Do not add code that pushes an already-near-limit file past **800 lines**; extract a cohesive helper/component file in the same change.
- Pre-existing legacy files currently over 800 lines (tracked for gradual splitting, not blind big-bang rewrites) must shrink over time whenever they are touched for non-trivial work.

