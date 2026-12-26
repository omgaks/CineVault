# CineVault PRISM — durable progress register

Resume point for any session. Branch `development/dec18-session-connectivity`, draft PR #179. Never reset, force-push or merge; no APK, signing or release without the owner's separate authorisation. Owner documents (b12 continuation package, PRISM package) are private and stay outside the repository. DECEMBER_ROADMAP.md keeps the detailed b12 rows, the Cinema Void inventory and the capture concurrency matrix.

**Owner test build b12 is frozen at `ea11ada`; Codex packages and signs it.** Everything committed after it (looks and Fine Tune, noise reduction, top/bottom rows, EASU, fault F9, second Studio batch, stream signalling) is not in that build. Do not test for it there. In that build keep Anime and Animation Sharpness at 80% or lower (F9).

Statuses: NOT_STARTED, AUDITED, IN_PROGRESS, IMPLEMENTED_UNVERIFIED, CI_PASS, PHYSICAL_PENDING, PHYSICAL_PASS, EXPERIMENTAL_DISABLED, BLOCKED, REJECTED_EVIDENCE. Nothing below has a physical pass yet. All CI_PASS rows are also PHYSICAL_PENDING.

## b12 (PRISM-00)

| ID | Status | Commit(s) | Next exact action |
|---|---|---|---|
| B12-06 trace saving | CI_PASS | dd44c74 | device: start/stop on tablet and glasses; kill mid-trace, reopen Capture Studio |
| B12-07 loudness off main | CI_PASS | f79f2cd | device: seek and open panels during analysis |
| B12-08 Halo lock + thumb under pointer | CI_PASS | d5124de, e515007 | device: forward/back scrub, both eyes |
| B12-09 reverb (output-mix aux, scoped permission) | SUPERSEDED by B13-10 | 7caa93b | device: every preset, PCM routes, Adaptive on/off |
| B12-10 projected Output selector | CI_PASS | 4deaf51 | device |
| B12-11 Sub Deck height animation | CI_PASS | 71cb1ee | device |
| B12-12 Picture reason, Promare | CI_PASS (cause OPEN) | d83a8f7, da7a048 | device: Promare 1:30–3:15, note the Picture reason |
| B12-13/14 A2 header and rail | CI_PASS | 1359eef | device: every inventory row |
| B12-15 Capture Studio | CI_PASS | 5aa3593 | device: concurrency matrix |
| B12-16 stereo evidence | CI_PASS (part 1, 293071f); part 2 CI_PASS 4660deb | 45-method audit below. New: 3D signalling inside the video stream (x264 frame packing), MVC and MV-HEVC recognised. Library and player read the same stored record. Device: read a real 3D rip in the Studio, then open it on the glasses |
| B12-01 guided transitions + Continuity | IN_PROGRESS (diagnostics CI_PASS) | add5b95 | collect owner traces (Vivo and Xiaomi, five 2D↔3D switches each) and read the `continuity …` lines; then choose the recovery per observed pattern; guided panel via CineExperiencePanel |
| B12-02 3D Cinema Living Collection | CI_PASS (93ddead, ea11ada) | owner spec 06 added: turning 3D emblem, covers every 4 s, still while a film is open or the app is behind | Files marked only "3D" are candidates: own "Layout unknown" list and "N to confirm" on the tile, never in the film count. Device: tile, reduced motion, glasses copy |
| B12-03 version selector | CI_PASS | 93ddead | `FilmVersionPanel.kt` on the film page (two or more versions with the same TMDB id). Default: picked › exact file › 3D Cinema › "main copy" › part-watched › environment. Device: tablet, glasses 2D and glasses 3D |
| B12-04 per-version resume | CI_PASS | 93ddead | No migration: positions were already per path. Fixed two film-level faults found by tests: a part-watched folded version vanished from Continue Watching, and "next" could be another version of the same film. `FilmVersionsTest` |
| B12-05 illustrated dialogs | CI_PASS | 2285574, ad3253e, 93ddead (3D preparation), f968363 | `CineExperiencePanel` now also serves: film blocked in glasses 3D (Dolby Vision/HDR/protected; stays while the controls are hidden, with steps), subtitle delete, file delete (all four callers) and folder removal. Removing actions are outlined in red, never the filled default; on TV the remote starts on Cancel. Capture results stay in the Capture Studio status line on purpose (compact notes for minor events). Device: each panel on tablet, phone and in both eyes |
| B12-17 Media Information Studio | CI_PASS (41c6180, ea11ada, 4660deb) | added: folder filter, chapters, coded size and crop, colour detail, scan type, tier, transfer, levels, eye order, source of every value in the JSON. Field list: MEDIA_INFO_COVERAGE.md. All files are read once more because the record format changed. Device: whole library, film started mid-scan, unreadable file |
| B12-18 media database + exports | CI_PASS | 41c6180 | `cinevault_media_info.db` (new, one JSON record per path; re-read when size, date or reader version changes; deleted with the file). TXT/JSON/CSV to Downloads/CineVault/MediaInfo: titles and file names only, never folders, Secret or restricted items. Container 3D signalling and frame size now feed `classify` for 3D Cinema and the version list. Device: open each export in another app |
| B12-19 StereoVision research | CI_PASS (S1, c925764) | S1 applied under spec 06 item 9 and PRISM-07 (no geometry change). Research on the other eleven techniques is only partly written up |

