# Bansify Browser — Passkeys (A + B) and password manager hardening

Ship in this order. Each part is independently shippable and testable.

- **Part A** — the browser can *use* passkeys (WebAuthn wired into the host app).
- **Part B** — Bansify can *store* passkeys as an Android credential provider.
- **Part C** — password manager hardening: auto-save toggle, correct save prompt, bottom-anchored
  suggestions, Android Autofill service, CSV import/export.
- **Part D** — encryption key model: generated recovery key, multi-device unlock, and why a
  server-side universal key must **not** be used.

Verified starting state on `main`: GeckoView `162.0.20261214154921`, `minSdk` 26,
`grep -riE "passkey|WebAuthn|CredentialManager" app/src/main/java` → **0 hits**,
password vault exists (`credentials` table + `SyncCrypto` passphrase encryption).

Obey `AGENTS.md`: `applicationId` stays `com.bansify.browser`; no workflow edits without permission;
no secrets in code; history is never synced; no telemetry that carries user data.

---

## Part A — Make WebAuthn actually work

GeckoView implements WebAuthn itself: on Android 14+ it tries **Credential Manager** first and falls
back to **GMS FIDO2**; below 14 only FIDO2 exists. The engine does the cryptography — the host app
must provide three things or the passkey button silently does nothing.

1. **Manifest permissions** in `app/src/main/AndroidManifest.xml`:
   ```xml
   <uses-permission android:name="android.permission.CREDENTIAL_MANAGER_SET_ORIGIN" />
   <uses-permission android:name="android.permission.CREDENTIAL_MANAGER_QUERY_CANDIDATE_CREDENTIALS" />
   ```
   Without `CREDENTIAL_MANAGER_SET_ORIGIN` the credential-manager call throws `SecurityException`,
   the engine converts it to "not supported", and the fallback path needs step 2 to work. This is the
   exact cause of "tapping the passkey button does nothing" in other GeckoView browsers.

2. **`ActivityDelegate` on the `GeckoRuntime`** — implement it (in `GeckoRuntimeProvider` or a small
   dedicated class) and forward `onActivityResult` from the hosting activity back into it. Without
   this, the FIDO2 fallback can never complete a ceremony on Android 13 and below.

3. **Plain-language errors.** Never fail silently. Map failures to messages a user understands:
   "This site wants a passkey that stays on one device", "No passkey for this site on this phone",
   "Set a screen lock first — passkeys need one".

**Acceptance:** create a passkey and sign in on `webauthn.io` on Android 10, 13 and 14+, with the
platform credential provider and with a third-party provider (e.g. 1Password) selected in Android
settings.

---

## Part B — Bansify as a credential provider

- `CredentialProviderService` (API 34+) declared in the manifest with the
  `androidx.credentials.CREDENTIAL_PROVIDER` intent filter and provider XML.
- Handle `onBeginCreateCredentialRequest` and `onBeginGetCredentialRequest` for
  `TYPE_PUBLIC_KEY_CREDENTIAL`; return `CreateCredentialResponse` / `GetCredentialResponse`.
- Keys generated in the **Android Keystore** with `setUserAuthenticationRequired(true)` and
  `setInvalidatedByBiometricEnrollment(true)`; prefer StrongBox when the device has it.
- Maintain a per-credential signature counter and increment it on every assertion.
- Below API 34 the app cannot be a provider: hide the "save passkeys here" affordance and explain
  why, instead of failing at the last step.

**Acceptance:** with Bansify set as the credential provider, a passkey created on a demo site appears
in Bansify's password manager and signs in without any other app.

---

## Part C — Password manager hardening

### C1. "Save passwords automatically" toggle

- New setting, default **off**, in Settings → Passwords.
- When **on**: after a *successful* login, save the credential silently, encrypted, and show a small
  snackbar — "Password saved for example.com · Undo".
- When **off**: show the save prompt, but only under the conditions in C2.
- Auto-save must still respect the "never save for this site" list and never save on a
  `autocomplete="new-password"` field (that is a password *change*, not a login).

### C2. The save prompt must only appear when the password actually worked

The current behaviour prompts after any submit, including a wrong password — so the user rejects it
on the error page, and the prompt never returns for the correct attempt. Fix the detection:

- Track the submit: remember the origin, username and a **hash** of the submitted password (never the
  plaintext, never in logs).
- Treat the login as successful only when **all** of these hold:
  - the form was submitted and the page **navigated** (URL path changed), or the password field
    disappeared from the DOM;
  - the resulting page shows **no** error markers (no `incorrect`, `invalid`, `wrong password`,
    `try again` text near the form, no 4xx/5xx status);
  - the origin stayed the same (a redirect to a different site is not proof of success).
