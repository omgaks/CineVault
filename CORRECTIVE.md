# Build 1985 corrective development

Base 756072ebb82ce70187f0614a355f34199bb4c2b0. Compare only the corrective changes against this revision. This branch includes prerequisites from 174 and 175. Never land these three overlapping histories independently by squash. Chromecast remains separate.

| Phase | Implemented in this branch | Evidence outstanding |
|---|---|---|
| 0 | Decoder, first frame, format, projection, viewport, error and completion events. Three 12-second SDR references under tools/eye-reference | Android transition trace |
| 1 | Clear genuine completion checkpoints, retain controls, cancel queued next on replay, reject unknown playlist items and retry bad varints earlier on explicit action | Real container, process restart, failed and paused transitions |
| 2 | TechnicalMedia, explicit packing per local title, selected track evidence, current snapshot and OutputRequest | Lost depth cause, HDR passthrough, optical ordering and actual Android shader path |
| 3 | Screen, Auto Fit, Fill, Original, Stretch, slider, cinema rows and eye-local pan and zoom. Movie changes reset positioning and leave display calibration alone | Rotation, mastering, unusual crops and visual centering |
| 4 | Panel wheel priority, centre fallback, guide, live FFT and projected transport changes | Nested scrolling, gesture cancellation and audible output |
| 5 | Require catalogue scan, distinguish authorization and reachability, ignore obsolete library results | Both hosting directions, expiry and retry |
| 6 | Latest capture preview, paired rename, Gallery on Android 10+, explicit sharing and discard | Vendor encoding, storage pressure, gallery visibility and cleanup |
| 7 | About build details, ABI, channel and copy action | Screen reader and TV focus |

## Physical release gates

All checks below are pending on the corrective branch. Run [the baseline matrix](GLASSES_ACCEPTANCE.md) on Xiaomi Pad 7 first, then Vivo X300 Pro where available.

- [ ] Begin a trace before selection. From hardware 2D and 3D separately, use the Movie control to test Auto and the explicit format. Observe at 1, 5, 10 and 30 seconds on actual films. The short references end at 12 seconds. Record each optical eye independently. Red LEFT 1 and blue RIGHT 2 must reverse on swap. No seam bleed while zooming or moving. The high-contrast patterns are for brief monocular checks only. Stop for discomfort.
- [ ] Repeat with Blade Runner, Avatar and Endgame. Compare with mono Infinity War, Encore and Colony, protected Promare and compatible Mononoke. Check Battle Angel episodes for equivalent 4:3 geometry. Check fresh title centering after every preset and hotplug.
- [ ] Finished item, late exit, replay after 30 seconds, missing playlist item, countdown cancellation and process restart. Test Cyberpunk at 25:34. Capture the cause chain and retry position. Do not infer corruption or completion from the error.
- [ ] Five hotplugs playing and paused, mirroring consent, foreground, Use Tablet, no duplicate audio. Test sustained 30-minute 2D and 3D playback separately.
- [ ] Scroll each studio, hardware information and connections to bottom. Verify ordinary levels and Halo after dismissal. Confirm real PCM effects, dual languages, dual subtitles, AI translation, PiP, library and remote functions.
- [ ] Check paired and empty Nearby catalogues, loss of Wi-Fi, expired grants and recovery both ways. Confirm restricted sources cannot be recorded. Try paired rename twice, Gallery, discard, share, low space, interruption and 90-second stop.

[RayNeo feasibility and observation plan](RAYNEO_FEASIBILITY.md). No vendor protocol or firmware action is included.
