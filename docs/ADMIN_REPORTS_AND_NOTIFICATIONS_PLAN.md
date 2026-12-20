# Admin Login, Issue Discussions & User Notifications Plan

Implementation blueprint for adding **admin login**, **public/internal issue comments**, **status management** (`Open` → `In Progress` / `Planned` / `Fixed` / `Closed`), and **reporter notifications** to **`browser.bansify.com/reports`**, Cloudflare Worker **`browser`**, and the **Bansify Browser Android app**.

> **Status:** Planning document only (no code changes implemented yet).
> **Constraints:** Respect `AGENTS.md` — deploy `server/` via GitHub Workers Builds only (§1), never edit `.github/workflows/*` without permission (§2), keep `docs/INFRASTRUCTURE.md` updated in the same PR (§4), never commit secrets (§6), never sync history (§9), and keep every new/split file within **≤500 lines target / 800-line hard limit** (§11).

---

## 1. Reuse Existing Infrastructure (No New Password System)

From [`docs/INFRASTRUCTURE.md`](INFRASTRUCTURE.md):

| Component | Existing Setup | How We Reuse It |
|---|---|---|
| Auth Provider | `accounts.bansify.com` (OAuth 2.0 + PKCE `S256`) | Admin login on `browser.bansify.com/reports` and signed-in reporter identity |
| OAuth Client | `client_id = "browser"` (`https://browser.bansify.com/oauth/callback`) | Already registered — zero new OAuth client needed |
| API Worker | `browser` (`https://api.browser.bansify.com`) | Hosts new admin, comment, and notification routes alongside `/v1/reports` |
| Database | D1 `browser` (binding `DB`) | Adds new migration `0006_report_comments_and_notifications.sql` |
| Frontend | Cloudflare Pages `browserweb` (`web/`) | Adds admin bar, report detail thread drawer, and status controls |

---

## 2. Admin Authentication & Authorization Design

### Why Bansify OAuth + Server-Side Allowlist
- **Zero password storage** in `browser` D1 or the frontend.
- **No secret keys in JS bundles** (`web/` stays a pure static SPA on Pages).
- **Single source of truth** on the Worker: every admin endpoint verifies the Bearer token via the existing `whoami(request, env)` helper in `server/src/auth.js`.

### Allowlist Configuration (Worker Secrets / Vars)
Store admin identifiers **only** in Cloudflare Worker secrets/env (never in git or frontend code):
- `ADMIN_USER_IDS`: comma-separated Bansify Account IDs (primary check, immutable IDs).
- `ADMIN_EMAILS` *(optional fallback)*: comma-separated lowercase emails if IDs are not set yet.

```js
// server/src/adminAuth.js (planned)
export function isAdminUser(user, env) {
  if (!user) return false;
  const ids = new Set(String(env.ADMIN_USER_IDS || '').split(',').map(s => s.trim()).filter(Boolean));
  if (ids.size > 0 && ids.has(String(user.id))) return true;
  const emails = new Set(String(env.ADMIN_EMAILS || '').split(',').map(s => s.trim().toLowerCase()).filter(Boolean));
  return emails.size > 0 && emails.has(String(user.email || '').trim().toLowerCase());
}
```

### Security Rules
- Always return **`401 unauthorized`** when Bearer token is missing/invalid, and **`403 forbidden`** when signed in as a non-admin.
- Never trust any client-supplied `isAdmin`, `role`, or `authorLabel` field.
- Keep the OAuth access token in **memory / `sessionStorage`** (cleared on tab close or sign-out); never write it to `localStorage` or URL logs.
- Restrict CORS to official Bansify origins (`browser.bansify.com`, `accounts.bansify.com`, `bansify.com`, `www.bansify.com`).
- Add isolate rate limits on comment posting and admin mutations (e.g. 30 req/min per admin, 5 req/10 min per reporter).
- Render all user and admin comment bodies as **escaped plain text** (no `dangerouslySetInnerHTML`) to prevent XSS.
- Return **`Bansify Team`** (never raw admin email) on public comment payloads.

---

## 3. D1 Database Schema (`server/migrations/0006_report_comments_and_notifications.sql`)

