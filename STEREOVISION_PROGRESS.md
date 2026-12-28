# StereoVision Advanced: research register and milestone report

Branch `research/stereovision-advanced`. Separate draft PR, not #179. Base: b14 `d93b35e693ca45a134732b22fcbb88f07b72d6aa`. Codex merged this research up to `7cf28c4e` into the 2.5 branch on 28 Dec 2026. This branch then took in his head `afc5be1d`, so its checks run on the combined 2.5 code. His branch was not changed.
**Off by default. No merge into `main`, no public release, no APK from this branch.** Milestone 3 was authorised on 29 Dec 2026, on top of b15 `9444a253`.

## Result in short (milestone 3)

The owner's first physical test (b15, Xiaomi Pad 7, RayNeo Air 4 Pro, Gravity) refused the rebuild: 13.8 ms measured, 12.5 ms allowed. **So nobody has yet seen it on the glasses.** Two things were wrong, and the limit was not one of them:

1. **The speed test was unfair.** It ran while the film played and restarted. It is now taken only while the film is paused.
2. **The rebuild was dearer than it had to be.** The new one needs 7 reads per pixel instead of 12.

| Against b14, Picture off | b15 version (M2) | **Balanced** | **Lite** |
|---|---|---|---|
| Unseen photos, 2.7 Mbps | +0.31 dB | **+0.31** | +0.19 |
| Unseen photos, clean | +1.27 | **+1.65** | +2.12 (1) |
| Unseen drawn, 4.2 Mbps | +0.53 | **+0.58** | +0.45 |
| Unseen drawn, clean | +0.87 | **+0.96** | +0.77 |
| Work on a software GPU | 100% | **64 to 71%** | **29 to 42%** |
| Passes, reads per output pixel | 2 passes, 12 + 2 | 2 passes, 7 + 2 | 1 pass, 6 |

(1) Clean pictures here carry full colour detail, which no film file has; Lite benefits from that. The compressed rows are the fair ones.

Expected on the Pad: M2's 13.8 ms scaled by the software figures gives about 9 to 10 ms for Balanced and 4 to 6 ms for Lite. **That is an estimate, not a measurement.** Only the tablet can tell. All quality numbers come from generated scenes and free photos, not films.

## M3.1: what was wrong with the speed test

| Suspect | Finding |
|---|---|
| Film, decoder, PRISM and screen at the same time | **Yes, the main fault.** The test started as soon as a film wanted the rebuild, so during playback or a restart. On the emulator the same test read 255 ms alone and 920 to 1,150 ms with a film. How much of the 13.8 ms it explains on the Pad is unknown |
| GPU speed (clock) not yet raised | **Likely.** Only 11 frames, about 0.15 s. Now 250 ms of warm-up first |
| Waiting for the GPU | **Yes.** One wait after every frame, so the GPU idled in between. Now groups of about 30 ms with one wait |
| Reading the old picture back | **Yes.** The test left out the clear that the player does before each frame, so a tile-based GPU loaded 16 MB for nothing |
| Shader building, first frame, upload | Already left out; now reported on their own |
| Only a middle value | **Yes.** Now typical (middle), slow (nine groups in ten are faster) and the GPU's own clock where the driver has one. **The slow value decides** |
| Screen refresh, app drawing | Can't be excluded from an app. A spread wider than 1.6 times counts as unsteady: neither pass nor fail |

The test makes way at once when the film starts again and then has no result. It never pauses or starts a film. A good or slow answer is remembered until the system software changes; switching off and on measures again if the rebuild was refused. The limit is unchanged: 30% of a frame, 12.5 ms at 24 frames a second.

Trace line: `3d detail rebuild check works=true fault=none balanced=typical:..,slow:..,first:..,setup:..,submit:..,gpu:..,groups:12 lite=..`

## M3.2: the cheaper design

