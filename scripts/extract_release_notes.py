#!/usr/bin/env python3
"""Extract release notes for GitHub Releases & Pre-releases from CHANGELOG.md.

Resolution order:
1. Optional manual notes passed via --extra-notes (placed first if provided).
2. Exact matching version heading in CHANGELOG.md (e.g. `## [1.0.221]` or `## [v1.0.221]`).
3. Fallback to `## [Unreleased]` so automatic push pre-releases always include
   the curated changelog (which Bansify Browser's in-app ChangelogCatalogFormatter
   renders into categorized Added/Changed/Fixed/Security sections).

Usage:
  python3 scripts/extract_release_notes.py --version 1.0.221 --output RELEASE_NOTES.md [--prerelease] [--extra-notes "..."]
"""

from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path

SECTION_HEADER_RE = re.compile(r"^##\s+\[?([^\]\s]+)\]?(.*)$")


def parse_sections(markdown: str) -> dict[str, str]:
    sections: dict[str, str] = {}
    current_key: str | None = None
    buffer: list[str] = []

    for line in markdown.splitlines():
        match = SECTION_HEADER_RE.match(line.strip())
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


def extract_notes(
    changelog_text: str,
    version: str,
    extra_notes: str = "",
    prerelease: bool = False,
) -> str:
    clean_version = version.lstrip("v").strip()
    tag = f"v{clean_version}" if clean_version else version.strip()
    sections = parse_sections(changelog_text)

    body_parts: list[str] = []
    if extra_notes.strip():
        body_parts.append(extra_notes.strip())

    matched_section = (
        sections.get(clean_version)
        or sections.get(tag)
        or sections.get(version.strip())
        or ""
    )

    source_label = ""
    if matched_section:
        source_label = f"### Release Notes — {tag}"
        chosen = matched_section
    else:
        unreleased = sections.get("Unreleased", "")
        if unreleased:
            source_label = f"### Changes included in {tag} (from CHANGELOG `[Unreleased]`)"
            chosen = unreleased
        else:
            chosen = ""

    if prerelease:
        body_parts.append(
            f"> **Pre-release `{tag}`** — Automated build from `main` "
            "(signed per-ABI APKs: `arm64-v8a` & `armeabi-v7a` + `.sha256` checksums). "
            "Test on real devices before promoting to stable."
        )

    if chosen:
        if not extra_notes.strip():
            body_parts.append(f"{source_label}\n\n{chosen}")
        elif matched_section:
            body_parts.append(f"{source_label}\n\n{chosen}")
    elif not extra_notes.strip():
        body_parts.append(f"Automated release `{tag}`.")

    result = "\n\n".join(body_parts).strip() + "\n"
    max_chars = 100_000
    if len(result) > max_chars:
        suffix = "\n\n…\n\n_Full changelog truncated — see `CHANGELOG.md` in the repository._\n"
        result = result[: max_chars - len(suffix)].rstrip() + suffix
    return result


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Extract release notes from CHANGELOG.md")
    parser.add_argument("--changelog", default="CHANGELOG.md", help="Path to CHANGELOG.md")
    parser.add_argument("--version", required=True, help="Release version (e.g. 1.0.221 or v1.0.221)")
    parser.add_argument("--output", required=True, help="Output Markdown file path")
    parser.add_argument("--extra-notes", default="", help="Optional manual notes to prepend")
    parser.add_argument("--prerelease", action="store_true", help="Include pre-release banner")
    args = parser.parse_args(argv)

    changelog_path = Path(args.changelog)
    changelog_text = changelog_path.read_text(encoding="utf-8") if changelog_path.exists() else ""

    output_text = extract_notes(
        changelog_text=changelog_text,
        version=args.version,
        extra_notes=args.extra_notes,
        prerelease=args.prerelease,
    )

    out_path = Path(args.output)
    out_path.parent.mkdir(parents=True, exist_ok=True)
    out_path.write_text(output_text, encoding="utf-8")
    print(f"Wrote release notes ({len(output_text)} bytes) to {out_path}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
