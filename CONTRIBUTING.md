<p align="center">
  <img src="docs/assets/badges/community-contribute-banner.svg" alt="Contribute to Bansify Browser" width="100%">
</p>

<p align="center">
  <a href="https://github.com/Bansify/browser/issues/new">
    <img src="docs/assets/badges/badge-report-bug.svg" alt="Report a Bug" height="46">
  </a>
  &nbsp;
  <a href="https://github.com/Bansify/browser/issues/new">
    <img src="docs/assets/badges/badge-request-feature.svg" alt="Request a Feature" height="46">
  </a>
  &nbsp;
  <a href="https://github.com/Bansify/browser/stargazers">
    <img src="docs/assets/badges/trending-repo-9.svg" alt="#9 Repo of the Day" height="46">
  </a>
</p>

# 🤝 Contributing to Bansify Browser

Bansify Browser is **free and open for everyone to contribute** — whether you are a **Kotlin/Compose developer**, a **QA tester**, or a **user suggesting new features and UX improvements**.

<p>
  <img src="https://img.shields.io/badge/💡%20Feature%20Requesters-Credited%20by%20Name%20in%20Releases-5E35B1?style=for-the-badge">
  <img src="https://img.shields.io/badge/🧪%20Developers%20%26%20Testers-Recognized%20in%20Contributors-00897B?style=for-the-badge">
</p>

---

## 🌟 How You Are Recognized

- **Feature Ideas & UX Suggestions:** Open an issue describing your idea! When your suggested feature is implemented, **your name/handle is credited in the feature announcement and release notes**.
- **Bug Reports & Testing:** Found a crash, layout glitch or edge case? Report it in [GitHub Issues](https://github.com/Bansify/browser/issues/new). Active testers and bug hunters are recognized as community contributors.
- **Code Pull Requests:** Pick an open issue or propose an improvement and submit a PR!

---

## 🚀 Before You Start

- Read [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) so a change lands in the right layer.
- Build once locally: `./gradlew :app:assembleDebug` (see [docs/BUILD.md](docs/BUILD.md)).
- For anything larger than a bug fix, open an issue first and describe the change.

## 🛡️ Ground Rules

1. **Do not edit `.github/workflows/**`.** Workflow files are maintainer-owned. If a change needs one, open an issue with the exact diff you want.
2. **English only** — code, comments, UI strings, docs and commit messages.
3. **No secrets in the repository** — no keystores, passwords, API keys or tokens. Refer to a secret by name.
4. **Keep the package id** `com.bansify.browser` and the `namespace` in step with it.
5. **One concern per pull request.** A refactor and a feature in one PR cannot be reviewed.

## 🌿 Branches and Commits

```text
main                     always buildable
feat/<short-name>        new behaviour
fix/<short-name>         bug fix
docs/<short-name>        documentation only
```

Commit messages use the imperative mood and a scope where it helps:

```text
feat(tabs): keep the active tab after closing the last incognito tab
fix(downloads): resume the queue after a network drop
docs: add the releasing checklist
```

## ✅ Pull Request Checklist

- [ ] `./gradlew :app:assembleDebug` succeeds
- [ ] `./gradlew :app:testDebugUnitTest` passes
- [ ] new behaviour has a test, or the PR says why it cannot be tested
- [ ] user-visible strings are in `strings.xml`
- [ ] docs updated in the same PR (`docs/`, `CHANGELOG.md`)
- [ ] screenshots or a screen recording for any UI change
- [ ] no workflow, keystore or secret changes

## 🔍 Code Review

Reviewers look for: correct layer (UI vs ViewModel vs data), lifecycle-safe state, no `!!`, no swallowed exceptions, string resources, and a test that would fail if the bug came back. Style details are in [docs/CODE_STYLE.md](docs/CODE_STYLE.md).

## 🐞 Reporting Bugs

Include: app version (`Settings → About` or the APK name), Android version and device, steps to reproduce, expected vs actual, and logcat lines around the failure. A screenshot of a broken page is worth more than a paragraph.