- **Balanced.** The strength and direction of an edge gives a place on a small map (5 x 5, four strengths, 400 bytes). One blended read tells how much of three fixed filters to add. b15 read five table entries per pixel and needed roots and an angle; both are gone, and with them the driver fault found in milestone 2. The filters see a plus: four columns above and below, six in the row itself.
- **Lite.** Six columns, fixed weights, one pass, no extra picture in memory.
- **Half precision** for brightness and colour, which phone GPUs run faster. Simulated in `precision.py`: 99.5% of pixels within 1 step of 255, largest 6. The device check allows 2 steps for 99.5% and refuses a tier that misses it.
- **Memory:** Balanced keeps one extra picture of 1926 x 1080 (8 MB) as b15 did; Lite none. Both write the 3840 x 1080 result (16 MB).

What was tried on the way (brightness, unseen photos, asked for 2.1 and 8 Mbps):

| Design | Reads | 2.1 Mbps | 8 Mbps | Status |
|---|---|---|---|---|
| Catmull-Rom (b14) | 4 | 36.30 | 39.32 | baseline |
| b15 table, 144 filters | 12 | 36.87 | 40.47 | replaced, kept in Git as reference |
| 5 rows x 4, one map read | 8 | 36.87 | 40.49 | rejected: Balanced is cheaper and better at higher bitrate |
| **Plus shape, three filters (Balanced)** | **7** | **36.84** | **40.64** | implemented |
| Plus shape, direction from 5 rows ("Advanced") | 9 | 36.88 | 40.71 | rejected: +0.04 to +0.07 dB is not worth a third tier |
| Three rows of six | 9 | 36.85 | 40.67 | rejected, same reason |
| **Six columns, fixed (Lite)** | **6** | **36.62** | **40.37** | implemented |
| Four columns, fixed | 4 | 36.57 | 40.06 | rejected, Lite costs little more |

**A sober point:** Lite, a well-tuned ordinary filter, already gives a good half of the gain on heavily compressed photos, most of it at higher bitrates and all of it on drawings. The clever part of Balanced earns the rest.

## M3.3: tiers, and what happens during a film

Two tiers are worth keeping, three are not. The best one that fits the measured time is chosen. During the film:

1. Two bad windows in a row (over 8% of frames lost), or moderate heat: Balanced becomes Lite **between two frames, without restarting the film**.
2. The same again, or severe heat, or a GPU fault: back to normal PRISM for this film.
3. It never climbs back during the film. A tier that was too much once would be too much again, and each try would cost dropped frames. The next film starts at the top. This makes flapping impossible instead of unlikely.

## M3.4: PRISM and the rebuild (for Codex)

`combine.py`, averages of both eyes. Photos at 19 Mbps, near Gravity's kind of bitrate:

| Configuration | dB | SSIM | Detail | False detail |
|---|---|---|---|---|
| 1 Original | 37.07 | .9842 | .841 | .280 |
| 2 PRISM Natural | 37.14 | .9826 | .927 | .322 |
| 2 PRISM Crystal | 36.78 | .9798 | .951 | .352 |
| 3 Balanced alone | **37.75** | **.9876** | .929 | **.256** |
| 3 Lite alone | 37.65 | .9865 | .925 | .271 |
| 4 Balanced + Natural | 37.28 | .9847 | 1.007 | .302 |
| 5 Balanced + Natural, half sharpening | 37.46 | .9859 | .992 | .289 |
| 6 the same with double detail recovery | 37.46 | .9858 | .992 | .289 |
| PRISM first, then Balanced | 36.99 | .9833 | 1.026 | .317 |

The other scenes rank the same way, except that drawings gain a little from full sharpening.

- **Order:** rebuild first, PRISM after. The other way round makes more false detail in every live-action case.
- **Sharpening:** with the rebuild on, half of `uSharpen` was more accurate on all live-action scenes. Not on drawings. Suggested trial value 0.5 for film, 1.0 for Anime. This time only the sharpening was varied.
- **Detail recovery:** doubling `uMovieDetail` changed nothing measurable.
- **Crystal looks like Natural because it nearly is:** the two are 0.25 steps of 255 apart on average, while Natural is 0.7 from the original. Two limits cause it for films: `uMovieSharpenCeiling` cuts Crystal's 0.9 to 0.758, and the film sharpening may not leave the local range. Lifting the ceiling alone adds little and adds false detail. A clearer Crystal should come from local contrast or from Balanced, not from more sharpening.
- **Fusion:** Lite fits **inside** the existing fit pass (`FUSED` in `combine.py`) with the same quality (within 0.01 dB) and no pass of its own, wherever the film is shown at exactly twice its columns. That costs two more reads and saves a whole pass. It changes `PictureShader.kt`, so it is Codex's decision. Recommended for future work.

