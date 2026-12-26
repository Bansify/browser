# Shared Rust Core Architecture Plan (`bansify-core`)

> Status: **Deferred — Long-Term Future Plan (On Hold)**
> Current Priority: **Android only** — focus on user growth, stability, and real-world performance before starting any Rust migration or Linux/Desktop client.
> Target (when resumed): Share backend client, sync, crypto, and heavy pure logic across **Android (Kotlin/Compose)** and future **Linux / Desktop** clients using **Rust + UniFFI**.

---

## 1. Goal & Honest Scope

The goal is simple: **write business, sync, crypto, and heavy parsing logic once in Rust**, and keep each platform's repository focused on **native UI + OS/engine integration**.

### What this buys us
- **Single source of truth** for Bansify Sync API contracts, conflict/tombstone merging, E2EE envelopes (`e2e1:` / `e2e2:`), and privacy/URL rules across Android and future Linux/Desktop builds.
- **Better CPU efficiency & memory predictability** for heavy pure work: PBKDF2-HMAC-SHA256 (`120k`/`210k` iterations), large sync payload JSON parsing, bulk credential CSV parsing, and future adblock/ETP filter-list matching.
- **Cross-platform parity by construction**: fixing a sync merge bug or tracking-param rule once fixes every client.

### What this does *not* solve (reality check)
- **Low-end web rendering lag:** Most browser lag comes from **GeckoView web rendering, JS execution, and GPU compositing**, not Kotlin sync/JSON code. Continue tuning web performance via `PerformancePreferences`, session hibernation, and ETP rules.
- **UI & engine stay platform-native:** Jetpack Compose, Android Autofill/CredentialProvider, GeckoView bindings, widgets, TTS, and file pickers cannot be replaced by Rust.
- **Backend stays unchanged:** `server/` (Cloudflare Workers + D1 SQLite) is I/O-bound and stays on JS ES Modules. Do **not** rewrite `server/` in Rust.

---

## 2. Current Repository Snapshot

Verified facts that shape this plan:
- **Android module (`app/`):** `applicationId = com.bansify.browser`, `minSdk = 26`, `targetSdk = 36`, `useLegacyPackaging = true`.
- **ABIs (`app/build.gradle.kts`):**
  - Local debug: `arm64-v8a` + `x86_64`
  - Release / split APKs / Play AAB: `arm64-v8a` + `armeabi-v7a`
- **Backend (`server/`):** Worker `browser` at `https://api.browser.bansify.com` backed by Cloudflare D1 (`browser` DB), plus separate `accounts` OAuth Worker.
- **Existing E2EE wire format (`data/SyncCrypto.kt`):**
  - `e2e1:` — PBKDF2-HMAC-SHA256 (`120_000` iterations) + AES-256-GCM
  - `e2e2:` — PBKDF2-HMAC-SHA256 (`210_000` iterations) + AES-256-GCM with account-bound AAD
- **Existing pure-Kotlin safety net:** Strong JVM/Robolectric suites (`UrlUtilsTest`, `SyncMergeTest`, `SyncErrorHandlingTest`, `RecoveryKeyCryptoTest`, `QrCodeMatrixTest`, `CredentialCsvCodecTest`, `PerformanceAndInsightsTest`, etc.) that we can reuse as **golden parity tests**.

---

## 3. Target Architecture (`rust-core/` + UniFFI)

Add a self-contained Cargo workspace at the repo root alongside `app/`, `server/`, and `web/` (do **not** add a root `package.json` or disrupt the Android root layout per `AGENTS.md` §10):

