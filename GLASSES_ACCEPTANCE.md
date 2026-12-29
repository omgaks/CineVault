# CineVault Glasses Mode: device acceptance

Nothing here counts as working until it is marked PASS from a real device.
Status values: `NOT TESTED`, `PASS`, `FAIL` (add a note). Update the Build and Date when you test.

Reference hardware — RayNeo glasses with Xiaomi Pad 7 first, then Vivo X300 Pro.
Tester: Ash. Build (versionCode): ____  Date: ____

## A. Connect and first run
| # | Check | Status | Notes |
|---|-------|--------|-------|
| A1 | Plug glasses in: intro appears on the glasses, controlled from the tablet (Settings > Glasses Mode > Show intro again brings it back), app does not crash | NOT TESTED | |
| A2 | Calibration card shows (Settings > Glasses Mode > Recalibrate brings it back), can finish it, and also closes by itself after ~25 s or via "Skip for now" | NOT TESTED | |
| A3 | Glasses show the same app as the tablet (home, tabs) | NOT TESTED | |
| A4 | Tablet becomes the Cinema Void touchpad with guide visible | NOT TESTED | |
| A5 | Unplug glasses: tablet returns to normal app, no crash | NOT TESTED | |

## B. Halo pointer and browsing
| # | Check | Status | Notes |
|---|-------|--------|-------|
| B1 | Dragging on the tablet moves the Halo pointer on glasses | NOT TESTED | |
| B2 | Tap on the pad taps what the pointer is on | NOT TESTED | |
| B3 | Switching tabs / opening a film detail / a TV show on the tablet is mirrored on glasses | NOT TESTED | |
| B7 | Settings > Glasses Mode > Touchpad scroll direction: Reversed (default) = finger down moves down the page, left to right brings tiles ahead; Natural = phone style | NOT TESTED | |
| B5 | Two fingers scroll the list under the pointer like a mouse wheel; the pointer does not move, and it works even with the pointer at the top or bottom edge | NOT TESTED | |
| B6 | A quick two-finger tap on the pad goes Back (detail to library, etc.) | NOT TESTED | |
| B4 | Five-finger spread on the pad leaves Glasses Mode | NOT TESTED | |

## C. Playback
| # | Check | Status | Notes |
|---|-------|--------|-------|
| C1 | Film video shows on the glasses (not black), audio plays | NOT TESTED | |
| C2 | Tap empty video to toggle controls on the glasses. Wait 30 seconds and verify controls remain open | NOT TESTED | |
| C3 | Tap or hold and drag the seek bar, lift and immediately move Halo. Position must stop following Halo | NOT TESTED | |
| C4 | Two-finger left and right edge swipes adjust dimming and volume with visible feedback | NOT TESTED | |
| C5 | Double tap skips; pinch/pan zooms | NOT TESTED | |
| C6 | Default stationary 2/3/4-finger holds give 2×/3×/5× and release restores the previous speed | NOT TESTED | |
| C7 | Seek bar can be dragged with the pointer on glasses (code exists, unverified) | NOT TESTED | |
| C8 | Gesture guide shows when a film starts (about 18 s) | NOT TESTED | |

| C9 | Film started from the glasses pointer OR the tablet opens the real player screen on the glasses (same look as the tablet player) | NOT TESTED | New design, replaces the old glasses-only controls |
| C10 | The tablet stays a usable touchpad until Use tablet is selected | NOT TESTED | |
| C11 | Tap on the pad shows the real controls on the glasses; pointer taps buttons; seek bar tap and hold-then-drag work | NOT TESTED | |
| C12 | Subtitles, Audio, Speed open from the real controls on the glasses and change the film | NOT TESTED | |
| C13 | Two-finger tap on the pad (or Back on screen) leaves the film and returns to the app on the glasses | NOT TESTED | |
| C14 | Music playing does not take the touchpad away | NOT TESTED | |

## D. Subtitles
| # | Check | Status | Notes |
|---|-------|--------|-------|
| D1 | Subtitles appear on glasses and are readable | NOT TESTED | |
| D2 | Changing subtitle size/style on tablet changes glasses | NOT TESTED | |
| D3 | Subtitles stay inside the calibrated visible area | NOT TESTED | |

