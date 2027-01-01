# Feature inventory

> Research only. Source: signed b18, `3fd155e80a4a69679b7b7417e63c3a3c0bc433be`. Paths are under `app/src/main/java/com/sole/cinevault/` unless they start elsewhere. No device was used.

"Works by reading" means the code looks right. It doesn't mean it was tested on a device.

## A. Picture

### Auto content decision

- **State:** partial
- **What it does:** Library genres first, honest fallback at 70% strength, heavy anime stages need reliable evidence.
- **Gaps:** Non-English genres (A-02).
- **Use:** Source and confidence are on the Studio header; reason and disagreement are in the Lab.
- **Performance:** Negligible.
- **Privacy and security:** No titles in traces.
- **Depends on:** Metadata
- **Recommendation:** Fix A-02, keep the decision order.
- **Risk and value:** High value, low risk
- **Work:** M
- **How to check:** Language fixtures
- **Files:** `picture/PictureDetector.kt`, `picture/PictureLibraryEvidence.kt`

### Visual content check

- **State:** experimental
- **What it does:** Off by default, bounded, cancellable, never unlocks enlargement alone.
- **Gaps:** Uncalibrated limits, ignores confirmed layout (A-11, A-12).
- **Use:** Clear status line and Look again.
- **Performance:** One low-priority decoder, stops on strain.
- **Privacy and security:** Local only, hashed cache keys.
- **Depends on:** Android frame reader
- **Recommendation:** Keep off until calibrated.
- **Risk and value:** Medium value
- **Work:** M
- **How to check:** Labelled title set
- **Files:** `picture/visual/`

### PRISM looks and shader

- **State:** works by reading
- **What it does:** Named recipes, tone, eye-safe sampling, bounded film sharpening.
- **Gaps:** Load step does not cut work (A-10).
- **Use:** Plain applied line.
- **Performance:** One pass; cost unmeasured on device here.
- **Depends on:** Media3 1.9.0
- **Recommendation:** No new looks or shader change now.
- **Risk and value:** Keep
- **Work:** S
- **How to check:** Live GPU timing
- **Files:** `picture/PictureShader.kt`, `picture/PictureLooks.kt`, `picture/PictureModels.kt`

### Per-title, film and series memory

- **State:** partial
- **What it does:** Old 7-value rows still decode; revision-tied layout is separate.
- **Gaps:** A-01, A-05, A-06, A-07. Settings follow the path, so a moved file loses them.
- **Use:** Loss is silent.
- **Performance:** Small preferences.
- **Privacy and security:** Per profile; path stored only as a hash.
- **Depends on:** Sync
- **Recommendation:** Fix as one batch.
- **Risk and value:** High value, moderate migration risk
- **Work:** M
- **How to check:** Controller-level tests
- **Files:** `picture/PictureMemory.kt`, `picture/PictureReference.kt`, `picture/PictureController.kt`

### HDR gate

- **State:** works by reading
- **What it does:** PQ, HLG and Dolby Vision get no look. Untagged 10-bit gets only the colour-neutral eye stage.
- **Gaps:** Many ordinary 10-bit files cannot use looks; correct but may surprise.
- **Use:** Reason is shown.
- **Depends on:** Decoder metadata
- **Recommendation:** No change.
- **Risk and value:** Fail-closed is right
- **Work:** S
- **How to check:** HDR sample set on device
- **Files:** `picture/PictureHdrRouting.kt`, `picture/PictureHdrPolicy.kt`, `picture/PictureHdrPlaybackGate.kt`

### Fusion planner and Anime enlargement

- **State:** works by reading
- **What it does:** One pure planner, capped at screen and 4K, never on glasses.
- **Gaps:** Chain timing (A-15).
- **Use:** Honest status text.
- **Performance:** Blocked at critical load.
- **Depends on:** Surface size
- **Recommendation:** Add the hint in A-15.
- **Risk and value:** Low risk
- **Work:** S
- **How to check:** Install trace
- **Files:** `picture/PictureFusionPlanner.kt`, `picture/PictureAnime4kPolicy.kt`, `picture/PictureEnlargeEffect.kt`

### StereoVision rebuild

- **State:** experimental
- **What it does:** Off by default; needs confirmed local SDR Half SBS, device picture check, speed limit, heat and drop guards.
- **Gaps:** Joint cost and long runs unproven (A-14).
- **Use:** Status gives the reason; needs a pause for the speed test.
- **Performance:** 30% frame limit for this pass only.
- **Privacy and security:** Local, no model or download.
- **Depends on:** Exact file confirmation
- **Recommendation:** Keep experimental.
- **Risk and value:** Small measured gain
- **Work:** M
- **How to check:** 30-minute and blind tests
- **Files:** `picture/stereo/`

### 3D looks

- **State:** partial
- **What it does:** Five looks with per-eye bitrate.
- **Gaps:** Blocked at 3840 × 1080 (A-08).
- **Use:** Names are clear.
- **Performance:** Crystal is about 11% dearer than b16 in software only.
- **Depends on:** Glasses surface
- **Recommendation:** State the limit.
- **Risk and value:** Medium
- **Work:** S
- **How to check:** Full SBS timing
- **Files:** `picture/PictureStereoLooks.kt`

### Picture Studio behaviour

- **State:** works by reading
- **What it does:** Compact rail, compare, group resets, Lab.
- **Gaps:** Off and Reset semantics (A-05, A-06).
- **Use:** Accepted design kept.
- **Performance:** Polls about once a second while open.
- **Depends on:** Controller
- **Recommendation:** Behaviour fixes only.
- **Risk and value:** High value
- **Work:** S
- **How to check:** UI flow test
- **Files:** `picture/PicturePanel.kt`, `picture/PictureExperienceUi.kt`

## B. Glasses

### Display connection and window lifecycle

- **State:** works by reading
- **What it does:** One Presentation, generation tickets, kept while minimised, bounded repair.
- **Gaps:** B-12. Film is not restored after process death.
- **Use:** Clear reconnect prompt.
- **Performance:** One window.
- **Privacy and security:** Product ID is hashed in traces.
- **Depends on:** DisplayManager
- **Recommendation:** B-12 only
- **Risk and value:** low risk, medium value
- **Work:** S
- **How to check:** Replug, lock, minimise on both devices
- **Files:** `glasses/AppGlassesSession.kt`, `glasses/ExternalDisplayState.kt`, `glasses/display/SharedCineVaultExternalRuntime.kt`, `glasses/display/CineVaultExternalComposeRenderer.kt`

### Stereo packing and per-eye geometry

- **State:** works by reading
- **What it does:** Half/Full SBS and T/B, per-eye sampling guards, held shape over restarts.
- **Gaps:** B-06, B-09, B-10.
- **Use:** Manual confirmation kept.
- **Performance:** Native SBS renders at 3840x1080 per film frame; device cost unmeasured.
- **Depends on:** Media3 1.9.0 effects
- **Recommendation:** Fix B-06, test B-09
- **Risk and value:** medium risk, high value
- **Work:** S
- **How to check:** GPU tests plus physical
- **Files:** `glasses/stereo/TechnicalMedia.kt`, `glasses/display/PackedEyeGeometry.kt`, `picture/PictureShader.kt`, `glasses/display/MonoEyeVideoEffect.kt`

