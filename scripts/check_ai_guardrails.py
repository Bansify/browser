#!/usr/bin/env python3
"""Standalone AI & architecture guardrail verifier for Bansify Browser.

Runs in < 5 seconds using Python 3 stdlib only. Exits 0 on PASS, 1 on FAIL.
Enforces AGENTS.md rules and Phase 5 drift-prevention invariants:
  1. Kotlin file-size ceiling (fail > 800 lines, summarize > 500 lines)
  2. Coroutine CancellationException & VirtualMachineError safety on catch(Throwable)
  3. Room DB migration safety (no fallbackToDestructiveMigration; explicit chain 1..version)
  4. Sync history privacy (no history references in sync/**)
  5. Backup & device-transfer privacy parity (XML parity + every SP/DataStore accounted for)
  6. Bot-verification UA normalization, desktop/mobile viewport mapping & ETP main-frame guard
"""

from __future__ import annotations

import pathlib
import re
import sys
import time
import xml.etree.ElementTree as ET

REPO_ROOT = pathlib.Path(__file__).resolve().parent.parent
JAVA_ROOT = REPO_ROOT / "app" / "src" / "main" / "java"
SYNC_ROOT = JAVA_ROOT / "com" / "bansify" / "browser" / "sync"
BACKUP_RULES = REPO_ROOT / "app" / "src" / "main" / "res" / "xml" / "backup_rules.xml"
DATA_EXTRACTION_RULES = REPO_ROOT / "app" / "src" / "main" / "res" / "xml" / "data_extraction_rules.xml"
BROWSER_DB = JAVA_ROOT / "com" / "bansify" / "browser" / "data" / "BrowserDatabase.kt"
USER_AGENT_UTILS = JAVA_ROOT / "com" / "bansify" / "browser" / "browser" / "UserAgentUtils.kt"
SESSION_SETTINGS_MAPPER = JAVA_ROOT / "com" / "bansify" / "browser" / "browser" / "gecko" / "GeckoSessionSettingsMapper.kt"
GECKO_ENGINE_CONTROLLER = JAVA_ROOT / "com" / "bansify" / "browser" / "browser" / "GeckoEngineController.kt"

HARD_LINE_LIMIT = 800
SOFT_LINE_LIMIT = 500

# Verified intentional catch(Throwable) allowlist (repo-relative posix path -> required guard note).
CATCH_THROWABLE_ALLOWLIST: dict[str, tuple[str, str]] = {
    "app/src/main/java/com/bansify/browser/browser/BansifyCrashGuardian.kt": (
        "previousHandler?.uncaughtException",
        "global last-resort uncaught exception handler forwarding to previousHandler",
    ),
    "app/src/main/java/com/bansify/browser/browser/gecko/GeckoActivityDelegateBridge.kt": (
        "VirtualMachineError",
        "synchronous GeckoResult bridge: rethrows VirtualMachineError, forwards CancellationException as CANCELLED",
    ),
    "app/src/main/java/com/bansify/browser/browser/gecko/GeckoRuntimeProvider.kt": (
        "VirtualMachineError",
        "synchronous runtime shutdown cleanup: rethrows VirtualMachineError while clearing held runtime reference",
    ),
}

# Documented non-sensitive preferences/caches intentionally eligible for backup/transfer.
INTENTIONAL_BACKUP_ALLOWLIST: dict[str, str] = {
    "bansify_browser_settings": "user UI preferences (DataStore, non-secret)",
    "bansify_updater": "app updater preferences (DataStore, non-secret)",
    "bansify_github_community_cache_v2": "public GitHub leaderboard cache (SharedPreferences, non-secret)",
}


def rel_path(path: pathlib.Path) -> str:
    return path.relative_to(REPO_ROOT).as_posix()


_KOTLIN_TOKEN_RE = re.compile(
    r'("""[\s\S]*?"""|"(?:\\.|[^"\\])*"|//[^\n]*|/\*[\s\S]*?\*/)'
)


