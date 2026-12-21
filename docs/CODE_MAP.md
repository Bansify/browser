# Code Map (AI & Contributor Navigation Guide)

Read this file **before** editing code. Its purpose is to send you straight to the exact files responsible for a feature so you change less, miss fewer invariants, and never break unrelated behavior.

> Hard repository rules live in [../AGENTS.md](../AGENTS.md). Workflow & proactive triage live in [AI_PLAYBOOK.md](AI_PLAYBOOK.md). Architecture overview lives in [ARCHITECTURE.md](ARCHITECTURE.md). Refactor roadmap lives in [AI_ARCHITECTURE_PLAN.md](AI_ARCHITECTURE_PLAN.md).

## Feature → Files → Tests Routing Table

| Feature / Area | Primary Files to Read & Edit | Related / Invariant Files | Run These Tests |
|---|---|---|---|
| **Tabs, Navigation & GeckoSession lifecycle** | `app/src/main/java/com/bansify/browser/browser/gecko/GeckoSessionRegistry.kt`, `browser/gecko/session/*.kt`, `browser/gecko/ThumbnailAndColorHelpers.kt`, `viewmodel/BrowserViewModelTabs.kt`, `viewmodel/BrowserViewModelPageEvents.kt`, `viewmodel/BrowserViewModelPermissions.kt`, `ui/gecko/GeckoViewContainer.kt`, `ui/BrowserApp.kt`, `ui/BrowserAppCallbacksBinder.kt`, `ui/components/EdgeSwipeTabZones.kt` | `GeckoRuntimeProvider.kt`, `GeckoMediaSessionController.kt`, `BrowserViewModel.kt`, `BrowserViewModelInit.kt`, `BrowserViewModelActionsAndModels.kt` | `GeckoEngineIntegrationTest`, `ReliabilityFixesTest`, `Phase1FeaturesTest`, `CoreRefactorSafetyNetTest`, `ArchitectureInvariantsContractTest`, `UiPolishHelpersTest` |
| **Toolbar, Omnibox, Tablet Tab Strip & Home** | `ui/components/ChromeToolbar.kt`, `ChromeToolbarNewTabRow.kt`, `ChromeToolbarWebPageRow.kt`, `ChromeToolbarGesturesAndMenus.kt`, `TabletTabStrip.kt`, `TabletTabStripItem.kt`, `TabletTabStripDropdown.kt`, `ui/screens/ChromeHomeScreen.kt`, `ChromeHomeWidgets.kt`, `ChromeHomeShortcutsCard.kt`, `ChromeHomeServicesAndBookmarks.kt` | `browser/UrlUtils.kt`, `ui/components/TabSwipePeek.kt` | `UrlUtilsTest`, `DesktopLayoutHelpersTest`, `GitHubCommunityAndMenuHitTest`, `UiPolishHelpersTest` |
| **Passwords, Vault & Android Autofill** | `autofill/BansifyAutofillService.kt`, `AutofillAuthActivity.kt`, `CredentialOriginMatcher.kt`, `data/PasswordCrypto.kt`, `data/PasswordVaultHelpers.kt`, `assets/extensions/bansify-cookie-sync/password_bridge.js` | `browser/gecko/EngineCookieSyncBridge.kt`, `assets/extensions/bansify-cookie-sync/background.js`, `manifest.json`, `viewmodel/BrowserViewModelPasswords.kt` | `AutofillAndPasskeyHardeningTest`, `LoginCaptureStateMachineTest`, `VaultStateMachineTest`, `CredentialCsvCodecTest` |
| **Passkeys & WebAuthn** | `data/PasskeyCrypto.kt`, `data/PasskeyStore.kt`, `data/PasskeyWebAuthnProtocol.kt`, `browser/gecko/PasskeyVaultBridge.kt`, `autofill/BansifyCredentialProviderService.kt`, `CredentialProviderTrampolineActivity.kt`, `ui/screens/SettingsPasskeysSection.kt` | `assets/extensions/bansify-cookie-sync/passkey_bridge.js` (**do not modify lightly — Google Account passkeys verified working**) | `PasskeyStoreTest`, `PasskeyWebAuthnProtocolTest`, `AutofillAndPasskeyHardeningTest` |
| **Account, OAuth, Recovery Key & Cloud Sync** | `sync/SyncEngine.kt`, `sync/engine/*.kt`, `sync/SyncApi.kt`, `data/BansifyOAuth.kt`, `data/RealBansifyAccountProvider.kt`, `ui/screens/RecoveryKeyScreens.kt`, `viewmodel/BrowserViewModelAccountAndVault.kt`, `viewmodel/BrowserViewModelPasswords.kt`, `viewmodel/BrowserViewModelProfiles.kt` | **Rule:** Never sync browsing history (`AGENTS.md` §9). Never swallow `CancellationException`. | `SyncMergeTest`, `SyncErrorHandlingTest`, `RecoveryKeyCryptoTest`, `CoreRefactorSafetyNetTest`, `ArchitectureInvariantsContractTest` |
| **Extensions & Userscripts** | `browser/gecko/ExtensionManager.kt`, `browser/gecko/extensions/*.kt`, `ExtensionActionController.kt`, `ExtensionPopupSessionCoordinator.kt`, `UserscriptManager.kt`, `ui/screens/ExtensionsScreen.kt`, `ExtensionCards.kt`, `ExtensionsDialogsAndSections.kt` | `assets/extensions/bansify-cookie-sync/background.js` | `ExtensionsAndUserscriptsTest`, `CoreRefactorSafetyNetTest`, `ArchitectureInvariantsContractTest` |
| **Privacy, ETP, Cookies, UA & Bot Verification** | `browser/GeckoEngineController.kt`, `browser/gecko/GeckoSessionSettingsMapper.kt`, `browser/UserAgentUtils.kt`, `browser/gecko/GeckoJsBridge.kt` | **Rules:** Never block main frame (`AGENTS.md` §8). Never regress normalized UA / viewport sync (`AGENTS.md` §7). | `UserAgentUtilsTest`, `GeckoEngineIntegrationTest`, `SettingsPersistenceTest`, `ArchitectureInvariantsContractTest` |
| **Downloads, Media, File Upload & Exit Cleanup** | `browser/gecko/GeckoDownloadHelper.kt`, `GeckoDownloadStreamWriter.kt`, `browser/gecko/FilePickerHelper.kt`, `ui/components/FileUploadChooserSheet.kt`, `FileUploadChooserComponents.kt`, `NativeVideoPlayerOverlay.kt`, `NativeVideoPlayerControls.kt`, `InAppDocumentViewerOverlay.kt`, `InAppOfflineArchiveReader.kt`, `browser/ExitDataCleaner.kt`, `viewmodel/BrowserViewModelDownloadsAndData.kt`, `viewmodel/BrowserViewModelDownloadWatcher.kt`, `viewmodel/BrowserViewModelDownloadFiles.kt`, `viewmodel/BrowserViewModelDataAndOverlays.kt` | `app/src/main/res/xml/backup_rules.xml`, `data_extraction_rules.xml` | `ExitDataCleanerTest`, `FilePickerHelperTest` |
| **Backup & Device-Transfer Privacy** | `app/src/main/res/xml/backup_rules.xml`, `app/src/main/res/xml/data_extraction_rules.xml` | Keep both `<cloud-backup>` and `<device-transfer>` in sync whenever a new sensitive DataStore or SharedPreferences file is added | `ArchitectureInvariantsContractTest`, `SettingsPersistenceTest` |
| **Settings Screens & Persistence** | `data/BrowserPreferences.kt`, `ui/screens/SettingsBasicsSubScreens.kt`, `SettingsSafetyCheckSubScreen.kt`, `SettingsAutofillSubScreen.kt`, `SettingsGeneralSubScreens.kt`, `SettingsNotificationsSubScreen.kt`, `SettingsAppearanceSubScreens.kt`, `SettingsAppearanceCards.kt`, `SettingsThemeAndFontCards.kt`, `ui/screens/settings/*` | `ui/theme/Theme.kt`, `res/values/strings.xml`, `viewmodel/BrowserViewModelDataAndOverlays.kt` | `SettingsPersistenceTest`, `Phase2FeaturesTest` |
| **Android TV Mode & Remote** | `ui/tv/TvPointerController.kt`, `ui/tv/TvPointerOverlay.kt`, `ui/tv/TvRemoteKeyHandler.kt`, `ui/tv/TvFocusAndMotion.kt`, `ui/screens/settings/TvSettingsScreen.kt`, `ui/screens/settings/TvSettingsCustomizationCards.kt`, `ui/screens/DeviceDisplaySection.kt` | `ui/BrowserApp.kt`, `MainActivity.kt`, `viewmodel/BrowserViewModelDataAndOverlays.kt` (`effectiveDefaultDesktopSite`) | `TvModeHelpersTest`, `SettingsPersistenceTest` |
| **Updates, Notifications, Alerts, Community & Crash Guardian** | `updater/`, `feedback/`, `browser/WebNotificationManager.kt`, `WebNotificationImageLoader.kt`, `WebNotificationBuilder.kt`, `browser/ReportNotificationHelper.kt`, `browser/BansifyCrashGuardian.kt`, `ui/screens/BrowserAlertsScreen.kt`, `BrowserAlertsUpdateCard.kt`, `BrowserAlertsReleaseCard.kt`, `ui/screens/support/CommunityCreditsScreen.kt`, `CommunityCreditsCards.kt`, `CommunityCreditsLeaderboardComponents.kt`, `viewmodel/BrowserViewModelDevAndUpdates.kt`, `viewmodel/BrowserViewModelUpdates.kt`, `viewmodel/BrowserViewModelAnnouncements.kt` | `docs/ADMIN_REPORTS_AND_NOTIFICATIONS_PLAN.md` | `UpdateCheckerTest`, `ChangelogCatalogFormatterTest`, `ReportAndCrashHelpersTest`, `DeveloperModeTest` |
| **Room Database & Profiles** | `data/BrowserDatabase.kt`, `data/BrowserDao.kt`, `data/BrowserProfileStore.kt` | **Rule:** Real explicit `Migration` only — never `fallbackToDestructiveMigration` (`AGENTS.md` §5). | `ArchitectureInvariantsContractTest`, `AutofillAndPasskeyHardeningTest`, `SettingsPersistenceTest` |
| **Web Site (`web/`)** | `web/` (Cloudflare Pages, root dir `web`) | Do not touch Android files or add a root `package.json` (`AGENTS.md` §10) | `npm --prefix web run build` |
| **Sync / Backend Worker (`server/`)** | `server/` (Cloudflare Workers Builds on push to `main`) | Never manually deploy (`AGENTS.md` §1). Update [INFRASTRUCTURE.md](INFRASTRUCTURE.md) on infra changes (`AGENTS.md` §4). | `node --check server/worker.js` / `npm --prefix server run check` |