## PRISM

| ID | Status | Next exact action |
|---|---|---|
| PRISM-01 Content Intelligence | IN_PROGRESS | Already in place before PRISM: `PictureContentDetector`, `PictureClassificationCombiner`, `PictureSourceQualityProfiler`. Added: bit depth from the codec string when the colour header is silent (Main 10), and the B12-18 record for files that aren't playing. Anything further needs the owner's PRISM package |
| PRISM-02 Picture renderer audit | AUDITED (first pass, below) | timing/thermal inventory needs a device; finish manual-slider-to-uniform map |
| PRISM-03 research + harness | CI_PASS 4660deb | ledger with a verdict per source below; harnesses in `tools/prism` run the app's own shaders |
| PRISM-04 Fusion planner | CI_PASS 6172371 | `PictureFusionPlanner` decides passes, eye stage, enlargement and the single-sharpener rule; `PictureController.installPipeline` installs exactly its answer. Output is unchanged by design: 5,472 combinations match the old branches (`PictureFusionPlannerTest`). Every stage carries a reason, and one trace line per install names passes and stages. Removed the unused `PicturePipelineProfile`, `PictureStageSpec`, `PictureStageCapability` and `PicturePipelineProfiles` |
| PRISM-05 engines | IN_PROGRESS | CI_PASS: film sharpening 2a64620, F3 and F5 bf14db4, noise reduction ef99c2f. CI_PASS 4660deb: EASU replaces the Anime enlargement, Sharpness works during it, and the full-Sharpness fault F9 is fixed. Next: device A/B; the choice for film enlargement (candidate below) |
| PRISM-06 presets | CI_PASS ef99c2f | `PictureLooks`: Auto and four looks per kind of film, 3D names only in native 3D, saved looks outside the four stay visible. Fine Tune is four collapsible sections (Detail, Clean-up, Colour, Light), each with its own reset, plus Eye Swap in native 3D. A line under the looks says what is applied and why. Old saved choices read back unchanged. Not done: a separate gamma slider (Brightness already is the midtone curve). Device: every slider moves the picture, panel height on tablet, phone and in both eyes |
| PRISM-07 StereoVision | CI_PASS 827bb84 | done: per-eye Half SBS columns (S1), Half top/bottom rows (S5), 3D looks without added grain. Next: device comfort and sharpness check; anything that moves depth needs an owner decision |
| PRISM-08 Continuum/Neural | RESEARCH DONE: **reject** temporal noise reduction for now | bench below. Neural work stays blocked on the owner's approval of weights and a runtime |
| PRISM-09 Intelligence Lab | CI_PASS ea11ada | `PictureLab.kt`, collapsed section at the end of Picture Studio; unknown values say "Not available" (GPU time is one of them). Still open: drops, thermal state, A/B in both eyes check |
| PRISM-10 regression + challenge report | IN_PROGRESS | interim challenge below; the final one follows PRISM-06 to PRISM-09 |

## b13 (owner evidence of 26 Dec 2026, build ea11adaf)

Evidence: 8 traces, 15 screenshots, 2 clips, 3 media exports, kept outside Git. "Physical" is always the owner's check; nothing below claims it.