## E. 3D
| # | Check | Status | Notes |
|---|-------|--------|-------|
| E1 | "SBS" film fills glasses, shows "3D - Side-by-side" note | NOT TESTED | |
| E2 | Unmarked 3D film plays 3D after Settings > 3D video > Side-by-side | NOT TESTED | |
| E3 | Same SBS film with 3D set to Off plays flat, no note | NOT TESTED | |
| E4 | Top/Bottom film converts to SBS on supported SDR playback; unsupported playback shows fallback guidance | NOT TESTED | |
| E5 | 3D choice survives closing and reopening the app | NOT TESTED | |
| E6 | Normal 2D film is unchanged (no stretch, no note) | NOT TESTED | |

## F. Calibration and stability
| # | Check | Status | Notes |
|---|-------|--------|-------|
| F1 | Margins and zoom are remembered when glasses are reconnected | NOT TESTED | |
| F2 | Unplug/replug mid-film: video resumes, no crash | NOT TESTED | |
| F3 | Audio goes to tablet on unplug and back to glasses on replug | NOT TESTED | |
| F4 | Screen rotation / app to background and back keeps glasses working | NOT TESTED | |
| F5 | 30-minute film plays through with no stutter, heat warning or crash | NOT TESTED | |

## G. Glasses screen size
| # | Check | Status | Notes |
|---|-------|--------|-------|
| G1 | Tablet pad "Glasses size" button cycles 100, 95, 90, 85, 80, 75 and the app shrinks toward the centre | NOT TESTED | |
| G2 | After shrinking, the pointer still lands on what it points at and taps open the right item | NOT TESTED | |
| G3 | Settings > Glasses screen size chips change it and it survives reconnecting the glasses | NOT TESTED | |
| G4 | A 2D film and the app shrink with it; the pad size buttons change it during a film | NOT TESTED | |
| G5 | A 3D side-by-side film stays full size whatever the setting | NOT TESTED | |

## H. Glasses 3D display mode, calibration, pointer
| # | Check | Status | Notes |
|---|-------|--------|-------|
| H1 | Calibration card: tapping Skip (or letting it time out) means it does not come back on the next connect | NOT TESTED | |
| H2 | Settings > Ask to calibrate when glasses connect: Off stops the card; Recalibrate still shows it | NOT TESTED | |
| H3 | With the glasses' own 3D mode on and "3D display: on" (pad chip or Settings), the app looks normal in both eyes and the pointer works | NOT TESTED | New, unverified on device |
| H4 | A 3D side-by-side film fills the whole frame (no black edges) with 3D display on | NOT TESTED | |
| H5 | The white pointer hides a couple of seconds after it stops moving during a film, and comes back when you move or tap | NOT TESTED | |

## I. Film picture size and zoom
| # | Check | Status | Notes |
|---|-------|--------|-------|
| I1 | A 2D film on the glasses fills the picture area; the controls float over the picture, not beside it | NOT TESTED | An old saved 90% zoom was shrinking it; now reset at every film start |
| I2 | Pinch out with two fingers on the pad zooms the glasses picture up to 200%; pinch in goes down to 50% | NOT TESTED | |
| I3 | After zooming in or out, dragging with two fingers moves the picture | NOT TESTED | |
| I4 | The "Zoom" chip on the pad shows the percent and taps back to fit | NOT TESTED | |
| I5 | A quick two-finger tap is still Back | NOT TESTED | |

## J. Keyboard on the glasses
| # | Check | Status | Notes |
|---|-------|--------|-------|
| J1 | Tapping the Search box with the pointer opens an on-screen keyboard on the glasses; keys type, Del deletes, Enter searches | NOT TESTED | |
| J2 | The app lifts so the box stays visible while the keyboard is open; it closes when you leave the box or press Close | NOT TESTED | |
| J3 | The pad "Keyboard" chip opens it by hand and types into a web page field (subtitle search page) | NOT TESTED | May not work for every web field |

