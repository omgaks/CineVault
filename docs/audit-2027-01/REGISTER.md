# Findings register

> Research only. Source: signed b18, `3fd155e80a4a69679b7b7417e63c3a3c0bc433be`. Paths are under `app/src/main/java/com/sole/cinevault/` unless they start elsewhere. No device was used.

103 findings were reported. Four pairs describe the same issue, so **99 remain**: 2 P0, 19 P1, 61 P2, 17 P3. 8 concern privacy or security. This repository is public, so only their ID, level and area appear here. The owner has the details.

**Levels:** P0 data loss or serious privacy risk. P1 a main feature goes wrong in realistic use. P2 limited fault or strong friction. P3 minor. **Effort:** S hours, M days, L longer. *Hypothesis* means not proven.

## Overview

| ID | Level | Area | Finding | Kind | Effort | Checked by lead |
|---|---|---|---|---|---|---|
| F-01 | P0 | Structure, privacy, network | *Details withheld: privacy or security* | withheld | S | Yes |
| F-02 | P0 | Structure, privacy, network | *Details withheld: privacy or security* | withheld | S | Yes |
| C-01 | P1 | Sound and recording | A single playback interruption throws away the whole recording | confirmed defect | M | Yes |
| C-02 | P1 | Sound and recording | Heat, low storage and backgrounding discard the clip and report the wrong cause | confirmed defect | M | Yes |
| C-03 | P1 | Sound and recording | 180 s mode is an off-by-default setting, and the 90 s stop is silent | UX | S | Yes |
| C-05 | P1 | Sound and recording | Nothing stops playback when headphones are removed | confirmed defect | S | Yes |
| D-01 | P1 | Casting, TV, glasses research | DLNA media server library only reads the top level | confirmed defect | M | Yes |
| E-01 | P1 | Design and use | The only 3D layout question lasts 1.3 seconds and is never asked again | confirmed defect | M | Yes |
| E-02 | P1 | Design and use | On a phone held sideways the Picture window leaves about 47 dp for its controls | confirmed defect | S | Yes |
| E-03 | P1 | Design and use | Three first-run choices do not do what they say | confirmed defect | S | Yes |
| F-03 | P1 | Structure, privacy, network | *Details withheld: privacy or security* | withheld | S | Yes |
| F-04 | P1 | Structure, privacy, network | *Details withheld: privacy or security* | withheld | S | Yes |
| F-05 | P1 | Structure, privacy, network | Sync copies matches, artwork and progress between different shows that share a file name | confirmed defect | M | Yes |
| F-06 | P1 | Structure, privacy, network | SFTP films, and WebDAV or web folders with a login, are listed but cannot play | confirmed defect | M | Yes |
| F-07 | P1 | Structure, privacy, network | The signed-release check still expects version 2.0, so production and private-device builds will stop | confirmed defect | S | Yes |
| F-08 | P1 | Structure, privacy, network | *Details withheld: privacy or security* | withheld | S | Yes |
| G-01 | P1 | Library and subtitles | Next episode jumps from E10 to E100 in shows with 100+ episodes | confirmed defect | S | Yes |
| G-02 | P1 | Library and subtitles | Common anime file names lose their season or keep the release-group tag | confirmed defect | M | Yes |
| G-03 | P1 | Library and subtitles | Home 'Continue Watching' is in library order, not most recent | confirmed defect | S | Yes |
| A-09 | P1 | Picture | Half SBS confirmed film failed: ranked explanations | hypothesis | S | No |
| C-04 | P1 | Sound and recording | Long recordings have a fixed sync allowance that does not grow with time | hypothesis | M | No |
| A-01 | P2 | Picture | A saved "whole series" or "this film" choice is ignored when a title reopens with Picture on | confirmed defect | S | Yes |
| A-02 | P2 | Picture | Auto calls animation "Film" when metadata is not in English | confirmed defect | M | Yes |
| A-03 | P2 | Picture | Picture pauses itself after 150 lost frames in a film, however long the film is | confirmed defect | S | Yes |
| A-04 | P2 | Picture | Picture stays idle after the device cools, if the film was opened hot | confirmed defect | S | No |
| A-05 | P2 | Picture | Turning Picture off discards hand-made tuning and the saved kind of film | confirmed defect | M | No |
| A-06 | P2 | Picture | Reset leaves the shared film or series choice behind | confirmed defect | S | No |
| A-08 | P2 | Picture | The five 3D looks cannot run on standard Full SBS (3840 × 1080) | gap | S | Yes |
| A-10 | P2 | Picture | Under load the app weakens the look but does not reduce GPU work | design debt | M | No |
| A-13 | P2 | Picture | The quality evidence is honest but narrow | gap | M | No |
| A-14 | P2 | Picture | The speed limit checks the rebuild alone, not rebuild plus PRISM | gap | M | No |
| B-01 | P2 | Glasses | A 2D film is treated as a 3D film after the glasses are switched from 3D to 2D | confirmed defect | S | No |
| B-02 | P2 | Glasses | Global '3D Off' silently overrides a confirmed Half-SBS choice | confirmed defect | S | Yes |
| B-03 | P2 | Glasses | Eye Swap on a network film reverses the eyes of other films | confirmed defect | S | Yes |
| B-04 | P2 | Glasses | Two taps on the 'Display' pill save automatic 3D detection as off, and the film notice then misleads | UX | S | No |
| B-05 | P2 | Glasses | 'Fill' and 'Original' use the wrong screen shape when glasses are in 2D | confirmed defect | S | No |
| B-06 | P2 | Glasses | Side-by-side video wider than 4096 px stays black with sound and no message | confirmed defect | S | No |
| B-10 | P2 | Glasses | No way to watch a 3D film as ordinary 2D from one eye | gap | M | No |
| C-06 | P2 | Sound and recording | Test Lab never makes a 180 s recording and labels real capture failures BLOCKED | confirmed defect | S | Yes |
| C-07 | P2 | Sound and recording | Connecting-output presets run every time a film opens and overwrite that film's saved sound | confirmed defect | S | No |
| C-08 | P2 | Sound and recording | Auto LUFS reads surround films about 8 dB too quiet, and may measure the wrong track | confirmed defect | M | No |
| C-09 | P2 | Sound and recording | Storage checks do not cover finishing the file | confirmed defect | S | No |
| C-10 | P2 | Sound and recording | Errors can blame the wrong part, and the diagnostic copy excludes the largest long clips | confirmed defect | S | No |
| D-02 | P2 | Casting, TV, glasses research | DLNA resume fails if the TV has not reported a length yet | confirmed defect | S | No |
| D-04 | P2 | Casting, TV, glasses research | TV Home sends focus back to the first poster | confirmed defect | S | No |
| D-05 | P2 | Casting, TV, glasses research | Unknown displays are asked about again after each 2D/3D switch | confirmed defect | S | No |
| E-04 | P2 | Design and use | 251 text sizes are below the 12 sp minimum | design debt | M | No |
| E-05 | P2 | Design and use | Xiaomi Pad 7 in landscape is treated as a small phone | confirmed defect | M | Yes |
| E-06 | P2 | Design and use | A StereoVision pill is shown on every film, on every device | UX | S | No |
| E-07 | P2 | Design and use | TV remote: transport and error buttons have no clear focus mark or starting point | confirmed defect | M | No |
| E-09 | P2 | Design and use | TalkBack users cannot seek, have no labelled way to show the controls, and hear nothing after a wrong PIN | gap | M | No |
| E-10 | P2 | Design and use | Phone portrait: Record Trace disappears and the Cinema Void header overlaps | confirmed defect | S | No |
| E-11 | P2 | Design and use | The playback error panel gives the same two buttons for every problem | UX | M | No |
| E-12 | P2 | Design and use | Window and pill glass is too thin for small text over a bright scene | UX | S | No |
| E-13 | P2 | Design and use | Switches are announced without a name and look different per studio | gap | M | No |
| E-14 | P2 | Design and use | Controls close 9 seconds after they open, even while buttons are being used | confirmed defect | S | Yes |
| F-09 | P2 | Structure, privacy, network | PRIVACY.md no longer describes the app | gap | S | No |
| F-10 | P2 | Structure, privacy, network | GPL obligations: closed Google libraries are combined with a GPL decoder, and notices are not shown in the app | gap | M | No |
| F-11 | P2 | Structure, privacy, network | A device restored from Android backup keeps the old device's sync identity | confirmed defect | S | No |
| F-12 | P2 | Structure, privacy, network | *Details withheld: privacy or security* | withheld | S | No |
| F-13 | P2 | Structure, privacy, network | *Details withheld: privacy or security* | withheld | M | No |
| F-14 | P2 | Structure, privacy, network | *Details withheld: privacy or security* | withheld | S | No |
| F-15 | P2 | Structure, privacy, network | Ownership is spread over process-wide objects, and tests miss the joins where the data defects sit | design debt | L | No |
| G-04 | P2 | Library and subtitles | Heavy library work runs on the main thread | confirmed defect | M | No |
| G-05 | P2 | Library and subtitles | A scan replaces the library even when a source failed, and undoes edits made while it runs | confirmed defect | M | No |
| G-06 | P2 | Library and subtitles | Short film titles are treated as personal videos and never matched | confirmed defect | S | No |
| G-07 | P2 | Library and subtitles | Speech-to-subtitles shifts everything after an unreadable audio piece | confirmed defect | S | No |
| G-08 | P2 | Library and subtitles | Gradual-drift subtitle correction is lost when the film is reopened | confirmed defect | S | No |
| G-09 | P2 | Library and subtitles | Auto-Sync cannot fix the frame-rate mismatch it was written for | gap | M | No |
| G-10 | P2 | Library and subtitles | AI subtitles: another title's file can be reused, and files are deleted after 90 days | confirmed defect | S | No |
| G-11 | P2 | Library and subtitles | Non-UTF-8 subtitles are always read as Western European text | confirmed defect | M | No |
| G-12 | P2 | Library and subtitles | Fix Match keeps the old title's ratings and can copy itself to another file | confirmed defect | S | No |
| G-13 | P2 | Library and subtitles | Resume point, favourites, history and subtitle memory are lost when a file moves or is renamed | gap | M | No |
| G-14 | P2 | Library and subtitles | Every scan asks the internet again for data that does not exist, once per episode | performance | M | No |
| G-15 | P2 | Library and subtitles | Automatic subtitle download can pick a different film or episode | confirmed defect | S | No |
| B-08 | P2 | Glasses | A saved Half-SBS confirmation may be lost after a reboot or storage remount | hypothesis | S | No |
| B-09 | P2 | Glasses | The packed 3D frame shape can be fixed from an old window size | hypothesis | S | No |
| C-11 | P2 | Sound and recording | Stopping while the recording is paused can fail on slow Full captures | hypothesis | S | No |
| C-12 | P2 | Sound and recording | Closing Picture-in-Picture may leave film sound playing | hypothesis | S | No |
| D-06 | P2 | Casting, TV, glasses research | Cast "Return to device" can refuse when the TV has already stopped | hypothesis | S | No |
| D-07 | P2 | Casting, TV, glasses research | DLNA offer lacks seek hints that strict TVs may need | hypothesis | S | No |
| E-08 | P2 | Design and use | TV remote may move two places per press on several screens | hypothesis | M | No |
| A-11 | P3 | Picture | The visual check's grain and animation limits are not calibrated | gap | M | No |
| A-12 | P3 | Picture | The visual check ignores your confirmed 3D layout | confirmed defect | S | No |
| A-15 | P3 | Picture | Anime enlargement depends on what was known when the chain was set up | design debt | S | No |
| B-13 | P3 | Glasses | Side-by-side HDR films that are not 16:9 are stretched in 3D mode, with no notice | confirmed defect | S | No |
| B-14 | P3 | Glasses | Four unused or misleading stereo items remain | design debt | S | No |
| C-13 | P3 | Sound and recording | Automatic sound switching does not recognise glasses over HDMI or LE Audio | gap | M | No |
| C-14 | P3 | Sound and recording | Unused FFmpeg video rescue pipeline remains in the app source | design debt | S | No |
| D-08 | P3 | Casting, TV, glasses research | Stopping sharing from the notification cannot stop a DLNA TV | confirmed defect | M | No |
| D-09 | P3 | Casting, TV, glasses research | Failed DLNA start leaves the TV holding a dead link | confirmed defect | S | No |
| D-10 | P3 | Casting, TV, glasses research | Both soundtracks can play during DLNA handover | UX | S | No |
| D-11 | P3 | Casting, TV, glasses research | Glasses calibration is filed under the display name, not the model | gap | S | No |
| D-12 | P3 | Casting, TV, glasses research | Cast server re-reads encrypted privacy settings for every 64 KB | performance | S | No |
| D-13 | P3 | Casting, TV, glasses research | Browser receiver is not usable by an ordinary owner | UX | S | No |
| D-14 | P3 | Casting, TV, glasses research | Cast service starts twice each time a player opens | performance | S | No |
| D-15 | P3 | Casting, TV, glasses research | Universal Glasses Connect: detection now, switching later | idea | M | No |
| E-15 | P3 | Design and use | 'Reduce player motion' leaves several player animations running | gap | S | No |
| B-12 | P3 | Glasses | The glasses lifecycle can stop retrying without a trace line | hypothesis | S | No |

## Details

### C-01 · P1 · A single playback interruption throws away the whole recording

- **Kind:** confirmed defect, confidence high
- **Effect:** Film pause, seek, buffering, film end, a track or output change, or a speed change destroys everything recorded so far. A 180 s take needs 180 s without any of these.
- **Where:** `glasses/capture/GlassesCapture.kt:474-481`; `glasses/capture/GlassesCapture.kt:601`; `glasses/capture/GlassesCapture.kt:765-796`; `glasses/capture/RecordingPcm.kt:86-90`; `PlayerEventListener.kt:109-111`
- **Evidence:** Every frame runs check(playable()), which needs player.isPlaying. A failed check goes to the catch block, and finally deletes both the temporary MP4 and the silent video. Pausing the recording, then pausing the film, then pressing Resume fails in the same way.
- **Expected:** Recording ends and saves up to the last good frame.
- **Actual:** Stage audio-clock exception. Nothing is saved.
- **Cause:** A change in playback is treated as corruption instead of a normal end of recording.
- **Suggestion:** When playable() turns false after at least one frame, leave the loop normally, finalize to the last matched frame and say why it ended. After a flush, finish from audio already encoded, not from the live ring.
- **Alternatives:** Hold the recording during a film pause and resume with a new span.
- **Effort and risk:** M. Must not weaken the same-film, privacy or protection checks. Those should still discard.
- **How to check:** Unit test the end-reason policy. Device: record 20 s, then pause, seek or reach film end. Expect a playable clip of about 20 s.
- **Needs a device:** Yes, to confirm the salvaged file plays in sync.
- **Already known:** partly CV25.md:12 (reject on discontinuity). Discarding on an ordinary pause or film end is not registered
- **Checked again by the lead:** Yes, in the source

### C-02 · P1 · Heat, low storage and backgrounding discard the clip and report the wrong cause

- **Kind:** confirmed defect, confidence high
- **Effect:** The protective stop wastes the whole take. The person reads 'Video not saved · encode (IllegalStateException)' and cannot tell it was heat or storage.
- **Where:** `glasses/capture/GlassesCapture.kt:216-221`; `glasses/capture/GlassesCapture.kt:620-641`; `glasses/capture/GlassesCapture.kt:715-717`; `glasses/capture/GlassesCapture.kt:783-792`; `MainActivity.kt:269`; `glasses/capture/CapturePanel.kt:294-295`
- **Evidence:** stop() marks every reason except 'user' as interrupted. Line 716 then requires !interrupted. The stage is still 'encode', so the status blames encoding. Help text says recording 'stops' on display loss or backgrounding. It does not say the clip is lost.
- **Expected:** A safe stop saves the frames already accepted and names the reason.
- **Actual:** check(!interrupted) throws and both temporary files are deleted.
- **Cause:** One flag covers both 'ended early' and 'no longer allowed to keep'.
- **Suggestion:** Split end reasons into SAVE (heat, storage, app stopped, display lost) and DISCARD (Kids, profile, privacy or film identity changed). Show the saved reason.
- **Alternatives:** Keep discarding, but fix the message and help text now (S).
- **Effort and risk:** M. Finalizing while stopping needs time and free space. Keep privacy rechecks before the rename.
- **How to check:** Policy unit test for each reason. Device: press Home at 20 s. The trace should show the real reason.
- **Needs a device:** Yes, for heat and background finalization time.
- **Checked again by the lead:** Yes, in the source

### C-03 · P1 · 180 s mode is an off-by-default setting, and the 90 s stop is silent

