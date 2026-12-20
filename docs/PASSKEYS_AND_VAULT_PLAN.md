# Passkeys (A + B) & Password Manager Hardening (C–E) Plan

Staged implementation order. **Part A** is implemented and verified first so real-device
testing on Android 10, 13, and 14+ can begin immediately before starting Parts B–E.

---

## Manifest Changes Overview

| Part | Declaration | Purpose |
|---|---|---|
| **A (Done)** | `<uses-permission android:name="android.permission.CREDENTIAL_MANAGER_SET_ORIGIN" />` | Required on Android 14+ so GeckoView can forward RP origin to Credential Manager without `SecurityException`. |
| **A (Done)** | `<uses-permission android:name="android.permission.CREDENTIAL_MANAGER_QUERY_CANDIDATE_CREDENTIALS" />` | Required on Android 14+ for candidate passkey availability checks. |
| **B** | `<service android:name=".autofill.BansifyCredentialProviderService" android:exported="true" android:permission="android.permission.BIND_CREDENTIAL_PROVIDER_SERVICE">` + `androidx.credentials.CREDENTIAL_PROVIDER` intent filter + `@xml/credential_provider_info` | Registers Bansify as a system passkey provider on API 34+ (hidden/explained cleanly below API 34). |
| **C4** | `<service android:name=".autofill.BansifyAutofillService" android:exported="true" android:permission="android.permission.BIND_AUTOFILL_SERVICE">` + `android.service.autofill.AutofillService` intent filter + `@xml/autofill_service_config` | System-wide Android Autofill (independent of default browser role). |

---

## File-by-File Mapping

### Part A — WebAuthn in GeckoView *(Implemented)*
- `app/src/main/AndroidManifest.xml` — Added `CREDENTIAL_MANAGER_SET_ORIGIN` & `CREDENTIAL_MANAGER_QUERY_CANDIDATE_CREDENTIALS`.
- `app/src/main/java/com/bansify/browser/browser/gecko/GeckoActivityDelegateBridge.kt` — `GeckoRuntime.ActivityDelegate` with `WeakReference<Host>`, atomic request IDs, and pure-JVM `classifyPasskeyError`.
- `app/src/main/java/com/bansify/browser/browser/gecko/GeckoRuntimeProvider.kt` — Binds `runtime.setActivityDelegate(GeckoActivityDelegateBridge)`.
- `app/src/main/java/com/bansify/browser/MainActivity.kt` — `ActivityResultContracts.StartIntentSenderForResult()` launcher + `attach`/`detach` + plain-language snackbar.
- `app/src/main/res/values/strings.xml` — `passkey_error_*` strings.
- `app/src/test/java/com/bansify/browser/GeckoActivityDelegateBridgeTest.kt` — 6 Robolectric tests covering `RESULT_OK`, `RESULT_CANCELED`, missing host, `SecurityException`, host detach isolation, and error classification.

### Part B — Bansify as Android Credential Provider (API 34+) *(Implemented)*
- `gradle/libs.versions.toml` & `app/build.gradle.kts` — Enabled `libs.androidx.credentials` (`1.5.0`). Auth uses Android `KeyguardManager.createConfirmDeviceCredentialIntent` cleanly with zero extra biometric APK bloat.
- `app/src/main/res/xml/credential_provider_info.xml` — Declares `TYPE_PUBLIC_KEY_CREDENTIAL` capability.
- `app/src/main/java/com/bansify/browser/autofill/BansifyCredentialProviderService.kt` — `@RequiresApi(34)` `onBeginCreateCredentialRequest` / `onBeginGetCredentialRequest`.
- `app/src/main/java/com/bansify/browser/autofill/CredentialProviderTrampolineActivity.kt` — Device-unlock-gated trampoline activity creating/asserting passkeys and advancing monotonic `signCount`.
- `app/src/main/java/com/bansify/browser/data/PasskeyCrypto.kt` — Android Keystore EC P-256 keys (`setUserAuthenticationRequired(true)`, `setInvalidatedByBiometricEnrollment(true)`, StrongBox preferred with TEE fallback), COSE EC2 encoder, WebAuthn CBOR `none` attestation, `SHA256withECDSA` signer.
- `app/src/main/java/com/bansify/browser/data/PasskeyStore.kt` — `RoomPasskeyStore` + `InMemoryPasskeyStore` with monotonic `signCount`.
- `app/src/main/java/com/bansify/browser/ui/screens/SettingsAutofillHardeningSection.kt` — Passkey provider row (API 34+ opens system settings; explains Android 14 requirement below API 34) + saved passkey list.
- `app/src/test/java/com/bansify/browser/PasskeyStoreTest.kt` — Round-trip & monotonic `signCount` tests.