## K. 3D display mode and skipping
| # | Check | Status | Notes |
|---|-------|--------|-------|
| K1 | Switch the glasses to their own 3D mode (brightness + volume): the app stays normal-looking in both eyes without touching any setting | NOT TESTED | Auto-detects the wide screen |
| K2 | A 3D film then fills the full frame; leaving it brings the normal app back | NOT TESTED | |
| K3 | A 2D film in 3D mode appears identically in both eyes on supported SDR playback; unsupported playback shows return-to-2D guidance | NOT TESTED | GPU path |
| K4 | An MKV that could not be skipped before now skips (first open may take a moment while it is scanned) | NOT TESTED | |
| K5 | An AVI/MP4 with no index shows the "no seek index" note instead of failing silently | NOT TESTED | |

| K6 | Native SBS playback main controls appear identically in both eyes; Halo lands on the intended control and seek dragging works | NOT TESTED | Dual-eye main chrome and Halo enabled in refinement branch |
| K7 | Leaving native SBS playback restores normal browsing and pointer projection; host playback remains unchanged | NOT TESTED | Test both manual and automatic display detection |
| K8 | Secondary menus and subtitles remain readable and interactive in both eyes | NOT TESTED | Implemented paths require device verification |

| K9 | Top/bottom eye swap changes eye order without restarting playback | NOT TESTED | SDR conversion only |
| K10 | Open keyboard and calibration during stereo playback; video geometry remains stable and pointer selects intended controls | NOT TESTED | |
| K11 | HDR and FFmpeg fallback preserve playback; normal host playback remains unchanged | NOT TESTED | |
| K12 | Switch hardware modes, disconnect and reconnect; no stale detection or cursor projection | NOT TESTED | |

| K13 | Native SBS swap reverses eye order without mirroring either image; disabling restores native passthrough | NOT TESTED | SDR only; verify position and audio continuity |

## Results log
- 21 Nov, build 1967 (Ash): connect and first run looked fine; browsing, pointer, scroll, Back and screen size passed on his checklist up to row 25; rows 26, 27 and 29 not yet tested. Failed: a film started with the glasses pointer opened a second player (tablet blank, pad hidden, no controls); music hid the pad; scroll direction felt backwards; glasses controls did not match the real player.
- Fix in the next build: the glasses show the real player screen; the tablet stays the pad; scroll direction setting (Reversed default); intro and calibration replay buttons. Rows above stay NOT TESTED until Ash confirms on that build.

## L. Stabilization candidate

Record the build SHA, date with zone, device, OS, display mode and audio route. Run on Xiaomi Pad 7 first and repeat the regression cases on Vivo X300 Pro. Use non-sensitive local test files. Compare the player and window identifiers in Settings → diagnostics before and after each interruption.

