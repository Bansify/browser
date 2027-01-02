# Engineering Prompt: Rock-Solid End-to-End Sync Fix for `Bansify/browser`

You are working on **`Bansify/browser`** (`com.bansify.browser`). A full audit of the Android sync client, Sync PIN vault, UI status badges, and Cloudflare Worker (`server/`) found multiple concrete bugs causing **Passwords** and **Settings & preferences** to fail or get stuck on **`Pending`**, along with gaps across **Bookmarks**, **Shortcuts**, **Autofill**, **Open Tabs**, **cursor/watermark management**, and **server observability**.

Your job is to fix **all** of the issues below cleanly, minimally, and modularly so sync across all categories is rock-solid and never gets silently stuck again.

---

## Hard Repository Rules (from `AGENTS.md` — MUST follow)
- **Deploy workers via GitHub (`server/`) only** — never run `wrangler deploy` directly or edit Workers via API/dashboard. Update `docs/INFRASTRUCTURE.md` if you change any server endpoint/config/binding.
- **Do NOT edit `.github/workflows/*`.**
- **History is never synced** (privacy invariant).
- **Room migrations must be real** (no `fallbackToDestructiveMigration`).
- **Keep source files modular:** target 250–500 lines, hard ceiling 700 lines (`scripts/check_ai_guardrails.py`). Split cleanly by responsibility if an edit pushes a file over 500–700 lines.
- **Cancellation & exception hygiene:** rethrow `CancellationException` and `VirtualMachineError` in every `catch (t: Throwable)`; never leave silent empty catches.
- **Secrets never enter git or logs.**
- **Backup exclusions:** any new device-bound/sensitive `SharedPreferences` or `DataStore` must be excluded in both `app/src/main/res/xml/backup_rules.xml` and `app/src/main/res/xml/data_extraction_rules.xml`.
- **Read `docs/CODE_MAP.md` before editing**, update `docs/CODE_MAP.md` and `CHANGELOG.md` (`## [Unreleased]`) in the same PR.

---

## 1. Settings & Preferences Sync (Critical — fixes stuck `Pending` & missing prefs)

**Files:**
- `app/src/main/java/com/bansify/browser/sync/engine/SyncSettingsBackupCoordinator.kt`
- `app/src/main/java/com/bansify/browser/data/SyncCrypto.kt`
- `app/src/main/java/com/bansify/browser/data/BrowserModels.kt` (`BrowserSettings`)
- `app/src/main/java/com/bansify/browser/ui/screens/BansifyAccountScreen.kt` (lines 417–451)

**Verified bugs to fix:**
1. **Key-mode mismatch causes permanent `decryptionFailed = true` & `Pending` forever:**
   - `syncSettingsBackup()` passes `syncPassphrase = getEffectiveSyncSecret()` (`kSync` when Sync PIN is unlocked, `null` when not).
   - If Device A uploaded settings **with** a Sync PIN unlocked and Device B has **not** unlocked its PIN yet (or vice versa, or server holds a legacy 24-word recovery-key backup), `SyncCrypto.decryptFromSync()` returns `null` → immediately returns `SettingsSyncResult(lastAppliedAt, applied = false, decryptionFailed = true, pushed = false)`.
   - `SyncEngine.kt:501` sets `settingsSynced = false`, `lastSyncedSettingsAt` stays `0L`, and `BansifyAccountScreen.kt:417-451` displays **`Pending`** forever with NO `"Unlock"` / `"Set PIN"` hint.
   - **Fix:**
     - Decide and enforce **one consistent encryption model** for non-secret `settings` backups (recommended: encrypt `settings` with the account-scoped portable key so it works across devices even before unlocking the Sync PIN vault, OR if keeping PIN encryption, show `"Unlock"` / `"Set PIN"` on the Settings row and fall back gracefully to decrypting legacy account-key backups and migrating them cleanly).
     - Handle unrecoverable/corrupt remote settings backups (e.g., pre-v1.0.449 24-word key) cleanly without silently aborting forever — surface a clear state/action in UI so the user can re-upload local settings or unlock the vault instead of getting stuck on `Pending`.