### Part C — Password Manager Hardening (C1–C5) *(Implemented)*
- **C1 Auto-save toggle:** `BrowserModels.kt` / `BrowserPreferences.kt` (`autoSavePasswords = false` default OFF everywhere, never prompted during onboarding), `SettingsAutofillHardeningSection.kt`, `BrowserViewModelAccountAndVault.kt` (silent save + `"Password saved for <host>"` + `Undo` snackbar; respects never-save list).
- **C2 Accurate login-success detection:** `app/src/main/assets/extensions/bansify-cookie-sync/password_bridge.js` + `background.js` (submit tracking, error marker detection, `new-password` detection, `gecko_password_outcome` events), `app/src/main/java/com/bansify/browser/data/LoginCaptureStateMachine.kt` (pure JVM: origin + username + SHA-256 hash only, never plaintext; re-arms on failure; never double-prompts after save/reject), `GeckoSessionRegistry.kt`, `EngineCookieSyncBridge.kt`, `BrowserViewModelAccountAndVault.kt`, separate `Never` vs `Not now` buttons in `SavePasswordBottomSheet`.
- **C3 Bottom-anchored suggestions above IME:** `app/src/main/java/com/bansify/browser/ui/components/ChromePasswordAndHomeDialogs.kt` + `BrowserAppMainScaffold.kt` (`Modifier.imePadding()`, max 3 suggestions + visible origin + `"Use another password"` + `"Open password manager"`).
- **C4 System-wide AutofillService:** `app/src/main/res/xml/autofill_service_config.xml`, `app/src/main/java/com/bansify/browser/autofill/BansifyAutofillService.kt` + `AutofillAuthActivity.kt` (`onFillRequest`, `onSaveRequest`, device-unlock auth dataset gate, independent of default browser role).
- **C5 CSV Export / Import:** `app/src/main/java/com/bansify/browser/data/CredentialCsvCodec.kt` (Chrome, Bitwarden, LastPass, 1Password header mappers, dedupe on `origin + username` keeping newer, `.csv.enc` encrypted export with recovery key + loud typed-confirm plain export, batched Room IO import with progress bar & summary, zero credential logging), wired in `SettingsAutofillHardeningSection.kt`.
- Tests: `LoginCaptureStateMachineTest.kt`, `CredentialCsvCodecTest.kt`.

### Part D — Recovery Key Crypto Model & D1 Migration *(Implemented)*
- **No server-side universal key** (E2E promise preserved).
- `app/src/main/java/com/bansify/browser/data/RecoveryKeyCrypto.kt` — 192-bit entropy (24 words from 256-word everyday wordlist), salted PBKDF2-HMAC-SHA256 verifier (constant-time comparison), `rk1:` AES-256-GCM vault blob encrypt/decrypt, passphrase-to-recovery-key migration preserving unreadable item IDs.
- `app/src/main/java/com/bansify/browser/data/RecoveryKeyDeviceStore.kt` — Android Keystore AES-256-GCM wrapper for device-local recovery key convenience + snapshot persistence.
- `app/src/main/java/com/bansify/browser/data/VaultStateMachine.kt` — `NOT_SET_UP` → `KEY_CREATED` → `UNLOCKED` → `LOCKED` → `RESET` (invariant: `localVaultAvailable == true` in every state).
- `app/src/main/java/com/bansify/browser/data/BrowserDatabase.kt` — **Real `MIGRATION_8_9`** adding `passkeys` table (`AGENTS.md` §5); `Phase2FeaturesTest.kt` updated.
- `server/migrations/0005_passkeys.sql` + `server/src/schema.js` — E2E-encrypted passkey sync blobs only (never plaintext, never history).
- Tests: `RecoveryKeyCryptoTest.kt`, `VaultStateMachineTest.kt`.