### Layout choice, memory and eye swap

- **State:** partial
- **What it does:** Per-file choice tied to revision, no cross-film carryover found.
- **Gaps:** B-02, B-03, B-07, B-08.
- **Use:** Conflicting switches in three places.
- **Performance:** Negligible
- **Privacy and security:** Paths stored only as hashes.
- **Depends on:** MediaInspector.revision
- **Recommendation:** Fix B-02, B-03, B-07
- **Risk and value:** low risk, high value
- **Work:** M
- **How to check:** JVM tests plus reboot test
- **Files:** `glasses/stereo/StereoModePrefs.kt`, `glasses/AppCinemaVoidPad.kt`

### 3D detection and window repair

- **State:** partial
- **What it does:** Uses display timing, measured surface and one repair per film.
- **Gaps:** B-04, B-01.
- **Use:** Pill wording is unclear.
- **Performance:** Negligible
- **Depends on:** Display mode
- **Recommendation:** Fix B-04, B-01
- **Risk and value:** low risk, high value
- **Work:** S
- **How to check:** Trace review
- **Files:** `glasses/display/GlassesDisplay3d.kt`, `glasses/display/GlassesWindowRepair.kt`

### Cinema Void pad, Halo pointer and gestures

- **State:** works by reading
- **What it does:** Cancel handling, second-finger wait, per-eye pointer mapping.
- **Gaps:** None confirmed.
- **Use:** Accepted design.
- **Performance:** Pointer state is read in composition, so each move recomposes the Halo surface; cost unmeasured.
- **Depends on:** Compose input
- **Recommendation:** Measure before changing
- **Risk and value:** low
- **Work:** S
- **How to check:** Trace on device
- **Files:** `glasses/AppPadTouch.kt`, `glasses/halo/HaloCanonicalCineVaultSurface.kt`, `glasses/PadGesturePolicy.kt`

### Subtitles per eye

- **State:** works by reading
- **What it does:** Same cues drawn in each half.
- **Gaps:** Zoom over 100% in 2D hides them (B-05). No depth setting.
- **Use:** Text sits at screen depth and may clash with close objects.
- **Performance:** Two draws of one canvas.
- **Depends on:** Media3 SubtitleView
- **Recommendation:** Fix B-05; consider a small depth slider later
- **Risk and value:** medium
- **Work:** S
- **How to check:** Physical comfort check
- **Files:** `PlayerVideoSurface.kt`, `glasses/display/ExternalSubtitleFramePolicy.kt`

### Video effect order and HDR routing

- **State:** works by reading
- **What it does:** Rebuild, enhance, enlarge, eye stage. HDR passes through untouched in 2D.
- **Gaps:** B-13: HDR side-by-side is stretched if not 16:9.
- **Use:** HDR notice exists for flat and T/B films.
- **Performance:** Enlarging is off for eye output.
- **Privacy and security:** DRM refused.
- **Depends on:** Media3 1.9.0
- **Recommendation:** Extend the HDR notice to SBS
- **Risk and value:** medium
- **Work:** S
- **How to check:** HDR SBS sample
- **Files:** `picture/PictureFusionPlanner.kt`, `picture/PictureHdrRouting.kt`

## C. Sound and recording

### Audio Studio and per-film sound

- **State:** partial
- **What it does:** EQ, bass, width, reverb, dynamics, presets, LUFS, session rebinding, rollback and effect release.
- **Gaps:** C-07, C-08, C-13.
- **Use:** Honest path status.
- **Performance:** Analysis is off the main thread.
- **Privacy and security:** Uses film sound, not the microphone.
- **Depends on:** Android effects vary by device.
- **Recommendation:** Fix C-07 before new effects.
- **Risk and value:** High value, low risk
- **Work:** S
- **How to check:** Callback and meter tests
- **Files:** `audiofx/AudioFxController.kt`, `PlayerSessionLifecycle.kt`

### Audio output routing

- **State:** works by reading
- **What it does:** Manual choice, automatic choice, fallback and real track route reporting.
- **Gaps:** C-05.
- **Use:** Requested and actual outputs are separate.
- **Performance:** Event driven.
- **Privacy and security:** No concern found.
- **Depends on:** Android device types.
- **Recommendation:** Add pause on headphone loss.
- **Risk and value:** High value, low risk
- **Work:** S
- **How to check:** Route matrix on devices
- **Files:** `glasses/audio/`

### Capture Studio video

- **State:** partial
- **What it does:** Clean and Full capture, pause, screenshot, AAC/PCM sound, checks before publishing.
- **Gaps:** C-01 to C-04, C-09 to C-11.
- **Use:** Time limit and end reasons need to be visible.
- **Performance:** Full mode copies large bitmaps on the CPU for every frame.
- **Privacy and security:** Protected, HDR film pixels, private, Kids and secure sources are refused or excluded.
- **Depends on:** Hardware AVC encoder, AudioTrack.
- **Recommendation:** Fix end-of-recording policy first.
- **Risk and value:** High value, medium risk
- **Work:** M
- **How to check:** Policy tests, then 90/180 s device runs
- **Files:** `glasses/capture/`

### Test Lab and traces

- **State:** partial
- **What it does:** Bounded plans, export, restoration, trace checkpoints and recovery.
- **Gaps:** C-06.
- **Use:** BLOCKED is ambiguous.
- **Performance:** Telemetry is bounded to 240 samples.
- **Privacy and security:** Recording needs consent and privacy is rechecked on export.
- **Depends on:** Capture outcome.
- **Recommendation:** Separate BLOCKED from FAIL.
- **Risk and value:** High value, low risk
- **Work:** S
- **How to check:** Mapping tests
- **Files:** `glasses/capture/TestLab.kt`, `glasses/capture/LabEvidence.kt`, `glasses/capture/TraceSaving.kt`

### Playback service, notification, PiP and completion

- **State:** works by reading
- **What it does:** Foreground start, session replacement, completion latch, bounded container recovery.
- **Gaps:** C-12.
- **Use:** Normal backgrounding pauses deliberately.
- **Performance:** Service scope is cancelled on destroy.
- **Privacy and security:** Service is not exported and profile changes are rechecked.
- **Depends on:** Media3 1.9.0.
- **Recommendation:** Test PiP close.
- **Risk and value:** Medium value, low risk
- **Work:** S
- **How to check:** Lifecycle check on device
- **Files:** `CineVaultPlaybackService.kt`, `MainActivity.kt`, `PlayerEventListener.kt`, `CompletionPolicy.kt`

### FFmpeg audio rescue