- **Kind:** UX, confidence high
- **Effect:** With the default, a 180 s test cannot be done: recording ends just under 90 s and only reports a normal save. This alone could make a tester mark the row blocked.
- **Where:** `glasses/capture/GlassesCapture.kt:38-42`; `glasses/capture/GlassesCapture.kt:534-535`; `glasses/capture/CapturePanel.kt:245-252`; `glasses/capture/GlassesCapture.kt:737`
- **Evidence:** CaptureClock defaults to 90,000 ms. 180,000 ms is used only if 'extended' is true for the current profile, set in Capture Studio → Settings. The Record tile shows no limit and the end status does not mention the limit.
- **Expected:** The limit is visible before and during recording.
- **Actual:** Silent automatic stop.
- **Cause:** The option was moved away from the main face.
- **Suggestion:** Show '0:42 / 1:30' or '/ 3:00' on the recording tile, and 'Saved · reached 90 s limit' at the end.
- **Alternatives:** Put a 90 s / 180 s choice beside Record.
- **Effort and risk:** S. Low.
- **How to check:** Device: default records 90 s, extended records 180 s. Both state the limit.
- **Needs a device:** Only to confirm this caused the owner's block.
- **Checked again by the lead:** Yes, in the source

### C-05 · P1 · Nothing stops playback when headphones are removed

- **Kind:** confirmed defect, confidence high
- **Effect:** Unplugging wired headphones or losing Bluetooth can send film sound out of the tablet speaker.
- **Where:** `PlayerRuntimeFactory.kt:124-136`; `glasses/audio/CineAudioRouteController.kt:55-62`
- **Evidence:** The player is built with audio focus handling, but the 'becoming noisy' option is not set. No receiver for that signal exists in the source. The route controller only falls back to another output.
- **Expected:** Playback pauses on sudden headphone loss.
- **Actual:** Route falls back and playback continues.
- **Cause:** Media3 leaves this option off by default.
- **Suggestion:** Set setHandleAudioBecomingNoisy(true) on the builder.
- **Alternatives:** Pause from the route controller on removal.
- **Effort and risk:** S. Check it does not double-pause with the glasses disconnect/resume logic or break a manual switch.
- **How to check:** Device: wired and Bluetooth removal, glasses unplug, and manual output change.
- **Needs a device:** Yes, for each route.
- **Checked again by the lead:** Yes, in the source

### D-01 · P1 · DLNA media server library only reads the top level

- **Kind:** confirmed defect, confidence high
- **Effect:** A server that puts its films in folders, as a normal UPnP tree does, opens as "No playable videos found".
- **Where:** `network/DlnaNetworkSource.kt:39`; `network/DlnaNetworkSource.kt:61`; `network/DlnaXml.kt:58`; `network/RemoteLibraryController.kt:42`
- **Evidence:** scan() calls browse once with object 0 and BrowseDirectChildren. parseDidlItems keeps only item elements, so container elements are dropped. No other caller descends.
- **Expected:** Folders are walked or shown.
- **Actual:** Only videos sitting directly in the root are listed.
- **Cause:** Containers are never parsed and no recursion or folder view exists.
- **Suggestion:** Parse containers and browse folder by folder, or walk with limits on depth, item count and time, paging requests, cancellation and a visited-ID set.
- **Alternatives:** Use the server search action when it advertises one.
- **Effort and risk:** M. Large servers: needs paging and limits.
- **How to check:** JVM test with a fake server: root holds one container that holds one video.
- **Needs a device:** One real DLNA server to confirm the end-to-end result.
- **Checked again by the lead:** Yes, in the source

### E-01 · P1 · The only 3D layout question lasts 1.3 seconds and is never asked again

- **Kind:** confirmed defect, confidence high
- **Effect:** A film with uncertain 3D layout stays on Auto unless the owner finds 3D Cinema alone. StereoVision cannot start without a confirmed Half SBS.
- **Where:** `glasses/stereo/PlayerStereoPlaybackRuntime.kt:52-57`; `glasses/display/ExternalPlayerHud.kt:115`; `glasses/stereo/StereoModePrefs.kt:87`
- **Evidence:** For LIKELY, UNKNOWN_PACKING or CONFLICTING evidence the film is marked as asked, then showGesture is called. That shared gesture pill hides after delay(1300). The next open of the same file revision finds layoutAsked true and skips it.
- **Expected:** The question stays until answered or postponed, with the answer one tap away.
- **Actual:** A 1.3 s text pill with nothing to press, in the glasses only. Any other gesture message replaces it. The pad rail still shows 'Auto'.
- **Cause:** A volume/speed feedback pill was reused for a question, and 'asked' is saved on display, not on answer.
- **Suggestion:** Use a staying card in each eye plus the same card on the pad. Save 'asked' only on an answer or 'Ask later'. Show 'Choose layout' as the pad pill status until answered.
- **Alternatives:** Lengthen the pill to about 8 s and add a lasting status on the 3D Cinema pill.
- **Effort and risk:** M. Low. Automatic guesses must still never be saved as confirmations.
- **How to check:** Unit test: asked flag unchanged after display only. Device: open a file marked only '3D' in hardware 3D, ignore the card, reopen.
- **Depends on:** Concept C4
- **Needs a device:** Behaviour is clear from code. Comfort and position of the card need the glasses.
- **Checked again by the lead:** Yes, in the source
- **Same issue also found as:** B-07

### E-02 · P1 · On a phone held sideways the Picture window leaves about 47 dp for its controls

- **Kind:** confirmed defect, confidence high
- **Effect:** Looks, Fine Tune and Rebuild show less than one row at a time. Other rail windows get about 105 dp.
- **Where:** `VideoPlayerScreen.kt:2169`; `picture/PicturePanel.kt:145`; `picture/PicturePanel.kt:263-265`; `LumenWindow.kt:481`
- **Evidence:** At 852 x 392 dp: bottom inset 76+69+64=209, panel max 171. Less 16 padding, 50 title row and 58 tab row leaves 47. Sub Deck uses lumenBottomInsetFor, which drops the inset to 12 on windows under 480 dp high; Picture, Sleep, Speed and Connect pass the full inset.
- **Expected:** All rail windows use the short-screen rule.
- **Actual:** Only Sub Deck and two subtitle AI panels use it.
- **Cause:** The short-screen fix was added for subtitle windows and not shared.
- **Suggestion:** Route every rail window through lumenBottomInsetFor and hide transport and seek bar while a window is open on a short screen.
- **Alternatives:** For looks only, a bottom strip that keeps the picture visible (C3 option B).
- **Effort and risk:** S. Medium. Picture is accepted design, so change only the height rule, not its pages.
- **How to check:** Extend LumenRailTest and PlayerDisplayLayoutTest with 852x392 and 800x360. Then check on the Vivo.
- **Depends on:** Concept C3
- **Needs a device:** Exact phone dp height was not available; 392 dp is an assumed typical value.
- **Checked again by the lead:** Yes, in the source

### E-03 · P1 · Three first-run choices do not do what they say

- **Kind:** confirmed defect, confidence high
- **Effect:** A new user who picks Open Stream, Connect SMB or Choose Folder lands on an empty Library whose only button is Scan Device Videos.
- **Where:** `HomeScreen.kt:287-289`; `MainActivity.kt:1467`; `LocalLibraryVideoResultsSection.kt:46-66`; `OnboardingScreen.kt:261`
- **Evidence:** All three callbacks are onScanRequest, which is switchTab(1). Library has no folder picker, SMB or stream entry. These live in Settings and Network Hub. Onboarding also says they can be added 'later in Library'.
- **Expected:** Each card opens its own task.
- **Actual:** All open Library.
- **Cause:** Cards were added to the welcome without their own navigation callbacks.
- **Suggestion:** Wire to the folder picker, Network Hub and the stream dialog. Correct the two sentences to say Settings. Hide the cards on a Kids profile.
- **Alternatives:** Remove the cards and keep one Scan button plus a link to Settings.
- **Effort and risk:** S. Low
- **How to check:** Compose test that each card reaches a different destination. Manual fresh install.
- **Depends on:** Concept C8
- **Checked again by the lead:** Yes, in the source

### F-05 · P1 · Sync copies matches, artwork and progress between different shows that share a file name

- **Kind:** confirmed defect, confidence high
- **Effect:** With names like S01E01.mkv in two show folders, one sync can give both files the same manual match, artwork, position, favourite and history entry.
- **Where:** `sync/SyncStores.kt:42`; `sync/SyncStores.kt:156-158`; `sync/SyncStores.kt:186-216`; `sync/SyncStores.kt:246-259`; `library/SecretVideoPrefs.kt:154-166`
- **Evidence:** Sync identifies a file by its lower-case name only, and apply writes the merged value to every library path with that name. The Secret list code already documents that shows share such names and avoids this key for episodes.
- **Expected:** Data about an ambiguous name is not applied to the wrong file.
- **Actual:** A fix made on show A's episode also lands on show B's, on this device as well as the other.
- **Cause:** File name alone used as identity.
- **Suggestion:** Use name plus size, or parent folder plus name for episodes, and skip entries that match several files.
- **Alternatives:** Skip ambiguous names now and add the richer key later.
- **Effort and risk:** M. Needs a versioned key so existing sync files still merge.
- **How to check:** JVM test with two paths sharing a leaf through gather, merge and apply.
- **Depends on:** Pure key helper extracted from SyncStores
- **Needs a device:** None for the logic.
- **Checked again by the lead:** Yes, in the source
- **Same issue also found as:** A-07

### F-06 · P1 · SFTP films, and WebDAV or web folders with a login, are listed but cannot play

- **Kind:** confirmed defect, confidence high
- **Effect:** README lists these sources as supported. The user sees the film list, then a playback error.
- **Where:** `smb/SmbDataSource.kt:173-188`; `network/NetworkSource.kt:18`; `PlaybackNavigationCoordinator.kt:69-75`; `MainActivity.kt:1300-1311`; `network/SftpNetworkSource.kt:16`; `network/WebDavNetworkSource.kt:23`
- **Evidence:** Each source builds an authenticated data source through createDataSourceFactory, but nothing calls it. The player routes only smb:// specially. An sftp:// film is tagged 'movie', so the local File.exists check rejects it first; an http film is requested without the saved login.
- **Expected:** A source that connects and lists can also play.
- **Actual:** SFTP reports 'File not found'. A server that requires a login answers 401. Jellyfin, Emby and Nearby work by reading because their address carries a token.
- **Cause:** Playback was never connected to the source object. The bridge test checks only that the address is preserved.
- **Suggestion:** Keep a source id with the film, let the player's data source ask the matching NetworkSource, and send credentials only to that source's own host.
- **Alternatives:** Mark SFTP and logins as not yet playable until wired.
- **Effort and risk:** M. Wrong host matching would leak a login to another server, for example from a playlist entry.
- **How to check:** JVM routing test per scheme and a local test server that requires a login.
- **Depends on:** Lane on network playback
- **Needs a device:** One SFTP and one password-protected WebDAV server.
- **Checked again by the lead:** Yes, in the source

### F-07 · P1 · The signed-release check still expects version 2.0, so production and private-device builds will stop

- **Kind:** confirmed defect, confidence high
- **Effect:** The next official release from this source fails after building. It fails safely: nothing is published.
- **Where:** `scripts/check-signed.sh:11`; `app/build.gradle.kts:39`; `.github/workflows/build.yml:99-104`; `.github/workflows/private-device.yml:69-74`
- **Evidence:** The app version is 2.5. The script requires versionName='2.0' and runs in both workflows before publishing.
- **Expected:** The check reads the version it is meant to verify.
- **Actual:** The step exits with an error for every 2.5 build.
- **Cause:** Version written in two places. The b17 test workflow does not use this script, so it did not show up.
- **Suggestion:** Pass the expected version from build-record.json or the Gradle file.
- **Alternatives:** Update the literal at each version change.
- **Effort and risk:** S. Keep the certificate and package checks untouched.
- **How to check:** Run the script's version logic against a saved badging text in CI.
- **Depends on:** Needs the owner's authorisation as a workflow change
- **Checked again by the lead:** Yes, in the source

### G-01 · P1 · Next episode jumps from E10 to E100 in shows with 100+ episodes

- **Kind:** confirmed defect, confidence high
- **Effect:** Long donghua and anime auto-advance, and Previous/Next, go to the wrong episode.
- **Where:** `Screens.kt:481`; `PlaybackPlaylist.kt:24`; `MainActivity.kt:1044`; `PlaybackNavigationCoordinator.kt:50`; `PlayerNextEpisodeTrigger.kt:24`
- **Evidence:** Both lists are sorted by the subtitle text, and episode numbers are padded to two digits only. A Python re-run of that sort gives E09, E10, E100, E101, E11, E110, E99.
- **Expected:** After E10 comes E11.
- **Actual:** After E10 comes E100. The show page itself sorts by number, so the screen looks right while Next is wrong.
- **Cause:** Text sort on an unpadded number; the player receives group.episodes in that order.
- **Suggestion:** Use one shared comparator on (season, episode, name) from extractEpisodeInfo in both places.
- **Alternatives:** Pad to four digits: simpler, but cached rows keep the old text.
- **Effort and risk:** S. Low; order only.
- **How to check:** JVM test with E09, E10, E11, E99, E100 and S02E01 through both builders.
- **Needs a device:** No. A quick check in a 100+ episode show is enough.
- **Checked again by the lead:** Yes, by running the app's code

### G-02 · P1 · Common anime file names lose their season or keep the release-group tag

- **Kind:** confirmed defect, confidence high
- **Effect:** Second seasons are filed as season 1, get wrong episode names and mix with real season 1; tagged names are searched as part of the title.
- **Where:** `library/TvDetector.kt:152`; `library/TvDetector.kt:33`; `library/TvDetector.kt:96`; `metadata/MetadataCache.kt:643`
- **Evidence:** Python port of the parser: '[SubsPlease] Jujutsu Kaisen S2 - 05' gives show 'Jujutsu Kaisen S2', season 1. 'Spy x Family Season 2 - 05' gives season 1. '[Judas] Frieren - S01E05' gives show '[Judas] Frieren'. 'One.Piece.2023.S01E01' keeps 2023 in the title and the year is never used to choose a show.
- **Expected:** Season 2 episode 5; group tag removed; year used to tell two shows with one name apart.
- **Actual:** Season is fixed at 1 in the dash and bare rules; only the dash rule strips the [group]; the TV result picker ignores dates.
- **Cause:** Season words are not read in the dash/bare branches and bracket stripping is not shared. Absolute numbers (E1071) are also always looked up as season 1.
- **Suggestion:** Strip a leading [group] before every rule, read 'S2', 'Season 2', '2nd Season' and '第二季' ahead of the number, and pass a year hint to the TV picker. Plan absolute numbering separately.
- **Alternatives:** Ask once per show folder in Fix Match which season it is.
- **Effort and risk:** M. Medium: a film named '... 2 - 05' must stay a film; keep the existing guard tests.
- **How to check:** Extend TvDetectorTest with these names, then check real results with provider keys.
- **Needs a device:** No for parsing. Provider matching needs a keyed build.
- **Checked again by the lead:** Yes, by running the app's code

### G-03 · P1 · Home 'Continue Watching' is in library order, not most recent

- **Kind:** confirmed defect, confidence high
- **Effect:** With more than 12 started films, the one watched last night can be missing from Home and from the widget (8).
- **Where:** `HomeScreen.kt:118`; `widget/ContinueWatchingWidgetService.kt:84`; `LocalVideoLibraryScreen.kt:622`
- **Evidence:** Home filters the library list and takes the first 12. The library list follows the scan, which sorts by file name. The Library page does use watch times, so the two disagree. The widget repeats the Home pattern.
- **Expected:** Newest watched first.
- **Actual:** First 12 in scan order (roughly A to Z).
- **Cause:** The ordering rule was added to the Library page only.
- **Suggestion:** Use the existing continueWatchingVersions ordering for Home and the widget.
- **Alternatives:** Sort Home by the history table, as the TV home already does (but drop finished titles there).
- **Effort and risk:** S. Low.
- **How to check:** JVM test: 13 started items, newest has a late title.
- **Checked again by the lead:** Yes, in the source

### A-09 · P1 · Half SBS confirmed film failed: ranked explanations

- **Kind:** hypothesis, confidence low
- **Effect:** The main 3D case failed once in the owner's test. The symptom is not known, so no cause is claimed.
- **Where:** `glasses/stereo/StereoModePrefs.kt:98-133`; `mediainfo/MediaInspector.kt:33-44`; `picture/PictureHdrRouting.kt:65-75`; `picture/PictureController.kt:342-347`; `picture/stereo/StereoRebuild.kt:87-166`
- **Evidence:** See the ranked table in the lane report. Each row names a code path and one observation that settles it.
- **Expected:** The film fills each eye, and a requested rebuild either runs or names its reason.
- **Actual:** Unknown.
- **Cause:** Open.
- **Suggestion:** Ask one question first: two small pictures, black, wrong shape, or 3D fine but StereoVision not running? Then read one trace.
- **Alternatives:** Repeat the case with a known 8-bit SDR clip.
- **Effort and risk:** S. A fix before the symptom is known could break a working path.
- **How to check:** One short trace: packing, generation, origin, effective, availability and rebuild reason.
- **Needs a device:** Required
- **Already known:** Parts known: CV25 tail notes 1, 3, 4, 5
- **Checked again by the lead:** No, one specialist only

### C-04 · P1 · Long recordings have a fixed sync allowance that does not grow with time