| Check | Expected result | Status |
|---|---|---|
| Upgrade in place from an older paired installation, launch five times without glasses and wait for discovery | Library, Wi-Fi pairing and normal movie start remain usable. No fresh crash | NOT TESTED |
| Start from tablet and from Halo. For each, run external 2D and native 3D for at least 30 minutes each | Stable A/V sync, frame pacing, temperature and power. Compare with another player on the same cable if interrupted | NOT TESTED |
| Unplug and reconnect five consecutive times, including during launch, seek and pause. Include a 20-second authorization delay | Same player identifier, new window when needed, no second audio. Position follows elapsed playing time and remains fixed while paused | NOT TESTED |
| Background, foreground, rotate and switch hardware 2D → 3D → 2D during play and pause | Movie, track, subtitle style, speed, picture and sound choices survive. Background pause remains paused. Confirm PiP separately | NOT TESTED |
| Test both side gestures in both modes, add or remove a finger, cancel and immediately move the cursor | No stray click, seek or pointer movement during levels. Preview ends on release, dismissal or disconnect | NOT TESTED |
| Leave each track, subtitle, appearance, Audio FX, picture, speed and sleep panel open 30 seconds | Nested buttons and sliders still work. Explicit dismissal works. Host-only controls still time out | NOT TESTED |
| Use labeled left and right patterns in Half and Full SBS and swap twice during playback | Correct eye order, geometry, pointer and menu alignment, no restart. Reopen title and check another title | NOT TESTED |
| Compare equal frames with Sharp off and on, including the seam. Test profiles, tuning, Eco/Balanced/Max, comparison, SDR Anime4K and HDR | Shader counter advances where supported. Verify actual detail, equal eyes, no seam contamination and protected HDR bypass | NOT TESTED |
| Check Avatar source dimensions, bitrate and output. Compare Blade Runner. Briefly check Disclosure Day eye order only if comfortable | Record source and per-eye dimensions. Stop on discomfort. Do not assume eye reversal or change disparity automatically | NOT TESTED |
| Compare sound off and on using known PCM samples and supported EQ, dialogue, bass, presets and surround | Confirm audible or measured response, route, session ID, sync and no duplicate sound after reconnection. Check offload and passthrough separately | NOT TESTED |
| Capture external frame and clip in both modes. Pause, resume, stop and inspect files. Try interruption, low space and background | Check timer, actual resolution, orientation, order, file finalization, pacing, safe failure and resource release. No audio or UI expected in video | NOT TESTED |
| Start trace alone and with clip. Move Halo, seek and switch modes. Share ZIP, inspect dates, relative frame events and metadata, delete files | No media titles, paths, credentials or text. Secret, restricted, protected and Kids captures blocked. Verify session/history separation, clear, copy and share | NOT TESTED |
| Repeat normal playback and navigation without glasses after all transitions | Verify Media3, FFmpeg rescue, PiP, MediaSession, remote keys, accessibility, artwork, subtitle and audio selection, Audio FX, enhancement and Nearby library streaming | NOT TESTED |
| On a separate integration build containing #165 | Verify Chromecast and DLNA handoff, seek, volume and return to local. This branch does not include #165 | NOT TESTED |

### PR 175 final acceptance record

Run each applicable row independently on both devices. Use public test clips. Mark PASS, FAIL or blocked with the exact reason. Record the Android build, app SHA, glasses firmware, cable, source format, display resolution, time zone and route. Record the session ID before each interruption and compare it with the recovery log.