- **State:** works by reading
- **What it does:** One bounded switch to FFmpeg audio per film, with state restored.
- **Gaps:** No defect found.
- **Use:** Clear terminal state.
- **Performance:** Not measured.
- **Privacy and security:** No concern found.
- **Depends on:** Jellyfin FFmpeg extension.
- **Recommendation:** no change
- **Risk and value:** Keep
- **Work:** S
- **How to check:** Unsupported-codec sample
- **Files:** `AudioRuntimeRescueController.kt`

### FFmpeg video rescue

- **State:** dead
- **What it does:** Isolated classes and tests.
- **Gaps:** C-14.
- **Use:** None visible.
- **Performance:** None while unused.
- **Depends on:** Native bridge.
- **Recommendation:** Remove or park.
- **Risk and value:** Low value
- **Work:** S
- **How to check:** CI
- **Files:** `playback/rescue/video/`

## D. Casting, TV, glasses research

### Google Cast sender

- **State:** works by reading
- **Gaps:** D-06, D-12, D-14
- **Use:** Clear scopes and status
- **Performance:** Per-chunk checks
- **Privacy and security:** Receiver-bound address, token, expiry, Secret exclusion re-checked live; local HTTP is known R-H3
- **Depends on:** Google Play services
- **Recommendation:** Fix D-06 after a device run
- **Risk and value:** Medium value, low risk
- **Work:** S
- **How to check:** Short clip to natural end, then return
- **Files:** `casting/CastSessionOwner.kt`, `casting/CastMediaServer.kt`

### DLNA to TV

- **State:** partial
- **Gaps:** D-02, D-07, D-08, D-09, D-10
- **Use:** Overlap and vague failure text
- **Performance:** 2 s polling
- **Privacy and security:** Same-host control address, bounded XML, identity check before commands
- **Depends on:** TV behaviour
- **Recommendation:** Harden handover
- **Risk and value:** High value, low risk
- **Work:** M
- **How to check:** Samsung plus one other TV
- **Files:** `network/DlnaForegroundOwner.kt`, `network/DlnaPlaybackSession.kt`

### DLNA media server library

- **State:** partial
- **Gaps:** D-01
- **Use:** Looks empty
- **Performance:** No paging or reply size limit
- **Privacy and security:** Unauthenticated LAN protocol
- **Depends on:** Server
- **Recommendation:** Add folders
- **Risk and value:** High value, medium risk
- **Work:** M
- **How to check:** Fake server test
- **Files:** `network/DlnaNetworkSource.kt`, `network/DlnaXml.kt`

### Browser receiver

- **State:** experimental
- **Gaps:** D-13
- **Use:** Expert-only
- **Performance:** Small
- **Privacy and security:** Strong: TLS, one-time invite, matching code, secure window
- **Depends on:** Certificate and DNS
- **Recommendation:** Move to Advanced
- **Risk and value:** Low value
- **Work:** S
- **How to check:** Walkthrough
- **Files:** `casting/BrowserReceiver.kt`, `BrowserPanel.kt`

### Receiver copy to MP4

- **State:** hidden
- **Gaps:** Disabled by VERIFIED_RECEIVER_COPY=false
- **Performance:** Capped at 128 MB
- **Privacy and security:** Private cache, deleted after use
- **Depends on:** Container tests
- **Recommendation:** no change
- **Risk and value:** Low
- **Work:** S
- **How to check:** Android container tests
- **Files:** `casting/ReceiverRemux.kt`

### TV mode

- **State:** partial
- **Gaps:** D-03, D-04; header comments in TvHomeScreen are out of date
- **Use:** Focus is the main issue
- **Performance:** Shelves and history rebuilt in composition
- **Privacy and security:** None found
- **Depends on:** TV device
- **Recommendation:** Fix focus first
- **Risk and value:** Medium value, low risk
- **Work:** S
- **How to check:** Android TV emulator
- **Files:** `tvmode/TvHomeScreen.kt`, `tvmode/TvFocusableSlot.kt`, `PlayerRemoteKeys.kt`

### Quick Connect sheet

- **State:** works by reading
- **Gaps:** D-13, D-14
- **Use:** Five ways to connect in one scroll; split into This TV and Share with CineVault
- **Performance:** Cast start
- **Privacy and security:** Kids blocked; Secret excluded
- **Recommendation:** Reorder only
- **Risk and value:** Medium
- **Work:** S
- **How to check:** Owner review
- **Files:** `PlayerConnectQuickSheet.kt`

### Glasses identification

- **State:** works by reading
- **Gaps:** D-05, D-11; first presentation display only
- **Use:** One clear question
- **Privacy and security:** Stores vendor and product code locally, not a unit serial
- **Depends on:** Android 12+ for product identity
- **Recommendation:** Add session memory and one identity
- **Risk and value:** High value, low risk
- **Work:** S
- **How to check:** Names and identities per device
- **Files:** `glasses/DisplayChoice.kt`, `glasses/ExternalDisplayState.kt`

## E. Design and use

### Home

- **State:** works by reading
- **What it does:** Hero, tonight pick, continue watching, newest posters. Columns follow window width. Scroll position kept.
- **Gaps:** No headings. Hero changes every 7 s.
- **Use:** Play from Continue: 1 tap. Text 12 sp and up.
- **Performance:** Not reviewed in this lane
- **Privacy and security:** None seen
- **Recommendation:** Stop hero change when motion is reduced (E-15)
- **Risk and value:** low
- **Work:** S
- **How to check:** Layout and semantics test
- **Files:** `HomeScreen.kt`, `HomeTonightGauge.kt`, `HomeContinueWatching.kt`

### First run welcome and onboarding

- **State:** partial
- **What it does:** 3 steps, always skippable, 48 dp buttons, clear permission text.
- **Gaps:** Three source cards open the wrong place (E-03).
- **Use:** Scan: 3 taps plus permission.
- **Performance:** Not reviewed in this lane
- **Privacy and security:** None seen
- **Recommendation:** Fix E-03
- **Risk and value:** high value
- **Work:** S
- **How to check:** Layout and semantics test
- **Files:** `OnboardingScreen.kt`, `HomeFreshInstallWelcome.kt`

### Navigation dock and side rail

- **State:** works by reading
- **What it does:** Home, Library, Settings. Dock in portrait, 84 dp rail in landscape. 48 to 56 dp targets.
- **Gaps:** Selected state is not exposed to TalkBack.
- **Use:** Clear and compact.
- **Performance:** Not reviewed in this lane
- **Privacy and security:** None seen
- **Recommendation:** Add selected semantics
- **Risk and value:** low
- **Work:** S
- **How to check:** Layout and semantics test
- **Files:** `Screens.kt`, `MainActivity.kt`

### Library, pill and panels