- **Kind:** hypothesis, confidence medium
- **Effect:** A small steady clock difference or one audio underrun can fail a 180 s take that would pass at 60 or 90 s.
- **Where:** `glasses/capture/RecordingPcm.kt:200-215`; `glasses/capture/RecordingPcm.kt:40-41`; `glasses/capture/MovieSound.kt:36-41`
- **Evidence:** Audio head is compared with elapsed time since the last resume. It must stay within 100 ms, and film position within 120 ms. Over 180 s that allows about 556 ppm, over 90 s about 1111 ppm. Any stall adds permanently.
- **Expected:** Slow drift is corrected or tolerated within a stated sync target.
- **Actual:** Hard failure, whole clip discarded.
- **Cause:** Absolute offset test, no drift correction, anchor renewed only on resume.
- **Suggestion:** First log head-minus-clock error every 30 frames. If drift is confirmed, derive each video time from the audio head or make tiny audio corrections.
- **Alternatives:** Re-anchor through the existing span method at a safe point.
- **Effort and risk:** M. Loosening the number alone could hide real lip-sync error.
- **How to check:** Compare 170 s uninterrupted with 170 s plus one recording pause/resume at 85 s. If only the second passes, drift is likely.
- **Needs a device:** Yes.
- **Already known:** partly B18_INTEGRATION.md (accelerated mux timelines are not sustained device tests)
- **Checked again by the lead:** No, one specialist only

### A-01 · P2 · A saved "whole series" or "this film" choice is ignored when a title reopens with Picture on

- **Kind:** confirmed defect, confidence high
- **Effect:** You choose Anime for a series, turn Picture on for episode 3, and next time episode 3 opens with Auto again. The same happens to another copy of a film.
- **Where:** `picture/PictureController.kt:411-420`; `picture/PictureController.kt:489-493`; `picture/PictureController.kt:525-530`; `picture/PictureController.kt:901-906`; `VideoPlayerScreen.kt:462`
- **Evidence:** The constructor sets currentPath to the opening file when its saved preset is not Off. The first bindVideo then takes the same-path early return and never reaches PictureSeriesPolicy.resolve. persist() stores an inherited choice as AUTO, so nothing else restores it.
- **Expected:** An episode with no choice of its own follows the series; another copy follows the film choice.
- **Actual:** Auto decides instead. A metadata record that arrives after the first bind hits the same early return, so its series choice is skipped too.
- **Cause:** Series lookup sits only in the new-title branch, while construction already marks the title as bound.
- **Suggestion:** Resolve inheritance in one function, and call it on first bind and whenever the series or film key first becomes known, unless the viewer has chosen since opening.
- **Alternatives:** Do not set currentPath in the constructor. Simple, but the early install path must then be rechecked.
- **Effort and risk:** S. Low. It must not override a choice made in the current session.
- **How to check:** Controller-level test: saved ON/AUTO plus stored series Anime, construct, bind, expect Anime and source SERIES. Repeat with the key arriving on the second bind. Existing tests cover only the pure policy.
- **Needs a device:** not needed to confirm; device check after a fix
- **Checked again by the lead:** Yes, in the source

### A-02 · P2 · Auto calls animation "Film" when metadata is not in English

- **Kind:** confirmed defect, confidence high
- **Effect:** With metadata language Spanish, Italian, Portuguese, Hindi, Japanese, Korean or Chinese, anime and animation get the film treatment at high confidence.
- **Where:** `picture/PictureDetector.kt:124-131`; `picture/PictureDetector.kt:147`; `picture/PictureDetector.kt:184-195`; `metadata/MetadataManagement.kt:10-21`; `metadata/MetadataCache.kt:441-481`
- **Evidence:** Genres are stored as provider names in the chosen language. The detector compares them with the English words "animation" and "anime". A non-empty foreign genre list goes to the Film branch, HIGH for a matched title. A small port of the comparison returned Film for the seven translated words I supplied; French and German should pass because the word is the same.
- **Expected:** The same film has the same kind in every metadata language.
- **Actual:** Example: a matched film with genre "Animación" becomes Film, HIGH, "library genres are not animation". English keywords are only noted as a conflict, and the picture check may not overrule HIGH.
- **Cause:** Display text is used as an identifier. TMDB also returns a genre id.
- **Suggestion:** Keep TMDB genre ids next to the names and test id 16. Until old rows refresh, treat unknown genre words as no evidence, not as proof of Film.
- **Alternatives:** A translation table of genre words: quick, but fragile.
- **Effort and risk:** M. Cached rows lack ids and need a safe fallback.
- **How to check:** Fixtures for all ten offered languages, for movie and TV, old and new rows.
- **Depends on:** Metadata cache format
- **Needs a device:** not needed for the logic; provider wording in each language should be checked once
- **Already known:** Related, broader item in STUDIO_AUDIT F-R1-09 asks for localized genre fixtures; this concrete failure is not registered.
- **Checked again by the lead:** Yes, in the source

### A-03 · P2 · Picture pauses itself after 150 lost frames in a film, however long the film is

- **Kind:** confirmed defect, confidence high
- **Effect:** In a two-hour film, three short hiccups half an hour apart switch the look off. A second event leaves it off for that film until you toggle it.
- **Where:** `picture/PictureController.kt:351-370`; `picture/PictureController.kt:1183-1192`; `picture/stereo/StereoRebuild.kt:163-189`
- **Evidence:** Media3 1.9.0 reports drops in batches of 50 (DefaultRenderersFactory:104) or at a stop. Each batch of 8 or more adds one; only a batch under 8 subtracts one. Three batches pause the look. Modelled: 150 of 172,800 frames, 0.087%. The app's own rebuild guard uses the share lost and would not trip.
- **Expected:** Only sustained loss should pause the look.
- **Actual:** The count never ages during smooth playback. While it is above zero it also stops the visual check and blocks anime enlargement at the next chain setup.
- **Cause:** Batch size is treated as a rate, although elapsed time is available in the same callback.
- **Suggestion:** Use lost share over a recent window and let the count fall with smooth playing time. Share one tested rule with StereoRebuildGuard.
- **Alternatives:** Only add time-based decay.
- **Effort and risk:** S. Too lenient a rule could prolong real stutter; keep the sharp-burst case.
- **How to check:** Pure tests: sparse batches, one burst, sustained 10% loss, batches caused by pause.
- **Needs a device:** A real drop pattern on the Pad would help choose the window
- **Checked again by the lead:** Yes, in the source

### A-04 · P2 · Picture stays idle after the device cools, if the film was opened hot

- **Kind:** confirmed defect, confidence high
- **Effect:** The switch says On but the film is shown unprocessed until you toggle Picture.
- **Where:** `picture/PictureController.kt:1194-1202`; `picture/PictureController.kt:137-157`; `picture/PictureController.kt:997-1034`
- **Evidence:** On severe heat, pauseAutomatically returns early if Picture is not active. In that case no resume check is scheduled. When heat falls the listener sets hot=false and updates the plan, but calls neither refreshLive nor applyEffects.
- **Expected:** Picture starts once the device is cool, or says what to do.
- **Actual:** Shader values stay Off, and if no chain was installed the line reads "Starting…" with no retry.
- **Cause:** The return path exists only for a look that was active when heat struck.
- **Suggestion:** On the hot-to-cool change, run the same smooth-time resume check and then applyEffects.
- **Alternatives:** Show "Cooled down, tap to start".
- **Effort and risk:** S. Restarting a chain mid-film causes a short rebuffer; use the calm-moment rule.
- **How to check:** Fake thermal source: hot before open, cool, expect activation or a clear message.
- **Needs a device:** Yes, to learn how often severe heat occurs
- **Checked again by the lead:** No, one specialist only

### A-05 · P2 · Turning Picture off discards hand-made tuning and the saved kind of film

- **Kind:** confirmed defect, confidence high
- **Effect:** Off then On replaces your sliders with a named look. After Off and reopening, sliders, light, strength and an episode's own Anime or Film choice are gone.
- **Where:** `picture/PictureController.kt:583-598`; `picture/PictureController.kt:601-617`; `picture/PictureMemory.kt:27-36`
- **Evidence:** Off from Custom does not remember Custom; On calls selectPreset(lastPreset), which overwrites every slider. Saving Off removes the whole stored row. For a film the separate film choice survives; for an episode only an explicit Auto or a series choice does.
- **Expected:** Off hides the effect and keeps the work.
- **Actual:** Custom work is silently lost. lastPreset also carries over to the next film in the same player, so the previous film's look may be offered first.
- **Cause:** Off is stored as absence, and on/off is the same field as the chosen look.
- **Suggestion:** Store enabled separately from the settings, and restore the last settings of this title. Reset lastPreset on a new title.
- **Alternatives:** Ask before discarding Custom tuning.
- **Effort and risk:** M. Saved format and sync change; old rows must read unchanged.
- **How to check:** Round trip: Custom, Off, On; Custom, Off, reopen; episode with Anime, Off, reopen.
- **Depends on:** Sync treats a missing row as a deletion
- **Needs a device:** not needed to confirm; device check after a fix
- **Checked again by the lead:** No, one specialist only

### A-06 · P2 · Reset leaves the shared film or series choice behind

- **Kind:** confirmed defect, confidence high
- **Effect:** After Reset the film shows Auto, then a wrong manual kind returns on a later opening.
- **Where:** `picture/PictureController.kt:707-717`; `picture/PictureController.kt:620-630`; `picture/PictureController.kt:522-531`
- **Evidence:** Choosing Auto for a film clears the shared row; resetAll only changes the current settings to Auto. On a later bind the shared choice is applied again. With Picture on and a fresh open, A-01 hides this, so fixing A-01 makes it more visible.
- **Expected:** Reset either clears the shared choice or says that it stays.
- **Actual:** It looks complete but is not.
- **Cause:** Two paths to Auto do different storage work.
- **Suggestion:** Route Reset through the same content-choice function. For a series, clear only this episode and say so.
- **Alternatives:** Label it "Reset this copy".
- **Effort and risk:** S. Do not erase a whole series choice without consent.
- **How to check:** Film Anime, Picture Off, Reset, reopen: expect Auto.
- **Depends on:** Fix together with A-01
- **Needs a device:** not needed to confirm; device check after a fix
- **Checked again by the lead:** No, one specialist only

### A-08 · P2 · The five 3D looks cannot run on standard Full SBS (3840 × 1080)

- **Kind:** gap, confidence high
- **Effect:** Full SBS films play in 3D but Picture reports that enhancement is unavailable at this resolution.
- **Where:** `picture/PictureController.kt:943`; `picture/PictureStereoLooks.kt:7-37`; `app/src/test/java/com/sole/cinevault/picture/PictureStereoLooksTest.kt:37-40`
- **Evidence:** evaluateAvailability refuses any width above 2560. The stereo recipes and a test support 3840 × 1080, and StereoVision M4.1 presents its handling as an improvement, but that branch cannot be active in the app. It also makes the "premium 4K" film rule unreachable.
- **Expected:** Either the looks work or the limit is stated where looks are described.
- **Actual:** Support exists in tests and notes only.
- **Cause:** A flat-film size limit is applied to packed frames.
- **Suggestion:** Say "Looks are for Half SBS and Full SBS up to 2560 wide" now. Measure cost before changing the limit.
- **Alternatives:** Limit by total pixels: 4.15 MP here against 3.69 MP allowed today.
- **Effort and risk:** S. Raising the limit untested could drop frames.
- **How to check:** Policy test through availability, then a device timing run at 3840 × 1080.
- **Needs a device:** Yes, before any increase
- **Checked again by the lead:** Yes, in the source

### A-10 · P2 · Under load the app weakens the look but does not reduce GPU work

- **Kind:** design debt, confidence high
- **Effect:** When frames drop, the picture gets softer without making playback meaningfully easier.
- **Where:** `picture/PictureController.kt:923-933`; `picture/PictureShader.kt:67-112`; `picture/PictureAdaptivePerformancePolicy.kt:32-66`
- **Evidence:** The plan only multiplies strengths by 0.65 to 1. The shader branches stay above their skip thresholds, so nearly all texture reads and arithmetic still run. The Lab calls this "Playback protection".
- **Expected:** A load step removes a costly stage.
- **Actual:** Same pass, lower strength.
- **Cause:** Strength was used as a stand-in for work.
- **Suggestion:** Measure first with the live GPU clock. If confirmed, drop whole stages (noise reduction, then clarity) in fixed steps, with no recipe change at normal load.
- **Alternatives:** Remove the step and rely on the pause guard.
- **Effort and risk:** M. Visible step; needs owner approval because it touches the shader path.
- **How to check:** GPU timing at scale 1.0 and 0.65 with the same frame.
- **Depends on:** A-03
- **Needs a device:** Yes, for the size of the cost
- **Checked again by the lead:** No, one specialist only

### A-13 · P2 · The quality evidence is honest but narrow

- **Kind:** gap, confidence high
- **Effect:** It supports "closer on these test scenes", not "better on your films".
- **Where:** `tools/stereovision/fixtures.py:107-150`; `tools/stereovision/fit.py:14,81-87`; `STEREOVISION_PROGRESS.md:66-82`
- **Evidence:** Training textures are separate from the four test photos, which is sound. But the same test photos also guided design choices, all clips are H.264, squeezing always uses one averaging filter, and there are no real films or blind viewers. By its own table the rebuild adds 0.28 dB (low) and 0.67 dB (high) on photos, while the look alone loses 1.2 to 3.0 dB.
- **Expected:** Claims tested on unseen real film, several codecs and squeeze methods, with viewers.
- **Actual:** Synthetic scenes, four photos, one-minute device runs.
- **Cause:** Film rights and no device in the workbench.
- **Suggestion:** Next: freeze the code and run a blind five-arm trial on owned or open films, with SSIM, FLIP and dB kept separate by purpose.
- **Alternatives:** VMAF as an extra number only; see reference 1.
- **Effort and risk:** M. Results may show no visible gain; accept that.
- **How to check:** Pre-written pass rule, hidden order, held-out clips.
- **Depends on:** Five-PNG export in Test Lab
- **Needs a device:** Required
- **Already known:** Limits partly stated in STEREOVISION_PROGRESS M4 and M5; the repeated use of test photos and single squeeze filter are new
- **Checked again by the lead:** No, one specialist only

### A-14 · P2 · The speed limit checks the rebuild alone, not rebuild plus PRISM

- **Kind:** gap, confidence medium
- **Effect:** A 50 or 60 fps film can be admitted even though both passes may not leave room for the decoder.
- **Where:** `picture/stereo/StereoRebuild.kt:85,130-138`
- **Evidence:** Recorded on the Pad: Balanced 6.37 ms, Lite 2.57 ms. The notes put PRISM at about twice Balanced, in software. That suggests roughly 15 ms for Lite plus PRISM in a 16.7 ms frame. This is an estimate across different methods, not a measurement.
- **Expected:** Admission covers the work that really runs together.
- **Actual:** Lite is allowed at 60 fps because it stays under 5 ms.
- **Cause:** The test was built for one pass.
- **Suggestion:** First measure both passes live at 24 and 60 fps. Then decide on one joint test.
- **Alternatives:** Refuse the rebuild above 30 fps until measured.
- **Effort and risk:** M. A joint test needs care on tile-based GPUs.
- **How to check:** Live timing and drop share, both passes, 24/30/60 fps.
- **Needs a device:** Required
- **Already known:** STEREOVISION_PROGRESS M4.4 and M4.6 (joint test listed as future); the 60 fps case is new
- **Checked again by the lead:** No, one specialist only

### B-01 · P2 · A 2D film is treated as a 3D film after the glasses are switched from 3D to 2D

- **Kind:** confirmed defect, confidence high
- **Effect:** On devices that remove and re-add the display, the 2D film stays paused and the glasses ask the user to go back to 3D.
- **Where:** `glasses/display/CineVaultExternalComposeRenderer.kt:506-511`; `VideoPlayerScreen.kt:515-525`; `glasses/continuity/ResumeAfterReconnect.kt:22-28`; `glasses/display/GlassesDisplay3d.kt:87-89`
- **Evidence:** dismiss() sets wanted3dOnReconnect whenever the display was wide and a player exists; only HDR/DRM is excluded. waitingFor3d then makes shouldPlay return false. No check of sourceMode or packing exists on this path.
- **Expected:** ResumeAfterReconnect's own comment says only a 3D film waits. A 2D film should resume.
- **Actual:** The 2D film stays paused until Play is pressed or the glasses return to 3D; the return-to-3D prompt shows for 15 seconds.
- **Cause:** The desired-3D flag records the screen shape, not the film's layout.
- **Suggestion:** Set the flag only if the film's effective layout was side-by-side or top/bottom.
- **Alternatives:** Pass a filmIs3d value to shouldPromptReturnTo3d and to waitingFor3d.
- **Effort and risk:** S. Low. Read the layout before the HUD state is reset.
- **How to check:** JVM test for 2D film, 3D to 2D reconnect: resumes, no prompt. Repeat for SBS: waits.
- **Needs a device:** Xiaomi Pad 7: 2D film, glasses 3D to 2D. Look for 'desired3d=true' with mode=NORMAL_2D.
- **Already known:** related to B13-11 (PRISM_PROGRESS.md:66), which fixed resume but not this case
- **Checked again by the lead:** No, one specialist only

