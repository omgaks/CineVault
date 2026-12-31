# CineVault coding workbench

Run from a trusted checkout on Linux x86_64. First use requires Bash, Git,
GNU tar, curl, sha256sum, uv, Python 3.12 with NumPy, Node 24 and network access.
Review and run `bash tools/agents/setup.sh` once per trusted authorized clone. It fetches pinned tools,
checks the RTK archive digest and runs `tools/agents/smoke.sh`. All installed
files, caches and reports stay under ignored `.cv-tools/`. Keep this private.
No global hooks, service accounts, Gradle changes or app dependencies.
The setup fetches third-party code; review dependencies and licenses before execution. Skip setup in signing jobs or untrusted PRs.

| Command | Use |
|---|---|
| `tools/agents/cv brief` | Full status and SHA followed by an opt-in compact RTK log. Use ordinary Git for full evidence. |
| `tools/agents/cv impact selectPacking` | Graphify Kotlin definitions and likely callers, then text references to catch property initializers. Replace the name with any simple identifier. |
| `tools/agents/cv index` | Refresh tracked production Kotlin only. Content hashes avoid reparsing unchanged files. Impact refreshes automatically. |
| `tools/agents/cv atlas` | Render the reviewed processed-audio capture path to .cv-tools/capture.html with Archify. Update capture.json manually when ownership changes. |
| `tools/agents/cv research` | Run the existing PRISM sharpening fixture twice and save results, HEAD and fixture digest in .cv-tools/prism-*.json. Use a clean tree for comparisons. |

## Shared review loop

1. Reproduce one observable failure. Record the revision, input and expected
   owner. Read the call sites before changing code. Name matching can confuse
   overloads and miss callbacks, Compose/lambda calls, reflection and JNI. Zero candidates is not proof of non-use. Search the source and tests separately.
2. Write a failing test at the real public boundary, make a minimal correction,
   rerun and check teardown and replacement. Preserve full unfiltered logs.
3. For experiments, state a hypothesis and regression limit before running.
   Change one variable per trial. Compare the same fixture and held-out content.
   The bounded repeatability check borrows from autoresearch. It never edits,
   ranks or commits candidates. Synthetic overshoot cannot establish GPU speed,
   optical comfort or perceptual quality. Keep human acceptance separate.

Matt Pocock's tdd, diagnosing-bugs and improve-codebase-architecture notes
are local reading references only. No external instructions auto-load.
Re-run smoke.sh after updates. The two integration fixtures deliberately check
real CineVault symbols. Review those assertions when moving or renaming code.

## Standard task entry point (v2)

On each task, the **agent** chooses one or more relevant routes, not the owner:
```sh
python3 tools/agents/session.py doctor
python3 tools/agents/session.py plan bug ci
python3 tools/agents/session.py plan picture architecture
python3 -m unittest discover -s tools/agents -p test_session.py
```
Routes: general, bug, architecture, picture, audio, ui, ci, interop, review. The plan is deterministic and offline; it advises rather than executing external commands. Follow relevant steps, use ordinary Git and project tests if tools are unavailable, and explicitly report skipped tools. No automatic download or background agent, no command interception.

The doctor reports `core_ready` only for the original core tools plus current smoke receipt; it is never an all-lanes or device readiness assertion. Optional labs require separate validation. Optional laboratory file-presence indicators are not smoke receipts or device-test results. The doctor is not proof of dependency integrity, machine compatibility, or current app correctness. Run `python3 tools/agents/session.py smoke` after a branch/tool change or when in doubt. Setup runs the offline router tests and the existing smoke checks, saving the successful receipt privately. On a fresh or restricted host, use the offline plan and normal tools; do not block work on setup.

- [Handover contract](HANDOVER.md): shared task and evidence format, existing roadmap IDs, separate worktrees.
- [Research lanes](RESEARCH.md): RayNeo REA evaluation, picture/audio research and device automation prerequisites. REA and Android analysis providers have a separately opt-in [pinned research setup](research/README.md); they are not installed by the default workbench. The [optional Android testing lab](testing/README.md) provides Maestro, Perfetto and ADB with offline smoke checks; actual emulator/hardware tests remain separate. Autonomous research runners and orchestration remain pending.
- RTK is opt-in, not global; full original evidence remains authoritative.
- Archify currently renders one reviewed capture-flow diagram, not a generated whole-app atlas.
- Independent agent environments require their own setup and access. To adopt in another branch, transfer the reviewed tooling-only change, preserve that branch's instructions, and validate there. Do not merge app/research branches just to share tools.
