# CineVault terminology register (CV27-R04)

Source read: signed b18, `3fd155e8`. Paths are under `app/src/main/java/com/sole/cinevault/` unless they start elsewhere. Nothing in the app was changed. Everything here was read in source; no screen was seen on a device.

`terminology.json` holds 616 exact replacements: 193 priority 1, 248 priority 2, 175 priority 3.

**Before applying, read this.** 79 entries begin with "DISPLAY MAP ONLY". Their stored text is read by other code, so only the screen may change. 69 entries name tests that use the present text.

## Main findings

1. **Balanced and Adaptive do the same thing in StereoVision today.** Both start at Balanced and both can drop to Lite (`StereoRebuildSession.kt:113-115, 309-315`). Words can't fix that. Until R05 changes it, the app must not describe them as different.
2. **Picture Quality and Intensity are one value with two controls.** Eco, Balanced and Max set strength to 62, 90 and 100% (`PictureExperienceBridge.kt:35-40`). "Eco" saves no graphics work at normal load (`PictureController.kt:927-933`, audit A-10).
3. **"Recommended" is not a recommendation.** It repeats the user's own choice. The only rule is for 4K, where Picture can't run (`PictureExperienceModel.kt:27-31`, `PictureController.kt:943`).
4. **"Limited" is shown after StereoVision has stopped** for the film (`PicturePanel.kt:472`).
5. **"Audio Studio" is the title of the effects window** (`AudioStudioAmberHeader.kt:59`). The owner has given that name to tracks and output.
6. **Test Lab shows code names to the owner**, such as `picture.rebuild` and `BLOCKED · no matching picture owner`.
7. **Codes appear in everyday messages**: `ERROR_CODE_…` (`PlaybackErrorFormatting.kt:129`), `BUILTIN` (`OutputPanel.kt:69`), `INTERRUPTED` (`CapturePanel.kt:327`), `Clip` (`GlassesCapture.kt:574, 822`).

## 1. Rules

1. One thing has one name. One word has one meaning.
2. Write a state as **State · reason**: "Standby · Pause the film for a few seconds to test speed".
3. **Selected** is what the user chose. **Active** is what is running now. Never show one as the other.
4. Say what happened, what is safe, then what to do. Put the action on a button.
5. Say "film", "device", "glasses" and "TV". Avoid "source", "movie", "receiver", "surface", "tier" and "owner".
6. Keep codes, class names, milliseconds and decoder names in Technical details, the playback report or the trace.
7. Never claim recovered detail, no halo, protection or a cause the app did not check.
8. Show a unit with every number, and say whether it came from the film or a test picture.
9. Use British spelling, as most newer screens do. Use sentence case, except for feature names.
10. Mark only real research features "Experimental", once, in their own panel.

## 2. Terminology register

### 2.1 State words for every feature

| Word | Meaning | Replaces | Must not be used for |
|---|---|---|---|
| Off | The user turned it off | off, Disabled, FX OFF | A feature that can't run |
| **Standby** · reason | On, but not running yet | Requested, not running; Waiting | A feature that has failed |
| Starting | Chosen and being set up | Standby with an "active" reason (`PicturePanel.kt:474`) | More than a few seconds |
| **Active** · level | Running now, with proof | Live, FX ACTIVE, ACTIVE EXPERIENCE, On | Selected only |
| Reduced · reason | Running at a lower level | High processing load | Stopped |
| Paused · reason | Will start again by itself | Paused · preference retained | Stopped for this film |
| Stopped for this film · reason | Won't restart by itself | Limited | A short pause |
| Not available · reason | This film or device can't use it | Requested · not active; Blocked by | Something the user can fix |
| **Blocked** · reason | Can't start until something changes | BLOCKED | A test that ran and failed |
| Failed | It ran and went wrong | BLOCKED after a broken recording (C-06) | Not run |
| **Awaiting Your Review** | Only the user can answer | PENDING, MANUAL_PENDING, Human review | Automatic steps still running |

"Protection" and "protected" have four meanings now. Split them:

| Meaning | Now | Use |
|---|---|---|
| Copy protection | protected films; protected content | Copy-protected film |
| HDR left alone | original playback protected (`PictureController.kt:1240`) | HDR film · shown unchanged |
| Eased for load | Playback protection (`PictureAdaptivePerformancePolicy.kt:63`) | Reduced to keep playback smooth |
| Heat | the device is hot; Phone is hot | The device is hot |

### 2.2 StereoVision

| Concept | Now | Problem | Approved | Explanation | Show | Don't repeat |
|---|---|---|---|---|---|---|
| Feature | StereoVision; Rebuild; 3D detail rebuild; Rebuild 3D detail (test) (`PicturePanel.kt:59, 458`, `StereoRebuildSession.kt:268, 319`, `PictureLab.kt:72`) | Four names | **StereoVision** | **Rebuild 3D details** | Rail pill, its panel, one row in Picture Studio | Test result names may use it; no second heading inside the panel |
| User's choice | Request · Saved (`StereoRebuildSession.kt:266`) | Technical | **Selected Processing** | None | StereoVision panel | Pill |
| What runs | `Adaptive → Balanced · 812 frames rebuilt` (`PicturePanel.kt:473-476`) | Arrow is unclear | **Active Processing** | None | StereoVision panel | Visual Analysis page |
| Automatic level | Adaptive (`PicturePanel.kt:465`) | Same as Balanced today | Adaptive | Starts at Balanced. Drops to Lite if needed. | StereoVision panel | Picture and Sound pages, in this meaning |
| Lighter level | Lite (`StereoRebuild.kt:6`) | None | Lite | Lighter on the device. | StereoVision panel, Test Lab choice | Picture Quality |
| Fuller level | Balanced (`StereoRebuild.kt:6`) | Used by Picture too | Balanced | Follows edges. May drop to Lite. | StereoVision panel, Test Lab choice | Picture Quality |
| Speed test | Rebuild speed test (`StereoRebuildSession.kt:276`) | Looks like film speed | Speed test (test picture, film paused) | Decides which level this device can run. | Details only | Compact panel |
| Live measure | Live GPU timing | Only in the report (`TestLab.kt:507-518`) | Graphics time during the film | Measured while the film plays. | Test Lab details | StereoVision panel; never beside the speed test without a label |

**Panel text for each state**

| State | Line 1: Selected Processing | Line 2: Active Processing |
|---|---|---|
| Off | (hidden) | Off |
| Enabled, not running | Adaptive | Standby · Pause the film for a few seconds to test speed |
| First moments | Adaptive | Starting |
| Active Adaptive | Adaptive | Active · Balanced now |
| Active Lite | Lite | Active · Lite |
| Active Balanced | Balanced | Active · Balanced |
| Unsupported film | Adaptive | Not available · HDR or unknown colour |
| Reduced | Balanced | Active · Lite, reduced to keep playback smooth |
| Heat, lighter level | Balanced | Active · Lite, the device is warm |
| Heat, stopped | Balanced | Stopped for this film · The device is hot |
| Lost frames, stopped | Lite | Stopped for this film · Too many frames were dropped |

**Code needed, not only text.** The "Reduced" and "warm" lines need a saved reason for the drop to Lite. `ease()` writes it to the trace only (`StereoRebuildSession.kt:309-315`). After a stop, turning StereoVision off and on clears it (`StereoRebuildSession.kt:173-178`); offer that as "Try again" once the device is cool.

### 2.3 Auto and Adaptive

**Auto** chooses from what is known about the film and holds. **Adaptive** may change while the film plays.

| Use | Now | Approved | Explanation |
|---|---|---|---|
| Kind of film | Auto (`PictureExperienceModel.kt:4`) | Auto | CineVault chooses for this film. |
| Picture page name | Auto (`PicturePanel.kt:58`) | Content | None |
| Look | Auto, 3D Auto (`PictureLooks.kt:15-24`) | Auto look, Auto 3D look | CineVault picks the look. |
| StereoVision level | Adaptive | Adaptive | See 2.2 |
| Sound | Adaptive Audio (Beta) (`AudioFxDashboard.kt:315`) | Adaptive sound (Beta) | Changes with the scene. |
| Loudness | Auto LUFS (`AudioFxDashboard.kt:150`) | Set volume automatically | Measures the film once. |
| 3D layout | Auto (`TechnicalMedia.kt:4`) | Auto | Goes by the file. |
| 3D on glasses | Auto (`StereoModeChoice.kt:12`) | Auto | Shows 3D films in 3D. |
| Glasses 3D screen | Display: auto (on) (`AppCinemaVoidPad.kt:53`) | 3D screen: automatic, on now | None |
| Sound output | Automatic (`OutputPanel.kt:60`) | Automatic | Android chooses. |
| Next episode | AUTOPLAY ON (`PlayerLeftPills.kt:81`) | Autoplay | None |

### 2.4 Balanced

