# AI-Readiness Architecture Plan (Honest Audit & Phase 9B.1)

**Baseline date:** 2026-12-21 *(updated 2026-12-23 after Phase 9B.1)*  
**Current Honest Rating:** **8.9 / 10** *(up from **8.7 / 10** in Phase 9A, **8.5 / 10** in Phase 8, **8.1 / 10** in Phase 7, and **7.4 / 10** in the 2026-12-22 deep audit).*

> Companion files: [../AGENTS.md](../AGENTS.md) (hard rules), [AI_PLAYBOOK.md](AI_PLAYBOOK.md) (autonomous engineering & triage playbook), and [CODE_MAP.md](CODE_MAP.md) (read-before-edit GPS map).

## Measured Snapshot (2026-12-23)

Measured directly from `app/src/main/java` via `python3 scripts/check_ai_guardrails.py`:

| Metric | Current Value | Target (≥ 9.5 / 10) |
|---|---:|---:|
| Main Kotlin files | **291 files** *(avg **344L**, down from 345L)* | Cohesive feature packages |
| Files **> 800 lines** (hard ceiling violations) | **0** *(max **698L**: `DevErrorLogScreen.kt`)* | **0** |
| Files **> 700 lines** (watch zone) | **0** *(down from 6 in Phase 8, 8 in Phase 7, 12 in audit)* | **0** |
| Files **> 500 lines** | **49** *(down from 53 in Phase 8, 55 in Phase 7, 56 in audit)* | **≤ 15** |
| `ChromeToolbar` parameter count | **8 params** *(down from ~58 via `ChromeToolbarModels.kt`)* | Typed state/action bundles |
| Home screens (`ChromeHomeScreen` / `DesktopHomeScreen`) | **Bundled** (`HomeScreenActions` + `HomeScreenDiscoverProps`) | Typed state/action bundles |
| Inline `com.bansify.browser.*` FQNs in code bodies | **0** *(down from 164 in Phase 8, 314 in Phase 7; string literals excluded)* | **0** |
| `runCatching` occurrences | **889** *(down from 904; 15 critical suspend sites hardened)* | Explicit typed error handling |
| Stateful mutable `object` singletons | **41–52** *(long-term Phase 9B.2 debt)* | Constructor-injected classes |
| `BrowserViewModel` size (18 focused files) | **5,259 lines** *(max file 456L)* | Feature-scoped ViewModels |
| Unit / Robolectric / Compose UI test suites | **41 suites / 249 passing tests** *(0 failures, 0 errors, 0 skipped)* | Expanded Compose UI coverage |
| Automated guardrail checks (`scripts/check_ai_guardrails.py`) | **PASS in 1.10s** (6 hard gates + `[INFO]` health metrics) | One-command CI drift gate |

### Honest Scorecard Breakdown (7.4 → 8.1 → 8.5 → 8.7 → 8.9 / 10)

| Dimension | Deep Audit | Phase 8 | Phase 9A | Now | Why It Moved (and What Still Caps It) |
|---|---:|---:|---:|---:|---|
| 1. AI Docs, Rules & Playbook | 9.0 | 9.3 | 9.4 | **9.4** | `CODE_MAP.md` synced with `SuspendRunCatching` & new Compose UI tests |
| 2. File Size & Cohesion | 7.5 | 8.7 | 9.1 | **9.1** | `over_700=0`, `max=698L`, `over_500=49`, `avg=344L` (`291` files) |
| 3. Composable API & Prop-Drilling | 5.5 | 8.6 | 8.6 | **8.6** | `HomeScreenActions` + `HomeScreenDiscoverProps` bundle both Home screens |
| 4. Boundary Isolation & Global State | 6.0 | 6.3 | 6.3 | **6.3** | Stateful `object` singletons & single `:app` module remain Phase 9B.2 work |
| 5. ViewModel / State Decomposition | 7.0 | 7.2 | 7.2 | **7.2** | 18-file extension slice is easy to read, but shares one `BrowserViewModel` class |
| 6. Build, Error Hygiene & Guardrails | 8.5 | 9.3 | 9.5 | **9.6** | `suspendRunCatching` hardened 15 critical suspend sites (`runCatching: 904→889`); `catch(Throwable)` 25/25 guarded |
| 7. Safety-Net Tests | 8.0 | 8.3 | 8.4 | **8.9** | First Robolectric Compose UI tests added (`41/249` green: Toolbar, Home, Recovery Key, Bookmarks) |
| **Overall** | **7.4 / 10** | **8.5 / 10** | **8.7 / 10** | **8.9 / 10** | Coroutine cancellation safety + real Compose UI tests landed; true 9.5–10/10 still needs singletons & feature ViewModels |