## M0: audit of b14

| Fact | Where |
|---|---|
| Native side-by-side uses one pass, layout 1, at the glasses' 3840x1080 | `picture/PictureShader.kt`, `PictureController.installPipeline` |
| Missing columns come from Catmull-Rom. Repair and sharpening read neighbours in half-width source pixels, so sideways they reach twice as far as vertically | `PictureShader.kt` |
| Enlargement is deliberately off on the glasses' eye output | `PictureFusionPlanner` |
| Half or Full is known only as the shape of one eye | `TechnicalMedia.eyeAspect`, `ExternalViewportSessionState.eyeAspect` |
| Fit, eye swap, viewport and subtitles are applied in or after the picture pass, so a pass before it leaves them alone | `PackedEyeGeometry`, `PlayerVideoSurface` |
| The Avatar sample is 1916x1078 (958 columns per eye) at about 2.1 Mbps | owner's evidence, kept outside Git |

## M1: harness (`tools/stereovision`, never shipped in the app)

`fixtures.py` draws layered stereo scenes from seed 27, with the true full-width picture, true disparity and an occlusion mask: film, drawn, unseen (drawn, with patterns kept out of the fitting), grain, dark and photos. Photos come from scikit-image: astronaut (NASA, public domain) and coffee, chelsea, rocket (CC0). Compressed versions make a real H.264 round trip at 2120 kbps. The shaders run in a headless browser and are read from the app's own source.

| Command | Purpose |
|---|---|
| `python3 bench.py film photos drawn unseen grain dark` | b14, Lanczos, EASU and the candidate against the truth |
| `python3 bench.py rejected` | first-round ideas that lost |
| `python3 geometry.py` | depth, seam, equal eyes, swap, mirror, odd sizes, shimmer |
| `python3 ceiling.py 2` | the most that both eyes, or earlier frames, could add with perfect alignment |
| `python3 stereo_real.py` | the same with estimated alignment |
| `python3 fit.py` | fits the table again (about 2 minutes) and writes it into the app source |
| `python3 prism.py` | the rebuild under every PRISM look and strength |
| `python3 cost.py` | relative cost against the first version |
| `python3 preview.py out.png` | side-by-side crops |

Needs numpy, OpenCV, scikit-image, ffmpeg with x264, and Playwright's Chromium.

## M2: the b15 version

Kept in Git at `08ce7e52` and measured by every bench as "M2". Two passes, 12 reads per output pixel, 144 filters chosen by angle, strength and clearness. Its numbers are in the tables above.

### Together with PRISM

`prism.py`, one compressed frame per scene. The rebuild improves dB and SSIM under **every** look. It also makes the looks' own sharpening partly unnecessary:

Strength here means the whole look (`uAmount`), not its sharpening alone.

| Compressed scene | b14 Natural, dB / detail / false detail | Rebuild + Natural | Rebuild + Natural at half strength |
|---|---|---|---|
| Photos | 33.67 / .845 / .438 | 33.75 / .899 / .432 | **33.93** / .866 / **.400** |
| Film | 32.08 / .577 / .519 | 32.12 / .638 / .549 | **32.25** / .607 / **.512** |
| Unseen drawn | 26.96 / .727 / .399 | **27.23** / .783 / .410 | 27.16 / .761 / .402 |
| Dark | 40.43 / .414 / .557 | 40.47 / .433 / .562 | **40.54** / .410 / **.520** |