def strip_kotlin_comments(text: str) -> str:
    """Remove // line comments and /* */ block comments while preserving line count."""
    def _replace(match: re.Match[str]) -> str:
        tok = match.group(0)
        if tok.startswith("//"):
            return ""
        if tok.startswith("/*"):
            return "\n" * tok.count("\n")
        return tok

    return _KOTLIN_TOKEN_RE.sub(_replace, text)


def check_file_sizes(kt_files: list[pathlib.Path]) -> tuple[list[str], str]:
    failures: list[str] = []
    over_soft: list[tuple[int, str]] = []
    max_lines = 0
    max_file = ""
    for path in kt_files:
        line_count = len(path.read_text(encoding="utf-8").splitlines())
        rp = rel_path(path)
        if line_count > max_lines:
            max_lines = line_count
            max_file = rp
        if line_count > HARD_LINE_LIMIT:
            failures.append(f"  - {rp}: {line_count} lines (hard ceiling {HARD_LINE_LIMIT})")
        elif line_count > SOFT_LINE_LIMIT:
            over_soft.append((line_count, rp))
    summary = (
        f"files={len(kt_files)}, over_800={len(failures)}, "
        f"over_500={len(over_soft)}, max={max_lines}L ({max_file})"
    )
    return failures, summary


def _extract_brace_block(lines: list[str], start_idx: int, start_col: int = 0) -> str:
    depth = 0
    started = False
    collected: list[str] = []
    for offset, line in enumerate(lines[start_idx : min(len(lines), start_idx + 40)]):
        segment = line[start_col:] if offset == 0 else line
        collected.append(segment)
        for ch in segment:
            if ch == "{":
                depth += 1
                started = True
            elif ch == "}":
                depth -= 1
                if started and depth == 0:
                    return "\n".join(collected)
    return "\n".join(collected)


def _unconditionally_rethrows(block: str, var_name: str) -> bool:
    if var_name == "_":
        return False
    # True if block contains a plain `throw <var>` (either directly or in an `else { throw <var> }` fallback).
    return bool(re.search(rf"^\s*throw\s+{re.escape(var_name)}\b", block, re.MULTILINE))


def check_catch_throwable(kt_files: list[pathlib.Path]) -> tuple[list[str], str]:
    failures: list[str] = []
    total_catches = 0
    allowlisted_hits = 0
    catch_re = re.compile(r"\bcatch\s*\(\s*([A-Za-z_][A-Za-z0-9_]*)\s*:\s*Throwable\s*\)")

    for path in kt_files:
        raw = path.read_text(encoding="utf-8")
        cleaned = strip_kotlin_comments(raw)
        lines = cleaned.splitlines()
        rp = rel_path(path)
        for idx, line in enumerate(lines):
            m = catch_re.search(line)
            if not m:
                continue
            total_catches += 1
            var_name = m.group(1)
            before = "\n".join(lines[max(0, idx - 14) : idx])
            block = _extract_brace_block(lines, idx, m.start())
            # Treat adjacent `catch (ce: CancellationException) { ... throw ce }` as guarding cancellation.
            has_preceding_cancel = bool(
                re.search(r"\bcatch\s*\(\s*[A-Za-z_][A-Za-z0-9_]*\s*:\s*CancellationException\s*\)", before)
            )
            has_cancel = has_preceding_cancel or "CancellationException" in block
            has_vm = "VirtualMachineError" in block
            if (has_cancel and has_vm) or _unconditionally_rethrows(block, var_name):
                continue
            allow = CATCH_THROWABLE_ALLOWLIST.get(rp)
            if allow and allow[0] in block:
                allowlisted_hits += 1
                continue
            missing = []
            if not has_cancel:
                missing.append("CancellationException")
            if not has_vm:
                missing.append("VirtualMachineError")
            failures.append(f"  - {rp}:{idx + 1}: missing guard for {', '.join(missing)}")

    summary = f"total={total_catches}, allowlisted={allowlisted_hits}, unguarded={len(failures)}"
    return failures, summary