```text
rust-core/
├── Cargo.toml                  # Workspace manifest
├── crates/
│   └── bansify-core/
│       ├── Cargo.toml          # cdylib + staticlib + rlib
│       ├── uniffi.toml         # Kotlin package: com.bansify.browser.core
│       ├── src/
│       │   ├── lib.rs          # UniFFI exports & error mapping
│       │   ├── url_tools.rs    # Canonicalization, tracking param stripping
│       │   ├── sync_models.rs  # DTOs matching api.browser.bansify.com
│       │   ├── sync_merge.rs   # Pure tombstone & conflict planners
│       │   ├── sync_api.rs     # HTTP client (reqwest + rustls) & error kinds
│       │   ├── sync_crypto.rs  # e2e1 / e2e2 PBKDF2 + AES-256-GCM
│       │   ├── recovery.rs     # Recovery key derivation / validation
│       │   ├── csv_codec.rs    # Credential CSV import/export
│       │   ├── qr.rs           # Optional ISO/IEC 18004 QR matrix builder
│       │   └── origin_match.rs # Autofill/credential origin matching
│       └── tests/              # Golden parity tests matching Kotlin fixtures
└── uniffi-bindgen/             # Generates Kotlin bindings cleanly
```

### Thin Platform Boundary
- **Rust owns:** Pure structs, JSON serialization (`serde_json`), HTTP sync transport (`reqwest` + `rustls`), crypto (`ring` or `aes-gcm` + `pbkdf2` + `sha2`), merge rules, and CPU-heavy parsers.
- **Kotlin owns:** UI (Compose), Room DB reads/writes, Android Keystore wrapping/unwrapping (`PasswordCrypto`), coroutine dispatching (`Dispatchers.IO` + `CancellationException` rethrow), and GeckoView lifecycle.
- **Linux/Desktop later owns:** GTK/Qt/Tauri/desktop-Gecko UI + OS keyring (Secret Service / libsecret), calling the **exact same** `bansify-core` crate directly in Rust (zero FFI overhead on Linux) or via UniFFI.

---

## 4. Module Classification (What Moves vs What Stays)

| Tier | Current Kotlin File(s) | Rust Crate Module | Risk | Priority |
|---|---|---|---|---|
| **Tier 1 (Pilot)** | `browser/UrlUtils.kt` (tracking strip & URL normalize), `browser/QrCodeMatrix.kt`, `data/CredentialCsvCodec.kt`, `autofill/CredentialOriginMatcher.kt` | `url_tools.rs`, `qr.rs`, `csv_codec.rs`, `origin_match.rs` | Low | **Phase 1** |
| **Tier 2 (Sync Core)** | `sync/engine/SyncCategoryCodecs.kt`, `sync/engine/SyncMergePlanner.kt`, `sync/SyncApiJsonCodec.kt`, `sync/SyncApi.kt` | `sync_models.rs`, `sync_merge.rs`, `sync_api.rs` | Medium | **Phase 2** |
| **Tier 3 (Portable Crypto)** | `data/SyncCrypto.kt` (`e2e1:`/`e2e2:`), `data/RecoveryKeyCrypto.kt` | `sync_crypto.rs`, `recovery.rs` | **High** (byte-for-byte wire parity!) | **Phase 3** |
| **Tier 4 (Heavy CPU / Future)** | `data/UsageInsightsStore.kt` aggregation, custom ETP/filter-list matcher (when needed beyond uBlock Origin) | `insights.rs`, `filter_engine.rs` | Low–Medium | **Phase 4** |
| **Stays Kotlin/OS** | `ui/**`, `viewmodel/**`, `browser/gecko/**`, `data/PasswordCrypto.kt` (Android Keystore), `data/PasskeyCrypto.kt`, `data/BrowserDatabase.kt` (Room), `autofill/BansifyAutofillService.kt`, `widget/**`, `updater/**`, `ReaderTtsController.kt` | — | N/A | **Never move** |

> **Special rule for `PasskeyWebAuthnProtocol.kt` & `passkey_bridge.js`:** Google Account passkeys are already verified working (`docs/CODE_MAP.md`). Do **not** touch or port them until Tier 1–3 are rock-solid in production and explicitly approved.

---

## 5. Phased Rollout Plan

No big-bang rewrite. Each phase keeps the Android app 100% shippable and falls back cleanly if anything regresses.