## Core Principles (Non-Negotiable)

1. **No blind file chopping.** Never split a file into `FooPart1.kt` / `FooPart2.kt` or extension files that mutate the same shared state bag. Every extracted file must have **one clear job** and a **narrow, explicit API**.
2. **Test-lock before refactor.** Before splitting any monolith, verify (or add) fast unit/Robolectric contract tests covering its behavior. After each extraction, run targeted tests + compile + full suite before moving on.
3. **Never touch working flows outside the phase.** For example, `passkey_bridge.js` stays untouched unless a passkey task explicitly requires it.
4. **One focused collaborator per PR/step.** Prefer 3–5 small verified steps over one giant rewrite.
5. **Cancellation & error safety everywhere.** Every `catch (t: Throwable)` must rethrow `CancellationException` and `VirtualMachineError` and log failures cleanly.

---

## Phase-by-Phase Roadmap

### Phase 0 — AI Operating System & Docs *(Completed 2026-12-21)*
- **Score:** `5.8 → 6.3 / 10`
- **Deliverables:**
  - Upgraded [../AGENTS.md](../AGENTS.md) with 250–500L sweet spot (800L hard ceiling), mandatory read-before-edit protocol, test-lock rule, singleton hygiene, and doc-sync rules.
  - Created [CODE_MAP.md](CODE_MAP.md) (feature → files → tests routing table + high-risk file guards).
  - Created this file (`docs/AI_ARCHITECTURE_PLAN.md`) with real metrics and the full 23-file debt ledger.
  - Updated [README.md](README.md) and [CODE_STYLE.md](CODE_STYLE.md).
- **Exit Criteria:** Docs linked cleanly; zero app behavior changed.

### Phase 1 — Safety-Net Contract Tests *(Completed 2026-12-21)*
- **Score:** `6.3 → 6.8 / 10`
- **Objective:** Lock the behavior of every high-risk area **before** refactoring a single monolith.
- **Completed:**
  - Added `ArchitectureInvariantsContractTest.kt` locking backup/device-transfer exclusion parity, non-destructive Room DB migrations (`version = 9`, `MIGRATION_1_2`..`MIGRATION_8_9`), sync history privacy (`AGENTS.md` §9), `CancellationException` / `VirtualMachineError` safety (`AGENTS.md` §14), ETP main-frame safety (`AGENTS.md` §8), and normalized UA / desktop viewport parity (`AGENTS.md` §7).
  - Added `CoreRefactorSafetyNetTest.kt` locking `GeckoSessionRegistry`, `ExtensionManager`, `SyncEngine`, and `BrowserViewModelTabs` pure helper contracts ahead of Phases 2–3.
  - Caught and fixed a subtle bug in `UserAgentUtils.toDesktop()` where a leading `Mobile` token remained after `Version/4.0 ` stripping.
- **Exit Criteria:** Full `:app:testDebugUnitTest` green (**33 suites, 206/206 passing, 0 skipped/flaky**); new tests listed in `CODE_MAP.md`.

### Phase 2 — Decompose Top 3 God Objects *(Completed 2026-12-21)*
- **Score:** `6.8 → 7.6 / 10`
- **Objective:** Eliminate the three largest risk hotspots (6,297 lines combined) into focused collaborators behind clean facades without breaking public APIs or runtime behavior.
- **Completed Splits:**
  1. **`GeckoSessionRegistry.kt` (2,983L → 612L facade)** + 10 collaborators under `browser/gecko/session/` (176–437L each):
     - `SessionSecurityAndPolicy.kt` (321L), `GeckoExternalNavigationHandler.kt` (218L), `GeckoStatePersistenceHelper.kt` (191L), `GeckoSessionDisplayControls.kt` (437L), `GeckoNavigationDelegateBinder.kt` (336L), `GeckoContentDelegateBinder.kt` (266L), `GeckoPermissionsAndProgressBinder.kt` (261L), `GeckoSessionRecoveryHelper.kt` (186L), `GeckoActivityLifecycleCoordinator.kt` (257L), `GeckoSessionFactory.kt` (176L).
  2. **`SyncEngine.kt` (1,864L → 511L facade)** + 6 collaborators under `sync/engine/` (88–362L each):
     - `SyncStoreKeys.kt` (88L), `SyncCategoryCodecs.kt` (174L), `SyncMergePlanner.kt` (302L), `SyncSettingsBackupCoordinator.kt` (195L), `SyncPullApplier.kt` (362L), `SyncPushPayloadBuilder.kt` (190L).
  3. **`ExtensionManager.kt` (1,450L → 492L facade)** + 5 collaborators under `browser/gecko/extensions/` (74–462L each):
     - `ExtensionPrefsStore.kt` (83L), `ExtensionPackageValidator.kt` (160L), `ExtensionCatalogClient.kt` (74L), `ExtensionPromptDelegateFactory.kt` (145L), `DefaultExtensionSeedingCoordinator.kt` (462L).
