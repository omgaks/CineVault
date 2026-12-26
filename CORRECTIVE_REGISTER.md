# CineVault Challenge corrective register

PR 179 · baseline 2170c7a03e74839c5ab8a0aab905f026c5b54a2b, documentation only since audited bc3ab917. No signing, delivery or production changes.

Local evidence: 20 focused host JUnit tests (pure source extracted for Android-bound files), Mesa glasses harness passed including mono and TB. No physical acceptance. Review checkpoint **b3d81b2d56ef09cca9a4bf7c532172a77dd22504** immutable by SHA. [CI 51914627799](https://github.com/omgaks/CineVault/actions/runs/51914627799) 5/5 succeeded. Archived debug JVM HTML reported 2,113 tests, 0 failures, 0 skipped. JaCoCo covered lines 12,870 of 64,806, branches 9,832 of 42,664, instructions 98,977 of 636,835. Android tests compiled only. No approved signed package or delivery. Phase D revisions below are separate from this checkpoint.

Open owner decisions: opt-in routing changes for an actual multichannel reference mode, permission for a future private test build and assignment of device testing. Existing permanent ID must remain com.sole.cinevault.test. No hardware, provider, migration or acoustic outcome follows from CI. SHA references identify first implementation, see subsequent entries for follow-ups.


## CV01 · P0 · Load floor

playback/CineLoadControl.kt:20–64, PlayerRuntimeFactory.kt:112, DevicePolicy.kt:4–16

Superclass refusal is overridden below 4 s through 8 s scaled by speed. No byte, elapsed or progress guard. Constant 650 ms defeated every one of 100000 refusals. At 3x a 21 s queue still qualifies. 80 Mbit/s for 24 s is 240 MB before rewind, track overhead and GPU. This is a pressure scenario, not a heap measurement.

**Disposition** — b79c3dc6 · Added 4/12 MiB incremental and 36/160 MiB absolute override ceilings, heap reserve, 2 s without buffered-end movement and 8 s total. Does not cap in-flight allocations.

**Remaining verification** — Run stalled timestamps, dense subtitles and VBR at 1x/3x in compact and normal budgets. Assert bounded extra bytes including in-flight chunks and one recovery. No OOM or endless rearming.

## CV02 · P0 · Startup mask

picture/EyeFrameGate.kt:14–31, picture/PictureController.kt:283–292,1025, PlayerVideoSurface.kt:120,363

First callback at +180 ms without videoDisabled is rejected. Waiting another second does nothing without a new callback. After stop a timestamp before restart is accepted. Output identity ignored. Elapsed threshold is evaluated only on first-frame events. A seek, reused output or rapid A/B/A can leave a mask or reveal the prior frame.

**Disposition** — 5a78be81 · Stop/prepare playback queue fence plus active Surface identity and timestamp. Delayed feedback after 8 s, retains mask. Confirm Media3 output identity on device.

**Remaining verification** — Inject stop before/after restart, single fast first frame, missing stop, delayed old output and paused startup. Require exactly one valid reveal or bounded visible recovery.

## CV03 · P0 · Secret metadata persistence

mediainfo/MediaInfoStore.kt:57–83,155–181, MediaInfoDatabase.kt:20–36

Pause inspection just after visibility check, hide the file and let purge finish, then complete inspection. put writes to memory and Room without another authorization decision. Purge and inspection are independent IO operations. Failed deletes are swallowed. Persistence violates the exclusion contract even if UI filters later hide it.

**Disposition** — c13167d6 · Both writers, purge and initial load serialized with revalidation, export guarded through publication. Room failure/restart injection pending. e98ef168 adds stale-selection denial and isolated Room reopen instrumentation (execution pending).

**Remaining verification** — Latch the interleaving for file and folder, inject SQLite failure and restart. Require zero restricted rows in memory, DB, exports or shares after reconciliation.

## CV04 · P1 · Pause intent

VideoPlayerScreen.kt:489–507, glasses/continuity/ResumeAfterReconnect.kt:11–29

After automatic pause, play then manually pause during outage. On reconnect playWhenReady is false just as after system pause. No user command invalidates the token here. lostAgain extends 45 s. Probe returns true at 80 s after another loss at 44 s. Pre-existing pause is separately guarded.

**Disposition** — adcd5136 · Clear restoration on intervening playback, seek, session pause, destination and media changes. Verify headset while already paused.

**Remaining verification** — MediaSession, Halo, headset and touch commands in outage. Verify no auto-play after manual pause, switched receiver or item. Untouched active film resumes once.

## CV05 · P1 · Pad double tap

glasses/AppPadTouch.kt:56, glasses/PadTapSide.kt:22–35, PlayerGestureModifiers.kt:68–80

Right pad down then cancelled drag followed by center click within 700 ms can inherit right. Probe retains .9 at 600 and 700, expires at 701. Global down-time sample lacks source, cancellation, owner or consumption.

**Disposition** — ded98cad · Only release dispatch can consume the side. Physical mixed-input verification pending.

**Remaining verification** — Mix real pad, mouse, keyboard and Halo. Cancel with pinch or five fingers. Zero wrong seeks over boundary and delayed pairs.

## CV06 · P1 · Shader regression gate

tools/check_glasses_shader.py:12–20,45–58, picture/PictureShader.kt:154,185–204

Raw script fails GLSL compilation. Constant expansion then fails exact enhanced eye swap. Measured 11 channel differences of one code at both widths. Regex ignores Kotlin template substitution. Floating point interpolation can affect quantization. This does not prove visible stereo error.

**Disposition** — d1aaf441 · Expanded noise constant, removed obsolete packing uniforms. Original enhanced comparison measured 11 one-code differences per width. Bound only that metric to 11 one-code channels. Raw geometry and seam assertions unchanged. llvmpipe passed.

**Remaining verification** — Run unchanged checks plus target GLES, all phases and odd origins. Require no cross-eye response, measured shift below fixture tolerance and reviewed residual maps.

## CV07 · P1 · Reference sound

audiofx/SoundExperiences.kt:37–49, audiofx/AudioFxController.kt:851–868,990–1011, CineRenderersFactory.kt:83–92

Studio Reference engages the master and can request stereo instead of preserving surround. Master off can leave stereo until reopen. Neutral preset values are different from transparent routing. Current experience comparison omits channel path.

**Disposition** — 92bf5dcb · Retain stereo routing for effect compatibility. Disclose fold in Reference. Do not reopen HDMI or change saved effects without opt-in.

**Remaining verification** — Compare channel-ID impulses and level-matched null tests for stereo, 5.1 and HDMI before, during and after selection. Report actual channels.

## CV08 · P1 · Reverb status

audiofx/RoomReverb.kt:176–238, audiofx/AudioFxController.kt:146–147,903

Select room after stereo configure before first PCM, then change sink. Global channels can report applied absent current rendered evidence. Status follows configuration and desired room. Mono, multichannel without downmix, passthrough and bypassed processors lack that guarantee.

**Disposition** — 92bf5dcb · Report applied only after complete stereo PCM processing on current sink. Invalidate on reset, seek and preset change. No guarantee of audibility.

**Remaining verification** — Change tracks, float path, E-AC3 decode and bitstream, offload, BT and USB. Old reset cannot change new state. Confirm wet output separately.

## CV09 · P1 · Technical identity

mediainfo/MediaInfoDatabase.kt:20, mediainfo/MediaInfoStore.kt:92–124,155–166

Rename forces new identity. Replace at same path with identical length and mtime and inspection may be skipped. Absolute local path filter omits document URIs from this batch. File attributes are cache hints. Stale layout and runtime can influence playback and grouping.

**Disposition** — c85ca878 · Local stat identity plus off-main check before accepting cached stereo signaling. Unknown identity abstains until rescan. Coarse timestamps and provider identity remain limitations. No automatic rename linkage.

**Remaining verification** — Move, replace and revoke SAF access. Confirm unknown remains unknown and prior stereo facts never force replacement media.

## CV10 · P2 · Version grouping

library/FilmNames.kt:26–41,54–80

Compare identical names, equal year, missing runtime and distinct edits. Local files can group without provider evidence, multiple matches intentionally abstain. Technical token truncation and runtime proximity are ambiguous. Some alternate cuts have legitimate runtime differences.

**Disposition** — a2ead079 · Require consistent title matches across group members. Deterministic fallback ordering. Preserve explicit provider groups and independent resume. Manual grouping deferred pending UX scope.

**Remaining verification** — Test remakes, sequels, missing years, localized titles, alternate cuts and provider conflicts in all scan orders. Verify one resume per file.

## CV11 · P2 · Seek preview

library/VideoThumbnailHelper.kt:425–470, PlayerSeekVisuals.kt

Long-GOP preview uses closest sync frame. IO cancellation cannot preempt an already blocked native frame read. Release correctly avoids UI wait. Thumbnail time and committed seek accuracy are separate.

**Disposition** — 7fec19f2 · Reuse synchronized live retriever for settled closest-frame seeks. Cancelled output dropped. Platform fetch may still block IO. Test rapid seek on long GOP.

**Remaining verification** — Seek VFR with 10 s GOP repeatedly, compare thumb, target, presentation timestamp and final frame, then dismiss during fetch. No late updates or growing retriever count.

## CV12 · P1 · Recovery diagnosis

PlayerTimelineEffects.kt:86–116, PlayerStallRecovery.kt:26–105

The remote flag fix is valid. Reported frozen durations alone do not identify what fills the allocator. Buffer progress and picture progress may differ. No original Promare sample or synchronized queue evidence. Loader, extractor, subtitles and decoder starvation remain alternatives.

**Disposition** — b79c3dc6 · Refill denial trace plus existing watchdog and IO samples. Root cause OPEN pending specimen and allocator trace.

**Remaining verification** — A/B fixed watch with and without bounded floor, subtitle streams selected and disabled, same file hash and route. Require position preservation, no false completion and at most one retry per episode of failure.

## CV13 · P1 · Audio route truth

glasses/audio/RoutedOutput.kt:24–59

Track B starts before it sends a routing callback. follow changes current but retains A device. Null routing returns without invalidation. clear drops device but retains track. Request, last observed and currently routed are different facts.

**Disposition** — cf13e1b2 · Replace track listener and null stale route state, scope cleanup by player. Verify delayed AudioTrack callbacks on device.

**Remaining verification** — A speaker to B Bluetooth with absent, null and delayed callbacks. No false confirmation or volume increase. Stress 100 replacements and count retained tracks.

## CV14 · P2 · Browser and LAN sharing

BrowserPanel.kt:35–40,110–130, casting/BrowserReceiver.kt:12–75, CastLibraryScope.kt:18–34, CastMediaAuthorization.kt:19–58

Browser is a one-file TLS session with trust provisioning. Closing panel revokes. Cast library scopes cannot be inferred for that interface. No universal offline TV acceptance. Distinct trust and transport models. LAN bearer grants cannot recall buffered bytes.

**Disposition** — cf13e1b2 · Remove raw route names from trace. Retain scoped filtering and per-chunk authorization. Browser remains one movie with trusted HTTPS. No TV-wide browsing or insecure fallback.

**Remaining verification** — On isolated lab network verify profile switch, expiry, concurrent in-flight stop, old peer, empty selection, reconnect, no internet and unsupported TV. Require deny on next authorization and bounded stream termination.

## CV15 · P2 · PRISM enlargement

picture/PictureEnlargeEffect.kt:61–107 onward, tools/prism/scale_bench.py, anime_chain.py

In the 854-wide film fixture EASU scored 49.31 dB against limited Lanczos3 51.53. Sharpness maximum amplified noise x2.66 in final anime case. Optimization trades taps and acutance against fidelity. Synthetic downsample kernels bias rankings.

**Disposition** — Retain EASU. Host benchmark rankings reversed by workload. No power-matched hardware evidence for a replacement. No new pass.

**Remaining verification** — Held-out thin lines, faces, moving grain and captions. Compare flicker, color errors, warm frame time and blind preference separately.

## CV16 · P2 · Intelligence Lab

picture/PictureLab.kt:15–57, PictureFusionPlanner.kt:53–95, PictureController.kt:304–305

Pass plan and estimated source frame count cannot measure GPU execution time or prove every frame reached display. Presentation reports installed configuration and processed cadence. Dropped frame estimate can be biased by VFR, speed and pauses.

**Disposition** — 3d8f3108 · Only fresh, finite playing-filter samples are displayed. GPU timing remains unavailable. No performance claim.

**Remaining verification** — Compare sustained cadence to FrameTimeline and renderer counters at 24, 60, VFR, 2x and pause. Report unavailable instead of guessed GPU cost.

## CV17 · P2 · Classification and 3D discovery

picture/PictureLibraryEvidence.kt:10–21, picture/visual/PictureFrameAnalysis.kt:326 onward, LibraryLogic.kt:28–35, mediainfo/MediaInfoStore.kt:92–106

Missing provider fields yield empty signals. Movie filename and visual guesses cannot establish creative origin or packing. Tile presence depends on category and count. Provider absence explains missing evidence only. Same label can mean signal, guess or user choice.

**Disposition** — c85ca878 · Preserve manual style and separate stereo evidence. Revalidate file before accepting inspected packing. Classifier tuning and UI counts require labeled field evidence.

**Remaining verification** — Offline blind set with hybrids, split screens, false filename hints and unknown language. Report abstentions and precision by class. No forced conversion on weak evidence.

## CV18 · P2 · Projected interaction

glasses/keyboard/TabletKeyboard.kt:62–100, glasses/display/CineVaultExternalComposeRenderer.kt, glasses/capture/CapturePanel.kt:495 onward

During nested dialog recreation, IME target or Back ownership may lag projected focus. No physical reproduction here. Multiple windows and independent pointer and keyboard lifetimes.

**Disposition** — 3d8f3108 · Require current session at native IME focus, input, polling and submit. Preserve projected dialogs. Hardware keyboard acceptance pending.

**Remaining verification** — Compose text with accents and deletion during display changes. Back closes only the uppermost layer. D-pad can reach and exit every action. No film on tablet.

## CV19 · P3 · Stereo inference

PRISM_PROGRESS.md:203–244, mediainfo/CodecSetupReader.kt, MediaInfoStore.kt:92–106

No measured recall for 45 leads. Several are unavailable formats, aliases or correlated sources. A method count cannot quantify certainty.

**Disposition** — Research only. Existing 45-method ledger is a taxonomy. Require licensed holdout data, conflicting negatives, calibrated abstention and independent per-eye metrics before automatic routing. No depth changes.

**Remaining verification** — Pre-register title-disjoint corpus and confusing negatives. Publish confusion by packing, false activations and confidence intervals before automatic routing.

## CV20 · P2 · Release parity

.github/workflows/receiver-integration.yml, app/build.gradle.kts, scripts/verify_apk.py

Release packaging and JVM tests do not sign or install the private test variant and compile-only instrumentation cannot verify device lifecycle. Variant-specific minification, credentials, manifest and ABI loading differ.

**Disposition** — Source and CI readiness only. Historical test ID and b12 certificate expected. ARM packages checked in CI. No b13 binary inspected or produced for delivery. New certificate continuity and installation require separate approval.

**Remaining verification** — Require actual binary inspection and disposable b12 update rehearsal before delivery, preserving profiles, model checksums and app data. Production isolated.

## CV21 · P1 · Downmix saturation

audiofx/StudioStereoDownmix.kt:34–60,93–126

Drive coherent unit samples through the production matrix. Pre-clamp peaks are 1.41421 for 5.1 and 1.82842 for 7.1 then writeSample clamps at unity. Gain reserves only enough space for one extra coherent contribution. Room limiter is downstream.

**Disposition** — d94f33ee · Per-layout normalization. Expect lower 5.1 and 7.1 levels. Compare at matched loudness. No added latency.

**Remaining verification** — Channel sweeps, same-polarity bursts, dialogue and bass-heavy fixtures. No integer wrap or unreported hard clipping, measured delay compensated and no sudden volume jump.

## CV22 · P2 · Title truncation

library/FilmNames.kt:24–38,54–80

The Web of Time 2019 and The Web of Lies 2019 both normalize to the with year null. With absent IDs and runtime within 90 seconds the fallback can conflate movies. Standalone Web ends title parsing before release evidence.

**Disposition** — d549fb6b · Preserve Web in normal titles. Test title collisions and WEB-DL suffix. No checkpoint rewrite.

**Remaining verification** — Add both examples at equal duration in either order, mixed language cases, and a genuine WEB-DL pair. Require separation of unrelated films and preserved per-file progress.

## b13 final targeted review after 516f53d060e188826816d49d8cc1f82739930328

The input passed [five checks](https://github.com/omgaks/CineVault/actions/runs/51931865543), 2,115 JVM tests, none skipped. Final focused host harness passed 23 tests including the three new cases. Use the PR checks on the commit containing this section for final CI.

- CV01 retained. The allocator is sampled on callbacks. Already in-flight reads can exceed a threshold, so the limits bound additional emergency permission, not process RSS. Tested overshoot, attempted reactivation, time and progress. At 8 seconds ahead the latch resets but the absolute cap still applies. Watchdog unchanged. Measure allocation peak and Promare on hardware. Root cause open.
- CV02 retained. Tested stale stop tickets and output replacement beyond the deadline without playback progress. Timeout gives guidance and does not release the mask. Only matching output after the playback fence qualifies. Physical paused startup, fast reconnection, real renderer timestamps, eye geometry and HDR still require device evidence.
- CV03 corrected. Previously cancellation after Room committed could skip the second authorization check. Recheck in finally and finish revoked-row cleanup even on cancellation. Mark load dirty on SQLite failure, recheck hidden paths before restart publication and include active job in export authorization. A failed physical delete may leave a private row until reconciliation. No promise of retroactive removal of already exported files. Exercise interruption, storage fault and restart on Android. No schema change.
