# Playback, 3D, capture and Test Lab: what Codex's corrections must satisfy

CV27-R01, lane V, 2 January 2027. Application source read: b18, `3fd155e8`. Codex had pushed no corrections when this was written, so this is the bar, not a review. Nothing here closes a physical incident.

**Words used.** *Read*: seen in source. *Host run*: the app's own Kotlin rules compiled and run on a computer, drawing steps modelled. *Physical*: owner's trace or Sole's summary. *Hypothesis*: possible, not shown.

## 1. Answers first

1. **StereoVision and the looks can't create four views.** Over 13,824 combinations, neither one changed the geometry (host run). The `1920x800 → 3840x800` in the live result is the normal Half to Full step inside the chain. The next pass fits it to `3840x1080`.
2. **Four views have one cause in the code:** the film is packed, but the app treats it as 2D while it draws for two eyes. Each eye then gets the whole packed frame.
3. **b18 made that much easier to hit.** A 16:9 Half SBS film with `HSBS` or `SBS` in its file name played in 3D in b17. In b18 the same film shows four views until its layout is confirmed (V-01, read and host run). The owner has such a film: a b17 trace shows one playing in 3D with nothing confirmed.
4. **Confirmations made in b17 don't count in b18.** This is deliberate, but the only message sits inside the 3D Cinema panel. A film "already confirmed" in b17 therefore opens as four views.
5. Points 3 and 4 are the strongest candidates for the failed Half SBS film. **They are still hypotheses for that incident.** One line or one screenshot settles it (section 3).
6. **The "playback interrupted" SKIP** means that the film was not playing at one check, or that *Pause after step* was pressed. 75 readings are about 38 s of a 24 fps film, not 60 s, so the run probably stopped partway with good data, which the result line then threw away.
7. **Changing Lite, Balanced or Adaptive restarts the film for no reason.** The effect can already change tier between two frames.

## 2. Every place that splits, doubles or crops

| # | Place | What it does | Doubles pixels? | Source |
|---|---|---|---|---|
| 1 | Glasses in 3D | Left half of 3840 to the left eye, right half to the right | Splits | hardware, per `GlassesDisplay3d.kt:8-15` |
| 2 | "Draw for two eyes" switch | On when forced, or when the screen is 3:1 or wider and detection is on | Decides 3 to 9 | `GlassesDisplay3d.kt:39,66`; `PlayerVideoSurface.kt:85-88` |
| 3 | Rebuild 3D details | 2× columns, each eye kept apart, same positions | No | `HalfSbsRebuildEffect.kt:44-51` |
| 4 | Picture pass, layout 1 (SBS) | Fits each source eye in its half. Output has the surface's shape | No, it re-fits | `PictureShader.kt:53-60,72-83` |
| 5 | Eye copy | Whole frame drawn in both halves | **Yes, on purpose, for 2D** | `MonoEyeVideoEffect.kt:118-130` |
| 6 | Top/bottom conversion | Top half left, bottom half right | No | same, `uTopBottom` |
| 7 | Surface | Fills when packed, else keeps shape | No | `PlayerVideoSurface.kt:261-270` |
| 8 | Controls and notices | Drawn in the left half, repeated right | Interface only | `ExternalEyeLayers.kt:19-45`; `CineVaultExternalComposeRenderer.kt:338-400` |
| 9 | Subtitles | Laid out in one eye, drawn twice | Cues only | `PlayerVideoSurface.kt:442-472` |
| 10 | Capture Studio | Copies what is there. Left or Right keeps one half | No | `FullExperienceCapture.kt:37-42,121-158` |
| 11 | Lab stereo images | `packed.png`, then cut in two | No | `LabEvidence.kt:40-56` |
| 12 | Five comparison images | Passes 3 and 4 again, away from the player | No | `StereoComparison.kt:42-76` |