- **State:** works by reading
- **What it does:** Seven 48 dp tools, TalkBack names, closes on outside tap except Refresh, visible Clear filters button.
- **Gaps:** Icons have no visible text. Refresh and Scan sound alike.
- **Use:** Filter: 2 taps. Search: 1 tap.
- **Performance:** Not reviewed in this lane
- **Privacy and security:** None seen
- **Recommendation:** Put the panel name under the icon on windows over 600 dp
- **Risk and value:** low
- **Work:** S
- **How to check:** Layout and semantics test
- **Files:** `LocalVideoLibraryScreen.kt`, `LibraryPill.kt`, `LibrarySearchPanel.kt`

### Old Search screen

- **State:** hidden
- **What it does:** Still routed as tab 2 but the dock and rail no longer offer it.
- **Gaps:** No visible entry found.
- **Use:** Duplicate of Library search.
- **Performance:** Not reviewed in this lane
- **Privacy and security:** None seen
- **Recommendation:** Confirm no restore path needs it, then remove
- **Risk and value:** cleanup
- **Work:** S
- **How to check:** Layout and semantics test
- **Files:** `SearchScreen.kt`

### Movie details and film versions

- **State:** works by reading
- **What it does:** Resume, versions with 64 dp rows, genres, cast, collections.
- **Gaps:** 'Directed by' and collection links are bare 13 sp text. Long file path in faint grey. Five buttons scroll sideways.
- **Use:** Play: 1 tap. Resume text is smaller than Play text.
- **Performance:** Not reviewed in this lane
- **Privacy and security:** None seen
- **Recommendation:** Make Resume the largest button; 48 dp links
- **Risk and value:** low
- **Work:** S
- **How to check:** Layout and semantics test
- **Files:** `DetailScreen.kt`, `FilmVersionPanel.kt`

### TV show details

- **State:** works by reading
- **What it does:** Seasons, stills, episode list.
- **Gaps:** Five text sizes under 12 sp.
- **Use:** Play episode: 1 tap.
- **Performance:** Not reviewed in this lane
- **Privacy and security:** None seen
- **Recommendation:** E-04
- **Risk and value:** low
- **Work:** S
- **How to check:** Layout and semantics test
- **Files:** `TvShowDetailScreen.kt`, `TvShowDetailComponents.kt`

### Genre, director, actor, collection, wantlist pages

- **State:** works by reading
- **What it does:** Shared grid, timeline, TV focus slots.
- **Gaps:** Some 11 sp labels.
- **Use:** Consistent.
- **Performance:** Not reviewed in this lane
- **Privacy and security:** None seen
- **Recommendation:** E-04
- **Risk and value:** low
- **Work:** S
- **How to check:** Layout and semantics test
- **Files:** `MediaIntelligenceScreens.kt`, `collections/CollectionPageV2.kt`, `collections/CustomCollectionsScreen.kt`, `collections/WantlistScreen.kt`

### Player controls and gestures

- **State:** works by reading
- **What it does:** 6 left pills, 7 to 8 right pills, transport, seek bar. Brightness, volume, skip, zoom, edge swipe.
- **Gaps:** Controls leave during use (E-14). About 20 targets at once. Landscape pills are 32 dp high with 6 dp gaps.
- **Use:** Controls 1 tap, then any window 1 tap.
- **Performance:** Not reviewed in this lane
- **Privacy and security:** None seen
- **Recommendation:** E-04 to E-07, E-12, E-14
- **Risk and value:** high value
- **Work:** M
- **How to check:** Layout and semantics test
- **Files:** `PlayerMainControlsChrome.kt`, `PlayerTopIconCluster.kt`, `PlayerLeftPills.kt`, `PlayerGestureModifiers.kt`

### Seek bar and preview

- **State:** partial
- **What it does:** Preview, fine scrub, intro and credits marks.
- **Gaps:** No accessibility (E-09). Hint is 8 sp.
- **Use:** Drag to scrub, slide up for fine.
- **Performance:** Not reviewed in this lane
- **Privacy and security:** None seen
- **Recommendation:** E-09
- **Risk and value:** medium
- **Work:** S
- **How to check:** Layout and semantics test
- **Files:** `PlayerSeekVisuals.kt`, `PlayerSeekDock.kt`

### Speed, Sleep, Lock

- **State:** works by reading
- **What it does:** Right rail windows with 48 dp rows and a selected mark.
- **Gaps:** Sideways phone shows two rows at a time.
- **Use:** 2 taps.
- **Performance:** Not reviewed in this lane
- **Privacy and security:** None seen
- **Recommendation:** E-02
- **Risk and value:** low
- **Work:** S
- **How to check:** Layout and semantics test
- **Files:** `PlayerSpeedAndSleepMenus.kt`, `PlayerControlsLockLayer.kt`

### Picture Studio and StereoVision page

- **State:** works by reading
- **What it does:** Eight icon tabs, comparison, per control reset. Accepted design.
- **Gaps:** On the Pad in landscape the tab list needs 499 dp and has about 424, so Lab starts off screen without a cue.
- **Use:** Look change: 3 taps.
- **Performance:** Not reviewed in this lane
- **Privacy and security:** None seen
- **Recommendation:** Keep design. Fix height rule and text size (E-02, E-04)
- **Risk and value:** high value
- **Work:** S
- **How to check:** Layout and semantics test
- **Files:** `picture/PicturePanel.kt`, `picture/PictureReference.kt`

### Audio Studio

- **State:** works by reading
- **What it does:** Master switch, EQ, presets, loudness, scenes.
- **Gaps:** 11 texts under 12 sp; EQ sliders 28 dp high.
- **Use:** Long single scroll.
- **Performance:** Not reviewed in this lane
- **Privacy and security:** None seen
- **Recommendation:** E-04, E-13
- **Risk and value:** low
- **Work:** S
- **How to check:** Layout and semantics test
- **Files:** `audiofx/AudioFxDashboard.kt`

### Audio Output

- **State:** works by reading
- **What it does:** States requested and observed route separately. 56 dp rows. Accepted.
- **Gaps:** Names join status, type and device in one line.
- **Use:** 2 taps.
- **Performance:** Not reviewed in this lane
- **Privacy and security:** None seen
- **Recommendation:** no change
- **Risk and value:** low
- **Work:** S
- **How to check:** Layout and semantics test
- **Files:** `glasses/audio/OutputPanel.kt`

### Sub Deck and subtitle tools

- **State:** works by reading
- **What it does:** Six tabs, short-screen rule, drag with ghosting, named tab icons.
- **Gaps:** Many 9 to 11 sp texts in older panels.
- **Use:** Sync change: 2 taps.
- **Performance:** Not reviewed in this lane
- **Privacy and security:** None seen
- **Recommendation:** E-04; use its height rule elsewhere
- **Risk and value:** low
- **Work:** S
- **How to check:** Layout and semantics test
- **Files:** `subtitles/QuickHud.kt`, `subtitles/Subtitlesearchsheet.kt`, `subtitles/SubtitleWebFallback.kt`

### Quick Connect window