## Sensitive / High-Risk Files (Extra Caution Required)

Do **not** refactor or casually edit these unless the task specifically requires it and matching tests pass:

- `app/src/main/assets/extensions/bansify-cookie-sync/passkey_bridge.js` — live Google Account & WebAuthn passkey creation verified working.
- `.github/workflows/*` — never edit without explicit permission (`AGENTS.md` §2).
- `app/src/main/res/xml/backup_rules.xml` & `data_extraction_rules.xml` — accidental removal exposes secrets/device-bound stores to cloud backup.
- `app/src/main/java/com/bansify/browser/data/BrowserDatabase.kt` — schema changes require bumping version + explicit `Migration`.
- `app/src/main/java/com/bansify/browser/browser/UserAgentUtils.kt` & `GeckoSessionSettingsMapper.kt` — affects Cloudflare/Google bot verification.
- `app/src/main/java/com/bansify/browser/browser/GeckoEngineController.kt` — ETP must never block the main frame.

## Fast Verification Commands

- **Android compile:** `compile_applet` (IDE tool) or `./gradlew :app:compileDebugKotlin`
- **All Android unit tests:** `./gradlew :app:testDebugUnitTest --console=plain`
- **AI & architecture guardrails (< 1s):** `python3 scripts/check_ai_guardrails.py`
- **Single test class (fast loop during refactors):** `./gradlew :app:testDebugUnitTest --tests "com.bansify.browser.SyncMergeTest"`
- **Extension JS syntax check:** `node --check app/src/main/assets/extensions/bansify-cookie-sync/background.js` (and `password_bridge.js` / `passkey_bridge.js`)
- **Web / Server checks:** `npm --prefix web run build` and `node --check server/worker.js`

## Rules for Keeping This Map True

1. Whenever you split a monolith or create a new feature folder, update the matching row in this file in the same change.
2. Whenever you add a new `SharedPreferences` or `DataStore` holding sensitive/device-bound data, add it to **both** `backup_rules.xml` and `data_extraction_rules.xml`.
3. Whenever you add a new critical flow or bug fix, list its regression test class in the table above.