| ID | Finding | Cause | Status |
|---|---|---|---|
| B13-01a | Stalled films never recovered by themselves | **PROVEN.** `receiverTransport()` returns an object for local playback too, so `!= null` marked every stall as "remote" and ended the watch on its first tick (all 1.0 s "cancelled" lines). Also: a seek inside one long wait ended the watch for good | FIXED, host tests; physical pending |
| B13-01b | Promare froze with 0.5 to 0.8 s still buffered | **STRONGLY SUPPORTED.** Media3 stops loading at its size limit and gives up kept-back film only below 0.5 s ahead; the decoder ran dry above that, so neither side moved. All ten stalls sit at the end of the last loaded piece. `LoadFloorTest` freezes under the old rule and runs under the new one | FIXED (`CineLoadControl`: always load below 4 s ahead); physical pending |
| B13-01c | What fills the memory so early in Promare | **OPEN.** Suspect: five heavily styled subtitle tracks. New `bufferKb` in the trace answers it | needs one Promare trace |
| B13-13 | Capture Studio said "unavailable" without a reason | source. The calibration clip was refused because only files in the library may be captured | FIXED: one sentence names the reason (not in the library, private, protected, HDR, glasses not connected) and says beforehand when a film will be black. A file without a colour label counts as SDR, as it already did for the glasses picture. A trace can start without glasses |
| B13-02 | Tracing could only be started inside Capture Studio, with glasses connected | source | FIXED: Record trace in Settings > Diagnostics and in the player's info panel; one trace runs through connect and disconnect. Traces also dropped their oldest lines silently (6262 is exactly 4,000 lines and has lost its start): the limit is 8,000 and a loss is stated on screen and in the file |
| B13-03 | Picture stretched at every start on 3D glasses | **PROVEN.** The black cover was lifted when the eye layout was installed, 0.36 to 0.89 s before the first frame made with it. The previous frame was meanwhile stretched to the new size. Seen at every dual-eye start in the traces (for example 6262, 13:56:52.907 to 53.363) | FIXED (`EyeFrameGate`), host tests; physical pending. Still open: the second start of the decoder itself (about 0.5 s) |
| B13-04 | Halo pointer, thumb and preview separate | **SOURCE, not visible in the traces.** The "slide up for finer scrubbing" rule slowed the thumb when the pointer drifted up; the last step of the pointer was lost on release; taking hold needed 450 ms | FIXED: no slow scrub on the glasses, release lands exactly, 160 ms hold when the pointer is on the bar, `halo scrub end` trace line; physical pending |
| B13-05 | Double tap followed the resting pointer, not the finger | **PROVEN** (22f7: pointer fixed at x=785, every double tap went forward; at x=119 every one went back) | FIXED (`PadTapSide`), host tests; physical pending. A visible button under the pointer still gets the tap |
| B13-06 | 3D Cinema tile missing | **PROVEN (source).** The tile was drawn only under "Movies"; the library opens on "All" | FIXED: first tile in both; Back returns to where it was opened. Offline detection by file name was already in place |
| B13-07 | Copies not grouped | **PROVEN (source).** Grouping needed an online match (TMDB id) | FIXED: `groupFilmVersions` also joins the same title and year; without a year the title must match and running times agree within 90 s (needs the media scan). A file fitting two films joins neither. No manual link or unlink yet. Metadata keys in the private build remain a packaging check for Codex |
| B13-08 | Typing without delete; Media Information loses its place | **Delete: STRONGLY SUPPORTED.** The drawn keyboard sent key events, which Android drops for a window without input focus | FIXED: delete edits the text directly. A field in the glasses now opens the owner's own keyboard on the tablet (`TabletKeyboard.kt`), mirrored into the glasses. Studio filter, search, folder, ticks and scroll survive a film; the scan already did |
| B13-09 | Audio Output opened on neither screen | **PROVEN (source).** The projected film was drawn outside `ProjectedWindows`, so every dialog opened from the player in the glasses had no window and drew nothing (also the subtitle choice sheet) | FIXED: the film has its own dialog and typing hosts, once per eye in 3D; controls stay while the selector is open. The real route now comes from the film's own audio track (`RoutedOutput`), shown as playing on / asked for |
| B13-10 | Reverb reported as applied but hardly heard | **OPEN for the old effect:** Android's reverb is a vendor effect on one output's mix and can't be measured from the app | REPLACED: CineVault's own reverb inside the player (`RoomReverb.kt`), stereo, no added delay, no new dependency. Host measurements: decay 0.31, 0.55, 0.94, 1.5 and 2.4 s from Small Room to Large Hall, added sound 7 to 8 dB under the film, speech 10 to 13 dB under, no clipping, no click on change, bit-exact when off. The `MODIFY_AUDIO_SETTINGS` permission is gone again. Six Experiences added (Studio Reference to Midnight Cinema), each setting tone, bass, width, room and dynamics. Listening check pending |
| B13-11 | Playback stops at every 2D/3D switch | **PROVEN.** The glasses' screen disappears for 1.5 to 7 s, CineVault pauses, and nothing resumed it | FIXED (`ResumeAfterReconnect`): resumes only its own pause, same film, within 45 s; a 3D film waits until the glasses are back in 3D. The existing return-to-3D reminder and the bounded audio retry are unchanged. Android's prompt on the Xiaomi stays; no public API can answer it. Vivo trace still needed |
| B13-12 | Spider-Verse treated as a film | **PROVEN from traces:** no title in the private build had an online match (`matched=false`, no genres), so only the picture check was left, and it was unclear. A second look used the same six moments, so it could only repeat itself | FIXED: each look uses other moments; a content choice made on one copy applies to every copy of that film; the Lab opens from the top of Picture. Online matching itself needs the provider keys in the private build (Codex) |