- **Guardrails & Verification:** Expanded `ArchitectureInvariantsContractTest` to scan all `.kt` files in `browser/gecko/extensions/`, `browser/gecko/session/`, and `sync/engine/` for history privacy (`AGENTS.md` §9) and `CancellationException` / `VirtualMachineError` safety. Verified `compile_applet` PASS + full `./gradlew :app:testDebugUnitTest` (**33 suites, 206/206 passing, 0 failures, 0 errors, 0 skipped**).
- **Exit Criteria:** All 3 facades well below 800L hard ceiling (492L / 511L / 612L) and all 21 extracted collaborators ≤ 462L; zero public API breaks; full test suite green.

### Phase 3 — Decompose `BrowserViewModel` (5,454L → 18 Focused Files ≤ 456L) *(Completed 2026-12-21)*
- **Score:** `7.6 → 8.3 / 10`
- **Objective:** Break all 5 oversized `viewmodel/` files (`836–1,278L`) into focused, cohesive files **≤ 500 lines** in `package com.bansify.browser.viewmodel` with zero caller/import/API breaks.
- **Completed Splits (`viewmodel/` — 18 files, 5,239L total, max 456L, 0 files > 500L):**
  1. **`BrowserViewModel.kt` (836L → 439L state-holder shell)** + `BrowserViewModelInit.kt` (223L) + `BrowserViewModelActionsAndModels.kt` (131L).
  2. **`BrowserViewModelDownloadsAndData.kt` (1,278L → 419L)** + `BrowserViewModelDownloadWatcher.kt` (161L) + `BrowserViewModelDownloadFiles.kt` (276L) + `BrowserViewModelDataAndOverlays.kt` (456L).
  3. **`BrowserViewModelAccountAndVault.kt` (1,130L → 357L)** + `BrowserViewModelPasswords.kt` (389L) + `BrowserViewModelProfiles.kt` (292L).
  4. **`BrowserViewModelTabs.kt` (957L → 437L)** + `BrowserViewModelPermissions.kt` (214L) + `BrowserViewModelPageEvents.kt` (280L).
  5. **`BrowserViewModelDevAndUpdates.kt` (887L → 284L)** + `BrowserViewModelUpdates.kt` (411L) + `BrowserViewModelAnnouncements.kt` (104L).
  - Unchanged small files: `BrowserViewModelDiscover.kt` (157L) and `BrowserViewModelReaderAndGroups.kt` (209L).
- **Guardrails & Verification:** Expanded `ArchitectureInvariantsContractTest` to scan `BrowserViewModelProfiles.kt`, `BrowserViewModelPasswords.kt`, and `BrowserViewModelDownloadFiles.kt` for `CancellationException` / `VirtualMachineError` safety. Verified `compile_applet` PASS + full `./gradlew :app:testDebugUnitTest` (**33 suites, 206/206 passing, 0 failures, 0 errors, 0 skipped**).
- **Exit Criteria:** Every `viewmodel/` file ≤ 456L; zero API or import breaks; `passkey_bridge.js` untouched; full test suite green.