- **State:** works by reading
- **What it does:** Nearby, Cast, DLNA, browser, sharing.
- **Gaps:** 36 texts under 12 sp. Media Servers looks like a button but does nothing here. Long scroll.
- **Use:** Find device: 2 taps then scroll.
- **Performance:** Not reviewed in this lane
- **Privacy and security:** Approval code flow shown clearly
- **Recommendation:** Show one line per type and expand on tap
- **Risk and value:** medium
- **Work:** M
- **How to check:** Layout and semantics test
- **Files:** `PlayerConnectQuickSheet.kt`

### Capture Studio, Gallery, History, Settings

- **State:** partial
- **What it does:** Fixed tiles, live state in the tile, honest status.
- **Gaps:** Third tile lost on phones (E-10). Help is one long paragraph.
- **Use:** Screenshot: 2 to 3 taps.
- **Performance:** Not reviewed in this lane
- **Privacy and security:** None seen
- **Recommendation:** E-10
- **Risk and value:** medium
- **Work:** S
- **How to check:** Layout and semantics test
- **Files:** `glasses/capture/CapturePanel.kt`

### Test Lab

- **State:** experimental
- **What it does:** Six presets, explicit consent, human review, export.
- **Gaps:** Raw step names such as picture.rebuild. Consent is a text button that changes wording, not a switch.
- **Use:** About 8 to 12 taps per run.
- **Performance:** Not reviewed in this lane
- **Privacy and security:** Consent before media enters the ZIP
- **Recommendation:** Three stages: Choose, Run, Review. Real switches for consent
- **Risk and value:** medium
- **Work:** M
- **How to check:** Layout and semantics test
- **Files:** `glasses/capture/TestLab.kt`

### Playback info, report, matrix

- **State:** works by reading
- **What it does:** Live decoder facts and copyable report.
- **Gaps:** Text 8 to 10 sp.
- **Use:** HW pill then 2 more taps.
- **Performance:** Not reviewed in this lane
- **Privacy and security:** None seen
- **Recommendation:** E-04, link from errors (E-11)
- **Risk and value:** low
- **Work:** S
- **How to check:** Layout and semantics test
- **Files:** `PlaybackInfoPanel.kt`, `PlaybackCompatibilityReportPanel.kt`, `PlaybackCompatibilityMatrixPanel.kt`

### Cinema Void pad

- **State:** works by reading
- **What it does:** Six rail pills of 52 dp with status, one panel at a time, 15 to 17 sp. Accepted.
- **Gaps:** Header overlap on phones. Layout names are jargon.
- **Use:** 3D layout: 2 taps once found.
- **Performance:** Not reviewed in this lane
- **Privacy and security:** None seen
- **Recommendation:** E-01, E-10 only
- **Risk and value:** high value
- **Work:** M
- **How to check:** Layout and semantics test
- **Files:** `glasses/AppCinemaVoidPad.kt`, `glasses/PlatinumPad.kt`, `glasses/CinemaVoidHeader.kt`

### Glasses view, Halo and notices

- **State:** works by reading
- **What it does:** Real player drawn once per eye; notices for blocked 3D stay until solved.
- **Gaps:** Uses 9 sp compact pills per eye. Question uses the 1.3 s pill.
- **Use:** Same as tablet.
- **Performance:** Not reviewed in this lane
- **Privacy and security:** None seen
- **Recommendation:** E-01, E-04
- **Risk and value:** high value
- **Work:** M
- **How to check:** Needs the glasses
- **Files:** `glasses/display/ExternalPlayerHud.kt`, `glasses/display/ExternalEyeLayers.kt`

### Calibration, intro, gesture lesson

- **State:** works by reading
- **What it does:** Closes by itself, can be replayed in Settings.
- **Gaps:** Not judged in the glasses.
- **Use:** Short.
- **Performance:** Not reviewed in this lane
- **Privacy and security:** None seen
- **Recommendation:** no change
- **Risk and value:** low
- **Work:** S
- **How to check:** Layout and semantics test
- **Files:** `glasses/calibration/GlassesCalibrationPrompt.kt`, `glasses/tutorial/GlassesFirstRunTutorial.kt`, `glasses/tutorial/GlassesGestureTutorialScreen.kt`

### Profiles, PIN, Kids

- **State:** works by reading
- **What it does:** Large avatars, 68 dp keys, recovery code, clear Kids lock page.
- **Gaps:** Wrong PIN has no words (E-09). The Kids lock page uses a default button, not the app style.
- **Use:** Unlock: PIN plus one tap.
- **Performance:** Not reviewed in this lane
- **Privacy and security:** None seen
- **Recommendation:** E-09
- **Risk and value:** medium
- **Work:** S
- **How to check:** Layout and semantics test
- **Files:** `profiles/ProfileGate.kt`, `profiles/ui/PinScreens.kt`, `profiles/ui/ProfilesPage.kt`, `profiles/KidsLockedScreen.kt`

### Settings

- **State:** works by reading
- **What it does:** Two panes from 840 dp, 12 sp and up, plain words.
- **Gaps:** Phone view is one very long scroll of 14 cards without jump or search. Voice readout is mostly diagnostics.
- **Use:** Any setting: 1 tap and a long scroll on phone.
- **Performance:** Not reviewed in this lane
- **Privacy and security:** None seen
- **Recommendation:** Use the five tablet groups as chips on phone
- **Risk and value:** medium
- **Work:** M
- **How to check:** Layout and semantics test
- **Files:** `SettingsScreen.kt`, `SettingsVisualComponents.kt`

### Tutorial hub and guides

- **State:** works by reading
- **What it does:** Short step lists and Try it links.
- **Gaps:** TV guide promises 'next' key; the key skips 30 s forward instead (PlayerRemoteKeys.kt:36).
- **Use:** Clear.
- **Performance:** Not reviewed in this lane
- **Privacy and security:** None seen
- **Recommendation:** Correct the TV sentence or the key
- **Risk and value:** low
- **Work:** S
- **How to check:** Layout and semantics test
- **Files:** `TutorialHubScreen.kt`, `TutorialGuides.kt`

### Network Hub, share, remote library

- **State:** works by reading
- **What it does:** Countdown and matching code, white focus ring, good empty text.
- **Gaps:** Endless radar and heartbeat motion.
- **Use:** Connect: 3 taps plus approval.
- **Performance:** Not reviewed in this lane
- **Privacy and security:** None seen
- **Recommendation:** E-15 pattern
- **Risk and value:** low
- **Work:** S
- **How to check:** Layout and semantics test
- **Files:** `network/NetworkHubScreen.kt`, `network/ShareLibraryScreen.kt`, `network/RemoteLibraryScreen.kt`

### Metadata Studio and Fix Match

- **State:** works by reading
- **What it does:** Opened from details; overview first.
- **Gaps:** Seven small texts.
- **Use:** Fix match: 3 to 4 taps.
- **Performance:** Not reviewed in this lane
- **Privacy and security:** None seen
- **Recommendation:** E-04
- **Risk and value:** low
- **Work:** S
- **How to check:** Layout and semantics test
- **Files:** `metadata/artworkstudio/ArtworkStudioDialog.kt`, `metadata/Rematchdialog.kt`