2. **Only 27 of ~80+ `BrowserSettings` fields are synced:**
   - `encodeSettingsJson()` and `applyRemoteSettings()` (`SyncSettingsBackupCoordinator.kt:126-189`) omit major user-visible preferences including:
     - Appearance: `themeStyle`, `appFontStyle`, `accentPalette`, `expressivePastelCards`, `compactDensity`, `useDynamicColor`
     - Navigation/Home: `homepageEnabled`, `toolbarShortcut`, `searchSuggestionsEnabled`, `openExternalLinksInNewTab`, `externalAppLinksMode`, `autoCloseTabsDays`, `edgeSwipeTabsEnabled`, `customSearchName`, `customSearchTemplate`
     - Privacy/Security: `safeBrowsingLevel`, `cookieBannerAutoReject`, `lockIncognitoOnLeave`, `saveBrowsingHistory`, `saveSearchHistory`, `clearDataOnExit*`, `saveFormDataEnabled`, `autoSavePasswords`, `neverSavePasswordOrigins`, `builtInPasskeysEnabled`, `autofillAddressesEnabled`, `sitePermissionPromptsEnabled`
     - Media/Display/Downloads: `defaultDesktopSite`, `forceEnableZoom`, `simplifiedViewEnabled`, `askWhereToSaveDownloads`
     - Notifications / Sound & Haptics / Android TV prefs (decide intentionally which are **per-device** like `deviceFormFactor`, `followDeviceDpi`, `customDpi`, `tvOverscanMarginDp`, `developerMode*`, `onboardingCompleted` vs **synced across devices**, and document the sync allowlist clearly!).
   - Add a **schema version (`v`)** to settings JSON and a contract test ensuring every new `BrowserSettings` field is explicitly classified as **synced** or **device-local**.
3. **First-sync overwrite guard:**
   - On first sync (`lastAppliedAt == 0L`), remote older settings silently overwrite local settings the user just changed before signing in. Add safe timestamp/dirty-flag handling so freshly modified local settings aren't silently clobbered.

---

## 2. Passwords Sync (Critical — fixes cursor deadlock & stuck `Pending`)

**Files:**
- `app/src/main/java/com/bansify/browser/sync/SyncEngine.kt`
- `app/src/main/java/com/bansify/browser/sync/engine/SyncPullApplier.kt`
- `app/src/main/java/com/bansify/browser/sync/engine/SyncPushPayloadBuilder.kt`
- `app/src/main/java/com/bansify/browser/viewmodel/BrowserViewModelPasswords.kt`
- `app/src/main/java/com/bansify/browser/viewmodel/BrowserViewModelSyncPin.kt`
- `app/src/main/java/com/bansify/browser/data/RealBansifyAccountProvider.kt`

**Verified bugs to fix:**
1. **Poison-pill cursor deadlock (`SyncEngine.kt:462-468, 504`):**
   - If **even ONE** credential row on the server fails decryption (e.g., encrypted with old 24-word key, different `kSync` after PIN reset without wipe, or a legacy non-portable Keystore cipher via `SyncPullApplier.kt:223`), `undecryptableCredentials > 0` blocks `credCursorKey` and `credPushedAtKey` from advancing forever, keeps `passwordsSynced = false`, re-pulls the same broken row infinitely, and leaves UI stuck on **`Pending`**.
   - **Fix:** Quarantine/record failed remote record IDs (`id` + `updatedAt` or `cipher` hash) locally so healthy credentials still sync and advance the cursor. Retry quarantined rows only when passphrase/PIN changes or when the remote row's `updatedAt` changes (or when user triggers recovery/reset). Still surface a clear, non-silent warning badge/count (e.g., `"X couldn't decrypt"` with action to enter PIN / reset cloud vault).
   - Never fall back to local hardware `PasswordCrypto.decrypt()` for cross-device remote rows without recognizing non-portable ciphertext as permanently unreadable on other devices (handle and quarantine cleanly).
2. **`hasSyncPassphrase` lies when Keystore decrypt fails (`RealBansifyAccountProvider.kt:155-165`):**
   - `hasSyncPassphrase` only checks that `SYNC_PASSPHRASE_CIPHER` / `SYNC_MASTER_KEY_CIPHER` strings are non-blank — it does NOT verify `PasswordCrypto.decrypt()` succeeds.
   - If Android Keystore invalidates the key, UI hides `"Unlock"`/`"Set PIN"` and shows **`Pending`**, while `getEffectiveSyncSecret()` returns `null` and sync silently skips passwords!
   - **Fix:** Validate real decryptability (or track a `syncKeyUnreadable` state) so UI immediately prompts the user to re-enter their 6-digit Sync PIN.
3. **`unlockSyncPin()` and `resetSyncPinVault()` cursor hygiene (`BrowserViewModelSyncPin.kt:260, 371`):**
   - When `unlockSyncPin()` succeeds on a device that previously had stale/different cursors, reset/re-evaluate vault cursors cleanly (without losing unsynced local passwords!).
   - When `resetSyncPinVault()` wipes the cloud vault, also clear local `credCursorKey`, `credPushedAtKey`, `afCursorKey`, `afPushedAtKey`, `settingsBackupAtKey`, and quarantined record IDs so the user can re-upload clean local passwords/autofill/settings under the new PIN.
