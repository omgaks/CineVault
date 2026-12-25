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
| B12-01 guided transitions | NOT_STARTED | — | reuse CineExperiencePanel; offer on 3D Cinema "glasses in 2D" state; no system-prompt imitation |
| B12-02 3D Cinema Living Collection | NOT_STARTED | — | collection from `StereoPlaybackDetector.classify` (CONFIRMED/DETECTED/LIKELY) over folded films; first Movies tile; reduced-motion poster cycle |
| B12-03 version selector | AUDITED | — | extend `planDuplicateFold` (LocalVideoLibraryScreen.kt ~509) and `sameFilmGroups` (library/Duplicatedetector.kt ~120); versions keyed by file path |
| B12-04 per-version resume | AUDITED | — | resume is already per file path (`library/PlaybackMemory.kt`); prove with tests, no migration |
| B12-05 illustrated dialogs | IN_PROGRESS | 2285574, ad3253e (panel + two uses) | convert DV guard, capture result, folder removal, subtitle delete |
| B12-17 Media Information Studio | NOT_STARTED | — | Media3 `MetadataRetriever`/track formats first; FFmpeg only if already bundled; batch job off main |
| B12-18 media database + exports | NOT_STARTED | — | one per-file record (Room or prefs per existing pattern), TXT/JSON/CSV to Downloads/CineVault/MediaInfo via MediaStore like TraceExport |
| B12-19 StereoVision research | NOT_STARTED | — | see PRISM-07 |

## PRISM

| ID | Status | Next exact action |
|---|---|---|
| PRISM-01 Content Intelligence | NOT_STARTED | depends on B12-18 record |
| PRISM-02 Picture renderer audit | AUDITED (first pass, below) | timing/thermal inventory needs a device; finish manual-slider-to-uniform map |
| PRISM-03 research + harness | NOT_STARTED | JVM port of the shader maths for synthetic fixtures (identity, ramps, edges, grain, packed per-eye ramps) |
| PRISM-04 Fusion planner | NOT_STARTED | pure recipe planner over `PicturePipelineProfile` (PicturePipeline.kt); no-op identity test first |
| PRISM-05 engines | NOT_STARTED | blocked on PRISM-03 A/B evidence for any output change |
| PRISM-06 presets | NOT_STARTED | — |
| PRISM-07 StereoVision | NOT_STARTED | — |
| PRISM-08 Continuum/Neural | NOT_STARTED | research only until on-device budget is measured |
| PRISM-09 Intelligence Lab | NOT_STARTED | — |
| PRISM-10 regression + challenge report | NOT_STARTED | — |

## PRISM-02 first-pass findings (source at 5aa3593)

| # | Finding | Evidence | Proof | Proposed handling |
|---|---|---|---|---|
| F1 | "Anime4K upscale" is a Media3 resample to the target size followed by a 5×5 luma DoG sharpen in source-texel units, i.e. bilinear enlargement plus sharpening, not Anime4K's reconstruction pipeline | `picture/PictureAnime4kUpscaleEffect.kt` 61–66 (configure returns target size), 99–137 (single-pass DoG) | source | label as sharpened enlargement in any UI or diagnostics until a real reconstruction stage is benchmarked (AGENTS rule on upscaling claims) |
| F2 | With Anime upscale active, sharpening is stacked three times: anime line boost, CAS-style sharpen, DoG. Grain/dither are added before the enlargement, so they get scaled | `PictureController.kt` 932 (effect order `[enhance, upscale]`); `PictureShader.kt` 226, 310, 332 | source | PRISM-05: one sharpener after resolve; grain/dither last. A/B on synthetic fixtures before changing output |
| F3 | Luma weights differ between passes: BT.709 in the main pass, BT.601 in the DoG pass | `PictureShader.kt` 147; `PictureAnime4kUpscaleEffect.kt` 112 | source | unify per source matrix when PRISM-04 carries colour facts |
| F4 | Upscale eligibility never saw thermal or load state (`thermalLimited = false` was hard-coded) | `PictureController.kt` 920 | source | **fixed**: CRITICAL load from the existing performance policy now keeps Anime on enhance-only (no enlargement) |
| F5 | Grain/dither uses the `fract(sin(dot()))` hash, which is known to band or repeat on some mobile GPUs at large coordinates | `PictureShader.kt` 146 | literature; device unverified | replace with an integer-style hash after a fixture test |
| F6 | All passes run gamma-encoded in one fragment shader; each "stage" samples the source neighbourhood rather than the previous stage's output, so the stages are not truly sequential | `PictureShader.kt` 169–335 | source | acceptable for cost; document; PRISM-04 planner decides when multi-pass is worth it |
| F7 | Packed stereo is seam-safe in the main pass (taps clamped inside the eye) and the upscale is excluded in stereo (`!monoEyeRequested`) | `PictureShader.kt` 163–168; `PictureController.kt` 913 | source | keep; regression test in PRISM-03 |
| F8 | HDR/DV and unknown-bit-depth guards fail closed in the controller and in both effects (`useHdr` throws) | `PictureController.kt` evaluateAvailability; `PictureAnime4kUpscaleEffect.kt` 35 | source | keep |

Licences checked: the Anime4K GLSL is bundled with its MIT notice (`assets/anime4k/Anime4K_Upscale_DoG_x2.glsl`). Media3 is 1.9.0 (`app/build.gradle.kts` 178).

## Resume commands

```
git fetch && git status --short && git log --oneline -5
gh api repos/omgaks/cinevault/commits/$(git rev-parse HEAD)/check-runs --jq '.check_runs[] | "\(.name)|\(.status)|\(.conclusion)"'
```