### Part E — Recovery Key UI & Plain-Language Copy Deck *(Implemented)*
- `app/src/main/java/com/bansify/browser/ui/screens/RecoveryKeyScreens.kt` — 7 screens (Entry row badge `Off`/`On`/`Locked`, Explainer, 6×4 / 2-col responsive 24-word grid with `FLAG_SECURE` + TalkBack `"word N of 24: ..."`, 3-word confirm, No-screen-lock blocker, Optional screen-lock unlock, Done, New-device Unlock, Lost-key recovery with CSV export + typed `RESET` or keep device-only).
- Clipboard tagged `EXTRA_IS_SENSITIVE` (API 33+) and auto-cleared after 60 seconds.
- `docs/RECOVERY_KEY_COPY_DECK.md` — Reviewable copy deck listing every user-facing string (strictly using **recovery key**, **saved passwords**, **login**, **only your devices can read it** — zero jargon).

---

## QA Script (Parts A–E)
1. **Part A:** Create & sign in with a passkey on `webauthn.io` (Android 10, 13, and 14+) with platform provider and a 3rd-party provider (e.g., 1Password). Verify plain error message when screen lock is disabled.
2. **Part B:** On API 34+, select Bansify as Credential Provider; create & sign in with a passkey on a demo site without another app. On API < 34, verify clear message explains why it isn't available.
3. **Part C1–C2:** Auto-save OFF → submit wrong password (no prompt), then correct password (one prompt), reject (no repeat prompt until password changes). Auto-save ON → verify silent save + `Undo` snackbar and `new-password` skipped.
4. **Part C3:** Open login form → confirm suggestion sheet sits above the keyboard with max 3 rows + origin.
5. **Part C4:** Enable Bansify AutofillService in Android Settings (keep Chrome as default browser) → fill login in a third-party app after biometric prompt.
6. **Part C5:** Export `.csv.enc` and plain CSV (confirm typed warning), re-import → verify zero duplicates and identical values.
7. **Part D–E:** Skip recovery key → confirm local vault saves & fills normally (`Sync off · Set up a recovery key`). Then create 24-word key, confirm 3 words, verify screenshot blocked (`FLAG_SECURE`), unlock on a second device, and test Lost-key flow.

---

### Part F — Passkey Reliability Fixes & Chrome/Bitwarden Parity *(Implemented)*
Root causes discovered on real GitHub testing and resolved:
1. **`AndroidManifest.xml` service discovery fix:** Updated `BansifyCredentialProviderService` intent-filter action from `androidx.credentials.CREDENTIAL_PROVIDER` to the required Android 14+ action `android.service.credentials.CredentialProviderService`, and added `android:settingsActivity`, `android:settingsSubtitle`, and `TYPE_PASSWORD_CREDENTIAL` to `res/xml/credential_provider_info.xml`.
2. **Privileged origin + `clientDataHash` fix (`PrivilegedOriginHelper.kt` & `CredentialProviderTrampolineActivity.kt`):** Dynamically trusts Bansify's own package & live signing certificate(s) so GeckoView requests retain the real website origin (`https://github.com`) instead of rewriting to `android:apk-key-hash:...`, signs over `clientDataHash` directly when supplied, validates RP ID scope, checks `excludeCredentials` (`InvalidStateError`), emits full WebAuthn Level 2/3 JSON (`authenticatorData`, `publicKey`, `publicKeyAlgorithm = -7`, `transports`, `clientExtensionResults`), and handles both passkeys and passwords.
3. **Built-in in-browser GeckoView Passkey Vault (`passkey_bridge.js`, `PasskeyVaultBridge.kt`, `PasskeyPromptSheet.kt`):** Works across **Android 8.0–16+** even without OS Credential Provider setup and even when Google Password Manager rejects unallowlisted third-party browsers. Uses CSP-safe `wrappedJSObject` / `exportFunction` (top-level `https://` & loopback only, disabled in Incognito), answers `isUserVerifyingPlatformAuthenticatorAvailable`, `isConditionalMediationAvailable`, and `getClientCapabilities`, shows a device-unlock-gated Material 3 confirmation sheet with multi-account selection and one-tap **Other provider** fallback.
4. **Chrome/Bitwarden Manager UI (`SettingsPasskeysSection.kt`, `SettingsPasswordManagerSection.kt`, `SettingsPasswordEditDialog.kt`, `PasswordVaultHelpers.kt`):** Built-in passkeys toggle, screen lock warning card, searchable passkey list with key health/sign count/details modal, searchable passwords list, local Password Health banner (weak & reused detection), sensitive 60s auto-clear password copy, and `SecureRandom` password generator with live strength meter.
5. **Tests:** `PasskeyWebAuthnProtocolTest.kt` covers RP-ID validation, public-suffix rejection, base64url normalization, full WebAuthn L3 JSON, `clientDataHash` passthrough, password strength/reuse detection, and generator output.