def check_room_migrations(kt_files: list[pathlib.Path]) -> tuple[list[str], str]:
    failures: list[str] = []
    for path in kt_files:
        cleaned = strip_kotlin_comments(path.read_text(encoding="utf-8"))
        for idx, line in enumerate(cleaned.splitlines(), start=1):
            if "fallbackToDestructiveMigration" in line:
                failures.append(f"  - {rel_path(path)}:{idx}: forbidden fallbackToDestructiveMigration")

    if not BROWSER_DB.exists():
        failures.append(f"  - Missing {rel_path(BROWSER_DB)}")
        return failures, "database=missing"

    db_text = strip_kotlin_comments(BROWSER_DB.read_text(encoding="utf-8"))
    ver_match = re.search(r"\bversion\s*=\s*(\d+)", db_text)
    if not ver_match:
        failures.append("  - BrowserDatabase.kt: could not parse @Database version")
        return failures, "version=unknown"

    version = int(ver_match.group(1))
    add_mig_match = re.search(r"\.addMigrations\s*\((.*?)\)", db_text, re.DOTALL)
    add_mig_block = add_mig_match.group(1) if add_mig_match else ""
    missing_defs: list[str] = []
    missing_regs: list[str] = []
    for v in range(1, version):
        sym = f"MIGRATION_{v}_{v + 1}"
        if not re.search(rf"\bval\s+{sym}\b", db_text):
            missing_defs.append(sym)
        if not re.search(rf"\b{sym}\b", add_mig_block):
            missing_regs.append(sym)
    if missing_defs:
        failures.append(f"  - BrowserDatabase.kt: missing migration defs: {', '.join(missing_defs)}")
    if missing_regs:
        failures.append(f"  - BrowserDatabase.kt: unregistered migrations in addMigrations(): {', '.join(missing_regs)}")

    summary = f"version={version}, chain=1..{version}, issues={len(failures)}"
    return failures, summary


def check_sync_history_privacy() -> tuple[list[str], str]:
    failures: list[str] = []
    if not SYNC_ROOT.exists():
        failures.append(f"  - Missing sync directory: {rel_path(SYNC_ROOT)}")
        return failures, "sync_files=0"

    sync_files = sorted(SYNC_ROOT.rglob("*.kt"))
    forbidden = re.compile(r'\b(historyDao|getHistory|observeHistory|HistoryEntity)\b|"history"')
    for path in sync_files:
        cleaned = strip_kotlin_comments(path.read_text(encoding="utf-8"))
        for idx, line in enumerate(cleaned.splitlines(), start=1):
            m = forbidden.search(line)
            if m:
                failures.append(f"  - {rel_path(path)}:{idx}: forbidden sync history reference '{m.group(0)}'")

    summary = f"sync_files={len(sync_files)}, violations={len(failures)}"
    return failures, summary


def parse_xml_excludes(element: ET.Element) -> set[tuple[str, str]]:
    return {
        (child.attrib.get("domain", ""), child.attrib.get("path", ""))
        for child in element.findall("exclude")
    }


