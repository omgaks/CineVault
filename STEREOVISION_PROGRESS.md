# StereoVision Advanced: research register and milestone report

Branch `research/stereovision-advanced`. Separate draft PR, not #179. Base: b14 `d93b35e693ca45a134732b22fcbb88f07b72d6aa`. Codex merged this research up to `7cf28c4e` into the 2.5 branch on 28 Dec 2026. This branch then took in his head `afc5be1d`, so its checks run on the combined 2.5 code. His branch was not changed.
**Off by default. No physical test has been done. No merge into `main`, no public release.** On 28 Dec 2026 the owner authorised Codex to put the corrected version into the next suitable private 2.5 test build, off by default, after successful combined checks. Research is paused until physical results arrive.

## Result in short

Half side-by-side films carry only half the columns of each eye. b14 widens them with a fixed curve (Catmull-Rom). This branch adds one optional step before the existing picture pass. It rebuilds the missing columns inside each eye with a small table of 144 filters, chosen by the direction and strength of the local edge.

Second milestone, against b14 with Picture off:

| Fair test (pictures the filters never saw) | First version | Now |
|---|---|---|
| Photos, clean | +1.21 dB | **+1.27 dB** |
| Photos, 2.7 Mbps | +0.18 dB | **+0.31 dB** |
| Drawn, clean | +0.95 dB | +0.87 dB |
| Drawn, 4.2 Mbps | +0.48 dB | **+0.53 dB** |
| GPU work on a software renderer | 100% | **45 to 56%** |

- Compressed live action gained the most, and it is still a modest step: the encoder removed most of the detail.
- Depth is unchanged in every test that can measure it.
- Every number comes from generated scenes and free photos on a computer. None is from a film, a phone or the glasses.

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

## M2: the candidate

`picture/stereo/HalfSbsRebuildEffect.kt` with `HalfSbsTable.kt`. Input is the packed Half frame, output the same height at twice the width. The new columns fall between the old ones, so every output pixel is calculated; none is a plain copy. Every read is clamped inside its own eye, and results stay near the range of the surrounding pixels.

**Two passes inside one effect.**
1. Brightness of four neighbouring columns packed into one texel (4 reads per film pixel).
2. The picture: 5 packed reads, 5 table reads (none where the picture is flat) and 2 colour reads. The first version made 25 reads per output pixel.

Colour comes from the two nearest pixels, weighted towards the one whose brightness fits. That matched or beat the four-pixel curve on every compressed scene.

**The table** (2,880 numbers, 4 KB of text) is a least-squares fit, not a neural network. The first one learned from drawn shapes and noise. The present one learned from six textures that are CC0 (camera, brick, grass, gravel, retina) or NASA public domain (Hubble), softened and compressed at several bitrates. No pixel of them is stored in the app, and the four test photos are not among them. `fit.py` reproduces it in about two minutes.

Luma against the truth. "Detail" is the share of the true fine detail that survives. The bitrates are the ones the encoder really used when asked for 2.12 Mbps on these short clips.

| Scene | b14 off, dB / detail | Lanczos | EASU | Rebuild, Picture off |
|---|---|---|---|---|
| Photos, clean | 40.70 / .851 | 41.69 | 40.59 | **41.97 / .926** |
| Photos, 2.7 Mbps | 33.78 / .764 | 33.92 | 33.84 | **34.09 / .826** |
| Unseen drawn, clean | 29.56 / .748 | 29.97 | 29.63 | **30.43 / .831** |
| Unseen drawn, 4.2 Mbps | 26.76 / .688 | 26.99 | 26.94 | **27.29 / .761** |
| Film, clean | 36.53 / .671 | 36.89 | 36.55 | **37.22 / .758** |
| Film, 3.3 Mbps | 32.06 / .531 | 32.16 | 32.12 | **32.27 / .600** |

SSIM is best in every row. Overshoot rises slightly (photos .07 to .08, unseen drawn .33 to .39 of 255). VMAF was not run because the library isn't available here. The test photos are softened the same way as the fitting textures, which may still flatter the result a little.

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

### Geometry gates (17 of 17 pass)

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

## M3: both eyes together, and earlier frames

| Idea | Best case, true alignment | With estimated alignment | Verdict |
|---|---|---|---|
| Fill one eye from the other | film 2 Mbps 33.17 to 33.95 dB | +0.25 film, +0.19 drawn. An alignment error of 1 px makes it worse than one eye alone (32.66) | PROTOTYPE_DISABLED: offline only, nothing in the app. The estimator is far too slow for playback |
| Fill from earlier frames | +0.17 film, +0.23 drawn | not tried, the best case is already too small | REJECT_WITH_EVIDENCE |