### Backup and sync, SMB, stream dialogs

- **State:** works by reading
- **What it does:** Plain explanations and TV focus start.
- **Gaps:** Not read line by line.
- **Use:** Short.
- **Performance:** Not reviewed in this lane
- **Privacy and security:** None seen
- **Recommendation:** no change
- **Risk and value:** low
- **Work:** S
- **How to check:** Layout and semantics test
- **Files:** `sync/SyncPage.kt`, `smb/SmbShareDialog.kt`, `StreamUrlDialog.kt`

### Error and empty states

- **State:** partial
- **What it does:** Specific wording for most errors, empty text per category.
- **Gaps:** Generic buttons (E-11). Banner Retry and 18 dp Close sit 10 dp apart.
- **Use:** Retry: 1 tap.
- **Performance:** Not reviewed in this lane
- **Privacy and security:** None seen
- **Recommendation:** E-11
- **Risk and value:** medium
- **Work:** M
- **How to check:** Layout and semantics test
- **Files:** `LocalLibraryStateComponents.kt`, `PlayerPlaybackStatusOverlays.kt`, `PlaybackErrorFormatting.kt`

### TV Home

- **State:** partial
- **What it does:** Starts focused, 48/40 dp margins, 150 dp posters, scale and ring.
- **Gaps:** Posters have no click semantics. Empty text tells the user to scan from a phone although Browse Network Library is beside it.
- **Use:** Play: 1 press from Continue.
- **Performance:** Not reviewed in this lane
- **Privacy and security:** None seen
- **Recommendation:** Fix text; add clickable semantics
- **Risk and value:** medium
- **Work:** S
- **How to check:** TV emulator
- **Files:** `tvmode/TvHomeScreen.kt`

### Home screen widgets

- **State:** works by reading
- **What it does:** Two sizes, resume list.
- **Gaps:** One 11 sp text; two 30 dp buttons.
- **Use:** 1 tap to resume.
- **Performance:** Not reviewed in this lane
- **Privacy and security:** None seen
- **Recommendation:** 48 dp buttons
- **Risk and value:** low
- **Work:** S
- **How to check:** Layout and semantics test
- **Files:** `widget/ContinueWatchingWidgetProvider.kt`

### Unused player UI

- **State:** dead
- **What it does:** SpeedMenuPopup, SleepMenuPopup, SubtitleStudioSheet and its dual tab, ZoomRail, Hint, PadBattery, SubtitleGenerationMenu.
- **Gaps:** No call found by text search in app or tests.
- **Use:** Adds small text to E-04's count.
- **Performance:** Not reviewed in this lane
- **Privacy and security:** None seen
- **Recommendation:** Remove after an impact check (owner wants dead code gone)
- **Risk and value:** cleanup
- **Work:** S
- **How to check:** Full build and tests
- **Files:** `PlayerPopupMenus.kt`, `subtitles/SubtitleStudioSheet.kt`, `glasses/PlatinumPad.kt`, `SubtitleGenerationMenu.kt`

## F. Structure, privacy, network

### Player ownership and root navigation

- **State:** works by reading
- **What it does:** True
- **Gaps:** One very large function; process-wide holders bridge Activity and Compose.
- **Use:** Back stack is real and glasses only submit requests to the host.
- **Performance:** Secret list is re-read on root recomposition; cached prefs limit the cost.
- **Privacy and security:** Widget and voice look up films in the filtered list.
- **Depends on:** Media3
- **Recommendation:** Keep the single player. Extract last.
- **Risk and value:** High risk, medium value
- **Work:** L
- **How to check:** Repeat passed b18 checks
- **Files:** `MainActivity.kt`, `VideoPlayerScreen.kt`, `PlayerRuntimeFactory.kt`

### Profiles and Kids gate

- **State:** partial
- **Gaps:** Findings are in the private annex.
- **Work:** S
- **Files:** `profiles/`

### Secret and restricted films

- **State:** partial
- **Gaps:** Findings are in the private annex.
- **Work:** M
- **Files:** `library/SecretVideoPrefs.kt`, `library/RestrictedFolderStore.kt`

### Encrypted backup file

- **State:** works by reading
- **Gaps:** Findings are in the private annex.
- **Work:** S
- **Files:** `sync/SyncModel.kt`, `sync/SyncEngine.kt`

### Folder and NAS sync

- **State:** partial
- **Gaps:** Findings are in the private annex.
- **Work:** S
- **Files:** `sync/FolderSync.kt`

### Wi-Fi pairing

- **State:** partial
- **Gaps:** Findings are in the private annex.
- **Work:** S
- **Files:** `sync/WifiPairing.kt`

### Nearby sharing

- **State:** partial
- **Gaps:** Findings are in the private annex.
- **Work:** S
- **Files:** `network/CineVaultDirectServer.kt`, `network/CineVaultNearbyRuntime.kt`

### Network sources

- **State:** partial
- **What it does:** True
- **Gaps:** F-06. SFTP and web folders list only the top folder.
- **Use:** Add flow is clear; failure appears only at play.
- **Performance:** Whole response bodies are read without a limit.
- **Privacy and security:** Logins encrypted; SFTP pins the host key; SMB refuses SMB1 and requires signing; XML uses a pull parser that does not fetch external entities.
- **Depends on:** jcifs-ng 2.1.10, sshj 0.40.0
- **Recommendation:** Wire playback per source.
- **Risk and value:** High value, medium risk
- **Work:** M
- **How to check:** Test server with login
- **Files:** `network/`, `smb/`

### Manifest and exported parts

- **State:** works by reading
- **What it does:** True
- **Gaps:** Cleartext HTTP is allowed app-wide, needed for local devices.
- **Use:** Open with and Share to work.
- **Performance:** No concern found.
- **Privacy and security:** Only MainActivity and the widget receiver are exported. Opened files are ignored in Kids. File provider is limited to two folders.
- **Recommendation:** no change
- **Risk and value:** Low
- **Work:** S
- **How to check:** Lint
- **Files:** `app/src/main/AndroidManifest.xml`

### Diagnostics

- **State:** works by reading
- **What it does:** True
- **Gaps:** None confirmed.
- **Use:** View, copy, export and delete exist.
- **Performance:** No concern found.
- **Privacy and security:** Crash log drops messages and thread names; session log is kept out of backup.
- **Recommendation:** no change
- **Risk and value:** Low
- **Work:** S
- **Files:** `glasses/GlassesTrace.kt`, `MainActivitySupport.kt`

### Build and release safety

- **State:** partial
- **What it does:** True
- **Gaps:** F-07. Supply-chain pinning can be tightened.
- **Use:** not applicable
- **Performance:** not applicable
- **Privacy and security:** Wrapper and native libraries have checksums; signer certificate is verified; production runs only on main.
- **Depends on:** GitHub Actions
- **Recommendation:** F-07. Supply-chain pinning can be tightened.
- **Risk and value:** High value, low risk
- **Work:** S
- **How to check:** Workflow dry run
- **Files:** `.github/workflows/`, `scripts/`, `gradle/verification-metadata.xml`