4. **Silent drop on local decrypt failure (`SyncPushPayloadBuilder.kt:122-136`):**
   - If `PasswordCrypto.decrypt(cred.passwordCipher, cred.iv)` returns `null`, count & log it (no secrets!) and surface it in `Summary` instead of silently ignoring it.
5. **CSV import delta skip (`BrowserViewModelPasswords.kt:225, 235`):**
   - Imported passwords keep `createdAt = row.updatedAtMs`. If `row.updatedAtMs <= credPushedAt`, they will **never** be pushed to sync. Always track a local `syncDirty`/`updatedAt` timestamp bumped to `now` (or `maxOf(row.updatedAtMs, now)` for push eligibility).
6. **`LEGACY_CURSOR` fallback skips older passwords (`SyncEngine.kt:372`):**
   - When `credCursorKey` does not exist yet on an upgraded install, falling back to `LEGACY_CURSOR` skips older server credentials. Start first vault pull from `0L` (safe because merge is idempotent on deterministic `credentialSyncId`).

---

## 3. Autofill Sync (Same Deadlock + Profile Isolation Leak!)

**Files:**
- `app/src/main/java/com/bansify/browser/data/SavedAddressStore.kt`
- `app/src/main/java/com/bansify/browser/sync/SyncEngine.kt` (lines 469–474, 502)
- `app/src/main/java/com/bansify/browser/sync/engine/SyncPullApplier.kt`

**Verified bugs to fix:**
1. **Exact same poison-pill cursor deadlock as Passwords:** `undecryptableAutofill > 0` blocks `afCursorKey`/`afPushedAtKey` forever and keeps `autofillSynced = false` (`Pending`). Apply the exact same quarantine/retry pattern.
2. **Global store NOT profile-isolated (`SavedAddressStore.kt:35`):** All browser profiles share a single `SharedPreferences("bansify_addresses_store")`. Switching profiles can cross-sync Profile A's addresses into Profile B. Scope stored addresses by `profileId` (migrating existing data into `DEFAULT_PROFILE_ID` safely without data loss).
3. **Keystore failure can wipe local addresses (`SavedAddressStore.kt:42, 70`):** If `PasswordCrypto.decrypt()` returns `null`, `loadAddresses()` returns `emptyList()`, and the next `saveAddress()` silently overwrites the store! Preserve unreadable ciphertext (fail closed) and log/report an error instead of wiping.
4. Apply the same real `hasSyncPassphrase` decryptability check for Autofill UI status.

---

## 4. Bookmarks Sync

**Files:**
- `app/src/main/java/com/bansify/browser/viewmodel/BrowserViewModelDataAndOverlays.kt` (lines 150–216)
- `app/src/main/java/com/bansify/browser/data/BrowserRepository.kt` (lines 143–177)
- `app/src/main/java/com/bansify/browser/sync/SyncApi.kt` (line 224)
- `app/src/main/java/com/bansify/browser/sync/engine/SyncCategoryCodecs.kt` (line 108)

**Verified bugs to fix:**
1. **Editing a bookmark never pushes (`BrowserViewModelDataAndOverlays.kt:158`):** `saveBookmark()` preserves `previous?.createdAt` when updating title/URL/folder. Since `filterDeltaBookmarks()` checks `it.createdAt > lastPushAt`, edited bookmarks **never push**! Bump a modification timestamp (`updatedAt` via real Room migration, or bump `createdAt` if keeping schema unchanged — prefer adding explicit `updatedAt` with a real Room `Migration` if clean, keeping display order separate).
2. **Folder operations never sync (`BrowserViewModelDataAndOverlays.kt:186-216`, `BrowserRepository.kt:143-177`):** `moveBookmarkToFolder()`, `createFolderFromBookmarks()`, and `renameBookmarkFolder()` neither bump the sync timestamp nor call `scheduleAutoSync()`. Fix all three.
3. **Inconsistent URL canonicalization (`SyncApi.kt:224`):** `bookmarkSyncId()` hashes `url.trim()`, while `planBookmarkMerge()` uses `canonicalBookmarkUrl(url)`. Normalize inside `bookmarkSyncId()` (with backward-compatible handling/dedupe for existing server rows) so trailing-slash / casing differences don't create duplicate server rows or broken tombstones.

---

## 5. Shortcuts Sync