### Phase 4 — Remaining Legacy Monoliths (> 800L) *(Completed 2026-12-21)*
- **Score:** `8.3 → 8.8 / 10`
- **Objective:** Bring all remaining 15 files over 800L well below the 800L hard ceiling (targeting ≤ 500L) with zero caller/import/API/UI breaks.
- **Completed Splits (15 monoliths → 38 focused same-package files, 126–515L each; `OVER800 = 0` repo-wide):**
  - **Browser & Gecko engine:** `WebNotificationManager.kt` (`923→440L`, + `WebNotificationImageLoader.kt` `126L`, `WebNotificationBuilder.kt` `379L`); `ExtensionActionController.kt` (`896→512L`, + `ExtensionPopupSessionCoordinator.kt` `287L`); `GeckoDownloadHelper.kt` (`824→327L`, + `GeckoDownloadStreamWriter.kt` `471L`).
  - **App shell & UI components:** `BrowserApp.kt` (`891→514L`, + `BrowserAppCallbacksBinder.kt` `481L`); `TabletTabStrip.kt` (`922→379L`, + `TabletTabStripItem.kt` `317L`, `TabletTabStripDropdown.kt` `358L`); `FileUploadChooserSheet.kt` (`887→511L`, + `FileUploadChooserComponents.kt` `452L`); `NativeVideoPlayerOverlay.kt` (`856→475L`, + `NativeVideoPlayerControls.kt` `441L`); `InAppDocumentViewerOverlay.kt` (`825→449L`, + `InAppOfflineArchiveReader.kt` `421L`).
  - **Feature screens:** `ChromeHomeWidgets.kt` (`1,247→350L`, + `ChromeHomeShortcutsCard.kt` `469L`, `ChromeHomeServicesAndBookmarks.kt` `515L`); `ExtensionsScreen.kt` (`1,233→428L`, + `ExtensionCards.kt` `477L`, `ExtensionsDialogsAndSections.kt` `435L`); `BrowserAlertsScreen.kt` (`1,111→488L`, + `BrowserAlertsUpdateCard.kt` `466L`, `BrowserAlertsReleaseCard.kt` `263L`); `CommunityCreditsScreen.kt` (`1,031→370L`, + `CommunityCreditsCards.kt` `363L`, `CommunityCreditsLeaderboardComponents.kt` `370L`).
  - **Settings sub-screens:** `SettingsAppearanceSubScreens.kt` (`1,049→491L`, + `SettingsAppearanceCards.kt` `365L`, `SettingsThemeAndFontCards.kt` `271L`); `SettingsBasicsSubScreens.kt` (`922→362L`, + `SettingsSafetyCheckSubScreen.kt` `297L`, `SettingsAutofillSubScreen.kt` `330L`); `SettingsGeneralSubScreens.kt` (`848→440L`, + `SettingsNotificationsSubScreen.kt` `445L`).
- **Guardrails & Verification:** Added `GeckoDownloadStreamWriter.kt` to `ArchitectureInvariantsContractTest`. Verified `compile_applet` PASS + full `./gradlew :app:testDebugUnitTest` (**33 suites, 206/206 passing, 0 failures, 0 errors, 0 skipped**).
- **Exit Criteria:** **0 files > 800 lines** across `app/src/main/java` (`TOTAL=263, OVER800=0, OVER500=57`); `CODE_MAP.md` updated.

### Phase 5 — Automated AI Guardrails & Drift Prevention *(Completed 2026-12-21)*
- **Score:** `8.8 → 9.1 / 10`
- **Objective:** Make it mechanically hard for any future AI session or contributor to regress code quality.
- **Completed:**
  - Added standalone stdlib script `scripts/check_ai_guardrails.py` (**PASS in 0.94s**) enforcing all 6 checks:
    1. Kotlin file-size ceiling (`263` files, `0` > 800L, `57` > 500L summary, max `798L`).
    2. `catch (Throwable)` safety (`24` total, `3` documented allowlist entries: `BansifyCrashGuardian.kt`, `GeckoActivityDelegateBridge.kt`, `GeckoRuntimeProvider.kt` `shutdown()`, `0` unguarded) — recognizes adjacent `catch (CancellationException)` blocks and unconditional `throw <var>` rethrows.
    3. Room DB migrations (`AGENTS.md` §5): zero `fallbackToDestructiveMigration`, `version = 9` with complete `MIGRATION_1_2`..`MIGRATION_8_9` defined and registered.
    4. Sync history privacy (`AGENTS.md` §9): `0` violations across `8` `sync/` Kotlin files.
    5. Backup & device-transfer parity: exact 3-way XML equality (`22` excludes across `backup_rules.xml`, `<cloud-backup>`, `<device-transfer>`), all `11` `SharedPreferences` and `5` `DataStore` stores classified (with `3` documented non-sensitive allowlist entries: `bansify_browser_settings`, `bansify_updater`, `bansify_github_community_cache_v2`).
    6. Bot-verification UA normalization, desktop/mobile viewport mapping & ETP main-frame guard (`8/8` tokens verified).
  - Hardened 5 `catch (Throwable)` sites uncovered by the audit: `GeckoFaviconFetcher.kt` (real bug — cancelled fetches were wrongly cached in `failedOrigins`), `SearchSuggestionsClient.kt`, `DeveloperModeTools.kt`, `GeckoActivityDelegateBridge.kt`, and `ServiceScreenGecko.kt`.
  - Intentionally left `.github/workflows/*` untouched pending explicit user approval (`AGENTS.md` §2).
