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