**Files:**
- `app/src/main/java/com/bansify/browser/sync/engine/SyncPullApplier.kt` (lines 154–161)
- `app/src/main/java/com/bansify/browser/sync/engine/SyncSettingsBackupCoordinator.kt` (lines 33–75)
- `app/src/main/java/com/bansify/browser/sync/SyncEngine.kt` (lines 449–457)

**Verified bug to fix:**
1. **Silent loss during legacy shortcut backup migration:** When `migrateLegacyShortcutsBackup()` fails to decrypt (`SyncSettingsBackupCoordinator.kt:52-53`) or gets a network error (`line 47-50`), it returns `0`, and `applyShortcuts()` (`SyncPullApplier.kt:160`) **permanently sets `markShortcutsMigrated = true`**. Only mark `shortcuts_migrated_v2` complete after a confirmed `404` (no legacy backup exists) OR a successful decrypt/import!
2. Double-check shortcut deletion tombstones, ordering (`reorderShortcuts` already bumps `updatedAt`), and duplicate URL canonicalization with unit tests.

---

## 6. Open Tabs Sync (6th Category)

**Files:**
- `app/src/main/java/com/bansify/browser/viewmodel/BrowserViewModelAccountAndVault.kt` (line 199)
- `app/src/main/java/com/bansify/browser/sync/SyncEngine.kt`
- `app/src/main/res/values/strings.xml` (lines 751, 834)

**Issue:**
- Onboarding promises *"Sync bookmarks, tabs and passwords across your devices"*, and backend/engine already support `openTabs`, yet `performSyncInternal` hardcodes `openTabs = false`.
- **Action:** Either wire `openTabs` properly behind a user-visible toggle in `BansifyAccountScreen` (with per-category timestamp + UI status badge), OR align the copy with what is actively synced. Confirm with product preference if unsure — do **not** silently enable it without a toggle.

---

## 7. Cross-Cutting Sync Engine, Clock Skew, Concurrency & UX Reliability

**Files:**
- `app/src/main/java/com/bansify/browser/sync/SyncEngine.kt` (lines 388, 440–484)
- `app/src/main/java/com/bansify/browser/viewmodel/BrowserViewModelAccountAndVault.kt` (lines 159–320)
- `app/src/main/java/com/bansify/browser/ui/screens/BansifyAccountScreen.kt`

**Verified bugs to fix:**
1. **Shared `watermark` cross-contaminates categories (`SyncEngine.kt:441-474`):**
   - `pushStartedAt` overwrites `bmPushedAtKey`, `scPushedAtKey`, `credPushedAtKey`, and `afPushedAtKey` whenever `pushedEntries == true` for **any single category** — even if another category didn't push or had failures.
   - **Fix:** Track per-category `pushedEntries` booleans and advance each category's `pushedAt` watermark independently (and only if that category succeeded).
2. **Client clock vs server clock mismatch (`SyncEngine.kt:444, 452, 464, 471`):**
   - On first sync (`pushedAt == 0L` and `watermark == 0L`), `filterDelta*` stores `pulledCursor` (the **server** clock) into `*PushedAtKey`, then compares **local** `System.currentTimeMillis()` timestamps (`createdAt`/`updatedAt`) against it!
   - If a phone's clock is even 2–5 minutes behind server time, newly added local items won't push until the local clock catches up!
   - **Fix:** Never compare local timestamps against server timestamps. Use local monotonic/device timestamps (or better yet, per-row `syncDirty` flags) for outbound delta pushes, and reserve the server `cursor` strictly for inbound `GET /v1/sync/pull?since=`.
3. **Dropped follow-up sync while `_isSyncing == true` (`BrowserViewModelAccountAndVault.kt:187`):**
   - Any bookmark/password/setting edit that triggers `scheduleAutoSync()` while a sync is already running is silently dropped (`if (_isSyncing.value) return`).
   - **Fix:** Add a `pendingResync` flag (protected by a `Mutex` or atomic state) so a follow-up sync runs immediately after the active one finishes.
4. **Silent auto-sync errors & misleading `"Pending"` badge:**
   - Persist a concise, user-safe per-category sync status (`IDLE`, `SYNCING`, `SYNCED`, `NEEDS_PIN_UNLOCK`, `DECRYPT_ERROR`, `AUTH_EXPIRED`, `OFFLINE`, `SERVER_ERROR`, `RATE_LIMITED`) + short reason/timestamp.
   - Show real status on **every** category row (including `Settings & preferences`), instead of masking failures as `Pending` / `"Not synced yet"`.
5. **Background retry on offline/failure:**
   - Schedule retry via `WorkManager` (with `NetworkType.CONNECTED` + exponential backoff) or on app foreground resume when edits are dirty / last sync failed, so users don't have to manually tap "Sync now" after regaining connectivity.
