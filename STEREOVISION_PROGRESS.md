# StereoVision Advanced: research register and milestone report

Branch `research/stereovision-advanced`. Separate draft PR, not #179. Base: b14 `d93b35e693ca45a134732b22fcbb88f07b72d6aa`. The live development head on 27 Dec 2026 is `79aa50be`, one commit ahead, and shares no file with this branch.
**Off by default. No physical test has been done. No merge, APK or signing without the owner's approval.**

## Result in short

Half side-by-side films carry only half the columns of each eye. b14 widens them with a fixed curve (Catmull-Rom). This branch adds one optional GPU pass before the existing picture pass. It rebuilds the missing columns inside each eye with a small table of 144 filters, chosen by the direction and strength of the local edge.

- Drawn pictures: a moderate gain on patterns the filters were never fitted on (+0.95 dB clean, +0.5 dB compressed). The larger +2.7 dB on the first drawn scene is flattered, because its patterns resemble the fitting scenes.
- Live action: +1.2 dB clean on photos the filters never saw, but only +0.15 to +0.2 dB at 2 Mbps. At a bitrate like Avatar's, most of the lost detail was removed by the encoder and does not come back.
- Depth is unchanged in every test that can measure it.
- Using both eyes together, or earlier frames, is not worth it yet. Numbers below.

Every number comes from generated scenes on a computer. None is from a film, a phone or the glasses.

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
| `python3 fit.py` | fits the table again (about 7 minutes) |
| `python3 preview.py out.png` | side-by-side crops |

Needs numpy, OpenCV, scikit-image, ffmpeg with x264, and Playwright's Chromium.

## M2: the candidate

`picture/stereo/HalfSbsRebuildEffect.kt` with `HalfSbsTable.kt`. Input is the packed Half frame, output the same height at twice the width. The new columns fall between the old ones, so every output pixel is calculated; none is a plain copy. Every read is clamped inside its own eye, and results stay near the range of the surrounding pixels. Cost: 20 picture reads and 5 table reads per output pixel, plus one texture of twice the source width. The table (2,880 numbers, 4 KB of text) was fitted by least squares on our own generated scenes only; no photograph and no test scene was used. It is not a neural network and uses no third-party weights.

Luma against the truth, Picture off in both columns. "Detail" is the share of the true fine detail that survives.

| Scene | b14 dB / detail | Lanczos dB | EASU dB | Candidate dB / detail |
|---|---|---|---|---|
| Film, clean | 36.53 / .671 | 36.89 | 36.55 | **37.19 / .762** |
| Film, 2 Mbps | 32.06 / .531 | 32.16 | - | **32.21 / .593** |
| Photos, clean | 40.70 / .851 | 41.69 | - | **41.91 / .914** |
| Photos, 2 Mbps | 33.78 / .764 | - | - | **33.96 / .812** |
| Unseen drawn, clean | 29.56 / .748 | 29.97 | 29.63 | **30.51 / .842** |
| Unseen drawn, compressed (4.2 Mbps, the encoder missed 2) | 26.76 / .688 | 26.99 | 26.94 | **27.24 / .760** |
| Drawn like the fitting scenes, clean | 32.12 / .652 | - | 32.96 | **34.83 / .869** |
| Drawn like the fitting scenes, 2 Mbps | 29.82 / .590 | - | 30.27 | **30.89 / .765** |
| Grain, clean / 2 Mbps | 34.03 / 30.02 | - | - | **34.30 / 30.10** |
| Dark, clean | 47.43 / .683 | - | - | **47.92 / .735** |
| Dark, 2 Mbps | 40.61 / .383 | - | - | **40.69 / .408** |

"-" means the value isn't repeated here; `bench.py` prints it. SSIM is also best in every row.

**Read this with care.**
- Only photos and unseen drawn are fair tests. Film, drawn, grain and dark share generators with the fitting scenes, which favours the candidate.
- Part of the gain is also available today: on unseen drawn, b14 with Natural reaches 30.12 dB and the candidate with Natural 30.55.
- A test on unsoftened sharp photos gave about 0 dB gain, with detail .61 to .66. A fair verdict needs real films.
- With the Natural look on, compressed film keeps more detail (.597 to .655) but scores slightly lower in dB.
- Overshoot and false detail rise slightly.
- VMAF was not run because the library isn't available here.

### Geometry gates (17 of 17 pass)