| Use | Now | Approved | Why |
|---|---|---|---|
| StereoVision level | Balanced | **Balanced** | The owner approved Adaptive, Lite and Balanced |
| Picture Quality | Eco · Balanced · Max (`PictureQualityPresentation.kt:14-16`, `PictureLab.kt:30-32`) | **Light · Standard · Max** | No clash, no saving claimed |
| Recommended line | Recommended: Anime · Balanced (`PictureExperiencePresentation.kt:30`) | **Recommended Quality: Standard** | Hide it until a real rule exists |
| Speech model | Balanced speed and accuracy (`WhisperModelManager.kt:128`) | Good speed and accuracy | Third meaning |
| Other uses of "Standard" | Standard source; Standard enhancement | Medium bitrate; Enhanced, not enlarged | Keeps "Standard" single |

Code names and report keys (`BALANCED`, `ECONOMY`) stay. Saved strengths stay, so no film changes its look.

### 2.5 Picture and Visual Analysis

| Concept | Now | Problem | Approved | Explanation | Show | Don't repeat |
|---|---|---|---|---|---|---|
| Studio | Picture; Picture Enhance; Picture settings; Picture Enhancement | Four names | Picture Studio. Switch: Picture enhancement | Changes the picture, never the file. | Rail, header | Each page |
| Kind of film | EXPERIENCE; Content; Movie; Film | Two names for one type | Content type: Anime, Animation, Film | None | Content page | Badge, header and Technical |
| Frame check | Look at the film; Pixel check; Visual check; Intelligence | Four names | **Visual Analysis** | Checks six small frames on this device. | Its own page | Header row |
| Run again | Look again (`PictureReference.kt:207`) | Not the owner's word | **Reanalyse** | None | Visual Analysis | Header row |
| Unknown type | Safe fallback (`PictureDetector.kt:17`) | Hides the result | Not identified, treated as film | None | Visual Analysis | Elsewhere |
| Quality | Eco, Balanced, Max | See 2.4 | Quality: Light, Standard, Max | How strong the changes are. | Quality page | Looks page |
| Intensity | INTENSITY 90% (`PicturePanel.kt:425`) | Second control for Quality | Strength | None | Quality page, as a fine slider | Looks page |
| Steps | Planned steps; Passes; Requested chain | Engineering | **Selected Processing** / **Active Processing** | None | Technical page | Content, Quality, Looks |
| Read-out | Lab (`PicturePanel.kt:61`) | Nothing is tested | Technical | Facts for support. | Last page | |
| Enlarging | Anime enlargement (requested) | Plan read as fact | Anime enlargement · set for W×H | None | Technical | Status line |

### 2.6 Studios, sound and subtitles

| Concept | Now | Approved | Show | Don't repeat |
|---|---|---|---|---|
| Tracks, language, output | AUDIO; Audio track | Audio Studio; pill "AUDIO" | Left half of the Audio pill | Sound FX header |
| Output | Audio Output; reported route | Audio Output | Right half of the pill; section in Audio Studio | Sound FX |
| Selected output | Requested · BLUETOOTH | Selected, waiting · Bluetooth | Audio Output | Pill: show "Switching…" |
| Output in use | Connected | Playing now | Audio Output | |
| Effects | SOUND FX; Audio Studio; Audio FX | Sound FX Studio; pill "SOUND FX" | Its rail pill | Audio Studio |
| Subtitles | SUBS; SUB DECK; Subtitle Studio; the Deck | Sub Studio | Rail, header, back buttons | |
| Decoder pill | HW VIDEO / SW VIDEO / INFO | Hardware Video / Software Video / Video Info | First on the left rail | |
| Connect | CONNECT; Quick Connect; CineVault Connect | Quick Connect in the player; Network in Settings | Rail | |
| Recording | Capture Studio; Glasses Capture | Capture Studio | Pad rail, playback info | |
| Trace | Record Trace | Record Trace: a log of player events, no film names | Capture Studio | |
| Other "Studios" | Metadata Studio; Media Information Studio | Fix film details; File information | Film details, Library tools | |

Keep the word Studio for Audio, Sound FX, Picture, Sub, Capture and Artwork.

### 2.7 Glasses and 3D

| Concept | Now | Problem | Approved | Explanation |
|---|---|---|---|---|
| Collection of 3D films | 3D Movies; 3D Cinema | Two names | 3D Cinema | Your 3D films. |
| One film's 3D layout | 3D Cinema (`PlatinumPad.kt:87`) | Same name as the collection | 3D Layout | How the two pictures are stored. |
| Glasses' own mode | hardware 3D; hardware stereo; own 3D display mode | Three names | Glasses in 3D / Glasses in 2D | Set with the glasses' own button. |
| Layout names | Half SBS, half side by side, SBS, TAB, T/B, Top/Bottom | Six spellings | Half SBS, Full SBS, Half Top/Bottom, Full Top/Bottom | Two pictures side by side, or stacked. |
| Left and right | Eye Swap; Swap Eyes; Swap 3D eyes | Three names | Swap Eyes | Use if the depth looks inside out. |
| Tablet touchpad | Cinema Void; pad; controller | Mostly fine | Cinema Void | Your tablet is the touchpad. |

### 2.8 Test Lab

| Concept | Now | Approved | Show | Don't repeat |
|---|---|---|---|---|
| Automatic result | PASS, FAIL, SKIP, OBSERVED | Passed, Failed, Not run, Awaiting Your Review | One line for each test | |
| User's answer | Human · PASS | Your review: Looks right, Something's wrong, Not sure | Below the automatic results | Automatic list (today also `checkpoint.manual`) |
| Overall | Only in the report file (`LabPlan.kt:133-140`) | Overall: one sentence | Top of a finished test | |
| Graphics time | Isolated synthetic GPU probe (`TestLab.kt:559`) | Speed test (test picture) | Technical details | Result line |
| Experts' tools | Advanced Engineering | Technical details | Closed by default | |

## 3. Reasons for standby, blocks, protection and failure

"(reason)" is filled from the same table. A code or class name in the "Now" column goes to the trace.

### 3.1 StereoVision (47)

| State | Now in the code | Plain sentence | Where |
|---|---|---|---|
| State | Off | Keep as it is | PicturePanel.kt:471 |
| State | off | Off | StereoRebuild.kt:98 |
| Standby | Standby · (reason) | Keep as it is | PicturePanel.kt:474 |
| Standby | testing this device's graphics | Testing this device | StereoRebuild.kt:79 |
| Standby | pause the film for a few seconds, so this device's speed can be tested | Pause the film for a few seconds to test speed | StereoRebuild.kt:80 |
| Standby | waiting for the film's format | Waiting for the film | StereoRebuild.kt:81 |
| Standby | confirm this film as Half SBS in Cinema Void › 3D Cinema first | Confirm that this film is Half SBS | StereoRebuild.kt:83 |
| Standby | the device is under heavy load | The device is busy with playback | StereoRebuild.kt:126 |
| Standby | not started: switch it off and on again | Not started. Turn it off and on again | StereoRebuildSession.kt:139 |
| Standby | Requested, not running · (reason) | Standby · (reason) | StereoRebuildSession.kt:268 |
| Standby | Not done yet | Not tested yet | StereoRebuildSession.kt:272 |
| Standby | Running | Testing now | StereoRebuildSession.kt:273 |
| Standby | Requires confirmed Half SBS | Needs a film confirmed as Half SBS | MediaInfoExport.kt:48 |
| Standby | Requires live SDR, protection and GPU checks | Checked when the film plays | MediaInfoExport.kt:48 |
| Active | ${live.tier?.label} · ${live.frames} frames rebuilt | Active · ${live.tier?.label} | PicturePanel.kt:473 |
| Active | ${tier.label}: each eye rebuilt from ${source.width / 2} to ${source.width} columns | ${tier.label} · each eye ${source.width / 2} to ${source.width} pixels wide | StereoRebuild.kt:127 |
| Active | still running until the picture is set up again | Still on until the picture restarts | StereoRebuildSession.kt:140 |
| Protection | Limited · (reason) | Stopped for this film · (reason) | PicturePanel.kt:472 |
| Protection | the device is hot | The device is hot | StereoRebuild.kt:82 |
| Protection | stopped for this film: (reason) | Stopped for this film · (reason) | StereoRebuild.kt:124 |
| Protection | too many dropped frames | Too many frames were dropped | StereoRebuildSession.kt:80 |
| Protection | 3D detail rebuild stopped to keep playback smooth | StereoVision stopped for this film to keep playback smooth | StereoRebuildSession.kt:319 |
| Blocked | the Half SBS layout chosen for this film doesn't fit its shape | This film's shape doesn't match Half SBS | StereoRebuild.kt:107 |
| Blocked | this device's graphics can't draw a picture that wide | This device can't draw a picture that wide | StereoRebuild.kt:116 |
| Blocked | this device's graphics aren't precise enough | This device's graphics aren't precise enough | StereoRebuild.kt:117 |
| Blocked | this device drew the test picture wrong | This device failed the picture test | StereoRebuild.kt:118 |
| Blocked | this device's speed couldn't be measured reliably: switch it off and on to try again | Speed test was unsteady. Turn off and on to retry | StereoRebuild.kt:119 |
| Blocked | the test on this device's graphics failed | Graphics test failed. Turn off and on to retry | StereoRebuild.kt:120 |
| Blocked | too slow on this device for this film | Too slow on this device for this film | StereoRebuild.kt:123 |
| Blocked | this device is too slow for the tier asked for | Too slow for the level being tested | StereoRebuildSession.kt:124 |
| Blocked | Not passed | Failed | StereoRebuildSession.kt:274 |
| Not supported | only for side-by-side 3D films on 3D glasses | Needs a side-by-side 3D film and glasses in 3D | StereoRebuild.kt:99 |
| Not supported | protected films are left alone | Not available for copy-protected films | StereoRebuild.kt:101 |
| Not supported | the film isn't proven SDR | Not available for HDR or unknown colour | StereoRebuild.kt:102 |
| Not supported | the film is stored rotated | Not available for rotated video | StereoRebuild.kt:103 |
| Not supported | Full side by side has every column already | Full SBS isn't squeezed, so nothing needs rebuilding | StereoRebuild.kt:105 |
| Not supported | you marked this film as 2D or top and bottom | You set this film to 2D or Top/Bottom | StereoRebuild.kt:106 |
| Not supported | only for unprotected films stored on this device | Only for films stored on this device | StereoRebuild.kt:110 |
| Not supported | this film's size isn't supported | Film size not supported (up to 2048 wide or high) | StereoRebuild.kt:113 |
| Failed | the graphics driver reported a fault | A graphics fault was reported | StereoRebuildSession.kt:218 |
| Layout | Half side by side, confirmed by you for this file | Half SBS, confirmed by you | StereoRebuild.kt:65 |
| Layout | Full side by side | Full SBS | StereoRebuild.kt:66 |
| Layout | 2D or top and bottom, chosen by you | 2D or Top/Bottom, chosen by you | StereoRebuild.kt:67 |
| Layout | Half side by side chosen, but the picture's shape doesn't fit | Half SBS chosen, but the film's shape doesn't match | StereoRebuild.kt:68 |
| Layout | Not confirmed | Not confirmed yet | StereoRebuild.kt:69 |
| Layout | Not a film stored on this device | Not stored on this device | StereoRebuild.kt:70 |
| Layout | Waiting for the film | Keep as it is | StereoRebuild.kt:72 |