### B-02 · P2 · Global '3D Off' silently overrides a confirmed Half-SBS choice

- **Kind:** confirmed defect, confidence high
- **Effect:** The pad highlights Half SBS and says 'Confirmed 3D' while the film stays flat in both eyes.
- **Where:** `glasses/stereo/TechnicalMedia.kt:23-34`; `SettingsScreen.kt:573-580`; `glasses/AppCinemaVoidPad.kt:143-171`; `glasses/PlatinumPad.kt:87-89`
- **Evidence:** resolved() returns NORMAL_2D first when the saved global choice is OFF. The 3D Cinema panel never reads StereoModePrefs.choice and instead advises selecting an SBS layout that is already selected.
- **Expected:** Either the per-film choice wins, or the panel says 3D is off in Settings with a button to turn it on.
- **Actual:** Panel and picture disagree with no explanation.
- **Cause:** A global veto has no presence in the per-film panel.
- **Suggestion:** In the panel, show '3D is off in Settings' with 'Turn on' when choice is OFF.
- **Alternatives:** Let an explicit per-film layout win over Off.
- **Effort and risk:** S. Low.
- **How to check:** Unit test the panel state text for OFF plus HALF_SBS; trace 'global=OFF packing=HALF_SBS'.
- **Needs a device:** Settings state on the owner's device.
- **Checked again by the lead:** Yes, in the source

### B-03 · P2 · Eye Swap on a network film reverses the eyes of other films

- **Kind:** confirmed defect, confidence high
- **Effect:** Later 3D films with no swap choice of their own open with left and right reversed, which ruins depth and is uncomfortable.
- **Where:** `glasses/stereo/StereoModePrefs.kt:113-115`; `glasses/stereo/StereoModePrefs.kt:140-146`; `glasses/stereo/EyePresentation.kt:5-10`; `picture/PictureShader.kt:82-83`
- **Evidence:** swapPreferenceKey is null for smb, http and similar paths. setSwapEyes then writes the global default key, and bindTitle uses that default for any film without its own value.
- **Expected:** Swapping a stream affects that viewing only.
- **Actual:** The global default changes and persists.
- **Cause:** titleKey ?: SWAP_KEY treats 'no safe key' as 'change the default'.
- **Suggestion:** When a film is bound but has no key, keep the swap in memory only.
- **Alternatives:** Store under a credential-free hash of the source.
- **Effort and risk:** S. Low.
- **How to check:** JVM/Robolectric test: bind smb path, swap, bind local path, expect not swapped.
- **Needs a device:** Owner's swap state. Trace field 'swap='.
- **Checked again by the lead:** Yes, in the source

### B-04 · P2 · Two taps on the 'Display' pill save automatic 3D detection as off, and the film notice then misleads

- **Kind:** UX, confidence high
- **Effect:** With detection off, every 3D film on glasses in 3D mode is laid out as one flat frame across both eyes, and it stays that way after restart until turned on again.
- **Where:** `glasses/AppCinemaVoidPad.kt:50-65`; `glasses/AppCinemaVoidPad.kt:173-174`; `glasses/display/GlassesDisplay3d.kt:39`; `glasses/display/GlassesDisplay3d.kt:52-59`; `glasses/display/GlassesWindowRepair.kt:37-38`; `PlayerVideoSurface.kt:85-88`; `PlayerVideoSurface.kt:262-270`; `glasses/stereo/StereoModeChoice.kt:49-54`
- **Evidence:** The pill cycles auto, forced, off. The second tap calls setAutoDetect(false), which is saved. active and surfaceDualEye both need autoDetect, so request.dual is false on a 3840x1080 surface and the window repair is disabled too.
- **Expected:** A per-connection control does not silently disable detection for all later films, or a 3D-shaped screen with detection off shows a warning.
- **Actual:** SBS film is fitted as one small frame, and the notice tells the user to switch the glasses to 3D, which they already are.
- **Cause:** One pill mixes a temporary override with a saved preference, and the measured-surface safety net obeys the same preference.
- **Suggestion:** Make the pad pill temporary (auto/forced/off for this connection). When the screen is 3:1 or wider and detection is off, show 'Detection is off. Turn on'.
- **Alternatives:** Keep the saved choice only in Settings.
- **Effort and risk:** S. Low. Keep an explicit Off in Settings.
- **How to check:** Unit test the pill cycle and the saved value; test notice text for wide screen plus detection off.
- **Needs a device:** Trace line with 'auto=false' and a 3840x1080 surface would show whether the owner hit it.
- **Checked again by the lead:** No, one specialist only

### B-05 · P2 · 'Fill' and 'Original' use the wrong screen shape when glasses are in 2D

- **Kind:** confirmed defect, confidence high
- **Effect:** In 2D mode, Fill doubles a normal 16:9 film instead of leaving it unchanged, and over-crops a 2.40 film. Subtitles near the bottom are pushed off screen.
- **Where:** `glasses/display/ExternalViewportSessionState.kt:46-54`; `PlayerVideoSurface.kt:112`; `glasses/AppCinemaVoidPad.kt:182-184`; `PlayerVideoSurface.kt:321-325`; `glasses/display/ExternalSubtitleFramePolicy.kt:23`
- **Evidence:** outputAspect holds one eye's shape (1.778) and is only updated in dual mode, yet select() doubles it when not dual. Calculated scale: 16:9 gives 2.00 (should be 1.00), 2.40 gives 1.48 (should be 1.35).
- **Expected:** Target is the actual glasses screen, 1.778.
- **Actual:** Target is 3.556.
- **Cause:** The doubling assumed outputAspect would be half the window, but it is not updated in 2D.
- **Suggestion:** Compute the 2D target from viewportWidthPx/viewportHeightPx. For zoom above 100%, keep subtitles in the visible area.
- **Alternatives:** Update outputAspect in both modes and drop the doubling.
- **Effort and risk:** S. Low. Existing ScreenFitTest covers only the pure function, not select().
- **How to check:** Add a test on select(FILL, dual=false) for 16:9, 2.40 and 4:3.
- **Needs a device:** Check subtitles visible at Fill in hardware 2D.
- **Checked again by the lead:** No, one specialist only

### B-06 · P2 · Side-by-side video wider than 4096 px stays black with sound and no message

- **Kind:** confirmed defect, confidence high
- **Effect:** 4K Full-SBS (7680 wide) and large VR180-style files cannot be watched in 3D mode, and the user is not told why.
- **Where:** `picture/PictureController.kt:239-244`; `picture/PictureController.kt:996-998`; `picture/PictureFusionPlanner.kt:60-61`; `PlayerVideoSurface.kt:122-123`; `PlayerVideoSurface.kt:154-180`; `PlayerVideoSurface.kt:369-381`
- **Evidence:** The eye stage refuses width over 4096 or odd widths, but eyeStagePending checks only HDR safety, so it stays true. The mask is drawn, packed is true so no blocked notice is made, and the 8 s timeout is never armed because nothing is installed.
- **Expected:** A clear 'too large for 3D mode' notice and a pause, as for HDR.
- **Actual:** Permanent black picture with audio.
- **Cause:** Two different eligibility rules for the same stage.
- **Suggestion:** Share one eligibility function between planner, applyEffects and eyeStagePending, and show the existing blocked notice for 'too large'.
- **Alternatives:** Downscale before the eye stage after device testing.
- **Effort and risk:** S. Low.
- **How to check:** Unit test eyeStagePending for width 7680 and 4098; expect a notice.
- **Needs a device:** Needs a device that can decode such a file.
- **Checked again by the lead:** No, one specialist only

### B-10 · P2 · No way to watch a 3D film as ordinary 2D from one eye

- **Kind:** gap, confidence high
- **Effect:** On glasses in 2D, or on the tablet, a 3D file shows both squeezed halves.
- **Where:** `glasses/stereo/TechnicalMedia.kt:7-8`; `glasses/stereo/StereoPlaybackPolicy.kt:4`; `PlayerVideoSurface.kt:262-270`; `glasses/stereo/StereoModeChoice.kt:53-54`
- **Evidence:** The '2D' layout means 'treat the whole frame as flat'. No path crops and unsqueezes one eye.
- **Expected:** A 'Watch in 2D (one eye)' choice.
- **Actual:** Only the packed frame is available.
- **Cause:** Never built.
- **Suggestion:** Add a 'One eye, 2D' layout that uses the existing picture pass with one eye region. It also gives a fallback when 3D fails.
- **Alternatives:** Offer it only when a layout is confirmed.
- **Effort and risk:** M. Touches the effect chain; keep HDR untouched.
- **How to check:** GPU test: output equals the left half at the right shape.
- **Needs a device:** Visual check on both devices.
- **Already known:** known:DECEMBER_ROADMAP.md:519 (left open)
- **Checked again by the lead:** No, one specialist only

### C-06 · P2 · Test Lab never makes a 180 s recording and labels real capture failures BLOCKED

- **Kind:** confirmed defect, confidence high
- **Effect:** An encoder or audio failure looks like a test that could not start. The true reason is not copied to the report, which hides evidence needed here.
- **Where:** `glasses/capture/LabEvidence.kt:70-83`; `glasses/capture/TestLab.kt:445-456`; `glasses/capture/TestLab.kt:584-597`
- **Evidence:** recordEvidence stops at 5 s with a 20 s timeout. Any started recording that fails returns 'BLOCKED · recording or screenshot incomplete'. GlassesCapture.status and stage are ignored. A failed preflight also clears results and telemetry.
- **Expected:** BLOCKED means a precondition was missing. FAIL means the recording started and did not finish.
- **Actual:** Both become BLOCKED without a cause.
- **Cause:** Recorder returns no structured outcome to the Lab.
- **Suggestion:** Return an outcome (saved, limit, stage, end reason, seconds). Map precondition to BLOCKED and failure after start to FAIL with the stage. Add an opt-in 90/180 s step.
- **Alternatives:** Copy the last safe status line into the report (S).
- **Effort and risk:** S. A 180 s clip can exceed the Lab's 64 MB file cap, so exclude the video from that ZIP.
- **How to check:** Unit test the mapping with a fake encoder failure.
- **Needs a device:** No for the mapping.
- **Checked again by the lead:** Yes, in the source

### C-07 · P2 · Connecting-output presets run every time a film opens and overwrite that film's saved sound

- **Kind:** confirmed defect, confidence high
- **Effect:** If any connected output has an assigned preset, opening a film can switch Audio Studio on and permanently replace that film's own EQ and effects.
- **Where:** `audiofx/AudioFxController.kt:300-308`; `audiofx/AudioFxController.kt:326-333`; `audiofx/AudioFxController.kt:347-352`; `audiofx/AudioFxController.kt:984-994`; `PlayerSessionLifecycle.kt:42-66`
- **Evidence:** Android sends the full current device list to a newly registered audio device callback. This code treats that list as newly added and calls applyPreset, whose setters write to the bound film. The comment at line 330 says this must not happen. PlayerGlassesMode.kt:88-96 already handles the first callback separately.
- **Expected:** A preset applies only when an output changes during playback.
- **Actual:** It applies at every player start.
- **Cause:** The first callback is not distinguished from a real connection.
- **Suggestion:** Ignore the first callback, as the routing controller does. Apply output presets as a temporary layer, not as writes to the film.
- **Alternatives:** Only skip the first callback (S) and leave persistence for a later decision.
- **Effort and risk:** S. People may rely on presets loading at open. State the new rule.
- **How to check:** Fake-callback test: registration changes nothing, later add applies. Device: assign a speaker preset, hand-tune a film, reopen it.
- **Needs a device:** Useful, not needed to establish the code path.
- **Checked again by the lead:** No, one specialist only

### C-08 · P2 · Auto LUFS reads surround films about 8 dB too quiet, and may measure the wrong track

- **Kind:** confirmed defect, confidence high
- **Effect:** Surround films can be boosted roughly 8 dB more than intended relative to the stereo sound that is heard. Loud scenes may distort.
- **Where:** `subtitles/AutoSyncAudioExtractor.kt:302-312`; `audiofx/StudioStereoDownmix.kt:42-61`; `audiofx/AudioFxController.kt:502-512`; `audiofx/AudioFxController.kt:533-546`
- **Evidence:** The meter averages all six channels equally. Playback uses a weighted stereo fold-down. Calculation: a centre-only signal reads -15.6 dB against -7.7 dB heard, and unrelated left/right reads -12.6 against -4.6. The extractor gets no language, so it takes the first decodable track. The cached result has no track identity.
- **Expected:** Measure the selected track through the same fold-down the listener hears.
- **Actual:** Mono average of the first track, kept for that film.
- **Cause:** A speech-detection extractor is reused as a loudness meter.
- **Suggestion:** Use stereoDownmixMatrix for the measurement, select the playing track and store track identity plus a method version so old results are remeasured.
- **Alternatives:** Label it approximate and cap positive gain near +6 dB until fixed.
- **Effort and risk:** M. Changes loudness people already know. Do not alter the speech extractor's behaviour.
- **How to check:** Synthetic 5.1 and stereo signals with a known level. Two-track film test.
- **Needs a device:** Listening check only for distortion.
- **Already known:** partly LoudnessAnalyzer.kt header (mono approximation). The surround error and track choice are not stated
- **Checked again by the lead:** No, one specialist only

### C-09 · P2 · Storage checks do not cover finishing the file

- **Kind:** confirmed defect, confidence high
- **Effect:** With limited space a long recording runs normally, then fails at the end and is deleted.
- **Where:** `glasses/capture/GlassesCapture.kt:513`; `glasses/capture/GlassesCapture.kt:621`; `glasses/capture/CaptureVideo.kt:55`; `glasses/capture/GlassesCapture.kt:720-727`
- **Evidence:** Only 32 MB is needed to start and 16 MB to continue. Target bitrate gives about 104 MB for 180 s at 1280×720 and 360 MB at 3840×1080. Finalizing writes a second full copy before the first is removed. Gallery saving writes a third.
- **Expected:** Enough space for the chosen length, or an early safe stop.
- **Actual:** Late mux failure and loss of the clip.
- **Cause:** Fixed thresholds ignore bitrate, duration and the second copy.
- **Suggestion:** Before start require about 2.2 × bitrate × limit plus margin. During recording keep free space above the current file size plus margin.
- **Alternatives:** Offer a shorter or smaller recording.
- **Effort and risk:** S. Estimates vary with the encoder, so use the real file size while recording.
- **How to check:** Pure size-policy tests, then a nearly full test device.
- **Needs a device:** Optional.
- **Checked again by the lead:** No, one specialist only

### C-10 · P2 · Errors can blame the wrong part, and the diagnostic copy excludes the largest long clips

- **Kind:** confirmed defect, confidence high
- **Effect:** Evidence for the exact failure being chased may be misleading or missing.
- **Where:** `glasses/capture/GlassesCapture.kt:498`; `glasses/capture/GlassesCapture.kt:549-560`; `glasses/capture/GlassesCapture.kt:766-779`; `glasses/capture/CaptureVideo.kt:61-65`
- **Evidence:** On the original-AAC path the stage remains 'audio-open' while the video encoder starts, so encoder refusal says 'Audio stopped'. Kept diagnostics exclude audio-clock and avc-drain failures. They also stop at 256 MB, while 3840×1080 for 180 s targets about 360 MB, and the screen does not say it was not kept.
- **Expected:** Named encoder stage and an explicit kept/not-kept result.
- **Actual:** Wrong component named, or silent absence.
- **Cause:** Stage is not updated before encoder setup, and the cap was chosen without the 180 s size.
- **Suggestion:** Set stage 'encoder-open' and give it a message. Report 'diagnostic kept / too large / not applicable'.
- **Alternatives:** Keep only first and last segments.
- **Effort and risk:** S. Low. Keep diagnostics private and opt-in.
- **How to check:** Fake encoder refusal on both audio paths. Size-limit test.
- **Needs a device:** No.
- **Checked again by the lead:** No, one specialist only

### D-02 · P2 · DLNA resume fails if the TV has not reported a length yet

- **Kind:** confirmed defect, confidence high
- **Effect:** Handing over a part-watched film can fail and stop the TV although it was playing.
- **Where:** `network/DlnaForegroundOwner.kt:78`; `network/DlnaPlaybackSession.kt:76`
- **Evidence:** After PLAYING is confirmed, a start position of 1 s or more needs seek() to succeed. seek() takes one snapshot and returns false when duration is missing or zero. That ends the handover as FAILED.
- **Expected:** Wait briefly for a length, or use the length the app already has.
- **Actual:** One early reply without a duration aborts the whole handover.
- **Cause:** Single unretried precondition on receiver data.
- **Suggestion:** Poll for position and duration for a few seconds. If seeking still fails, keep playing and say the TV could not resume.
- **Alternatives:** Pass the local duration as a fallback bound.
- **Effort and risk:** S. Low
- **How to check:** Fake RendererControl test: first snapshot has null duration, second is valid.
- **Needs a device:** How often real TVs do this is unknown; needs a TV trace.
- **Checked again by the lead:** No, one specialist only