| Gate | Result |
|---|---|
| Depth, film | median error 0.00 px clean, 0.073 px at 2 Mbps, the same as b14 (limit 0.25) |
| Depth, drawn | median 0.165 px in b14, 0.062 px here. The worst 10% are large in both, because repeating patterns can't be matched reliably |
| Light crossing the seam between the eyes | none |
| The same picture in both eyes | identical output |
| Eye swap, mirrored picture | exact |
| 1916x1078, 1920x800, 1280x720, 1918x1080, 1920x804 | moved less than 0.02 px, same black bars |
| Shimmer in motion | film 5.87 to 5.82, drawn 11.84 to 8.30, grain 8.76 to 8.74 |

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
| Fitted directional filter table | this branch | project's own | own fit, own scenes | IMPLEMENT (off by default) | best in the bench at a bounded cost |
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
| Slant search, clean-up before enlarging | this branch | own | - | REJECT_WITH_EVIDENCE | slant search is worse than b14; clean-up loses detail |
| NAFSSR | megvii-research/NAFNet 2b4af71 | MIT | terms not stated separately | BLOCKED | needs a neural runtime and weights; no phone speed evidence |
| NAFRSSR | JNUChenYiHong/NAFRSSR c1b2c38 | **no licence file** | none stated | BLOCKED | no permission to use the code; its paper reports 50 ms per image, over a whole 24 fps frame |
| PASSRnet | LongguangWang/PASSRnet acba757 | MIT | not stated separately | BLOCKED | same runtime and weights question; training-set terms not checked |
| PASMnet | LongguangWang/PAM c3a69d4 | **no licence file** | none stated | BLOCKED | no permission to use the code |
| Real-ESRGAN | xinntao/Real-ESRGAN a4abfb2 | BSD-3 | not stated separately | REJECT_WITH_EVIDENCE | by design it invents texture, which can differ between the eyes; not run |
| BasicVSR++ | ckkelvinchan/BasicVSR_PlusPlus bbd417c | Apache-2.0 | not stated separately | REJECT_WITH_EVIDENCE | uses future frames; our upper limit for earlier frames is about 0.2 dB |
| Depth and comfort guidance | ITU-R BT.2021-1 (2015), BT.1438 | - | - | reference only | **the ITU withdrew BT.2021 on 30 Apr 2020**, so it isn't a current standard. We change no depth, so no comfort limit is applied |

## M4: how it is wired

One switch: Picture Studio, Intelligence Lab, "Test: rebuild 3D detail". Stored in its own small settings file, default off. With it off the chosen passes are the same as before (test: `offLeavesTheChainExactlyAsItWas`).

It runs only when the film is Half side by side, shown on 3D glasses, proven SDR, even in width and at most 2048 wide. HDR, Dolby Vision, unknown colour, Full side by side, top/bottom and 2D are left alone, and the Lab gives the reason. It ends for the current film after two windows in a row with more than 8% of frames lost, on severe heat, or when the GPU reports a failure. The film then continues with the normal picture. It does not restart by itself, so it can't switch back and forth.

The Lab shows the passes really installed, each eye's source size, the reason, and processed frames. GPU time per frame stays "Not available", because Media3 doesn't report it. Trace lines use fixed words: `3d detail rebuild requested/effective/input/output/stopped reason`.

### Shared files changed, for Codex

| File | Change |
|---|---|
| `picture/PictureFusionPlanner.kt` | new first pass `REBUILD_COLUMNS`; optional `Input.rebuild`, default null; the Scale step gives its reason |
| `picture/PictureController.kt` | installs the pass, `setRebuild`, stops on drops, heat or GPU failure |
| `picture/PictureLab.kt`, `picture/PicturePanel.kt` | label and one switch |

Proposal for the shared snapshot: read `labReport().facts["Passes"]` and the Scale step as the effective state, and `StereoRebuildFlag.requested` as the requested state. `setRebuild(Boolean)` is the action hook for the Test Lab. No other interface is asked for.

**Rollback:** switch it off in the Lab, or revert the app commit. No database, file format or existing setting changes.

## Milestone report

- **Date, base, PR:** 27 Dec 2026, `d93b35e6`; the PR and its HEAD are on GitHub.
- **Scope done:** M0 to M3, and the software part of M4.
- **Tests:** host tests `StereoRebuildTest`, `PictureFusionPlannerTest`, `PictureLabTest`, `PictureLooksTest`. CI results are in the PR.
- **Performance:** P50/P95/P99, heat, memory and dropped frames: **not measured**, needs the devices.
- **Privacy and dependencies:** no new permission, library, model, download or network call. No film data in the repository.
- **Known limits:** Half side by side only; modest on compressed live action; one more GPU pass of unknown cost; the film pauses briefly when the switch is used.
- **Decision asked:** early review by Sole and Ash, and whether Codex may include the switch, still off, in a later private test build.
- **Next:** the device results decide. If the pass is too slow, use fewer reads. If real films show no visible gain, reject it, however good the numbers are.

## Device test plan (all PENDING)

On the Xiaomi Pad 7 and the Vivo X300 Pro with the RayNeo Air 4 Pro. Open the Lab, start a trace, compare the switch off and on at the same moment, Picture off first and then Natural.

1. Avatar Half SBS 14:57 to 16:30: faces, hair, leaves. Is it clearer without outlines or crawling?
2. Ready Player One 04:14 to 04:40, and an Endgame scene with fast movement.
3. A drawn or animated Half SBS film if there is one. The clearest gain is expected there.
4. The 3D calibration clip: depth, eye order and round shapes the same with the switch off and on.
5. The Lab lists "Rebuild 3D detail (test)" first under Passes. A Full SBS, HDR or 2D film shows the reason instead.
6. Seek, pause, swap eyes, subtitles, unplug and reconnect the glasses, with the switch on.
7. 30 minutes off and 30 minutes on: dropped frames, heat, battery, sound sync.
8. Comfort: any eye strain with the switch on that isn't there with it off?
