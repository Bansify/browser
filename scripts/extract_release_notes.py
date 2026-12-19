#!/usr/bin/env python3
"""Generate clean, UI-friendly GitHub Release / Pre-release notes from CHANGELOG.md & Git.

Designed to match Bansify Browser's in-app `ChangelogCatalogFormatter.kt` (pastel pills
for `### Highlights`, `### Added`, `### Changed`, `### Fixed`, `### Security`, `### Removed`,
nested bullets, inline `**bold**` / `` `code` ``, callout banners `> ...`, and clickable
`**Full Changelog**: https://...` footer link). No raw Markdown tables are emitted.

Resolution order (so pushes never repeat old changelogs or ship empty notes):
1. Optional manual notes passed via `--extra-notes` (prepended if provided).
2. Exact matching version heading in `CHANGELOG.md` (e.g. `## [1.0.221]` or `## [v1.0.221]`).
3. If `--prev-tag` is supplied and `CHANGELOG.md` changed since `--prev-tag`:
   extract ONLY the newly added bullets inside `## [Unreleased]` via `git diff`,
   preserving each bullet's parent `### Category` heading!
4. Otherwise, if `--prev-tag` is supplied and `CHANGELOG.md` was NOT updated:
   categorize git commits in `<prev-tag>..HEAD` into `### Added` / `### Fixed` /
   `### Security` / `### Changed`.
5. Otherwise, fall back to the full `## [Unreleased]` section in `CHANGELOG.md`.
"""

from __future__ import annotations

import argparse
import re
import subprocess
import sys
from pathlib import Path

VERSION_HEADER_RE = re.compile(r"^##\s+\[?([^\]\s]+)\]?(.*)$")
SUBSECTION_HEADER_RE = re.compile(r"^###\s+(.+)$")
HUNK_RE = re.compile(r"^@@\s+-\d+(?:,\d+)?\s+\+(\d+)(?:,\d+)?\s+@@")

CATEGORY_ORDER = ["Highlights", "Added", "Changed", "Fixed", "Security", "Removed"]


def _run_git(args: list[str]) -> str | None:
    try:
        proc = subprocess.run(
            ["git", *args],
            capture_output=True,
            text=True,
            encoding="utf-8",
            check=False,
        )
        if proc.returncode != 0:
            return None
        return proc.stdout
    except OSError:
        return None


def parse_version_sections(markdown: str) -> dict[str, str]:
    sections: dict[str, str] = {}
    current_key: str | None = None
    buffer: list[str] = []

    for line in markdown.splitlines():
        match = VERSION_HEADER_RE.match(line.strip())
        if match:
            if current_key is not None:
                sections[current_key] = "\n".join(buffer).strip()
            current_key = match.group(1).strip()
            buffer = []
        elif current_key is not None:
            buffer.append(line)

    if current_key is not None:
        sections[current_key] = "\n".join(buffer).strip()

    return sections


def _find_unreleased_bounds(lines: list[str]) -> tuple[int, int] | None:
    """Return 1-indexed (start_line, end_line_inclusive) of ## [Unreleased] body."""
    start: int | None = None
    for idx, raw in enumerate(lines, start=1):
        match = VERSION_HEADER_RE.match(raw.strip())
        if match:
            key = match.group(1).strip().lower()
            if start is not None:
                return (start, idx - 1)
            if key == "unreleased":
                start = idx + 1
    if start is not None:
        return (start, len(lines))
    return None


def _heading_context_for_line(lines: list[str], line_no: int, min_line: int) -> str:
    for i in range(min(line_no, len(lines)) - 1, max(min_line - 2, -1), -1):
        m = SUBSECTION_HEADER_RE.match(lines[i].strip())
        if m:
            return m.group(1).strip()
    return "Highlights"