### D-04 · P2 · TV Home sends focus back to the first poster

- **Kind:** confirmed defect, confidence high
- **Effect:** After opening a film and returning, or after scrolling down and back up, the viewer loses their place.
- **Where:** `tvmode/TvHomeScreen.kt:161`; `MainActivity.kt:1402`
- **Evidence:** The first shelf runs LaunchedEffect(Unit) { requestFocus() } inside a LazyColumn item. It runs again whenever that item re-enters composition. The screen leaves composition on navigation and saves no focus key.
- **Expected:** Focus returns to the last poster.
- **Actual:** Focus jumps to the first poster of the first shelf.
- **Cause:** Initial-focus effect tied to a recyclable list item.
- **Suggestion:** Request initial focus once at screen level and remember the last focused item ID, as RemoteLibraryScreen already does.
- **Alternatives:** focusRestorer on each row.
- **Effort and risk:** S. Low
- **How to check:** Compose test: focus shelf 3, go up; open Detail, go back; assert focus.
- **Needs a device:** Visual check on a TV.
- **Checked again by the lead:** No, one specialist only

### D-05 · P2 · Unknown displays are asked about again after each 2D/3D switch

- **Kind:** confirmed defect, confidence high
- **Effect:** On phones below Android 12, or when Android gives no product identity, the "What did you connect?" card returns after every reconnect and the glasses session stays closed until answered.
- **Where:** `glasses/DisplayChoice.kt:29`; `glasses/DisplayChoice.kt:40`; `glasses/DisplayChoice.kt:60`
- **Evidence:** The choice lives in remember and is saved only when productKey is non-null. A switch that removes the display returns early at displayId null, which discards it. Only RayNeo names are recognised without asking.
- **Expected:** The answer survives a quick reconnect.
- **Actual:** The answer is lost.
- **Cause:** No session-level fallback memory.
- **Suggestion:** Keep the last answer in memory for a quick re-add of a display with the same name, and show that it is an assumption.
- **Alternatives:** Save by display name with lower trust.
- **Effort and risk:** S. A different display plugged in quickly could inherit the answer; keep the window short.
- **How to check:** JVM test of a small reconnect policy.
- **Needs a device:** Which phones return no identity, and which switches remove the display.
- **Checked again by the lead:** No, one specialist only
- **Same issue also found as:** B-11

### E-04 · P2 · 251 text sizes are below the 12 sp minimum

- **Kind:** design debt, confidence high
- **Effect:** The smallest text sits on moving film: pills 9 to 10 sp, seek preview hint 8 sp, clock 11 sp, Picture status 9 to 10 sp.
- **Where:** `PlayerTopIconCluster.kt:494`; `PlayerSeekVisuals.kt:294`; `PlayerSeekDock.kt:104`; `picture/PicturePanel.kt:347`; `PlayerConnectQuickSheet.kt:147`; `PlaybackCompatibilityReportPanel.kt:108`
- **Evidence:** A count of fontSize declarations with a literal under 12 found 251 in 53 files. Largest: Quick Connect 36, SubtitleStudioPill 21, Timing tab 15. CineType.atLeastMin exists but has no caller. Some hits are in code that is no longer reachable.
- **Expected:** 12 sp minimum, as ui/theme/Type.kt states.
- **Actual:** New screens follow it; the player and studios do not.
- **Cause:** No automatic check, and player files keep their own sizes.
- **Suggestion:** Raise player pills and seek text first, then Connect and Picture. Add a CI text scan with a shrinking allow-list.
- **Alternatives:** Map LumenType into CineType so there is one scale.
- **Effort and risk:** M. Medium. Wider labels need E-05 and E-06 first.
- **How to check:** CI scan count, plus font scale 1.3 and 2.0 checks.
- **Depends on:** E-05, E-06
- **Needs a device:** Legibility in the glasses needs a device
- **Checked again by the lead:** No, one specialist only

### E-05 · P2 · Xiaomi Pad 7 in landscape is treated as a small phone

- **Kind:** confirmed defect, confidence high
- **Effect:** The owner's main tablet gets phone-size controls and the phone subtitle profile (16 sp default, not 18). Subtitle size set in portrait is stored separately as 'tablet'.
- **Where:** `PlayerDisplayLayout.kt:38-45`; `PlayerDisplayLayout.kt:84`; `PlayerPillMetrics.kt:16`; `subtitles/Displayprofiles.kt:67-78`
- **Evidence:** isSmallPhone is maxHeight < 760. AGENTS.md gives the Pad 7 as 736 dp smallest width, so landscape height is 736. Pills also use compact = isLandscape, giving 32 dp height and 9 sp on any landscape window. Tests use 1280 x 800 and miss it.
- **Expected:** Size follows the room available: a 1103 x 736 window is roomy.
- **Actual:** Orientation plus a 760 dp cut-off decides.
- **Cause:** The threshold was tuned for portrait phones and reused in landscape.
- **Suggestion:** Use the smaller side: phone under 600 dp. Use compact pills only when height is under 480 dp. Migrate by copying the phone_landscape subtitle values once, so tuned settings are not lost. TV also gets the phone profile; give it the existing TV one (26 sp).
- **Alternatives:** Lower the cut-off to 600 dp only.
- **Effort and risk:** M. Medium. Saved subtitle sizes could appear to change without the copy step.
- **How to check:** Add 1103x736, 736x1103 and 960x540 to PlayerDisplayLayoutTest.
- **Depends on:** Concept C1
- **Needs a device:** Confirm the real window size in the host trace line (w x h dp)
- **Checked again by the lead:** Yes, in the source

### E-06 · P2 · A StereoVision pill is shown on every film, on every device

- **Kind:** UX, confidence high
- **Effect:** An eighth right-hand target that is usually not usable. Its label also sets the width of the whole column and pushes windows left.
- **Where:** `PlayerTopIconCluster.kt:297-325`; `LumenWindow.kt:132-140`
- **Evidence:** The pill is drawn whenever a Picture controller exists, with no 3D or glasses test. The column takes its widest label. Estimated width is 132 dp with STEREOVISION and 98 dp with CONNECT (landscape); in portrait 144 and 107.
- **Expected:** An experimental, off by default tool for confirmed Half SBS films appears when it can matter.
- **Actual:** Always present, including 2D films on a phone.
- **Cause:** The b18 entry point was added without a relevance rule.
- **Suggestion:** Show it when the film has any 3D evidence or the rebuild is running. Otherwise keep it in Picture > Rebuild.
- **Alternatives:** Keep it always, but shorten the label to STEREO.
- **Effort and risk:** S. Low. Picture > Rebuild remains.
- **How to check:** Compose test for 2D, likely 3D and confirmed films.
- **Depends on:** E-01
- **Checked again by the lead:** No, one specialist only

### E-07 · P2 · TV remote: transport and error buttons have no clear focus mark or starting point

- **Kind:** confirmed defect, confidence high
- **Effect:** On a TV it is hard to see which of Back, -10, Play, +10 is selected, and an error panel must be found by trial.
- **Where:** `PlayerBottomTransportDock.kt:151-164`; `PlayerTransportButtons.kt:78`; `VideoPlayerScreen.kt:1099`; `PlayerPlaybackStatusOverlays.kt:301-326`
- **Evidence:** Side pills draw a white ring on focus. Transport buttons use plain clickable with only the default ripple. TvFocusableSlot's note says it was built for this row, but the row no longer uses it. Nothing requests focus when controls appear. The playback error buttons never take focus.
- **Expected:** A strong focus ring everywhere and first focus on Play or Retry.
- **Actual:** Faint focus and no set starting point.
- **Cause:** The focus wrapper was lost when the bottom bar was redesigned.
- **Suggestion:** Add the shared 2 dp ring to transport, focus Play when a TV opens controls, and focus Retry on errors.
- **Effort and risk:** M. Low. TV only.
- **How to check:** Compose key-event tests in TV mode, then a real remote.
- **Depends on:** Concept C6
- **Needs a device:** How visible the ripple is needs a TV
- **Checked again by the lead:** No, one specialist only

### E-09 · P2 · TalkBack users cannot seek, have no labelled way to show the controls, and hear nothing after a wrong PIN

- **Kind:** gap, confidence high
- **Effect:** The seek bar has no value or action, the picture area has no 'Show controls' action, and a wrong PIN is only a shake with unnamed delete and fingerprint keys.
- **Where:** `PlayerSeekVisuals.kt:99-130`; `PlayerPlaybackGestureLayer.kt:432-451`; `profiles/ProfileGate.kt:109`; `profiles/ui/ProfileKit.kt:239`
- **Evidence:** CinematicSeekBar is a Canvas with pointerInput only. LumenSlider in the same app does expose range and setProgress. No code reads Android's recommended timeout. No heading() is used in the app and only one live region exists (recording clock).
- **Expected:** Seek bar reads 'Position, 12 minutes of 2 hours' and can be adjusted.
- **Actual:** Silent Canvas.
- **Cause:** Gesture-first player without a semantics layer.
- **Suggestion:** Add range, state text and setProgress to the bar. Add a click label 'Show controls' to the surface. Use Android's recommended timeout. Show 'That PIN is not right' as announced text and name the two keys.
- **Effort and risk:** M. Low
- **How to check:** Compose semantics tests, then a TalkBack pass.
- **Needs a device:** What TalkBack does on a double tap over the bare surface needs a device
- **Checked again by the lead:** No, one specialist only

### E-10 · P2 · Phone portrait: Record Trace disappears and the Cinema Void header overlaps

- **Kind:** confirmed defect, confidence high
- **Effect:** On a phone the third Capture tile gets no width, so tracing cannot be started there. The pad header's title and clock run into each other.
- **Where:** `glasses/capture/CapturePanel.kt:131-156`; `glasses/capture/CapturePanel.kt:189`; `glasses/CinemaVoidHeader.kt:73-84`
- **Evidence:** Three fixed 198 dp tiles plus gaps need 618 dp in one Row that does not wrap or scroll sideways. A 392 dp phone has 360: tile two gets about 150 and tile three 0. The header draws left and right text in one Box with no shared width; estimated 200 + 227 dp against 368.
- **Expected:** Everything fits or wraps.
- **Actual:** Fits from about 650 dp upwards.
- **Cause:** Both were sized for the tablet.
- **Suggestion:** Use a wrapping row, or three full-width 72 dp rows under 650 dp. On narrow pads drop the date.
- **Alternatives:** Scroll the tiles sideways (hides Trace again).
- **Effort and risk:** S. Low
- **How to check:** Layout test at 392 dp, screenshot on the Vivo.
- **Depends on:** Concept C9
- **Needs a device:** Header overlap size depends on language and clock format
- **Checked again by the lead:** No, one specialist only

### E-11 · P2 · The playback error panel gives the same two buttons for every problem

- **Kind:** UX, confidence high
- **Effect:** The message often names a fix the panel does not offer, such as reconnecting, or a 'playback report' with no link to it.
- **Where:** `PlayerPlaybackStatusOverlays.kt:265-328`; `PlaybackErrorFormatting.kt:93-112`
- **Evidence:** Buttons are Back and Retry (or Retry without FX) for all codes. Unspecified read errors show the raw system cause. The newer CineExperiencePanel, used for stalls, already supports steps and more actions. Retry and Back are about 36 dp high.
- **Expected:** Say what happened, that the position is kept, and offer the matching next step.
- **Actual:** One generic box titled 'Playback Error'.
- **Cause:** The error box predates the shared panel.
- **Suggestion:** Move it to CineExperiencePanel with a small action per error family and a Details link to the playback report.
- **Alternatives:** Keep the box and add only 'Details'.
- **Effort and risk:** M. Low. Do not claim damage or a fix that is not known.
- **How to check:** Table test: each error family has a title and at least one relevant action.
- **Depends on:** Concept C7
- **Checked again by the lead:** No, one specialist only

### E-12 · P2 · Window and pill glass is too thin for small text over a bright scene

- **Kind:** UX, confidence high
- **Effect:** Grey 12 sp text in a rail window falls to 2.3:1 over white film, and pill labels to 2.3:1.
- **Where:** `LumenWindow.kt:214`; `ui/theme/Color.kt:36`; `ui/theme/Color.kt:55`
- **Evidence:** Computed worst case over pure white: window fill 62% gives TextBright 5.1, TextMuted 2.3, Rose 2.1. Pill fill 40% gives TextBright 2.3, before its colour wash. Over mid-grey film the window gives 10.7 and 4.9. There is no shade behind the controls. TextFaint is 3.7:1 even on the app background and is used for file names and hints.
- **Expected:** 4.5:1 for small text.
- **Actual:** Passes on dark scenes, fails on bright ones.
- **Cause:** Opacity chosen on dark frames.
- **Suggestion:** Window fill 0x9E to 0xCC (80%): TextMuted rises to 4.6. Pill fill to 72% or more: TextBright 6.3. Keep the amber look. Replace TextFaint with TextMuted for anything that must be read.
- **Alternatives:** Soft top and bottom shade only while controls are visible.
- **Effort and risk:** S. Low. Slightly less film shows through.
- **How to check:** Contrast unit test over white, grey and black.
- **Needs a device:** Judge the look on a snow or sky scene
- **Checked again by the lead:** No, one specialist only

### E-13 · P2 · Switches are announced without a name and look different per studio

- **Kind:** gap, confidence high
- **Effect:** TalkBack reads 'ON, switch' apart from its title. Off is red in Settings only.
- **Where:** `SettingsScreen.kt:1303-1326`; `ui/theme/CineComponents.kt:212-216`; `LumenWindow.kt:320`; `picture/PicturePanel.kt:452-462`
- **Evidence:** The click area is the switch alone, not the row. CineToggle uses clickable with a Switch role instead of toggleable. LumenSwitch is 40 x 20 dp and grey when off; Picture, Profiles and Capture each have another style.
- **Expected:** Whole row switches, one name, red off and amber on everywhere.
- **Actual:** Small separate target; five looks.
- **Cause:** Each studio built its own control.
- **Suggestion:** One CineSwitchRow: 48 dp, toggleable row, red off, amber on, ON/OFF text. Use it in all studios.
- **Alternatives:** Fix only the semantics and keep the looks.
- **Effort and risk:** M. Low
- **How to check:** Semantics test: name, role and state on one node.
- **Checked again by the lead:** No, one specialist only

### E-14 · P2 · Controls close 9 seconds after they open, even while buttons are being used

- **Kind:** confirmed defect, confidence high
- **Effect:** Tapping +10 or Pause near the end of the 9 s makes the bar vanish under the finger. With Quick Connect open the controls hide and come back again and again.
- **Where:** `PlayerAutoHideEffects.kt:54-72`; `VideoPlayerScreen.kt:966`; `PlayerTransportAndSmartControls.kt:240`; `PlayerConnectQuickSheet.kt:116-121`
- **Evidence:** The timer restarts only when its keys change. Buttons set showControls to true while it is already true, so nothing restarts. Connect and Picture are not in the open-menu list. Connect sets showControls true every 1.5 s, which undoes the hide after it has happened.
- **Expected:** 9 s after the last touch or key, and never while a window is open.
- **Actual:** 9 s after opening, except for listed menus, scrubbing and the glasses pad.
- **Cause:** The timer is keyed on state, not on user activity, and newer windows were not added to the list.
- **Suggestion:** Add one activity counter raised by every button and remote key, and use the panel-open value the player already computes.
- **Alternatives:** Keep the controls up while paused as well.
- **Effort and risk:** S. Low. Keep the glasses timer behaviour, which already uses an activity key.
- **How to check:** Fake-clock test: press at 8 s, still visible at 16 s. With Connect or Picture open, never hides.
- **Depends on:** E-09 for the recommended timeout
- **Needs a device:** The size of the flicker needs a quick look on the tablet
- **Checked again by the lead:** Yes, in the source

### F-09 · P2 · PRIVACY.md no longer describes the app

- **Kind:** gap, confidence high
- **Effect:** The published promise is incomplete, which matters most for a privacy-first app and for any store listing.
- **Where:** `PRIVACY.md:3`; `PRIVACY.md:49-62`; `PRIVACY.md:126-128`; `TraktSync.kt:45-46`; `network/CineVaultNearbyRuntime.kt:82`; `sync/WifiPairing.kt:156`; `app/build.gradle.kts:188-195`
- **Evidence:** The text is dated 16 Nov 2026. It omits Trakt, Jellyfin, Emby, WebDAV, SFTP, DLNA, Cast, Nearby sharing, Wi-Fi and folder sync, profiles with a stored PIN check value, and the Google QR scanner. It calls SMB the only server type.
- **Expected:** Every destination and stored secret is listed.
- **Actual:** Several are missing, and the claim of no analytics SDKs is not checked against what Google's ML Kit, scanner and Cast libraries report themselves.
- **Cause:** Policy not updated with the December features.
- **Suggestion:** Update the table and storage list, and quote Google's own disclosure for ML Kit, the scanner and Cast.
- **Alternatives:** Ship a smaller build without Google libraries.
- **Effort and risk:** S. None to code.
- **How to check:** Checklist comparing network hosts and stores in code with the document at each release.
- **Depends on:** Google disclosure page not read (see references)
- **Checked again by the lead:** No, one specialist only