Passes 4, 5 and 6 exclude each other in one planner (`PictureFusionPlanner.kt:73-80`). Packing twice in one chain is not possible there.

The film picture is never inside the browsing layer that repeats the interface, because a projected film always owns the whole window (`EyePresentation.kt:41-42`).

**The Lab's 1280x360 packed image is right:** 3840x1080 at one third, 640x360 per eye. It should show two pictures.

## 3. Truth table

Run with `prototypes/lab/EyeTruthTable.kt`: 18 films × 6 layout choices × 3D Off or Auto × 4 glasses states × rebuild on/off × look on/off × 4 capture modes = **13,824 rows** (`eye-truth-table.tsv`, `eye-truth-summary.txt`). Detection, layout rules, planner, rebuild rules and output sizes are the app's own files. The copying, fitting and shader positions are my model of rows 3 to 10 above.

### What goes wrong, glasses in 3D

| Film | Layout in the app | What each eye sees | Kind | ID |
|---|---|---|---|---|
| Half SBS 1920x1080, `HSBS` in name | Auto | **Both views: four in all** | Proven, **new in b18** | V-01 |
| Half T/B 1920x1080, `HTAB` in name | Auto | Four views, stacked | Proven, new in b18 | V-01 |
| Half SBS 1920x1080 HDR10, `HSBS` in name | Auto | Black, film paused, "HDR can't be copied". b17 played it | Proven, new in b18 | V-01 |
| Any packed film, no marker or only `3D` | Auto | Four views | Proven, same in b17 | E-01 |
| Any packed film | Confirmed, but "3D Off" in Settings | Four views | Proven. B-02 called this "flat", which is too mild | B-02 |
| Any packed film | "2D" chosen | Four views | Proven, wrong choice | |
| Half SBS with the word `Full` in the title | Auto | 3D, **half width** (×0.50) | Proven | V-02 |
| Full SBS with the word `Half` in the title | Auto | 3D, double width (×2.00) | Proven | V-02 |
| Half SBS | Full SBS chosen | Half width (×0.50) | Proven, wrong choice | |
| Full SBS | Half SBS chosen | Double width (×2.00) | Proven, wrong choice | |
| 2D film | Any 3D layout chosen | Half of the film per eye | Proven, wrong choice | |
| SBS wider than 4096 | SBS | Black with sound | Proven | B-06 |
| Half SBS | Any, detection saved as off | One view per eye, **half width, pushed to the middle** | Proven | B-04 |
| 2D film | Any, detection saved as off | Left half in one eye, right half in the other | Proven | B-04 |
| Any film, screen switches to 3D after the old size was read | Any | Right views, **×0.56 width**, pushed to the middle | Size proven. That it happens in time is a **hypothesis** | B-09 |
| CineVault's own packed recording, played back | Auto | Four views | Proven | V-04 |

**Correct in 3D:** Half SBS when confirmed, 1920x800 `HSBS` on Auto, Full SBS 3840x1080 with a marker, 2D on Auto. Rebuild ran only on confirmed Half SBS.

### Glasses in 2D
- Any packed film: the pair is shown flat, as expected. Two views, never four.
- **"Display: forced" with glasses in 2D:** a 2D film appears twice. A packed film that isn't recognised shows four small pictures to both eyes. Proven.

### One observation that settles each

Trace wording is exact (`PlayerVideoSurface.kt:128`, `PictureShader.kt:59`, `PlayerStereoPlaybackRuntime.kt:42`).