| Test | Xiaomi Pad 7 | Vivo X300 Pro |
|---|---|---|
| Five launches without glasses, wait beyond Wi-Fi discovery, start a movie each time. No new crash or ANR | NOT TESTED | NOT TESTED |
| External 2D uninterrupted for 30 minutes, native SBS uninterrupted for 30 minutes. Record heat, dropped frames, audio sync and any stalls | NOT TESTED | NOT TESTED |
| Five unplug and reconnect cycles during play, pause, seek and menu use. Wait through mirroring approval. Check movie, playlist, position, pause, selected tracks, subtitle style, speed, effects and eye order. No duplicate audio | NOT TESTED | NOT TESTED |
| Background, foreground, screen lock and repeated hardware 2D → 3D → 2D changes, including resolution changes. Recover with no unintended autoplay | NOT TESTED | NOT TESTED |
| Play ordinary SDR 1080p, 4K, portrait and wide films with hardware 3D active. Compare both eyes for identical detail, preserved aspect and readable UI. Protected HDR or unsupported paths must give a safe 2D instruction without single-eye playback | NOT TESTED | NOT TESTED |
| Check labeled Half SBS, Full SBS and top/bottom. Swap live twice, reopen file and document URI independently, then play 2D. Check geometry, ordering, no restart, no preference bleed | NOT TESTED | NOT TESTED |
| Autoplay on/off message, sleep, speed, subtitle alerts, track and level panels appear in both eyes. No split notifications. Check original, styled and dual subtitles | NOT TESTED | NOT TESTED |
| Move Halo with one finger. Adjust left brightness and right volume with two fingers in external 2D, native SBS and duplicated mono. Add and remove a finger. Check no stray movement or clicks | NOT TESTED | NOT TESTED |
| Try stationary three and four fingers. Record any OEM interception. Tap 2-finger hold to select 2×, 3× or 5×, then hold two still and release. Original speed returns, including after cancellation. No system setting change needed | NOT TESTED | NOT TESTED |
| Tap, hold and drag the seek bar. Lift and move away immediately. Cancel by adding a finger, closing controls and disconnecting. No continued seeking, stale preview or frozen UI | NOT TESTED | NOT TESTED |
| Leave controls and each nested panel open 30 seconds. Move Halo. Test subtitle size, position, dual selection, audio, Picture, Audio FX, Quick Connect discovery, speed, sleep and stereo settings. Explicitly dismiss via empty space or Back | NOT TESTED | NOT TESTED |
| Open a detail by voice during local playback and while projecting. Play a local title then Stream URL from Use tablet. Check stream classification, queued subtitle and index warnings, and no preview after closing controls. Swap twice during capture and verify interruption | NOT TESTED | NOT TESTED |
| Player lock, play/pause, ±10 seconds, 1×/2×/3×, autoplay and sleep timer. Open HW info, compatibility report and matrix. Confirm moving video and same surface throughout | NOT TESTED | NOT TESTED |
| Use tablet during native 3D and 2D. Browse library, search, settings and detail pages without replacing the film. Return via Glasses touchpad. Confirm continuous audio, same player, advancing position or preserved pause, eye mode, settings and Halo | NOT TESTED | NOT TESTED |
| Compare Auto/Movie/Anime/Animation, Natural/Cinema/Vivid/Sharp, Eco/Balanced/Max, grain, colour, gradients, sharpening and comparison. Check shader frame deltas and both sides of the seam. Verify eligible 2D Anime4K and packed/HDR limits | NOT TESTED | NOT TESTED |
| Change dual-language tracks before and after reconnect. Compare EQ, presets, bass, dialogue, surround and tuning with known PCM. Check session replacement, passthrough indication, routing, sync and actual sound | NOT TESTED | NOT TESTED |
| Capture an external frame and silent AVC clip at each offered size. Start, pause, resume, stop, inspect timer and indicator in pad and tablet modes. Verify packed geometry, playback, gallery, share and delete | NOT TESTED | NOT TESTED |
| Record trace alone and with clip. Compare relative frame and pointer timestamps. Press ZIP twice during export. Verify archive opens, interrupted recording cleans up and private, protected or Kids sources are blocked | NOT TESTED | NOT TESTED |
| Disconnect, background and switch mode while recording. Check storage warning, temperature, performance, 90-second limit, subsequent recording and absence of crashes or ANRs | NOT TESTED | NOT TESTED |
| After glasses, check normal phone or tablet Media3, FFmpeg, Picture, Audio FX, Subtitle Master, audio selection, PiP, MediaSession, remote keys, accessibility, metadata, Quick Connect and CineVault library streaming | NOT TESTED | NOT TESTED |
| Combined candidate only — Chromecast and DLNA discovery, handoff, volume, mute, seek, queue, network loss, return to local, glasses reconnect and grant revocation | NOT TESTED | NOT TESTED |

If Android reports that CineVault is not responding, record the exact time and last action. Save a private Android bug report with the ANR traces as soon as possible. Export current and historical CineVault diagnostics separately. Redact personal data before sharing. A main-queue stall warning alone does not establish an Android ANR.

### Interpretation

The Activity owns the playback session. The external window can disappear without owning the decoder. Android may require fresh mirroring consent. System display callbacks establish what Android reported, not whether a cable, firmware or a deliberate switch caused it. Activity destruction and process death are separate tests.

A 1920 × 1080 Half SBS frame supplies 960 × 1080 per eye. Full SBS at 3840 × 1080 supplies 1920 × 1080 per eye. The shader harness in `tools/check_glasses_shader.py` exercises the production shader body with desktop EGL, NumPy and ModernGL. It does not measure the glasses optics, Android scaling, Media3 timing or thermal limits. Packed spatial upscaling stays off. Protected HDR and unknown transfer retain the original picture.

Capture uses PixelCopy on the app-owned external SurfaceView. It excludes other layers, viewport transforms and system UI. Window copies can omit the video layer and include private controls. MediaProjection cannot be assumed to select this Presentation. Clips use a single reusable bitmap and an EGL-fed MediaRecorder AVC surface. Android 10 or newer and an advertised hardware encoder size are required. Output rate depends on copy and encoding time. Test availability on each device. No 60 fps, audio, full composite or single-eye output is offered. Trace-only capture covers interactions. Force termination may leave an unfinished temporary file until the next capture.

