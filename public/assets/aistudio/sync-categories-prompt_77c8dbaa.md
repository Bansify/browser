# Bansify Browser — Sync categories: final 6 options, all working

You are working on **Bansify Browser** (`Bansify/browser`, branch `main`): Kotlin + Jetpack
Compose, Mozilla GeckoView as the only engine (`gradle/libs.versions.toml`), `minSdk` 24,
`targetSdk` 36. Sync backend is the Cloudflare Worker in `server/` with the D1 database
`browser` (binding `DB`), deployed by Cloudflare Workers Builds on push to `main`.

Obey `AGENTS.md`: worker code deploys **only** through GitHub (never `wrangler deploy` from a
laptop, never the dashboard editor); do not edit `.github/workflows/*` without permission;
`applicationId` stays `com.bansify.browser`; browsing history is **never** synced; no secrets in
code; no telemetry.

## Goal

Ship exactly **six** sync options, in this order, with these exact labels and subtitles. Every one
of them must actually work end to end — toggle on one device, data reaches D1, and a second device
signed into the same account pulls it.

| # | Label | Subtitle shown under the label |
|---|---|---|
| 1 | **Sync everything** | Turn on every category below |
| 2 | **Home shortcuts** | Quick links on your new tab page |
| 3 | **Bookmarks** | Saved URLs |
| 4 | **Settings & preferences** | Privacy, search and downloads |
| 5 | **Autofills** | Names and addresses |
| 6 | **Passwords** | End-to-end encrypted |

Rules for the list:

- These six are the only sync options. Remove any other sync toggle from the UI.
- `Sync everything` is the master switch: turning it on turns all five on; turning any of them off
  turns the master off; the master shows ON only when all five are ON.
- **Home shortcuts and Bookmarks are separate stores and separate categories.** Shortcuts must not
  travel inside the bookmarks payload, and bookmarks must not be written into the shortcuts store.
- Labels are exactly as written above; the subtitle text is exactly the text in the third column.

## Current state (verify before changing)

- `Bookmarks` — works: `bookmarks` table in D1.
- `Passwords` — works: `credentials` table, E2E encrypted with the user passphrase (`SyncCrypto`).
- `Settings & preferences` — works, but it is one blob that also carries home shortcuts.
- `Home shortcuts` — has a toggle (`syncShortcuts`) but the data rides inside the settings/backup
  payload, so its toggle is not truly independent.
- `Autofills` — **does not exist on the server.** `autofillAddressesEnabled` and
  `saveFormDataEnabled` are local-only settings today.
- Endpoints already exist: `POST /v1/sync/push`, `GET /v1/sync/pull?since=`, `GET /v1/me`,
  `/v1/backup/*`. Client: `app/src/main/java/com/bansify/browser/sync/SyncApi.kt`,
  `SyncEngine.kt`. Worker: `server/worker.js`, `server/src/sync.js`, `server/src/schema.js`.

## Work required

### 1. Home shortcuts become their own category

- Give shortcuts their own storage so the toggle is real: either a `shortcut_entries` table
  (`id, user_id, url, title, position, updated_at, deleted`) or a dedicated per-user JSON row —
  pick one and justify it.
- Add `shortcuts: []` to the push payload and to the pull response.
- Remove shortcuts from the settings/backup blob, and migrate existing users' shortcuts on the
  first sync after the change (do not lose them).
- Merge by `updated_at`; send a tombstone (`deleted: 1`) when a shortcut is removed.

### 2. Autofills — new, end-to-end encrypted

- New category, own payload, own table (`autofill_entries`: `id, user_id, label, value_cipher, iv,
  kind, updated_at, deleted`) — `kind` distinguishes name / address / phone / email fields.
- **Encrypt on the device** with the same passphrase-based `SyncCrypto` used for passwords. The
  server must never see plaintext names or addresses; store only ciphertext + iv.
- Add `autofill: []` to push and pull, with the same item limits and rate limits as credentials.
- Client: a `syncAutofill` flag in the account state, wired to the new toggle, default **off** until
  the user turns it on.
- If the passphrase is missing, skip this category with a clear message instead of failing the
  whole sync.

### 3. Delta push (required, not optional)

Today every sync rewrites every row. Change it:

- Client sends only rows whose `updated_at` is newer than the last successful push for that
  category (plus tombstones for deletions).
- Worker keeps the existing `ON CONFLICT(id) DO UPDATE` upserts.
- Add indexes: `bookmarks(user_id, updated_at)`, `tab_sessions(user_id, updated_at)`,
  `credentials(user_id, updated_at)`, and the same shape for the two new tables. Pull queries must
  use them so rows read stay low.

### 4. Keep the existing guarantees

- History is never synced — do not add a history category.
- Payload caps and error codes stay as they are (`payload_too_large`, `rate_limited`,
  `auth_expired`); add the new arrays without loosening any limit.
- Every authenticated request already upserts into `users`; keep that.

## Part B — File uploads: two bugs to fix

A site that asks for a file today gets a broken experience. Both bugs are in the same place:
`app/src/main/java/com/bansify/browser/ui/components/GeckoPromptDialogHost.kt` and the
`PendingPrompt.FilePicker` path in `browser/gecko/GeckoPromptBridge.kt`.