`HalfSbsRebuildEffect.kt:31, 45` also hold two internal errors. Their text isn't shown: the film continues and the reason becomes "A graphics fault was reported".

### 3.2 Picture (50)

| State | Now in the code | Plain sentence | Where |
|---|---|---|---|
| State | Off · original picture | Keep as it is | PicturePanel.kt:659 |
| State | Anime enlargement · Off | Keep as it is | PictureController.kt:210 |
| State | Packed stereo · per-eye filter only, upscaling off | 3D film · each eye enhanced, not enlarged | PictureController.kt:773 |
| State | Anime enlargement · ${target.targetWidth}×${target.targetHeight} (requested) | Anime enlargement · set for ${target.targetWidth}×${target.targetHeight} | PictureController.kt:778 |
| State | Picture · Standard enhancement | Picture · Enhanced, not enlarged | PictureController.kt:782 |
| State | Picture is off | Keep as it is | PictureFusionPlanner.kt:93 |
| State | strength is zero | Strength is set to 0 | PictureFusionPlanner.kt:95 |
| State | gradients and noise set to zero | Smooth gradients and Noise reduction are 0 | PictureFusionPlanner.kt:107 |
| State | gradients set to zero | Smooth gradients is 0 | PictureFusionPlanner.kt:108 |
| State | left out in 3D: clarity does this job | not used in 3D films | PictureFusionPlanner.kt:110 |
| State | the film already fills the screen's resolution | the film already matches this screen | PictureFusionPlanner.kt:120 |
| State | sharpness set to zero | Sharpness is 0 | PictureFusionPlanner.kt:125 |
| State | colour and light set to zero | no colour or light changes | PictureFusionPlanner.kt:129 |
| State | grain set to zero | Film grain is 0 | PictureFusionPlanner.kt:131 |
| Waiting | Starting… | Keep as it is | PictureController.kt:799 |
| Waiting | Paused | Film paused | PictureController.kt:815 |
| Standby | Anime enlargement · Waiting | Anime enlargement · Standby | PictureController.kt:775 |
| Standby | waiting for the film's format | waiting for the film | PictureFusionPlanner.kt:102, PictureFusionPlanner.kt:92 |
| Standby | only for confirmed Anime | only when Anime is certain or chosen by you | PictureFusionPlanner.kt:117 |
| Active | Live · ${fps.toInt()} fps through the GPU filter | Active | PictureController.kt:807 |
| Protection | Picture enhancement paused to keep playback smooth | Picture paused to keep playback smooth | PictureController.kt:367 |
| Protection | Paused · preference retained | Paused to protect playback · your choice is kept | PictureController.kt:794 |
| Protection | (reason) · retry after 15 smooth seconds | (reason) · starts again by itself | PictureController.kt:1187 |
| Protection | (reason) · switch off and on to retry | (reason) · turn Picture off and on to retry | PictureController.kt:1187 |
| Protection | Phone is hot — picture enhancement paused | Picture paused: the device is hot | PictureController.kt:1198 |
| Protection | High processing load | Reduced because the device is busy | PictureAdaptivePerformancePolicy.kt:62 |
| Protection | Playback protection | Reduced to keep playback smooth | PictureAdaptivePerformancePolicy.kt:63 |
| Protection | ${name(tier)} requested, ${name(effective)} applied · ${performance.reason.lowercase()} | Selected ${name(tier)}, active ${name(effective)} · ${performance.reason.lowercase()} | PictureLab.kt:57 |
| Protection | paused while the device is under heavy load | paused: the device is busy | PictureFusionPlanner.kt:118 |
| Protection | paused while frames are being dropped | paused: frames are being dropped | PictureFusionPlanner.kt:119 |
| Blocked | Video effects aren't available here | Picture isn't available on this device | PictureController.kt:1178 |
| Not supported | HDR GPU integration pending device verification | HDR film · shown unchanged | PictureHdrRouting.kt:46 |
| Not supported | Enhancement unavailable at this resolution | Not available above 2560 × 1440 resolution | PictureController.kt:943 |
| Not supported | Requested · not active | Not available | PictureController.kt:1224 |
| Not supported | Not available | Not available for this film | PictureController.kt:1225 |
| Not supported | HDR source — original playback protected | HDR film · shown unchanged | PictureController.kt:1240 |
| Not supported | Colour format not identified (bit depth not reported) — original playback protected | Colour type unknown · shown unchanged | PictureController.kt:1241 |
| Not supported | HDR, left untouched | HDR, shown unchanged | PictureLab.kt:49 |
| Not supported | Not identified, left untouched | Unknown, shown unchanged | PictureLab.kt:50 |
| Not supported | the film isn't proven SDR | HDR or unknown colour, shown unchanged | PictureFusionPlanner.kt:94 |
| Not supported | not used on the glasses' eye output | not used on glasses in 3D | PictureFusionPlanner.kt:116 |
| Not supported | this film can't use the per-eye stage | not available for this film | PictureFusionPlanner.kt:134 |
| Not supported | HDR playback preserved without SDR shader processing | HDR film · shown unchanged | PictureHdrPolicy.kt:29 |
| Not supported | Unknown transfer: preserve original playback | Colour type unknown · shown unchanged | PictureHdrPolicy.kt:31 |
| Failed | Stopped | Stopped for this film | PictureController.kt:803 |
| Failed | Not running — no frames reached the filter | Not active · no picture reached the filter | PictureController.kt:811 |
| Failed | Glasses GPU output failed on this video | Can't show this film in 3D on the glasses | PictureController.kt:848 |
| Failed | Stopped: the GPU filter failed on this video | Picture failed on this film and was turned off | PictureController.kt:848 |
| Failed | Glasses conversion stopped — switch glasses to 2D | 3D output stopped. Switch the glasses to 2D | PictureController.kt:865 |
| Failed | Picture enhancement stopped — your movie continues | Picture stopped. Your film continues | PictureController.kt:865 |

### 3.3 Visual Analysis (35)