### F-10 · P2 · GPL obligations: closed Google libraries are combined with a GPL decoder, and notices are not shown in the app

- **Kind:** gap, confidence medium
- **Effect:** A distribution question to settle before any public release. This is not legal advice.
- **Where:** `app/build.gradle.kts:188`; `app/build.gradle.kts:191-195`; `app/build.gradle.kts:220`; `SettingsScreen.kt:936`; `README.md:368-384`
- **Evidence:** README states the FFmpeg decoder is GPL-3.0. The same APK links ML Kit, the Play services code scanner and Cast. Licence files are in assets, but no screen opens them, and the About page names only Media3.
- **Expected:** All parts can be conveyed together under GPL-3.0, and users can read the notices and find the source.
- **Actual:** The combination is undocumented. The owner can add an exception for their own code but not for the Jellyfin decoder.
- **Cause:** Dependencies were reviewed one at a time, not as a combined work.
- **Suggestion:** List every dependency with its licence, add an Open source page, and get a view on the combination.
- **Alternatives:** An LGPL build of FFmpeg, or separate flavours with and without Google libraries.
- **Effort and risk:** M. Changing the decoder could lose DTS or TrueHD support.
- **How to check:** Licence report from the resolved dependency list in CI.
- **Depends on:** Owner decision
- **Checked again by the lead:** No, one specialist only

### F-11 · P2 · A device restored from Android backup keeps the old device's sync identity

- **Kind:** confirmed defect, confidence high
- **Effect:** Old and new devices then never see each other: folder sync overwrites the same file and Wi-Fi discovery ignores the other as itself.
- **Where:** `sync/SyncStores.kt:266-269`; `sync/FolderSync.kt:26`; `sync/FolderSync.kt:106-117`; `sync/WifiPairing.kt:319-320`; `app/src/main/res/xml/data_extraction_rules.xml:18-34`
- **Evidence:** The id lives in cinevault_sync.xml, which is not excluded. Both sync routes skip anything carrying the device's own id.
- **Expected:** Each installation has its own id.
- **Actual:** Two devices share one. Folder sync reports no other devices found.
- **Cause:** An installation id is treated as ordinary backed-up settings.
- **Suggestion:** Keep the id in no-backup storage and create a new one if it is missing.
- **Alternatives:** Exclude the file in both rule sets.
- **Effort and risk:** S. Existing pairings refer to the old id; keep it on devices that already have it.
- **How to check:** JVM test for id creation, plus a check of the exclusion lists.
- **Depends on:** F-08
- **Needs a device:** A phone-to-phone transfer with folder sync on.
- **Checked again by the lead:** No, one specialist only

### F-15 · P2 · Ownership is spread over process-wide objects, and tests miss the joins where the data defects sit

- **Kind:** design debt, confidence high
- **Effect:** Small changes can affect distant features, and the defects above passed 2,100+ tests.
- **Where:** `VideoPlayerScreen.kt:157-2267`; `MainActivity.kt:545-1585`; `profiles/ParentalPolicy.kt:88-101`; `MainActivitySupport.kt:45-85`; `app/src/test/java/com/sole/cinevault/sync/SyncModelTest.kt:14-74`
- **Evidence:** VideoPlayerScreen is one function of about 2,100 lines. There are 235 top-level objects, 51 files import the film model from the root package, and everything is one Gradle module. No test covers SecurePrefs, SyncStores, ProfileGate or the widget, and no test sends malformed requests to the Nearby server.
- **Expected:** State has one owner per concern, and storage and privacy rules are testable without a screen.
- **Actual:** Privacy is enforced by each screen filtering a shared list, about 70 places in code.
- **Cause:** Fast feature growth in a single module. The single-player design itself is sound: one ExoPlayer builder exists.
- **Suggestion:** Take the small steps in the lane report: tests first, then one VisibleLibrary owner, then move code by package. No rewrite.
- **Alternatives:** Leave the player alone and do only the privacy and storage steps.
- **Effort and risk:** L. Player extraction can disturb behaviour that passed physical tests; do it last.
- **How to check:** Coverage gate per package for sync, profiles and network.
- **Depends on:** Lanes on player and glasses
- **Needs a device:** Repeat the passed b18 checks after any player extraction.
- **Already known:** known in part: AGENTS.md, earlier audits of VideoPlayerScreen size
- **Checked again by the lead:** No, one specialist only

### G-04 · P2 · Heavy library work runs on the main thread

- **Kind:** confirmed defect, confidence high
- **Effect:** Jank that grows with library size: on Home every few seconds, and through the whole first scan.
- **Where:** `HomeScreen.kt:118`; `HomeScreen.kt:137`; `LocalLibraryScanController.kt:33`; `LocalLibraryScanController.kt:96`; `library/PlaybackMemory.kt:123`; `MainActivity.kt:1384`; `LocalVideoLibraryScreen.kt:520`
- **Evidence:** Home runs one database query per library item without remember, and the hero picture index changes every 7 s and redraws that function. The scan runs on the Main dispatcher and, every 8 updates, turns the entire library into JSON there with a new Gson per item; the callback then does it again. 3,000 new items means about 375 rounds, twice.
- **Expected:** One in-memory read; changed rows saved in the background.
- **Actual:** Work is items x redraws on Home and items squared during a scan.
- **Cause:** Database calls inside composition and a full-replace cache save on the caller's thread.
- **Suggestion:** Home: read PlaybackProgressCache inside remember/derivedStateOf. Scan: save only changed rows with one shared Gson on IO, and remove the duplicate save.
- **Alternatives:** Save once at the end: simplest, but a killed scan loses list progress.
- **Effort and risk:** M. Low to medium; keep the atomic final save.
- **How to check:** JVM count of serialised rows; Perfetto trace with 500 and 3,000 items.
- **Needs a device:** Yes, for actual frame cost on Pad 7 and X300 Pro
- **Checked again by the lead:** No, one specialist only

### G-05 · P2 · A scan replaces the library even when a source failed, and undoes edits made while it runs

- **Kind:** confirmed defect, confidence high
- **Effect:** If the NAS is asleep, all its titles vanish until a later good scan. A film deleted during a scan comes back.
- **Where:** `LocalLibraryScanController.kt:61`; `LocalLibraryScanController.kt:72`; `LocalLibraryScanController.kt:96`; `library/VideoScanner.kt:95`; `smb/SmbVideoScanner.kt:115`; `LocalVideoLibraryScreen.kt:357`
- **Evidence:** On share failure only an error banner is set; the saved list is then replaced without that share. scanDeviceVideos swallows its own exceptions, so the controller's error branch cannot run and zero results look like success. Later progress updates publish a copy taken when the scan started.
- **Expected:** Keep the last known items of a source that could not be read; merge updates into the current list.
- **Actual:** Whole-list replace from a snapshot.
- **Cause:** No per-source result and no merge step.
- **Suggestion:** Return success/failure per source, keep old rows for failed sources marked offline, and apply enrichment by path to the current list.
- **Alternatives:** Ask before removing more than a set share of the library.
- **Effort and risk:** M. Medium: truly removed files must still go away after a successful scan.
- **How to check:** JVM tests with a fake failing share, an empty device result and a delete mid-scan.
- **Needs a device:** No. Resume points and matches are stored separately and survive.
- **Checked again by the lead:** No, one specialist only

### G-06 · P2 · Short film titles are treated as personal videos and never matched

- **Kind:** confirmed defect, confidence high
- **Effect:** Up, Her, It, Saw, Rio, RRR, PK and 83 get no poster, leave the Movies page and are not listed by the match checker.
- **Where:** `metadata/MetadataCache.kt:876`; `metadata/MetadataCache.kt:728`; `metadata/MetadataCache.kt:311`; `metadata/MatchAudit.kt:48`
- **Evidence:** A cleaned title under 4 characters returns 'personal'. The item is saved as type local, which later scans and repairs skip. The Python port confirms all eight names.
- **Expected:** A name with a release year or quality tag is a film.
- **Actual:** Saved as 'Personal video' for good. Fix Match by hand does repair one file.
- **Cause:** Length is used as a sign of a camera clip. Any name containing 'camera' is caught too.
- **Suggestion:** Apply the length rule only when there is no year and no release tag; re-check existing local rows once.
- **Alternatives:** Show local items in the match checker.
- **Effort and risk:** S. Low: some clips may trigger one extra search.
- **How to check:** JVM tests for those names and real camera names.
- **Checked again by the lead:** No, one specialist only

### G-07 · P2 · Speech-to-subtitles shifts everything after an unreadable audio piece

- **Kind:** confirmed defect, confidence high
- **Effect:** One failed 4-minute piece makes all later lines up to 4 minutes early, with no warning.
- **Where:** `subtitles/SubtitleGenerationEngine.kt:189`; `subtitles/SubtitleGenerationEngine.kt:281`; `subtitles/AutoSyncAudioExtractor.kt:71`; `subtitles/AutoSyncAudioExtractor.kt:157`
- **Evidence:** Line times come from a running count of samples given to the speech detector. A null or short piece is skipped without adding silence. The extractor also never compares the first decoded timestamp with the requested start.
- **Expected:** Each piece is anchored to its own start time.
- **Actual:** Later times slide by the missing length.
- **Cause:** The code assumes every piece is complete and starts exactly on time.
- **Suggestion:** Feed silence for the missing part, or keep a sample-to-time anchor per piece; report skipped parts.
- **Alternatives:** Reset the detector per piece and add the piece start time.
- **Effort and risk:** S. Low.
- **How to check:** JVM test with a fake extractor returning null for piece 2.
- **Needs a device:** Yes, for how often pieces fail or start off time
- **Checked again by the lead:** No, one specialist only

### G-08 · P2 · Gradual-drift subtitle correction is lost when the film is reopened

- **Kind:** confirmed defect, confidence high
- **Effect:** Subtitles fixed by Auto-Sync or the two-point tool are out of time again the next time the film is opened.
- **Where:** `subtitles/MovieSubtitleMemory.kt:10`; `PlayerVideoSessionInitializationEffect.kt:122`; `subtitles/AutoSyncCoordinator.kt:136`; `subtitles/SubtitleSyncToolsCoordinator.kt:89`
- **Evidence:** The fix is an offset plus a stretch. Per-film memory stores only the offset; opening the film sets stretch to 1.0 and restores the offset.
- **Expected:** Both values come back together.
- **Actual:** Only half of the correction returns.
- **Cause:** The stretch field was never added to the memory.
- **Suggestion:** Save and restore the stretch beside the offset, tied to the chosen subtitle.
- **Alternatives:** Save the corrected file as its own subtitle.
- **Effort and risk:** S. Low; old rows default to 1.0.
- **How to check:** JVM round trip plus render gate test with stretch 0.959.
- **Checked again by the lead:** No, one specialist only

### G-09 · P2 · Auto-Sync cannot fix the frame-rate mismatch it was written for

- **Kind:** gap, confidence high
- **Effect:** 25 to 23.976 fps subtitles on a normal film end in 'inconsistent timing' or a low-quality guess.
- **Where:** `subtitles/AutoSyncEngine.kt:82`; `subtitles/AutoSyncEngine.kt:116`; `subtitles/SubtitleStudioTimingTab.kt:109`; `subtitles/SubtitleSyncToolsCoordinator.kt:90`
- **Evidence:** The comment names this case. That mismatch is 4.27%. In a 2-hour film the first window is centred near 14.5 minutes, already about 37 s off, while the search covers 10 s either way. The manual slider also stops at 10 s, reached after about 4 minutes.
- **Expected:** Common frame-rate ratios are tested first.
- **Actual:** Out of range by design arithmetic.
- **Cause:** Offset is searched before stretch.
- **Suggestion:** Try a short list of stretches (24/25, 23.976/25, 23.976/24 and inverses) before the offset search, and offer them as buttons in Timing.
- **Alternatives:** Widen the search to 120 s: slower and more false matches.
- **Effort and risk:** M. Medium: false positives; keep the confidence gate.
- **How to check:** Offline test with a synthetic speech pattern stretched by each ratio.
- **Needs a device:** Listening check on one real mismatched file
- **Checked again by the lead:** No, one specialist only

### G-10 · P2 · AI subtitles: another title's file can be reused, and files are deleted after 90 days

- **Kind:** confirmed defect, confidence high
- **Effect:** Dual subtitles can show a different film's or show's lines. Long transcriptions disappear even if still in use.
- **Where:** `subtitles/GeneratedSubtitleStore.kt:38`; `subtitles/GeneratedSubtitleStore.kt:56`; `subtitles/GeneratedSubtitleStore.kt:29`; `PlayerSubtitleRuntimeEffects.kt:264`; `MainActivity.kt:125`
- **Evidence:** Files are found by a name prefix in which every non-Latin character becomes '_'. '斗破苍穹 第01集' and '完美世界 第01集' both become '______01_'. 'Avatar' also matches 'Avatar_The_Way...'. Dual uses the first match without checking. Start-up cleaning deletes by file age only.
- **Expected:** Found by the exact video; user-made work kept until the user deletes it or the film.
- **Actual:** Loose prefix match and timed deletion.
- **Cause:** Name used as identity; generated work treated as a cache.
- **Suggestion:** Put a path or content hash in the name, as the embedded-subtitle cache already does, and stop timed deletion (or skip referenced files and offer a clean-up button).
- **Alternatives:** Keep a small index table.
- **Effort and risk:** S. Low; keep reading old names, but only on exact base match.
- **How to check:** JVM tests for both name pairs and for a 91-day-old referenced file.
- **Checked again by the lead:** No, one specialist only

### G-11 · P2 · Non-UTF-8 subtitles are always read as Western European text

- **Kind:** confirmed defect, confidence high
- **Effect:** Chinese (GBK/Big5), Japanese, Russian, Arabic and Greek legacy files show as garbage, and import saves the garbage.
- **Where:** `subtitles/SubtitleTextDecoder.kt:39`; `subtitles/SubtitleImportEngine.kt:178`; `segments/SceneDetectionRunner.kt:132`
- **Evidence:** After the Unicode checks the only fallback is windows-1252. Import rewrites that text as UTF-8, so the original bytes are gone.
- **Expected:** Detect or let the user choose the encoding.
- **Actual:** One fixed guess.
- **Cause:** Single fallback; no language hint or picker.
- **Suggestion:** Score a few candidate charsets by script, using the known subtitle language, and add an 'Encoding' choice in Tracks. Keep the original bytes.
- **Alternatives:** android.icu CharsetDetector (Android 7+, no new dependency).
- **Effort and risk:** M. Low to medium: a wrong guess on short files, hence the picker.
- **How to check:** JVM fixtures in GB18030, Big5, Shift-JIS, windows-1251 and 1256.
- **Checked again by the lead:** No, one specialist only

### G-12 · P2 · Fix Match keeps the old title's ratings and can copy itself to another file

- **Kind:** confirmed defect, confidence high
- **Effect:** A corrected title may show the previous film's IMDb score for good. A same-named file elsewhere can inherit the wrong match.
- **Where:** `metadata/RematchViewModel.kt:236`; `metadata/artworkstudio/ArtworkStudioRepository.kt:211`; `metadata/ManualMatches.kt:67`; `metadata/MetadataCache.kt:262`
- **Evidence:** For films, if OMDb gives nothing the old ratings are kept. For shows, ratings are never changed. Both are then saved as the manual choice, and non-empty ratings are never re-fetched. Separately, a manual match is reused for any file with the same name of 12+ characters; 'Episode 01.mkv' qualifies.
- **Expected:** Ratings cleared on a new match; generic names not shared.
- **Actual:** Old values carried over; name alone is enough.
- **Cause:** Fallback to the current item, and a length test standing in for uniqueness.
- **Suggestion:** Clear ratings whenever the TMDB id changes and look them up again. Require equal size, or a name that is not just an episode marker, before reuse.
- **Alternatives:** Look up OMDb by IMDb id, which the app can already get.
- **Effort and risk:** S. Low. Ash accepted losing a match on file move, so a stricter rule is safe.
- **How to check:** JVM tests: id change clears ratings; two folders with 'Episode 01.mkv'.
- **Checked again by the lead:** No, one specialist only

### G-13 · P2 · Resume point, favourites, history and subtitle memory are lost when a file moves or is renamed

- **Kind:** gap, confidence high
- **Effect:** Tidying folders or moving to an SD card resets progress; old rows are never removed.
- **Where:** `library/PlaybackPositionDatabase.kt:28`; `library/FavoritePathDatabase.kt:20`; `WatchHistoryDatabase.kt:25`; `WatchHistoryHelper.kt:97`; `subtitles/MovieSubtitleMemory.kt:27`; `collections/CustomCollections.kt:30`
- **Evidence:** All of these use the full path as their only key. Only manual matches and artwork have a by-name rescue. Nothing prunes rows for files that disappeared outside the app.
- **Expected:** The same file found at a new path keeps its state.
- **Actual:** Treated as a new film.
- **Cause:** Path is the identity everywhere.
- **Suggestion:** After a successful scan, pair vanished and new paths by size plus the existing 128 KB file hash, then move the rows in one step.
- **Alternatives:** Match on name plus size only: cheaper, slightly weaker.
- **Effort and risk:** M. Medium: never merge two copies; move only when the old file is gone and the match is unique.
- **How to check:** JVM tests for move, rename, copy and ambiguous pairs.
- **Depends on:** G-05 (needs trustworthy scan results)
- **Already known:** Partly: Ash accepted this for Fix Match and artwork (project memory, Dec 2026), not for progress
- **Checked again by the lead:** No, one specialist only