### Phase 0 — Architecture Decision & Proof of Toolchain (1–2 days)
- Confirm local + CI prerequisites: `rustup`, Android targets (`aarch64-linux-android`, `armv7-linux-androideabi`, `x86_64-linux-android`), `cargo-ndk`, and Android NDK version aligned with AGP.
- Decide **Kotlin binding generation strategy**: UniFFI (`0.28+` / latest stable) generating Kotlin under `app/build/generated/source/uniffi/` or committed pre-generated wrapper only if CI lacks Rust (prefer building from source in CI once approved).
- **Important CI Gate (`AGENTS.md` §2):** Editing `.github/workflows/*` requires explicit user approval before modifying any workflow file.
- **Exit gate:** Minimal `hello_core()` function compiles for `arm64-v8a` + `x86_64` and passes one JVM/Robolectric unit test.

### Phase 1 — Pilot Pure Modules (Zero Network, Zero Risk)
- Port **tracking-param stripping + URL canonicalization** (`url_tools.rs`) and **Credential CSV codec** (`csv_codec.rs`) first.
- Keep Kotlin API signatures unchanged as thin delegating wrappers (`UrlUtils` calls `bansifyCore.stripTrackingParams(...)`).
- Run **differential parity tests**: feed identical inputs from `UrlUtilsTest` and `CredentialCsvCodecTest` into both old Kotlin logic and Rust output and assert exact equality.
- **Exit gate:** `python3 scripts/check_ai_guardrails.py` passes, matching unit tests pass, APK size delta measured (target `< 1.5 MB` per ABI stripped with `opt-level = "z"`, `lto = true`, `codegen-units = 1`, `panic = "abort"`).

### Phase 2 — Sync Merge Planners & Backend API Client
- Port `SyncCategoryCodecs` + `SyncMergePlanner` (`sync_merge.rs`) first (pure data in → merge plan out, zero I/O).
- Verify exact parity with `SyncMergeTest` (tombstone TTL `30d`, duplicate collapsing, delete-vs-edit conflicts).
- Then port `SyncApiJsonCodec` + `SyncApi` (`sync_api.rs`) using `reqwest` with **`rustls`** (avoid OpenSSL cross-compile headaches).
- Keep Kotlin `SyncEngine.kt` as the thin orchestrator that pulls from Room, passes DTOs to Rust, and applies plans back to Room inside existing transactions.
- **Guardrail:** Rust DTOs and endpoints **must never include browsing history or usage insights** (`AGENTS.md` §9).
- **Exit gate:** `SyncMergeTest`, `SyncErrorHandlingTest`, and Rust `cargo test` all pass; manual smoke test against staging/live sync succeeds with real OAuth token.

### Phase 3 — Portable E2EE Crypto (`SyncCrypto` & `RecoveryKeyCrypto`)
- Implement `e2e1:` and `e2e2:` encryption/decryption in `sync_crypto.rs` with audited RustCrypto crates (`aes-gcm`, `pbkdf2`, `hmac`, `sha2`, `base64`, `zeroize`).
- Zero sensitive plaintext/key buffers with `zeroize` on drop.
- **Critical compatibility gate:** Generate cross-test vectors:
  1. Encrypt in Kotlin → decrypt in Rust (`e2e1:` and `e2e2:` + custom passphrase + empty passphrase + account-bound AAD).
  2. Encrypt in Rust → decrypt in Kotlin.
  3. Confirm tampered AAD / IV / ciphertext fails cleanly without panic.
- Keep `PasswordCrypto.kt` (hardware-backed Android Keystore) in Kotlin only.
- **Exit gate:** 100% vector match in `RecoveryKeyCryptoTest` + new `SyncCryptoParityTest`, benchmark PBKDF2 210k latency on arm64 (expected noticeable speedup over JVM).