- **Verification:** `python3 scripts/check_ai_guardrails.py` (**PASS in 0.94s**), `compile_applet` (**PASS**), and `./gradlew :app:testDebugUnitTest --console=plain` (**33 suites, 206/206 passing, 0 failures, 0 errors, 0 skipped**).
- **Exit Criteria:** One-command guardrail check runs in < 5 seconds and passes cleanly. *(Achieved: 0.94s)*

### Phase 6 — Continuous 9.0+ Bar & Autonomous Engineering Protocol *(Completed 2026-12-21)*
- **Score:** `9.1 → 9.4 / 10`
- **Objective:** Ensure every future AI session works like a careful senior engineer — never breaking one feature for another, auto-fixing minor bugs and rule breaches, escalating serious risks honestly, and leaving the repo cleaner on every turn.
- **Completed:**
  - Created [AI_PLAYBOOK.md](AI_PLAYBOOK.md) defining:
    1. Standard **6-step feature & fix loop** (locate via `CODE_MAP.md` → design 250–500L cohesive files → test-lock core flows → implement + auto-fix minor issues → verify guardrails/compile/tests → sync docs).
    2. **Autonomous triage matrix** (what to auto-fix immediately vs what to escalate with impact & recommended option vs protected files requiring explicit approval).
    3. **Auto-split protocol** (responsibility-based splitting when a file breaches 800L or grows past 500L, banning fake `Part1`/`Part2` splits).
    4. **Zero-regression checklist** & **honest issue/suggestion reporting format**.
  - Added **`AGENTS.md` §16** (*Proactive Quality, Autonomous Fixes & Escalation*) and **§17** (*Pre-Finish Verification Gate*).
  - Synced `docs/README.md`, `docs/CODE_MAP.md`, `docs/CODE_STYLE.md`, and `.github/PULL_REQUEST_TEMPLATE.md` to reference `AI_PLAYBOOK.md` and `python3 scripts/check_ai_guardrails.py`.
  - Wired `python3 scripts/check_ai_guardrails.py` into `.github/workflows/quality.yml` (`rules` job + `push`/`pull_request` paths) with explicit user approval (`AGENTS.md` §2).
  - Split `ChromeToolbar.kt` (`799→378L`) into `ChromeToolbarNewTabRow.kt` (`242L`) and `ChromeToolbarWebPageRow.kt` (`456L`) with zero API, gesture, or UI changes (`files=265, over_800=0, over_500=56, max=795L`).
- **Exit Criteria:** All rules, playbook, templates, CI gate, and docs mutually consistent, English-only, and verified clean by `scripts/check_ai_guardrails.py`, `compile_applet`, and `:app:testDebugUnitTest` (**33 suites, 206/206 passing**). *(Remaining 56 files in the 500–795L band are tracked as opportunistic polish — split automatically whenever touched for non-trivial work.)*

### Phase 8 — Home Prop-Bundling, `>700L` UI Splits & Top FQN Cleanup *(Completed 2026-12-23)*
- **Score:** `8.1 → 8.5 / 10`
- **Completed:**
  - Bundled shared `ChromeHomeScreen` (`488L`) and `DesktopHomeScreen` (`497L`) callbacks/discover parameters into `@Immutable` `HomeScreenActions` and `HomeScreenDiscoverProps` (`HomeScreenModels.kt`, `45L`), removing duplication in `BrowserAppMainScaffold.kt` (`605L`).
  - Split the two largest `>700L` UI files: `RecoveryKeyScreens.kt` (`757→604L`, + `RecoveryKeyComponents.kt` `173L`; reused shared `ui.tv.findActivity()`) and `BookmarksScreen.kt` (`726→562L`, + `BookmarksDragOverlay.kt` `233L`; pruned 6 unused imports).
  - Replaced **150** inline `com.bansify.browser.*` FQNs with clean explicit imports across the top 7 hotspot files (`MainActivity.kt` 37, `BrowserAppDialogsHost.kt` 30, `BrowserViewModel.kt` 22, `BrowserViewModelInit.kt` 16, `SettingsScreen.kt` 16, `BrowserAppOverlaysHost.kt` 15, `BrowserApp.kt` 14), cutting repo-wide `inline_fqn` from **314 → 164 (-47.8%)**.