Corrections to the review: the recovery failure was neither a stale owner nor effect restarts (13-01a). In 13-03 the 1.7778 shape itself was not on screen: the cover hid it, and the damage came after the cover was lifted. In B13-09 there was no mismatch between requested and actual output: "selected=Tablet" in the trace is Android's own media picker label, while CineVault asked for HDMI and got HDMI. The traces contain no attempt to choose another output, because the selector never appeared.

CI: 5 of 5 on `d924ff3d` + `c150d7ce` + `e67d6412` (run on e67d6412) and on `bc3ab917`. `d924ff3d` alone failed one outdated test (PlaybackIoTest wording), corrected in c150d7ce. Rows marked FIXED are CI_PASS and PHYSICAL_PENDING.

**Checkpoint: recommended commit for the private b13 build is `bc3ab917737e8cdbf147867fd324769da9e1f7e5`** (later commits up to this line only change documents). Building it needs the owner's authorisation; Codex packages it.

Open after b13: what fills memory in Promare (`bufferKb`), the second decoder start at film opening (about 0.5 s of black in 3D), manual link/unlink of film copies, provider keys in the private build, Vivo continuity trace, device cost and looks A/B for PRISM-05 to 07.

### b13 challenge review (same session, not a second reviewer)

| # | Challenge | Result |
|---|---|---|
| D1 | Can the new black cover stay on for ever? | It opens on the first frame after the old renderer stops, or on any frame drawn 250 ms later, and on every failure path. If no frame is ever drawn, the screen stays black, as before |
| D2 | Can the loading floor use too much memory? | It only loads below 4 s ahead and stops at 8 s, so it can pass the size limit by a few seconds of film. Not measured on a device |
| D3 | Is Promare's freeze proven to be this deadlock? | No. The traces fit it and the replay reproduces it, but no trace shows the player's memory use |
| D4 | Does the double tap take a tap away from a button? | No, but a double tap with the pointer resting on a visible button presses that button twice |
| D5 | Were the tablet keyboard, selector and dialogs seen working? | No. Compiled and unit-tested only; focus, per-eye drawing and the keyboard need the device |
| D6 | Is the new reverb better than Android's? | It is measurable and equal on every output. Whether it sounds better is a listening question |
| D7 | Can grouping hide a different film? | Two films with the same title and year and similar length would fold together. The copies sheet still lists both; there is no unlink yet |
| D8 | Can automatic resume surprise? | It can start sound within 45 s of plugging the glasses back in, but only for a film CineVault itself paused |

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
| F1 (**closed**: replaced by EASU, screen text now says "Anime enlargement") | "Anime4K upscale" is a Media3 resample to the target size followed by a 5×5 luma DoG sharpen in source-texel units, i.e. bilinear enlargement plus sharpening, not Anime4K's reconstruction pipeline | `picture/PictureAnime4kUpscaleEffect.kt` 61–66 (configure returns target size), 99–137 (single-pass DoG) | source | label as sharpened enlargement in any UI or diagnostics until a real reconstruction stage is benchmarked (AGENTS rule on upscaling claims) |
| F2 | With Anime upscale active, sharpening is stacked three times: anime line boost, CAS-style sharpen, DoG. Grain/dither are added before the enlargement, so they get scaled | `PictureController.kt` 932 (effect order `[enhance, upscale]`); `PictureShader.kt` 226, 310, 332 | source | PRISM-05: one sharpener after resolve; grain/dither last. A/B on synthetic fixtures before changing output |
| F3 | Luma weights differed between passes: BT.709 in the main pass, BT.601 in the DoG pass | `PictureAnime4kUpscaleEffect.kt` `lum()` | source | **fixed**: BT.709 in both. The weights act on RGB after YUV decoding, so they follow the primaries, and 709 is also the closer match for SD (SMPTE-C is about .21/.70/.09). Effect: DoG strength on pure red and blue lines drops by 29% and 37%, green rises 22%; neutral lines are unchanged |
| F4 | Upscale eligibility never saw thermal or load state (`thermalLimited = false` was hard-coded) | `PictureController.kt` 920 | source | **fixed**: CRITICAL load from the existing performance policy now keeps Anime on enhance-only (no enlargement) |
| F5 | Grain/dither used `fract(sin(dot()))`, which depends on each GPU's sin() precision | `tools/prism/grain_hash_harness.py` | host harness; device unverified | **fixed**: `PictureNoise` permutation hash, exact in 32-bit float. Repeating-pattern spike (white noise about 14): sin 54, sin with the allowed GPU error 868, new 25. Same grain strength (std .408), one evaluation instead of two or three, same grain in both eyes. A first variant (plain sum of the two parts) was rejected: spike 974 |
| F6 | All passes run gamma-encoded in one fragment shader; each "stage" samples the source neighbourhood rather than the previous stage's output, so the stages are not truly sequential | `PictureShader.kt` 169–335 | source | acceptable for cost; document; PRISM-04 planner decides when multi-pass is worth it |
| F7 | Packed stereo is seam-safe in the main pass (taps clamped inside the eye) and the upscale is excluded in stereo (`!monoEyeRequested`) | `PictureShader.kt` 163–168; `PictureController.kt` 913 | source | keep; regression test in PRISM-03 |
| F8 | HDR/DV and unknown-bit-depth guards fail closed in the controller and in both effects (`useHdr` throws) | `PictureController.kt` evaluateAvailability; `PictureAnime4kUpscaleEffect.kt` 35 | source | keep |