**Finding:** with the rebuild on, a look at half strength is more accurate than today's look at full strength and keeps about as much or more real detail. Anime at full strength still overshoots on drawings (.63) and gains most from less. The presets are Codex's, so nothing is changed here; see the proposal below.

### Geometry gates (milestone 2 figures; milestone 3 passes 21 of 21 for each tier)

| Gate | Result |
|---|---|
| Depth, film | median error 0.00 px clean, 0.064 px compressed; b14 0.073 (limit 0.25) |
| Depth, drawn | median 0.165 px in b14, 0.082 px here. The worst 10% are large in both, because repeating patterns can't be matched reliably |
| Light crossing the seam between the eyes | none |
| The same picture in both eyes | identical output |
| Eye swap, mirrored picture | exact |
| 1916x1078, 1920x800, 1280x720, 1918x1080, 1920x804 | moved less than 0.05 px, same black bars |
| Shimmer in motion | film 5.87 to 5.78, drawn 11.84 to 9.70, grain 8.76 to 8.71 |

Cuts and seeks can't leave traces, because the pass keeps no earlier frame.

## Both eyes together, and earlier frames (milestone 2, unchanged)

| Idea | Best case, true alignment | With estimated alignment | Verdict |
|---|---|---|---|
| Fill one eye from the other | film 2 Mbps 33.17 to 33.95 dB | +0.25 film, +0.19 drawn. An alignment error of 1 px makes it worse than one eye alone (32.66) | PROTOTYPE_DISABLED: offline only, nothing in the app. The estimator is far too slow for playback |
| Fill from earlier frames | +0.17 film, +0.23 drawn | not tried, the best case is already too small | REJECT_WITH_EVIDENCE |

## Research decisions

Licence files were read at the revision shown on 27 Dec 2026. Nothing was copied into the app for this work.