- **Re-arm on failure:** if the attempt failed, clear the pending state so the next submit is
  evaluated fresh. That is the bug today — the first (failed) submit consumes the prompt.
- **Never prompt twice** for the same `origin + username` after a save or an explicit "never".
- Do not prompt on registration/signup forms unless the site itself signals success by navigating.

**Acceptance:** wrong password → no prompt; correct password → prompt appears once; reject it →
no prompt on the next successful login for that site until the password changes.

### C3. Suggestions at the bottom, not over the keyboard

- Anchor the autofill suggestion sheet to the **bottom** of the screen, above the IME, using
  `WindowInsets.ime` / `imePadding()` — never at the top where it currently sits over the page.
- Show at most 3 suggestions, with the origin visible, plus "Use another password" and
  "Open password manager".
- Inline (keyboard-attached) suggestions are Part C4's job; the in-page sheet stays a fallback.

### C4. Android Autofill service (system-wide)

- Implement `AutofillService` with `onFillRequest`, `onSaveRequest`, dataset authentication
  (biometric before filling), and `InlineSuggestionsUiAdapter` where supported.
- Register in the manifest with `android.permission.BIND_AUTOFILL_SERVICE` and the autofill XML.
- It must work in other apps, not just in the browser — that is the whole point.
- Respect Android's autofill hints; never fill on a field the system marked as sensitive without
  authentication.
- Keep the default-browser role and the autofill service independent: either can be on without the
  other.

### C5. CSV export / import

- **Export:** Chrome-compatible columns (`name,url,username,password,note`). Offer two modes —
  *encrypted* (recommended, `.csv.enc` with the vault key) and *plain* (with a loud warning and a
  typed confirmation).
- **Import:** accept Chrome, Bitwarden, LastPass and 1Password CSV exports; map columns, dedupe on
  `origin + username` (keep the newer one, show a summary), and report rows skipped and why.
- Never log imported values; wipe the temp file after import; run the whole import off the main
  thread with progress.

---

## Part D — Encryption key model (this replaces the passphrase-only design)

### The decision to make, stated plainly

A **server-side universal key** (one key the server holds and uses for everyone) must **not** be
built. It removes end-to-end encryption entirely: a database leak, an insider, or a legal request
would expose every saved password and passkey. It also contradicts the product's own promise that
the server cannot read user data. Do not implement it, even as a convenience option.

### What to build instead — three pieces

**D1. Generated recovery key (local only)**

- On enabling sync, the app generates a random 128-bit key, shown as a 24-word list (BIP39-style) or
  a grouped base32 string.
- The key is **never** stored on the server. Only a salted hash (verifier) is kept locally so the app
  can check that the user typed it correctly.
- The user is told, in plain words, to write it down or store it in a password manager, and must
  confirm three random words before continuing.
- This becomes the vault key for E2E encryption of passwords and passkeys (`SyncCrypto` already does
  the AES-GCM part; this changes *where the key comes from*).

**D2. Multi-device unlock**

- On a new device: "Use recovery key" → user pastes/enters it → vault decrypts → optionally wrapped
  in that device's Keystore for convenience (so they type it once per device).
- Alternative path: approve the new device from an already-unlocked device (device-to-device
  handoff), which is what Chrome and iCloud do. Ship D1 first; D2 handoff can follow.

**D3. Migration for existing users**

- Users who already have a passphrase keep it working; offer "upgrade to a recovery key" which
  decrypts with the old passphrase and re-encrypts under the new key.
- Never silently drop data: if the old passphrase cannot be verified, keep the old vault readable
  locally and tell the user what to do.

**Hard rule:** losing the recovery key means the synced vault cannot be recovered by anyone. State
that before enabling, not after.

---

---

## Part E — Recovery key UI, instructions, and what happens to users who skip it

Most users will not know what a "passphrase" is. The UI has to explain it in one screen, and skipping
it must be a safe, non-broken state — not an error.

### E1. The policy: three vault states, and skipping is allowed

| State | What it means | What the user gets | What they lose |
|---|---|---|---|
| **Not set up** (default) | No recovery key. Vault is local, wrapped to this device's Keystore | Passwords and passkeys save and fill normally on this phone | No cross-device sync. Row shows "Sync off — set up a recovery key" |
| **Set up, this device unlocked** | Key created and wrapped to this device | Full sync, no typing on this phone | Nothing |
| **Set up, locked on this device** | Key exists but this device has no wrapped copy (fresh install, new phone) | Read-only prompt: unlock with the key to continue syncing | Sync until unlocked |

Rules:

- **Never block saving passwords because a key is not set.** Local vault must work out of the box.
- **Never nag.** One prompt at the point of enabling sync, one dismissible row in Settings, and one
  banner in the Passwords screen. Nothing on every launch.