| State | Now in the code | Plain sentence | Where |
|---|---|---|---|
| State | Look at the film: off (Settings › Quick switches) | Visual Analysis · Off (Settings › Quick switches) | PictureVisualStatus.kt:12 |
| State | content is chosen manually | You chose the content type | PictureVisualAnalysisEffect.kt:227 |
| State | Picture enhancement is off | Picture is off | PictureVisualAnalysisEffect.kt:228 |
| State | experimental switch is off | Turned off in Settings | PictureVisualAnalysisEffect.kt:229 |
| Waiting | no reliable evidence yet | not enough information yet | PictureDetector.kt:52 |
| Waiting | library match has no genres yet | library has no genres for this film yet | PictureDetector.kt:208 |
| Waiting | no library match yet | Keep as it is | PictureDetector.kt:209 |
| Standby | Look at the film: waiting for 10 s of smooth playback | Visual Analysis · Standby: starts after 10 s of playback | PictureVisualStatus.kt:13 |
| Active | Looking at the film… | Visual Analysis · Checking… | PictureVisualStatus.kt:14 |
| Protection | playback under pressure | Waited to keep playback smooth | PictureVisualAnalysis.kt:48 |
| Protection | device is warm | The device is warm | PictureVisualAnalysisEffect.kt:217 |
| Protection | low memory | The device is low on memory | PictureVisualAnalysisEffect.kt:222 |
| Stopped | title changed | Another film was opened | PictureVisualAnalysis.kt:45 |
| Stopped | Auto or enhancement switched off | Auto or Picture was turned off | PictureVisualAnalysis.kt:46 |
| Stopped | app in background | CineVault was in the background | PictureVisualAnalysis.kt:47 |
| Stopped | stopped early (${frames.size} of ${times.size} frames) | Stopped early, ${frames.size} of ${times.size} frames read | PictureVisualAnalysis.kt:131 |
| Stopped | playback did not resume | Playback did not continue | PictureVisualAnalysisEffect.kt:175 |
| Blocked | Look at the film skipped: (reason) | Visual Analysis · Not run: (reason) | PictureVisualStatus.kt:21 |
| Blocked | duration unknown | Film length is unknown | PictureVisualAnalysis.kt:32 |
| Blocked | another analysis is running | Another film is being checked | PictureVisualAnalysis.kt:120 |
| Not supported | network or stream source | Only for films stored on this device | PictureVisualAnalysis.kt:26 |
| Not supported | protected content | Copy-protected film | PictureVisualAnalysis.kt:27 |
| Not supported | HDR source | HDR film | PictureVisualAnalysis.kt:28 |
| Not supported | resolution above 4K | Above 4K | PictureVisualAnalysis.kt:29 |
| Not supported | low-memory device | This device has too little memory | PictureVisualAnalysis.kt:30 |
| Not supported | clip too short | Film is too short | PictureVisualAnalysis.kt:31, PictureVisualAnalysis.kt:126 |
| Failed | no frames read | No frames could be read | PictureVisualAnalysis.kt:131 |
| Failed | too few usable frames | Too few clear frames | PictureFrameAnalysis.kt:308 |
| Result | Pixel check (experimental): ${content.label} · ${confidence.name.lowercase()} | Visual Analysis · looks like ${content.label} | PictureVisualStatus.kt:18 |
| Result | Pixel check (experimental): no clear answer | Visual Analysis · no clear answer | PictureVisualStatus.kt:20 |
| Result | Safe fallback | Not identified, treated as film | PictureDetector.kt:17 |
| Result | picture frames were mixed | frames gave mixed answers | PictureDetector.kt:237 |
| Result | no frame was clear | No frame gave a clear answer | PictureFrameAnalysis.kt:312 |
| Result | frames disagree (mixed or hybrid) | Frames gave mixed answers, library result kept | PictureFrameAnalysis.kt:317 |
| Result | $count of ${accepted.size} frames agree | Keep as it is | PictureFrameAnalysis.kt:320 |

An Anime film in the library can show a "mixed" frame result. That is not a contradiction. Show: "Anime, from your library" and "Visual Analysis · Frames gave mixed answers, library result kept".

### 3.4 Capture Studio (76)

| State | Now in the code | Plain sentence | Where |
|---|---|---|---|
| Waiting | Waiting for the picture on the glasses. | Keep as it is | CaptureReason.kt:19 |
| Waiting | Saving next recorded frame… | Saving screenshot… | GlassesCapture.kt:186 |
| Waiting | Preparing | Preparing… | GlassesCapture.kt:493 |
| Waiting | Saving video with decoded sound… | Saving video… | GlassesCapture.kt:719 |
| Waiting | Saving video with original AAC… | Saving video… | GlassesCapture.kt:719 |
| Standby | Connect the glasses for screenshots and video. A trace can start now. | Connect the glasses to capture. A trace can start now. | CaptureReason.kt:13 |
| Standby | Open a film on the glasses for screenshots and video. A trace can start now. | Open a film on the glasses to capture. | CaptureReason.kt:14 |
| Standby | Disconnected | Glasses not connected | CapturePanel.kt:110 |
| Active | Capturing ${kind.name} | Recording… | GlassesCapture.kt:574 |
| Limited | not captured | the film was not captured | FullExperienceCapture.kt:79 |
| Limited | excluded | this film can't be recorded, menus only | FullExperienceCapture.kt:213 |
| Limited | no film view | no film was open | FullExperienceCapture.kt:214 |
| Limited | film not in this window | the film was on the other screen | FullExperienceCapture.kt:215 |
| Limited | pending | the film was not ready yet | FullExperienceCapture.kt:216 |
| Limited | copy failed $copyResult | the film picture couldn't be copied | FullExperienceCapture.kt:218 |
| Limited | The film is copy-protected and will be black in the capture. Controls and menus are recorded. | Copy-protected film: it will be black. Menus are recorded. | CaptureReason.kt:20 |
| Limited | This is an HDR film and will be black in the capture. Controls and menus are recorded. | HDR film: it will be black. Menus are recorded. | CaptureReason.kt:21 |
| Limited | Screenshot saved privately only | Saved in CineVault only. Gallery copy failed | GlassesCapture.kt:677 |
| Limited | film layer $it | the film may be missing from it | GlassesCapture.kt:736 |
| Limited | Saved privately · device Gallery failed. Check storage and retry. | Saved in CineVault. Gallery copy failed. Check free space | GlassesCapture.kt:757 |
| Limited | Trace is full · the oldest $dropped lines were dropped. Stop to save it now. | Trace is full, oldest lines are being dropped. Stop to save | CapturePanel.kt:546 |
| Limited | Trace retained under original name | The trace kept its old name | CaptureResources.kt:74 |
| Protection | storage or thermal limit | Recording stopped: low space or the device is hot | GlassesCapture.kt:639 |
| Blocked | This file isn't in your library yet. Scan the folder it is in, then it can be captured. | Not in your library yet. Scan its folder first. | CaptureReason.kt:15 |
| Blocked | This film is private, so it can't be captured. | Private films can't be captured. | CaptureReason.kt:16 |
| Blocked | This film is copy-protected, so Clean Movie can't record it. | Copy-protected film. Clean Movie can't record it. | CaptureReason.kt:17 |
| Blocked | This is an HDR film, so Clean Movie can't record it. | HDR film. Clean Movie can't record it. | CaptureReason.kt:18 |
| Blocked | Turn on Auto-save traces to Downloads first | Keep as it is | GlassesCapture.kt:275 |
| Blocked | Video needs playing, unprotected local SDR at 1× with decoded PCM16 or a single AAC mono/stereo track. | Needs a playing SDR film at 1× with supported sound | GlassesCapture.kt:483 |
| Blocked | Only public local library movies can be captured | Only films in your library on this device can be captured | GlassesCapture.kt:516 |
| Blocked | No app can open text files | No app on this device can open text files | CapturePanel.kt:512 |
| Blocked | No compatible viewer installed | No app on this device can open it | CapturePanel.kt:486 |
| Blocked | Name in use | That name is already used | CaptureResources.kt:65 |
| Blocked | Archive in use | The ZIP is being used. Wait and try again | CaptureResources.kt:71 |
| Blocked | Use 1–64 letters, numbers, spaces, _ or - | Use up to 64 letters, numbers, spaces, _ or - | CaptureResources.kt:61 |
| Not supported | No compatible hardware AVC recording size detected. | This device can't record video at a supported size. | CapturePanel.kt:286 |
| Failed | Downloads unavailable | Android refused the Downloads folder | TraceExport.kt:63 |
| Failed | Trace kept privately in History ($privateName) · Downloads save failed · Retry in Settings | Trace is in History, not in Downloads. Retry in Settings | GlassesCapture.kt:244 |
| Failed | Private trace no longer available | That trace is no longer available | GlassesCapture.kt:271 |
| Failed | Trace failed · ${failure.javaClass.simpleName}. Check free space. | Trace failed. Check free space and try again. | GlassesCapture.kt:399 |
| Failed | Trace could not be saved · ${failure.javaClass.simpleName} | Trace could not be saved. Check free space. | GlassesCapture.kt:422 |
| Failed | History unavailable | not listed in History | GlassesCapture.kt:426, GlassesCapture.kt:808 |
| Failed | Output changed before capture | The display changed. Try again | GlassesCapture.kt:530 |
| Failed | Insufficient memory for screenshot | Not enough memory for a screenshot | GlassesCapture.kt:652 |
| Failed | Screenshot unavailable | Screenshot failed. Try again | GlassesCapture.kt:677 |
| Failed | Insufficient memory for capture | Not enough memory to capture | GlassesCapture.kt:762 |
| Failed | Screenshot failed during $stage. | Screenshot failed. Try again | GlassesCapture.kt:784 |
| Failed | Audio stopped at $stage. Keep the same track and output at 1×. Video was not saved. | Video not saved: the sound was interrupted | GlassesCapture.kt:786 |
| Failed | Audio and video clocks diverged. Recording discarded to avoid incorrect sync. | Video not saved: sound and picture went out of sync | GlassesCapture.kt:787 |
| Failed | Encoder did not finalize every frame. Keep playback running until Stop finishes. | Video not saved: recording ended too early. Try again | GlassesCapture.kt:788 |
| Failed | The encoded video timeline could not be verified. Export the trace before retrying. | Video not saved: the recording failed its check | GlassesCapture.kt:789 |
| Failed | MP4 could not be finalized at $stage. Check available storage and export the trace. | Video not saved: the file couldn't be finished | GlassesCapture.kt:790 |
| Failed | Video not saved · $stage (${failure.javaClass.simpleName}) | Video not saved. Try again | GlassesCapture.kt:791 |
| Failed | Capture capability check failed · ${failure.javaClass.simpleName} | Couldn't check what this device can record | CapturePanel.kt:81 |
| Failed | File removed or unavailable | File is no longer here | CapturePanel.kt:330 |
| Failed | Check name and available storage. | Couldn't rename. Check the name and free space. | CapturePanel.kt:395 |
| Failed | Save failed. Check available storage. | Couldn't save. Check free space. | CapturePanel.kt:395 |
| Failed | Storage access unavailable | Android refused access to storage | CapturePanel.kt:397 |
| Failed | Could not package capture | Couldn't make the ZIP. Check free space. | CapturePanel.kt:428 |
| Failed | Delete failed | Couldn't delete it. Try again | CapturePanel.kt:441 |
| Failed | File unavailable | File is no longer here | CapturePanel.kt:474 |
| Failed | Gallery unavailable | Android refused the gallery | CaptureExport.kt:30 |
| Failed | Incomplete copy | The gallery copy was incomplete | CaptureExport.kt:35 |
| Failed | Capture unavailable | Capture file is no longer here | CaptureExport.kt:19 |
| Failed | Archive commit failed | Couldn't finish the ZIP | CaptureResources.kt:26 |
| Failed | Missing library | CineVault's capture folder is missing | CaptureResources.kt:62 |
| Failed | Unable to rename | Couldn't rename it | CaptureResources.kt:72 |
| Failed | Unable to rename trace | Couldn't rename the trace | CaptureResources.kt:75 |
| Recovered | Interrupted trace recovered privately · $name.txt | Recovered an interrupted trace · $name.txt | GlassesCapture.kt:309 |
| Recovered | Interrupted trace recovered | Recovered an interrupted trace | GlassesCapture.kt:238 |
| Result | Trace saved privately · ${latest.privateName}.txt | Trace saved in CineVault · ${latest.privateName}.txt | GlassesCapture.kt:279 |
| Result | Trace saved privately · $name.txt | Trace saved in CineVault · $name.txt | GlassesCapture.kt:418 |
| Result | Saved to private and device Galleries | Saved in CineVault and your gallery | GlassesCapture.kt:751 |
| Result | Screenshot saved privately | Screenshot saved in CineVault | GlassesCapture.kt:667 |
| Result | Screenshot saved to both Galleries | Screenshot saved in CineVault and your gallery | GlassesCapture.kt:672 |
| Result | Saved privately · ${file.name}$filmNote | Saved in CineVault · ${file.name}$filmNote | GlassesCapture.kt:737 |

