# Codex and Claude activation

This is a one-time activation checklist per trusted environment, followed by normal task-specific work. It does not authorize merging or signing, and it does not connect agent sessions to each other.

1. Read the current PR #182 head and inspect its tooling-only diff, AGENTS.md and CLAUDE.md. For upcoming development use a separate worktree/branch based on the reviewed integration ref; for an existing research branch transfer only reviewed tooling changes while preserving its existing instructions. Do not change protected b18 or live PR #179 during the no-APK freeze.
2. Review third-party dependencies and licensing and use the applicable scripts in the trusted environment:
   - `bash tools/agents/setup.sh` (core; Linux x86_64)
   - `bash tools/agents/research/setup.sh` (static Android, optional)
   - `bash tools/agents/research/setup.sh --native` (optional Ghidra/JDK25; large)
   - `bash tools/agents/testing/setup.sh` (optional Android test/performance)
3. Run `python3 tools/agents/session.py doctor`; read the separate lab smoke results. Do not confuse optional file presence with validation. If a host or network prerequisite fails, record the precise blocker, use normal Git/source/tests, and avoid global configuration edits, unsafe workarounds or weakening gates.
4. Use local isolated CLI wrappers by default. Where useful and individually approved, register the validated local MCP launcher via that agent's configuration; verify stdio tool availability, scope and permissions. No automatic cloud use or cross-agent registration.
5. For each assignment select relevant `session.py plan` routes; run only relevant analyses; read original source/logs and verify with current tests. Persist sanitized findings via HANDOVER.md and the existing register. Share assignments, not private binaries or raw captures.
6. Before RayNeo work, check authorization/artifact identity and supported interfaces; prove the REA-Ghidra integration in a host where its normal provider transport is permitted, or use standalone Ghidra. Before device UI work, use a specifically approved test device and test build; no APK under this infrastructure assignment.
7. Return exact revision, setup outcomes and blockers for each lane, no-APK status, and next product assignment. Do not delay ordinary engineering just because a specialist optional tool is unavailable.

See [Codex host validation](CODEX_VALIDATION.md) for environment-specific setup, the native bridge probe and the offline Home flow. Recheck on your own host. The subsequent workbench correction uses `core_ready` (core only), supports `testing/setup.sh --without-adb`, and warns that zero Graphify call candidates do not prove non-use.