def extract_unreleased_delta_from_diff(
    changelog_text: str,
    diff_text: str,
) -> str:
    """Parse `git diff -U0 <prev>..HEAD -- CHANGELOG.md` and keep only added lines in [Unreleased]."""
    lines = changelog_text.splitlines()
    bounds = _find_unreleased_bounds(lines)
    if bounds is None:
        return ""
    u_start, u_end = bounds

    grouped: dict[str, list[str]] = {}
    new_line_no = 0
    in_hunk = False
    current_category = "Highlights"

    for raw in diff_text.splitlines():
        if raw.startswith("@@"):
            m = HUNK_RE.match(raw)
            if m:
                new_line_no = int(m.group(1))
                in_hunk = True
                current_category = _heading_context_for_line(lines, new_line_no, u_start)
            continue
        if not in_hunk:
            continue
        if raw.startswith("+++") or raw.startswith("---"):
            continue
        if raw.startswith("+"):
            content = raw[1:]
            if u_start <= new_line_no <= u_end:
                stripped = content.strip()
                sub = SUBSECTION_HEADER_RE.match(stripped)
                if sub:
                    current_category = sub.group(1).strip()
                elif stripped and not VERSION_HEADER_RE.match(stripped):
                    bucket = grouped.setdefault(current_category, [])
                    bucket.append(content.rstrip())
            new_line_no += 1
        elif raw.startswith("-"):
            continue
        else:
            new_line_no += 1

    # Drop headings that have zero bullet/content lines
    ordered_parts: list[str] = []
    seen: set[str] = set()
    for cat in CATEGORY_ORDER + list(grouped.keys()):
        if cat in seen or cat not in grouped:
            continue
        seen.add(cat)
        body = "\n".join(grouped[cat]).strip()
        if body:
            ordered_parts.append(f"### {cat}\n{body}")

    return "\n\n".join(ordered_parts).strip()


def _classify_commit(subject: str) -> str:
    low = subject.lower()
    if re.match(r"^(feat|add)(\([^)]*\))?!?:", low):
        return "Added"
    if re.match(r"^(fix|bug|hotfix|patch)(\([^)]*\))?!?:", low):
        return "Fixed"
    if re.match(r"^(sec|security)(\([^)]*\))?!?:", low):
        return "Security"
    if re.match(r"^(remove|drop|deprecate)(\([^)]*\))?!?:", low):
        return "Removed"
    return "Changed"


def _clean_commit_subject(subject: str) -> str:
    cleaned = re.sub(
        r"^(feat|fix|bug|hotfix|patch|sec|security|perf|refactor|chore|docs|style|test|build|ci|remove|drop)(\([^)]*\))?!?:\s*",
        "",
        subject.strip(),
        flags=re.IGNORECASE,
    )
    return cleaned[0].upper() + cleaned[1:] if cleaned else subject.strip()


def extract_notes_from_git_log(prev_tag: str, limit: int = 30) -> str:
    log_out = _run_git(["log", f"{prev_tag}..HEAD", "--no-merges", f"-n{limit}", "--pretty=format:%s"])
    if not log_out:
        return ""
    grouped: dict[str, list[str]] = {}
    for line in log_out.splitlines():
        subj = line.strip()
        if not subj:
            continue
        # Skip noisy CI/merge/release-only bumps
        if re.match(r"^(chore\(release\)|release\b|bump version)", subj, re.IGNORECASE):
            continue
        cat = _classify_commit(subj)
        grouped.setdefault(cat, []).append(f"- {_clean_commit_subject(subj)}")

    parts: list[str] = []
    for cat in CATEGORY_ORDER:
        items = grouped.get(cat)
        if items:
            parts.append(f"### {cat}\n" + "\n".join(items))
    return "\n\n".join(parts).strip()