Files are still lost in several of these cases (C-01, C-02). Better words don't fix that.

### 3.5 Test Lab (72)

Stored results keep their codes. `LabPlan.kt:134-138, 196` and `TestLab.kt:453, 608` read them.

| State | Now in the code | Plain sentence | Where |
|---|---|---|---|
| State | seek requested, not verified | The film was asked to go back to your place | TestLab.kt:593 |
| Waiting | Choose a plan, then start explicitly. | Choose a test, then press Start. | TestLab.kt:57 |
| Waiting | Reference hints replaced. Open a matching public film before starting. | Test film list replaced. Open one of those films. | TestLab.kt:81 |
| Waiting | Review the plan before starting. | Check the plan, then press Start. | TestLab.kt:106 |
| Waiting | Testing graphics with movie paused | Testing this device. The film is paused | TestLab.kt:473 |
| Standby | No live PCM reading | No sound reading right now | TestLab.kt:721 |
| Stopped | Cancelled | Stopped by you | TestLab.kt:582 |
| Stopped | CANCELLED | Stopped by you | TestLab.kt:597 |
| Blocked | BLOCKED · (reason) | Blocked · (reason) | StereoRebuild.kt:255 |
| Blocked | Open an eligible local film first | Open a film stored on this device first | TestLab.kt:287 |
| Blocked | BLOCKED · wait for external movie layout | Blocked · open the film on the glasses first | TestLab.kt:390 |
| Blocked | BLOCKED · route not reported | Blocked · Android didn't report an audio output | TestLab.kt:406 |
| Blocked | BLOCKED · enable Picture first | Blocked · turn on Picture first | TestLab.kt:414 |
| Blocked | BLOCKED · waiting | Blocked · the film isn't ready yet | TestLab.kt:423 |
| Blocked | BLOCKED · paused or buffering | Blocked · the film is paused or loading | TestLab.kt:429 |
| Blocked | BLOCKED · counters unavailable | Blocked · this device gave no frame count | TestLab.kt:437 |
| Blocked | BLOCKED · external surface unavailable | Blocked · no picture on the glasses | TestLab.kt:444 |
| Blocked | BLOCKED · no eligible film surface | Blocked · this film can't be captured | TestLab.kt:446 |
| Blocked | BLOCKED · no matching picture owner | Blocked · Picture isn't attached to this film | TestLab.kt:464 |
| Blocked | BLOCKED · finish recording before GPU test | Blocked · stop recording first | TestLab.kt:528 |
| Blocked | BLOCKED · requested trial not installed · (reason) | Blocked · StereoVision didn't start: (reason) | TestLab.kt:530 |
| Blocked | BLOCKED · requires playing local confirmed Half SBS | Blocked · play a film you confirmed as Half SBS | TestLab.kt:531 |
| Blocked | BLOCKED · check active Half SBS, Picture, SDR, memory and free space | Blocked · needs Half SBS, Picture on and free space | TestLab.kt:556 |
| Blocked | Blocked. Check film revision, setup, playback owner and profile. | Blocked · the film or profile changed. Start again | TestLab.kt:588 |
| Blocked | BLOCKED | Blocked | TestLab.kt:597 |
| Blocked | BLOCKED · needs playing seekable film away from end | Blocked · play a film not close to its end | TestLab.kt:647 |
| Blocked | BLOCKED · needs eligible clean SDR surface | Blocked · this film can't be recorded | LabEvidence.kt:65 |
| Blocked | BLOCKED · no bounded AVC size | Blocked · no suitable recording size on this device | LabEvidence.kt:68 |
| Blocked | BLOCKED · capture busy or changed | Blocked · another capture is running | LabEvidence.kt:69 |
| Failed | FAIL · no new frames | Failed · no frames were rebuilt | StereoRebuild.kt:257 |
| Failed | skipped, ownership changed or player error | Your place was not restored: the film changed | TestLab.kt:593 |
| Failed | player unavailable | Your place was not restored: the player closed | TestLab.kt:594 |
| Failed | Invalid reference register. Previous hints retained. | That list couldn't be read. The old one is kept. | TestLab.kt:83 |
| Failed | Cannot save plan | Couldn't save the plan | TestLab.kt:96 |
| Failed | Destination unavailable | Android refused that folder | TestLab.kt:97 |
| Failed | Plan rejected. Unsupported or invalid plan inputs. Previous plan retained. | That plan can't be used. The old one is kept. | TestLab.kt:108 |
| Failed | Export failed. Check free space and retry. | Export failed. Check free space and try again. | TestLab.kt:146 |
| Failed | FAIL · comparison inactive | Failed · compare didn't switch on | TestLab.kt:418 |
| Failed | FAIL · discontinuity | Failed · the film jumped or stood still | TestLab.kt:436 |
| Failed | FAIL · below frame threshold | Failed · too few frames were shown | TestLab.kt:439 |
| Failed | FAIL · pause | Failed · the film didn't pause | TestLab.kt:652 |
| Failed | FAIL · seek/resume timeout | Failed · the film didn't continue after a jump | TestLab.kt:674 |
| Failed | BLOCKED · recording or screenshot incomplete | Failed · the recording didn't finish | LabEvidence.kt:83 |
| Result | PASS · +${playback.framesRebuilt - before.playback.framesRebuilt} frames rebuilt | Passed · frames were rebuilt | StereoRebuild.kt:256 |
| Result | PASS · +${counters.renderedOutputBufferCount - before} buffers | Passed · frames are being shown | TestLab.kt:438 |
| Result | PASS · +$elapsed ms | Passed · the film is moving | TestLab.kt:436 |
| Result | PASS · authorized local playback | Passed · film is ready to test | TestLab.kt:379 |
| Result | PASS · Android route type ${it.type} | Passed · Android reports an output | TestLab.kt:405 |
| Result | PASS · groups=${tracks.size} selected=${tracks.count { it.isSelected }} | Passed · ${tracks.size} subtitle tracks found | TestLab.kt:410 |
| Result | PASS · READY | Passed · ready | TestLab.kt:423 |
| Result | PASS · advanced after seek | Passed · the film continued after a jump | TestLab.kt:674 |
| Result | PASS · finalized AVC/AAC and output frame · verify sync manually | Passed · recording saved. Check the sync yourself | LabEvidence.kt:82 |
| Review | OBSERVED · ${layout.packing.label} → ${hud.sourceMode} · inspect both eyes | Awaiting Your Review · check both eyes | TestLab.kt:400 |
| Review | OBSERVED · controller switch only, no image comparison | Checked the switch only, not the picture | TestLab.kt:418 |
| Review | OBSERVED · five PNGs from one RGB frame · visual review pending | Awaiting Your Review · five pictures are ready | TestLab.kt:554 |
| Review | OBSERVED · enabled, GPU processing unverified | Picture is on. Processing was not measured | TestLab.kt:565 |
| Review | Confirm eye alignment and audio sync separately from decoder results. | Awaiting Your Review | TestLab.kt:580 |
| Review | $prompt · ${observations[id] ?: "PENDING"} | $prompt · ${answerText(observations[id])} | TestLab.kt:611 |
| Review | Human · $verdict | Your review · ${verdictText(verdict)} | TestLab.kt:617 |
| Skipped | SKIP · off | Not run · StereoVision is off | StereoRebuild.kt:253 |
| Skipped | SKIP · interrupted | Not run · playback was interrupted | StereoRebuild.kt:254, TestLab.kt:435 |
| Skipped | SKIP · no text groups | Not run · this film has no subtitles | TestLab.kt:409 |
| Skipped | SKIP · eligible only, recording not authorized | Not run · you didn't allow recording | TestLab.kt:447 |
| Skipped | N/A · ordinary 2D source | Not needed · this is a 2D film | TestLab.kt:463 |
| Skipped | SKIP · playback interrupted | Not run · the film was paused or stopped | TestLab.kt:532 |
| Skipped | SKIP · inactive | Not run · Picture is off | TestLab.kt:565 |
| Overall | FAIL | Overall: a problem was found | LabPlan.kt:134 |
| Overall | CANCELLED | Overall: stopped before the end | LabPlan.kt:135 |
| Overall | BLOCKED | Overall: blocked, some tests couldn't start | LabPlan.kt:136 |
| Overall | INCOMPLETE | Overall: incomplete, some tests were not run | LabPlan.kt:137 |
| Overall | MANUAL_PENDING | Overall: Awaiting Your Review | LabPlan.kt:138 |
| Overall | PASS_LISTED_STEPS | Overall: all listed tests passed | LabPlan.kt:139 |