- **Verification:** `python3 scripts/check_ai_guardrails.py` (**PASS in 1.57s** — `files=283, over_800=0, over_700=6, over_500=53, avg_lines=353, max=763L, inline_fqn=164, runCatching=904`), `compile_applet` (**PASS**), and `./gradlew :app:testDebugUnitTest --console=plain` (**38 suites, 238/238 passing, 0 failures, 0 errors, 0 skipped**).

### Phase 9A — Zero `>700L` Files & Zero Inline FQNs *(Completed 2026-12-23)*
- **Score:** `8.5 → 8.7 / 10`
- **Completed (all zero-API-break):**
  - Split all **6 remaining `>700L` files** into focused collaborators (`over_700: 6 → 0`, `over_500: 53 → 49`, `avg_lines: 353 → 345L`, `max: 763 → 698L`):
    - `BrowserPreferences.kt` (`763→482L`) + `BrowserPreferencesFastBoot.kt` (`286L`) — public delegating methods preserved on `BrowserPreferences` so callers required zero changes.
    - `UrlUtils.kt` (`404L`) + `ExternalAppLinkResolver.kt` (`353L`).
    - `FilePickerHelper.kt` (`479L`) + `FilePickerStagingAndMeta.kt` (`285L`).
    - `CrashRecoveryActivity.kt` (`89L`) + `CrashRecoveryScreen.kt` (`529L`) + `CrashRecoveryStackViewer.kt` (`134L`).
    - `SyncApi.kt` (`497L`) + `SyncApiJsonCodec.kt` (`223L`, top-level `internal fun`s — no new singleton).
    - `UserscriptManager.kt` (`526L`) + `UserscriptStoreAndParser.kt` (`203L`, top-level `internal fun`s).
  - Replaced all remaining **139** inline `com.bansify.browser.*` code FQNs across 46 files (`inline_fqn: 164 → 0`), and updated `scripts/check_ai_guardrails.py` to strip quoted string literals so Intent action/extra strings are not flagged as false positives.
  - Restored full class names inside `BansifyCrashGuardian.kt`'s sample `stackTrace` raw string literal.
  - Expanded `ArchitectureInvariantsContractTest.kt` to cover `SyncApiJsonCodec.kt` (history-sync privacy) plus `UserscriptStoreAndParser.kt` and `FilePickerStagingAndMeta.kt` (`CancellationException` / `VirtualMachineError` safety).
- **Verification:** `python3 scripts/check_ai_guardrails.py` (**PASS in 1.20s** — `files=290, over_800=0, over_700=0, over_500=49, avg_lines=345, max=698L, inline_fqn=0, runCatching=904`), `compile_applet` (**PASS**), and `./gradlew :app:testDebugUnitTest --console=plain` (**38 suites, 238/238 passing, 0 failures, 0 errors, 0 skipped**).

### Phase 9B.1 — Coroutine-Safe `suspendRunCatching` & First Compose/Robolectric UI Tests *(Completed 2026-12-23)*
- **Score:** `8.7 → 8.9 / 10`
- **Completed (all zero-API-break):**
  - Added `util/SuspendRunCatching.kt` (`suspendRunCatching`) that preserves `CancellationException` and `VirtualMachineError` while wrapping normal exceptions as `Result.failure`, matching `scripts/check_ai_guardrails.py`'s `catch (Throwable)` convention.
  - Replaced **15** critical `runCatching` calls inside `suspend` functions (`runCatching: 904 → 889`) across `BansifyOAuth.kt` (4: `exchangeCode`, `refresh`, `userInfo`, `revoke`), `RealBansifyAccountProvider.kt` (2: `clearProfileAccount`, `completeSignInWithProfile`), `CommunityReportApi.kt` (1: `markAllNotificationsRead`), `BrowserPreferences.kt` (3: `markShortcutsSeeded`, `ensureHomeDefaultsMigrated`, `updateSettings`), `DiscoverFeedRepository.kt` (1: `loadFeed`), and `GitHubCommunityRepository.kt` (4: `fetchCommunitySnapshot`).
  - Added **3 new test suites** (11 new tests, **41 suites / 249/249 passing**):
    - `SuspendRunCatchingTest.kt` (4 pure-JVM tests verifying success, failure wrapping, `CancellationException` rethrow, and `OutOfMemoryError` rethrow).
    - `HomeAndToolbarComposeTest.kt` (4 Robolectric Compose UI tests covering mobile & TV `ChromeToolbar` and standard & TV `ChromeHomeScreen` using realistic phone `w412dp-h915dp-xhdpi` and TV `w960dp-h540dp-xhdpi` qualifiers).
    - `BookmarksAndRecoveryComposeTest.kt` (3 Robolectric Compose UI tests covering `RecoveryKeyEntryRow` badges/click, 24-word `RecoveryWordGrid` TalkBack descriptions, and `BookmarksScreen` rendering/open click).