| If this is the cause | The trace has | A "Left eye" screenshot has |
|---|---|---|
| Not recognised (V-01, E-01) | `request=OutputRequest(mode=NORMAL_2D, dual=true) packing=AUTO` and `origin=LIKELY` or `UNKNOWN_PACKING` | **Two** pictures |
| Confirmed but vetoed (B-02) | the same with `packing=HALF_SBS choice=OFF` | Two pictures |
| Confirmation from b17 or an older file revision | `packing=AUTO`, and the Lab layout record says `reconfirm=true` | Two pictures |
| Forced in 2D | `forced=true surface=1920x1080` | Half of the screen |
| Detection off (B-04) | `auto=false surface=3840x1080`, `dual=false` | Whole screen, one pair in the middle |
| Title word (V-02) | `mode=SIDE_BY_SIDE` and `eyeAspect` half or double of the film's | One picture, wrong width |
| Old window size (B-09) | `eye stage sbs … output=2160x1080` with `surface=3840x1080` | One picture, 56% width |
| Wider than 4096 (B-06) | film width above 4096, `installed=false` and a `startupMask=true` that never clears | Black |
| No fault | `packing=HALF_SBS … mode=SIDE_BY_SIDE … installed=true` and `output=3840x1080` | One picture, right width |

**Shortest test for the owner:** glasses in 3D, open the film, Capture Studio → Settings → *Left eye*, take one Screenshot. One picture is right. Two pictures is the four-view fault.

### What the existing evidence does and doesn't say
- **Physical, b17:** with Rebuild on, `input=1920x800 output=3840x800`, then `output=3840x1080`. No extra packing.
- **Physical, b17:** a 1920x1080 film ran as side by side with `packing=AUTO` and evidence `LIKELY`. That is the V-01 case.
- **Run 8dfe73a3:** Rebuild was active, so the picture was in SBS layout with a confirmed Half choice. A four-view picture must come from another session or film (read).
- **Not known:** which film, and which state, gave the four-view report.

## 4. New findings

| ID | Pri | Finding | Status |
|---|---|---|---|
| V-01 | P1 | b18 stopped using the file-name marker when the frame is 16:9. Four views in 3D | Confirmed in code, regression from b17 |
| V-02 | P2 | `Full` or `Half` anywhere in a title sets the eye shape | Confirmed in code |
| V-04 | P3 | CineVault's packed recordings aren't recognised as Full SBS by CineVault | Confirmed in code |
| V-05 | P2 | A tier change restarts the film and would end a recording | Confirmed in code |
| V-06 | P2 | One non-playing moment turns a good Lab measurement into SKIP with the wrong reason | Confirmed in code |
| V-07 | P2 | A Lab trial can destroy a running recording. Ending a trial can break the Lab's own capture step | Confirmed in code |
| V-08 | P2 | *Picture Quality* and *Complete System* can never pass | Confirmed by host run |
| V-09 | P2 | Lab answers exist only while the page is open | Confirmed in code |
| V-10 | P2 | No b18 tool can record a 30-minute test | Confirmed in code |

(V-03 was merged into V-01.)

**V-01.** `TechnicalMedia.resolved` accepts only `DETECTED`. A marker is `DETECTED` only when the frame is at least 2:1, and a 16:9 Half SBS frame is not (`TechnicalMedia.kt:23-33`; `StereoPlaybackDetector.kt:20-24,38-41`). b17 used `decision()`, still in the file at lines 35-40, now without a caller.
- **Fix:** let a file-name marker choose the *picture layout* again. Keep the saved confirmation as the only thing that allows Rebuild. Conflicting markers, folder words and a bare `3D` still don't decide.
- **Test:** `Film.HSBS.mkv` 1920x1080 → side by side, Rebuild still says "confirm". `Film.HSBS.HTAB.mkv` → 2D. Add HTAB 1920x1080 and HDR10.
- **Also:** for an unclear film, keep a question on screen until it is answered (E-01). For a b17 choice, ask "You chose Half SBS before. Still right?" in the same place.

**V-02.** `TechnicalMedia.kt:45-47`. Use the word only next to a layout word: `full sbs`, `half-sbs`, `half ou`. **Test:** a title starting with `Full` or `Half` gives the same eye shape as without it.