### 3.6 Glasses and 3D layout (16)

| State | Now in the code | Plain sentence | Where |
|---|---|---|---|
| State | no stereo evidence | no sign of 3D | StereoPlaybackDetector.kt:46 |
| Standby | Conflicting evidence | Layout unclear | StereoPlaybackDetector.kt:52 |
| Standby | folder marker only | only the folder name says 3D | StereoPlaybackDetector.kt:44 |
| Standby | marked 3D without a layout | marked 3D, layout not given | StereoPlaybackDetector.kt:45 |
| Standby | Conversion is not active. Switch the glasses to 2D if the picture is incorrect. | Not converted. If it looks wrong, switch the glasses to 2D. | StereoModeChoice.kt:50 |
| Standby | Enable hardware 3D to request conversion. Until then the original top/bottom frame is shown. | Switch the glasses to 3D to watch in 3D. Until then you see both pictures. | StereoModeChoice.kt:56 |
| Standby | Choose its layout once in Cinema Void › 3D Cinema | Choose its 3D layout in Cinema Void › 3D Layout | PlayerStereoPlaybackRuntime.kt:56 |
| Standby | Eye Swap · switch glasses to hardware 3D first | Swap Eyes · switch the glasses to 3D first | AppCinemaVoidPad.kt:167 |
| Standby | Eye Swap · select an SBS or top/bottom layout | Swap Eyes · choose the film's 3D layout first | AppCinemaVoidPad.kt:169 |
| Standby | Layout unknown | Layout not set | Cinema3dTile.kt:151 |
| Blocked | Earlier choice has no matching revision. Confirm this file again. | This file has changed. Please choose its layout again. | AppCinemaVoidPad.kt:141 |
| Blocked | copied to both eyes in 3D mode yet, so playback is paused here. | shown in 3D mode yet, so playback is paused here. | PlayerVideoSurface.kt:171 |
| Blocked | The picture engine isn't available for this video. | CineVault can't prepare this video for 3D mode. | PlayerVideoSurface.kt:172 |
| Not supported | Eye Swap requires an active, compatible SDR stereo processor. HDR stays protected. | Swap Eyes isn't available for this film. | AppCinemaVoidPad.kt:170 |
| Not supported | This model doesn't expose a separate head-orientation sensor CineVault can read — use the touchpad instead. | CineVault can't read a motion sensor on these glasses. Use the touchpad. | GlassesGestureTutorialScreen.kt:78 |
| Failed | Video unavailable. Go Back and reopen the film. | The picture was lost. Go back and open the film again. | PlayerVideoSurface.kt:375 |

## 4. Test labels to remove, and notes to keep

**Remove from established features**

| Text | Where | Do |
|---|---|---|
| Rebuild 3D detail (test) | `PictureLab.kt:72` | StereoVision |
| Lab, as a Picture page | `PicturePanel.kt:61` | Technical |
| Planned steps, Passes, Requested chain | `PicturePanel.kt:499`, `PictureLab.kt:58-59` | Selected and Active Processing |
| Pixel check (experimental), on every film | `PictureVisualStatus.kt:18, 20` | Visual Analysis; keep the note in Settings only |
| Live · 24 fps through the GPU filter | `PictureController.kt:807` | Active; number to Technical |
| Reason: ERROR_CODE_… | `PicturePanel.kt:347` | Technical |
| Compatibility report, Copy TSV, RESCUE, READINESS, PIPELINE | `PlaybackInfoPanel.kt:99-132, 268`, `PlaybackCompatibilityReportPanel.kt:78-190` | One closed Technical details section |
| Capture Studio · Test Lab | `PlaybackInfoPanel.kt:265` | Capture Studio |
| No recent PCM · paused or bypass possible | `AudioSessionPolicy.kt:15` | Standby · no sound reached the effects |

**Keep**

| Note | Where | Why |
|---|---|---|
| Experimental, on StereoVision | `PicturePanel.kt:490` | Not accepted on devices; off by default |
| Experimental, on Visual Analysis | `SettingsScreen.kt:291` | Limits aren't calibrated (A-11) |
| Beta, on Voice and Adaptive sound | `SettingsScreen.kt:697`, `AudioFxDashboard.kt:315` | Guesses that can be wrong |
| Embedded browser — experimental | `SubtitleWebFallback.kt:184` | Depends on another company's site |
| "May miss some films", on Scene ahead | `TutorialGuides.kt:139` | True and useful |
| Test picture, film paused | `StereoRebuildSession.kt:276-278` | Stops a wrong comparison |
| Dropped frames, any cause | `StereoRebuildSession.kt:268` | Stops a wrong blame |
| The report doesn't prove alignment or sync | `LabPlan.kt:184` | Keep in the report |

## 5. Information shown more than once

| Information | Shown now | One home | Elsewhere |
|---|---|---|---|
| Content type | Header (`PictureReference.kt:192`), badge (`PicturePanel.kt:376`), cards (`:378`), Intelligence and Lab "Content" (`PictureLab.kt:52`) | Content page | Short text in the header |
| How it was decided | Header; Intelligence and Lab "Why", "Disagrees", "Chosen by" (`PictureLab.kt:53-56`) | Visual Analysis | Nowhere |
| Frame check | Header on every page (`PictureReference.kt:195-211`); "Visual check" on two pages (`PictureLab.kt:55`) | Visual Analysis, with Reanalyse | Nowhere |
| Resolution, codec, colour | Header (`PictureReference.kt:189`), badge, Intelligence and Lab "Source", "Codec", "Colour" | Technical | Resolution in the header |
| Picture status | Master switch and a status line on the other pages (`PicturePanel.kt:322-323, 351, 532`) | Master switch | A dot only |
| The whole fact list | Intelligence (`PicturePanel.kt:353-356`) and Lab (`:491-497`) print the same `labReport()` | Technical | Visual Analysis takes only its own rows |
| StereoVision facts | Added to that list, so also on Intelligence, Lab and Rebuild (`PictureController.kt:1052`) | StereoVision details | One link from Technical |
| Strength | Quality (`PicturePanel.kt:390-398`) and Looks (`:425-429`) | Quality | Nowhere |
| Enlarging | Intelligence line (`PicturePanel.kt:332-339`), Lab "Enlarge" step | Technical | Nowhere |
| Graphics time | Picture Lab always "Not available" (`PictureLab.kt:63`); real value only in the Test Lab report | Test Lab details | Remove the empty row |
| Capture title | Header and section title in Capture Studio (`CapturePanel.kt:108, 114`) | One title | |
| Sound status | Pill, Audio Output, and a route line in Test Lab | Audio Output | Pill shows the name only |

`PictureLabReport` should be split into three lists: analysis, technical and StereoVision. Then each page prints only its own.

## 6. Wording that says more than the app does

