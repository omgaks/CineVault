# CineVault coding workbench

Run from a trusted checkout on Linux x86_64. First use requires Bash, Git,
GNU tar, curl, sha256sum, uv, Python 3.12 with NumPy, Node 24 and network access.
Review and run `tools/agents/setup.sh` once per clone. It fetches pinned tools,
checks the RTK archive digest and runs `tools/agents/smoke.sh`. All installed
files, caches and reports stay under ignored `.cv-tools/`. Keep this private.
No global hooks, service accounts, Gradle changes or app dependencies.
The setup fetches third-party code. Skip setup in signing jobs or untrusted PRs.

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
   overloads and miss callbacks, reflection and JNI. Check tests separately.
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
