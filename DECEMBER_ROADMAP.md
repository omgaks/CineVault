# 18 December 2026 development register

Draft [#179](https://github.com/omgaks/CineVault/pull/179), branch development/dec18-session-connectivity. Parent 979bfb6e (#177), comparison base 41868ace (#176). The comparison includes the receiver history. Review December changes with git diff 979bfb6e...HEAD. Keep #165 and #174–178 separate. No APK or release. All new hardware behavior awaits physical verification.

## WP2 defect register

Reconciled against the complete 18 December DOCX. The report describes a pre-host-player design. At this baseline the Activity owns the film and PlayerOutput projects its view. The missing session context still affected the external app, but losing a Presentation does not prove the host player was destroyed. “Changed” records source work only.

| Slice | ID | Evidence and remaining check |
|---|---|---|
|1|C1|b034a2ac shares session, activity and host state with the external composition. Check recursive launch and single ownership under repeated attach.|
|1|C2|b034a2ac foreground host and Presentation wake flags. Check screen timeout and flag release.|
|1|I2|b034a2ac audio device callback. Test BLE, wired, USB and reconnect during playback.|
|1|I10|b034a2ac opt-in debounced double nod. Confirm default off and sensor noise behavior.|
|1|I1|b034a2ac dim pad only, restore window value. Check system auto brightness and player overrides.|
|2|C3|Shared host player retained. e9f16bd1 pauses on observed sink loss. Test tracks, timeline and background recovery.|
|2|C4|Host projection retained. Verify live attach, detach and same-display recreation, including Cast. Physical removal and mode-switch removal may be indistinguishable.|
|2|I5|PlayerOutput projects the full host view. Verify live plug-in parity before retiring residual mirror code. C3 also skips the external splash in b034a2ac.|
|2|I6|b034a2ac generation and expiry checks on film requests. Exercise rapid profile switch.|
|3|C5|b034a2ac temporary five-finger return and Back to Glasses. Check navigation while playing.|
|3|C6|b5439400 and e9f16bd1 in-window dialogs, menus, alerts and sheets. Check nested focus, keyboard, scroll, back and destructive cancellation. Audit remaining popup APIs before closure.|
|3|I7|8e5d1bc6 projects a single host-controlled intro before calibration, with pad input. First install, replay and interrupted onboarding pending.|
|4|C7|28f56ed6 raw displacement, touchscreen events and activation feedback. 70 ms is the second-finger gate, increasing it risks pointer lag. Verify hit rate on hardware.|
|4|I3|28f56ed6 5% and 2:1 horizontal intent, preview and release commit. Verify cancellation and reversed scroll.|
|5|I4|c488e290 known names and host chooser. Product key is model-level only. Reclassify in Settings. Unknown sinks without a key prompt per connection.|
|5|I8|b034a2ac shared profile library and host startup. Count scans and test updates on a large library.|
|5|I9|b034a2ac measured keyboard padding and 1c5f839b current-window layout. Verify text fields in stereo.|

Preserve the existing renderer, session, lifecycle decisions and Halo policy seams until parity is demonstrated. Move window effects into a single controller only after teardown, multi-window, navigation and cancellation tests. Keep distinct click qualification, dispatch and result feedback until equivalent traces exist. No deletion target. Inspect dynamic references and instrumentation before retiring mirrored paths.

## Remaining packages

- WP1. [Receiver architecture and limitations](INTEGRATION.md). Existing Cast and DLNA discovery, restricted temporary grants, local HTTP, sharing, controls and restoration still need receiver tests. 1505a9d8 and 0066c918 add Settings → Network controls for active sender sessions, revision checks and IR capability reporting. No IR transmission. Dedicated paired device remote, profiles, licensed codes, browser/QR consent, safe remux, cross-protocol deduplication and network recovery validation remain open. No assumption of Samsung protocol support or offline Cast.
- WP3. 139d1d9e and 0066c918 implement Design 3 with native controls over Halo. Original uses the supported source fit instead of forcing 16:9. No fabricated Wi-Fi or battery indicators. Compare on-device with the reference, especially compact scrolling, font scaling, center clearance and reduced motion.
- WP4. 145066ff reads local track facts off-main, keys resume by path and hides remote addresses. No remote probing. Artwork, metadata correction, series navigation and missing data need end-to-end checks.
- WP5. c7fa3944 saves completed images, silent clips and traces in private Gallery with old cache migration. Explicit Android Gallery export. Keep secure/HDR restrictions and existing recording limits. Verify storage exhaustion, interrupted saves, sharing and private profile separation. Proposed future layout retains Gallery below large capture actions with one live status line and preview. Separate visual approval required. No claim of menu, subtitle or optical capture.
- WP6. 1c5f839b adopts actual Compose window dimensions in navigation, width classification, collections, artwork, picture and subtitles. Remaining full tablet pass includes home, search, player, audio, settings, network and overlays.
- WP7. Do not import #178 wholesale. Its trace handling informed c7fa3944. Review old audio #151, picture #107/#100/#95, episode #70, FFmpeg #44 and manual-details-names for unique behavior only. Still open: user-authorized Trakt, safe NFO interchange, opt-in display rate matching and complete accessibility/onboarding review.
- WP8. Run APK-free checks on PR #179. Inspect release lint, dependency review, secret guard, instrumentation compilation, R8 schema, native and shader results independently. Never treat CI as optical acceptance.

## Evidence

- #177 reference 1,634 tests, line 17.415%, branch 19.801%, instruction 12.684%.
- [50219975965](https://github.com/omgaks/CineVault/actions/runs/50219975965) failed. Removed duplicate settings insertion. [50220315565](https://github.com/omgaks/CineVault/actions/runs/50220315565) passed at 28f56ed6. Verified report digest, 1,640 tests, no failures or skips, line 17.422%, branch 19.809%, instruction 12.676%.

## Physical acceptance — all pending

Use Xiaomi Pad 7 and Vivo X300 Pro. Record model, OS, build SHA, output mode and time. Reproduce with public test media only.

1. Launch five times without glasses. Check unfinished resume, exact EOF, Replay, autoplay cancellation, multiple episodes, parsing error, PiP, normal lock, local brightness and controls.
2. Attach XRGF39 before launch and mid-film. Choose Glasses for unknown models, test TV and Monitor opt-out and Settings → Glasses → Change display type. Check one tutorial then calibration, splash, auto brightness restore, screen awake beyond timeout, headphones added/removed, double nod off/on.
3. In Cinema Void tap Capture → Record trace only before opening a film. Select a title, pause, resume and stop the trace. Check private Gallery after restart. Repeat with 2D and packed 3D screenshots and clips, pause/resume, background, disconnect, storage and thermal limits. Check protected sources denied, no silent public copy, Save to Gallery, rename, preview, share, deletion and profile changes.
4. Run external 2D and SBS for 30 minutes each. Verify both eyes, swap, top-bottom, independent geometry, zoom rail and reset, subtitles, audio tracks, Picture, Audio FX and no duplicate audio. Repeat five disconnect cycles while playing and paused, hardware mode switches, Android reauthorization, lock and app switch. Verify position, no stale launch or unintended resume.
5. Use Tablet and five-finger spread, navigate library and return. Check Halo taps, missed targets, drag, back, pinch, levels, seek preview, cancellation and release. Try Fix Match, artwork, duplicates, network, browser choices, collection editing and Cancel delete. Verify focus, keyboard, scroll, Back and no interaction through modal.
6. Test compact, portrait, landscape, split screen, large font, reduced motion, TalkBack and D-pad. Check metadata, unknown formats and local/remote privacy. Verify a single library scan and updates across screens.
7. Test Google TV, Chromecast and a compatible Samsung DLNA renderer. Repeat on Wi-Fi and each device hotspot with and without internet. Check CONNECT labels, handover from tablet and glasses, Settings → Network → Smart Remote, confirmation, mute, volume, seek, background and return paused. Reject stale receiver commands. Test Nearby independently.
8. Exercise selected, folder and eligible library scopes, empty selection, private, restricted and child profiles, expiry, revocation during stream, old receiver, network switch and server cleanup. No tokens, paths or signed URLs in exported evidence.

[50221205514](https://github.com/omgaks/CineVault/actions/runs/50221205514) passed all four jobs at b5439400. Local production shader harness passed. Resume with the newest #179 check suite, reconcile the source audit and validate the high-risk Presentation and capture cases above before closing them.

## Follow-up batch

8ef9f09e recorded the initial roadmap. [50222294893](https://github.com/omgaks/CineVault/actions/runs/50222294893) exposed an implicit layout receiver error in the zoom rail. 496049ab qualifies the enclosing BoxWithConstraints and scopes Gallery state to its profile, with wrapped 56 dp actions. 0ef40ebc protects manually matched movies during sidecar import, rejects malformed or ambiguous XML and adds a host-only movie ID export in Details. Try Library Tools → Import artwork now with a small movie.nfo beside a test file. Verify Fix Match wins, conflicting IDs do nothing and export excludes credentials. Backup passphrases stay on the host. Episode interchange, metadata fields beyond identity and user-controlled cross-device synchronization remain open.

Continue by reading the latest PR #179 check results and PR body against git rev-parse HEAD. If green, prioritize a Presentation instrumentation harness for nested dialog focus, capture persistence across profile changes, and actual senders and receivers. Verify the three DOCX device checks below. Preserve the working branch, use no release workflows and avoid duplicating the receiver history.

## Audit reconciliation and exact continuation

- 8d542eb1 removes asNavigation, its unused wrapper type and rememberGlassesDisplayModeState after whole-tree reference checks. Six other named candidates have multiple source/test references. SubtitleOverlay and subtitle runtime effects still use ExternalPlayerViewRegistry. ExternalFlatControlsLayer in ExternalCanonicalVideoLayer.kt is live. Do not delete these files as a group.
- Keep the window lifecycle decision, runtime and Android adapter separate until a replacement controller passes the same tests. Retain the six Halo policy seams until instrumentation validates activation outcomes. Avoid conflating a dispatched event with an actual UI action.
- C3 and C4 depend on MainActivity.onStop, the host movie route, shared browse snapshot and projection. Verify Home, lock and background resume paused outside PiP. Deep navigation outside mirrored tabs, titles and series still needs validation. I4 uses public model evidence rather than persisting Android display IDs. I7 replay must remain reachable after Use Tablet.
- Run ProjectedWindowsTest on an Android target. Test the Pad untouched for at least three minutes, record handled versus missed results for five fast and five slow taps on the same Home target, then rest a thumb on the upper half during playback. Expected results are awake dim pad, ten intentional actions and no seek. Record observed counts separately.
- [Native verification](https://github.com/omgaks/CineVault/actions/runs/50222287485) passed on 8ef9f09e. Later edits do not touch JNI, native FFmpeg or shader sources.

[50222751317](https://github.com/omgaks/CineVault/actions/runs/50222751317) passed all four jobs at 452665ad. Next batch includes 8e5d1bc6 tutorial, 8d542eb1 cleanup, 53bf82d7 migration and instrumentation, 5cdc760e adaptive gesture strip and measured battery, and 3b7c95a1 stale window cleanup protection. Use the [live PR checks](https://github.com/omgaks/CineVault/pull/179/checks) for the exact latest revision and PR description for its coverage snapshot. Never infer that a superseded revision validates the next one.

## Consolidated assignment • WP01–14

Checkpoint [4b51aa25](https://github.com/omgaks/CineVault/actions/runs/50223687005) passed APK-free gates with 1,651 debug tests. The original DOCX matches the reference pack byte for byte. Prefix each original row above with G- and retain its commit and source notes. The follow-up summary uses F-. C issues are P0 and I issues are P1 unless a P0 package elevates them. This register supersedes the earlier pending visual approval for Capture Studio.

### Original register crosswalk

All G rows have device checks outstanding. Automated evidence is limited to the listed contracts. No percentage inferred.

| ID | Source and reconciliation at #179 | Classification |
|---|---|---|
| G-C1 | AppGlassesSession, CineVaultExternalComposeRenderer, PlayerOutput. Missing session corrected. The premise of a second external decoder is obsolete. | Implemented, physical pending |
| G-C2 | AppGlassesSession, CineVaultExternalPresentation. Host and Presentation flags. | Implemented, physical pending |
| G-C3 | MainActivity.onStop, SharedCineVaultExternalRuntime. Pauses outside PiP. Deep routes and process death need more work. | Partial |
| G-C4 | VideoPlayerScreen, ExternalDisplayLifecyclePolicy. DisplayChoiceTest checks the sink-loss rule. | Implemented, physical pending |
| G-C5 | AppCinemaVoidPad. Temporary tablet mode and return. | Implemented, physical pending |
| G-C6 | ProjectedWindows and ProjectedWindowsTest. Platform permissions and sensitive passphrases stay on host. | Partial |
| G-C7 | AppPadTouch, HaloTouch, HaloCanonicalCineVaultSurface, HaloPrecisionTest. Dispatch result does not prove target action. | Partial |
| G-I1 | AppGlassesSession brightness effect. | Implemented, physical pending |
| G-I2 | PlayerGlassesMode and CineAudioRouteController. See WP03. | Partial |
| G-I3 | PlayerPlaybackGestureLayer and HaloPlayerGestureRouter. 36/36 measured branches at checkpoint. | Intent policy automatically verified, interaction pending |
| G-I4 | DisplayChoice and DisplayChoiceTest. Stable model keys only. | Partial |
| G-I5 | PlayerOutput. Host-owned projection supersedes a handoff to a second player. Legacy view registry has live dependencies. | Superseded architecture |
| G-I6 | GlassesFilmOwner and SessionGuardTest. Generation, profile and expiry. | Automatically verified policy |
| G-I7 | MainActivity and CineVaultExternalComposeRenderer. | Implemented, physical pending |
| G-I8 | MainActivity shared library state. Artwork and metadata requests need measurement. | Partial |
| G-I9 | CineVaultExternalComposeRenderer measured keyboard. | Implemented, physical pending |
| G-I10 | VideoPlayerScreen and SettingsScreen. SessionGuardTest covers debounce. | Implemented, physical pending |

### Follow-up register

| ID | Mapping, source and change | Status, evidence and outstanding check |
|---|---|---|
| F-C1 | G-C4, e9f16bd1 VideoPlayerScreen | Partial. DisplayChoiceTest. Compare exact position, selected tracks and paused state after unplug. |
| F-C2 | G-I5, 979bfb6e PlayerOutput | Reduced player premise superseded. Check mid-film projection and pad controls. |
| F-C3 | G-I8, b034a2ac MainActivity | Partial. Measure scans, artwork and metadata requests across both compositions. |
| F-C4 | G-C5, b034a2ac AppCinemaVoidPad | Implemented, check five fingers and persistent escape in landscape and split screen. |
| F-C5 | G-C7, 28f56ed6 AppPadTouch | Partial. HaloPrecisionTest. Check corners, movement and cancellation. |
| F-C6 | G-C6, b5439400 and 53bf82d7 ProjectedWindows | Partial. Run nested Back test, overlay isolation and focus on Android. |
| F-C7 | G-I3, 0c431d1c PlayerOutput | Partial. RemoteTicketTest. Check remote volume release, interruption and no tablet volume leakage. |
| F-I1 | G-I7, 8e5d1bc6 GlassesFirstRunTutorial | Implemented, verify Skip and mid-film calibration. |
| F-I2 | G-I5, 979bfb6e StereoModeChoice | Manual guidance exists. No verified hardware control. Test 2D launch and native SBS. |
| F-I3 | G-I2, f513b56e CineAudioRouteController | Partial. AudioPreferenceTest. Check headphone hotplug and fallback without a volume jump. |
| F-I4 | G-C3, 979bfb6e MainActivity | Partial. Check lock, foreground and Activity recreation. |
| F-I5 | G-C7, 5cdc760e PlatinumPad | Implemented, verify guide reopen and idle thumb. |
| F-I6 | G-I9, b034a2ac GlassesKeyboard | Partial. Check search, IME inset, dismiss and nested focus. |
| F-I7 | G-C6, e9f16bd1 ProjectedWindows, ProfileStore | Partial P0. Recheck destructive actions and profile isolation during pointer clicks. |
| F-I8 | G-C2, b034a2ac AppGlassesSession | Not physically measured. Run benchmark below. |
| F-I9 | G-I4, c488e290 DisplayChoice | Partial. Verify HDMI classification and simultaneous Bluetooth. |
| F-I10 | G-I5, 8d542eb1 and 6f92a69a | Partial. Removed unused adapters and ddd after reference scan. Retain tested seams and subtitle registry. |

### WP02–08 architecture and capability decisions

- WP02–05. Preserve host projection. Single player audio preference binding survives window recreation. Release is scoped to its owner. Preserve the 70 ms second-finger wait independently of the 350 ms maximum tap. A delivered touch is distinct from an activated control.
- WP03 P0, f513b56e. Cinema Void → Audio Output, player OUTPUT and Settings open the host selector. Android reports connected sinks and on API 30+ a system route. These do not prove the sink of the active AudioTrack. Prefer the explicit live sink, then newly inserted headphones in projected mode, then the existing glasses/HDMI policy. Ordinary playback defaults to Android. No permanent device ID. Manual choice is session-only. Check USB, HDMI, wired, Classic, BLE, speaker, automatic fallback, separate local sync and effects. Receiver playback owns its audio. No local duplicate decoding. FFmpeg through Media3 uses the same player. Independent sinks, passthrough and OEM latency require hardware evidence. Keep audio focus and decoder policies unchanged.
- WP06 P0. PlayerVideoSurface waits for the requested eye layout to match the installed shader. Nonconvertible mono in a packed display can be masked on protected/HDR or incompatible paths. Switch hardware to 2D for original output. No proof this explains every black screen. Preserve HDR, DRM and per-eye sampling boundaries.
- WP07 P1. PlatinumPad uses native pills, measured battery, graphite waves, tap hints, rails and film fit controls. Added audio and capture actions. No Wi-Fi simulation or forced 16:9. Verify narrow layout, maximum font and focus with the reference open.
- WP08 P1, c3802fc6. CapturePanel uses a black metallic action grid. No live mirror. Gallery shows real private files. History uses 200 newest journal entries per profile, with kind and Today filters. No title is persisted, including for eligible movies. Only a saved basename can be opened. Interrupted processes may leave a start without a stop. Existing SDR, secure, thermal, storage and silent video limits remain. Run CaptureHistoryDeviceTest and GlassesClipTest. CaptureHistoryTest protects parsing and retention.

### Receiver hardening, WP09–10

R-H1 to R-H8 reference the supplied #177 report at 979bfb6e and INTEGRATION.md. No independent television browser or universal offline Cast assumption.

| ID | Status and implementation | Remaining check |
|---|---|---|
| R-H1 P0 | Partial. 786f9832 CastSessionOwner.awaitBinding and ReceiverOrchestrationTest exercise delayed, duplicate, closed and failed service callbacks. | Android service and Cast SDK execution. |
| R-H2 P0 | Partial. Same commit resets loss grace on receiver samples. | Network switch, app recreation, service death and lock. |
| R-H3 P0 | Existing CastMediaAuthorization, CastMediaServer and ProfileStore. Profile, expiry and token checks remain mandatory. | Exercise real concurrent revocation. Use trusted LAN only. HTTP is observable and buffered bytes cannot be recalled. |
| R-H4 P0 | Partial. DLNA renderer control, discovery, temporary streaming, scoped selection and CONNECT inherited. 0c431d1c gates pad volume by lease. | Samsung model support, hotspot routes, replacement and media compatibility. |
| R-H5 P0 | Existing CompletionLatch and CompletionPolicy. Never infer completion from DLNA STOPPED or parser failure. | Multiple real episodes and interruption near EOF. |
| R-H6 P0 | Partial. PlayerOutput and ReceiverTransport separate surface and destination. | Glasses → Cast → glasses while paused, old gestures rejected. |
| R-H7 P0 | Prior CI and new checks in PR body. | Actual Android execution pending. |
| R-H8 P1 | Revised register and device plan. | Keep draft until physical review. |

WP09 browser/QR authorization and remux remain unimplemented. Require short-lived consent and bounded processing. WP10 SessionRemote controls active sender sessions. 29028110 adds independent DLNA audio via IndependentAudioRemote and IndependentAudioRemoteTest. Check Settings → Smart Remote on a trusted network, select a permitted device, change volume, verify mute, then disconnect before another change. Discovery repeats before commands. SSDP identity is unauthenticated. IR detection is read-only. No independently authorized TV/soundbar profile, power, input or navigation command is assumed.

### WP11–14 verification plan

- WP11 P1. Compare identical media for 30 minutes each locally and projected. Fix brightness, radio conditions, source, player, audio route and initial thermal state. Record battery charge, temperature, thermal status, app PSS, CPU, dropped frames and active decoder count at 0/10/20/30 minutes. Repeat after cooldown. Separately record capture overhead over a supported clip. Inspect scan count and profile changes. No performance result inferred from source.
- WP12 P1. DetailTracks reads local descriptors off-main. Full tablet visual comparison remains pending. WP13 P2. Movie-ID NFO is partial. Trakt remains outstanding. 4fcc3ea6 makes seamless Media3 matching explicit with a per-profile opt-out. Android and display support determine actual switching. Verify replayable onboarding and accessibility.
- WP14 P0. No APK generation. Compile instrumentation only. Use the verified branch SHA and the [PR checks](https://github.com/omgaks/CineVault/pull/179/checks) plus the PR body for latest run evidence. Extended checklist above and GLASSES_ACCEPTANCE.md remain unperformed.

### First 30 minutes on an authorized candidate

1. Minutes 0–5. Start trace before selecting a public movie. Verify first connection, skip, idle for three minutes, five fast and five slow taps, resting thumb and return control.
2. Minutes 5–10. Plug mid-film, unplug, confirm paused position. Reconnect, change audio route, remove headphones and verify sound, delay and no player restart.
3. Minutes 10–16. Google TV cast, lock and unlock, pause and return. Verify a single soundtrack.
4. Minutes 16–22. Repeat on supported Samsung DLNA, seek, mute and interrupt the receiver. Confirm checkpoint and revocation.
5. Minutes 22–27. Glasses → Chromecast → glasses. Compare 2D, SBS and swap. Check hardware mode guidance.
6. Minutes 27–30. Save a screenshot, silent clip and trace. Reopen History and Gallery, verify missing-file handling and profile isolation. Record failures and unsupported hardware separately.

### Continuation after the consolidated batch

Start with the draft #179 head and check its matching Actions run before extending the branch. Run the Android audio preference test added in 86546fb5, CaptureHistoryDeviceTest and projected dialog tests on hardware. Check transport replacement during an audio request. Next code task is to cover DLNA control cancellation and stale responses using a fake rendering service. Do not issue IR commands or assume an advertised name verifies device ownership. Use the first 30 minutes above before the extended matrix.

### Continuation from 77f5ff00

- Baseline [50230816373](https://github.com/omgaks/CineVault/actions/runs/50230816373) passed all four checks with 1,661 tests. Use the matching PR head run for the next results.
- R-H1/H4 15848aac. Cancel pending writes before waiting for the monitor. Reject stale independent audio queries. Test blocked writes and retry after seek failure. A command already transmitted cannot be recalled.
- WP03 e7751fbc. Exercise controller requests, manual preference, loss, remote ownership and teardown. Confirm actual routes on hardware.
- WP08 and WP05. Protect encoder cleanup, check History filtering, interruption, deleted references and failed journal writes. Reopen projected dialogs after teardown. Android execution, process kill and physical display replacement pending.

### Verification and second batch

[dcf3e8b4 CI](https://github.com/omgaks/CineVault/actions/runs/50242198734) passed all four jobs. 1,666 tests passed without skips. JaCoCo line 17.451%, branch 19.829%, instruction 12.611%. Controller requests exercised 49/64 lines and 37/46 branches. Android tests compiled only.

WP04/07 7a75b8cb adds continuous spread and drift tests, repeated stale dismissals and accessibility state. WP06 checks swap gating on display replacement. WP09 separates original-file container warnings from decoder, audio and subtitle constraints. No remux, browser listener or new authorization endpoint. Next exercise independent remote command sequencing with a fake RenderingControl service, then design profile-bound one-use browser approval and revocation before enabling any browser access. Run device checklist separately. Latest results follow the matching PR check.

### Independent RenderingControl continuation

019c8141 passed [50243425761](https://github.com/omgaks/CineVault/actions/runs/50243425761), 1,671 tests. WP10 separates read, change and verification in RenderingControl. Test non-cooperative delayed responses at each boundary, cancellation, replacement, ambiguous write and read-only recovery. Commands already received cannot be withdrawn. Test volume and mute on a trusted LAN and hotspot before claiming compatibility.

### Receiver, metadata and device continuation from 019c8141

- WP10 a321a034 passed [50247962881](https://github.com/omgaks/CineVault/actions/runs/50247962881), 1,674 JVM tests, zero skipped or failed. JaCoCo line 17.516%, branch 19.971%, instruction 12.702%. Physical TV/soundbar testing pending. No licensed IR profiles or vendor control added.
- WP09 14370bcb BrowserApproval implements a 90-second HTTPS fragment invitation, two-sided consent and 30-minute revocable scope with live privacy checks. Core only. No trusted browser-facing transport has been provisioned. Before opening access require authenticated TLS, binding to a proven receiver session, same-origin POST, CSRF protection and per-range privacy validation. No HTTP secret fallback.
- WP09 05eb5e76 direct first, bounded API 28+ sample copy for exactly AVC and AAC only. No extra tracks dropped. Cooperative 30-second budget, single concurrent copy, 128 MiB limit. Android-only blue/silent synthetic MKV fixture. Execute ReceiverCopyDeviceTest before enabling fallback. No live route wired. Check revoked streams, process-death leftovers, codec stalls, A/V sync and HDR rejection.
- WP13 8dc39301 series ID and numbered episode export via details, scoped file-specific missing title import. Rename episode.nfo to the video basename plus .nfo. Trakt requires registered app and verified provider authorization. No sync active.
- WP11/12 a88774ac Settings action readability and numerical playback sampler. Synthetic parsing checks passed. See GLASSES_ACCEPTANCE.md. No measured device results. Remaining adaptive surfaces require review at large text.
- Continue at latest green draft head. Test denied/revoked browser lifecycle before connecting any receiver UI. Keep independent delivery protocols separate. PR body records exact matching head checks.

### Browser HTTPS integration from 9646d428

WP09. Quick Connect → Browser receiver on eligible local playback. Requires a dedicated split-DNS hostname resolving to a single private IPv4 on this device, a matching Android KeyChain server certificate (exact DNS SAN and serverAuth) and trust on both devices. Never bypass warnings. Use only a trusted LAN, with no other services on the hostname. Browser must support Fetch Metadata, secure cookies, JS, HTML5 media and scanning the QR directly. Compare the code on both screens before approving. The receiver uses native video controls. Keep sender panel foreground. Local playback pauses, close revokes access and returns paused. Browser status samples once per second. A 20-second heartbeat loss expires access and requires a fresh invite. Previously buffered bytes cannot be recalled. No background service or receiver watch-history completion. Test profile change and revocation during seek. Real certificate selection, browser video decode, hotspot isolation and Samsung support unverified.

### Verification from 9646d428

- WP09 27b25ecd. [First CI](https://github.com/omgaks/CineVault/actions/runs/50386372138) passed guards and minified pairing schema. The test client accidentally wrapped TLS twice. Corrected to use one TLS layer over a TCP socket. Five local BrowserApprovalTest and BrowserReceiverTest cases passed on Java 21 with HTTPS endpoint identification, consent, ranges and heartbeat expiry. Production Android key selection and actual browser playback still require device testing.
- WP10 2d78682e. User-approved DLNA session selection. Use Play or Pause only if both current state and GetCurrentTransportActions allow it. Check return state after the command. No vendor power, input, D-pad or IR profile. SSDP remains unauthenticated.
- WP09 2fa2027c. VERIFIED_RECEIVER_COPY remains false. Run ReceiverCopyDeviceTest for both track timelines, ftyp and cancellation cleanup. No SDK platform or device available locally.
- WP13 14109552. Optional local.properties TRAKT_CLIENT_ID (registered public client ID only). See Trakt's official device authorization and rate-limiting guides. Network settings → Trakt → authorize, then public movie Details → Trakt. Explicit outbound updates only. Per-profile encrypted records excluded from backups. No sign-in or upload with default configuration. Provider testing, remote reconciliation, durable retries and refresh remain open. No automatic history replay after ambiguous delivery.
- WP12 a113b235. Adaptive Search, roomier Home and Library, details, audio presets and Network Hub text. Shared Lumen rows, slider semantics and focus visibility. Validate actual Subtitle Master and Picture Enhance panels at 200% font size. No optical or layout acceptance claimed.

### Receiver and sync follow-up

[0011e686 CI](https://github.com/omgaks/CineVault/actions/runs/50387803239) passed 1,687 JVM tests, lint, instrumentation compilation, dependency and secret checks. R8 rejected the non-local return in TraktPanel. 45bc08b8 changes it to conditional composition and adapts Subtitle Studio, Picture and Network Hub. Keep minification enabled.

WP09 local verification. Twice exercised the production BrowserReceiver, HTML and JS over HTTPS with an isolated Chromium trust store, ephemeral localhost certificate, synthetic WebM and simulated Android approval. Received 202 pending, then 206 media, resumed at 2 seconds, advanced past 4 seconds, changed volume to 30 percent and returned paused at 11 seconds with matching sender state. 67ebfa12 revokes before dispatching TLS closure off the UI thread and guards local media keys. No physical browser, Android KeyChain or optical verification. Never distribute the test trust root. Generated private material removed.

WP13 12df2968. Read-only comparison of recent 25 movies per Trakt list, optional missing checkpoint restoration, no automatic replacement of local progress. Encrypted retries by explicit request only, five per attempt, skip changed progress and never retry uncertain history. Optional TRAKT_REDIRECT must match the registered HTTPS redirect for single-use token refresh. Review [device authorization](https://github.com/trakt/trakt-api/blob/master/projects/developer/src/lib/guides/authentication-oauth.md) and [429 handling](https://github.com/trakt/trakt-api/blob/master/projects/developer/src/lib/guides/rate-limiting.md). No real provider access tested. No series sync, bulk history merge or background worker.

Next start at the verified PR head. First test trusted Android certificate selection, cancellation and profile switching while a range is open. Then run ReceiverCopyDeviceTest before considering any gate change. Check Trakt with a registered test account and verify handset layouts and focus at 200 percent. No APK authorized.

### Physical Round 1 • Xiaomi Pad 7 API 36, b2 at 5b91a550

User observed CONNECT/Network crashes at 2026-12-19 18:48:11.300 and 19:00:46.993 +1300. R1-01 P0: MediaRouter 1.8.1 MediaRouterThemeHelper.java:177–179 uses AppCompat colorPrimary; the platform-only theme lacks it. Scope CastRouteTheme to PlayerConnectQuickSheet and retain CastButtonFactory setup. Settings Network Hub has no route button. Run CastRouteButtonTest and select a receiver on the affected tablet. No APK authorized.

## F-R1 · b2 physical acceptance corrections · 19 December

- [Physical register](GLASSES_ACCEPTANCE.md) records b2 5b91a550 observations separately from engineering checks. [Studio audit](STUDIO_AUDIT.md) records 15 findings, risks and protected paths.
- F-R1-01 ed00fb99 scoped AppCompat Cast selector and retry. [APK-free CI](https://github.com/omgaks/CineVault/actions/runs/50452681341) passed all four jobs. Android view execution remains pending.
- F-R1-02 8d08712b and 5ab5d949 coordinate menus, host dialogs and Back. F-R1-03 ab0cff18 uses exact-path evidence and runtime Auto tuning. F-R1-15 protects explicit folder eligibility. F-R1-04 6262efc5 separates reported output from preferences. Final pill styling pending selection.
- Four focused JVM tests passed locally. For the combined commit check the matching [receiver workflow](https://github.com/omgaks/CineVault/pull/179/checks) by SHA. Resume with CastRouteButtonTest on API 36 and the round-one device checklist. No physical sign-off, new APK or broad Studio redesign.

[02abafd6 CI](https://github.com/omgaks/CineVault/actions/runs/50453719892) passed minification, dependency review and secret checks. Release lint detected two API 34 route-type reads. Guard the entire type switch on API 34 and retain observed names with a generic icon on API 30–33. Below 30 keep the selector available without inferring a route. Verify both API boundaries on device.

## R-ARM · Android and Fire TV compatibility

[9e402dbf verification](https://github.com/omgaks/CineVault/actions/runs/50457952034) passed all five jobs including three unsigned minified package checks. ARM64, ARM32 and Universal included six native libraries per ABI. No APK uploaded. Further changes include Fire TV feature detection, Google service gating, smaller memory budgets, exact Nearby selection and live revocation, focus identity, speech fallback and protected manual workflows. The [device matrix](DEVICE_COMPATIBILITY.md) describes workflow configuration, limits and physical gates. Resume with the final head's receiver checks, then authorized hardware testing. No signed build or release requested.

## R-Speech · ABI and binding baseline

[CI c0569e71](https://github.com/omgaks/CineVault/actions/runs/50458765743) passed five jobs, 1,698 JVM tests and three unsigned ARM packages. Both Sherpa JNI and ONNX binaries matched official Sherpa 1.13.4 AAR entries for both ABIs. ONNX reports 1.27.0. Bindings moved unchanged to the package root, retaining R8 rules. CI checks nested source roots. See assets/licenses for upstream notices. Verify model licensing separately before distribution. Device loading and Fire OS remain untested.

### R-Speech runtime and verification

[9c42f1cf structural CI](https://github.com/omgaks/CineVault/actions/runs/50459820467) passed all five jobs including three unsigned minified variants. All nine Kotlin moves were byte-identical. The runtime batch retains 38 Kotlin native declarations and the existing R8 keep block. CI rejects signature and backup-rule drift. GigaSpeech Zipformer encoder, decoder, joiner and tokens match the non-mobile 2024-01-01 archive. Silero matches the upstream asr-models digest. Notices are under app/src/main/assets/licenses.

Confirmed risks addressed include zero or released handles, native release racing a stream operation, premature wake restart, delayed release on the main thread, pre-verification deletion of the destination, stale per-process verification and cancellation converted to download failure. Existing paths and selected model preferences are retained. Tiny is recommended under memory pressure. Model sizes match upstream file records, all token hashes were checked and existing SHA-256 pins remain enforced. Five local JVM storage/recommendation tests passed. Native inference cannot be interrupted inside a blocking JNI call. Cancellation is checked at operation boundaries.

Next device gate on API 24+ ARM32 and ARM64, including Fire OS where available
- Run DeviceCompatibilityTest and SpeechRuntimeTest. The Whisper case requires an installed verified model. The PCM fixture is synthesized with FFmpeg Flite SLT in androidTest assets only.
- Confirm upgrade preserves existing models and selection. Try insufficient space, offline recovery, cancellation and repair using a disposable test profile. Check backups exclude all four model directories.
- Repeat Subtitle Master generation, stop, Auto-Sync, wake listener stop/restart and voice commands while checking audio ownership and native memory. Test 2D, packed 3D, replug and background playback.
- Android execution is pending. CI compilation and ABI checks do not constitute physical acceptance.

## b3 physical follow-up — PR 179
- Verified both b3 debug records from run 50465505548 against e6bc128ec80274205948e76a5516a55878f018fa. Separate test ID com.sole.cinevault.testb3. Device installation identity still needs About confirmation.
- Observed depth/size changes on controls, missing swap, runaway Subtitle Master, E-AC3 sink write failure, dark projection after unlock and sparse picture classification. Device reports establish symptoms only.
- Keep projected movie outside browsing duplication even during HUD reset. Bound floating subtitle windows to one eye, snap stereo rail motion and expose installed SDR swap directly. Log controls, packing and aspect. Preserve manual hardware selection and wide detection. No verified RayNeo command or readback.
- Retry AudioTrack write once per player/title using the same player before existing fallback. Recheck projection after unlock. Use exact path Room lookup for sparse classification and corroborated title evidence. Keep enhancement algorithms unchanged.
- API 29+ eligible captures default to device Gallery with a profile switch, private history and trace retention. Check opt-out, interrupted capture, restrictions, duplicate export and low storage on hardware.
- Acceptance pending on matched build. Toggle controls during Half/Full SBS, check both subtitle eyes, SDR swap and HDR bypass, reconnect, lock playing and paused, test Hindi E-AC3 and Bluetooth, compare film/animation/anime. No new device APK authorized. CI verification only.

### b3 correction verification and follow-up
- 71dde3cd / Actions 50568209799 passed 1,707 debug tests without skips, dependency review, secret scan, minified DEX schema and unsigned architecture verification. Release lint reported a Media3 opt-in on PlayerEventListener. Follow-up declares that API dependency explicitly without changing the baseline.
- Android Display.Mode timing now supplements window geometry. Ignore obsolete Presentation generations. RayNeo Air Series Unity NativeModule documentation describes luminance control but provides no verified XRGF39 optical mode readback or activation contract. Do not infer vendor authorization from a wide window.
- Fingerprint exports during copy to avoid duplicate public files across renames. Preserve stronger matching episode metadata over a sparse library entry. Normalize compound genres, keywords and language variants.
- 19 focused JVM tests passed locally. Production GLSL on llvmpipe passed 1920/3840 SBS swap and seam isolation, sharpening delta, mono duplication, aspect fit and top/bottom reversal. Final five-check result belongs to the follow-up PR head. No physical acceptance implied.
- On unlock, confirm the same movie/profile, output route, pause intent and position. Repeat with an intentional pause and remote receiver. Do not resume local audio in the background. Capture trace before opening controls, compare timing, window, eye aspect and swap availability at open/close. Verify subtitles and Halo in both eyes. Bluetooth and remaining capture operations pending.

### b4 acceptance corrections — audio
Four movies failed with an audible click on enabling FX. The error screen blocked access to the switch. b3 to b4 changed the sink retry, not CineRenderersFactory or AudioFxController. The prior retry kept effects attached. DefaultAudioSink uses the same PCM tap for platform and FFmpeg paths. Enabling FX toggled Android session effects and analysis, without an explicit codec/output change. An OEM output reconfiguration remains unproven. Release partial effects and detach analysis on activation failure. Reject route-preset reactivation after rollback. Bypass before the same-player write retry and provide manual retry without FX. No automatic gain increase in rollback. 40 focused JVM tests passed. Need device traces for the failing track, routing, session replacement and actual audible recovery.

### b4 test continuity and interoperability review
- [Consolidated audit and owner evidence guide](B4_ENGINEERING.md) covers 66b721fc and b4 run 50575193309. Future physical tests use one Universal APK, direct owner-only Drive delivery, increasing codes and the b4 identity. **Signing continuity blocked** until the original Android private signer is verified. The runner retained encrypted APKs only. No replacement, uninstall, signing or build authorized here.
- Correct the earlier RayNeo evidence summary. Gabarsolon has explicit stereo setters marked TRACED. No verified XRGF39 readback or supported Android activation contract. Observe timing, preserve manual mode and collect owner evidence first.
- Audit priorities include Anime4K thermal admission, actual dynamics channel coverage, sink recovery and classification provenance. 38 focused tests passed and llvmpipe shader checks passed. No device measurements. Keep PR 179 draft and 180 open.

### b4 external projection and Studio corrections
Startup showed roughly 80/20 frames, smaller depth after hiding controls, double controls and Halo, temporary recovery after unlock, then recurrence on reopen. Keep source geometry independent of transformed VideoSize, wait for eye dimensions before projecting, fill the packed surface once, log actual buffer changes alongside HUD geometry and window generation. Retain both subtitle draws in one immediate parent and use measured stereo offsets directly. Keep stereo chrome during dock opening. Distinguish DRM signalling, HDR, unconfirmed SDR and missing conversion stage. Neither the HDMI/USB timing nor Android surface behavior has been reproduced locally. 41 focused JVM cases and production GLSL on Mesa passed, including aligned grids and measured 2.40:1 fit.

### b4 correction checkpoint · PR 179
- Audio 7d5b708e [CI 50586170641](https://github.com/omgaks/CineVault/actions/runs/50586170641) passed dependency review, secret guard, minified pairing schema and unsigned ARM verification. Release lint found a missing Media3 opt-in, addressed in c8aa5365 without a baseline edit.
- 6adc5cd8 changes source sizing, measured projection, subtitle duplication and connectivity messaging. See B4_ENGINEERING.md for the interoperability report. Neither 80/20 split nor the optical cause is established by shader tests.
- 75e0adfd repairs lost original language and keyword evidence using the existing animation table. Playback consults live and exact-path caches, and approved NFO imports can supply genre and original language. Deleted or repaired matches clear stale evidence. Names and dates alone remain uncertain. Old sparse cache entries may need a metadata refresh. No changes to enhancement algorithms.
- 1383e98a restores Settings / Library after picker cancellation or grant, handles permission failures and incrementally scans selected clips without the ordinary duration filter. 56 focused tests passed. Gallery export remains conditional on enabled auto-save, eligible local SDR output and API 29+. Reviewed PlatinumPad, GlassesCapture, CapturePanel and private history. No optical, SAF, vendor sink or Gallery device results inferred.
- Check all five PR checks on the containing head before device acceptance. Use GLASSES_ACCEPTANCE.md. Preserve 1986 and previous builds. No signed delivery without separate approval and b4 key continuity.

### b5 owner report follow-up · 21 December (PR 179)
Owner b5 report: most 2D films in hardware 3D now play; a few show black video (some with audio); native 3D (Spider-Man) repeats the b4 sequence; reconnect starts in 2D; Smart Search shows OpenSubtitles "cannot consume this service" and SubDL no results. Audio Studio b5 retest still unreported.
- Code review of the Spider-Man capture: content x=624–3215 equals a 2.39:1 packed frame fitted as a whole into 3840×1080 (2581 px, offset 630). In PlayerVideoSurface that layout (RESIZE_MODE_FIT) occurs only when dualEyeVideo is false, i.e. the app believed the output was not packed stereo at that moment. Eye pictures sit ~312 px inward, producing crossed disparity; the "double controls" and "blink to fuse" reports are consistent with vergence conflict rather than literal double drawing (no nested eye-duplication layer found). A fresh Presentation (unlock) resolves it, so the start-of-film transition is the suspect. Next step needs the owner trace (wide=/request=/installed=/mask=, surface buffer/resize, install restart=) before the 3D layout slice.
- f3a0082 Audio Studio: StudioStereoDownmixProcessor folds 3/4/5/5.1/7.1 PCM to stereo while Audio Studio is on; enabling during a multichannel film reopens the output once (never twice per file, never under a remote receiver). DynamicsProcessing was configured for 1 channel and MBC/limiter only touched channel 0; both now cover every channel. All five checks passed.
- 75949ef Glasses black screens: PictureHdrRouting.eyeCopySafe admits untagged files without any HDR signal (most 10-bit x265) to the colour-neutral eye stage; enhancement keeps the strict rule; no detach/restart for those files. Real HDR and DRM remain masked with one plain message. All five checks passed.
- a8b35ad + 739be4e: missing OpenSubtitles/SubDL keys reported as "API key not included in this build"; on glasses the subtitle dock keeps the controls; unreachable ExternalCanonicalVideoLayer, ExternalPlayerHudOverlay, SeekPreview, the old ExternalPlayerControls panel, speed helpers and shouldSplitForEyes removed (GesturePill restored after a8b35ad, it is live). Helpers now in ExternalEyeLayers.kt. 739be4e: all five checks passed after one infrastructure re-run (KSP plugin download).
- Not yet addressed: 3D start-of-film layout (awaiting trace); HDR in hardware 3D (needs a device-verified tone-map or 2D route); reconnect returns to 2D (glasses firmware; vendor activation unverified); stereo-layout changes still restart the player via installPipeline. No APK built, no main merge.
- 1104092 (owner unavailable for a trace; approved going ahead): PlayerVideoSurface lays out from a measured 3:1+ surface when the app-wide flag lags, and GlassesWindowRepair rebuilds the Presentation once per film (new window shown before the old is dismissed, so session and pause state persist). Trace adds auto/surface/packing/choice and mismatch/repair events. All five checks passed. Physical check: native SBS and 2D-in-3D start, controls show/hide, lock/unlock, and whether "3D mismatch" appears in the trace.

### Picture Enhancement intelligence · 21 December (PR 179)
Owner report: Auto always showed "Unclassified". Assignment: one authoritative classifier, metadata fixes, experimental visual analysis (owner chose Option B), source-quality routing, safe fallback, Studio reference row, diagnostics. No APK, no main merge.

**Root causes (production path VideoPlayerScreen → PictureContentDetector.classify → PictureEnhanceController.bindVideo → toShaderParams):**
- Film required one of 12 genre names. Fantasy, Family, Mystery, Music, Western, TV Movie, Kids, Reality and the combined TV genres ("Action & Adventure", "Sci-Fi & Fantasy", "War & Politics") returned AUTO.
- No metadata (unmatched files, stream sources, which skip the cache lookup, or library-path mismatches) returned AUTO.
- AUTO disabled the Film, Anime and Animation engines alike (each engine only ran for its own content), leaving the generic pass without texture/skin protection. This was the "wrong effect" risk.
- Duplicate classifier: legacy detect() held the Japanese-script check and the known anime title list but had no production caller. Its global PictureAnimeRoutingPolicy state and PictureSourceIntelligence.analyze() were unreachable too.
- VideoWithMetadata animationSubtype/Confidence/ClassificationSource/Evidence/ClassifierVersion were never written or read (unfinished F2).

**Architecture now:**
1. Evidence: `PictureEvidence` (genres, language, keywords, verified TMDB identity, title and file name).
2. Library classification: `PictureContentDetector.classify` → `PictureClassification` (content never AUTO, confidence LOW/MEDIUM/HIGH, source, reason, conflict). Verified non-animation metadata is Film, including Japanese live action and live-action remakes. Animation plus Japanese origin or an explicit anime tag is Anime HIGH; plus corroboration (known title, release group, kana) it is Anime MEDIUM. Chinese/Korean animation is Animation MEDIUM with a style note. Kana, the word "anime" and known titles never decide alone. A dedicated anime release group is MEDIUM anime evidence (owner-visible exception). Otherwise SAFE_FALLBACK (Film, LOW).
3. Experimental visual verdict (Settings › Quick switches, off by default): `PictureFrameSource` interface; `RetrieverFrameSource` (Option B); Option A (live pipeline readback for network files) is documented, not built. `PictureFrameAnalyzer`: one-eye crop for SBS/TB, letterbox removal, rejection of dark/credits/fade/washed frames, gated votes (ink outlines on clean fills → Anime; grain plus natural traits → Film; clean smooth shading without outlines → Animation; else undecided), majority (≥4 agreeing frames MEDIUM, 3 LOW, splits mixed).
4. `PictureClassificationCombiner`: HIGH library is never overruled (conflict noted). Library Animation plus a MEDIUM anime picture gives Anime MEDIUM (style resolution). Agreement raises MEDIUM to HIGH. No-metadata visual results are LOW. Mixed frames change nothing. Manual always wins.
5. Routing: conservative results run the same engines at 0.7× strength. Anime4K requires `heavyAnimeEligible` (manual or ≥ MEDIUM). HDR, DRM and GPU gates unchanged. Visible changes from a visual result wait for a pause, seek or Studio open.
6. Source quality (`PictureSourceQualityProfile`/`Policy`): resolution, bitrate band (format or file-size estimate), codec, bit depth, frame rate, HDR, grain. It tunes named presets only; Custom is untouched and HDR is unchanged.
7. Memory: visual verdicts are cached under a hashed key (classifier version, path, size, mtime), bounded to 600 entries and excluded from backup and transfer. Per-title settings are per profile as before. An optional series-wide manual choice (per profile) is saved only on the user's tap; an episode's own choice wins.
8. Studio: compact reference row (cached artwork only, title, detail, source facts, profile with source and confidence, analysing indicator); the status-row label moved there; the badge uses the real profile.
9. Diagnostics (trace, privacy-safe): classification decision and metadata origin; visual eligibility, cache hit, accepted/rejected counts, votes, duration and layout; source profile, route, conservative flag and adjustment.

**Validation:** JVM tests cover genre normalisation, all routing rules, the fallback strength, the combiner safeguards, eligibility, sampling positions, letterbox and eye crops, frame rejection, majority/mixed rules, cache keys and format, and the quality rules. Visual votes are verified only on synthetic frames (cel fills with ink → Anime, grain → Film, smooth CGI → Animation; low-grain synthetic film is undecided). **Accuracy, confidence calibration, false-positive anime rate, fallback frequency and timing on real films are pending device runs.** Acceptance references (classification must come from the general pipeline, no title hardcoding): Avengers: Endgame Film; Into the Spider-Verse Animation; Your Name Anime; Spirited Away Anime; Blade Runner 2049 Film; Avatar Film/hybrid.

**Performance (estimates, device measurement pending):** six 256-px frames; the analysis pass is O(pixels) per frame (~37k pixels), well under the retriever decode cost. One analysis app-wide, after 10 s of stable playback, cancelled with the film; stops on thermal ≥ MODERATE or low memory. The retriever runs a second short decoder session; skipped for network, DRM, HDR and >4K.

**Limitations:** thresholds are uncalibrated starting values; clean low-grain digital film often stays undecided; SAF files have no modification-time check for the cache; network files get no visual check until Option A; country of origin is not stored (needs a TMDB fetch change and cache migration); NFO supplies identity only; AnimationMetadata's unused Room columns remain until a migration.

**Device checklist:**
- With the switch off: matched films, series and anime show "Auto · <type> — Library" and never "Unclassified".
- Unmatched file: "Film · Safe fallback".
- With the switch on: the trace shows "picture visual …" after about 10 s plus 6 frames, with no stutter, seek or audio gap; the cache hits on a second open.
- Packed SBS film: layout=SIDE_BY_SIDE in the trace.
- Network/HDR/DRM files are skipped with a reason.
- Manual Anime on an episode offers "whole series"; the next episode follows unless it has its own choice.
- The Studio row has no stale artwork during autoplay.
- Glasses: the row renders once per eye with unchanged geometry.
- Anime4K never starts on a LOW result.

**Commits (each pushed alone, five checks per commit):** P0 5d2358c (pass after one infrastructure re-run); P1 a1ee0fe (compile error) and fix 0f88adf (pass); P2 330ab95 (release-lint opt-in error) and fix efd82d7 (pass); P3 38cfbd5 (pass); P4 is this register commit. No APK built, b6 baseline untouched, no main merge.

### Picture Enhancement final hardening · 21 December (PR 179)
Independent review of f8ab671 accepted in principle, with focused corrections. Scope unchanged; no APK, no main merge, b6 untouched.
- **Anime4K evidence:** `heavyAnimeEligible` now means a manual or series choice, or LIBRARY/COMBINED evidence at MEDIUM or better. A release group alone (FILENAME), VISUAL and FALLBACK never qualify. Release groups still drive the ordinary anime engine at MEDIUM.
- **False positives and incomplete metadata:** animation/anime keywords decide only when genres are missing, so a live-action adaptation tagged "anime" stays Film with a conflict note. Fallback reasons separate "library match has no genres yet" from "no library match yet". "Animal" does not match "anime"; known titles alone never decide.
- **Series vs episode:** explicit Auto on an episode is stored separately and never overridden by a series choice. An inherited series choice is labelled "Series choice" and saved as follow-the-series (Auto), so later series changes reach it. Series-wide changes still need the explicit tap (`PictureSeriesPolicy`).
- **Threading and bounds:** retriever calls, pixel copies and release() run on one low-priority worker. Pixel analysis runs on Default; cache, file and SAF queries on IO; player state is read only on main. `runBoundedNative` waits at most 4 s per native call; a stuck call abandons that retriever and release() queues behind it. Caller cancellation propagates (the former `catch (RuntimeException)` could swallow CancellationException).
- **Revalidation:** eligibility and runtime checks before the decoder opens and before every sample: same title, Auto and enhancement on, foreground, no playback strain (dropped frames or a reduced performance plan, including glasses stereo output), thermal and memory. Low-RAM devices are skipped.
- **Cache:** the key adds stereo packing and duration; SAF uses provider size and last-modified (DocumentsContract or MediaStore). Classifier version 2. Format v2 keeps votes, reason and noise, so mixed/undecided results restore exactly. A remembered result is found at film start without opening a decoder.
- **Transitions:** source-quality and grain adjustments use the same calm-moment rule as content (`PictureTransitionPolicy`); one calm moment applies both. The bitrate estimate uses a file size read on IO. Custom sliders stay untouched.
- **Studio artwork:** load failure shows the generic film icon (reset per title); cached artwork only, no downloads or frame captures.
- **Tests:** PictureClassifierHardeningTest, BoundedNativeCallTest (stuck call, ordered cleanup, cancellation), PictureTransitionPolicyTest, and the extended PictureFrameAnalysisTest (cache keys, restoration, runtime stops).
- **Still device-only:** native timeout behaviour on real decoders, glasses stereo strain thresholds, SAF provider column support, real-film accuracy and timing.
- **Commits (each pushed alone, all five checks green):** 1cc2f1d classification rules; 433e597 visual pipeline; 0eb96ee transitions and artwork; this register commit last.

### Picture Enhancement hardening follow-up · 21 December (PR 179)
Final code-review correction on 5eca62b. No other scope.
- **Combiner provenance:** a FILENAME (release group) Anime result that the picture agrees with previously became COMBINED/HIGH and so Anime4K-eligible. Only LIBRARY or COMBINED evidence can now be raised to COMBINED; a release-name result keeps source FILENAME and MEDIUM, with the agreement noted in its reason. Filename plus visual can never unlock Anime4K; library evidence or a manual/series choice still can.
- **No stale work on a blocked worker:** `runBoundedNative` now counts outstanding native jobs. While one (possibly stuck) is on the worker, no new decoder is created and nothing new is submitted. A cancelled caller cancels its own job: a queued job never runs its body (it completes without running once the worker reaches it, and until then it keeps new work refused), and the resource is abandoned; the cancellation is rethrown. A timed-out resource stays abandoned. A native call already executing still holds the thread until it returns (it cannot be interrupted); at most that call and its own queued release() remain.
- **Experimental visual detection** stays off by default (`PictureVisualGate.DEFAULT_ENABLED = false`).
- **Tests:** release name plus a positive visual verdict (every confidence) stays FILENAME/MEDIUM and is not Anime4K-eligible; a busy worker refuses repeated new work with no queue growth; a cancelled caller's queued job is removed and never runs; default-off gate.

## Post-b7 consolidated assignment · 22 December (PR 179)
b7 = `14f3763` plus a workflow-only pin; b6 = `14e88e1`. Owner decisions (22 Dec): RayNeo-style minimize approved; b8 may carry restricted test service keys, delivered privately and encrypted, but b8 is not yet authorized; the Add Folder failures were in glasses mode and a tablet-only retest is pending.

### Root causes found
- **G-b7-1 Glasses window released whenever CineVault left the foreground** (`SharedCineVaultExternalRuntime`, a November rule). This one cause explains the tablet screen appearing in the glasses on minimize (WP2), the library flash on returning from details (WP2: the glasses copy was rebuilt from its first route), the lost Add Folder result (WP10: the system picker backgrounded the app, so the glasses copy holding the picker launcher was destroyed), and Settings falling back to You & App (WP11). The earlier Add Folder fix (`1383e98`) only changed state inside that discarded copy.
- **G-b7-2 The b5–b7 test builds carry no online-service keys** (TMDB, OMDb, OpenSubtitles, SubDL are not injected by the test-build workflow), and the test app keeps separate data under its own application ID. Without online metadata, classification falls back to "Film — Safe fallback" (WP7), reference artwork is empty (WP9), and the subtitle providers fail (WP12). b7 therefore cannot judge these on real metadata.
- **G-b7-3 Native 3D split after the first frame (WP1):** under investigation, pending the device trace from Settings › About › Crash Log › Session.

### Phase A · glasses session retention (WP2/WP10/WP11, glasses mode)
- A glasses window that is already showing is kept while CineVault is only in the background: minimized, a system picker open, or the screen locked. Playback still pauses (`MainActivity.onStop`, unchanged). A new window opens only in the foreground, and finishing the app releases it. No glasses commands are sent and hardware stereo is not touched. Tablet dimming and keep-screen-on stay foreground-only, so the tablet remains independently usable.
- Android 12+ gives a Presentation its own window context, so it is expected to stay visible while the Activity is stopped. This is unverified on the Xiaomi Pad 7 with the RayNeo Air 4 Pro (physical check). The route trace now records `kept=`.
- Tests: `GlassesSessionRetentionTest`.

### Phase B · Settings, Audio Studio scrolling, controls auto-hide
- **WP11 Settings section (root cause identified, implemented):** the selected section lived only in the Settings screen's own saved state, so any rebuild of that screen restarted at You & app (the glasses copy rebuilt on return, picker return, navigation). The last section is now also kept for the app process (`SettingsSectionMemory`; section names only), and You & app stays the first-visit default. Tests: `SettingsSectionMemoryTest`.
- **WP4 Audio Studio scrolling after Reset All (root cause identified, implemented):** Reset All turns the master Enabled off. The locked, dimmed section then consumed every touch at the initial pass, including the vertical drags the window needs, so the window froze until it was reopened. Turning Enabled off in b6 had the same effect. The section still blocks every control, but now forwards vertical movement and flings to the window's scroll through nested scrolling. Audio algorithms, Peak Limiter and Reset All semantics are unchanged. Tests: `LockedScrollDeltaTest`.
- **WP6 Controls auto-hide (root cause identified, implemented):** the 14 December change (`8bb8522`) switched every player timeout off while the glasses were active, to keep projected Studios open, so the glasses controls only hid on an empty-space tap. Controls and top bar now hide after 9 s of inactivity on the glasses too. Cinema Void pad touches (which also drive the Halo) restart the timer, throttled to one bump per 400 ms. An open glasses panel or Studio, a menu, or a seek drag keeps the controls. Menu and Studio self-closing stays tablet-only. The HUD's visibility does not feed into picture geometry in this change. Tests: `PadGesturePolicyTest`.

### Phase B/C · classification evidence, look-at-the-film status, artwork, subtitle providers
- **WP7 Auto classification (root cause identified: G-b7-2; implemented):** the player now builds classifier evidence through one bridge, `pictureEvidenceFor`, which also tolerates fields Gson leaves null in cached records. `PictureLibraryIntegrationTest` runs realistic library records through the library-cache JSON round trip and the bridge into the single classifier, with no movie-name special cases:
  - a matched live-action film is Film from the Library;
  - Japanese animation is Anime, HIGH, and Anime4K-eligible;
  - Western animation is Animation;
  - TV genres joined with "&" still count;
  - an unmatched record without provider data, or no record at all, gives the honest fallback;
  - a release group alone stays MEDIUM and ineligible.

  Accuracy on device needs b8 with test service keys (physical verification pending).
- **WP8 "Look at the film" discoverability (implemented):** Picture Studio's title row shows one quiet status line while Auto is in use: off (with where the switch lives), waiting for 10 s of smooth playback, analysing, result with confidence (or "remembered" for a cached result), no clear answer, or skipped with its reason. A spinner shows only while it is working. The switch stays off by default and analysis behaviour is unchanged. Tests: `PictureVisualStatusTest`.
- **WP9 Reference artwork (root cause identified: G-b7-2; implemented):** the b7 test library had no poster URLs because no TMDB key was present, so the small muted fallback icon showed. The genuine no-artwork case now uses a clearer film mark, and the picture trace records `picture reference artwork=` (true or false only). Cached-only loading is unchanged.
- **WP12 Subtitle providers (implemented):** the search status now separates a missing key, a refused key (401/403, including OpenSubtitles "you cannot consume this service"), a busy provider (429), a server error or unreachable provider, and a genuine no-result, described per provider. Provider response bodies are no longer written to the Android log. Tests: `SubtitleProviderStatusTest`. The protected and HDR playback messages are not changed in this batch.

### Session diagnostics and automatic trace export (owner package, 22 Dec)
- **What b7 already had (verified in code):** a rolling session log (250 lines, saved privately only after the first glasses event), shown under Settings › You & app › About › **View Crash Log** › **Session** and **History**, with Copy, Share and Clear. Capture Studio's Record Trace kept traces privately in Capture Studio › History and Gallery. It stopped after 90 s, on backgrounding, or on display loss, and nothing went to Downloads. The owner could not find these, because the entry was labelled only as a crash log.
- **Now:**
  - The session log starts and is saved from app launch: 600 lines, the last few sessions kept in `noBackupFilesDir`, excluded from backup.
  - The About entry is renamed **Diagnostics** (crash log and session log), with View, Copy, **Export** (to Downloads/CineVault/Traces), Share and Clear for Crashes, Session and History.
  - A manual Record Trace carries the last 150 session events before Start (marked `[before]`). It keeps running through minimize, the folder picker and glasses unplug or reconnect until Stop, bounded at 20 minutes and 4,000 lines. Photo and video capture limits are unchanged.
  - On Stop, the trace stays in History and is also written through MediaStore Downloads, with no storage permission, as `Downloads/CineVault/Traces/CineVault_b<build>_Trace_<yyyyMMdd_HHmmss>.txt`. Capture Studio confirms the filename and location and offers **Open trace** and **Share trace**. A failed export keeps the private copy and says so.
  - Auto-save to Downloads is on by default only for private test builds (test application ID, or the Private test channel), with a switch in Capture Studio. Android 9 and older keep the private copy only. Background session logs are never auto-exported.
- **Coverage added:**
  - lifecycle create, start, resume, pause, stop and destroy;
  - display refresh rate alongside mode and timing;
  - **WP1 geometry**: one line whenever the glasses layout decision changes (window, per-eye size, dual, film, projected, packed, native stereo, video and UI eye output, UI duplication, Halo per eye, controls, scale), plus first frame, decoded or effect output size changes and surface layout (mode, packed, mask, resize, scale, surface size);
  - Studio panel visibility;
  - Audio Studio enable, reset all and locked-section scroll forwarding;
  - folder picker launch, result, permission, save and scan (counts only);
  - subtitle provider outcomes;
  - non-fatal errors as type and location only.

  The header carries build number, source SHA, device model and Android version. No names, paths, URLs, credentials, exception messages or frames.
- Tests: `TraceExportTest`, `GeometryTraceLineTest`.

### Capture Studio · Full Experience capture (owner package, 22 Dec)
- **Audit of the existing pipeline:** Screenshot and Record Video copied only the film's SurfaceView buffer, and refused to start whenever hardware 3D was on but the film was not in its full-frame layout. That is exactly the broken state WP1 needs recorded, so the existing pipeline could not capture the defect.
- **Now (one pipeline, two views):**
  - **Clean movie** is unchanged: the film alone, with the same safeguards.
  - **Full experience** copies the composed glasses window (controls, Cinema Void, Halo, Audio and Picture Studios, Subtitle Master windows, both subtitle tracks, visualizers, notices and errors) exactly as shown. Nothing is hidden or dismissed first. The film layer is placed underneath from its own buffer at its laid-out position.
  - Recording continues through geometry, window and controls changes, so splits, flicker and Halo movement appear in the video.
  - In hardware 3D: **Packed 3D**, the whole dual-eye frame with no extra scaling or eye conversion for screenshots, or **Left eye** / **Right eye**, a crop of that half. When the encoder needs a smaller size, video is fitted without changing shape (letterboxed).
  - Capture Studio states that this is the digital frame sent to the glasses, not the optical view.
- **Safeguards:**
  - Secure windows and Kids profiles are never captured, and restricted and Secret items are excluded as before.
  - Protected (DRM), HDR, remote and non-local films are never copied: their area stays black.
  - Only the glasses window is read, never the tablet or system notifications.
  - Buffers are reused per frame.
- **Composite detail:** if the window copy reports the film area as opaque (it depends on the device), CineVault keys the film into pure-black window pixels within the film rectangle. True-black interface pixels over the film may then show film. The trace records `capture full composite=alpha|key`.
- **Names and delivery:** files are named `CineVault_b<build>_<Clean|Full|Full-Packed|Full-Left|Full-Right>_<yyyyMMdd_HHmmss>_<4 hex>` (PNG or MP4), auto-saved to the device Gallery when eligible, and kept in Capture Studio History with the existing preview and Share. The session log records `capture … view=<mode> wallClock=<ms>` and frame counts, so a recording lines up with the diagnostics timeline. "Attach trace" still saves a trace alongside.
- Physical verification pending: whether the Presentation window copy includes or punches out the film on the Xiaomi Pad 7, and the recording frame rate at 3840×1080.
- Tests: `FullExperienceCaptureTest`.

### WP5 visualizers and WP12 protected/HDR playback review
- **WP5 (root cause identified, implemented):**
  - **Cause:** each of the 32 spectrum bars read a single FFT bin on a linear frequency scale, so bars beyond the first few sat in near-silent high frequencies. Bars could reach only 34% of a 184 dp panel, and Rainfall drops were 12 px by 1 px at 25% opacity.
  - **Spectrum:** bars now use log-spaced bands (the RMS of each band's bins) with an adaptive range that follows a slowly falling recent peak. A floor keeps silence dark, so there is no invented activity.
  - **Panel and rain:** bars reach 62% of a taller 248 dp panel. Rain is sized to the panel and density (64 drops, 1.6 dp, 7.5% of height).
  - **Unchanged:** audio processing and the environment artwork.
  - Tests: `NightCitySpectrumTest`. Physical verification pending.
- **WP12 protected and HDR review (code paths mapped):**
  - **Hardware 3D:** a 3D eye stage that cannot copy the film (DRM, HDR signal, no picture engine) masks it black and shows a reasoned notice (`GLASSES_3D_BLOCKED_TITLE`: copy-protected / HDR / engine unavailable, plus "switch to 2D").
  - **2D:** HDR uses the passthrough route with no effects.
  - **Errors:** all player errors were already traced (code and cause types). DRM errors (6000–6008) and picture-processing failures (7000/7001) previously fell through to the raw exception text. They now say why, and for effects, what to do.
  - **Open:** sound-only HDR and the black screens on Weapon and Transformers need the b8 trace (first frame, output size, route and error lines) to tell decoder, surface and route failures apart. Not claimed fixed.
  - Tests: `PlaybackErrorFormattingTest`.

### Phase D and documentation (22 Dec)
- RAYNEO_FEASIBILITY.md gains a post-b7 section for XRGF39 firmware 20260110: no public changelog was found; RayNeo documents a two-button 3D switch and its companion app; retail specifications give 3840×1080 3D at 60–120 Hz; no public Air 4 Pro control API exists (RayNeo SDKs target the X3 Pro). It also adds the read-only evidence guide and the capability table. No hardware commands were sent.
- TEST_CREDENTIALS_SETUP.md: the four provider accounts, credential types, the restrictions each provider actually supports (none offer app restrictions; separation and private delivery are the protection), and the `TEST_TMDB_TOKEN`, `TEST_OMDB_API_KEY`, `TEST_OPENSUB_API_KEY`, `TEST_SUBDL_API_KEY` and optional `TEST_FANART_API_KEY` secrets. Production secrets are untouched.
- GLASSES_ACCEPTANCE.md: post-b7 checklist P-1…P-15 (all unchecked). DEVICE_COMPATIBILITY.md: diagnostics and capture boundaries. AGENTS.md: permanent diagnostics, capture and test-credential rules.

### b8 private Universal build record (22 Dec)
- **Authorization:** owner, 22 Dec 17:55 (Apia). Source `cb9c4e3` (all five CI checks green), permanent test identity `com.sole.cinevault.test`, versionCode 8, Universal arm64-v8a + armeabi-v7a, in-place upgrade over b7.
- **Build:** `ci/private-b8-device` at `3d7e654` (owner-prepared), workflow "CineVault Test private b8 unsigned transfer". Run `50969270870` succeeded (the earlier run at `76f0546` failed and was superseded). It checks out and asserts the pinned source SHA, verifies the speech-library hashes, asserts the package, version and ABI inventory, and encrypts the unsigned APK to the b8 transfer certificate. Artifact `b8-encrypted`: one CMS package, 72,172,610 bytes, digest `sha256:f44bbc4c…f70f4`, retention until 23 Dec 04:16 UTC.
- **Provider acceptance deferred (owner decision):** no TMDB, OMDb, OpenSubtitles, SubDL or Fanart credentials were supplied, and the workflow asserts that no `local.properties` exists. Online metadata, artwork and subtitle provider acceptance (WP7 accuracy, WP9 posters, WP12 provider results) are recorded as **deferred**. The app reports each provider as not set up in this build. Production credentials were neither read nor changed.
- **Pending, outside this repository's agent session:** decryption with the b8 transfer key, signing with the permanent b7 test signer, and verification (apksigner certificate SHA-256 equal to b7's, aapt package and version, embedded source SHA `cb9c4e3`, APK SHA-256), then direct delivery to the owner's unshared My Drive with Drive checksum and permission checks. This session holds neither the transfer key, the signer nor Drive access, so it did not sign, re-sign or substitute any key. main, PR #179 and production Build 1986 are untouched.

## b8 corrective assignment · 23 December (PR 179)
b8 = `cb9c4e3`, Xiaomi 2410CRP4CI, Android 16, RayNeo Air 4 Pro XRGF39 firmware 20260110. Owner evidence: traces 230423, 004627 and 004937, Session 005158, History 005211, and the packed 3840×1080 and portrait screenshots. Protected b8 passes are listed in the assignment and must not regress. Exceptions are not counted as passes.

### P0 native SBS geometry (root cause identified in code, implemented)
- **Measured:** in the packed screenshots, Spider-Verse (half-SBS 1920×800) occupies exactly x 624–3216, y 140–940. That is one 2592×800 picture centred across the seam, so each eye gets 1296×800 instead of 1920×800.
- **Cause:** the native SBS chain is the single enhancement pass (`PictureShader`, layout 1). That pass returned its input size (1920×800) and letterboxed each eye to the film's 2.4:1 within the frame, assuming the frame would then be stretched across the surface. Once video effects are installed, however, Media3 1.9.0 draws the last pass onto the surface with a shape-preserving fit (`FinalShaderProgramWrapper`: `Presentation.createForWidthAndHeight(surface, LAYOUT_SCALE_TO_FIT)`), not a stretch. The 2.4:1 frame became 2592×1080, and the per-eye letterbox reduced it to 800 high. `PackedEyeGeometryTest` reproduces the measured rectangle from this model.
- **Why the first frame looked right:** it is drawn by the decoder before the effect installs, straight onto the FILL surface, so it is stretched to full width (and vertically distorted).
- **Why 2D mono was unaffected:** `MonoEyeVideoEffect` already outputs a frame shaped like the dual-eye surface.
- **Fix:**
  - **Surface-shaped output:** the native SBS pass now outputs the dual-eye surface shape through one shared helper, `PackedEyeGeometry.packedOutputSize`, also used by the mono stage. Each eye is fitted and centred in its own half: 1920×800 per eye at 100%, pillarboxed per eye for narrower films. Half-SBS expansion, disparity and eye swap are unchanged.
  - **Reuse only with the same shape:** the picture pass is reused only when its output shape is unchanged (`reusePicturePass` shape check), because Media3 sizes a pass only on install.
  - **Startup mask:** native SBS stays black until the eye stage is installed (`eyeStagePending`). It never applies to HDR, protected or failed cases, which keep their own notices.
  - **Held geometry:** the last valid eye shape is held through transient 0×0 reports (`heldAspect`).
  - **Trace:** now logs `eye stage sbs input= output=`, `eyes expected left= right=` rectangles, `held=` and `startupMask=`.
  - Eye geometry does not depend on controls, Studios, Halo, subtitles or pause.
- **Tests:** `PackedEyeGeometryTest` (b8 reproduction, per-eye rectangles at 2.4:1, 4:3, 95%, held shape, shared mono shape) and `StereoSurfacePolicyTest` (no reuse across a shape change). Physical L/R calibration is pending (b9).

### P0 enhancement toggle restart (root cause identified in code, implemented)
- **Cause:** for 2D on the glasses, Picture off removed the enhancement pass from the chain, and the reinstall test compared `enhancementInstalled` with `isActive`. Every toggle therefore ran stop/prepare (trace 004627, player 383521b4: install, video size 0×0, a new decoder and a new first frame, about 650 ms). During that gap the eye shape fell back to 16:9, which produced the brief resize.
- **Fix:** a verified-SDR glasses chain keeps the enhancement pass installed. Picture off makes the pass copy pixels unchanged (amount 0), so toggles change only live parameters. Untagged or HDR files keep the previous chain. The held eye shape also covers any remaining restart.

### P0 HDR in hardware 3D (deliberate guard kept; fallback implemented; tone-map investigational)
- **Evidence:** Spider-Man Brand New Day is Dolby Vision (`c2.dolby.decoder.hevc`), source 3832×1600, decoded 2712×1132, transfer 6, `protectedHdr=true`. This is the intended guard, not a decoder failure.
- **Research:** Media3 documents HDR→SDR tone-mapping (OpenGL API 29+, MediaCodec API 31+) for Transformer export. No documented, device-verified path exists here for live ExoPlayer playback through the eye stage. Copying PQ/HLG pixels to both eyes without colour management would be wrong. Both stay off until verified on the device.
- **Fallback:** one notice that names the kind (Dolby Vision / HDR10 / HLG / HDR) and the manual 2D step. Playback pauses once per film, so there is no black picture with sound and the position is kept. Pressing Play is respected, and no glasses mode command is sent. Trace: `hdr blocked in hardware 3D kind=… positionMs=…`.

### P1 items (implemented; physical checks pending in b9)
- **Audio Studio disabled scroll:**
  - b8 re-dispatched drags as nested scroll. The trace shows `audio locked section scroll forwarded`, yet the window did not move, so that path is replaced.
  - Locked controls now sit under a transparent shield. It is the top hit target, so the controls receive nothing. It consumes nothing, so the window's own `verticalScroll` sees every drag and fling, on the tablet and through Halo touches alike.
- **Subtitle delete dialog:** it was drawn before the Sub Deck (`PlayerImmediateOverlaySurfaces` came before `PlayerSubtitleStudioSurfaces`), so the deck covered it and took its taps. It is now drawn last in `PlayerOverlaySurfacesHost`.
- **Subtitle Master lower-left slide:** `DraggableStudioWindow` animated its first jump from the provisional offset to the rail anchor. The first measured placement is now instant.
- **Quick Connect:** the right-hand note took the title's width, which wrapped "Media Servers" onto three lines. The note now sits under the subtitle.
- **Audio route pill:**
  - Platform node names ("soc:qcom,msm-ext-…") are no longer shown. They become "External display / HDMI audio" (or Bluetooth / Wired / Phone speaker).
  - A device that reports its own RayNeo name keeps it.
  - The raw name appears in the trace only (`audio route raw=…`).
- **Damaged MKV (Age of Ultron):**
  - The error is Matroska "No valid varint length mask found". Recovery resumes 3 s, then 15 s past the spot, then stops.
  - It never resumes within 5 s of the end and never marks the film watched.
  - Trace: `extractor damaged element type= cause= container= positionMs= durationMs= attempt= action=`, with the cause stripped of paths, URIs and file names.
- **Capture during a trace:** Record Trace had shared the single capture slot, so Screenshot was disabled while a trace ran. It now runs independently with its own Pause/Stop. Screenshots and video taken meanwhile are written into it with file name and wall clock (`traceRunning=true`). In 3D, Packed / Left / Right are always visible, and choosing an eye selects Full experience.
- **Reconnect:** when the glasses leave in 3D during playback, `desired3d` is remembered. If they come back non-dual (b8: 1920×1080, dual=false), a prompt asks the user to switch with the glasses' own control. It clears when 3D is seen again or playback ends. No HID or USB command is sent.

### P2 offline Picture Auto (implemented; judged on b9 traces)
- **Audit:** the half-SBS eye was measured squeezed to half width (960×800 representing 1920×800). That doubles every horizontal gradient, which inflates the "ink outline" and grain signals.
- **Fix:** half-packed eyes (SBS frame under 2.6:1, TB over 1.2:1) are restored to their true shape by doubling pixels. Full packing is unchanged.
- **Logging:** `picture visual frames classifier=3 layout= halfPacked= rejectedBy={…} frames=[vote(noise ink uniform)…]`, plus `classifier=` on the verdict line.
- **Reanalysis:** `CLASSIFIER_VERSION` 3 gives each film one fresh analysis on its next play. There is no manual re-run button yet.
- **Defaults:** the experimental default stays off. Anime4K is still never chosen from visual or release-group evidence alone.
- **Requested vs active:** an On switch that can't run now reads "Requested · not active · <reason>" instead of "Not available".

## b9 physical review → b10 corrective work · 23 December (PR 179)

Baseline b9 = f768539 (owner: 81 pass / 6 fail / 6 skipped / 1 pending). Status words: **owner PASS** = physical b9 result; **CI PASS** = unit/lint/build only; **diagnostics only** = logging added, cause not yet proven; **unsupported** = deliberate limit; **open** = not done.

Kept unchanged (owner PASS in b9): native 3D geometry (PictureShader / PackedEyeGeometry, no forced FILL), Halo/HUD alignment in native SBS, Audio Studio scroll, Subtitle Master position and delete z-order, Quick Connect, capture during trace, ordinary 2D, settings, environments. One player, one decoder, one external Presentation.

| Item | Evidence | Cause (proof level) | Change | Status |
|---|---|---|---|---|
| B10-01 DV blocked in 3D | 1000247525; 031057 L385-423, 589-620 | Controls split per eye only when *packed* (`fullFrame3d = dualEyeVideo`), masked film is not packed — **proven in source + screenshot**. Guard pause memory lived in the composable — **proven in source**. Reconnect prompt ignored that the film can't play in 3D — **proven, trace L620** | `ExternalPlayerHudState.perEyeHud` (packed or masked) for controls, menus, dock; `Blocked3dSession` (one guard pause per viewing, held through 0x0); a film incompatible with 3D never sets or shows "return to 3D". No inference from reconnect timing | CI PASS, physical pending |
| B10-02 A/V sync | owner: sound ahead of lips; 031057 L408 single WriteException | **Not proven.** No b9 measurement | `AvSyncProbe` + trace lines (`av sync` processing offset, drops, underruns, audio track encoding/offload/tunneling, start lag, speed). Flash/beep test clips (2D and SBS) given to owner. No delay or decoder change | diagnostics only |
| B10-03 details flicker / exit | 031445 L106-151 | **Not proven.** Display changes with no window geometry logged | Presentation logs each distinct display change vs its window size, generation, lifecycle; re-measures once on a real mode change. Explicit exit in 3D logs and reminds to switch the glasses to 2D. Process death and Android's own mirror are out of the app's control | diagnostics only + small fix |
| B10-04 audio pill | 031057 every open: requested HDMI, selected Tablet | Pill showed the *selected* route, never the actual sink — **proven in source** | Pill uses `AudioManager.getAudioDevicesForAttributes` (Android 13+); trace `audio route selected=… actual=…` | CI PASS, listening check pending |
| B10-05 capture | 031057 L73-79, 109-112; 1000247524/27 | `AppGlassesSession.openCapture()` closed player panels — **proven in source**. Black film areas: film layer dropped silently — **reason not yet known** | Capture opens without closing glasses Studios. Compositor reports `film=drawn / excluded / no film view / film not in this window / copy failed n` in trace and status | CI PASS; fidelity diagnostics only |
| B10-06 Look at the Film | no visual lines in b9 traces | Not-started paths (manual content, enhancement off, switch off) were silent — **proven in source**; b9 sessions mostly `preset=OFF` | Every start/not-start traced with reason and classifier version; stopped-early keeps frame counts; one owner "Look again" per title per session (forgets that film's cache entry). Default stays off; no title rules | CI PASS, physical pending |
| B10-07 Promare stall | 1000247531, 7532 | **Unknown**; no stall lines in b9 traces | Trace `buffering start/stuck/end` with position, buffer, intent, state, source scheme only. Overlay no longer says "slow drive or connection?" | diagnostics only — open issue |
| B10-08 remove folder via Halo | 031445 L155-159 | Halo pointer moves ~130 px during a 620 ms hold, always exceeding long-press slop — **proven from trace values** | Tap opens the same confirmation; hold still works; removal unregisters only | CI PASS, physical pending |
| B10-09 safeguards | 7523/7530 | SBS film in hardware 2D shows the packed frame plus the existing "switch to 3D" notice | Regression tests for per-eye HUD; a one-eye 2D view is a feature, left **open** | CI PASS |
| RayNeo automatic 3D | — | — | No commands, no USB access, no hidden APIs | R&D only, unchanged |

### Pre-b10 hardening · audit disposition (R01–R12)

Source for R-items: the b9→b10 master assignment's B10-09 summary (the full independent register was not supplied). R05–R07 are not among the retained items listed there.

| Item | Recommendation | Disposition | Where |
|---|---|---|---|
| R01 | Separate source geometry from post-effect output; handle late size changes and 0x0 | **Implemented** (b8/b9: `PackedEyeGeometry`, held aspect, startup mask); b10 adds a CPU port of the shader's SBS mapping tested pixel by pixel | `SbsShaderSamplingTest`, `PackedEyeGeometryTest` |
| R02 | Generation checks; freeze correct b9 behaviour before changing anything | **Implemented**; b9 geometry untouched, regression tests added | `PerEyeHudTest`, `StereoSurfacePolicyTest` |
| R03 | One logical coordinate mapping for subtitles, controls, Halo | **Partially implemented**: masked 3D now uses the same per-eye split Halo already used (B10-01). No wider refactor | `ExternalPlayerHudState.perEyeHud` |
| R04 | Lease/generation, lifecycle, one surface owner | **Implemented** for the film owner; b10 hardening extends it to session hooks: a disposed player no longer clears next/previous, sync offset or the playback service owned by a newer player | `ownsPlayerSlot`, `PlayerSlotOwnershipTest` |
| R08 | Capture evidence labelled truthfully | **Implemented** (film-layer reason in trace and status) | `filmLayerStatus` |
| R09 | Route evidence and bounded recovery | **Implemented**: actual media device, one audio-sink repair, two-step container skip, buffering facts. A/V start lag now uses the wall clock Media3 reports | `OutputPanel`, `PlayerDecoderAnalytics` |
| R10 | Verified head tracking / calibration | **Deferred** (excluded from b10) | — |
| R11 | Nullable commands, modal focus, no click-through | **Partially implemented**: subtitle delete dialog on top (b9 pass); Capture no longer steals the glasses Studio | `CaptureCoexistenceTest` |
| R12 | Profile before extracting duplicated code | **Not justified now**: no extraction done without profiling | — |

Coverage levels: all new tests are **JVM unit tests run by CI** (`./gradlew test`). The shader test checks the sampling math, not the GPU. Instrumented tests compile in CI but are not run (no emulator). Everything optical, audio timing and Halo feel is **physical-only** (b10 checklist).

## b10 physical review → b11 stabilization · 25 December (PR 179)

Baseline b10 = 3371448 (owner: 100 pass / 9 fail / 10 skipped / 3 pending of 122; skipped and pending are not passes). Evidence: traces T1 (173451), T2 (181101), T3 (181409) and screenshots 1000247554, 7565–7574, kept private and outside the repository.

| Item | Evidence | Cause (proof level) | Change | Status |
|---|---|---|---|---|
| B11-01 details flicker | T1 36–73: one remove/add per hardware switch, new presentation at the right size, no loop | Fresh glasses copy published its default Home before following the tablet (`MainActivity` route effects): **proven** by a test over real route rules and session state (b10 behaviour loses the film page in some orders). The sustained flicker itself: **not proven** | Glasses copy adopts the session page on first publish (`shouldAdoptSessionRoute`). Diagnostics: route publish/follow/adopt (hashed), churn alarm, host configuration changes, window focus, tablet display mode/refresh | Route retention CI PASS; **flicker OPEN** |
| B11-02 Promare stall | T2 2759–2795: buffered frozen 111540 ms for 32 s, no error, ended by disposal | Loader made no progress; DefaultLoadControl byte cap ruled out on Pad 7 budget; blocked read vs idle reader **unknown** | `PlaybackIo` bytes (playback vs seek indexer) and longest waiting read; loading flag; Media3 load errors (type only); seek-index use; 5 s samples. Rolling no-progress timer (restarts at the last playback or buffer advance). One automatic same-player re-prepare at the same spot after 15 s without progress; the retry gets its own 15 s window, then pause with a Retry / Back panel. One automatic retry per spot per film. Cancelled by pause, seek, remote playback, a replaced player owner, close or new title | Recovery CI PASS; **cause OPEN** |
| B11-03 exit in 3D | owner fail | Since Android 12, Back on a root launcher activity backgrounds instead of finishing, so the b10 `onStop` reminder never ran: **confirmed** (MainActivity is the launcher root, targetSdk 36) | Pre-exit panel while the glasses report 3D: steps, Cancel, Exit anyway (finishes the activity). Clears itself if the glasses go 2D. Late toast removed | CI PASS, physical pending |
| B11-04 Picture Auto | T2: 12 cache hits, 8 inconclusive replayed | Weak results cached forever; early lookup before the format was known: **proven in source** | Weak/inconclusive expire after 3 days; Look Again bypasses both cache reads; analysis waits for the real format; raw pixel status labelled experimental, fresh/remembered, two lines | CI PASS; **classifier upgrade OPEN** (no lawful corpus) |
| B11-05 regression | T3 82–93 one write error, one retry | Existing bounded repair works | Tests only: per-owner audio repair, Capture with Subtitle Master, delete dialog, Sub Deck anchor | CI PASS (device tests compiled, not run) |
| B11-06 Subtitle Master jump | owner observation | Anchored window was bottom-aligned from its own height, so each tab of a different height moved the top, with a 250 ms slide: **proven in source** | Top edge locked while anchored (moves up only when needed), no replayed slide; Sub Deck only; unused anchor parameters removed | CI PASS, physical pending |
| B11-09 panel | — | — | Reusable `CineExperiencePanel` used by B11-02 and B11-03 | Foundation only |
| B11-07 / B11-08 / Phase C/E | — | — | Moved to b12 (owner accepted 25 Dec); requirements below | Deferred, not cancelled |

## b12 requirements register · deferred from b11 (owner accepted 25 Dec)

These were approved in the b11 assignment and deferred so b11 stays a stabilization build. They are deferred, not cancelled. The approved requirements are kept here in full. Audit the live code before starting each one. The architecture rules still apply: one CineVault, one authoritative ExoPlayer and playback session, one grouped poster per movie, one consistent interface, no RayNeo hardware commands, no parallel decoder, no unnecessary dependencies, no broad rewrite. Foundation already landed in b11: `CineExperiencePanel` (B11-02 recovery, B11-03 exit).

### B12-01 · Seamless guided hardware mode transitions (from B11-01 / Phase C)
- When the glasses physically switch between hardware 2D and 3D: preserve the existing session; keep the selected movie or current library screen; preserve playback position, tracks, subtitles and FX; keep the tablet interface stable; avoid unnecessary navigation and activity recreation.
- Reattach the Presentation when Android reports a valid external display; validate display geometry before rendering; restore the right 2D or per-eye 3D interface.
- Optional illustrated preparation message before a switch. Direct physical switching must also work without the preparation button.
- Respect Android's mirror-display permission request. Never bypass, auto-accept, impersonate or imitate it.
- A brief hardware blackout may be unavoidable; persistent tablet flicker is not. The B11-01 flicker finding stays OPEN until confirmed on the device.
- Illustrated transition, compatibility and recovery dialogs. Never report a successful switch unless it is known.

### B12-02 · Dedicated 3D Cinema category and first library tile (B11-07)
- A 3D Movies category alongside Movies, Shows and Folders. A premium 3D Cinema tile first in the Movies library whenever native 3D movies exist. Both open the same virtual collection.
- Show the real number of native 3D titles, existing posters and metadata, each grouped movie once. Include movies with at least one identified native stereo version.
- Browsable with or without glasses; search and sorting; filters for recognized formats (Half-SBS, Full-SBS, Top-and-Bottom) where supported. Opening from the collection prioritizes the native 3D version. Updates automatically after library changes.
- Never duplicate or move files. Use existing metadata, validated filename detection and user-confirmed stereo information. Never classify 2D as native 3D because the glasses are in hardware 3D, and never treat every wide video as SBS. Manual stereo-format correction where needed. No expensive full-library decoding; reuse the existing library indexing.

### B12-03 · Grouped movie version selector (B11-08)
- Keep one poster per movie, with every distinct version individually accessible and playable (example: Into the Spider-Verse 1080p 2D, 1080p Half-SBS 3D, 4K HDR 2D) through a premium version selector.
- Show verified details where available: 2D or native 3D, stereo packing, resolution, video codec, HDR / Dolby Vision, audio format, file size, availability.
- Recommend by viewing environment: tablet → 2D; glasses hardware 2D → 2D; glasses hardware 3D → native 3D; 3D Cinema collection → native 3D first. Never override the user's explicit choice.
- One version only: keep the current simple Play. Native 3D chosen in hardware 2D: use the safe illustrated switch-preparation flow (B12-01).
- Preserve source identity, permissions, history, preferences and metadata. Removing a 3D source updates the collection without removing an available 2D version. Removing a library folder never deletes original files.
- If a database migration is required, implement and test it without loss of existing user data.

### B12-04 · Version-specific resume behaviour (B11-08)
- Keep a resume position per version. Never blindly transfer timestamps between different cuts or editions.
- Continue Watching, history and watched state stay correct per movie and per version; migration of existing resume data is tested on disposable fixtures first.

### B12-05 · Expanded premium illustrated experience dialogs (B11-09 / Phase E)
- Progressively replace important plain-text messages with one reusable CineVault component (extend `CineExperiencePanel`, no separate implementations): metallic panels and borders, existing amber, cyan and purple accents, meaningful icons, clear type, restrained motion, concise steps, relevant actions.
- Initial uses: glasses connected; hardware 2D/3D transition; physical switching instructions; display reconnection; return-to-2D exit (done in b11); Dolby Vision compatibility warnings; buffering and recovery (done in b11); capture saved or unavailable; folder removal; subtitle confirmations.
- Compact notifications for minor events, interactive dialogs for important decisions. No unnecessary interruptions, excessive effects or clutter.
- Preserve per-eye rendering in hardware 3D, Halo and touch, accessibility and readable text, modal focus and input routing, phone and tablet layouts, reduced motion and performance budgets. Never report success (switch, recovery, file saved) unless known. Never imitate Android system permission dialogs.

## b11 physical review → b12 · 26 December (PR 179)

Baseline b11 = f80ff07 (owner: 76 pass / 2 fail / 19 skipped / 3 pending; skipped and pending are not passes). Evidence: b11 trace 230207 (2,955 lines), owner screenshots and recordings, kept private and outside the repository. The b12 assignment (A2) supersedes the B12-01..05 register above and adds B12-06..16.

| Item | Evidence | Cause (proof level) | Change | Status |
|---|---|---|---|---|
| B12-07 loudness analysis on main | trace 1544: main queue stalled 2001 ms in MediaExtractor.seekTo | `PlayerSessionLifecycle` ran the whole window decode (open, seek, decode loop, close) on the main dispatcher; only the LUFS maths moved off it: **proven in source** | Decode on IO, maths on Default, gain applied on main only if the request is still current for the same file and player (`LoudnessAnalysisGate`); a replaced request finishes in the background and is discarded; trace line `loudness analysis outcome= durationMs=` | CI pending; not proven related to Promare |
| B12-08 Halo scrub | 1000247587.mp4: pointer and seek marker apart during continuous scrub | `HaloPlayerActionBridge` re-classified every move from the start point; reversing passed through the dead zone, cancelled the pending seek and handed the drag to the pointer: **proven in source** | The first armed kind (seek, brightness, volume) owns the drag until the finger lifts or the drag is cancelled | CI pass (lock). Follow-up: frames 6/9/12/15 s of 1000247587.mp4 show the pad-relative preview (−41:18, −01:32, −45:08) a fixed distance from the absolute Halo pointer: the pad seek moved the thumb by finger travel from the start position while the pointer is placed where the finger is (**proven**). In the glasses the thumb and preview are now placed under the pointer on the measured projected track (`HaloSeekGeometry`); release commits the previewed value; tablet or unknown geometry keeps the relative seek | co-movement CI pass at e515007; physical both eyes |
| B12-06 trace auto-save | b11 Capture Studio screenshot: "Trace saved privately" while the Downloads box shows ticked; shared trace is the private copy | "Saved privately" only appears when the export is skipped (a failed export says so). The private-build check matched only `…​.test`, not the `…​.testb4` test package, so the default depended on the build flag; whether the box was ticked before that trace is **not established**. No checkpoint, recovery, restore of a stored "off" or persistent latest-trace record existed: **proven in source** | Private test = channel or `.test…` package. One-time restore of the default for private test builds (an opt-out chosen afterwards is kept). Public file uses the collision-free private name. Atomic private checkpoint every 4 s by one IO writer; a dead process's checkpoint becomes a normal private trace (History: interrupted, saved) and is exported on the next Capture Studio or Diagnostics open. Latest trace (exact path or private-only) persists per profile with Open, Share latest, Open Traces folder, or Retry; shown in Capture Studio and Settings › Diagnostics. Session log records `trace exported downloads=true/false/off` | CI pending; physical: start/stop on tablet and glasses, file visible without a chooser |
| B12-10 Output in the glasses | 1000247596.mp4: no projected Output panel | `PlayerLeftPills` → `AppGlassesSession.openOutput` → host-only `OutputPanel` (AlertDialog on the tablet): **proven in source** | The projected pill opens the same route controller's selector inside the glasses player through the projected window stack (per-eye, Halo/Back close it); the tablet entry still opens the tablet sheet. Capture on the tablet no longer closes a selector open in the glasses; stale close tickets can't dismiss a newer one | CI pending; physical 2D and per-eye stereo |
| B12-11 Sub Deck resize | owner: abrupt short/long tab change; trace 1801/1934/2010/2155 top steady | Tab `Crossfade` measured old and new tabs together, so the height jumped twice per switch: **proven in source** | One tab measured at a time; panel height animates 200 ms (`animateContentSize`, snap under reduced motion); b11 locked top kept | CI pending; physical alternation ×10 |
| B12-12 Promare / Picture | b11 trace: no 15 s stuck sample, no automatic retry; brief (≤1 s) buffering only; 31× "Picture enhancement is off"; owner films report `codec=HEVC bits=null` | Stall cause **OPEN**, recovery **not physically verified**; b11 rolling policy unchanged. Picture: untagged HEVC whose bit depth isn't reported can't be proven SDR, so the fail-closed guard blocks it with the same text as real HDR: **proven in source**; which guard hit the owner's Promare test is **not established** | Guard unchanged. Reason now says "HDR source" or "Colour format not identified (bit depth not reported)"; trace `picture availability unavailable reason=hdr/unknown-colour/resolution/locked` | CI pending; physical: note the Picture panel reason on Promare |

### B12-14 Cinema Void control inventory (b11 source, before any UI change)

Source: `glasses/PlatinumPad.kt` (main face) and `glasses/AppCinemaVoidPad.kt` (expanded options and the no-film face). Every control below keeps its handler and state owner; only where it appears changes. Nothing is deleted.

| Old control (b11 location) | Actual function | State owner | Other consumers | New location (A2) | Regression test |
|---|---|---|---|---|---|
| Top "Use Tablet" key | Hand the tablet back (`selectTablet(true)`) | `AppCinemaVoidPad` | five-finger spread | Rail · Use Tablet / Use Phone (form-factor label) | five-finger and key both return |
| Top "Swap Eyes" key (film, swap available) | `StereoModePrefs.setSwapEyes` per title | `StereoModePrefs` (prefs per path) | per-eye renderer, 3D panel note | 3D Cinema panel · Eye Swap | per-title persistence; geometry unchanged |
| Top "Zoom" key → expanded options | Opens the film-transform options | `adjust` flag | — | Rail · Screen Size | panel opens/closes, one panel at a time |
| Top "Keyboard" key | `GlassesKeyboardState.toggleManual()` | `GlassesKeyboardState` | text fields in the glasses | Rail · Keyboard | toggles as before |
| Top "Audio Output" key | `session.openOutput()` (tablet sheet) | `AppGlassesSession` + `CineAudioRouteController` | player pill (B12-10) | Player Output pill (projected); tablet fallback kept in Settings › Audio when no film plays | route chosen from both entries |
| Top "3D" key → packing pills | `StereoModePrefs.selectPacking` per title, then viewport reset; **closed the menu** | `StereoModePrefs` | player, library badge | Rail · 3D Cinema panel (stays open on selection, B12-16) | selection persists per file; panel stays open |
| Title "CineVault │ Cinema Void", "Glasses Connected ●", battery | Header text, static connected label, battery % (60 s poll) | `PlatinumPad` | — | A2 header: title left, sunglasses status centre (real connection state), time · date · battery right (B12-13) | locale/12–24 h/rollover; status colours |
| Left Zoom column (In/Out, drag rail, %) | Film: `ExternalViewportSessionState.size` 50–200 %; no film: `GlassesScreenSize` 75–100 % | `ExternalViewportSessionState`, `GlassesScreenSize` | pinch zoom | Screen Size readout + Advanced (fine −/+ and slider for the film; glasses screen size separately) | pinch unchanged; both stages reachable |
| Right "Screen" column (Fit/Fill/Original) | `view.reset()` / `view.select(FILL/ORIGINAL)` | `ExternalViewportSessionState` | per-eye geometry in 3D | Screen Size · Auto Fit / Fill / Original (+ Stretch) | modes apply in 2D and stereo as before |
| Expanded: Auto Fit, Fill, Original, Stretch | as above, plus STRETCH | same | same | Screen Size | same |
| Expanded: zoom slider, −, + | fine film zoom | same | pinch | Screen Size › Advanced | value matches readout |
| Expanded: Back / Middle / Front row | `view.size(.70 / .85 / 1.0)` | same | — | Screen Size seat presets | each preset value |
| Expanded: ← → ↑ ↓ | `view.applyPadGesture` pan ±3 % | same | two-finger pan | Screen Size › Advanced | pan steps unchanged |
| Expanded: "2-finger hold · N×" | cycles the speed-hold rate used by the two-finger hold | `holdRate` (pad) | `haloSpeedHoldGestures` | Guide (explains the gesture) + Screen Size › Advanced (rate); two-finger Back unchanged | rate cycles; hold speed restores |
| Expanded: "Display: auto/forced/off" | `GlassesDisplay3d` auto-detect / force | `GlassesDisplay3d` | renderer, HUD, capture | 3D Cinema panel › hardware display (separate from source packing) | three states cycle as before |
| Expanded: glasses size capsule (−, reset, +) | `GlassesScreenSize` (whole glasses picture 75–100 %) | `GlassesScreenSize` | no-film face, app UI on glasses | Screen Size › Advanced · Glasses screen size | value persists |
| Swap Eyes availability note | explains why Eye Swap is unavailable | `ExternalPlayerHudState` | — | 3D Cinema panel, under Eye Swap | text per state |
| Bottom Capture key | `session.openCapture()`, shows capture indicator | `GlassesCapture` | tablet Capture Studio | Rail · Capture Studio (with active REC/TRACE badges) | indicator reflects real state |
| Bottom gesture hints (auto-hide 12 s) | static legend | `PlatinumPad` | — | Guide | gestures unchanged |
| Bottom "Guide" key | toggles `CinemaVoidGuide` rows | `PlatinumPad` | — | Rail · Guide (illustrated cards incl. Eye Swap and hardware switch) | opens/closes |
| No-film face: size capsule, Display pill, "Back to Glasses", Capture | same handlers as above | same | — | same panels; "Back to Glasses" stays on the tablet-mode face | unchanged |
| Gestures: one finger Halo, two-finger tap Back, pinch zoom/pan, five-finger return, speed hold | `CinemaVoidControllerSurface`, `fiveFingerReturn`, `haloSpeedHoldGestures` | pad | player | unchanged; right side becomes the uninterrupted pad | existing Halo tests + device |
| B12-09 reverb | 1000247590/91.png: Small Room selected, "6 effects enabled by Android", owner hears no change | Reverb code unchanged since before b9 (not a b11 regression). Android documents PresetReverb as an output-mix **auxiliary** effect a player must attach to with a send level; b11 inserted it on the playback session, never attached a send and never read the preset back: **proven in source** (audibility: device-only) | Owner-approved install-time MODIFY_AUDIO_SETTINGS for this use only. Output-mix PresetReverb created only when a preset is wanted; taken only when CineVault has control (another app's effect is never changed); preset read back; Media3 `AuxEffectInfo` send attached to CineVault's player only; zero send and release of our instance on None, Studio off, owner handover, audio-sink rollback and release. Audio Studio shows Applied / another app controls it / unsupported / rejected. Insert path removed (no double reverb). Passthrough/offloaded audio cannot be fed (Android limit) and reports nothing applied | CI pass at 7caa93b; physical: every preset on PCM routes, Adaptive on/off, lip sync |
| B12-16 stereo evidence (part 1) | Owner screenshot 1000247619: file "Avengers Endgame.mkv", parent folder contains "Endgame 3D", 1920×1080 HEVC; Auto showed two images, manual Half SBS correct and remembered | `rememberTechnicalMedia` passed only the file's last path segment and title to detection, so the parent folder was never seen; a bare "3D" word carries no layout, so `detect` returned 2D: **proven in source** (container StereoMode absent is the owner's observation) | One canonical `StereoPlaybackDetector.classify`: Confirmed (saved choice) › Detected (container StereoMode, or file marker with agreeing dimensions) › Likely (file marker alone, or folder marker) › 3D layout unknown (bare "3D" in file or folder) › Conflicting › Ordinary 2D. Playback decisions unchanged (no forced layout); one-time notice in hardware 3D for uncertain files, remembered per file; 3D panel shows source evidence apart from the glasses' hardware mode and stays open on selection. Trace: `stereo evidence=KIND suggested=MODE` only | CI pending (293071f); physical: owner file in 3D, notice once, choose, cold reopen |
| B12-13 / B12-14 A2 shell | owner-approved A2 layout; before-state screenshots 1000247607–617 | — (design) | Header: "CineVault │ Cinema Void", sunglasses mark (green only when the display is connected **and** a Presentation is showing, amber connected but not drawing, grey disconnected; accessible name), local time · full date (compact when narrow) · battery, updated at the minute boundary with the device locale/12–24 h/time zone. Left rail sized to its labels: Screen Size (fit · %), 3D Cinema (layout or hardware mode), Capture Studio (cyan, red with live indicator while recording), Keyboard, Use Tablet/Use Phone, Guide. Panels open inward, one at a time; the right side is uninterrupted Halo pad. Removed from the face only (handlers kept, see inventory): top key row, left zoom column, right Screen column, bottom gesture legend (now Guide), Audio Output (player pill + Settings fallback). Screen Size panel: Auto Fit/Fill/Original/Stretch, Back/Middle/Front row, Advanced: film zoom 50–200 % slider and −/+, pan arrows, Reset picture, glasses screen size 75–100 %, two-finger hold rate. 3D Cinema panel: source evidence, six layouts, Eye Swap (or why unavailable), glasses hardware mode | CI pending; physical: both form factors, no touch leakage, every inventory row |
| B12-15 Capture Studio | before-state 1000247607–09: repeated action rows above the tiles, layout shifting, "Video excludes Halo and menus" beside a Full Experience description | Copy contradicted the source: both screenshot and video use the Full Experience compositor in that mode (**proven in source**); the default mode was Clean | Each new opening starts in Full Experience when idle (an active recording keeps its mode). Main face: three fixed-size tiles (Screenshot, Record Video, Record Trace); an active Video/Trace tile shows its indicator (red ● REC / cyan ◆ TRACE), mm:ss from the existing clocks, Pause/Resume and Stop inside the tile; compact Gallery, History, Settings; one reserved status line. Settings holds mode and eye (locked while recording), Gallery/Downloads saving, resolution, attach trace, latest-trace actions and corrected help. Capture engine and trace recorder untouched | CI pending; physical layout and concurrency |

#### B12-15 capture concurrency (source-derived; b11 → b12 unchanged)

| Combination | b11 | b12 | Notes |
|---|---|---|---|
| Trace + Screenshot | supported | supported | trace notes the file name |
| Trace + Video | supported | supported | independent pause/stop |
| Screenshot while Video records | not supported (silent no-op) | not supported, tile says "Unavailable while video records" | one frame/clip slot (`GlassesCapture.active`) |
| Video while Screenshot saving | not supported | not supported | same slot |
| Pause/stop Video while Trace runs | trace continues | trace continues | separate flags |
| Pause/stop Trace while Video runs | video continues | video continues | separate flags |
| Close / reopen Studio | nothing stops | nothing stops | `open` only |
| Minimize / reconnect | trace continues; video stops on display loss or backgrounding | same | existing lifecycle |
| Formats | Full Experience, Clean Movie, Packed, Left, Right | same | |

#### b12 continuation, 26 December (ba3ba129 onwards)

B12-02, 03, 04, 05, 17 and 18 are implemented and pass CI; B12-19 research is done. Status, commits, evidence and the interim challenge review are in PRISM_PROGRESS.md. Physical checks are still pending for all of them.

### Post-challenge corrective work

[Consolidated issue register](CORRECTIVE_REGISTER.md) tracks CV01–CV22. Physical acceptance and signing are separate decisions.

### CineVault 2.5 corrective work
[Integration evidence and open gates](CV25.md) tracks B14-01 to B14-13, the passive Test Lab subset and controlled calibration. Preserve b14 and private owner records. No candidate release until deployment authorization, provider configuration, capture and display acceptance gaps are resolved.
