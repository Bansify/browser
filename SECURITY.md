<p align="center">
  <img src="https://img.shields.io/badge/🛡️%20SECURITY%20POLICY-BANSIFY%20BROWSER-4B46C8?style=for-the-badge">
  <img src="https://img.shields.io/badge/PRIVATE%20DISCLOSURE-gothwadtech%40gmail.com-C62828?style=for-the-badge">
  <img src="https://img.shields.io/badge/SUPPORTED%20BRANCH-main%20(Latest%20Release)-2E7D32?style=for-the-badge">
</p>

# 🛡️ Security Policy

## Supported Versions

Only the latest build on `main` is supported. Older builds are not patched.

| Version / Branch | Status |
|---|---|
| `main` / Latest Release | ![Supported](https://img.shields.io/badge/Supported-Yes-2E7D32?style=flat-square) |
| Older Releases | ![Unsupported](https://img.shields.io/badge/Supported-Upgrade%20to%20Latest-C62828?style=flat-square) |

## Reporting a Vulnerability

**Do not open a public issue for security vulnerabilities.** Report privately to the maintainer (`gothwadtech@gmail.com`) with:

- What the issue is and which component (`UI`, `GeckoView engine / extensions`, `storage`, `account`)
- Steps to reproduce, or a proof of concept
- The app version, Android version and device
- The impact you believe it has

You can expect an acknowledgement within a few days. Please give time for a fix before any public disclosure. Security researchers who responsibly disclose valid vulnerabilities are credited in our release advisories.

## Scope

<p>
  <img src="https://img.shields.io/badge/In%20Scope-App%20Code%20%E2%80%A2%20Room%20%26%20Vault%20%E2%80%A2%20OAuth%20%E2%80%A2%20WebExtension%20Bridges-2E7D32?style=flat-square">
  <img src="https://img.shields.io/badge/Out%20of%20Scope-Upstream%20GeckoView%20%E2%80%A2%20Rooted%20Device%20Attacks-757575?style=flat-square">
</p>

**In scope:**
- The app's own code (Kotlin, manifest, exported components, intents)
- Storage of browsing data, bookmarks, history and downloads
- The account surface and any tokens it handles
- Unsafe handling of web content (file access, intent URLs, downloads)

**Out of scope:**
- Vulnerabilities inside upstream Mozilla GeckoView itself — report those to Mozilla
- Sites the user visits
- A rooted or otherwise compromised device
- Missing hardening that requires an unlocked bootloader to matter

## Handling Secrets

- No keystore, password, API key or token is ever committed. Signing material lives in GitHub Actions secrets (`RELEASE_KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`).
- `.env` is git-ignored; only `.env.example` is tracked, and it contains placeholders.
- If a secret leaks, rotate it first and treat any artifact signed with it as untrusted.