| Text | Where | What the code does | Use |
|---|---|---|---|
| Lightest processing · maximum headroom | `PictureQualityPresentation.kt:14` | Lowers strength only | Gentle changes |
| Highest enhancement · hardware permitting | `:16` | 100% strength; no hardware check is tied to it | Full strength |
| Recommended | `PictureExperiencePresentation.kt:30` | Repeats the user's choice | Hide for now |
| Strong reconstruction recommended | `PictureSourceBadge.kt:40-41` | Reads resolution only | Lower than screen resolution, or nothing |
| Native detail | `PictureSourceBadge.kt:43` | Reads resolution only | Remove |
| ACTIVE EXPERIENCE | `PictureExperiencePresentation.kt:36` | Marks the selected card, even when Picture is off | SELECTED |
| Recovers fine detail, protecting faces | `PictureFusionPlanner.kt:110` | Sharpens, more gently in some areas | Sharpens fine detail, gentle on faces |
| So no halo | `PictureFusionPlanner.kt:123` | Limits the overshoot | Limited to avoid bright edges |
| Rebuild 3D details | Owner's wording | Estimates missing columns. It can't bring back what Half SBS removed | Keep; add once in details: "An estimate. It can't bring back lost detail." |
| Adaptive, beside Balanced | `PicturePanel.kt:465` | Same behaviour today | See main finding 1 |
| ● FX ACTIVE | `AudioStudioAmberHeader.kt:51` | Shows the switch | ON |
| Audio Studio, Subtitle Studio, Complete System tests | `LabPlan.kt:44-47` | Check route and tracks; "complete" leaves out one test | Sound output, Subtitles, All tests |
| PASS on audio route | `TestLab.kt:405` | Android named a route | Passed · Android reports an output |
| Search website securely; protected browser panel | `SubtitleWebFallback.kt:172, 174` | Opens another company's site | Search the website |
| 87% sure, for auto-sync | `PlayerAutoSyncOverlay.kt:82` | A match score; no calibration was found in source | Match score 87 of 100 |
| Usually takes less than a minute | `HomeFreshInstallWelcome.kt:99` | Nothing measures it | Large libraries take longer |
| The formats most players choke on | `SettingsScreen.kt:944` | A claim about other apps | Plays DTS and TrueHD sound |
| Stops, in the recording help | `CapturePanel.kt:292-297` | The clip is discarded | Say that the video is lost |
| Picture Studio guide | `TutorialGuides.kt:63-71` | Teaches zoom and brightness gestures only | Rewrite for enhancement |

## 7. Errors and recovery

Form: **what happened. What is safe.** Then buttons. The first button is the best next step.

| Event | Title | Message | Buttons |
|---|---|---|---|
| File missing | This film can't play | The file isn't there. It may have been moved, or the drive was unplugged. | Retry · Back |
| No permission | This film can't play | Android won't let CineVault read this file. | Choose folder · Back |
| Network lost | The film stopped | The connection was lost. Your place is kept. | Retry · Back |
| Part won't load | This part isn't loading | CineVault tried once more. Your place is kept. | Retry · Back |
| Damaged file | This film can't play | The file may be damaged or unfinished. | Retry · Playback report · Back |
| Format not supported | This film can't play here | This device can't play this film's video or sound. | Playback report · Back |
| Copy-protected | This film can't play here | This film is copy-protected. | Back |
| Sound failed | No sound | This sound can't be played. | Choose audio track · Back |
| Output failed | The sound device stopped | Reconnect it or choose another output. | Audio Output · Retry |
| Sound FX failed | Sound FX turned off | The film continues. Your settings are kept. | Turn on again |
| Picture failed | Picture turned off | Your film continues without enhancement. | Try again · Close |
| Device hot | Picture paused | The device is hot. Your choice is kept. | Close |
| StereoVision stopped | StereoVision stopped for this film | Too many frames were dropped. The film continues. | Details · Close |
| 3D output failed | Can't show this film in 3D | Switch the glasses to 2D. Your place is kept. | Back |
| HDR in 3D | Can't show HDR in 3D yet | Switch the glasses to 2D, then press Play. | Play · Back |
| Glasses returned in 2D | Glasses came back in 2D | Switch them to 3D to go on. | Play in 2D · Back |
| Video not saved | Video not saved | The sound was interrupted. | Record again · Share trace |
| Test stopped | Test stopped | The film or profile changed. Results were cleared. | Start again |

"Play in 2D", "Turn on again" and "Share trace" here are new buttons and need engineering. "Picture paused" resumes by itself only once (`PictureController.kt:1183-1190`); after that it must say "Turn Picture off and on to retry". A-04 also affects this case.

### 7.1 Playback, connect and subtitle messages (64)

