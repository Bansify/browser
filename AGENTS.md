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

## 11. Keep source files modular: 250–500 lines target, 800 hard ceiling

Every new or substantially edited source file must aim for **250–500 lines** with **one clear responsibility**. **800 lines** is the hard ceiling — never the target.

- Split by responsibility and clean boundary (e.g. `Screen.kt` shell + `Sections.kt` + `Dialogs.kt`, engine facade + cohesive collaborators, feature controllers). Never do "fake splits" (`FooPart1.kt` / `FooPart2.kt` or extension files mutating the same giant shared state bag).
- Do not add code that pushes an already-near-limit file past **800 lines**; extract a cohesive helper/component in the same change.
- Pre-existing legacy files currently over 800 lines are tracked in `docs/AI_ARCHITECTURE_PLAN.md` (23 files as of 2026-12-21) and must shrink whenever touched for non-trivial work.

## 12. Mandatory Read-Before-Edit Protocol (`docs/CODE_MAP.md`)

Before modifying source files, consult **`docs/CODE_MAP.md`** for the feature area you are touching:

- Read only the primary and invariant files listed for that feature instead of guessing across unrelated modules.
- Check the **Sensitive / High-Risk Files** section (for example, `passkey_bridge.js`, `backup_rules.xml`, `data_extraction_rules.xml`, `BrowserDatabase.kt`, `UserAgentUtils.kt`, and `GeckoEngineController.kt`).
- Run the exact matching unit test suite listed for that feature before claiming the change is complete.

## 13. Never break existing working flows — test-lock before refactoring

When splitting a monolith or modifying a core flow (tabs, navigation, autofill, passkeys, sync, ETP, backup rules):

- First confirm existing unit/Robolectric tests pass, or add a small contract test locking current behavior.
- Extract **one cohesive collaborator at a time**, keeping the public API stable, and re-run compile + targeted tests after each step.
- Do not touch unrelated working files outside the task scope (e.g., never casually edit `passkey_bridge.js` while working on unrelated UI/sync code).

## 14. Singleton, state & cancellation hygiene

- Do **not** introduce new stateful mutable `object` singletons for business logic or engine collaborators; prefer plain classes with explicit inputs/outputs or constructor injection so code stays unit-testable and side-effect free.
- Every `catch (t: Throwable)` block must rethrow `kotlinx.coroutines.CancellationException` and `VirtualMachineError` and log non-fatal failures with context. Never leave empty silent catches.
- Any new `SharedPreferences` or `DataStore` holding sensitive or device-bound data must be added to **both** `app/src/main/res/xml/backup_rules.xml` and `app/src/main/res/xml/data_extraction_rules.xml` (`<cloud-backup>` and `<device-transfer>`).

## 15. Keep AI documentation & roadmap in sync

Whenever you complete a phase, split a monolith, add a feature folder, or add a regression test:

- Update **`docs/CODE_MAP.md`** (routing table and test list) and **`docs/AI_ARCHITECTURE_PLAN.md`** (debt ledger status and score progress) in the same change.
- Record user-facing or architectural changes under `## [Unreleased]` in **`CHANGELOG.md`**.