## Release rule
Treat Glasses Mode as unverified until all applicable cases in A through L pass on the reference hardware. Record any exclusions and reasons.

## WP11 battery and memory sampling (NOT TESTED)

On a trusted workstation with the already authorized candidate installed, enable ADB for the test only. Prefer wireless ADB over USB charging. Set ANDROID_SERIAL when multiple devices are present. Start the movie, then run `python3 scripts/playback-sample.py > local.csv`. Repeat after cooldown as projected.csv and receiver.csv. Match source, brightness, audio, network, battery state and duration. Record the build, power source and decoder separately. Each run samples 0, 10, 20 and 30 minutes. Blank columns mean unavailable. Battery temperature is not GPU temperature. PSS is the app process snapshot. Do not infer video frame pacing from UI frames. Compare capture overhead in a separate supported short clip. Do not commit device results or raw dumps. Revoke debugging access after testing.

## 19 December 2026 · F-R1 · user physical evidence

Xiaomi Pad 7, Android 16 API 36, CineVault 2.0 b2, 5b91a5508de81bfce3db5e3e635ae4a117672874. These observations apply only to that binary.

- Passed initially on device — ordinary 2D playback, Picture processing, network playback via Settings and selected folders with approximately ten-second clips.
- F-R1-01 — CONNECT crashed at 18:48:11.300 and 19:00:46.993 +1300. Both stacks reached ColorUtils through MediaRouter at PlayerConnectQuickSheet.kt:265.
- F-R1-02 — Speed stayed visible with Picture. F-R1-03 — Spider-Verse detected as Film and all sampled titles appeared to report Film. F-R1-04 — Output duplicated controls and was overwhelming.

### Corrective candidate · all unchecked

- [ ] Run CastRouteButtonTest on Android. Open CONNECT repeatedly from a playing movie in dark and light environments, projected mode and after rotation. Verify discovery, retry, receiver selection, disconnect, return and Settings network playback.
- [ ] Open Speed, select 1.5x, then Picture. Only Picture remains and speed persists. Reverse the order. Repeat with all primary controls listed in STUDIO_AUDIT.md. Back closes the child then panel before exiting. Reopen during dismiss animation.
- [ ] Compare Auto before and after enrichment and restart. Endgame should show Film, Spider-Verse and Toy Story Animation, Demon Slayer and Spirited Away Anime with corroborating metadata. Unknown clip should show Unclassified. Check manual choice, presets, live processing, SBS independence and protected HDR bypass.
- [ ] Compare the output pill to Android and actual sound. Switch Bluetooth, USB glasses, wired, HDMI and local speaker. Select Automatic. Test rejected preferences, Cast return, volume gestures, EQ and unchanged video destination.
- [ ] Select a mixed folder with a 10-second clip, long movie and unmatched clip. Verify all playable entries after rescan and restart. Verify restricted visibility.
- [ ] Repeat with Halo, Use Tablet, reconnect and 2D/3D changes. Validate with TalkBack and large fonts. Additional optical findings pending.

## R-ARM · cross-device regression

Follow [device acceptance](DEVICE_COMPATIBILITY.md) alongside the b2 checklist. Physical ARM32, Fire TV, cross-device streaming and current ARM64 regression results remain pending. Keep b2 and 1986 unchanged. Verify Use Tablet, CONNECT, stereo output, Halo focus, capture and independent audio routes on capable hardware.

## b4 corrective retest · physical checks pending

Record the installed commit, Android version, device, route and display mode. Keep b4 installed. Do not clear data. Use a separately approved update only after verifying b4 signing continuity. Repeat on Xiaomi Pad 7 and Vivo X300 Pro where supported.

