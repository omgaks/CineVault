# CineVault PRISM — durable progress register

Resume point for any session. Branch `development/dec18-session-connectivity`, draft PR #179. Never reset, force-push or merge; no APK, signing or release without the owner's separate authorisation. Owner documents (b12 continuation package, PRISM package) are private and stay outside the repository. DECEMBER_ROADMAP.md keeps the detailed b12 rows, the Cinema Void inventory and the capture concurrency matrix.

Statuses: NOT_STARTED, AUDITED, IN_PROGRESS, IMPLEMENTED_UNVERIFIED, CI_PASS, PHYSICAL_PENDING, PHYSICAL_PASS, EXPERIMENTAL_DISABLED, BLOCKED, REJECTED_EVIDENCE. Nothing below has a physical pass yet. All CI_PASS rows are also PHYSICAL_PENDING.

## b12 (PRISM-00)

| ID | Status | Commit(s) | Next exact action |
|---|---|---|---|
| B12-06 trace saving | CI_PASS | dd44c74 | device: start/stop on tablet and glasses; kill mid-trace, reopen Capture Studio |
| B12-07 loudness off main | CI_PASS | f79f2cd | device: seek and open panels during analysis |
| B12-08 Halo lock + thumb under pointer | CI_PASS | d5124de, e515007 | device: forward/back scrub, both eyes |
| B12-09 reverb (output-mix aux, scoped permission) | CI_PASS | 7caa93b | device: every preset, PCM routes, Adaptive on/off |
| B12-10 projected Output selector | CI_PASS | 4deaf51 | device |
| B12-11 Sub Deck height animation | CI_PASS | 71cb1ee | device |
| B12-12 Picture reason, Promare | CI_PASS (cause OPEN) | d83a8f7, da7a048 | device: Promare 1:30–3:15, note the Picture reason |
| B12-13/14 A2 header and rail | CI_PASS | 1359eef | device: every inventory row |
| B12-15 Capture Studio | CI_PASS | 5aa3593 | device: concurrency matrix |
| B12-16 stereo evidence part 1 | CI_PASS | 293071f | part 2: 45-method audit from the b12 register; bounded visual check of an UNKNOWN_PACKING file (pair correlation of the two halves) |
| B12-01 guided transitions + Continuity | IN_PROGRESS (diagnostics CI_PASS) | add5b95 | collect owner traces (Vivo and Xiaomi, five 2D↔3D switches each) and read the `continuity …` lines; then choose the recovery per observed pattern; guided panel via CineExperiencePanel |
| B12-02 3D Cinema Living Collection | CI_PASS (93ddead, ea11ada) | owner spec 06 added: turning 3D emblem, covers every 4 s, still while a film is open or the app is behind | Files marked only "3D" are candidates: own "Layout unknown" list and "N to confirm" on the tile, never in the film count. Device: tile, reduced motion, glasses copy |
| B12-03 version selector | CI_PASS | 93ddead | `FilmVersionPanel.kt` on the film page (two or more versions with the same TMDB id). Default: picked › exact file › 3D Cinema › "main copy" › part-watched › environment. Device: tablet, glasses 2D and glasses 3D |
| B12-04 per-version resume | CI_PASS | 93ddead | No migration: positions were already per path. Fixed two film-level faults found by tests: a part-watched folded version vanished from Continue Watching, and "next" could be another version of the same film. `FilmVersionsTest` |
| B12-05 illustrated dialogs | CI_PASS | 2285574, ad3253e, 93ddead (3D preparation), f968363 | `CineExperiencePanel` now also serves: film blocked in glasses 3D (Dolby Vision/HDR/protected; stays while the controls are hidden, with steps), subtitle delete, file delete (all four callers) and folder removal. Removing actions are outlined in red, never the filled default; on TV the remote starts on Cancel. Capture results stay in the Capture Studio status line on purpose (compact notes for minor events). Device: each panel on tablet, phone and in both eyes |
| B12-17 Media Information Studio | CI_PASS (41c6180, ea11ada) | per-file ticks, select or deselect the filtered list, search, 3D filter, read selected, pause, resume, stop, retry failed, per-file state | A failed second read keeps the earlier result. Still open from spec 06: folder scope, chapters, crop, chroma and scan type, field-coverage matrix, per-field provenance. Device: whole library, film started mid-scan, unreadable file |
| B12-18 media database + exports | CI_PASS | 41c6180 | `cinevault_media_info.db` (new, one JSON record per path; re-read when size, date or reader version changes; deleted with the file). TXT/JSON/CSV to Downloads/CineVault/MediaInfo: titles and file names only, never folders, Secret or restricted items. Container 3D signalling and frame size now feed `classify` for 3D Cinema and the version list. Device: open each export in another app |
| B12-19 StereoVision research | CI_PASS (S1, c925764) | S1 applied under spec 06 item 9 and PRISM-07 (no geometry change). Research on the other eleven techniques is only partly written up |

