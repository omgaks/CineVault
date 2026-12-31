#!/usr/bin/env python3
"""Task-aware, offline-first workbench entry point. No automatic downloads."""
import argparse
import hashlib
import json
from pathlib import Path
import subprocess

ROOT = Path(__file__).resolve().parents[2]
LOCAL = ROOT / ".cv-tools"
INPUTS = ("setup.sh", "smoke.sh", "cv", "atlas.sh", "capture.json", "session.py")
ROUTES = {
    "general": ("Inspect HEAD, status, existing roadmap and tests; select a narrower route if needed.",),
    "bug": ("Reproduce before editing; consult diagnosing-bugs and tdd.", "cv impact SYMBOL for affected callers; verify against source and full logs.", "Add a failing boundary test; verify repair, replacement and teardown."),
    "architecture": ("cv impact SYMBOL; verify against source and dynamic ownership paths.", "cv atlas for the existing capture diagram; update reviewed diagram only if relevant.", "Consult improve-codebase-architecture; preserve existing abstractions."),
    "picture": ("cv impact SYMBOL; verify shader and stereo/HDR routing.", "cv research for the existing synthetic sharpening repeatability fixture only.", "Use Test Lab matched frames, held-out samples, performance and physical acceptance; optional testing/setup.sh validates Perfetto SQL on synthetic data only. No automatic promotion."),
    "audio": ("cv impact SYMBOL; verify PCM, clock, DSP and output ownership.", "Use existing audio tests and measured latency, clipping, loudness and listening evidence; no autonomous DSP runner yet."),
    "ui": ("Inspect existing adaptive UI and semantics; use cv impact SYMBOL if shared state is affected.", "Use existing Compose/instrumentation tests. Optional testing/setup.sh validates Maestro syntax and MCP; real UI/device tests require an authorized emulator or hardware and test APK."),
    "ci": ("cv brief for compact history when ready; retain unfiltered logs and exact SHA.", "Inspect workflow triggers before dispatch; no APK-producing workflow during freeze.", "Never weaken gates; verify CI for exact revision."),
    "interop": ("Read RESEARCH.md; document artifact authorization and exact hash before research.", "Optional research lane: review research/setup.sh; REA/JADX/APKTool are validated on a public fixture, Ghidra standalone validated, REA native bridge requires host validation. These are not installed automatically.", "Use supported interfaces and independent evidence; no proprietary code copying, bypasses or speculative hardware writes."),
    "review": ("Inspect diff, affected call sites and tests independently; cv impact SYMBOL where useful.", "Report gaps and physical checks; do not certify unsupported behavior."),
}
TOOLS = {
    "rtk": ("rtk",),
    "graphify": ("py/graphify", "py/tree_sitter_kotlin"),
    "archify": ("archify/bin/archify.mjs",),
    "references": ("tdd.md", "diagnosing-bugs.md", "improve-codebase-architecture.md"),
}

def fingerprint(root=ROOT):
    h = hashlib.sha256()
    for name in INPUTS:
        h.update(name.encode())
        h.update((root / "tools/agents" / name).read_bytes())
    return h.hexdigest()

def readiness(root=ROOT):
    local = root / ".cv-tools"
    tools = {name: all((local / p).exists() for p in paths)
             for name, paths in TOOLS.items()}
    # Receipt only proves that the same workbench inputs passed smoke once.
    try:
        receipt = json.loads((local / "smoke-receipt.json").read_text())
        validated = receipt.get("fingerprint") == fingerprint(root)
    except (OSError, ValueError, AttributeError):
        validated = False
    optional = {
        "rea_launcher_present": (local / "research/rea-local").is_file(),
        "maestro_present": (local / "testing/providers/maestro/bin/maestro").is_file(),
        "perfetto_present": (local / "testing/providers/perfetto/linux-amd64/trace_processor_shell").is_file(),
        "adb_present": (local / "testing/providers/platform-tools/adb").is_file(),
    }
    return {"tools_present": tools, "smoke_receipt_current": validated,
            "core_ready": all(tools.values()) and validated, "optional_lab_files_present": optional}

def plan(kinds, state):
    return {
        "readiness": state,
        "routes": {kind: ROUTES[kind] for kind in dict.fromkeys(kinds)},
        "fallback": "Use ordinary Git, source inspection and project tests if optional tooling is unavailable; report the blocker. Never silently claim a tool ran.",
        "setup": "Only in a trusted authorized clone: review setup.sh, run bash tools/agents/setup.sh, then recheck doctor. No automatic network or global installation.",
        "completion": "Record task, base/head, affected paths, tool use or fallback, exact tests/results, evidence limits, CI and remaining device checks using HANDOVER.md.",
    }

def smoke():
    import os
    os.umask(0o077)
    LOCAL.mkdir(exist_ok=True)
    receipt = LOCAL / "smoke-receipt.json"
    receipt.unlink(missing_ok=True)
    subprocess.run(["bash", str(ROOT / "tools/agents/smoke.sh")], cwd=ROOT, check=True)
    head = subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=ROOT, text=True).strip()
    temp = LOCAL / ("smoke-receipt-" + str(os.getpid()) + ".tmp")
    temp.write_text(json.dumps({"fingerprint": fingerprint(), "smoke_head": head}, indent=2))
    temp.replace(receipt)

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="command", required=True)
    sub.add_parser("doctor", help="report local readiness without network or edits")
    route = sub.add_parser("plan", help="select one or more task routes")
    route.add_argument("kinds", choices=sorted(ROUTES), nargs="+")
    sub.add_parser("smoke", help="run existing smoke checks and record successful validation")
    args = parser.parse_args()
    if args.command == "smoke":
        smoke()
    elif args.command == "doctor":
        print(json.dumps(readiness(), indent=2))
    else:
        print(json.dumps(plan(args.kinds, readiness()), indent=2))

if __name__ == "__main__":
    main()
