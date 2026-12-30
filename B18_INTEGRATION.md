# CineVault 2.5 b18 | Combined review record

Draft #179. Parent 6399e90112bcba525c01b2c4e65dadfab312a206 is the protected b17 reference. The second parent of 73047ff6 is Claude's #181 ac5b87d97da803e962e099e36d01ec22cab67009. No squash, research branch edit or main merge. Check ancestry with git merge-base --is-ancestor ac5b87d9 HEAD. The SHA under review is the head of #179, not a release identifier.

| Claude commit | Files and contract | Application binding and evidence still needed |
|---|---|---|
| 272e6370 | LiveGpuClock, LiveGpuTiming, PictureShader, HalfSbsRebuildEffect, StereoRebuild, StereoRebuildCheck, StereoRebuildSession, StereoComparison, StereoArm, PictureController, StereoEvidenceTest | Contract 4. TestLab samples only sustained observation and stops in finally. Sampling is per pass, never add medians. Missing clock means unknown. 8b0f93ab sends the device preference to the guarded planner. Lite caps work, Balanced cannot override admission or guard fallback. Temporary trials remain separate. Confirm sustained on-device timings. |
| 74574058 | StereoRebuildDeviceTest | Android gate exercises the GPU pass independently. Check the archive from a real local SDR film separately. |
| 82ac9f4c | immutable.py | Offline research tooling. 7ac3ef34 uses production StereoComparison, not Python, to render original, enhanced, rebuilt, combined and player from one RGB input after explicit permission. Repeated original and display checks must agree. Combined and player may match. Requested time is not measured decoder PTS. No inference of visual benefit from a hash. |
| ac5b87d9 | STEREOVISION_PROGRESS.md | Attribution, 30-minute protocol, device evidence and limits. No shader recipe changes in the app integration. Combined compatibility review requested in #181. |

Rollback on a separate corrective branch by reverting dependent application bindings in reverse order before reverting the merge with parent 1. Re-run all six checks. Keep the original PR and development history. Do not roll back unrelated capture fixes.

## P0 and known gaps

B17 private retrace found five video-copy rejections and two clock disagreement rejections. Exact offending sample order is unknown. See CV25.md. c3f1daec owns the video time base. 1b55df7e removes startup work from elapsed duration and prevents a Stop during PixelCopy from advancing only the audio endpoint. 8726b1ee exercises live EGL and AAC, including both reported sizes. Accelerated mux timelines are not sustained device tests. Separate manual decode/sync checks are mandatory. Lab reports container finalization and still acquisition separately from decoded audio verification. A diagnostic intermediate is silent, local, opt-in, never success. B16 attribution remains open.

b21b4f44 fixes Auto retaining a force. Filename, folder or display hints do not authorize reconstruction. Legacy confirmation lacking revision proof needs owner reconfirmation. Non-local sources without stable revision do not receive persistent reconstruction eligibility. Verify migration, delayed evidence, file replacement and stale disposal. bd4d13b0 bounds parser recovery across listener resets and backward keyframes. Gamer source corruption remains unverified.

## Physical acceptance sheet

All rows begin **NOT TESTED** for b18. Record device, firmware, mode, exact build, PASS/FAIL/SKIP, reason and private evidence ID separately. Use Xiaomi Pad 7 and RayNeo Air 4 Pro first, then Vivo X300 Pro. Never upload private movies, logs or frames to public PRs.

| Order | Procedure | Pass requirement |
|---|---|---|
| 1 | Capture Studio → Settings, enable trace if desired, optionally retain one failed clip. Tablet and glasses 2D, Clean and Full, 5 s then 89/180 s. Take a screenshot and pause/resume recording mid-run. | Independent decoder opens first and last images and hears sound. No clock jump or increasing drift. History, private Gallery, authorized publication and restart agree. Verify trace remains independent. |
| 2 | Hardware stereo, Clean and Full 5/60/180 s. Repeat packed, left and right, 720p/1280×360 and supported higher size. Run 3/23/30/90 s boundary trials. | Correct eye identity, dimensions, aspect and audio. Measure flash/beep offsets at both ends with owned clips. Proposed 80 ms target is exploratory. Exercise decoded and original AAC, effects, HDMI, wired, speakers, Bluetooth. Route loss, storage exhaustion, unsupported audio and protection must fail safely. |
| 3 | Cinema Void → 3D Cinema → confirm actual Half SBS. PICTURE → Rebuild or STEREOVISION. Test Adaptive/Lite/Balanced with all five looks. Capture Studio → Test Lab → Picture Quality, authorize five PNGs separately, 60 s observation, export results. | Verify per-pass timing provenance, drops, guard state, same input and five PNGs. Inspect detail, eye comfort, colour, ghosting and equal treatment. Run Crystal + PRISM 30 min. Off restores normal pipeline. Never enable on HDR, DV or protected content. |
| 4 | Test Lab → Advanced → import tools/test-lab/b18/auto-migration.cvtest. Cold start ordinary 2D in hardware 3D, alternate 3D/2D, force then choose Auto, reopen, reconnect, replace file and repeat. | No cross-title carryover. Layout choice, generation, confirmation and observed output agree. Verify Half/Full SBS and T/B, user swap, 2D in both eyes. No old forced confirmation after Auto. |
| 5 | On both phones/tablet layouts and in each eye check Picture rail, comparison, Audio Output, track lists, speed, sleep, Quick Connect, subtitle windows, Test Lab, dim/interactive brightness and keyboard/remote. | Readable labels and focus, reach last control, no duplicated interaction, hold hides overlay, no tablet movie. Single/dual multiline subtitles avoid visible controls and return on dismissal. |
| 6 | Test an intentional pause, trial cancellation, interruption, reconnect and replay. In Gamer reproduce near 1:34:44 without changing the file. | Preserve intended pause and position. No false completion, false corruption diagnosis, repeat retry loop or unauthorized export. |

Packaging remains gated by exact-head CI, combined review, safety review and any required diagnostic-only owner exception. No physical sign-off is implied.
