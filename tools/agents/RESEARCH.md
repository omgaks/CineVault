# Specialist research lanes

This is a development-only research contract, not approval to implement new native controls. An isolated, pinned REA research lane is available; see research/README.md. Review the setup and run its smoke in your own authorized clone before relying on it.

## RayNeo / authorized interoperability (P1)
1. Define a narrow question (e.g. supported stereo mode discovery or public SDK compatibility).
2. Confirm authorization, artifact source/version/hash, licensing and a trusted isolated analysis environment. Use vendor documentation and official SDK first. Keep APKs, native binaries, raw traces and proprietary material outside the public repo; only sanitized independently authored findings may be shared.
3. REA (morluto/rea), JADX, APKTool and Ghidra are candidates. Review pinned versions, tool/provider licenses, permissions, network behavior and setup in a disposable isolated environment. REA registration/configuration is agent-specific and may require approval/restart. No global config modification, install, live hardware command or external upload is authorized by this document.
4. Establish an evidence matrix: supported API/behavior, source/version, reproducible observation, confidence, limitations, manufacturer's compatibility constraints. Separate observed behavior from inference.
5. Only propose independently implemented supported integration after review; no proprietary code copying, protection bypass, firmware changes, speculative control commands or security weakening. Physical validation on owner-approved RayNeo/Android devices must be separate.

## Picture and sound
Current cv research is a repeatability check for existing synthetic PRISM sharpening only. It does not implement autonomous candidate generation, stereo benchmarks or audio research.
- One hypothesis and one treatment at a time. Freeze commit, fixtures, configuration and budgets. Measure relevant quality and negative regressions, including original texture, colour and stereo geometry.
- Use existing CineVault Test Lab and immutable five-picture evidence where available; distinguish digital output from optical viewing; use held-out samples and sustained timing/thermal checks.
- For audio, include loudness, clipping, downmix, latency and listening checks. For stereo, preserve disparity, inter-eye consistency and comfort.
- Human approval is required before production adoption. No research branch merge or APK dispatch on the strength of benchmark scores alone.

## Device automation (P1 exploration)
Reuse existing Android tests first. The optional testing lab (testing/README.md) validates the Maestro parser, MCP discovery, ADB binary and synthetic Perfetto SQL offline. Run actual Maestro UI sequences, ADB diagnostics and Perfetto frame timing only in a separately approved test environment. An emulator cannot establish optical comfort, actual USB/HDMI route behavior or device codec reliability. Do not dispatch APK-producing CI, access a physical device or publish captures under this workbench task.