Licences checked: the Anime4K GLSL is bundled with its MIT notice (`assets/anime4k/Anime4K_Upscale_DoG_x2.glsl`). Media3 is 1.9.0 (`app/build.gradle.kts` 178).

| F9 | **Fault, in every build so far including `f80ff07` (b11) and `ea11ada` (b12):** Anime or Animation at 100% Sharpness divided by zero in flat areas darker than mid grey. Flat grey 115 came out as 0 (black) and slight noise was amplified up to 89 times | `PictureShader.kt` peak `-1/mix(9,4,s)`: at s = 1 the divisor `1+4w` is 0 | shipped shader, host | **fixed**: the curve is unchanged up to 80% and then climbs gently (noise gain at 100% about 5). Films were safe: their sharpness is capped |
| F10 | The Sharpness slider did nothing while Anime enlargement was on | the planner set `uSharpen` to 0 and the enlargement had a fixed strength | source | **fixed** with the enlargement change |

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

## PRISM-05 enlargement benchmark (26 Dec 2026, `tools/prism/scale_bench.py`, `anime_chain.py`)

Synthetic drawings shrunk and enlarged back to 1280x720; closeness to the full-size drawing in dB. Host only.

| Method (texture reads) | Anime 480p | Anime 360p | Anime 360p compressed | Film 480p | Film 360p | Film 360p compressed |
|---|---|---|---|---|---|---|
| Linear (1) | 33.8 | 31.8 | 30.9 | 46.2 | 43.2 | 36.1 |
| Old: linear + Anime4K-style sharpen (26) | 34.6 | 32.3 | 31.5 | 48.4 | 45.6 | 36.6 |
| Catmull-Rom, limited (16) | 35.4 | 33.2 | 31.9 | 50.1 | 47.6 | 36.5 |
| Lanczos3, limited (36) | 36.4 | 33.8 | 32.3 | 51.5 | **50.4** | 36.6 |
| Jinc, limited (37) | 35.7 | 33.1 | 31.8 | **51.9** | **50.4** | **36.7** |
| **EASU, now shipped for Anime (12)** | **36.7** | **34.2** | **32.5** | 49.3 | 47.4 | 36.5 |