## Research decisions

Licence files were read at the revision shown on 27 Dec 2026. Nothing was copied into the app for this work.

| Method | Source, revision | Code licence | Weights | Decision | Why |
|---|---|---|---|---|---|
| Fitted directional filter table | this branch | project's own | own fit, CC0 and public-domain textures | IMPLEMENT (off by default) | best in the bench at a bounded cost |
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

**Which devices.** The first time a suitable film meets the switch, `StereoRebuildCheck` asks the GPU, away from the film:
1. Can it hold a 4096-wide picture, with full precision?
2. Does it draw a small 3D test picture as `HalfSbsReference` says, within 2 steps of 255?
3. How long does a 1920x1080 packed frame really take?

The film gets the pass only if that time, scaled to its size, is at most 30% of one of its frames (12.5 ms at 24 frames a second). The 30% is an engineering choice to be calibrated on the devices. A good answer is remembered until the system software changes. A slow or failed one is asked again when the switch is turned off and on.

**A playing film disturbs this test.** On the emulator it read 1,152 ms while a film played and 255 ms with nothing playing. Pause the film before switching on for the first time; otherwise a good device can look too slow and be refused.

**When it stops.** Two windows in a row with more than 8% of frames lost, severe heat, or a GPU fault end it for the current film, which continues with the normal picture. It never restarts by itself, so it can't switch back and forth. Heavy load only keeps it from starting.

The Lab shows what is really installed, frames rebuilt, frames dropped, the layout and how it is known, the graphics check, heat, the reason, and the speed test, marked as run on a test picture, not as playback speed.

### Real GPU tests (`StereoRebuildDeviceTest`)

They run on an Android emulator in CI through its GL driver: GPU against reference at three sizes, no light across the seam, equal and swapped eyes, size changes, the device check with a real time, a Half side-by-side clip through the real player with a seek, and the app's own controller from start to end: an unconfirmed film is refused, confirming Half starts the rebuild and frames are counted, choosing Full stops it. An emulator renders in software: this proves the picture, not the speed.

These tests found three faults the browser harness could not show, all fixed:
- Media3 sets every texture it binds to blended reading, after we asked for exact reading. The pass now sets it back before each draw.
- On perfectly level edges the shader asked for `atan(0, negative)`. The emulator's driver evidently answers 0 instead of half a turn, so those edges got the filter for upright ones. The shader no longer passes an exact zero. Such edges also lie exactly between two filter groups; a small fixed nudge now settles that in the shader, the reference and the fitting.
- The rebuild could be considered while the player had no film format yet, and nothing asked again when it arrived. With the Lab closed, a film could then play without the rebuild although the switch was on. It is now asked again as soon as the format is known.

## For Codex: integration instructions (contract 2)

| Shared file | Change |
|---|---|
| `picture/PictureFusionPlanner.kt` | first pass `REBUILD_COLUMNS`; optional `Input.rebuild`, default null; the Scale step gives its reason |
| `picture/PictureController.kt` | creates `StereoRebuildSession` and calls it; `savedLayout()` tells it the film's saved layout. Drop and heat handling live in the session, so your new suspension logic is untouched |
| `picture/PictureLab.kt`, `picture/PicturePanel.kt` | label and one switch |
| `.github/workflows/playback-startup.yml` | one more step for the device tests; triggers unchanged |

**How to take it.** `7cf28c4e` is already in your branch. The corrected version contains your `afc5be1d` and changes seven files, so it merges without a conflict:

```
git fetch origin research/stereovision-advanced
git diff --stat afc5be1d..<reviewed SHA>     # seven files expected
git merge --no-ff <reviewed SHA>
git revert -m 1 <merge commit>               # back to your present version
```

To take the whole experiment out, revert that merge first and then follow the rollback order in `CV25.md`. The reviewed SHA is in the newest note on PR #181. Don't merge PR #181 itself: its base is the older branch. If your branch has moved past `afc5be1d`, run the combined checks again, `StereoRebuildDeviceTest` included.

1. **Test Lab.** Your `picture.rebuild` step works unchanged: `requested`, `effective`, `stopped`, `frames`, `gpuFrameMs`, `labResult` and `rebuildMetrics()` all remain. Optional addition: put `after.report()` in the exported file. It has fixed keys and no title or path. Its `isolatedBenchmark.` keys must never be shown as playback speed.

