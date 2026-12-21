# AI-Readiness Architecture Plan (5.8/10 → 9.0+/10)

**Baseline date:** 2026-12-21  
**Goal:** Bring Bansify Browser's codebase from **5.8 / 10** to **≥ 9.0 / 10** for safe, predictable, high-velocity development by AI coding agents — without breaking any existing feature or doing risky big-bang rewrites.

> Companion files: [../AGENTS.md](../AGENTS.md) (hard rules) and [CODE_MAP.md](CODE_MAP.md) (read-before-edit GPS map).

## Baseline Snapshot (2026-12-21)

Measured directly from `app/src/main/java` and `app/src/test/java`:

| Metric | Current Value | Target (≥ 9.0 / 10) |
|---|---:|---:|
| Main Kotlin files | 263 files *(up from 208; all legacy monoliths decomposed)* | Cohesive feature folders |
| Files **> 800 lines** (hard ceiling violations) | **0** *(down from 23; Phases 2–4 done)* | **0** |
| Files **> 500 lines** | **57** *(down from 74; Phase 4 targets 126–515L)* | **≤ 10** (all justified) |
| Optimal file size sweet spot | `viewmodel/` 104–456L; Phase 4 files 126–515L; max repo file 798L | **250–500 lines** |
| `BrowserViewModel` size (18 focused files) | **5,239 lines** *(max file 456L; down from 5,454L / 7 files)* | Focused same-package slices |
| Mutable `object` singletons (`browser/`, `sync/`, `data/`) | **30+** | Minimal pure-stateless utilities |
| Unit / Robolectric test suites | **33 files / 206 passing tests** *(after Phase 4)* | Critical flows contract-locked |
| AI navigation docs (`AGENTS.md`, `CODE_MAP.md`, plan) | Established (Phase 0) | Always synced in same change |

### Scorecard Breakdown (Why 5.8 → 9.0+)

| Dimension | Baseline | Target | What Drives the Score |
|---|---:|---:|---|
| 1. AI Docs, Rules & Navigation Map | 7.5 | 9.5 | `AGENTS.md`, `CODE_MAP.md`, `AI_ARCHITECTURE_PLAN.md` |
| 2. File Size & Cohesion (250–500L target) | 4.5 | 9.0 | Eliminating 23 files > 800L; one responsibility per file |
| 3. Boundary Isolation & Global State | 4.0 | 8.8 | Reducing shared mutable `object` singletons & fake extension splits |
| 4. ViewModel / State Decomposition | 4.5 | 9.0 | Feature controllers with isolated state instead of 5.4K-line VM |
| 5. Safety-Net Tests (Contract & Regression) | 7.0 | 9.2 | Fast Robolectric tests guarding every core flow before splits |
| 6. Build & Guardrail Automation | 7.0 | 9.0 | Automated checks preventing regressions and monolith creep |
| **Overall** | **5.8 / 10** | **≥ 9.1 / 10** | Weighted average across all 6 dimensions |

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

### Phase 5 — Automated AI Guardrails & Drift Prevention
- **Score:** `8.8 → 9.1 / 10`
- **Objective:** Make it mechanically hard for any future AI session or contributor to regress code quality.
- **Scope:**
  - Lightweight verification script (e.g., `scripts/check_ai_guardrails.py` or Gradle check task) enforcing:
    - No new Kotlin file > 500L without comment rationale; **hard fail > 800L**.
    - No `catch (t: Throwable)` without `CancellationException` / `VirtualMachineError` guard.
    - No `fallbackToDestructiveMigration` (`AGENTS.md` §5).
    - Every new `getSharedPreferences` / `preferencesDataStore` name is audited against `backup_rules.xml` & `data_extraction_rules.xml`.
  - Wire into CI only **after** explicit user approval (`.github/workflows/*` is protected per `AGENTS.md` §2).
- **Exit Criteria:** One-command guardrail check runs in < 5 seconds and passes cleanly.

### Phase 6 — Continuous 9.0+ Bar for Every New Feature
- **Score:** `9.1 → 9.4+ / 10`
- **Rule:** Every future feature follows: Read `CODE_MAP.md` → design cohesive 250–450L files in a feature folder → write/update tests → run compile + unit tests + guardrails → update `CODE_MAP.md` & `CHANGELOG.md`.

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