- **IMPLEMENT** EASU for the Anime enlargement (MIT, notice in `assets/licenses/FidelityFX-FSR.txt`). Whole chain against the old one, at the default Sharpness: +1.3 to +1.6 dB and stronger edges, but noise x1.29 instead of x1.04, because Sharpness now takes effect there (at 0% it is the same as before). No second sharpening pass is needed.
- Eligibility is unchanged: confirmed Anime, proven SDR, no load or dropped frames.
- Fewer texture reads doesn't prove it is faster. GPU time is unmeasured.
- **Candidate, not built:** Lanczos or Jinc for films. Clear gain on clean small files, almost none on compressed ones, three times the reads, and it would switch enlargement on for films. Needs a device cost check first.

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

## PRISM-08 temporal noise reduction (26 Dec 2026, `tools/prism/temporal_noise_bench.py`)

Synthetic moving scene with a hard cut; closeness to the clean picture in dB, light noise. Host only. "Spatial" stands in for the noise reduction already shipped.

| Camera | Spatial | Time only, guarded, cut reset | Time and space | Plain frame blending |
|---|---|---|---|---|
| Still | 42.9 | 43.4 | **44.0** | 44.9 |
| Slow pan (0.37 px per frame) | **43.1** | 40.7 | 42.6 | 34.0 |
| Pan (2.3 px per frame) | **43.1** | 37.6 | 41.9 | 26.0 |

- **REJECT** without motion search. It gains about 1 dB only when the camera is perfectly still and loses as soon as it moves. With strong noise the shipped filter won in every case.
- Plain blending leaves trails about 10 to 40 times stronger behind moving edges and shows the old scene after a cut.
- Real motion search needs several more passes and a stored frame per eye. Not worth it before the device cost of the present passes is known.

## PRISM-03 technology ledger

Revisions and licence files checked on 26 Dec 2026. "Weights" are trained models; their terms are separate and were not cleared.

| Source (revision) | Licence file | Verdict | Why |
|---|---|---|---|
| AMD CAS (9fabcc9) | MIT | REUSE_EXISTING | the picture pass already uses this idea; films limited, Anime unlimited, F9 fixed |
| AMD FSR 1.0 EASU (a21ffb8) | MIT | IMPLEMENT | best Anime enlargement of eight tried |
| AMD FSR 1.0 RCAS | MIT | REJECT_WITH_EVIDENCE | would be a second sharpener; EASU alone already beat the old chain |
| NVIDIA NIS (35e13ba) | MIT | BLOCKED | written as a compute shader with coefficient textures, which our OpenGL ES 2.0 passes can't run; not measured. EASU covers the same job |
| Anime4K (7684e95) | MIT | REJECT_WITH_EVIDENCE (Upscale DoG); others PROTOTYPE_DISABLED | our single-pass version lost to EASU. The network-based Restore and Upscale shaders need many passes and were not measured |
| libplacebo (aaafef9) | LGPL 2.1 | REUSE_EXISTING as reference | the limited Jinc idea was measured; no code taken |
| mpv (b7b815e) | GPL 2+ / LGPL | REUSE_EXISTING as reference | scaler and dither practice; no code taken |
| FFmpeg filters | GPL/LGPL by filter | REJECT_WITH_EVIDENCE | deblock, hqdn3d and gradfun lost to a small bilateral; used as the reference in the benchmark |
| Media3 1.9.0 effects | Apache 2.0 | REUSE_EXISTING | carries the whole chain; its Lanczos effect is an option for the film candidate |
| FSRCNNX (ea173ca) | GPL 3 and MIT files | PROTOTYPE_DISABLED | shader network; weights not cleared, not measured |
| Real-ESRGAN (a4abfb2) | BSD 3 | BLOCKED | weights and a runtime need the owner's approval; can invent detail |
| BasicVSR++ (bbd417c) | Apache 2.0 | REJECT_WITH_EVIDENCE for live playback | its published design uses future frames, which a player doesn't have |
| NAFSSR (2b4af71) | MIT | BLOCKED | needs weights and a runtime; offline first |
| PASSRnet (acba757) | MIT | BLOCKED | needs weights and a runtime; offline first |
| Depth and comfort guidance | reading only | REUSE_EXISTING | S2, S3; no depth change without an owner decision |

