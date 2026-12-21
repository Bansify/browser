# AI Engineering Playbook (Continuous 9.0+ Bar)

Operational guide for any AI coding agent or contributor working in Bansify Browser. Its job is simple: **ship every new feature without breaking an existing one, catch and fix minor issues proactively, escalate serious risks honestly, and keep the codebase above 9.0/10 automatically.**

> Hard rules live in [../AGENTS.md](../AGENTS.md). Feature routing lives in [CODE_MAP.md](CODE_MAP.md). Refactor history and metrics live in [AI_ARCHITECTURE_PLAN.md](AI_ARCHITECTURE_PLAN.md).

## 1. Standard 6-Step Feature & Fix Loop

Every non-trivial task follows this exact loop:

1. **Locate via `CODE_MAP.md`:** Read only the primary files, invariant files, and matching test classes listed for the feature area. Check **Sensitive / High-Risk Files** before editing.
2. **Design small & cohesive:** Keep new or modified Kotlin files in the **250–500 line** sweet spot with one clear job (**800L hard ceiling**). Prefer plain classes / pure helpers over new mutable `object` singletons.
3. **Lock existing behavior before changing core flows:** Run the relevant unit tests (or add a focused regression/contract test) before touching tabs, navigation, autofill, passkeys, sync, ETP, Room schema, or backup rules.
4. **Implement cleanly + auto-fix minor adjacent issues:** Make the requested change, split any file that would breach 800L, and resolve safe minor issues found in the files you touch (see Section 2).
5. **Verify before finishing:** Run `python3 scripts/check_ai_guardrails.py`, compile (`compile_applet` or `./gradlew :app:compileDebugKotlin`), and run matching unit tests (plus full `:app:testDebugUnitTest` when touching shared/core code or completing a refactor).
6. **Sync docs in the same change:** Update `CODE_MAP.md` (if files/tests moved or were added), `AI_ARCHITECTURE_PLAN.md` (if architecture debt changed), `INFRASTRUCTURE.md` (if backend/Cloudflare changed), and `CHANGELOG.md` under `## [Unreleased]`.

## 2. Autonomous Triage: Fix Automatically vs Ask First

Do **not** ask the user for permission on routine engineering quality decisions. Equally, do **not** silently make risky product, security, or infrastructure changes.

| Situation Found While Working | Action | Examples |
|---|---|---|
| **Minor bug or rule violation in touched/adjacent code** | **Fix automatically** and report briefly | Dead/unused imports, unguarded `catch (Throwable)` missing `CancellationException`/`VirtualMachineError`, off-by-one/null-safety bug in edited logic, missing `contentDescription`, stale comment or doc link, missing `testTag` on new interactive control |
| **File-size rule breach (approaching or > 800L, or > 500L growing further)** | **Split automatically** by responsibility | Extract `Dialog`/`Section`/`Card` UI files, engine helper collaborators, or codec/parser utilities — keeping public API and behavior identical |
| **Missing regression test for newly fixed bug or extracted collaborator** | **Add automatically** | Add focused JVM/Robolectric test cases in the matching test suite listed in `CODE_MAP.md` |
| **Small unrelated issue discovered outside the task** | **Fix if 1-to-5 lines & zero behavior risk; otherwise report** | Mention exact file/line, why it matters, and suggested follow-up |
| **Serious bug, security risk, or architecture gap** | **Stop & report clearly** with impact + concrete recommendation | Auth/passkey/Keystore weakness, possible data loss, sync protocol mismatch, potential crash in critical path, missing backup exclusion for a newly noticed secret |
| **Protected / irreversible / product-level change** | **Ask first — never change silently** | Editing `.github/workflows/*`, changing `applicationId`/OAuth client ID, modifying `passkey_bridge.js` outside a passkey task, manual worker deploys, Room schema changes requiring user-data trade-offs, breaking public API/UX behavior, deleting user features |

## 3. Auto-Split Protocol (No Fake Splits)

When a file you create or edit would exceed **800 lines** (or grows past **500 lines** with multiple distinct jobs), split it immediately without waiting for approval:

- **Screens / Composables:** `<Feature>Screen.kt` (shell/layout + callbacks) + `<Feature>Cards.kt` / `<Feature>Sections.kt` / `<Feature>Dialogs.kt`.
- **ViewModel slices:** Keep same package (`com.bansify.browser.viewmodel`), group by single feature domain (tabs, downloads, updates, profiles, passwords).
- **Engine / Sync / Data facades:** Keep the public entry point thin (facade) and extract cohesive single-purpose collaborators into a subpackage (`session/`, `engine/`, `extensions/`).
- **Forbidden anti-patterns:** Never create `FooPart1.kt` / `FooPart2.kt`, `FooMisc.kt`, or helper files that reach into and mutate the same giant shared mutable state bag.
- **Safety rule:** Keep public signatures stable, run compile + matching tests immediately after splitting, and register the new files in `CODE_MAP.md`.

## 4. Zero-Regression Checklist (Never Break Feature B While Fixing Feature A)

Before claiming work is complete, confirm:

- [ ] **Scope stayed minimal:** Unrelated working files (especially `Sensitive / High-Risk Files` in `CODE_MAP.md`) were not casually edited.
- [ ] **Public contracts preserved:** Existing method signatures, Compose callbacks, navigation routes, and persistence keys remain compatible.
- [ ] **Hard invariants intact:** UA normalization (`; wv` / `Version/4.0` stripped), desktop/mobile viewport sync, ETP main-frame bypass, sync history exclusion, explicit Room migrations, and 3-way backup/transfer XML parity.
- [ ] **New errors surfaced, not hidden:** No empty `catch` blocks; `CancellationException` and `VirtualMachineError` always rethrown.
- [ ] **Verified with real commands:** `python3 scripts/check_ai_guardrails.py` passed, build succeeded, and relevant tests passed (never cite unverified numbers).

## 5. Proactive Suggestions & Honest Reporting Format

When you notice a real risk, better design, or follow-up improvement beyond the exact prompt, surface it briefly and concretely:

- **Auto-fixed (minor):** One line noting what you fixed and why.
- **Serious issue / Recommendation (needs user decision):** State **what** (file/area), **impact** (user/security/stability risk), and **recommended option** (shortest safe fix).
- Skip fluff, hype, or theoretical nitpicks that do not meaningfully improve correctness, security, or maintainability.