### Release shrinking rules

- **State:** works by reading
- **What it does:** True
- **Gaps:** All Gson model types found in code have a keep rule.
- **Use:** not applicable
- **Performance:** Whole jcifs, Tink and ML Kit are kept, which costs size.
- **Depends on:** R8
- **Recommendation:** no change
- **Risk and value:** Low
- **Work:** S
- **How to check:** Existing dex check
- **Files:** `app/proguard-rules.pro`

### Possibly unused code

- **State:** dead
- **What it does:** True
- **Gaps:** Names appear in no other production file. The first three are still used by tests; remux is a known gated prototype.
- **Recommendation:** Remove the two brightness helpers after an owner check; decide on the rest.
- **Risk and value:** Low
- **Work:** S
- **How to check:** Compile and tests
- **Files:** `casting/CastHandoverPolicy.kt`, `glasses/stereo/StereoPlaybackSession.kt`, `casting/ReceiverRemux.kt`, `PlayerDefaultWindowBrightness.kt`, `PlayerGlassesConnectedBrightness.kt`

## G. Library and subtitles

### Library scan

- **State:** works by reading
- **What it does:** Device, SMB and chosen folders; excluded folders.
- **Gaps:** G-05. Videos under 10 minutes, under 50 MB, or with no duration in Android's index are skipped silently, which can hide short donghua episodes. Excluding 'Movies' also excludes 'Movies2' (prefix test).
- **Use:** No count of skipped files.
- **Performance:** G-04. Each scan also deletes all saved thumbnails first.
- **Privacy and security:** Local only.
- **Depends on:** MediaStore, jcifs-ng
- **Recommendation:** Show 'N short or unreadable videos skipped' with an include switch; compare folder names with a trailing slash.
- **Risk and value:** High value, low risk
- **Work:** M
- **How to check:** JVM tests plus a folder with 8-minute episodes
- **Files:** `library/VideoScanner.kt`, `LocalLibraryScanController.kt`, `smb/SmbVideoScanner.kt`

### Episode and film name parsing

- **State:** partial
- **What it does:** SxxEyy, 2x05, EP48, Chinese digits, fan-sub dash, 4-digit episodes.
- **Gaps:** G-02, G-06. 'Soul Land - 05.mkv' without tags stays a film on purpose. 'DDP5.1x264' without a dot reads as episode 264. Chinese-numeral seasons are kept in the title.
- **Use:** Wrong grouping looks like a missing show.
- **Performance:** Regexes are rebuilt per call; small cost.
- **Recommendation:** Fix G-02 and G-06, then build a table of 200 real names as the regression test.
- **Risk and value:** High value, medium risk
- **Work:** M
- **How to check:** JVM table test
- **Files:** `library/TvDetector.kt`, `metadata/FilenameCleaner.kt`, `library/FilmNames.kt`

### Fix Match and match checker

- **State:** works by reading
- **What it does:** Own table, survives refresh, clear and update; migration 3 to 4 present.
- **Gaps:** G-12. Nearest-name film result is accepted even with no resemblance; the checker flags it later.
- **Use:** Film search by hand hides network errors as 'no results'.
- **Performance:** Fine
- **Privacy and security:** Titles are sent to TMDB/OMDb only when metadata is on.
- **Depends on:** TMDB, OMDb
- **Recommendation:** Fix G-12.
- **Risk and value:** High value, low risk
- **Work:** S
- **How to check:** JVM
- **Files:** `metadata/ManualMatches.kt`, `metadata/MatchRepair.kt`, `metadata/RematchViewModel.kt`

### Artwork Studio state

- **State:** works by reading
- **What it does:** Separate report per provider; last 8 choices restorable; local artwork kept out of backup.
- **Gaps:** Files imported from the device are kept one version only, so 'restore' works for online images but not older imported ones. TV matches save a small (w342) poster.
- **Use:** Good diagnostics.
- **Performance:** Fine
- **Privacy and security:** Good
- **Depends on:** TMDB, Fanart.tv
- **Recommendation:** Save w780 posters for TV matches. Otherwise no change.
- **Risk and value:** Low
- **Work:** S
- **How to check:** Keyed build
- **Files:** `metadata/artworkstudio/ArtworkStudioRepository.kt`, `metadata/artworkstudio/ArtworkStudioDialog.kt`, `metadata/ArtworkHistory.kt`

### Duplicates and versions

- **State:** works by reading
- **What it does:** Folds only the same film; nothing deleted without confirmation.
- **Gaps:** Size groups compare to the smallest file only, so an unrelated file between two copies can split them.
- **Use:** Clear wording.
- **Performance:** Reads every file's size on the main thread when the list changes (G-04).
- **Recommendation:** Move to background with G-04.
- **Risk and value:** Medium value, low risk
- **Work:** S
- **How to check:** JVM
- **Files:** `library/Duplicatedetector.kt`, `library/FilmNames.kt`, `LibraryDuplicates.kt`

### Resume, completion, history, favourites

- **State:** works by reading
- **What it does:** Saved every 5 s and on exit; completion only on a true end; per profile.
- **Gaps:** G-03, G-13. Leaving during credits keeps the film in Continue Watching (deliberate). TV home lists finished titles as Continue Watching. Favourites are cleared then re-inserted in two steps.
- **Use:** No 'mark watched' action found in the files read.
- **Performance:** Three small main-thread writes every 5 s, also while paused.
- **Privacy and security:** Good
- **Depends on:** Room
- **Recommendation:** Add a 'Mark as watched' action, keep the no-guessing rule, and wrap favourites in one transaction.
- **Risk and value:** High value, low risk
- **Work:** S
- **How to check:** JVM
- **Files:** `library/PlaybackMemory.kt`, `CompletionPolicy.kt`, `WatchHistoryHelper.kt`, `library/FavoriteHelper.kt`

### Databases and updates

- **State:** works by reading
- **What it does:** Ten or more small Room databases. No destructive fallback anywhere, so an update cannot silently wipe data. Explicit migrations to v4.
- **Gaps:** Schemas are mostly not exported, so migrations cannot be tested automatically. Four databases allow main-thread use. Rows for vanished files are never pruned.
- **Performance:** G-04
- **Privacy and security:** Backup excludes secrets, models and captures. Android's own backup size limit was not assessed.
- **Depends on:** Room
- **Recommendation:** Export schemas and add migration tests before the next change.
- **Risk and value:** Medium value, low risk
- **Work:** S
- **How to check:** Room migration test
- **Files:** `CachedVideoMetadataDatabase.kt`, `library/LibraryCacheDatabase.kt`

### Smart Segments and scene detection