### G-14 · P2 · Every scan asks the internet again for data that does not exist, once per episode

- **Kind:** performance, confidence high
- **Effect:** Slow scans on long series and a drained daily ratings allowance, so new films may get no ratings.
- **Where:** `metadata/MetadataCache.kt:275`; `metadata/MetadataCache.kt:262`; `metadata/MetadataCache.kt:543`; `metadata/MetadataCache.kt:678`
- **Evidence:** An item is 'incomplete' while director or ratings are empty. Shows without a listed creator, or without ratings, stay incomplete forever, and the lookup repeats per file, not per show. A first lookup makes about four calls per episode. Ratings are searched by title, and for shows without a year.
- **Expected:** Remember 'nothing found' for some days and fetch show data once.
- **Actual:** Repeated on every scan.
- **Cause:** No negative cache and no per-show cache.
- **Suggestion:** Store a last-tried time and share one show result within a scan; use the IMDb id for ratings.
- **Alternatives:** Only a retry cool-down, as artwork already has.
- **Effort and risk:** M. Low.
- **How to check:** Fake API test: 200 episodes should make 1 show call and 1 ratings call.
- **Needs a device:** Needs a keyed build to see real limits. The provider's daily limit was not checked in this audit.
- **Checked again by the lead:** No, one specialist only

### G-15 · P2 · Automatic subtitle download can pick a different film or episode

- **Kind:** confirmed defect, confidence high
- **Effect:** Wrong subtitles load and use up download quota. Only affects people who switched auto-download on (it is off by default).
- **Where:** `subtitles/OpenSubtitlesClient.kt:507`; `subtitles/OpenSubtitlesClient.kt:554`; `PlayerVideoSessionInitializationEffect.kt:347`; `subtitles/SubtitleSyncToolsCoordinator.kt:165`
- **Evidence:** If the file hash finds nothing, the title is shortened to its first two words and the first result is taken. Season and episode are not sent as filters and nothing is compared. The Dual feature's own comment says title-only results must not be trusted.
- **Expected:** Check title, year and episode; otherwise say nothing suitable was found.
- **Actual:** First hit wins.
- **Cause:** Fallback favours finding something over finding the right thing.
- **Suggestion:** Send season, episode and TMDB id, drop the two-word attempt, and reject results that do not match.
- **Alternatives:** Show the best three and let the person tap one.
- **Effort and risk:** S. Low.
- **How to check:** Fake provider test: 'The Lord ...' and an S01E05 file.
- **Needs a device:** Provider results need a keyed build
- **Checked again by the lead:** No, one specialist only

### B-08 · P2 · A saved Half-SBS confirmation may be lost after a reboot or storage remount

- **Kind:** hypothesis, confidence medium
- **Effect:** A confirmed film could reopen as Auto (flat) and StereoVision would become ineligible.
- **Where:** `mediainfo/MediaInspector.kt:33-39`; `glasses/stereo/StereoModePrefs.kt:39-43`; `glasses/stereo/StereoModePrefs.kt:120-134`
- **Evidence:** The revision includes device number, inode and change time as well as size and modified time. A mismatch returns AUTO. Device numbers of virtual or removable storage are not guaranteed stable.
- **Expected:** An unchanged file keeps its confirmation.
- **Actual:** Any change in those identifiers discards it.
- **Cause:** The fingerprint mixes file content identity with mount identity.
- **Suggestion:** Log which field changed (no values), then drop the device number, or re-accept when size, modified time and a small content hash all match.
- **Alternatives:** Hash the first and last blocks.
- **Effort and risk:** S. Loosening too far could accept a replaced file.
- **How to check:** On device: confirm, reboot, reopen; compare. Reinsert SD/USB and repeat.
- **Needs a device:** Required. Trace 'packing=HALF_SBS' before and 'packing=AUTO' after reboot.
- **Checked again by the lead:** No, one specialist only

### B-09 · P2 · The packed 3D frame shape can be fixed from an old window size

- **Kind:** hypothesis, confidence low
- **Effect:** Both eye pictures could land in a centred box, causing crossed or doubled images.
- **Where:** `PlayerVideoSurface.kt:107-114`; `picture/PictureController.kt:288-302`; `picture/PictureShader.kt:53-60`; `glasses/display/MonoEyeVideoEffect.kt:44-54`; `glasses/display/GlassesDisplay3d.kt:77-83`
- **Evidence:** The display mode can report 3840x1080 before the window is resized. project() then stores 1920/1080/2 = 0.889, clamped to 1.0, giving a 2160x1080 output. A later correct size updates outputAspect but setMonoEyeOutput returns early, so the pass is not resized.
- **Expected:** The output shape is refreshed when the surface shape changes, or installation waits for a 3:1 surface.
- **Actual:** No reinstall on shape change.
- **Cause:** Shape is not part of the 'already installed' comparison.
- **Suggestion:** Skip projection while dual is set but the measured surface is narrower than 3:1 (unless forced), and include the shape in the early-return check.
- **Alternatives:** Re-read the shape on first frame.
- **Effort and risk:** S. An unnecessary restart if sizes flicker; debounce it.
- **How to check:** Unit test: dual=true with 1920x1080 then 3840x1080 must reinstall once.
- **Needs a device:** It heals itself if the window is resized before the first processed frame. Settled by comparing 'eye stage sbs output=' with 'surface=' in the trace. Most likely on a device that keeps the same display ID.
- **Already known:** same symptom family as the b4/b5/b8 geometry faults; this path not found registered
- **Checked again by the lead:** No, one specialist only

### C-11 · P2 · Stopping while the recording is paused can fail on slow Full captures

- **Kind:** hypothesis, confidence medium
- **Effect:** If one Full Experience frame takes over 120 ms, pausing and then stopping can report diverged clocks and discard the clip.
- **Where:** `glasses/capture/GlassesCapture.kt:583-589`; `glasses/capture/RecordingPcm.kt:217-231`; `glasses/capture/MovieSound.kt:102`
- **Evidence:** Pause advances audio to the pause moment but adds no video frame. Final check allows 120 ms between last picture and audio end. Normal Stop has no such gap. Full capture copies and combines large bitmaps on the CPU.
- **Expected:** Stop while paused always finalizes.
- **Actual:** Depends on the time of one frame.
- **Cause:** The two tracks end at different points after pause.
- **Suggestion:** End both tracks at the last accepted picture, or draw the last picture again at the pause time.
- **Alternatives:** Trim audio to the last picture.
- **Effort and risk:** S. Must keep resume timing exact.
- **How to check:** Inject a 150 ms frame, pause, stop. Device: 3840×1080 Full, pause, stop ten times.
- **Needs a device:** Yes, for real frame time.
- **Checked again by the lead:** No, one specialist only

### C-12 · P2 · Closing Picture-in-Picture may leave film sound playing

- **Kind:** hypothesis, confidence medium
- **Effect:** The film could continue as sound only after the small window is closed.
- **Where:** `MainActivity.kt:253-297`; `MainActivity.kt:310-313`
- **Evidence:** onStop pauses only when not in PiP. If Android calls onStop before reporting that PiP ended, pause is skipped, and the later PiP callback only updates a flag.
- **Expected:** Closing PiP pauses and saves position.
- **Actual:** Possible continued playback.
- **Cause:** The callback order is assumed.
- **Suggestion:** When PiP becomes false and the lifecycle is no longer STARTED, pause.
- **Alternatives:** None needed.
- **Effort and risk:** S. Do not pause when PiP expands to full screen.
- **How to check:** Device: enter PiP, close with X, check sound and notification. Repeat with expand and lock.
- **Needs a device:** Yes, this decides it.
- **Checked again by the lead:** No, one specialist only

### D-06 · P2 · Cast "Return to device" can refuse when the TV has already stopped

- **Kind:** hypothesis, confidence medium
- **Effect:** After a film ends or the TV hits an error, the user may see "TV stop not confirmed" and must disconnect Cast instead.
- **Where:** `casting/CastSessionOwner.kt:549`; `casting/CastSessionOwner.kt:586`; `PlayerConnectQuickSheet.kt:251`
- **Evidence:** returnToLocal always sends client.stop() and treats a failed result as not stopped. The idle state is already known and used for the position, but not to skip the command.
- **Expected:** An idle receiver counts as stopped.
- **Actual:** Result depends on how the receiver answers stop while idle.
- **Cause:** Confirmation uses only the command result.
- **Suggestion:** If the owned media is idle with a finished, cancelled or error reason, return at once without the command.
- **Alternatives:** On failure, re-read status and accept idle.
- **Effort and risk:** S. Must not accept idle from another sender.
- **How to check:** Unit test plus one real run: let a short clip end, then return.
- **Depends on:** Cast device
- **Needs a device:** Yes: Chromecast or Google TV.
- **Checked again by the lead:** No, one specialist only

### D-07 · P2 · DLNA offer lacks seek hints that strict TVs may need

- **Kind:** hypothesis, confidence medium
- **Effect:** Some TVs may reject the film or refuse seeking, which also breaks resume (D-02).
- **Where:** `network/DlnaMediaHandover.kt:36`; `casting/CastMediaResponse.kt:39`; `casting/CastReceiverMedia.kt:53`
- **Evidence:** protocolInfo ends with a wildcard, responses carry no DLNA content-feature headers, and the address has no file extension.
- **Expected:** Range support advertised the DLNA way.
- **Actual:** Only a standard HTTP range header is sent.
- **Cause:** Minimal metadata.
- **Suggestion:** Advertise byte-range operation in protocolInfo and the matching response headers; consider an extension on the address.
- **Alternatives:** Per-TV fallback after a first failure.
- **Effort and risk:** S. Wrong profile names can be worse than none; advertise only what is true.
- **How to check:** Compare current and extended metadata on the same TV.
- **Depends on:** Real DLNA TV
- **Needs a device:** Yes: Samsung and one other brand.
- **Checked again by the lead:** No, one specialist only

### E-08 · P2 · TV remote may move two places per press on several screens

- **Kind:** hypothesis, confidence medium
- **Effect:** Settings, Detail, Library, Search and some dialogs could skip items.
- **Where:** `SettingsScreen.kt:229-241`; `DetailScreen.kt:348`; `LocalVideoLibraryScreen.kt:663`; `tvmode/TvFocusableSlot.kt:71-94`
- **Evidence:** These screens call moveFocus on key UP and let key DOWN pass. Android and Compose normally move focus on key DOWN already. In addition TvFocusableSlot is focusable and wraps a clickable that is also focusable, so one item may be two stops. The two effects could cancel each other.
- **Expected:** One press, one item.
- **Actual:** Not provable from source.
- **Cause:** Manual focus moves were added on top of the built-in ones.
- **Suggestion:** Log focus on an Android TV emulator for 10 presses. If doubled, remove the key UP handlers and make the wrapper the only focus stop.
- **Effort and risk:** M. Medium. Removing only one half could make it worse.
- **How to check:** Emulator focus trace on Settings and on TV Home, which has neither pattern.
- **Needs a device:** Yes. TV or emulator
- **Checked again by the lead:** No, one specialist only
- **Same issue also found as:** D-03

### A-11 · P3 · The visual check's grain and animation limits are not calibrated

- **Kind:** gap, confidence medium
- **Effect:** Only with the experimental switch on: detailed clean footage may be called grainy, and a soft clean shot may count as animation.
- **Where:** `picture/PictureSourceQuality.kt:35-44`; `picture/visual/PictureFrameAnalysis.kt:66-95`; `picture/visual/PictureFrameAnalysis.kt:273-298`
- **Evidence:** My port was run on six free photos at 256 × 144. With no grain added, 3 of 6 already passed the heavy-grain limit of 0.009. One clean flower photo voted Animation. Real frames and Android's scaler may differ. The unit tests use generated pictures.
- **Expected:** Grain means grain, and clean live action stays undecided, as the comment says.
- **Actual:** Texture left after shrinking counts as grain.
- **Cause:** Thresholds are starting points, as the source itself states.
- **Suggestion:** Keep it off by default. Calibrate on 30 to 50 labelled titles, report a confusion table, and measure grain at full size.
- **Alternatives:** Hide the grain result until calibrated.
- **Effort and risk:** M. Low while experimental.
- **How to check:** Held-out titles, with errors per class and an undecided rate.
- **Depends on:** Legal local test clips
- **Needs a device:** Yes: frames as Android delivers them
- **Checked again by the lead:** No, one specialist only

### A-12 · P3 · The visual check ignores your confirmed 3D layout

- **Kind:** confirmed defect, confidence high
- **Effect:** A confirmed Half SBS film without a marker in its name is analysed as one flat picture holding both squeezed eyes.
- **Where:** `picture/visual/PictureVisualAnalysisEffect.kt:96-103`; `glasses/stereo/StereoModePrefs.kt:31`
- **Evidence:** layoutNow reads only the file name and size. It never reads packingFor(path) or container signalling. The wrong layout is also part of the cache key.
- **Expected:** The confirmed layout wins, as in playback.
- **Actual:** Squeezed eyes double sideways gradients, the exact problem the b8 correction was meant to remove.
- **Cause:** A second, older layout decision.
- **Suggestion:** Use the player's resolved packing and wait for the file revision lookup.
- **Alternatives:** Skip the check on any film marked 3D.
- **Effort and risk:** S. Low; experimental and off by default.
- **How to check:** Confirmed file with a plain name: expect SIDE_BY_SIDE.
- **Needs a device:** not needed to confirm; device check after a fix
- **Checked again by the lead:** No, one specialist only

### A-15 · P3 · Anime enlargement depends on what was known when the chain was set up

- **Kind:** design debt, confidence medium
- **Effect:** Choosing Anime during a film does not enlarge it until the chain is set up again, usually on reopening.
- **Where:** `picture/PictureController.kt:619-643`; `picture/PictureController.kt:554-560`; `picture/PictureController.kt:997-1034`
- **Evidence:** setContent and late classification refresh shader values only. Enlargement is fixed in installPipeline. If the library answer or surface size arrives after the chain, a confirmed anime also stays unenlarged. Avoiding mid-film restarts is deliberate, and the status line honestly says "Enhanced, not enlarged".
- **Expected:** The viewer learns when enlargement will start.
- **Actual:** The state is correct but gives no next step.
- **Cause:** One-time chain design.
- **Suggestion:** Add a short hint: "Enlargement starts next time you open this title".
- **Alternatives:** Reinstall at a pause, with consent.
- **Effort and risk:** S. Automatic restarts cause a rebuffer.
- **How to check:** Trace of install time against classification time.
- **Needs a device:** Yes, for how often the late case happens
- **Checked again by the lead:** No, one specialist only

### B-13 · P3 · Side-by-side HDR films that are not 16:9 are stretched in 3D mode, with no notice

- **Kind:** confirmed defect, confidence high
- **Effect:** A 2.40 HDR Half-SBS film looks about 1.35 times too tall, and Eye Swap is unavailable.
- **Where:** `PlayerVideoSurface.kt:154-180`; `PlayerVideoSurface.kt:205`; `PlayerVideoSurface.kt:262-265`; `glasses/stereo/EyePresentation.kt:17-18`; `picture/PictureController.kt:995-998`; `picture/PictureHdrRouting.kt:65-74`
- **Evidence:** HDR cannot use the eye stage, but packed is true for any SBS film, so maskSingleEye is false and the HDR notice and pause never run. The raw frame is stretched to fill 3840x1080, which is right only for 16:9 eyes.
- **Expected:** Correct shape, or a notice that explains the limit.
- **Actual:** Silent stretch.
- **Cause:** The direct HDR path has no per-eye fit.
- **Suggestion:** Show a short 'HDR 3D: shape may be wrong, switch look not available' notice, and fit the surface height to the film when packed without an eye stage.
- **Alternatives:** Leave as is and document it.
- **Effort and risk:** S. Changing surface size must keep each eye centred in its half.
- **How to check:** Test resize choice for HDR SBS 1920x800 and 1920x1080.
- **Needs a device:** Needs an HDR Half-SBS sample.
- **Checked again by the lead:** No, one specialist only

### B-14 · P3 · Four unused or misleading stereo items remain