| Method | Source, revision | Code licence | Weights | Decision | Why |
|---|---|---|---|---|---|
| Balanced: plus-shaped filters with a blended map | this branch | project's own | own fit, CC0 and public-domain textures | IMPLEMENT (off by default), awaiting physical test | M3.2 |
| Lite: six fixed columns | this branch | project's own | own fit | IMPLEMENT (off by default), awaiting physical test | M3.2 |
| Lite fused into the fit pass | this branch, `combine.py` | project's own | - | FUTURE: experimentally validated, needs Codex | M3.4 |
| Third, heavier tier | this branch | own | own | REJECT_WITH_EVIDENCE | +0.04 to +0.07 dB |
| b15's table of 144 filters | this branch | project's own | own fit, CC0 and public-domain textures | replaced by Balanced | dearer, no better |
| Bicubic without a limiter | own shader | own | - | REJECT_WITH_EVIDENCE | 33.80 dB on compressed photos, Lite 33.97 |
| Bilinear, Catmull-Rom | b14 | project's own | - | REUSE_EXISTING | the baseline and the fallback |
| Lanczos | own shader; Media3 `androidx/media` c2ad13e | Apache-2.0 | - | REJECT_WITH_EVIDENCE | better than b14, below the table everywhere |
| Jinc | not implemented | - | - | REJECT_WITH_EVIDENCE | by reasoning, not measured: a round filter is meant for enlarging both ways, and only columns are missing |
| FSR 1 EASU | GPUOpen-Effects/FidelityFX-FSR a21ffb8 | MIT | - | REJECT_WITH_EVIDENCE here, REUSE_EXISTING for flat anime | no better than b14 on film, +0.1 on unseen drawn against +0.95 |
| FSR 1 RCAS | same | MIT | - | REJECT_WITH_EVIDENCE | adds false detail, no gain on compressed film; b14 already sharpens once |
| AMD CAS | GPUOpen-Effects/FidelityFX-CAS 9fabcc9 | MIT | - | REJECT_WITH_EVIDENCE | by reasoning, not measured: a second sharpener breaks the one-sharpener rule |
| NVIDIA NIS | NVIDIAGameWorks/NVIDIAImageScaling 35e13ba | MIT | - | REJECT_WITH_EVIDENCE | studied, not run: also a directional table filter, but general; ours is fitted to missing columns |
| Anime4K | bloc97/Anime4K 7684e95 | MIT | in the shaders, MIT | REUSE_EXISTING, flat anime only | made for two-way enlargement; not run on packed 3D |
| FSRCNNX | igv/FSRCNN-TensorFlow ea173ca | GPL-3.0 | in the shader files | BLOCKED | third-party weights need the owner's approval |
| libplacebo | haasn/libplacebo aaafef9 | LGPL-2.1 | - | REJECT_WITH_EVIDENCE | needs a native library; ideas only |
| mpv, FFmpeg filters | a3348ef, 4bb3912 | GPL/LGPL mixes | - | REJECT_WITH_EVIDENCE | references only; no new native code |
| Media3 GlEffect | 1.9.0, already used | Apache-2.0 | - | REUSE_EXISTING | carries the new pass |
| Our own small network, 1,522 weights, trained here on the same data | this branch, offline only | own | own | PROTOTYPE_DISABLED | on unseen photos no better than the table (36.82 against 36.87 dB brightness, compressed) and roughly two to three times the reads. Better only on scenes like its training |
| Smaller table (3 rows instead of 5) | this branch | own | own fit | PROTOTYPE_DISABLED | keeps about 85% of the gain for 8 reads instead of 12; the fallback if devices are too slow |
| Brightness-guided colour | this branch | own | - | IMPLEMENT | see M2 |
| Slant search, clean-up before enlarging | this branch | own | - | REJECT_WITH_EVIDENCE | slant search is worse than b14; clean-up loses detail |
| NAFSSR | megvii-research/NAFNet 2b4af71 | MIT | terms not stated separately | BLOCKED | needs a neural runtime and weights; no phone speed evidence |
| NAFRSSR | JNUChenYiHong/NAFRSSR c1b2c38 | **no licence file** | none stated | BLOCKED | no permission to use the code; its paper reports 50 ms per image, over a whole 24 fps frame |
| PASSRnet | LongguangWang/PASSRnet acba757 | MIT | not stated separately | BLOCKED | same runtime and weights question; training-set terms not checked |
| PASMnet | LongguangWang/PAM c3a69d4 | **no licence file** | none stated | BLOCKED | no permission to use the code |
| Real-ESRGAN | xinntao/Real-ESRGAN a4abfb2 | BSD-3 | not stated separately | REJECT_WITH_EVIDENCE | by design it invents texture, which can differ between the eyes; not run |
| BasicVSR++ | ckkelvinchan/BasicVSR_PlusPlus bbd417c | Apache-2.0 | not stated separately | REJECT_WITH_EVIDENCE | uses future frames; our upper limit for earlier frames is about 0.2 dB |
| Depth and comfort guidance | ITU-R BT.2021-1 (2015), BT.1438 | - | - | reference only | **the ITU withdrew BT.2021 on 30 Apr 2020**, so it isn't a current standard. We change no depth, so no comfort limit is applied |

## M4: how it is wired

One switch: Picture Studio, Intelligence Lab, "Test: rebuild 3D detail". Stored in its own small settings file, default off. With it off the chosen passes are the same as before (test: `offLeavesTheChainExactlyAsItWas`), and no device check runs.

**Which films.** Only on 3D glasses, proven SDR, at most 2048 pixels wide, and only with a **confirmed Half side-by-side layout**: your saved "Half SBS" choice for this very file (Cinema Void › 3D Cinema). The player, the picture and the saved choice must agree on the same unprotected file stored on the device. That gate is Codex's `confirmedRebuildSource`. On top of it, the shape can veto the choice: a frame that can't be Half is refused.

A file name, a folder name, a 3D mark inside the file or the picture's shape is never enough, so a film named "HSBS" still needs your one-time confirmation. The saved choice is only read here, never written. Changing or forgetting it during the film takes effect at once.

Every refusal has its own reason in the Lab: not confirmed, confirmed but the shape doesn't fit, marked as Full, 2D or top/bottom, not a local file, HDR, Dolby Vision, unknown colour, protected, rotated, odd or too large sizes.