| State | Now in the code | Plain sentence | Where |
|---|---|---|---|
| Waiting | Still loading this part of the film… Position is kept. | Still loading. Your place is kept. | PlayerPlaybackStatusOverlays.kt:232 |
| Waiting | FFmpeg audio rescue pending | Switching to software sound | AudioFfmpegRescuePresentation.kt:7 |
| Limited | $kind has no seek index, so skipping restarts it from the start. | $kind can't skip. Jumping starts it again from the beginning. | PlayerSeekSupportEffect.kt:45 |
| Blocked | Next episode unavailable in this sharing scope. | The next episode isn't shared with this TV. | VideoPlayerScreen.kt:324 |
| Blocked | This is an unencrypted (http://) link — Android blocks plain | Android blocks http links. Try the https address. | PlaybackErrorFormatting.kt:76 |
| Blocked | This video is copy-protected and can't be played or processed here. | This film is copy-protected and can't play here. | PlaybackErrorFormatting.kt:119 |
| Blocked | isn't set up in this build (no API key) | isn't set up in this version | SubtitleSearchCoordinator.kt:338 |
| Blocked | refused this build's API key | didn't accept CineVault's access | SubtitleSearchCoordinator.kt:339 |
| Blocked | Previous delivery uncertain · check Trakt before retrying | We can't tell if the last update arrived. Check Trakt first. | TraktSync.kt:294 |
| Blocked | Model is busy. Retry shortly. | The speech model is in use. Try again soon. | WhisperModelManager.kt:290 |
| Blocked | Free space for the model plus 16 MiB and retry. | Not enough space for the speech model. Free some and retry. | WhisperModelManager.kt:306 |
| Blocked | API key not included in this build | Not set up in this version | OpenSubtitlesClient.kt:82 |
| Not supported | This link's format isn't a container CineVault recognizes. | CineVault can't open this type of file. | PlaybackErrorFormatting.kt:85 |
| Not supported | This device can't decode this file's video or audio format. | This device can't play this film's video or sound. | PlaybackErrorFormatting.kt:91 |
| Not supported | DLNA movie playback is not yet available. | Playing on this TV isn't available yet. | PlayerConnectQuickSheet.kt:756 |
| Not supported | VobSub isn't supported for external files — CineVault has no decoder for this bitmap-based format. | This subtitle file is made of pictures. CineVault can't open it. | SubtitleFormatSupport.kt:68 |
| Failed | TV volume command failed | The TV didn't change its volume. | VideoPlayerScreen.kt:1503 |
| Failed | TV seek not confirmed | The TV didn't confirm the jump. | VideoPlayerScreen.kt:1511 |
| Failed | TV seek rejected | The TV didn't accept the jump. | VideoPlayerScreen.kt:1782 |
| Failed | Unable to hand over movie to TV. | Couldn't send the film to the TV. Try again. | VideoPlayerScreen.kt:2099 |
| Failed | Unable to prepare DLNA playback. | Couldn't prepare the film for this TV. Try again. | VideoPlayerScreen.kt:2107 |
| Failed | This part of the film isn't loading | Keep as it is | PlayerPlaybackStatusOverlays.kt:256 |
| Failed | Playback is paused and your position is kept. CineVault already tried once to reload it. | CineVault tried once more. Your place is kept. | PlayerPlaybackStatusOverlays.kt:257 |
| Failed | Audio output stopped accepting sound. Reconnect the audio device or select another track, then retry. | The sound device stopped. Reconnect it or choose another output, then retry. | PlaybackErrorFormatting.kt:49 |
| Failed | File not found. It may have been moved, renamed, or the drive | The file isn't there. It may have been moved, or the drive was unplugged. | PlaybackErrorFormatting.kt:52 |
| Failed | Permission denied reading this file. | Android won't let CineVault read this file. Choose its folder again in Settings. | PlaybackErrorFormatting.kt:56 |
| Failed | Connection problem reading this file. If it's on a USB drive | The connection was lost. Check the drive or network, then retry. | PlaybackErrorFormatting.kt:60 |
| Failed | The server rejected the request for this stream. | The server refused this video. Reopen it from Network. | PlaybackErrorFormatting.kt:68 |
| Failed | The server returned this link as something other than a | This link isn't a video file. | PlaybackErrorFormatting.kt:72 |
| Failed | Couldn't read this stream at the expected position — the file | The file ends too early. It may still be downloading. | PlaybackErrorFormatting.kt:80 |
| Failed | CineVault's video reader couldn't make sense of this file's | The file may be damaged or unfinished. Finish the download or try another copy. | PlaybackErrorFormatting.kt:94 |
| Failed | This stream's manifest is malformed or incomplete. | This stream is broken or incomplete. Try another link. | PlaybackErrorFormatting.kt:101 |
| Failed | Timed out trying to start playback. | The film took too long to start. Check the connection, then retry. | PlaybackErrorFormatting.kt:104 |
| Failed | Couldn't read this source: $causeDetail | Couldn't read this file. Try again or try another copy. | PlaybackErrorFormatting.kt:110 |
| Failed | Couldn't read this source (unspecified I/O error). | Couldn't read this file. Try again or try another copy. | PlaybackErrorFormatting.kt:112 |
| Failed | The picture effects couldn't process this video (often HDR or an unusual format). | Picture couldn't process this film. Turn Picture off and play again. | PlaybackErrorFormatting.kt:123 |
| Failed | Playback error | Something stopped the film. Try again. | PlaybackErrorFormatting.kt:126 |
| Failed | CineVault couldn’t parse this part of the movie. Check the source or try another copy. This error does not mark it watched. | This part of the film can't be read. Try another copy. | PlayerEventListener.kt:302 |
| Failed | This subtitle track couldn't be played. Subtitles were turned off. | This subtitle track failed, so subtitles are off. Choose another. | PlayerEventListener.kt:218 |
| Failed | Audio playback failed after FFmpeg rescue. | This sound can't be played. Choose another audio track. | AudioRescueTerminalPresentation.kt:15, PlayerRuntimeEffects.kt:166 |
| Failed | Couldn't start playback: ${e.message ?: e.javaClass.simpleName} | Couldn't start the film. Try again. | PlaybackNavigationCoordinator.kt:134 |
| Failed | FFmpeg audio rescue failed | Software sound failed too | AudioFfmpegRescuePresentation.kt:9 |
| Failed | Subtitle failed: ${ | Couldn't load the subtitle. Try another one. | PlayerVideoSessionInitializationEffect.kt:394 |
| Failed | had a server error (HTTP $code) | had a problem, try again later | SubtitleSearchCoordinator.kt:341 |
| Failed | ML Kit couldn't create the translator (${diagnosticMessage(t)}). | The translator couldn't start. Try again. | SubtitleTranslationEngine.kt:101 |
| Failed | ML Kit translator preparation failed (${diagnosticMessage(t)}). | The language pack couldn't be prepared. Check the connection. | SubtitleTranslationEngine.kt:116 |
| Failed | Movie or receiver changed. Try again. | The film or TV changed. Try again. | PlayerConnectQuickSheet.kt:225 |
| Failed | TV stop not confirmed. Try again or disconnect the receiver. | The TV didn't confirm it stopped. Try again or disconnect. | PlayerConnectQuickSheet.kt:251 |
| Failed | Receiver unavailable or command unsupported | The TV didn't respond or can't do that. | SessionRemote.kt:61 |
| Failed | Download or integrity check failed. Check storage and connection, then retry. | The download failed. Check the connection and free space. | WhisperModelManager.kt:346 |
| Failed | Search error $code: ${detail.take(70)} | The subtitle search failed. Try again. | OpenSubtitlesClient.kt:36 |
| Failed | Subtitle error: ${detail.take(70)} | Couldn't get that subtitle. Try another one. | OpenSubtitlesClient.kt:41 |
| Failed | Subtitle didn't load (${error.errorCodeName}) | The subtitle didn't load. Try another one. | ExternalSubtitleSelector.kt:62 |
| Failed | Couldn't connect to \"${share.displayName}\": ${e.message ?: e.javaClass.simpleName} | Couldn't connect to \"${share.displayName}\". Check the network. | SmbVideoScanner.kt:97 |
| Recovered | FFmpeg audio rescued | Using software sound | AudioFfmpegRescuePresentation.kt:8 |
| Recovered | Decoder init failed | Hardware video didn't start | PlaybackFallbackReason.kt:40 |
| Recovered | Decoder query failed | Android couldn't list its video decoders | PlaybackFallbackReason.kt:41 |
| Recovered | Decode failed | Hardware video failed | PlaybackFallbackReason.kt:42 |
| Recovered | Format unsupported | Hardware can't play this format | PlaybackFallbackReason.kt:43 |
| Recovered | Native decoder unavailable | No hardware video for this format | PlaybackFallbackReason.kt:44 |
| Recovered | Hardware playback unstable | Hardware video dropped too many frames | PlaybackFallbackReason.kt:45 |
| Recovered | Hardware startup stalled | Hardware video took too long to start | PlaybackFallbackReason.kt:46 |
| Recovered | Video frame not rendered | No picture appeared | PlaybackFallbackReason.kt:47 |
| Recovered | Decoder failure | Hardware video failed | PlaybackFallbackReason.kt:48 |

### 7.2 Sound messages (17)

| State | Now in the code | Plain sentence | Where |
|---|---|---|---|
| State | Audio FX off | Sound FX is off | AudioSessionPolicy.kt:12 |
| State | Playing on Android's current output | Playing on Android's choice of output | RoutedOutput.kt:107 |
| Waiting | Requested | Selected, waiting | OutputPanel.kt:69 |
| Waiting | Automatic routing requested | Automatic selected | CineAudioRouteController.kt:72 |
| Waiting | Requested $requested · not confirmed by Android yet | Switching to $requested… | RoutedOutput.kt:108 |
| Standby | Waiting for playback audio | Standby · waiting for sound | AudioSessionPolicy.kt:13 |
| Standby | No recent PCM · paused or bypass possible | Standby · no sound reached the effects | AudioSessionPolicy.kt:15 |
| Standby | Start local playback to choose a device. | Play a film on this device to choose an output. | OutputPanel.kt:74 |
| Active | PCM received · $effects effects enabled by Android | Active · $effects effects on | AudioSessionPolicy.kt:16 |
| Not supported | No controllable effects on this route | No effects available on this output | AudioSessionPolicy.kt:14 |
| Failed | Audio Studio turned off after output failure. Settings retained. | Sound FX turned off after a sound error. Your settings are kept. | AudioFxController.kt:171 |
| Failed | Output no longer available | That output is no longer connected | CineAudioRouteController.kt:68 |
| Failed | Output unavailable · using system routing | Couldn't use that output. Back to Automatic | CineAudioRouteController.kt:83 |
| Failed | Android denied this output preference | Android refused that output. Back to Automatic | CineAudioRouteController.kt:87 |
| Failed | Android denied the system routing reset | Android couldn't return to Automatic | CineAudioRouteController.kt:102 |
| Failed | Playing on $playingOn · you asked for $requested, and Android hasn't switched | Still on $playingOn. Android didn't switch to $requested | RoutedOutput.kt:110 |
| Recovered | Output disconnected · automatic routing restored | That output was disconnected. Back to Automatic | CineAudioRouteController.kt:59 |

## 8. Notes for Codex

- **JSON format.** `current` is the exact source text inside the quotes, on that line. `$` parts are code. Some long sentences span lines; the reason says which lines to replace together. An empty `proposed` means remove it.
- **New helpers.** `qualityLabel`, `stepName`, `resultText`, `resultLabel`, `verdictText`, `answerText`, `setupName`, `heatName`, `ownerPhaseLabel` and `statusLabel` don't exist yet. They turn a code into text.
- **Labels that control behaviour:**
  - `CapturePanel.kt:85-156` uses page titles to choose the page.
  - `CapturePanel.kt:549` looks for "race", as in "Trace".
  - `PlaybackInfoPanel.kt:41-48` picks colours from words such as RESCUE.
  - `PictureController.kt:1244-1249` reads the start of two messages and the word "resolution".
  - `LibraryLogic.kt:26, 32` saves "3D Movies" and "Favorites" as category keys.
- **Move text into `strings.xml`.** It holds two strings today. Everything else is in Kotlin, so no wording can be translated or checked in one place. Start with StereoVision, Picture and errors.
- **Add one test** that fails when a screen text contains words such as "GPU", "PCM", "tier", "revision" or "ERROR_CODE". Allow Technical details.
- **Order.** First state words, StereoVision and Picture. Then errors. Then Capture and Test Lab. Then the rest.

## 9. Open points

1. Owner: do Light, Standard and Max suit Picture Quality? This is the only approved-looking control I suggest renaming.
2. R05: should Balanced stay fixed, or keep dropping to Lite? The explanation depends on it.
3. Owner: is the pad's "3D Layout" name right, with "3D Cinema" kept for the collection?
4. Check on devices: the longest lines in the compact panel, and all rail labels at 12 sp.

## Contribution

- **Role:** lane T, terminology.
- **Scope:** every string literal in `app/src/main/java/com/sole` and `strings.xml`. A parser found 11,280 literals. A filter removed keys, queries and similar, and 6,363 remained. I read those by file. In provider clients, network protocol code, parsers and language lists I read only the texts that contain a space. A short text there could have been missed. Strings not listed in the JSON were judged acceptable or not shown.
- **Areas in the JSON:** StereoVision 65, Picture 109, Visual Analysis 43, Glasses and 3D 35, Capture Studio 86, Test Lab 122, Audio 44, Playback 57, Subtitles 27, Connect and network 16, Library and settings 12.
- **Tools:** Python string parser, grep, source reading. A script checked that each `current` text is on the stated line, and searched the tests for the same text.
- **Not checked:** no app was run, no screen or device was seen, no text width was measured, and TalkBack was not heard. Whether each unused-looking subtitle panel is really unused was not proven. Web page text in `BrowserReceiver.kt` was not reviewed. Native and library messages were not read.
- **Left out on purpose:** private security items. Nothing about them appears here.