| `rebuildState()` | Meaning |
|---|---|
| `requested`, `effective` | the switch, and whether the pass is really in the running chain |
| `reason`, `stopped` | why it runs or not; what ended it for this film (drops, heat, GPU fault) or null |
| `layout` | CONFIRMED_HALF, FULL, OTHER, MISMATCH, NOT_LOCAL, PENDING (not confirmed), WAITING (no film format yet, for example during a restart) |
| `deviceCheck` | NOT_CHECKED, CHECKING, PASSED, TOO_SMALL, IMPRECISE, WRONG_PICTURE, FAILED |
| `thermal` | Android's heat status now, null before Android 10 |
| `benchmark` | **isolated**: the pass alone on a test picture. `isolatedGpuMs`, `scaledToFilmMs`, `filmLimitMs` |
| `playback` | **real**: `framesRebuilt`, `lastFrameTimeUs`, `droppedFrames` (any cause, as the player reports them, in batches). `gpuMsDuringPlayback` is always null, because Media3 doesn't measure it |
| `generation` | rises with every change of the chain; compare states only within one |

2. **Content Intelligence.** Nothing here classifies content or reads a title. `confirmsHalfSbs`, `forgetPacking` and `autoSelected` are used as they are.
3. **PRISM.** Don't halve any look globally. You are right that `prism.py` lowers the whole look, not only `uSharpen`. It shows that a weaker look can be more accurate once the detail is rebuilt. It does **not** show that half the sharpening is best. That needs your controlled comparison: same film and moment, rebuild on, normal against reduced sharpening.
4. **Order.** Keep this pass first. Later passes then see square pixels. Your `installedPasses` shows it without further change.
5. **Private test candidate.** Authorised by the owner on 28 Dec 2026 after successful combined checks. Switch off.

**Rollback:** switch it off in the Lab, or revert the app commit. No database, file format or existing setting changes.

## Milestone report (integration readiness)

- **Date, base, PR:** 28 Dec 2026, `d93b35e6`; the PR and its HEAD are on GitHub.
- **Scope done:** M0 to M3, and M4 except physical tests.
- **Correction, 28 Dec 2026:** confirmed layout required, complete `rebuildState()`, separate isolated and playback figures.
- **Tests:** host tests `StereoRebuildTest`, `PictureFusionPlannerTest`, `PictureLabTest`, `PictureLooksTest`. Device tests on an emulator: `StereoRebuildDeviceTest`. CI results are in the PR.
- **Performance:** P50/P95/P99, heat, memory and dropped frames: **not measured**, needs the devices.
- **Privacy and dependencies:** no new permission, library, model, download or network call. No film data in the repository.
- **Known limits:** Half side by side only; modest on compressed live action; GPU cost on phones not yet known; the film pauses briefly when the switch is used.
- **Decision asked:** none. Research is paused until physical results arrive.
- **Next:** the device results decide. If the pass is too slow, use the smaller table. If real films show no visible gain, reject it, however good the numbers are.

## Device test plan (all PENDING)

**First, once per film:** confirm its layout as Half SBS in Cinema Void › 3D Cinema. Then **pause the film**, switch the rebuild on, wait for the speed test, play, and check that the Lab says "On" and that the rebuilt frames count up. Otherwise there is nothing to compare.

On the Xiaomi Pad 7 and the Vivo X300 Pro with the RayNeo Air 4 Pro. Open the Lab, start a trace, compare the switch off and on at the same moment, Picture off first and then Natural.

1. Avatar Half SBS 14:57 to 16:30: faces, hair, leaves. Is it clearer without outlines or crawling?
2. Ready Player One 04:14 to 04:40, and an Endgame scene with fast movement.
3. A drawn or animated Half SBS film if there is one. The clearest gain is expected there.
4. The 3D calibration clip: depth, eye order and round shapes the same with the switch off and on.
5. Note the Lab's "Rebuild speed test" on both devices. That number decides a lot. The Lab lists "Rebuild 3D detail (test)" first under Passes. A Full SBS, HDR or 2D film shows the reason instead.
6. Seek, pause, swap eyes, subtitles, unplug and reconnect the glasses, with the switch on.
7. 30 minutes off and 30 minutes on: dropped frames, heat, battery, sound sync.
8. Comfort: any eye strain with the switch on that isn't there with it off?