- **Verification:** `python3 scripts/check_ai_guardrails.py` (**PASS in 1.10s** — `files=291, over_800=0, over_700=0, over_500=49, avg_lines=344, max=698L, inline_fqn=0, runCatching=889, catch(Throwable)=25/25 guarded`), `compile_applet` (**PASS**), and `./gradlew :app:testDebugUnitTest --console=plain` (**41 suites, 249/249 passing, 0 failures, 0 errors, 0 skipped**).
- **Phase 9B.2+ Status — PAUSED (2026-12-23, focus shifted to Android TV):**
  - The remaining multi-PR architecture refactors below are intentionally parked so active work focuses on **Android TV** (starting with user-selectable update install methods & Shizuku APK installation):
  1. Gradually migrate stateful mutable `object` singletons (`41–52`) to constructor-injected classes.
  2. Split `BrowserViewModel` (18 extension files sharing one class) into feature-scoped ViewModels.
  3. Continue replacing remaining `runCatching` chains on coroutine/critical flows with `suspendRunCatching` or explicit typed error results.
  4. Expand Compose/Robolectric UI tests to cover Bookmarks drag/drop, Tab Switcher, Settings toggles, and Recovery Key creation flow steps.
- **Post-9B.1 Feature Note — Selectable Update Install Method & Shizuku Installer (2026-12-23):**
  - Added `UpdateInstallPlanner.kt` (pure decision table), `ShizukuInstaller.kt` (plain class, no new mutable singleton), `ShizukuInstallerUserService.kt` + `IShizukuApkInstaller.aidl`, `UpdateInstallMethodSelector.kt`, `UpdateInstallPlannerTest.kt`, and `UpdateInstallMethodComposeTest.kt`, all gated behind `BuildConfig.SELF_UPDATE_ENABLED` (`check_ai_guardrails.py`: `files=295, over_800=0, over_700=0, over_500=51, avg_lines=342, max=698L, inline_fqn=0, runCatching=900, catch(Throwable)=32 (3 allowlisted, 0 unguarded)`; `:app:testDebugUnitTest`: `43 suites, 257/257 passing`).
- **Post-9B.1 Feature Note — Android TV Performance & Hardware-Acceleration Pass (2026-12-29):**
  - Renamed `MouseScrollConfig.kt` → `GeckoPrefsConfig.kt` (`geckoview-prefs.yaml`) with verified GeckoView 162 hardware video decode and memory/eMMC prefs (omitting desktop-only `browser.tabs.unloadOnLowMemory`, `gfx.webrender.*`, and `gfx.canvas.accelerated`).
  - Synchronously initialized `BrowserViewModel.isTvFormFactorActive` and aligned drifted `defaultDesktopSite` call sites (`BrowserViewModel`, `BrowserViewModelInit`, `BrowserViewModelServices`, `BrowserAppOverlaysHost`, `GeckoSessionFactory`, `BrowserAppCallbacksBinder`).
  - Added pure `SessionSecurityAndPolicy.resolvePressureAdjustedSessionCapacity(...)` with 2s TTL live `ActivityManager.MemoryInfo` polling in `GeckoSessionRegistry`, skipped unnecessary `capturePixels()` nav-bar sampling on TV/Desktop, encoded thumbnail JPEGs once per save (`ThumbnailStore`), and suppressed duplicate early disk writes on page load (`BrowserViewModelPageEvents`).
  - Follow-up corrections & wheel-scroll A/B presets (2026-12-29): removed `browser.low_commit_space_threshold_mb: 512` (keep 200 default) and `browser.cache.memory.capacity: 65536` (keep `-1` dynamic default); added `WheelScrollPreset` (`CHROMIUM_LIKE` Bezier starting hypothesis as default, `GECKO_MSD` preserving all 13 original MSD prefs for A/B testing).

---

## Legacy File Debt Ledger (All 23 Files > 800 Lines as of 2026-12-21)