Keep anonymous reporting intact while supporting notifications for **both** signed-in and anonymous reporters via a client-generated random **follow token** (stored on the server **only** as a SHA-256 hash).

### 3.1 Extend `community_reports`
```sql
ALTER TABLE community_reports ADD COLUMN reporter_user_id    TEXT;              -- nullable (signed-in reporter)
ALTER TABLE community_reports ADD COLUMN reporter_token_hash TEXT;              -- nullable SHA-256(followToken)
ALTER TABLE community_reports ADD COLUMN resolution_note     TEXT NOT NULL DEFAULT '';
ALTER TABLE community_reports ADD COLUMN fixed_in_version    TEXT NOT NULL DEFAULT '';
ALTER TABLE community_reports ADD COLUMN comment_count       INTEGER NOT NULL DEFAULT 0;
ALTER TABLE community_reports ADD COLUMN updated_at          INTEGER NOT NULL DEFAULT 0;

CREATE INDEX IF NOT EXISTS idx_community_reports_reporter_user
  ON community_reports(reporter_user_id, updated_at DESC);
```

### 3.2 `report_comments`
```sql
CREATE TABLE IF NOT EXISTS report_comments (
  id             TEXT    PRIMARY KEY,               -- 'cmt_<random>'
  report_id      TEXT    NOT NULL,
  author_role    TEXT    NOT NULL,                  -- 'admin' | 'reporter'
  author_label   TEXT    NOT NULL,                  -- 'Bansify Team' | 'Reporter'
  author_user_id TEXT,                              -- internal audit only; never returned publicly
  body           TEXT    NOT NULL,                  -- sanitized plain text, max 1500 chars
  is_internal    INTEGER NOT NULL DEFAULT 0,        -- 1 = admin-only note (hidden publicly)
  created_at     INTEGER NOT NULL,
  FOREIGN KEY (report_id) REFERENCES community_reports(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_report_comments_report_created
  ON report_comments(report_id, created_at ASC);
```

### 3.3 `report_notifications`
```sql
CREATE TABLE IF NOT EXISTS report_notifications (
  id                   TEXT    PRIMARY KEY,         -- 'ntf_<random>'
  report_id            TEXT    NOT NULL,
  recipient_user_id    TEXT,                        -- set if reporter_user_id exists
  recipient_token_hash TEXT,                        -- set if reporter_token_hash exists
  event_type           TEXT    NOT NULL,            -- 'admin_reply' | 'status_changed' | 'fixed'
  title                TEXT    NOT NULL,
  message              TEXT    NOT NULL,
  new_status           TEXT    NOT NULL DEFAULT '',
  fixed_in_version     TEXT    NOT NULL DEFAULT '',
  is_read              INTEGER NOT NULL DEFAULT 0,
  created_at           INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_report_notif_user
  ON report_notifications(recipient_user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_report_notif_token
  ON report_notifications(recipient_token_hash, created_at DESC);
```

### 3.4 `report_audit_log`
```sql
CREATE TABLE IF NOT EXISTS report_audit_log (
  id            TEXT    PRIMARY KEY,                -- 'aud_<random>'
  report_id     TEXT    NOT NULL,
  actor_user_id TEXT    NOT NULL,
  action        TEXT    NOT NULL,                   -- 'status_change' | 'comment_add' | 'comment_delete'
  old_value     TEXT    NOT NULL DEFAULT '',
  new_value     TEXT    NOT NULL DEFAULT '',
  created_at    INTEGER NOT NULL
);
```

> **Note:** Mirror schema creation in `server/src/schema.js` (`CREATE TABLE IF NOT EXISTS`) with safe idempotent column checks so Workers Builds deployments never fail on first request.

---

## 4. API Endpoints (Cloudflare Worker `browser`)