## B12-16 part 2: the 45 stereo methods

| Methods | State |
|---|---|
| 1, 2 Matroska/WebM StereoMode; 4 MP4 st3d | in use through Media3, once, not counted twice |
| 10, 11 frame-packing message in H.264 and HEVC; 14 same signal in FFmpeg | **new**: read from the first coded picture. Later changes inside a film are not followed. HEVC tested with hand-built data only |
| 12 MVC; 13 MV-HEVC | **new**: named as two-view files that play in 2D |
| 19, 20, 21 name markers; 22 parent folder | in use; folder and plain "3D" only suggest |
| 26 your choice for this file | in use, always wins |
| 8, 29 frame shape | supports a marker, never decides alone |
| 9 custom tags; 23 .mk3d; 24 NFO; 25 saved reports | not used. A later, low-risk addition would be .mk3d as a hint |
| 27 same file recognised after a move | not used; size, date and path only |
| 3 linked planes; 5, 6 Apple view boxes; 7 spatial XML; 15 paired tracks | not read: Media3 doesn't expose them, and CineVault can't play them in 3D |
| 16, 17 Blu-ray structures; 44 broadcast; 45 DASH | out of scope for local files |
| 18 depth streams | out of scope: nothing to render them with |
| 28 online catalogue | not used: no new network service |
| 30 to 39 comparing picture halves | REJECTED for now, see S4 (patents, status unchecked). The new stream reading covers part of the need |
| 40, 41, 42 interleaved, alternating, anaglyph by picture | research only; interleaved and alternating are named when the stream says so |
| 43 trained classifier | needs a model and a corpus: owner decision |

When container and stream disagree the result is "conflict" and neither is used.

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
| C2 | Do technical details of a file moved to Secret stay in the media database? | Yes, although never shown or exported: **fixed** in this commit (removed on hiding; a running scan skips them). Folder-level hiding: see C2b |
| C2b | Did hiding an episode or a whole folder on the series page also clean the media database? | No: that page saves the Secret list itself and skipped the cleanup. **Fixed at the source**: saving either Secret list now does it |
| C3 | Is the "film is open" signal real when voice is switched off? | Yes: the player registers itself always (`VideoPlayerScreen.kt` 654) |
| C4 | Did the planner change the picture? | No difference in 5,472 combinations. The copy of the old rules in the test was made by hand, so a shared misreading is possible |
| C5 | Is "exact on every GPU" proven for the grain? | By arithmetic, and on one software GLES compiler. Not yet on the Vivo or Xiaomi GPU |
| C6 | Can the version selector name a version wrongly? | A stereo label can come from a file or folder name; those say "(likely)". Resolution, codec and size come from the file |
| C7 | Unmatched films | Library grouping without a TMDB id was added in b13; Home and TV Home still list each version separately |
| C8 | 3D Cinema on the tablet without glasses | It opens the 3D file as asked, so the packed picture shows until glasses are connected |
| C9 | Were the new checksums verified independently? | No. They are what Gradle downloaded from Google's repository in CI (trust on first use), like the generated entries before them |
| C11 | Do the looks really improve films? | Not shown. Every look moves a clean file away from its original by design; only the device A/B can judge taste |
| C12 | Is the benchmark fair? | Partly. Two drawn scenes, one encoder, judged by closeness. Real films, old codecs and moving pictures were not tested |
| C13 | How did F9 stay hidden for so long? | The harness only tested the default strengths. It now tests 100% on flat areas |
| C14 | Can stored stream signalling mislead the player? | It is used only when Media3 says nothing, the frame size matches and you haven't chosen a layout. A replaced file of the same size and path would keep the old answer until it is read again |
| C10 | Were any screens seen? | No. Compose screens were compiled and linted in CI only. Layout, focus order and per-eye drawing need the device |

## Resume commands

```
git fetch && git status --short && git log --oneline -5
gh api repos/omgaks/cinevault/commits/$(git rev-parse HEAD)/check-runs --jq '.check_runs[] | "\(.name)|\(.status)|\(.conclusion)"'
```