**V-04.** Packed captures are 32:9, 16:9 per eye. Add `FSBS` to the file name when both eyes are kept (`FullExperienceCapture.kt:45-50`). The existing detector then reads it correctly.

## 5. What restarts the film, and what can disturb what

"Restart" is `stop()`, `prepare()`, `seekTo()` (`PictureController.kt:1158-1169`). The decoder and the effects are rebuilt. The surface stays. Position and play intent are kept. In one b17 trace the three restarts while opening films took **503, 528 and 646 ms** to the next picture (physical, Xiaomi, n = 3).

| Action | Restarts the film? | Ends a recording today? | Source |
|---|---|---|---|
| StereoVision on, film eligible | Yes, once | Yes | `StereoRebuildSession.kt:173-184` |
| StereoVision on, not eligible | No | No | same |
| StereoVision off while running | Yes, once | Yes | same |
| **Lite, Balanced or Adaptive, tier changes** | **Yes, needlessly** | Yes | `:105-111` against `:151` and `HalfSbsRebuildEffect.kt:53-61` |
| Protection moves Balanced to Lite | No, next frame | No | `:309-315` |
| Protection ends Rebuild (heat, drops) | Yes, once | Yes | `:317-323` |
| Picture on for the first time, 2D | Yes, once | Yes | `PictureController.kt:1031-1033` |
| Look, sliders, Off, hold, split | No | No | `:40-41,908-913` |
| Layout choice, if the eye layout changes | Yes | Yes, and Clean capture stops | `:288-302`; `GlassesCapture.kt:523-528` |
| Glasses 2D ↔ 3D | Yes | Clean stops. Full ends if the window goes | same |
| Graphics speed test | Pauses for up to 15 s. Once more if it then starts | Refused while recording | `TestLab.kt:470-494` |
| Lab trial start or end, if the chain changes | Yes | **Yes, not refused** (V-07) | `StereoRebuildSession.kt:195-211` |
| Live GPU timing | No. One frame in twelve | No | `LiveGpuClock.kt:18-25` |
| Five-image comparison | No. Own graphics context | Refused while recording | `TestLab.kt:539-547` |
| Lab *picture.compare* | No, look off for 0.5 s | No, but visible in the clip | `:412-422` |

Why a restart ends a recording: the film stops playing, and the audio output is released, which marks the sound buffer invalid (`GlassesCapture.kt:474-481,601`; `RecordingPcm.kt:86-94`). See C-01.

### The "playback interrupted" SKIP
The 60 s loop ends at the first 200 ms check where `isPlaying` is false. The very next line returns SKIP, even though frames were rebuilt and timed (`TestLab.kt:510-532`).

Causes that fit, all possible in the code: *Pause after step* (it sets the same flag), a short buffering, a pause or seek by the owner, another app taking the sound, or a tier or switch change (restart). A trial that changes nothing doesn't restart.

**Estimate:** one frame in twelve is timed, so 75 readings are 900 to 947 frames: 37.5 to 39.5 s at 23.976 fps. Discarded readings could make it longer. So the stop most likely came in the middle.

**Settled by** `telemetry.tsv` of run 8dfe73a3: the first row with `playing=false`.
- `state` 2 means buffering or restart. If `rebuildEpoch` also rose, it was a restart.
- `state` 3 means a pause or lost sound focus.
- No such row means *Pause after step*, or a gap under 0.5 s.

### Can the three disturb one another?
- **Lab against recording:** yes, V-07. `startRebuildTrial` has no recording check. When a trial ends and the saved switch is off, the film restarts and `capture.eligible` starts at once. The recorder needs a playing film, so the step reports "BLOCKED · recording or screenshot incomplete".
- **Comparison against the film:** possible, **hypothesis**. Five large images are drawn while the film plays. Drops then count toward the live protection, which could end Rebuild for that film.
- **Timing against comparison:** no. One refuses to start while the other runs (`StereoComparison.kt:45`).
- **Timing against recording:** both may run. The Full capture's copying can slow the phone, so readings taken then must say "while recording".