6. **Per-category `pull` isolation:**
   - Using `since = enabledCursors.minOrNull()` works, but a single lagging category forces full re-pulls of all other categories. Consider passing per-category `since` params (or keeping cursor advancement isolated cleanly).

---

## 8. Cloudflare Worker (`server/`) Hardening & Observability

**Files:** `server/wrangler.toml`, `server/src/sync.js`, `server/src/backup.js`, `server/src/auth.js`, `docs/INFRASTRUCTURE.md`

**Verified issues to address:**
1. **Enable Worker observability:** `browser` Worker currently has `logs: disabled` and `traces: disabled` (making production sync debugging blind). Add `[observability] enabled = true` in `server/wrangler.toml` (never log tokens, emails, passwords, or plaintext data!) and update `docs/INFRASTRUCTURE.md`.
2. **Add pagination / bounded pulls in `handleSyncPull` (`server/src/sync.js:250-259`):** Currently runs unbounded `SELECT * ... WHERE user_id=? AND updated_at>=?` across all 5 tables. Add safe `limit` + `hasMore`/cursor pagination so power users never hit memory/response-size limits.
3. **Report rejected push items (`server/src/sync.js:164, 220`):** Credentials/autofill rows missing ciphertext or IV are silently skipped; include a `rejected` count/reasons summary in the JSON response (without sensitive values) so the client can detect and surface partial push failures.
4. **Tombstone retention policy:** `deleted=1` rows accumulate forever in D1 and grow `since=0` initial pulls indefinitely. Document/implement safe periodic pruning (e.g., 90+ days TTL) or compact snapshots after confirming clients can handle it.
5. **Backup atomicity & conflict safety (`server/src/backup.js`):** Support optional `If-Unmodified-Since` / `expectedUpdatedAt` optimistic concurrency on `PUT /v1/backup/:kind` so two devices syncing simultaneously don't silently clobber each other's settings backup.

---

## 9. Required Tests & Verification Gate (MUST pass before finishing)

Add focused regression tests (in `SyncMergeTest.kt`, `SyncErrorHandlingTest.kt`, `SyncPinCryptoTest.kt`, plus new `SyncReliabilityRegressionTest.kt` if needed) covering:
1. **Settings key-mismatch & legacy backup recovery** (does NOT stay stuck on `Pending`; recovers cleanly and syncs).
2. **Settings full coverage contract test** (every `BrowserSettings` property is explicitly categorized as synced or device-local).
3. **Credential & autofill poison-pill quarantine** (1 undecryptable row does NOT block other rows or cursor advancement; clears/retries when PIN changes or remote row updates).
4. **`hasSyncPassphrase` decrypt failure** (invalidated Keystore key surfaces unlock prompt instead of silent skip + `Pending`).
5. **Clock skew delta push** (local clock 10 minutes behind server clock still pushes newly added/edited bookmarks, shortcuts, passwords, autofill).
6. **Per-category watermark isolation** (pushing a bookmark does NOT advance `credPushedAtKey` or `afPushedAtKey`).
7. **Bookmark edits & folder operations** (edit title/URL/folder, move, create folder, rename folder all trigger sync and push).
8. **CSV import timestamps** (imported passwords with old timestamps still push).
9. **Shortcut legacy migration retry** (failed decrypt/network does NOT permanently set `shortcuts_migrated_v2 = true`).
10. **Profile isolation for `SavedAddressStore`** (Profile A addresses never leak or cross-sync into Profile B; Keystore decrypt failure does NOT wipe existing data).
11. **Follow-up sync coalescing** (edits made while `isSyncing == true` trigger an immediate follow-up sync).
12. **Worker checks:** `node --check server/worker.js` and verify server JSON shapes/pagination (plus `server/` unit tests if present).

**Final commands to run and report exact output:**
```bash
python3 scripts/check_ai_guardrails.py
./gradlew :app:compileDebugKotlin
./gradlew :app:testDebugUnitTest --tests "com.bansify.browser.SyncMergeTest" --tests "com.bansify.browser.SyncErrorHandlingTest" --tests "com.bansify.browser.SyncPinCryptoTest" --tests "com.bansify.browser.AutofillAndPasskeyHardeningTest"
node --check server/worker.js
```
*(Run full `./gradlew :app:testDebugUnitTest` if you touch shared repositories/models.)*

**Deliverable:** Open a clean PR with clear root-cause notes, exact verification results, and updated `docs/CODE_MAP.md`, `docs/INFRASTRUCTURE.md` (if `server/` changed), and `CHANGELOG.md`.
