# Optional Android testing and performance lab

Linux x86_64 trusted development clone only, with Java 21 (validated), Python 3, curl, sha256sum, sha1sum and unzip. Review versions and vendor licenses before setup. No SDK emulator, device connection, APK build or cloud account required for the offline smoke. No global agent settings.

```sh
bash tools/agents/testing/setup.sh
# Explicitly omit ADB if blocked or unnecessary:
bash tools/agents/testing/setup.sh --without-adb
```

Downloads and verifies Maestro 2.14.0 (GitHub SHA-256), Perfetto 60.0 Linux x64 (GitHub SHA-256), and Android Platform Tools 37.0.3 stable (Google repository SHA-1 plus pinned SHA-256). Approximately 375 MB of archives. In `--without-adb` mode, the ADB archive is neither downloaded nor version-tested; the smoke explicitly records SKIP, while Maestro and Perfetto are still tested. This does not authorize alternative download sources. Tools and local evidence are ignored under .cv-tools/testing. Android platform-tools metadata: https://dl.google.com/android/repository/repository2-3.xml (stable channel, 37.0.3).

## Validation scope (31 Dec 2026)

- Maestro CLI launches; valid YAML accepted, unknown-command YAML rejected; MCP stdio initialize/list returns 10 tools without viewer or device invocation.
- ADB binary reports version 37.0.3; no daemon, pairing, USB, emulator or physical device connection tested.
- Perfetto trace processor reads a locally authored synthetic Chrome Trace JSON fixture and correctly returns three durations (8, 12 and 20 ms), 13.333 ms average, 20.0 ms max, one above the 16.666667 ms illustrative budget.
- The fixture is not a measured CineVault trace, GPU time or jank count. Its simple durations are neither actual Android FrameTimeline data nor hardware proof.

## Agent use

- UI: design a small, deterministic flow around existing UI semantics and review it with the Maestro syntax checker:
  `.cv-tools/testing/providers/maestro/bin/maestro check-syntax path/to/flow.yaml`.
  A valid flow is not a successful UI interaction. On a separately authorized Android emulator/device with a permitted test APK, verify installed app identity, device/OS and starting state, run actual UI tests, retain sanitized assertions/screenshots and distinguish skips from failures. Never install an APK, start emulator or initiate a cloud run through this offline setup. Do not record private movie pixels or accounts. Any Maestro MCP configuration is agent-specific and must be approved; use stdio/no-viewer. Avoid cloud tools.
- ADB: use `adb version` for availability. Do not start its server, connect, pair, install, pull files or modify a device until its owner explicitly authorizes that particular device and scope. ADB is not evidence of optical quality or codec correctness.
- Performance: use the pinned trace processor on local authorized trace data only. Inspect trace schema, time period, device conditions, missed data and track ownership before measuring frame timing, scheduling or thermal behavior. For real Android FrameTimeline data, verify the available table schema rather than applying the synthetic fixture query. Compare identical scenarios with existing Test Lab evidence; distinguish actual frame durations from GPU timings and optical stereo comfort. No external trace URL, external UI share/upload or production metric based on the synthetic fixture.

The original workbench and research lanes remain independently usable.

Sources: https://github.com/mobile-dev-inc/maestro ; https://github.com/google/perfetto ; https://developer.android.com/tools/releases/platform-tools