### Bug B1 — no source chooser, the file manager opens directly

Current code launches `ActivityResultContracts.OpenDocument()` (and `OpenMultipleDocuments()` for
multi-select). That goes straight into the system file manager. Chrome, when a page asks for a file,
shows a **source sheet**: Camera, Photos / Gallery, Files, and recent items.

Required behaviour:

- When a site opens a file input, show a small source sheet before any picker opens, offering at
  minimum: **Camera**, **Photos & videos**, **Files**, and **Recent**.
- **Camera** must capture a photo (or video, when the input accepts video) and hand that capture back
  to the page as if it were a picked file. Use `FileProvider` for the output URI — never a raw
  `file://` path.
- **Photos & videos** uses the modern photo picker (`PickVisualMedia`) when the input accepts images
  or video, falling back to `ACTION_GET_CONTENT` on older devices.
- **Files** keeps the current `OpenDocument` behaviour, for documents and anything else.
- The sheet must respect the input's `accept` attribute: if the page asks only for images, do not
  offer Files as a dead end; if it asks for PDFs, do not offer Camera.
- Multi-select inputs (`allowMultiple`) must allow selecting several files at once from any source
  that supports it.

### Bug B2 — a picked file never reaches the site

The user picks a file, the picker closes, and the page receives nothing. Fix the whole hand-off:

- **Grant read permission on the returned URI.** Content URIs from the system picker are not
  readable by GeckoView unless the app grants them: pass
  `Intent.FLAG_GRANT_READ_URI_PERMISSION`, call `takePersistableUriPermission` where the source
  allows it, and make sure the URI is still valid when the engine reads it (do not let a
  `content://` URI outlive the grant).
- **Deliver the result to the live prompt**, not to a stale one: confirm against the session that
  opened the prompt. If the tab was closed or the session was recreated while the picker was open,
  cancel the prompt cleanly instead of silently dropping the file.
- **No relaunch loop.** The current `LaunchedEffect(prompt)` plus
  `rememberLauncherForActivityResult` can re-trigger the picker after it returns, because the prompt
  is still the active one while the result is being delivered. Key the launch to the prompt id and
  guard it with a "launched once" flag, then clear the prompt only after `confirm(...)`.
- **Correct MIME handling.** A page can pass several MIME types or extensions (`.pdf`, `.docx`,
  `image/*`). Normalise them, keep extension-based filters working, and never fall back to `*/*`
  when a specific type was requested.
- **Cancel is a real answer.** If the user backs out, dismiss the prompt so the page's `change`
  event fires with no file, instead of leaving the input stuck in a loading state.
- **Verify the page actually receives it**: after confirm, the site's `input.files` must contain the
  file, with the right name, size and MIME type, and uploads (multipart form posts, XHR, fetch)
  must carry the bytes.

### Extras to make it better than Chrome (do these only after B1 and B2 work)

- **Drag and drop** a file onto the page in desktop mode.
- **Paste an image** from the clipboard into a file input.
- Show the selected file count in the picker result, and keep the chosen files visible in the
  source sheet so the user can see what they attached before the page uploads it.

### Acceptance for Part B

- On a page with `<input type="file" accept="image/*">`: the sheet appears, Camera works, a photo
  taken is attached and visible in the page's preview, and the upload succeeds.
- On a page with `<input type="file" accept=".pdf">`: Files opens, a PDF is attached, and the site
  receives the correct name, size and MIME type.
- On a multi-file input: three files picked at once all arrive.
- Cancelling at every step leaves the page usable, with no stuck spinner and no repeated picker.
- Test on Android 10 and Android 13+ (photo picker vs legacy picker), and on a phone and a tablet.

## What to deliver

1. A short plan for both parts: which files change for which of the six sync options (with the
   chosen storage shape for shortcuts and autofill), and which files change for the two file-upload
   bugs.
2. The implementation — client, worker, and D1 migration — in separate commits per option.
3. Unit tests: master-switch logic, per-category merge by `updated_at`, tombstone handling, an
   autofill encrypt/decrypt round trip proving plaintext never leaves the device, and unit tests for
   the file-picker logic (MIME normalisation, single vs multi selection, cancel path, and that a
   confirm is never issued twice for one prompt). Do not delete or
   weaken existing tests. Never create `Handler(Looper.getMainLooper())` in an object initialiser —
   that broke JVM tests twice already (commits `ee9b2ec`, `4f0c59a`).
4. The Settings UI: the six rows exactly as specified, with the master switch behaviour above.
5. A manual QA script for both parts: enable each sync option on device A, confirm the D1 rows,
   then sign in on device B and confirm the data arrives, then delete an item on B and confirm it
   disappears on A — plus the file-upload checklist from Part B, on a real device.

## Verify

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

Then check the database directly — after one sync per category, these must be non-empty:
`users`, `bookmarks`, `credentials`, `shortcut_entries`, `autofill_entries`.

Release output must remain two APKs: `arm64-v8a` and `armeabi-v7a`.