## PRISM

| ID | Status | Next exact action |
|---|---|---|
| PRISM-01 Content Intelligence | IN_PROGRESS | Already in place before PRISM: `PictureContentDetector`, `PictureClassificationCombiner`, `PictureSourceQualityProfiler`. Added: bit depth from the codec string when the colour header is silent (Main 10), and the B12-18 record for files that aren't playing. Anything further needs the owner's PRISM package |
| PRISM-02 Picture renderer audit | AUDITED (first pass, below) | timing/thermal inventory needs a device; finish manual-slider-to-uniform map |
| PRISM-03 research + harness | IN_PROGRESS (first host harness) | JVM port of the shader maths for synthetic fixtures (identity, ramps, edges, grain, packed per-eye ramps). Open: the technology ledger for every source in the owner's research portfolio |
| PRISM-04 Fusion planner | CI_PASS 6172371 | `PictureFusionPlanner` decides passes, eye stage, enlargement and the single-sharpener rule; `PictureController.installPipeline` installs exactly its answer. Output is unchanged by design: 5,472 combinations match the old branches (`PictureFusionPlannerTest`). Every stage carries a reason, and one trace line per install names passes and stages. Removed the unused `PicturePipelineProfile`, `PictureStageSpec`, `PictureStageCapability` and `PicturePipelineProfiles` |
| PRISM-05 engines | IN_PROGRESS (sharpening CI_PASS 2a64620; F3 and F5 CI_PASS bf14db4; noise reduction added, off in Auto for films, see the clean-up benchmark) | The shipped GLSL was compiled as GLSL ES 1.00 (ANGLE/SwiftShader): all shaders link, and noise pixels match the Kotlin port within 8e-6 over 392,000 pixels. Device A/B pending: grain on a dark flat scene, red and blue line art with Anime enlargement |
| PRISM-06 presets | IMPLEMENTED_UNVERIFIED | `PictureLooks`: Auto and four looks per kind of film, 3D names only in native 3D, saved looks outside the four stay visible. Fine Tune is four collapsible sections (Detail, Clean-up, Colour, Light), each with its own reset, plus Eye Swap in native 3D. A line under the looks says what is applied and why. Old saved choices read back unchanged. Not done: a separate gamma slider (Brightness already is the midtone curve). Device: every slider moves the picture, panel height on tablet, phone and in both eyes |
| PRISM-07 StereoVision | IN_PROGRESS | done: per-eye Half SBS columns (S1), Half top/bottom rows (S5), 3D looks without added grain. Next: device comfort and sharpness check; anything that moves depth needs an owner decision |
| PRISM-08 Continuum/Neural | NOT_STARTED | spec received; offline research and prototypes only, no models added without approval |
| PRISM-09 Intelligence Lab | CI_PASS ea11ada | `PictureLab.kt`, collapsed section at the end of Picture Studio; unknown values say "Not available" (GPU time is one of them). Still open: drops, thermal state, A/B in both eyes check |
| PRISM-10 regression + challenge report | IN_PROGRESS | interim challenge below; the final one follows PRISM-06 to PRISM-09 |

## Continuity research (B12-01 extension)