**Which devices.** The first time a suitable film meets the switch, the Lab asks you to pause the film for a few seconds. `StereoRebuildCheck` then asks the GPU: can it hold a 4096-wide picture with full precision, does each tier draw a 3D test picture as `HalfSbsReference` says, and how long does each tier take (M3.1)?

The Lab shows what is really installed, frames rebuilt, frames dropped, the layout and how it is known, the graphics check, heat, the reason, and the speed test, marked as run on a test picture, not as playback speed.

### Real GPU tests (`StereoRebuildDeviceTest`)

They run on an Android emulator in CI through its GL driver: both tiers against the reference at three sizes, no light across the seam, equal and swapped eyes, size changes, the timing with its parts kept apart, a test that makes way when the film starts, a change of tier in the middle of a real film, and the app's own controller from start to end (refused, confirmed, not tested while playing, measured at the pause, film still paused, rebuilt, stopped). An emulator renders in software: this proves the picture, not the speed.

These tests found three faults the browser harness could not show, all fixed:
- Media3 sets every texture it binds to blended reading, after we asked for exact reading. The pass now sets it back before each draw.
- On perfectly level edges the shader asked for `atan(0, negative)`. The emulator's driver evidently answers 0 instead of half a turn, so those edges got the filter for upright ones. The shader no longer passes an exact zero. Such edges also lie exactly between two filter groups; a small fixed nudge now settles that in the shader, the reference and the fitting.
- The rebuild could be considered while the player had no film format yet, and nothing asked again when it arrived. With the Lab closed, a film could then play without the rebuild although the switch was on. It is now asked again as soon as the format is known.

## For Codex: integration instructions (contract 3)

| Shared file | Change |
|---|---|
| `picture/PictureFusionPlanner.kt` | first pass `REBUILD_COLUMNS`; optional `Input.rebuild`, default null; the Scale step gives its reason |
| `picture/PictureController.kt` | creates `StereoRebuildSession` and calls it; `savedLayout()` tells it the film's saved layout. Drop and heat handling live in the session, so your new suspension logic is untouched |
| `picture/PictureLab.kt`, `picture/PicturePanel.kt` | label and one switch |
| `.github/workflows/playback-startup.yml` | one more step for the device tests; triggers unchanged |

**How to take it.** Your b15 head `9444a253` is an ancestor of this branch, so only research commits come along.

```
git fetch origin research/stereovision-advanced
git log --oneline 9444a253..<reviewed SHA>   # research commits only
git merge --no-ff <reviewed SHA>
git revert -m 1 <merge commit>               # back to the b15 behaviour
```

The reviewed SHA is in the newest note on PR #181. Don't merge PR #181 itself: its base is the older branch.

1. **Test Lab.** Your present calls work unchanged. What is new:
   - `startRebuildTrial(token, tier)` runs one tier only, if this device passed it. `endRebuildTrial(token)` restores everything.
   - `measureRebuild()` measures the device again at the next pause. **Your trial starts during playback, and nothing is measured then.** On a device that was never measured it answers `BLOCKED · pause the film for a few seconds...`. Best: let the plan pause first, wait until `deviceCheck` leaves NOT_CHECKED and CHECKING, then play.
   - `StereoRebuildCheck.onGpu { StereoRebuildCheck.draw(frame, width, height, tier) }` draws one captured packed frame with any tier, off the player. With your PRISM fixture this gives original, PRISM, Lite, Balanced and combined from **the same decoded frame**, without seeking.
   - The active PRISM values are in your own `labReport()`; the rebuild doesn't copy them.