1. Start a private diagnostic trace in Capture Studio before playback. Play each of the four failing films. Note position, track, subtitles, play intent and route before toggling Audio Studio. Include Hindi E-AC3 5.1 and stereo PCM. Listen for the reported click. If the sink rejects sound, check bounded recovery or Retry without FX, one player, no gain jump, retained selections and no retry loop. Repeat paused, on USB-C, speaker and Bluetooth. Confirm working EQ is still audible.
2. Capture external timing and logical bounds using the B4_ENGINEERING guide. Compare cold open, first frame, controls off/on, natural lock/unlock, close/reopen and five reconnects with mono, Half-SBS and Full-SBS. B4 showed an 80/20 split, a small box after hiding controls and doubled Halo. Unlock briefly buffered then fixed mono until reopen. Compare window and surface generations, decoded source, PAR, display timing, eye rectangles and HUD origin. Expect one fused pointer, stable scale and depth, identical mono eyes, distinct stereo eyes, correct grid and reversible eye order. Check zoom, pan, paused state and no tablet video.
3. Open Subtitle Studio repeatedly from both gestures. Check no lower-left flash, no lost controls, Halo hits, single and dual subtitle alignment in both eyes. Compare Audio Studio and Picture Enhancement placement.
4. In Picture Enhancement / Auto compare Endgame, Into the Spider-Verse and Your Name before and after refreshing metadata. Verify classification evidence, correct Film/Animation/Anime when supported, honest uncertainty without evidence and persistent manual selection.
5. Settings / Library / Add Folder. Cancel via Back, then grant a tree with a 10-second clip, rotate, reopen and restart. Confirm retained permission, immediate Library listing, no duplicate or missing prior entries. Test a denied grant and removed provider.
6. Weapon showed a connection notice. Transformers reported protected playback. Compare actual format, DRM signalling, HDR and unknown transfer with a known SDR control. Check no forced conversion or protected capture.
7. Capture Studio in both modes. Check eligible screenshots and stopped recordings once each in private Gallery, History and Android Gallery with auto-save on. Turn it off and confirm private-only retention. Stop a trace and check private storage only. Test insufficient storage, interruption, restricted folders, Secret and Kids profiles. Inspect after restart. Never share raw diagnostic files without reviewing them.

## Post-b7 corrective candidate · 22 December 2026 · all unchecked

Statuses follow the assignment vocabulary. Nothing below is physically accepted yet.

