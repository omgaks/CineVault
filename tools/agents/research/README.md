# Optional REA interoperability lab

Developer-only, Linux x86_64; trusted clone and authorized network required. No user-level agent configuration, no signing job, no automatic registration, no application changes. The isolated lab lives under ignored .cv-tools/research. Read ../RESEARCH.md before inspecting any third-party material.

```sh
bash tools/agents/research/setup.sh            # REA + static Android providers
bash tools/agents/research/setup.sh --native   # also Ghidra + isolated JDK 25 (~0.7GB download)
```

Requires Node 24 (REA's supported runtime), npm, full Java 17+ for Android, Python 3, curl, sha256sum, and ps. Native lane also requires gcc, tar and unzip. The npm lock file pins REA 7.2.0 and its dependencies; npm lifecycle scripts are disabled. Release assets and public Appium ApiDemos 6.0.18 fixture are pinned by SHA-256. Validate network, source, license and security suitability independently before reuse. No raw packages, cache, fixture binaries, evidence or proprietary material in Git.

Validated 2026-12-31: REA 7.2.0 CLI and stdio MCP handshake/list/call (288 tools discovered), JADX headless 0.8.0: 2,456 classes, 355 declared components, 860 resources and onCreate decompilation (no fallback); Apktool 3.0.3 resource decoding on the same digest; Ghidra 12.2 with Temurin JDK 25.0.5.1 standalone headless recovered independently authored fixture function and constant 17. Scoped Ghidra doctor passed but REA-to-Ghidra native bridge failed when this workspace denied Unix-domain sockets. Do not attempt to bypass workspace restrictions. Repeat bridge check in an authorized host before calling the integrated native provider validated. Android APK signature verification and physical hardware observations are not established by these tests.

Use .cv-tools/research/rea-local for one-off CLI invocations. For MCP, register that absolute local launcher with argument mcp in the agent's approved configuration only if needed; restart and verify scoped doctor/real tool call. No registration or global agent configuration is performed by setup. For RayNeo, use only authorized artifacts and supported interfaces; retain findings with provenance and limitations, not private APKs or proprietary code.

Sources: https://github.com/morluto/rea ; https://github.com/1013503897/jadx-headless-mcp ; https://github.com/iBotPeaches/Apktool ; https://github.com/NationalSecurityAgency/ghidra ; https://github.com/adoptium/temurin25-binaries ; https://github.com/appium/android-apidemos

Independent agent evidence: Claude reported successful REA–Ghidra CLI and MCP native decompilation on an authorized host, including a self-authored stripped ARM64 test library, in [PR #182 activation report](https://github.com/omgaks/CineVault/pull/182#issuecomment-8241924334). This closes the prior provider feasibility question on that host, not the original workspace restriction or any RayNeo-specific behavior. Each agent must validate its host.