- **Never call it a passphrase.** The word everywhere in the UI is **recovery key**.
- If the user skips, show the row as `Sync off · Set up a recovery key` — informational, not an error.

### E2. Screens to build

1. **Entry row** — Settings → Passwords → "Sync & recovery key", with a state badge (`Off`, `On`,
   `Locked`). Tapping opens the explainer or the status screen depending on state.
2. **Explainer screen** (shown before anything is generated). Three short lines only:
   - "A recovery key is 24 words that lock your saved passwords."
   - "Only your devices can read them — not us, not anyone who gets our database."
   - "If you lose the key, the synced copies cannot be recovered. Keep it somewhere safe."
   Buttons: **Create my key** (primary) and **Not now** (secondary, no guilt copy).
3. **Key screen** — the 24 words in a 6×4 grid, monospace, with a **Copy** button and a
   **Save as file** option. Below: a checkbox "I have written this down". Primary button
   **Continue** stays disabled until the user types 3 randomly chosen words correctly.
4. **Optional device unlock** — "Unlock with your fingerprint on this phone" (default on). Explains
   in one line: "You won't need the 24 words on this phone again."
5. **Done screen** — "Sync is on", plus one line on how to add another device: "Install Bansify on
   the other device and enter these 24 words there."
6. **Unlock screen** (new device, or after reinstall) — a paste field for the key, a **Scan** option
   later, and a secondary **I don't have my key** link that leads to E4.
7. **Lost-key state (E4)** — two clear choices, no dead end:
   - **Reset vault** — deletes the synced copies after offering a CSV export of what this device can
     still read. Confirm with a typed word.
   - **Keep this device only** — sync off, local vault untouched.

### E3. Copy rules for every string

- Say **recovery key**, never passphrase, seed phrase, or master password.
- One idea per line; bullets never longer than two lines.
- The consequence is stated **next to the action**, not in a footer: the button that enables sync
  says "Turn on sync", and directly under it: "If you lose the key, synced passwords cannot be
  recovered."
- Replace jargon: "end-to-end encrypted" → "only your devices can read it"; "vault" → "saved
  passwords"; "credential" → "login".
- Never use a red error style for "not set up" — it is a choice, not a failure.

### E4. What happens to users who never set it up

- Their passwords and passkeys keep saving and filling on that phone. Nothing breaks.
- Sync stays off for the password category; the row explains why in one line.
- If they later turn on sync, the explainer appears once, then the key screen.
- If they set a key and then lose it: on the next device they see the **Lost-key state** and choose
  reset or device-only. Their old device keeps working.
- If they set a key and uninstall the app without the key written down, the synced data is
  unrecoverable — this is stated on the key screen before it is created, not after.

### E5. Accessibility and edge cases

- TalkBack: the word grid must read "word 1 of 24: apple", not a flat blob.
- Large font and 320dp width: the grid reflows to 2 columns; the confirm step stays reachable.
- Copy to clipboard must clear itself after 60 seconds.
- No screenshots of the key screen (`FLAG_SECURE`) while the words are visible.
- If the device has no secure lock screen, show the explainer but block key creation with a clear
  reason and a link to set a screen lock.

## What to deliver

1. A plan mapping each part to files, plus the manifest changes (permissions, service declarations).
2. Part A alone in its own commit (small, unblocks real testing), then B, then C1–C5, then D.
3. D1 migration for passkeys only when Part D lands — Parts A–C must not need new tables.
4. Unit tests:
   - login-success detection: wrong password → no prompt, correct → one prompt, reject → re-arm;
   - dedupe on `origin + username` for auto-save and CSV import;
   - CSV round trip (export → import → no duplicates, values identical);
   - recovery key: generate → verify → wrong key rejected → decrypt succeeds with right key;
   - passkey storage round trip and `sign_count` monotonicity;
   - vault state machine: not set up → key created → wrapped → locked → unlocked → reset, with the
     local vault still working in every state.
   Do not delete or weaken existing tests. Never create `Handler(Looper.getMainLooper())` in an
   object initialiser — that broke JVM tests twice already (commits `ee9b2ec`, `4f0c59a`).
5. The Part E screens with their strings, plus a short copy deck (one file) listing every line the
   user sees, so the wording can be reviewed before it ships.
6. A QA script: passkey create/sign-in; auto-save on/off; wrong-then-correct password; suggestions
   position above the keyboard; autofill in a third-party app; CSV export/import; recovery key on a
   second device; skipping the key entirely and confirming the local vault still works.

## Verify

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
```

Ship as a pre-release first, test on a real device (Android 10, 13 and 14+), then publish stable.

## If you need input, ask for

- whether auto-save should default off everywhere or be offered during onboarding;
- whether Part D ships in the same release as C, or as a separate "vault upgrade" release.