- **State:** works by reading
- **What it does:** Community times cached 7 days; guesses are labelled with evidence and confidence.
- **Gaps:** Times are stored per title, not per cut, so an extended version reuses theatrical times. Empty answers are not cached. G-02 sends the wrong season. The 'userCorrected' field is never set.
- **Use:** Honest wording of guesses.
- **Performance:** The full audio track is read once per film; result cached.
- **Privacy and security:** Anonymous lookup sends the IMDb id.
- **Depends on:** IntroDB, TMDB
- **Recommendation:** Store the runtime with the times and ignore them when it differs by more than about 2%.
- **Risk and value:** Medium value, low risk
- **Work:** S
- **How to check:** JVM; device check for real scenes
- **Files:** `segments/SmartSegments.kt`, `segments/SceneDetector.kt`, `segments/FilmLoudnessScanner.kt`

### Subtitle search and import

- **State:** works by reading
- **What it does:** File hash, two providers, size-limited and validated imports, clear per-provider messages.
- **Gaps:** G-11, G-15. Archives with more than 20 files are refused, which blocks season packs. Auto-loaded SubDL files are labelled OpenSubtitles.
- **Use:** Good error wording.
- **Performance:** Fine
- **Privacy and security:** Imports treated as untrusted; no path traversal because names are regenerated.
- **Depends on:** OpenSubtitles, SubDL
- **Recommendation:** Raise the entry limit (keep the size limit) and pick the matching episode.
- **Risk and value:** High value, low risk
- **Work:** S
- **How to check:** JVM
- **Files:** `subtitles/OpenSubtitlesClient.kt`, `subtitles/Subdlclient.kt`, `subtitles/SubtitleImportEngine.kt`

### Auto-Sync, drift and dual subtitles

- **State:** partial
- **What it does:** Three-window speech match with a confidence gate; dual prefers exact hash, then AI.
- **Gaps:** G-08, G-09, G-10. SMB not supported. Cleaning, sync and dual work on SRT only.
- **Use:** Good fallback advice.
- **Performance:** About 19 MB per 5-minute window by design.
- **Privacy and security:** On device
- **Depends on:** sherpa-onnx, Silero
- **Recommendation:** Fix G-08 first; it is small.
- **Risk and value:** High value
- **Work:** M
- **How to check:** JVM plus one real file
- **Files:** `subtitles/AutoSyncEngine.kt`, `subtitles/SubtitleSyncToolsCoordinator.kt`, `subtitles/SubtitleDualMerge.kt`

### AI translation and Whisper

- **State:** works by reading
- **What it does:** On device; models checked by SHA-256, space checked, atomic install, pause-free cancel.
- **Gaps:** G-07, G-10. Work is tied to the player screen: leaving loses all progress. One failed line fails the whole translation. Downloads restart from zero.
- **Use:** No partial result.
- **Performance:** CPU heavy; not measured.
- **Privacy and security:** Audio stays on the device.
- **Depends on:** ML Kit, sherpa-onnx, Hugging Face hosting
- **Recommendation:** Save progress after each piece so it can resume.
- **Risk and value:** High value, medium risk
- **Work:** M
- **How to check:** Device run for heat and time
- **Files:** `subtitles/SubtitleTranslationEngine.kt`, `subtitles/SubtitleGenerationEngine.kt`, `subtitles/WhisperModelManager.kt`

### Media info and collections

- **State:** works by reading
- **What it does:** Re-reads only changed files, yields to playback, keeps hidden files out.
- **Gaps:** Hand-made collections use paths (G-13).
- **Use:** Good
- **Performance:** Good
- **Privacy and security:** Hidden files are purged from the store.
- **Depends on:** TMDB
- **Recommendation:** no change apart from G-13
- **Risk and value:** Low risk
- **Work:** S
- **How to check:** JVM
- **Files:** `mediainfo/MediaInfoStore.kt`, `collections/CollectionRepository.kt`, `collections/CustomCollections.kt`

## Not audited

- **A:** Any device behaviour: picture, heat, speed, comfort. no device
- **A:** StereoVision image benchmarks were read, not re-run. need a browser renderer and heavy encoding on a shared machine
- **A:** GPU shader output on Adreno or Mali. no device
- **A:** Glasses window and display lifecycle beyond the picture hand-off. other lane
- **B:** glasses/capture and glasses/audio. Other lanes
- **B:** Halo drag, keyboard, tutorial and calibration internals. Only the main pointer path was read in full
- **B:** StereoVision rebuild shader and tier logic. Only its hooks into the glasses path were read
- **B:** Runtime, heat, frame rate, optics. No device or trace from b18
- **B:** Media3 and Android framework source. Not opened; framework behaviour is from general knowledge
- **C:** Any runtime, audible, thermal or encoder behaviour. No device.
- **C:** The owner's 180 s failure itself. No trace, History row or status text was supplied.
- **C:** playback/seekindex internals. Only listed and sized. Time went to capture.
- **C:** AudioSceneAnalyzer, Night City visuals, Gallery UI. Not read in depth.
- **C:** Receiver, cast and network sharing locks. Outside this lane.
- **D:** RayNeo XR app licence inside the app and the compatibility list. App not downloaded; web budget spent
- **D:** VITURE, XREAL and Rokid SDK licence texts and function signatures. Not on the pages read; SDKs not downloaded
- **D:** Rokid official developer site. Two searches surfaced no official SDK page; absence is not proven
- **D:** Android platform reference pages. Statements rest on existing repository citations and general knowledge
- **D:** Nearby CineVault sharing internals, SMB, WebDAV, Jellyfin, Emby. Outside this lane
- **D:** Any runtime behaviour. No device
- **E:** Anything on a device. No device. Focus order, TalkBack speech, comfort and real legibility are unproven
- **E:** July 2026 screenshots. Before the redesign, so not used as evidence
- **E:** Sync, SMB, Trakt, calibration, collection pages line by line. Scanned for sizes, labels and entry points only
- **E:** Right-to-left and translated layouts. Almost all text is fixed English in code; only noted
- **E:** Vivo X300 Pro exact dp size. Not in the source. 392 x 852 dp is an assumption
- **F:** Runtime behaviour, real backup and restore, real servers. No device or server available.
- **F:** Known CVEs in dependency versions. Web budget was one call.
- **F:** Cast, DLNA and browser receiver flows in depth. Read only for server limits and privacy checks.
- **F:** Trakt token handling in depth. Read in part: storage, erase and privacy guards.
- **F:** GitHub branch protection, environment rules and secrets. Not visible in the source.
- **F:** GPL compatibility conclusion. Needs legal advice.
- **G:** Running the app, provider results, speed, heat. No device, no provider keys, no Gradle in this lane
- **G:** SceneDetector maths, CollectionPageV2/Wantlist UI, Subtitle Studio visual layout, web fallback browser. Skimmed or not opened; logic entry points were prioritised
- **G:** Half-SBS and recording issues. Outside this lane
- **G:** Rows marked 'works by reading'. Means the code path is complete on reading, not that it was run