### Public & Reporter Endpoints
| Method & Path | Auth | Purpose |
|---|---|---|
| `POST /v1/reports` | Optional Bearer + optional `followToken` | Existing anonymous submit; stores `reporter_user_id` if signed in and/or `sha256(followToken)` so the reporter can receive updates |
| `GET /v1/reports/:id` | None (Admin Bearer reveals `is_internal=1`) | Returns full report + ordered public comments thread |
| `POST /v1/reports/:id/comments` | Reporter Bearer **or** `X-Report-Follow-Token` | Lets the **original reporter** reply back in the discussion thread (rate-limited, max 1,500 chars) |
| `GET /v1/notifications` | Bearer and/or `X-Report-Follow-Tokens` (comma list, max 50) | Returns unread/recent notifications for the user's submitted reports |
| `POST /v1/notifications/read` | Same as above | Marks selected notification IDs (or all) as read |

### Admin Endpoints (Require Bearer + `isAdminUser(user, env)`)
| Method & Path | Purpose |
|---|---|
| `GET /v1/admin/me` | Returns `{ ok: true, isAdmin: true, emailMasked }` for UI gating |
| `PATCH /v1/admin/reports/:id` | Updates `status` (`open` \| `in_progress` \| `planned` \| `fixed` \| `closed`), `fixed_in_version`, `resolution_note`; writes `report_audit_log`; inserts a `report_notifications` row when status changes |
| `POST /v1/admin/reports/:id/comments` | Posts an official `Bansify Team` reply (or `is_internal: true` private note); if public, inserts a `report_notifications` row |
| `DELETE /v1/admin/reports/:id/comments/:commentId` | Moderation delete; records audit log entry |
| `DELETE /v1/admin/reports/:id` | Removes spam/duplicate report (hard delete with audit record) |

---

## 5. User Notification Delivery Strategy

### Channel A — Android In-App + System Notification (Primary)
1. When the app submits a report via `CommunityReportApi.kt`:
   - Generate a random 32-byte base64url `followToken` on device.
   - Send it in `POST /v1/reports` (server stores **only** `sha256(followToken)`).
   - Store `{ reportId, followToken, title }` in local DataStore (cap last 50 reports).
   - If the user is signed in to Bansify Accounts, also include their Bearer token so updates follow them across devices.
2. When the app checks updates (on opening **Settings → Feedback / Reports**, on app resume throttled to once per 6 hours, or via periodic `WorkManager` task):
   - Call `GET /v1/notifications` with Bearer token and/or `X-Report-Follow-Tokens`.
   - For newly arrived unread items (`fixed`, `status_changed`, `admin_reply`):
     - Show an Android notification (respecting `POST_NOTIFICATIONS` on Android 13+ and a toggle in Feedback settings).
     - Show an unread dot/banner in **Feedback & Support** → **My Reports**, opening the comment thread where the user can reply back.
3. **Privacy:** Anonymous users stay 100% anonymous (no email or account required).

### Channel B — Web Portal (`browser.bansify.com/reports`)
- Reports submitted from the web save `{ reportId, followToken }` in browser `localStorage`.
- On visiting `/reports`, a compact bell badge shows unread replies and `"Fixed in v1.x.x"` updates for that browser's reports.

### Channel C — Email *(Optional Phase 2)*
- Only for signed-in users who explicitly opt in (`notifyByEmail: true`), resolved via `accounts.bansify.com` — never store raw emails inside `community_reports` or expose them to other users.

---

## 6. Modular File Plan (Respects 500–800 Line Rule)

### Backend (`server/`)
- `server/migrations/0006_report_comments_and_notifications.sql` *(~75 lines)*
- `server/src/adminAuth.js` *(~60 lines)* — `isAdminUser`, `requireAdmin`
- `server/src/reportComments.js` *(~240 lines)* — thread GET, reporter reply, admin comment/status/audit, notification creation
- `server/src/notifications.js` *(~160 lines)* — `GET /v1/notifications`, `POST /v1/notifications/read`
- `server/src/reports.js` *(keep ≤400 lines)* — attach optional `reporter_user_id` / `reporter_token_hash` on `POST /v1/reports`
- `server/worker.js` — route `/v1/admin/*`, `/v1/reports/:id*`, and `/v1/notifications*`