## 6. Changes that avoid a restart, with every guard kept

1. **Tier change in place (S).** When Rebuild is already running and the new plan also runs, set the tier and restart the settle timer, as `ease()` does. Admission, ceiling, heat and drop rules are asked first, exactly as now. *Test:* on, Lite, Balanced, Adaptive: no `install restart` line, `generation` unchanged, frames keep rising.
2. **StereoVision on/off without a restart (M, needs a device).** Media3 1.9.0 documents that effects may be changed during playback once they were set before `prepare()` (`ExoPlayer.java:1709-1711`), and its renderer applies them to the running stream (`PlaybackVideoGraphWrapper.java:988-996`). When the eye layout and output size stay the same, call `setVideoEffects` alone. If no frame passes within 2 s, do today's restart. Read in source only, never tried here.
3. **One owner at a time (S).** One small record says which of *measuring, comparing, speed test, recording* is running. The others wait or say why. A trial during a recording answers "Blocked · finish the recording".
4. **Wait after a restart (S).** The next Lab step starts only when the film is ready and playing, at most 8 s.
5. **Count playing time, not wall time (S).** Stop the clock while the film isn't playing. Go on for up to three gaps of 5 s. Always keep what was measured: "Partly tested · 38 of 60 s · film paused".
6. **Name the cause (S).** Log the reason of each play or pause change, plus buffering and restart.
7. **Shape check (S, B-09).** Put the surface shape in the "already installed" test, and wait for a 3:1 surface unless forced.

Not proposed: higher limits, more retries after heat, or a longer allowed drop share.

## 7. Recording requirements

Where: **H** host test with fakes, **E** emulator, **D** device. Codex needs small interfaces for clock, film pixels, sound position, encoder, storage and heat. Without them the races can't be forced.

| ID | Requirement | Break it on purpose | Passes when | Where |
|---|---|---|---|---|
| REC-01 | One owner makes every video time, taken when the picture was acquired | Delay drawing by 0, 30, 150 and 400 ms at random | Times rise strictly, first is 0, none was changed or invented | H, E |
| REC-02 | Written pictures = accepted pictures | Encoder returns a missing, repeated or swapped time | Recording fails as "encoder", no file is published | H |
| REC-03 | The encoder is drained to its end | Hold output for 1 s, then release. Then never release | First case complete. Second ends within 5 s with a named reason | H, E |
| REC-04 | Sound and picture stay together over any length | Sound clock faster or slower by 100, 300, 600 and 1000 ppm, for 180 s | Offset stays within the chosen sync target or the file isn't called good. Never silent drift | H, D |
| REC-05 | One short sound gap doesn't ruin a take | 120 ms underrun at 10 s and at 170 s | Saved with a noted gap, or ended and saved up to it | H |
| REC-06 | Stop always wins and is safe | Stop before the first picture, during copying, during drawing, during draining, twice | One result, one file or none, no hang, encoder released each time | H |
| REC-07 | Stop while paused saves | 150 ms picture, pause, stop (C-11). Repeat 50 times | Every take opens. Picture and sound end within one frame | H, E |
| REC-08 | Pause and resume leave no hole | Pause 0.1, 1 and 60 s, ten times. Pause before the first picture | Length = recorded time ± 1 frame. Sound continues after each join | H, E |
| REC-09 | End reasons are two groups | Each of: film pause, seek, buffering, end, speed, track, route, heat, low space, app closed, display lost | **Saved** to the last matched picture, with the true reason (C-01, C-02) | H |
| REC-10 | Protection still discards | Kids on, profile change, film hidden, other film, protected or HDR film | No file, no Gallery entry, temporary files gone | H |
| REC-11 | Length is honest | Default and extended, run to the limit | 90 s and 180 s, ± 1 frame. "Saved · reached 1:30 limit" | H, D |
| REC-12 | Shortest take | Stop at 0.1, 0.2, 0.3 and 1 s | Saved, or "Too short" and not a fault (today under 0.2 s fails) | H |
| REC-13 | Space is planned | Free space runs out at the start, at 50% and while finishing (C-09) | Refused early, or saved up to there. Never lost at the last step | H |
| REC-14 | Screenshot, trace and video together | 10 screenshots in one 30 s take, trace on | All files open. Busy is shown, not ignored. Longest picture gap is reported | H, D |
| REC-15 | A second video can't start | Two starts within 50 ms, and a start while finishing | One recording. The second says why | H |
| REC-16 | Display change | Glasses 2D ↔ 3D, unplug, minimise, rotate, during Clean and Full | Ends and saves with the reason. The size never changes inside a file | H, D |
| REC-17 | Left, Right and Packed are true | Left red, right blue test picture | Each file has the right colours, equal even halves, 1280x360 or 1280x720 | E |
| REC-18 | Picture changes during a take | Look, StereoVision, tier, Lab start | Without a restart the take goes on. With one, REC-09 applies | H, D |
| REC-19 | Nothing is called good before it was opened | Cut the last 1 KB. Empty sound track | Not listed as saved. Reason "file check" | H, E |
| REC-20 | After a crash | Kill the app at 20 s, and while finishing | No half file in Gallery. Old parts are removed. The player's sound is normal | D |