| Lines | File | Phase | Status |
|---:|---|---|---|
| 2,983 → 612 | `app/src/main/java/com/bansify/browser/browser/gecko/GeckoSessionRegistry.kt` | Phase 2 | Done (10 helpers in `browser/gecko/session/`) |
| 1,864 → 511 | `app/src/main/java/com/bansify/browser/sync/SyncEngine.kt` | Phase 2 | Done (6 helpers in `sync/engine/`) |
| 1,450 → 492 | `app/src/main/java/com/bansify/browser/browser/gecko/ExtensionManager.kt` | Phase 2 | Done (5 helpers in `browser/gecko/extensions/`) |
| 1,278 → 419 | `app/src/main/java/com/bansify/browser/viewmodel/BrowserViewModelDownloadsAndData.kt` | Phase 3 | Done (3 helpers: Watcher, DownloadFiles, DataAndOverlays) |
| 1,247 → 350 | `app/src/main/java/com/bansify/browser/ui/screens/ChromeHomeWidgets.kt` | Phase 4 | Done (2 helpers: ShortcutsCard, ServicesAndBookmarks) |
| 1,233 → 428 | `app/src/main/java/com/bansify/browser/ui/screens/ExtensionsScreen.kt` | Phase 4 | Done (2 helpers: ExtensionCards, DialogsAndSections) |
| 1,130 → 357 | `app/src/main/java/com/bansify/browser/viewmodel/BrowserViewModelAccountAndVault.kt` | Phase 3 | Done (2 helpers: Passwords, Profiles) |
| 1,111 → 488 | `app/src/main/java/com/bansify/browser/ui/screens/BrowserAlertsScreen.kt` | Phase 4 | Done (2 helpers: UpdateCard, ReleaseCard) |
| 1,049 → 491 | `app/src/main/java/com/bansify/browser/ui/screens/SettingsAppearanceSubScreens.kt` | Phase 4 | Done (2 helpers: AppearanceCards, ThemeAndFontCards) |
| 1,031 → 370 | `app/src/main/java/com/bansify/browser/ui/screens/support/CommunityCreditsScreen.kt` | Phase 4 | Done (2 helpers: Cards, LeaderboardComponents) |
| 957 → 437 | `app/src/main/java/com/bansify/browser/viewmodel/BrowserViewModelTabs.kt` | Phase 3 | Done (2 helpers: Permissions, PageEvents) |
| 923 → 440 | `app/src/main/java/com/bansify/browser/browser/WebNotificationManager.kt` | Phase 4 | Done (2 helpers: ImageLoader, Builder) |
| 922 → 362 | `app/src/main/java/com/bansify/browser/ui/screens/SettingsBasicsSubScreens.kt` | Phase 4 | Done (2 helpers: SafetyCheck, Autofill) |
| 922 → 379 | `app/src/main/java/com/bansify/browser/ui/components/TabletTabStrip.kt` | Phase 4 | Done (2 helpers: StripItem, StripDropdown) |
| 896 → 512 | `app/src/main/java/com/bansify/browser/browser/gecko/ExtensionActionController.kt` | Phase 4 | Done (1 helper: PopupSessionCoordinator) |
| 891 → 514 | `app/src/main/java/com/bansify/browser/ui/BrowserApp.kt` | Phase 4 | Done (1 helper: CallbacksBinder) |
| 887 → 284 | `app/src/main/java/com/bansify/browser/viewmodel/BrowserViewModelDevAndUpdates.kt` | Phase 3 | Done (2 helpers: Updates, Announcements) |
| 887 → 511 | `app/src/main/java/com/bansify/browser/ui/components/FileUploadChooserSheet.kt` | Phase 4 | Done (1 helper: FileUploadChooserComponents) |
| 856 → 475 | `app/src/main/java/com/bansify/browser/ui/components/NativeVideoPlayerOverlay.kt` | Phase 4 | Done (1 helper: NativeVideoPlayerControls) |
| 848 → 440 | `app/src/main/java/com/bansify/browser/ui/screens/SettingsGeneralSubScreens.kt` | Phase 4 | Done (1 helper: SettingsNotificationsSubScreen) |
| 836 → 439 | `app/src/main/java/com/bansify/browser/viewmodel/BrowserViewModel.kt` | Phase 3 | Done (2 helpers: Init, ActionsAndModels) |
| 825 → 449 | `app/src/main/java/com/bansify/browser/ui/components/InAppDocumentViewerOverlay.kt` | Phase 4 | Done (1 helper: InAppOfflineArchiveReader) |
| 824 → 327 | `app/src/main/java/com/bansify/browser/browser/gecko/GeckoDownloadHelper.kt` | Phase 4 | Done (1 helper: GeckoDownloadStreamWriter) |