- **Kind:** design debt, confidence high
- **Effect:** They make the 3D path harder to follow and contradict current behaviour.
- **Where:** `glasses/stereo/StereoPlaybackSession.kt:9`; `glasses/display/CineVaultExternalRenderSession.kt:42`; `glasses/stereo/ExternalStereoRenderPlan.kt:13-14`; `SettingsScreen.kt:582-590`
- **Evidence:** StereoPlaybackSession and CineVaultRenderSessionController have no production users by git grep. forceFillExternalFrame and requiresHardware3dMode are set but never read. Settings labels swap 'SBS / TAB' while its caption says top/bottom only.
- **Expected:** One live path and a correct caption.
- **Actual:** Leftovers and a wrong caption.
- **Cause:** Earlier slices superseded.
- **Suggestion:** Fix the caption now; remove the unused items in a separate cleanup.
- **Effort and risk:** S. Tests reference some of them.
- **How to check:** CI compile and tests.
- **Checked again by the lead:** No, one specialist only

### C-13 · P3 · Automatic sound switching does not recognise glasses over HDMI or LE Audio

- **Kind:** gap, confidence high
- **Effect:** Glasses reported as HDMI and newer Bluetooth LE headphones never get an assigned sound preset.
- **Where:** `audiofx/AudioFxController.kt:73-90`; `glasses/audio/AndroidAudioRouteDiscovery.kt:38-57`
- **Evidence:** Output profiles cover speaker, wired, classic Bluetooth and USB. The routing code separately recognises HDMI and BLE. Profiles also follow what is connected, not the route reported by RoutedOutput.
- **Expected:** One shared device classification based on the real route.
- **Actual:** Two lists that disagree.
- **Cause:** Independent classifications.
- **Suggestion:** Reuse the route kinds and drive presets from RoutedOutput.device. Add a Glasses / HDMI profile.
- **Alternatives:** Add only the missing Android types.
- **Effort and risk:** M. Stored profile names need migration.
- **How to check:** Table test over Android output types.
- **Depends on:** C-07 first
- **Needs a device:** Which type the RayNeo reports.
- **Checked again by the lead:** No, one specialist only

### C-14 · P3 · Unused FFmpeg video rescue pipeline remains in the app source

- **Kind:** design debt, confidence medium
- **Effect:** Extra code to maintain, and it can make readers think an FFmpeg video decoder is available.
- **Where:** `playback/rescue/video/FfmpegVideoRescueRuntimeFactory.kt`; `FfmpegVideoFramePump.kt`
- **Evidence:** Text search finds references to the runtime factory only in its own file and its test. FFmpeg audio rescue is separate and is wired.
- **Expected:** Used, or clearly parked.
- **Actual:** Present with tests, no production entry found.
- **Cause:** An earlier path was not connected.
- **Suggestion:** Remove after a second check for an external native branch.
- **Alternatives:** Move to a research branch.
- **Effort and risk:** S. Could conflict with parked native work.
- **How to check:** Full CI after removal.
- **Needs a device:** No.
- **Already known:** partly DEVICE_COMPATIBILITY.md (no general FFmpeg video decoder guarantee)
- **Checked again by the lead:** No, one specialist only

### D-08 · P3 · Stopping sharing from the notification cannot stop a DLNA TV

- **Kind:** confirmed defect, confidence high
- **Effect:** The TV is not told to stop, and the app shows a live TV session for up to about 30 more seconds.
- **Where:** `casting/CastStreamingService.kt:41`; `network/DlnaPlaybackSession.kt:21`; `network/DlnaForegroundOwner.kt:135`
- **Evidence:** The notification closes the runtime first. Every DLNA command then needs local.media(), which is now null, so Stop is never sent. Status becomes UNKNOWN and fails only after 30 s. Four-hour expiry takes the same path.
- **Expected:** Send Stop, then revoke.
- **Actual:** Revoke first; Stop is impossible.
- **Cause:** Authorization check is shared by streaming and by stopping.
- **Suggestion:** Keep the last issued address for a stop-only identity check, and notify the owner when the service is stopped.
- **Alternatives:** Route the notification action through the owner.
- **Effort and risk:** M. Stop must still check that the TV is playing our address.
- **How to check:** Fake renderer test: close runtime, expect one Stop.
- **Checked again by the lead:** No, one specialist only

### D-09 · P3 · Failed DLNA start leaves the TV holding a dead link

- **Kind:** confirmed defect, confidence high
- **Effect:** If the TV accepts Play but does not confirm within 20 s, it is left buffering or showing an error.
- **Where:** `network/DlnaPlaybackSession.kt:149`; `network/DlnaPlaybackSession.kt:155`
- **Evidence:** start() returns null after Play was accepted and only closes the local server. No session object exists, so a later stop sends nothing.
- **Expected:** Best-effort Stop if the TV still holds our address.
- **Actual:** No Stop.
- **Cause:** Cleanup covers the local side only.
- **Suggestion:** In the finally block, if media was set and the address still matches, send Stop once with a short limit.
- **Effort and risk:** S. Low
- **How to check:** Fake renderer test: accept Play, stay TRANSITIONING.
- **Checked again by the lead:** No, one specialist only

### D-10 · P3 · Both soundtracks can play during DLNA handover

- **Kind:** UX, confidence medium
- **Effect:** The tablet keeps playing while the TV starts from zero and then seeks, so both may be heard.
- **Where:** `VideoPlayerScreen.kt:2087`; `network/DlnaForegroundOwner.kt:78`
- **Evidence:** The local player pauses only once the phase is PLAYING, which follows playback confirmation and a seek allowed up to 12 s. TV Play is sent before the seek.
- **Expected:** One soundtrack.
- **Actual:** Overlap until confirmed.
- **Cause:** Deliberate keep-local-until-confirmed policy.
- **Suggestion:** Keep the policy but mute or pause local once the TV reports PLAYING; restore on failure.
- **Alternatives:** Show a "Starting on TV" state.
- **Effort and risk:** S. A failed handover must restore the original state.
- **How to check:** Trace with one TV.
- **Depends on:** DLNA TV
- **Needs a device:** Yes: audible overlap.
- **Checked again by the lead:** No, one specialist only

### D-11 · P3 · Glasses calibration is filed under the display name, not the model

- **Kind:** gap, confidence high
- **Effect:** Two glasses that Android gives the same generic name would share size and position settings.
- **Where:** `glasses/calibration/GlassesCalibrationIdentity.kt:7`; `glasses/display/ExternalViewportProfilePrefs.kt:13`; `glasses/DisplayChoice.kt:21`
- **Evidence:** The display type is saved by vendor and product key; calibration and viewport use the trimmed display name.
- **Expected:** One identity for both.
- **Actual:** Two different identities.
- **Cause:** The product key came later than calibration.
- **Suggestion:** Use the product key first and the name as fallback; migrate on first match.
- **Effort and risk:** S. Must not lose the current RayNeo calibration.
- **How to check:** JVM migration test.
- **Needs a device:** Names and identities reported by real glasses.
- **Checked again by the lead:** No, one specialist only

### D-12 · P3 · Cast server re-reads encrypted privacy settings for every 64 KB

- **Kind:** performance, confidence medium
- **Effect:** Extra CPU and battery use while streaming high-bitrate films.
- **Where:** `casting/CastMediaServer.kt:115`; `casting/CastSessionOwner.kt:224`; `network/CineVaultNearbyRuntime.kt:400`; `casting/CastLivePrivacy.kt:19`
- **Evidence:** Each chunk resolves the film again. By reading, the Cast path does about six encrypted set reads plus two canonical path lookups per chunk. At 80 Mbit/s that is roughly 150 chunks a second. Cost was not measured.
- **Expected:** Immediate revocation at low cost.
- **Actual:** Immediate revocation by full re-read.
- **Cause:** No revision shortcut.
- **Suggestion:** Check the existing secretVisibilityRevision and profile revision per chunk, and do the full read only when they change or every second.
- **Effort and risk:** S. Must fail closed; keep the revocation test.
- **How to check:** Micro-benchmark and existing revocation tests.
- **Needs a device:** CPU and heat on the tablet.
- **Checked again by the lead:** No, one specialist only

### D-13 · P3 · Browser receiver is not usable by an ordinary owner

- **Kind:** UX, confidence high
- **Effect:** It needs a private DNS name and a trusted certificate installed on the device. Access also ends after 30 minutes, shorter than a film.
- **Where:** `BrowserPanel.kt:32`; `casting/BrowserTls.kt:11`; `casting/BrowserApproval.kt:62`
- **Evidence:** The panel asks for a hostname and certificate. The grant is fixed at 30 minutes and playback stops when it ends.
- **Expected:** A feature the owner can complete, or one that is hidden.
- **Actual:** An expert-only button in Quick Connect.
- **Cause:** Security design without a provisioning path.
- **Suggestion:** Move it behind an Advanced switch. Do not weaken TLS. If kept, tie the grant to film length.
- **Alternatives:** Remove it.
- **Effort and risk:** S. Low
- **How to check:** Owner walkthrough.
- **Already known:** DECEMBER_ROADMAP.md WP09
- **Checked again by the lead:** No, one specialist only

### D-14 · P3 · Cast service starts twice each time a player opens

- **Kind:** performance, confidence medium
- **Effect:** Adds main-thread work when a film opens, even if Cast is never used.
- **Where:** `PlayerConnectQuickSheet.kt:80`; `PlayerTopIconCluster.kt:117`; `casting/CastSessionRuntime.kt:42`
- **Evidence:** The Connect window and the top icon cluster each create a runtime that calls CastContext.getSharedInstance. The window is composed even while closed. The shared context is a singleton, so the second call should be cheaper.
- **Expected:** Start when Connect is opened or a session exists.
- **Actual:** Starts with every player.
- **Cause:** Observer lifetime follows composition.
- **Suggestion:** Use one app-level observer, started after the first frame.
- **Effort and risk:** S. The connected badge must still appear for an existing session.
- **How to check:** Startup trace.
- **Needs a device:** Startup timing on both devices.
- **Checked again by the lead:** No, one specialist only

### D-15 · P3 · Universal Glasses Connect: detection now, switching later

- **Kind:** idea, confidence medium
- **Effect:** Other brands work today only as unknown displays with manual choice.
- **Where:** `glasses/DisplayChoice.kt:17`; `glasses/display/GlassesDisplay3d.kt:66`
- **Evidence:** Of four brands, only VITURE publicly advertises an Android SDK with 2D/3D switching. XREAL documentation is Unity-only, and no official RayNeo or Rokid native switch API was found.
- **Expected:** One honest connection layer.
- **Actual:** RayNeo names hard-coded; no adapter interface.
- **Cause:** Single-model origin.
- **Suggestion:** Build a generic adapter and state model first with no vendor code. Ask VITURE and RayNeo for written terms before any SDK.
- **Alternatives:** Stay manual.
- **Effort and risk:** M. Licence conflict with GPL-3.0 if closed libraries are bundled.
- **How to check:** Fake adapter tests and a simulated display.
- **Depends on:** Vendor terms, owner approval
- **Needs a device:** Yes, per model and firmware.
- **Checked again by the lead:** No, one specialist only

### E-15 · P3 · 'Reduce player motion' leaves several player animations running

- **Kind:** gap, confidence high
- **Effect:** The setting says pulsing and animated pills stop, but the play button, title dot, rating logos and scene marker keep pulsing.
- **Where:** `SettingsScreen.kt:278`; `PlayerTransportButtons.kt:38`; `PlayerNowPlayingVisuals.kt:39`; `PlayerNowPlayingVisuals.kt:107`; `PlayerSeekVisuals.kt:84`
- **Evidence:** These use rememberInfiniteTransition directly, not rememberMotionEnabled. Only 8 files use the shared switch. Home picture change (7 s) and tips (3.2 s) also continue.
- **Expected:** One switch stills all decoration.
- **Actual:** Partly applied.
- **Cause:** Helpers were added only for the new pills.
- **Suggestion:** Replace direct loops with rememberLoop. Apply to Home as well.
- **Effort and risk:** S. Low
- **How to check:** Search check in CI for direct loops outside the helper.
- **Checked again by the lead:** No, one specialist only

### B-12 · P3 · The glasses lifecycle can stop retrying without a trace line

- **Kind:** hypothesis, confidence medium
- **Effect:** After a second unexpected window loss on the same display, the glasses may show Android's mirror until the app is sent to the background and reopened.
- **Where:** `glasses/display/SharedCineVaultExternalRuntime.kt:57-66`; `glasses/display/CineVaultExternalComposeRenderer.kt:108-115`
- **Evidence:** lost - initialLossCount > 1 returns before the trace call. The count resets only when modeState changes, so two losses hours apart also use up the budget.
- **Expected:** Retry budget recovers after stable use, and giving up is logged and visible.
- **Actual:** Silent stop.
- **Cause:** Bounded retry has no time window.
- **Suggestion:** Reset the count after 60 stable seconds, log the stop, and offer 'Reconnect glasses' on the pad.
- **Alternatives:** Count losses per minute.
- **Effort and risk:** S. Avoid a rebuild loop.
- **How to check:** Test two losses 5 minutes apart: still repaired.
- **Needs a device:** Needs a device that drops the window while keeping the display ID.
- **Checked again by the lead:** No, one specialist only

## Suspicions that were dropped

- **A:** The rebuild filter was tested on its own training pictures Why: Fitting uses six other textures; the four photos are kept out. Design choices still saw them.
- **A:** A file name can start the rebuild Why: It needs HALF_SBS saved for this path with a resolved file revision, a local unprotected item and proven SDR.
- **A:** An HDR film can reach the SDR look Why: PQ, HLG and Dolby Vision take the pass-through route and both effects also refuse HDR.
- **A:** A release-group name plus the visual check unlocks anime enlargement Why: The combiner keeps the FILENAME source, which is not eligible.
- **A:** Old saved looks are lost after the format grew Why: Rows with 7, 15 and 16 values all decode. Only going back to b16 loses a 3D Custom row.
- **A:** Grain is too weak to measure after shrinking to 256 pixels Why: My test showed the opposite: texture alone often passes the limit (A-11).
- **B:** Rebuilding the glasses window lets the old window clear the new pointer receiver Why: The old window is dismissed synchronously right after show(), before the new window's first layout pass, by reading of the call order; generation checks protect the shared state.
- **B:** A Half-SBS choice carries over to the next film Why: packingFor and owns compare the path, bindTitle replaces the binding per film, and old unbinds check the epoch.
- **B:** Returning to Auto leaves the 3D layout installed Why: selectPacking raises the generation, project() then asks for a flat copy and the pipeline is reinstalled.
- **B:** A reused display ID keeps a user-disabled session disabled after unplugging Why: A null display clears disabledDisplayId. Only a remove and add merged into one update could miss it.
- **C:** The 180 s end boundary itself is off by one Why: The clock stops below 180,000 ms. Timestamp and mux checks accept up to 180,000,000 us, with 181,000,000 us for copied video.
- **C:** The 360 s wall-clock limit blocks a normal 180 s take Why: It matters only when recording pauses total about 180 s or more.
- **C:** The screen sleeps during a long capture Why: Playback or an active glasses session keeps the screen on while the app is started.
- **C:** Library scanning raises the privacy revision and stops capture Why: Only saving secret film or folder choices raises it.
- **C:** Accepted picture sizes exclude 3840×1080 Why: It is an allowed size if the hardware encoder supports it at 30 fps.
- **C:** Turning off Auto LUFS during analysis still applies the gain Why: The launching effect is keyed to that setting, so the work is cancelled.
- **D:** DLNA return loses the position because the app still thinks the TV owns playback Why: ReceiverTransport reads the phase directly and the phase is set before the callback
- **D:** Cast stays active after Stop sharing in the notification Why: The 2 s watch sees the closed server and ends the session
- **D:** Any LAN device can read a shared film Why: Server checks the receiver address, a 256-bit token, expiry and scope; HTTP being observable is known
- **D:** A hostile DLNA reply can redirect commands to another host Why: Control address must match host, port and scheme; redirects are off
- **D:** Vault or Secret films can be cast Why: Excluded from the list and re-checked on every chunk, failing closed
- **E:** Portrait rail windows run off the left edge of a phone Why: Padding limits the width first, so they shrink to about 226 dp
- **E:** 32 dp pills can only be hit on 32 dp Why: Compose grows small touch areas; with 6 dp gaps the real height is about 38 dp, still under 48
- **E:** Android's 'remove animations' is ignored Why: Compose applies the system animation scale itself; only the in-app switch is incomplete
- **E:** The voice button overlaps the seek bar on a sideways phone Why: Column ends at 314 dp and the seek bar starts at 333 dp on a 392 dp high window. It would touch at 360 dp
- **E:** Side pills have no focus mark on TV Why: NeonPill draws a 2 dp white ring; only transport buttons lack one
- **G:** An app update can wipe a database Why: No destructive fallback exists; the one upgraded database has all three migrations.
- **G:** Automatic refresh overwrites Fix Match Why: Manual matches are checked before any lookup and re-applied on load.
- **G:** Duplicate folding can hide two different films of equal size Why: Groups are split by TMDB id or title.
- **G:** A broken or tampered Whisper download can be installed Why: Size and SHA-256 are checked before an atomic rename.
- **G:** A remembered cleaned subtitle lost from cache leaves the film without subtitles Why: The opening code falls back to the local or downloaded original.
- **G:** Whisper times drift a little at every 4-minute join Why: A complete piece is a whole number of detector windows plus about 2 samples; only missing or short pieces matter.