### Frontend (`web/`)
Split existing `web/src/pages/Reports.jsx` so every file stays well below 500 lines:
- `web/src/lib/adminAuth.js` *(~140 lines)* — OAuth 2.0 + PKCE `S256` flow for `browser.bansify.com/oauth/callback`
- `web/src/lib/reports.js` — add `fetchReportDetail`, `postComment`, `updateReportStatus`, `fetchNotifications`, `markNotificationsRead`
- `web/src/components/AdminAuthBar.jsx` *(~100 lines)* — discreet **Admin sign in** / signed-in badge + sign-out
- `web/src/components/ReportCard.jsx` *(~120 lines)* — card summary, status pill, comment count badge, upvote
- `web/src/components/ReportDetailModal.jsx` *(~260 lines)* — full report, comment thread, reply box, and (when admin) status selector + `Fixed in version` input + internal note toggle
- `web/src/pages/Reports.jsx` *(≤350 lines)* — page shell, filters, notification bell

### Android (`app/`)
- `app/src/main/java/com/bansify/browser/data/ReportTrackingStore.kt` *(~120 lines)* — local DataStore list of `(reportId, followToken, title)`
- `app/src/main/java/com/bansify/browser/data/CommunityReportApi.kt` — attach `followToken` (+ optional Bearer), add thread/notification endpoints
- `app/src/main/java/com/bansify/browser/ui/screens/support/MyReportsScreen.kt` *(~260 lines)* — list of user's submitted reports, status badges, replies, and reply composer
- `app/src/main/java/com/bansify/browser/browser/ReportNotificationHelper.kt` *(~120 lines)* — posts Android notification when status becomes `fixed` or admin replies

---

## 7. Phased Rollout Checklist

1. **Cloudflare setup (manual):** Add `ADMIN_USER_IDS` (and/or `ADMIN_EMAILS`) as encrypted secrets in the **`browser`** Worker settings, and confirm `https://browser.bansify.com/oauth/callback` is active in `ecosystem_apps`.
2. **Backend PR (`server/`):** Add migration `0006`, `adminAuth.js`, `reportComments.js`, `notifications.js`, wire routes in `worker.js`, verify with `node --check server/worker.js` and push to `main` (Cloudflare Workers Builds auto-deploys).
3. **Web PR (`web/`):** Build OAuth PKCE admin login, split `Reports.jsx` components, add detail modal + status/reply UI + notification bell; verify with `npm --prefix web run build` and preview on a Cloudflare Pages branch first.
4. **Android PR (`app/`):** Store `followToken` on submit, add **My Reports** screen + unread notification polling; verify unit tests and APK builds.
5. **Docs update (mandatory per `AGENTS.md` §4):** Update `docs/INFRASTRUCTURE.md` (new tables & routes) and `CHANGELOG.md` in the same PRs.

### Bonus UI Fix Noted on Screenshot
- On `browser.bansify.com/reports`, the centered floating header pill currently overlaps `"Bansify Browser"` with `"Why Browser Features"`. Fix responsive spacing/breakpoint in `web/src/App.jsx` / `web/src/styles.css` during the Web PR.

---

## 8. Appendix — Snapshot of the 4 Reports Under Review (Analysis Only)

No code changes have been made for these yet; recorded here for tracking once admin status updates launch:

1. **Home & UI — "search suggestion option needed"** (`v1.0.406`, Feature Request)
   - **Real gap.** `OmniboxOverlay.kt` currently offers only local suggestions (bookmarks/shortcuts/history inline domain autocomplete, open tabs, and recent searches) — no live search-engine autocomplete API or setting toggle exists yet.
2. **Downloads & Media — "video not open" (×3 reports)** (`CPH2697`, Android 16 API 36, `v1.0.406` & `v1.0.423`)
   - **Real bug (likely 3 compounding causes).** `openDownloadedFile()` (`BrowserViewModelDownloadsAndData.kt`) only opens PDF/HTML/MHT in-app and sends videos straight to external `Intent.ACTION_VIEW` using `row.mimeType.ifBlank { "*/*" }` with no extension-based MIME fallback (so `application/octet-stream` TikTok downloads fail to match video players), does not check whether a downloaded file is actually an HTML wrapper instead of MP4 bytes, and relies on `DownloadManager.getUriForDownloadedFile(managerId)` when `localPath` is left blank.