def extract_notes(
    changelog_text: str,
    version: str,
    extra_notes: str = "",
    prerelease: bool = False,
    prev_tag: str = "",
    repo: str = "",
    changelog_diff: str | None = None,
    git_log_fallback: str = "",
) -> str:
    clean_version = version.lstrip("v").strip()
    tag = f"v{clean_version}" if clean_version else version.strip()
    sections = parse_version_sections(changelog_text)

    body_parts: list[str] = []
    if prerelease:
        body_parts.append(
            f"> **Pre-release `{tag}`** — Automated build from `main` "
            "(`arm64-v8a` & `armeabi-v7a` APKs + `.sha256` checksums). "
            "Verify on a real device before promoting to stable."
        )

    if extra_notes.strip():
        body_parts.append(extra_notes.strip())

    matched_section = (
        sections.get(clean_version)
        or sections.get(tag)
        or sections.get(version.strip())
        or ""
    )

    chosen = ""
    if matched_section:
        chosen = matched_section
    elif not extra_notes.strip():
        # Prefer per-release delta when a previous tag is known so repeated pushes
        # never copy stale bullets from earlier releases.
        if prev_tag and changelog_diff is not None:
            if changelog_diff.strip():
                chosen = extract_unreleased_delta_from_diff(changelog_text, changelog_diff)
            if not chosen and git_log_fallback.strip():
                chosen = git_log_fallback.strip()
        if not chosen and not prev_tag:
            chosen = sections.get("Unreleased", "").strip()
        if not chosen and git_log_fallback.strip():
            chosen = git_log_fallback.strip()
        if not chosen:
            chosen = sections.get("Unreleased", "").strip()

    if chosen:
        body_parts.append(chosen)
    elif not extra_notes.strip():
        body_parts.append(
            "### Highlights\n- Stability refinements, security updates, and browsing improvements."
        )

    if prev_tag and repo:
        body_parts.append(
            f"**Full Changelog**: https://github.com/{repo}/compare/{prev_tag}...{tag}"
        )

    result = "\n\n".join(body_parts).strip() + "\n"
    max_chars = 100_000
    if len(result) > max_chars:
        suffix = "\n\n…\n\n_Full changelog truncated — see `CHANGELOG.md` in the repository._\n"
        result = result[: max_chars - len(suffix)].rstrip() + suffix
    return result


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Extract UI-friendly release notes from CHANGELOG.md & Git")
    parser.add_argument("--changelog", default="CHANGELOG.md", help="Path to CHANGELOG.md")
    parser.add_argument("--version", required=True, help="Release version (e.g. 1.0.221 or v1.0.221)")
    parser.add_argument("--output", required=True, help="Output Markdown file path")
    parser.add_argument("--extra-notes", default="", help="Optional manual notes to prepend")
    parser.add_argument("--prerelease", action="store_true", help="Include pre-release callout banner")
    parser.add_argument("--prev-tag", default="", help="Previous git tag for delta extraction & compare URL")
    parser.add_argument("--repo", default="", help="GitHub repository slug (e.g. Bansify/browser)")
    args = parser.parse_args(argv)

    changelog_path = Path(args.changelog)
    changelog_text = changelog_path.read_text(encoding="utf-8") if changelog_path.exists() else ""

    prev_tag = args.prev_tag.strip()
    changelog_diff: str | None = None
    git_log_fallback = ""
    if prev_tag:
        changelog_diff = _run_git(["diff", "-U0", f"{prev_tag}..HEAD", "--", str(changelog_path)])
        git_log_fallback = extract_notes_from_git_log(prev_tag)

    output_text = extract_notes(
        changelog_text=changelog_text,
        version=args.version,
        extra_notes=args.extra_notes,
        prerelease=args.prerelease,
        prev_tag=prev_tag,
        repo=args.repo.strip(),
        changelog_diff=changelog_diff,
        git_log_fallback=git_log_fallback,
    )

    out_path = Path(args.output)
    out_path.parent.mkdir(parents=True, exist_ok=True)
    out_path.write_text(output_text, encoding="utf-8")
    print(f"Wrote release notes ({len(output_text)} bytes) to {out_path}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