def check_backup_privacy(kt_files: list[pathlib.Path]) -> tuple[list[str], str]:
    failures: list[str] = []
    if not BACKUP_RULES.exists() or not DATA_EXTRACTION_RULES.exists():
        failures.append("  - Missing backup_rules.xml or data_extraction_rules.xml")
        return failures, "xml=missing"

    backup_root = ET.parse(BACKUP_RULES).getroot()
    extract_root = ET.parse(DATA_EXTRACTION_RULES).getroot()
    cloud_el = extract_root.find("cloud-backup")
    transfer_el = extract_root.find("device-transfer")
    if cloud_el is None or transfer_el is None:
        failures.append("  - data_extraction_rules.xml missing <cloud-backup> or <device-transfer>")
        return failures, "xml=incomplete"

    backup_set = parse_xml_excludes(backup_root)
    cloud_set = parse_xml_excludes(cloud_el)
    transfer_set = parse_xml_excludes(transfer_el)

    if backup_set != cloud_set:
        diff_a = sorted(backup_set - cloud_set)
        diff_b = sorted(cloud_set - backup_set)
        failures.append(f"  - backup_rules.xml != cloud-backup (only_backup={diff_a}, only_cloud={diff_b})")
    if cloud_set != transfer_set:
        diff_a = sorted(cloud_set - transfer_set)
        diff_b = sorted(transfer_set - cloud_set)
        failures.append(f"  - cloud-backup != device-transfer (only_cloud={diff_a}, only_transfer={diff_b})")

    excluded_sp = {
        path[:-4] if path.endswith(".xml") else path
        for domain, path in backup_set
        if domain == "sharedpref"
    }
    excluded_ds = {
        path.removeprefix("datastore/").removesuffix(".preferences_pb")
        for domain, path in backup_set
        if domain == "file" and path.startswith("datastore/")
    }

    # Resolve string const/val definitions per file (and a simple global fallback for cross-file consts).
    const_re = re.compile(r'\b(?:const\s+)?val\s+([A-Za-z_][A-Za-z0-9_]*)\s*(?::\s*String)?\s*=\s*"([^"]+)"')
    global_consts: dict[str, str] = {}
    file_texts: dict[pathlib.Path, str] = {}
    for path in kt_files:
        cleaned = strip_kotlin_comments(path.read_text(encoding="utf-8"))
        file_texts[path] = cleaned
        for name, val in const_re.findall(cleaned):
            global_consts.setdefault(name, val)

    sp_call_re = re.compile(r'\bgetSharedPreferences\s*\(\s*(?:"([^"]+)"|([A-Za-z_][A-Za-z0-9_.]*))')
    ds_call_re = re.compile(r'\bpreferencesDataStore\s*\(\s*(?:name\s*=\s*)?(?:"([^"]+)"|([A-Za-z_][A-Za-z0-9_.]*))')

    discovered_sp: dict[str, str] = {}
    discovered_ds: dict[str, str] = {}
    unresolved: list[str] = []

    for path, cleaned in file_texts.items():
        local_consts = dict(const_re.findall(cleaned))
        rp = rel_path(path)
        for lit, ident in sp_call_re.findall(cleaned):
            if lit:
                discovered_sp.setdefault(lit, rp)
            elif ident:
                base = ident.split(".")[-1]
                resolved = local_consts.get(base) or global_consts.get(base)
                if resolved:
                    discovered_sp.setdefault(resolved, rp)
                elif base not in {"name", "prefsName", "storeName"}:
                    unresolved.append(f"  - {rp}: unresolved getSharedPreferences({ident})")
        for lit, ident in ds_call_re.findall(cleaned):
            if lit:
                discovered_ds.setdefault(lit, rp)
            elif ident:
                base = ident.split(".")[-1]
                resolved = local_consts.get(base) or global_consts.get(base)
                if resolved:
                    discovered_ds.setdefault(resolved, rp)
                elif base not in {"name", "storeName"}:
                    unresolved.append(f"  - {rp}: unresolved preferencesDataStore({ident})")

    failures.extend(unresolved)

    for store, owner in sorted(discovered_sp.items()):
        if store not in excluded_sp and store not in INTENTIONAL_BACKUP_ALLOWLIST:
            failures.append(f"  - Unclassified SharedPreferences '{store}' ({owner}): exclude in backup XML or allowlist")
    for store, owner in sorted(discovered_ds.items()):
        if store not in excluded_ds and store not in INTENTIONAL_BACKUP_ALLOWLIST:
            failures.append(f"  - Unclassified DataStore '{store}' ({owner}): exclude in backup XML or allowlist")

    summary = (
        f"xml_excludes={len(backup_set)}, sp={len(discovered_sp)}, "
        f"ds={len(discovered_ds)}, allowlisted={len(INTENTIONAL_BACKUP_ALLOWLIST)}, issues={len(failures)}"
    )
    return failures, summary