| ID | Check (glasses connected unless stated) | Status |
|---|---|---|
| P-1 | WP1: start Record Trace, open a native SBS film in hardware 3D, wait for any split, show and hide the controls, take Full experience › Packed 3D, stop and share the trace | b8: failed (eyes 1296 wide); fix in P-16 |
| P-2 | Minimize during a film: playback pauses, the glasses keep CineVault (not the tablet), the tablet stays usable, and returning shows no library flash | Implemented, physical pending |
| P-3 | Fully close CineVault: the glasses return to normal mirroring and hardware stereo is not changed by CineVault | Implemented, physical pending |
| P-4 | Settings › Library › Select folders › Add Folder in glasses mode: the folder appears at once and scanning starts | Implemented, physical pending |
| P-5 | The same as P-4 with the glasses unplugged | Owner retest pending |
| P-6 | Settings returns to the last section after the picker, navigation and minimize | Implemented, physical pending |
| P-7 | Audio Studio: Reset All, then scroll (also with Enabled off) | b8: failed with Enabled off; new fix in P-19 |
| P-8 | Controls hide after 9 s on the glasses; pad use restarts the timer; open Studios keep them | Implemented, physical pending |
| P-9 | Visualizers: bars move across the width and use the height; Rainfall visible; silence dark | Implemented, physical pending |
| P-10 | Picture Studio: the "Look at the film" status line in each state; artwork or the clear film mark | Implemented, physical pending |
| P-11 | Classification on b8 with test service keys: Avengers Film, Alita Film, Mononoke Anime, Promare Anime, Spider-Verse Animation | Physical pending (needs keys) |
| P-12 | Subtitle search messages per provider | Implemented, physical pending |
| P-13 | Stop a trace: the file appears in Downloads/CineVault/Traces; Open and Share work; the History copy remains | Implemented, physical pending |
| P-14 | Full experience screenshot and video, in 2D and in 3D (Packed, Left, Right): controls, Studios, Halo and subtitles included; Clean movie unchanged; Gallery and History entries | Implemented, physical pending |
| P-15 | Capture regression: automatic 2D/3D screenshots and video to the Gallery, History and private Gallery after restart | Regression check pending |
| P-16 | b9 stereo L/R calibration: native half-SBS film in hardware 3D, each eye 1920 wide and centred in its half, no seam overlap; toggle Picture on/off without resize | Implemented, physical pending |
| P-17 | Record Trace running, then Full experience › Packed 3D, Left eye and Right eye screenshots; all three listed in the one trace | Implemented, physical pending |
| P-18 | HDR (Dolby Vision) film in hardware 3D: one notice naming the kind, playback paused at the same position, 2D via the glasses resumes | Implemented, physical pending |
| P-19 | Audio Studio off: drag over the dimmed controls scrolls the window (tablet and Halo); controls don't react | Implemented, physical pending |
| P-20 | Sub Deck › delete a subtitle: confirmation on top, Cancel and Delete respond; windows open in place | Implemented, physical pending |
| P-21 | Unplug in 3D during a film, replug: if the glasses return in 2D the prompt appears; 3D via the glasses clears it | Implemented, physical pending |
| P-22 | Age of Ultron at 2:16:50: playback continues past the damaged spot or stops with the damaged-file message; never marked watched | Implemented, physical pending |
| B10-1 | DV film in hardware 3D: controls and timeline per eye, one notice, one pause, position kept; glasses to 2D: notice clears, no "return to 3D" prompt; Play resumes only on request | Implemented, physical pending |
| B10-2 | Flash/beep test clip in tablet 2D, glasses 2D, native SBS, Picture on/off, Audio FX on/off, capture on/off: note audio lead/lag; export trace (`av sync` lines) | Diagnostics, physical pending |
| B10-3 | Details screen 2D→3D→2D visible, minimized, reopened; trace `presentation display changed … matches=` | Diagnostics, physical pending |
| B10-4 | Audio pill matches where sound is heard: tablet speaker, glasses, Bluetooth, wired | Implemented, physical pending |
| B10-5 | Picture / Quick Connect / Audio / Subtitle Master / Speed open in glasses, tap Capture on tablet: Studio stays open and is in the screenshot; status names any missing film layer | Implemented, physical pending |
| B10-6 | Mononoke, Spider-Verse, Promare, Ultron with trace started first: `picture visual scheduled/not started … classifier=3`; Look again once | Implemented, physical pending |
| B10-7 | Promare at 02:07: if it stalls, trace has `buffering start/stuck/end` | Diagnostics, physical pending |
| B10-8 | Glasses 3D: tap a disposable folder with Halo → confirmation → Remove; files untouched | Implemented, physical pending |
| B11-1 | Trace started before a film's details page, no player. Hardware 2D→3D→2D five times, accepting Android's mirror request; also cancel it once. No sustained tablet or glasses flicker; the page is kept; then Back, minimize, lock, reconnect; repeat on a TV show page and Home | Route fix implemented; **flicker OPEN**, physical pending |
| B11-2 | Promare 1:30→3:15 without seeking, Picture off and on, tablet / glasses 2D / 3D mono. If it stalls: one automatic retry after ~15 s, then the "isn't loading" panel with Retry / Back, position kept. Trace has `buffering sample`, `playbackBytes`, `longestReadMs`, `load error` lines. Ultron 2:16:40→2:16:50 | Implemented, physical pending |
| B11-3 | Glasses in 3D, Back on Home: panel with Cancel / Exit anyway; Cancel stays; switch the glasses to 2D with the panel open: it closes; Exit anyway closes CineVault. 2D exits normally; minimize / lock show nothing | Implemented, physical pending |
| B11-4 | Picture Auto + experimental switch: Mononoke, Spider-Verse, Promare, Ultron, Transformers. Status shows "Pixel check (experimental) … fresh / remembered"; Look Again gives `reanalyse bypass=cache` in the trace; manual override still works | Implemented, physical pending |
| B11-6 | Subtitle Master: move between every tab five times in tablet, glasses 2D and glasses 3D: the window's top edge stays; drag and double-tap reset still work; Manage Files delete confirmation above the window, Cancel and Delete on a disposable file; Capture with it open | Implemented, physical pending |