**Inconsistent today (read):** a Clean take that ends because the size, the mode or the eye order changed is saved. One that ends because of heat or a lost window is thrown away (`GlassesCapture.kt:523-528,716`).

**Reject a fix that** raises the 100 or 120 ms limits without measuring drift, sorts or clamps times, catches the exception and reports success, or saves after a REC-10 reason.

**Sync target:** not decided in the project. The b18 sheet calls 80 ms exploratory. Codex, Sole and Ash should fix one number before REC-04 is judged.

## 8. Review list for Codex's first push

| Topic (assignment section 11) | I will approve when |
|---|---|
| Sync, timestamps, draining, races, length, several captures, display changes | REC-01 to REC-20 have tests that fail on b18 where b18 is wrong |
| Half SBS recognition | V-01, V-02, E-01 tests. The truth table is run again with no four views for a named film |
| Duplicate packing | Table again: 0 changes from Rebuild or look. Exactly one eye stage in every plan |
| 2D/3D choices | "3D Off" together with a confirmed film is explained or overridden on screen (B-02) |
| Recovery and manual pause | A pause by the owner is never undone by a restart, the Lab or a reconnect. Include pause during a restart |
| Audio routing | A route change during a take follows REC-09. The name shown is the device Android reports |
| Subtitles | One cue per eye, same height in both, above visible controls |
| State ownership | One place requests a restart, with a reason in the trace |

## 9. Limits
- The drawing model is mine. It was checked against the b17 trace sizes and the b8 numbers in `PackedEyeGeometryTest`, not against a b18 screen.
- Display switch timing, the real cause of the SKIP, the failed film and B-09 need the owner's files.
- Media3's live effect change was read, not run.

## Contribution
- **Role:** lane V, verification specialist (Claude subagent, read-only on the app).
- **Scope:** sections 11 and 13. Lanes, private findings and design boards not covered.
- **Tools really used:** source reading, text search, git comparison of b17 and b18, Kotlin compiler on the host, two b17 traces and twelve b17 Lab reports from the owner's package, local Media3 1.9.0 source.
- **Made:** `EyeTruthTable.kt`, `LabVerdicts.kt`, `LabVerdictsCheck.kt`, `build.sh`, result table and summary, in `prototypes/lab/`.
- **Not used:** web, Gradle, emulator, device, APK, Graphify, Perfetto, REA.
- **Not checked:** the b18 Lab ZIPs and screenshots (not available here), casting, TV, real encoder behaviour.