def check_ua_and_etp_invariants() -> tuple[list[str], str]:
    failures: list[str] = []
    checks = [
        (USER_AGENT_UTILS, ["; wv", "Version/4.0", "fun normalize("], "UserAgentUtils"),
        (
            SESSION_SETTINGS_MAPPER,
            [
                "USER_AGENT_MODE_DESKTOP",
                "USER_AGENT_MODE_MOBILE",
                "VIEWPORT_MODE_DESKTOP",
                "VIEWPORT_MODE_MOBILE",
            ],
            "GeckoSessionSettingsMapper",
        ),
        (
            GECKO_ENGINE_CONTROLLER,
            ["if (isMainFrame || level == GeckoEtpLevel.OFF) return false"],
            "GeckoEngineController",
        ),
    ]
    checked = 0
    for path, tokens, label in checks:
        if not path.exists():
            failures.append(f"  - Missing {rel_path(path)}")
            continue
        cleaned = strip_kotlin_comments(path.read_text(encoding="utf-8"))
        for token in tokens:
            checked += 1
            if token not in cleaned:
                failures.append(f"  - {label}: missing required invariant token `{token}`")

    summary = f"tokens_checked={checked}, issues={len(failures)}"
    return failures, summary


def collect_health_metrics(kt_files: list[pathlib.Path]) -> str:
    total_lines = 0
    over_700 = 0
    fq_in_body = 0
    run_catching = 0
    str_re = re.compile(r'"(?:\\.|[^"\\])*"')
    fq_re = re.compile(r"\bcom\.bansify\.browser\.")
    rc_re = re.compile(r"\brunCatching\b")
    for path in kt_files:
        raw = path.read_text(encoding="utf-8")
        cleaned = strip_kotlin_comments(raw)
        lines = cleaned.splitlines()
        total_lines += len(raw.splitlines())
        if len(raw.splitlines()) > 700:
            over_700 += 1
        body = "\n".join(line for line in lines if not line.startswith(("package ", "import ")))
        fq_in_body += len(fq_re.findall(str_re.sub("", body)))
        run_catching += len(rc_re.findall(body))
    avg_lines = total_lines / max(1, len(kt_files))
    return (
        f"avg_lines={avg_lines:.0f}, over_700={over_700}, "
        f"inline_fqn={fq_in_body}, runCatching={run_catching}"
    )


def main() -> int:
    start = time.perf_counter()
    if not JAVA_ROOT.exists():
        print(f"FAIL: source root not found: {JAVA_ROOT}")
        return 1

    kt_files = sorted(JAVA_ROOT.rglob("*.kt"))
    results = [
        ("1. File sizes", *check_file_sizes(kt_files)),
        ("2. catch(Throwable) safety", *check_catch_throwable(kt_files)),
        ("3. Room migrations", *check_room_migrations(kt_files)),
        ("4. Sync history privacy", *check_sync_history_privacy()),
        ("5. Backup/transfer privacy", *check_backup_privacy(kt_files)),
        ("6. UA & ETP invariants", *check_ua_and_etp_invariants()),
    ]

    all_failed = False
    for name, failures, summary in results:
        status = "FAIL" if failures else "PASS"
        print(f"[{status}] {name}: {summary}")
        if failures:
            all_failed = True
            for line in failures:
                print(line)

    print(f"[INFO] 7. Code health metrics: {collect_health_metrics(kt_files)}")

    elapsed = time.perf_counter() - start
    verdict = "FAIL" if all_failed else "PASS"
    print(f"AI guardrails {verdict} in {elapsed:.2f}s")
    return 1 if all_failed else 0


if __name__ == "__main__":
    sys.exit(main())