- Android 16 QPR2 `DisplayManager`: `EXTERNAL_DISPLAY_CONNECTION_PREFERENCE_ASK = 0` (default, shows the dialog), `DESKTOP = 1`, `MIRROR = 2`. They are `@hide`, keyed per display **unique id**, with no settings key. `setExternalDisplayConnectionPreference(String uniqueId, int)` is `@hide @RequiresPermission(MANAGE_DISPLAYS)`, and `getExternalDisplayConnectionPreference(String)` is `@hide`. Neither is SDK or System API, so CineVault must not call them, read them or reflect into them. `Display.getUniqueId()` is also hidden.
- Supported public signals: `DisplayListener` add/remove/change, `Display.getMode()` / `getSupportedModes()`, `getFlags()` (`FLAG_PRESENTATION`), `getState()`, and `Display.getDeviceProductInfo()` (API 31: manufacturer PnP id, product id, model year).
- **Correction (Sole, b11 Vivo trace):** the Vivo does remove and recreate the display (12 reconnections, 9 geometry changes, Presentation rebuilt 23–45 ms after Android reported the display), yet showed no repeated mirror prompt. So the difference is not display retention. Remaining candidates: a remembered per-display preference on Vivo (keyed by a unique id that stays stable across modes) versus Xiaomi (a unique id that changes per mode, or a preference that isn't persisted), or OEM display management. Vivo also showed Media3 error 1000 (ExoPlaybackException, NoSuchElementException) three times at 112310 ms after repeated switching, and a new player then decoded the SBS source at the same position. Error lines now record the failing component type, renderer name and index, plus the process reconnect count.
- Superseded hypothesis: the Vivo keeps the same logical display (a mode change), or re-adds it with the same unique id so its remembered per-display preference (Mirror) applies. The Xiaomi produces a remove/add (seen in b10/b11 traces) under a new id, or doesn't persist the preference, so Android asks again. A per-display preference keyed by unique id fits both if the glasses expose a different identity per mode on Xiaomi.
- Implemented (diagnostics only, no behaviour change): `glasses/continuity/DisplayContinuity.kt` classifies each switch as MODE_CHANGE_SAME_DISPLAY, RECONNECT_SAME_PRODUCT, NEW_DISPLAY or DISCONNECTED. Trace lines: `continuity KIND id= product=<6-hex hash> mode= flags= state= presentation=`. No names or raw identifiers are logged.
- Owner evidence needed: one manual trace per device covering connect, five hardware 2D↔3D switches and disconnect, plus whether the system prompt appeared each time.
- Already preserved across a reconnect (b11): the library page (route adoption), one player and session, position and play intent (new Presentation only), exit protection. Continuity next: pause intent, subtitles and Picture/Audio state, checked across RECONNECT_SAME_PRODUCT with tests, and a guided panel only for NEW_DISPLAY / prompt-expected cases.

## PRISM-02 first-pass findings (source at 5aa3593)

| # | Finding | Evidence | Proof | Proposed handling |
|---|---|---|---|---|
| F1 | "Anime4K upscale" is a Media3 resample to the target size followed by a 5×5 luma DoG sharpen in source-texel units, i.e. bilinear enlargement plus sharpening, not Anime4K's reconstruction pipeline | `picture/PictureAnime4kUpscaleEffect.kt` 61–66 (configure returns target size), 99–137 (single-pass DoG) | source | label as sharpened enlargement in any UI or diagnostics until a real reconstruction stage is benchmarked (AGENTS rule on upscaling claims) |
| F2 | With Anime upscale active, sharpening is stacked three times: anime line boost, CAS-style sharpen, DoG. Grain/dither are added before the enlargement, so they get scaled | `PictureController.kt` 932 (effect order `[enhance, upscale]`); `PictureShader.kt` 226, 310, 332 | source | PRISM-05: one sharpener after resolve; grain/dither last. A/B on synthetic fixtures before changing output |
| F3 | Luma weights differed between passes: BT.709 in the main pass, BT.601 in the DoG pass | `PictureAnime4kUpscaleEffect.kt` `lum()` | source | **fixed**: BT.709 in both. The weights act on RGB after YUV decoding, so they follow the primaries, and 709 is also the closer match for SD (SMPTE-C is about .21/.70/.09). Effect: DoG strength on pure red and blue lines drops by 29% and 37%, green rises 22%; neutral lines are unchanged |
| F4 | Upscale eligibility never saw thermal or load state (`thermalLimited = false` was hard-coded) | `PictureController.kt` 920 | source | **fixed**: CRITICAL load from the existing performance policy now keeps Anime on enhance-only (no enlargement) |
| F5 | Grain/dither used `fract(sin(dot()))`, which depends on each GPU's sin() precision | `tools/prism/grain_hash_harness.py` | host harness; device unverified | **fixed**: `PictureNoise` permutation hash, exact in 32-bit float. Repeating-pattern spike (white noise about 14): sin 54, sin with the allowed GPU error 868, new 25. Same grain strength (std .408), one evaluation instead of two or three, same grain in both eyes. A first variant (plain sum of the two parts) was rejected: spike 974 |
| F6 | All passes run gamma-encoded in one fragment shader; each "stage" samples the source neighbourhood rather than the previous stage's output, so the stages are not truly sequential | `PictureShader.kt` 169–335 | source | acceptable for cost; document; PRISM-04 planner decides when multi-pass is worth it |
| F7 | Packed stereo is seam-safe in the main pass (taps clamped inside the eye) and the upscale is excluded in stereo (`!monoEyeRequested`) | `PictureShader.kt` 163–168; `PictureController.kt` 913 | source | keep; regression test in PRISM-03 |
| F8 | HDR/DV and unknown-bit-depth guards fail closed in the controller and in both effects (`useHdr` throws) | `PictureController.kt` evaluateAvailability; `PictureAnime4kUpscaleEffect.kt` 35 | source | keep |

Licences checked: the Anime4K GLSL is bundled with its MIT notice (`assets/anime4k/Anime4K_Upscale_DoG_x2.glsl`). Media3 is 1.9.0 (`app/build.gradle.kts` 178).

## PRISM-03 first harness result (synthetic, host, `tools/prism/sharpen_stack_harness.py`)

Shader-faithful scalar ports, luma only, flat 0.45 field with σ 0.02 grain, and a 0.2→0.8 step edge. These are not device measurements and not a quality claim about films.

| Chain | Grain gain | Edge max slope | Over/undershoot |
|---|---|---|---|
| identity | 0.99 | — | — |
| bilinear ×2 | 0.63 | 0.60 | 0 |
| ×2 + DoG (Anime4K-style, clamped to local range) | 0.74 | 0.78 | 0 |
| **CAS 0.5 → ×2 → DoG (b12 order with Anime upscale)** | **1.56** | 0.97 | **0.050** |
| ×2 → CAS 0.5 (one sharpener after resolve) | 0.88 | 0.67 | 0.033 |

Reading: the current stacked order is the crispest, but it more than doubles grain relative to the single-DoG path and is the only chain with a visible halo. The DoG alone after resampling gives most of the edge gain with no overshoot. The CAS port overshoots because the shader clamps only to [0,1], not to the local range. Source-specific evaluation (CAS 0.5, content guards from `PictureAdaptiveRepairPolicy`):

| Content | Form | Grain gain | Hard-edge overshoot | Soft-edge slope (input 0.225) | 1-px line depth (input 0.350) |
|---|---|---|---|---|---|
| Film | b12 unbounded | 2.41 | 0.067 | 0.246 | 0.415 |
| Film | **PRISM bounded** | **1.13** | **0** | 0.246 | 0.350 |
| Anime/Animation | unbounded (kept) | 2.41 | 0.067 | 0.246 | **0.415** |

Applied (reversible, two lines of shader and one flag):
- **Film:** CAS is clamped to the local range. Same soft-edge gain, no halo, about half the grain amplification.
- **Anime and Animation:** unchanged, because the bound would erase one-pixel line deepening.
- **Anime enlargement:** the in-pass CAS is skipped so the DoG after the resample is the only sharpener.
- **Native 3D:** unchanged per eye; seam clamping is covered by the harness.

The single configuration is not optimal across content, as the owner noted, so the forms differ by content.

## PRISM-05 clean-up benchmark (26 Dec 2026, `tools/prism/restore_bench.py` and `looks_check.py`)

Synthetic scenes, encoded with x264 (veryfast, CRF 17/25/31; the scripts ask for fast at 20/28/34, but this workspace replaced those settings), scored on brightness against the clean drawing. Host only, not real films.

| Filter against "do nothing" | Film | Film with grain | Anime | Dark gradient |
|---|---|---|---|---|
| FFmpeg deblock | -2.7 to -0.2 dB | -1.3 to 0.0 | 0.0 | 0.0 |
| FFmpeg hqdn3d | -3.1 to -0.7 | -0.3 to -0.2 | 0.0 | -3.5 to -0.5 |
| FFmpeg nlmeans | -1.0 to -0.5 | -2.3 to +0.1 | 0.0 to +0.1 | +0.1 to +0.3 |
| FFmpeg gradfun | -0.3 to -0.1 | 0.0 | -0.3 to 0.0 | -1.7 to -0.1 |
| Bilateral, 8 reads (s .020) | -1.5 to -0.4 | -1.0 to 0.0 | +0.1 to +0.4 | +0.1 to +0.3 |
| Bilateral, 24 reads (s .020) | -2.7 to -0.8 | -1.1 to -0.2 | +0.2 to +0.5 | +0.1 to +0.3 |

Decisions:
- **IMPLEMENT** the 8-read bilateral as "Noise reduction". It gets most of the 24-read version's gain on drawn pictures for a third of the texture reads.
- **Never in Auto for films.** On compressed film every smoothing filter lost detail, apart from one +0.13 dB result (nlmeans, grainy film, CRF 25). Auto uses it only for compressed Anime and Animation.
- **REJECT** separate deblock, hqdn3d and gradfun ports: no case where they beat the bilateral by a useful margin, and x264 already deblocks in its own loop. MPEG-2 and old MPEG-4 files were not tested.
- Restoration, shipped shader: +0.56 dB on a noisy film at high bitrate (scored against the noise-free drawing), -0.3 to -0.4 dB on heavily compressed film. It is a choice for noisy sources, not a general improvement, and the panel says so.
- Every look, Natural included, moves a clean source away from the original by design (Natural: film -3.0 dB, anime -7.8 dB at CRF 17, where the untouched file is already above 47 dB). PSNR can't say whether that looks better; only the device A/B can.

Light and colour controls: black stays 0 and white 255 at both ends of every slider, greys stay neutral, no curve folds back, and identical eyes come out identical within one step of 255.

## B12-19 StereoVision research (26 Dec 2026)

**S1. Native SBS resampling (proven in source, measured with the shipped shader).** `PictureShader.kt` snaps every packed sample to a source pixel centre (`if(uLayout>0.5) eyeUv=eyePixel*uTexel/eyeSize`). That was right when the pass was source-sized (8e8824bd). Since the output became the dual-eye surface shape (b9), the same line makes it a nearest-neighbour scaler: Half SBS columns are doubled, and a 2.40 film loses about a quarter of its rows because the eye frame is only as tall as the source (800 rows, 593 used) before Media3 enlarges it again. `SbsShaderSamplingTest` missed it because its port leaves the snap line out. `tools/prism/sbs_resample_harness.py`, synthetic scene, reference is the unsqueezed eye:

| Source | Today | Linear | Cubic | Cubic + 1080-row eye frame |
|---|---|---|---|---|
| Half SBS 1920x1080 | 34.3 dB, edge roughness x3.28 | 36.1, x0.74 | 37.0, x0.80 | 37.0, x0.80 |
| Half SBS 1920x800 (2.40) | 30.3 dB, x1.42 | 31.3, x0.53 | 31.4, x0.55 | **37.1, x0.81** |
| Full SBS 3840x1080 | 58.8 dB | 58.8 | 58.8 | 58.8 |

Applied after the owner's spec authorised correct per-eye sampling (06, item 9; PRISM-07): horizontal cubic resample inside each eye, limited to the local range, plus an eye frame of 1080 rows. Eye placement, fit, swap and seam clamping stay as they are; Full SBS is unchanged. Measured on the shipped shader: line positions 700.00 and 714.00 for true 700 and 714 (before: 699.96 and 713.94), so depth is unchanged; no light crosses the seam. Cost: three extra texture reads per pixel, and films shorter than 1080 rows now draw the 3840x1080 that 16:9 films already draw. Revert: restore the snap line and `packedOutputSize` in `PictureShader.kt`.

**S5. Half top/bottom rows (PRISM-07).** Each eye of a Half top/bottom film has half its rows, and `MonoEyeVideoEffect` enlarged them with plain linear sampling. They are now rebuilt with the same limited Catmull-Rom as Half SBS columns, inside each eye. `tools/prism/tb_resample_harness.py`, app shader, synthetic scene: 32.5 to 33.4 dB (16:9) and 31.2 to 32.1 dB (2.40). Line positions stay 700.00 and 714.00, Eye Swap still swaps, no light crosses the seam. Three extra texture reads per pixel. The unused side-by-side branch of that shader was removed.

**S2. Both eyes must be treated alike.** Studies find that blur in one eye is largely masked by the sharper eye, but a sharpness mismatch beyond a small level is itself uncomfortable (Croci et al., QoMEX 2019; De Silva et al., PV 2012). Rule: identical strength, noise and scaling in both eyes, no per-eye saving under load. The shader already does this, and F5 kept the grain identical per eye.

**S3. Depth comfort.** About one degree of screen disparity is the usual limit; a 3% of width rule is also quoted (review: arXiv 1703.04574; ITU-R BT.2293). A depth or convergence control would therefore need the glasses' field of view and a hard cap. Not started; needs an owner decision.

**S4. Recognising an unmarked 3D file by comparing its two halves (B12-16 part 2).** Technically simple, but correlating the halves of a frame to detect packing is the subject of several patents (for example US 8861837, US 9106894, US 9729852, US 9325964). Their status was not checked. REJECTED for now: the ask-once flow stays, and container signalling (B12-18) covers files that declare themselves.

## Interim challenge review (26 Dec 2026, ba3ba129 to 4d2a2d9b)

Written by the same session that did the work, by re-reading the diff against its claims. It is not a second reviewer. The final PRISM-10 report still has to follow PRISM-06 to PRISM-09.

| # | Challenge | Result |
|---|---|---|
| C1 | Does a 2D pick leak into 3D Cinema? | Yes: **fixed** in 4d2a2d9 (separate picks), with a test |
| C2 | Do technical details of a file moved to Secret stay in the media database? | Yes, although never shown or exported: **fixed** in this commit (removed on hiding; a running scan skips them). Folders hidden through the folder-level Secret list are not covered yet |
| C3 | Is the "film is open" signal real when voice is switched off? | Yes: the player registers itself always (`VideoPlayerScreen.kt` 654) |
| C4 | Did the planner change the picture? | No difference in 5,472 combinations. The copy of the old rules in the test was made by hand, so a shared misreading is possible |
| C5 | Is "exact on every GPU" proven for the grain? | By arithmetic, and on one software GLES compiler. Not yet on the Vivo or Xiaomi GPU |
| C6 | Can the version selector name a version wrongly? | A stereo label can come from a file or folder name; those say "(likely)". Resolution, codec and size come from the file |
| C7 | Unmatched films | Two files without the same TMDB id are not grouped, and Home and TV Home still list each version separately |
| C8 | 3D Cinema on the tablet without glasses | It opens the 3D file as asked, so the packed picture shows until glasses are connected |
| C9 | Were the new checksums verified independently? | No. They are what Gradle downloaded from Google's repository in CI (trust on first use), like the generated entries before them |
| C10 | Were any screens seen? | No. Compose screens were compiled and linted in CI only. Layout, focus order and per-eye drawing need the device |

## Resume commands

```
git fetch && git status --short && git log --oneline -5
gh api repos/omgaks/cinevault/commits/$(git rev-parse HEAD)/check-runs --jq '.check_runs[] | "\(.name)|\(.status)|\(.conclusion)"'
```
