# CineVault 2.5 b17 · engineering and research register

## Release decision

Hold signing and delivery. Preserve b16 for comparison. Draft #179 is the integration line. No changes to production or keys. No independent physical acceptance claimed. Review the exact head's Checks tab after each push. Required gates include startup and GPU on API 35, JVM, lint, DEX, dependency and secret review and unsigned ABI checks.

## Research register

Claude's #181 c2c9cdf889f656ba82dbf96e04d9dd34e2d755bc is an ancestor of b16 via 1ae0ce39. Milestone 4 arrived at feca0b1a621d0acc97f870388f9fab827562addf. Research CI passed six checks. Integrated unchanged history in f2692f680a7080d660ca40858cd0b4448afb92ee on top of 78332ac4, then added app bindings. The separate research PR stays open. See STEREOVISION_PROGRESS.md M4.5–M4.7.

|Item|Runtime evidence and safeguard|Open gate|
|---|---|---|
|Half-SBS reconstruction|StereoRebuildPolicy and StereoRebuildSession admit explicit compatible sources only. HalfSbsRebuildEffect reconstructs per eye. Opt-in only.|Check refusal for ordinary video, unconfirmed layout, HDR, DV and protected content. Verify Off restores unmodified path.|
|Adaptive, Balanced and Lite|Synthetic probe and film cost are distinct. Preserve existing 30% frame budget (12.5 ms at 24 fps), thermal capping and drop stop.|Trace benchmark choice, actual installed tier, frame deltas and fallback during playback. No safety override.|
|PRISM and Auto|Existing picture controller and classification remain authoritative. Controller-enabled and comparison-state observations cannot prove pixel changes.|Capture same source PTS for original, PRISM, reconstruction, combined and reduced sharpening. Immutable five-way replay remains outstanding.|
|M4 eye quality (Claude 7fec03b9)|project → readSourceQuality → PictureEyeSource → tuneAuto. Squeeze estimates inform quality, never authorize reconstruction.|Confirm 960 and 958 input columns, Full SBS and top/bottom.|
|3D Auto, Natural, Cinema, Crystal, Comfort (7fec03b9, 20c1a118)|selectPreset → recipe, retain base when custom → refreshLive → toShaderParams → drawFrame. uClarity, uLight, uHue. Actual parameters exported at start, trial before teardown and end in report.json by 5cf05b3d.|Verify each look, intensity and fine tune under both Adaptive and fixed content.|
|Clarity and texture (7fec03b9)|Shared neighbour reads, single-pass medium detail, reduced on weak sources. 3D movie-detail recovery bypassed. Sharpen halved only for rebuilt film; animation unchanged.|Check Crystal shimmer, skin tones and grain. Clean film Crystal with rebuild expects sharpen 0.25 and clarity 1.50 before strength scaling.|
|GPU verification (d4a818a8 through feca0b1a)|Controller-to-shader and equal-eye tests compare against b16 on same driver. See M4.5 limits. No relaxation of the standalone reconstruction test.|Check sustained Crystal, dropped frames and comfort. Probe is for rebuild alone.|
|Research tools (0faf36cb)|Offline cost, source, visible-limit and look comparisons only. No FLIP in app. No rejected global sharpening or heavier reconstruction.|Future joint admission benchmark, flat clarity and fused Lite remain research only.|

Rollback in reverse dependency order: revert 20c1a118 and 5cf05b3d, then git revert -m 1 f2692f68. Re-run gates. A 16-field custom look saved with M4 may open Off under b16. Preserve the preference rather than deleting it. Never force push.

Owner b16 summary only: Balanced probe 6.366068 ms, rebuilt deltas 86 and 84, widths 960→1920 and 958→1916, reported zero drops and thermal status 0. Third trial blocked without confirmation. Raw files unavailable for independent review. These are short observations, not sustained quality measurements.

## Capture incident

Three reported failures near 3, 39 and 89 seconds reached decoded sound finalization. Frame acquisition had worked. The old diagnostic grouped PCM detach, AAC drain, extractor reopen, timestamp checks and muxing. A package-name stack filter could miss minified frames. No single throwing operation follows from the supplied summary. Do not relax clock checks or publish a silent file.

Inspect sanitized phase and stack, compare mux videoUs, clockUs and audioUs. If the failure precedes mux, inspect PCM validity, EOS signal, drain and AAC writer stop individually. If mux fails compare both sample sequences, clock anchors and pause boundaries. Keep any incomplete media private. Existing cleanup discards failed partial files. Private retention of playable failed intermediates remains pending a bounded privacy-safe recovery policy.

One queued screenshot copies a captured frame. Attached and manual traces have independent buffers. Lab requires explicit recording consent, eligible local video and finalized audio/video plus still. A packed frame yields two eye crops. A failed or unauthorized step cannot pass. 3840×1080 fitted inside 1280×720 gives 1280×360. Inspect Capture Studio Settings for supported 1920×540 or native choices. Encoder capability does not prove sustained throughput.

## Physical checklist — pending

1. Xiaomi Pad 7 first, Vivo X300 Pro second. Check b16 data, normal playback, speaker and wired sound, LUFS, bass, subtitle downloads and translation, dual tracks and stored preferences. Verify tablet-only and RayNeo 2D/3D navigation and reconnect.
2. Reproduce the failing film using original route and track. Then run both calibration clips at 3/30/60/90/180 s. Cross-check AAC, AC-3, E-AC-3, DTS and Opus where decoded. Repeat with software effects, Bluetooth and HDMI. Pause/resume. Start manual trace before and during video, take screenshots during each, stop in both orders. Verify History, private files and eligible device Gallery. Decode both tracks externally, listen and compare flashes/clicks at beginning, midpoint and end. Reject silent, truncated or drifting results.
3. Check idle dim, 70% panel default, saved override, nested windows, rotation, exit and disconnect. Check glasses image remains unchanged. Confirm remote focus, drag, scrolling and legibility in each Studio, both orientations and each eye. With controls visible check multiline dual translated cues at zoom and pan, then hide controls and compare to saved position.
4. Capture Studio → Test Lab → choose preset or import under Advanced Engineering. Confirm source and physical configuration. Authorize recording only for eligible material. Run short then 60 s reconstruction observations. Inspect telemetry and compare left/right against packed PNG. Export includes media only with consent. Protect exported Downloads files. Check paused, playing, manual pause, cancellation, movie replacement and app interruption. Reject stale resumes. Recheck older document picker lifecycle separately.
5. Confirm optical comfort, eye order, detail and natural grain manually. Synthetic timings and decoder tests do not establish these. Full automated Studio edits, audio waveform, isolated benchmark orchestration and immutable five-way evidence remain open.