### Phase 4 — Optional Heavy Work & Linux Readiness
- Move pure usage-report aggregation or future ETP filter-list matching into `bansify-core` only if profiling shows real benefit.
- Add a minimal Linux crate/binary smoke test (`cargo test --workspace` on `x86_64-unknown-linux-gnu`) proving `bansify-core` builds with zero Android dependencies — ready for any future Linux browser UI (GTK4/Qt/Tauri/Firefox-shell).

---

## 6. Build, Binary Size & CI Checklist

| Item | Plan |
|---|---|
| **Android ABIs** | `arm64-v8a`, `armeabi-v7a` (release/split/AAB) + `x86_64` (debug), matching `app/build.gradle.kts`. |
| **Release Cargo Profile** | `opt-level = "z"`, `lto = "thin"` (or `true`), `codegen-units = 1`, `strip = "symbols"`, `panic = "abort"`. |
| **TLS Stack** | `rustls` (no OpenSSL build/license bloat). |
| **APK Size Budget** | Keep total stripped `libbansify_core.so` ≤ **2.5–3.5 MB** per ABI (re-measure after adding `reqwest`/`rustls`). |
| **Debug/Local Speed** | Optional Gradle flag `-PskipRustBuild=true` or prebuilt dev cache so pure UI/Compose edits stay fast. |
| **CI Workflows (`AGENTS.md` §2)** | Require **explicit user permission** before updating `quality.yml`, `build_apk.yml`, `release.yml`, `build_debug_apks.yml`, or `build_playstore_aab.yml`. |
| **Guardrails** | Later extend `scripts/check_ai_guardrails.py` to check `rust-core/` has no history-sync structs and no hardcoded secrets. |

---

## 7. Non-Negotiable Invariants

1. **Identity stays fixed:** `com.bansify.browser` and OAuth client id `browser` (`AGENTS.md` §3).
2. **History & usage insights never sync:** Zero history/usage endpoints or payloads in `bansify-core` (`AGENTS.md` §9).
3. **Wire compatibility:** `e2e1:`, `e2e2:`, and D1 column formats remain 100% backward-compatible with already-installed Android apps.
4. **No panics across FFI:** Map every Rust error to typed UniFFI error enums (`SyncErrorKind`), never `.unwrap()` on untrusted network/storage input.
5. **Cancellation hygiene:** Kotlin wrappers around Rust calls run on `Dispatchers.IO` and rethrow `CancellationException` / `VirtualMachineError` (`AGENTS.md` §14).
6. **File modularity:** Keep both Rust modules and Kotlin wrappers focused and within `250–500` lines target (`800` hard ceiling, `AGENTS.md` §11).
7. **Backup parity:** Rust code must never write plaintext secrets to files; any new Kotlin cache/store must update both `backup_rules.xml` and `data_extraction_rules.xml`.
8. **AI Studio / Android-only environment note:** Standard AI Studio cloud build containers may not have `cargo-ndk` / Rust toolchains installed; verify toolchain availability before wiring Rust compilation into default `:app:compileDebugKotlin`.

---

## 8. Current Decision & Revisit Trigger

- **No Rust work right now.** We are intentionally keeping the codebase **100% Kotlin/Compose on Android** until:
  1. Android reaches strong active user adoption and retention, **and**
  2. Real-world browser performance, memory stability, and core flows (sync, passkeys, autofill, downloads, extensions) are solid and well-tuned.
- Do **not** add `rust-core/`, `cargo-ndk`, or Rust steps to `.github/workflows/*` until the project explicitly unfreezes this plan.

### When we decide to resume later
1. Approve adding Rust toolchain steps to `.github/workflows/*` (`AGENTS.md` §2).
2. Start with a tiny, safe Phase 0/1 branch: scaffold `rust-core/crates/bansify-core/` with `url_tools.rs` (`stripTrackingParameters`) + golden tests matching `UrlUtilsTest`, without changing Android sync or crypto yet.
3. Benchmark and validate APK size + CI build time on Phase 1 before committing to Phase 2 (`SyncMergePlanner` / `SyncApi`) and Phase 3 (`SyncCrypto`).
