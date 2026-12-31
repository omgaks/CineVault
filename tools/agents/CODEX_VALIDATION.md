# Codex activation and next-session handover

Reference [PR 182](https://github.com/omgaks/CineVault/pull/182), tooling revision
`e6b7e0e3e6a105b046b4bd0834bee543e2fb234d`, Linux x86_64, Node 24,
Python 3.12 and Java 21. This is an environment receipt, not app acceptance.
No app changes, build dispatch, signing, protected branch edits, device access
or uploads of private evidence. The app tree matches the approved b18 source
`3fd155e80a4a69679b7b7417e63c3a3c0bc433be`.

## Every assignment

Read the live instructions and relevant register first. Check git status,
HEAD and PR head. In a trusted worktree with the reviewed tooling, run
`python3 tools/agents/session.py doctor`, then select routes with
`python3 tools/agents/session.py plan interop ui review` or the relevant
subset for the task. Use [activation](ACTIVATION.md) for a fresh clone.
A current core receipt does not validate optional providers. Reuse prior
findings only when revisions, inputs, tools and scope still match.
Use Git, direct source, full logs and project tests if a tool is unavailable.
Record results per [handover](HANDOVER.md). Never auto-load third-party
instructions, register global servers or install tooling in signing jobs.

## Next RayNeo question

Can an official Android interface report and request a persistent stereo
timing for XRGF39 on the owner's firmware? Start with the vendor API,
licensing, firmware range and supported restoration behavior. Before static
inspection, document permission, provenance, version and SHA-256 of the
specific local artifact. Keep binaries outside Git. Use the validated
providers only within that permission. Do not infer USB commands from a
display change. No control writes or proprietary implementation copying.

With separate owner authorization for a named device and test build,
compare disconnected, initial mirror, XR Space consent, 2D, confirmed SBS,
XR exit and reconnect. For each step record monotonic time, user action,
public display mode/timing, logical window, physical output, eye viewport,
source packing, rendered eye identity and observed optical result separately.
A second consent prompt or an L/R badge alone proves no hardware transition.
Report confidence, competing explanations and restoration outcome.
Keep identifiers, raw traces and media private.

## Android workflow

Use [testing prerequisites](testing/README.md). Confirm authorization, installed
package, version, certificate, device, Android version and test profile first.
With nonprivate synthetic data and the English tablet or phone test Home
already visible, review [the assertion-only flow](testing/cinevault-home.yaml)
against Screens.kt and MainActivity.kt. Check syntax offline first. On a
separately authorized device target its explicit serial and confirm the
foreground package before running. The flow checks visible navigation only.
It never launches, installs, clears data or proves playback. Keep debug
screenshots local. Stop for consent prompts or unexpected private content.

For performance, use matching baseline and treatment scenes, same power,
temperature and display modes. Verify trace integrity and FrameTimeline
schema, process, surface ownership and missed samples. Compare frame durations
and jank separately from GPU timing. Record thermal drift, fallback and human
optical checks independently. No Android UI, optics or hardware timing has
been validated by these offline checks.

## Local validation

- Core: fresh `bash tools/agents/setup.sh` passed. Three session tests,
  RTK, Graphify (846 Kotlin files, 38,063 candidate calls, zero unchanged
  reparses), Archify capture diagram, deterministic PRISM harness and
  `session.py doctor` current receipt. `cv impact CineSideRail` located
  MainActivity.kt. Verify exact locations in source, as AST lines may be offset.
- Testing: the first Maestro run failed trying to create analytics state in
  the default Java user home even with shell HOME isolated. Use a private
  Java home and temp directory per process in this host. No global edits.

```bash
(
  umask 077
  lab="$PWD/.cv-tools/testing"
  mkdir -p "$lab/home" "$lab/tmp"
  export HOME="$lab/home" TMPDIR="$lab/tmp"
  export JAVA_TOOL_OPTIONS="-Duser.home=$HOME -Djava.io.tmpdir=$TMPDIR"
  export MAESTRO_CLI_NO_ANALYTICS=true MAESTRO_DISABLE_UPDATE_CHECK=true
  export MAESTRO_CLI_ANALYSIS_NOTIFICATION_DISABLED=true
  bash tools/agents/testing/setup.sh &&
    "$lab/providers/maestro/bin/maestro" check-syntax tools/agents/testing/cinevault-home.yaml
)
```

- With that isolation Maestro 2.14.0 accepted the valid and Home flows,
  rejected the invalid fixture and listed 10 MCP tools. ADB 37.0.3 version
  only. Perfetto 60.0 synthetic SQL returned 3 slices, 13.333 ms mean,
  20 ms maximum, one over the sample threshold. No device or cloud calls.
- GitHub check runs on the reference tooling SHA showed cubic success and
  CodeRabbit skipped. Neither verifies an Android build. No APK workflows run.

- Research: `bash tools/agents/research/setup.sh --native` verified the
  pinned downloads. The first standalone run rejected a dot-prefixed
  project path under .cv-tools. Set TMPDIR to a private writable path with
  no dot-prefixed components. Keep Java home inside the isolated lab.
  After correcting the path, the full native smoke passed. REA 7.2.0
  initialized stdio, enumerated 288 tools and completed the fixture call.
  JADX reported 2,456 classes and 860 resources on pinned public ApiDemos
  and recovered onCreate without fallback. Apktool decoded resources.
  Standalone Ghidra 12.2 recovered cv_lab_sum and constant 17 using JDK 25.
- Independent integrated check: REA CLI with explicit Ghidra provider
  recovered the function and return expression with 0x11 from the compiled
  x86_64 ELF. The checked probe matched the exact input digest and provider.
  Fixture source SHA-256
  `5704d92c2d014a9bfdafdb1a3be231937acc3ab45c4d8eed48954a358e7e01c2`.
  This host permitted normal transport. Do not generalize to other hosts,
  ARM binaries, vendor APIs or RayNeo hardware. If transport is denied,
  report it and use validated standalone tools. No bypass or registration.

Recheck after native setup (use a private scratch volume with adequate space):

```bash
(
  set -eu
  umask 077
  export TMPDIR="$(mktemp -d /tmp/cv-native-XXXXXX)"
  lab="$PWD/.cv-tools/research"
  export HOME="$lab/home" JAVA_TOOL_OPTIONS="-Duser.home=$lab/home"
  python3 tools/agents/research/smoke.py "$lab" --native
  bash tools/agents/research/check-native-bridge.sh
)
```

Keep local evidence private and review retention before discarding scratch
storage. No binary redistribution. Tool licenses and permissions for a new
artifact or device require review on that assignment.

## Integration note (Sole)
This independent report was made against e6b7e0e3, before the current `core_ready` label and explicit ADB-free setup option. The assertion-only Home flow uses the package `com.sole.cinevault.test` configured by the private-b18 packaging workflow. Historical b4 identifiers differ; verify the actual installed package, build, foreground, and test profile before running. Do not target an alternate package or install/uninstall to make the test pass. The CLI bridge probe must run only in an authorized environment that permits its normal provider transport. Claude also independently validated a self-authored stripped ARM64 fixture; neither report certifies vendor hardware. See PR #182 for both original host reports.