| `rebuildState()` | Meaning |
|---|---|
| `requested`, `effective` | the switch, and whether the pass is really in the running chain |
| `reason`, `stopped` | why it runs or not; what ended it for this film (drops, heat, GPU fault) or null |
| `layout` | CONFIRMED_HALF, FULL, OTHER, MISMATCH, NOT_LOCAL, PENDING (not confirmed), WAITING (no film format yet, for example during a restart) |
| `deviceCheck` | NOT_CHECKED, CHECKING, PASSED, TOO_SMALL, IMPRECISE, WRONG_PICTURE, UNSTEADY, FAILED |
| `tier`, `ceiling` | the tier drawing now, or null; the best one still allowed for this film |
| `thermal` | Android's heat status now, null before Android 10 |
| `benchmark` | **isolated**: test picture, film paused. `isolatedGpuMs` is the slow value that decides; `scaledToFilmMs`, `filmLimitMs`; `timings` holds every tier's typical, slow, first-frame, setup, submit and GPU-clock time |
| `playback` | **real**: `framesRebuilt`, `lastFrameTimeUs`, `droppedFrames` (any cause, as the player reports them, in batches). `gpuMsDuringPlayback` is always null, because Media3 doesn't measure it |
| `generation` | rises with every change of the chain; compare states only within one |

2. **Content Intelligence.** Nothing here classifies content or reads a title. `confirmsHalfSbs`, `forgetPacking` and `autoSelected` are used as they are.
3. **PRISM.** See M3.4: order, half sharpening for films as a trial, why Crystal looks like Natural, and the fused Lite. No preset was changed here.
4. **Order.** Keep this pass first. Later passes then see square pixels. Your `installedPasses` shows it without further change.
5. **Private test candidate.** This version needs the owner's approval first. Switch off.

**Rollback:** switch it off in the Lab, or revert the app commit. No database, file format or existing setting changes.

## Milestone report (third)

- **Date, base, PR:** 29 Dec 2026, b15 `9444a253`, draft PR #181.
- **Done:** fair speed test, Balanced and Lite, easing without a restart, PRISM findings, Test Lab interface, real GPU tests.
- **Changed check:** the black-bar gate used to count every pure black pixel. It now compares whole black rows and columns. Lite had failed the old form at 1280x720, a size without bars, by 0.02% of pixels.
- **New check:** both eyes at the same scene point, by the true depth. Balanced stays within 1% of b14 or below it. Lite differs up to 4% more on drawings (limit 5%).
- **Not measured:** speed, heat, battery and drops on the devices, comfort, real films, VMAF.
- **Known limits:** Half side by side only; the gain on heavily compressed live action is small and may not be visible; detail the encoder removed does not come back. The rebuild estimates missing columns, it does not recover them.
- **Privacy, dependencies:** no new permission, library, model, download or network call. No film data in the repository.
- **Licences:** own code and own numbers. Texture sources and test photos are CC0 or NASA public domain. External methods, revisions and licences are in the table "Research decisions".
- **Next:** the physical test decides. If Balanced fits and nobody sees a difference, drop it and keep only the fused Lite.

## Physical acceptance checklist (all PENDING)

Once per device: confirm the film as Half SBS, open the Intelligence Lab, switch the rebuild on, **pause the film** and wait a few seconds until "Rebuild speed test" shows both tiers. Note the numbers. Then play: the Lab must say "On · Balanced" or "On · Lite" and the frames must count up.

1. **Gravity** 11:57 to 12:08 (spacecraft, Earth) and 44:16 to 45:05 (interior, skin). Off against on, Picture off first, then Natural. Someone else flips the switch.
2. **Spider-Verse** 06:06 to 06:25: lines. The clearest gain is expected in drawings.
3. **Avatar** 14:57 to 16:30: heavy compression. A small gain at best.
4. **Blade Runner 2049**, a dark scene: no new noise or banding.
5. **Ready Player One** 04:14 to 04:40, then 30 minutes: drops, heat, battery. Did the Lab change from Balanced to Lite? Was the change visible?
6. **Age of Ultron**: depth, eye order and Eye Swap as before.
7. Any eye strain with it on that isn't there with it off?

## Suggested Test Lab plan

Pause, `measureRebuild`, wait for the result, play. Then per film position: rebuild off, `startRebuildTrial(token, LITE)`, end, `startRebuildTrial(token, BALANCED)`, end; five seconds each with `labResult`, `report()` and the owner's blind choice. The steps between are the plan's own, so no screenshots are needed.
