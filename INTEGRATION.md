# Receiver integration and acceptance tracker

Draft [#177](https://github.com/omgaks/CineVault/pull/177) compares the isolated integration branch with the protected corrective branch. Do not merge the draft into that branch. Build 1986 remains the glasses reference. No receiver binary has been authorized.

## Implementation record

| Phase | Changes and evidence | Remaining gate |
|---|---|---|
| C1 | dd3e3343 joins 41868ace and 7bab67f7. Retains titled MediaItems and explicit play intent, path/type state and paused Cast return, generation/source checks and Nearby loading feedback. Reviewed MainActivity, both controls files, Nearby, build configuration, dependency metadata and handbook. | Inspect combined interactions on devices. No cherry-pick of prerequisite PRs. |
| C2 | 7596fc10 and 32c390ff route transport and protect outgoing checkpoints. DestinationLease invalidates late samples. The player remains host owned. | MediaSession event delivery and OS process death need real devices. |
| C3 | f5ed20e0 and a59635b4 retain Cast SDK routing, add bounded renderer discovery on eligible interfaces, route health and DLNA alignment. | OEM multicast, hotspot and receiver support vary. Re-select DLNA after persistent loss. |
| C4 | 5bf0955a retains time remaining on endpoint replacement, rechecks profile and file eligibility. Default four hours. CastMediaServer checks receiver, token, file and privacy again during reads. | Trusted LAN only. HTTP is visible to an on-path observer. Revocation cannot recall receiver buffers. |
| C5 | f5ed20e0, cdbb9f91 and 32c390ff add browse/return, receiver-reported Cast audio/text, mute, isolated seek, session commands and confirmed stop. | Validate notification freshness, route switches and TV controls. DLNA is single-file. No receiver-side library UI. |
| C6 | PlayerReceiverDetails and ReceiverCompatibility reuse TechnicalMedia. Display available MIME, codec string, size, bit depth, transfer, stereo and selected tracks. Block detected protected tracks and inaccessible current items. | No bulk probing, transcoding or universal codec guarantee. Other files selected from the catalogue have less evidence than the locally opened track. |
| C7 | See completion section. | Historical checkpoints and repeated real episode transitions. |
| C8 | Preserve the same host player through presentation changes. Remote completion and remote seeks take precedence over stale local commands. | Physical glasses, capture interactions and repeated lifecycle transitions. |

## Completion changes to reconcile with corrective playback

Review 7596fc10 and 3ea47c73 together. Do not cherry-pick receiver dependencies into the protected candidate. Local EOS uses a per-player latch. Without a successor or with autoplay off, pause and seek to zero. A paused or failed receiver must never count as completion. Cast requires the owned media and FINISHED. DLNA STOPPED is ambiguous and preserves progress. An out-of-scope successor requires a new grant. UI cancellation and Replay must cancel the pending countdown.

The outgoing player used to read a path that could already refer to the incoming episode. Its disposal now retains its original path. An exact saved EOF with a known duration starts at zero without deleting the old row or inferring watched status. Any shorter checkpoint is retained. Per-profile hashed completion markers inform the watched filter independently of Continue Watching. Never migrate by a percentage threshold. A historical near-end entry without authoritative completion remains uncertain.

## Security and device capabilities

Quick Connect is the sender. A Cast grant is bounded to the selected receiver IP and scope. Network replacement rotates capability URLs. DLNA rechecks the renderer URI before transport. Media servers, DLNA renderers and Nearby remain distinct. A receiver address is not cryptographic authentication. Avoid shared or untrusted hotspots. Denied media, expired sessions and renamed or moved files require fresh selection. No platform authorization bypass.

IR is separate. No ConsumerIrManager implementation or TRANSMIT_IR permission was found. Android hardware availability requires FEATURE_CONSUMER_IR and hasIrEmitter plus supported carrier frequencies and a verified model-specific code set. Do not add guessed codes. IR has no playback identity or progress acknowledgement and cannot take session ownership. No RayNeo commands or manufacturer dependencies.

## Physical acceptance — all unchecked

Record sender, receiver model and firmware, network, protocol, expected/actual result and reproduction time. Use a new explicitly authorized integration candidate. Build 1986 cannot exercise these integrated changes. Repeat on Xiaomi Pad 7 and Vivo X300 Pro. Use the RayNeo Air 4 Pro where display output is supported.

- [ ] Before upgrade record one finished title, one unfinished and one failure eight seconds from EOF. Reopen after upgrade and process restart. Exact EOF opens at zero. Unfinished and failed positions survive. Replay starts immediately. Disabled autoplay stops paused at zero. Enabled advances once, final episode stays paused. Cancel countdown and replay during countdown.
- [ ] Five local starts with no glasses. Verify Media3, FFmpeg rescue, PiP, lock, speed, background policy, local Audio FX, Picture Enhancement, eligible Anime4K, dual-language audio, Subtitle Master, dual subtitles and AI translation.
- [ ] On ordinary Wi-Fi discover Google TV/Chromecast and a compatible Samsung renderer separately. Repeat with phone hotspot and tablet hotspot, each with and without internet. Record mobile data, guest isolation and VPN. No duplicate or mislabeled devices. Unsupported, denied or offline routes leave local playback usable.
- [ ] Connect during play, pause and buffering. Receiver must confirm the correct title and position. Reject wrong media, no response and late confirmation without duplicate audio. Inspect position on both screens. DLNA must confirm seek for nonzero resume. Try a renderer without seek or volume support.
- [ ] Cast each sharing scope. Inspect the sender list. Exclude an item, select no files, try out-of-scope Next. No broadening. DLNA exposes current file only. Test private folders, secret titles, Kids, a profile switch, moving a file to Secret mid-play, disconnect and regrant to a different receiver. Check expiry including after Wi-Fi change. Previously authorized devices must lose fresh access. Inspect logs for sensitive data without exporting bearer URLs.
- [ ] Check playable MP4, HEVC, MKV, HDR, unsupported codec, stereo and protected media. Verify TV track list against receiver-reported options. Change audio and captions where offered. Check unavailable states, AV sync and restoration of local preferences. Do not assume local effects transfer.
- [ ] Try play, pause, seek, mute, volume, previous/next, Replay, receiver autoplay and Return to device. Compare current title, paused state and time after switching episodes on TV. Press Back, browse library, return via TV remote. Test headset, lock screen, notification, background and foreground. No second audio.
- [ ] Interrupt Wi-Fi, suspend receiver, disconnect explicitly, power off TV and reconnect. Check last confirmed position and paused fallback. Distinguish DLNA manual stop from completion. Retry after failure. Switch receivers and ensure no stale result takes control.
- [ ] Play from tablet and from glasses, cast to TV, disconnect glasses, reconnect five times, toggle Use Tablet and switch hardware 2D/3D. TV stays authoritative. Return to glasses and to tablet, playing and paused. Test receiver loss while wearing glasses. Repeat the stereo references and both 30-minute sessions in GLASSES_ACCEPTANCE.md.
- [ ] Pair the two CineVault devices both ways. Publish a catalogue, browse, play, interrupt, switch source and retry. Nearby access is independent of temporary TV grants. Test missing, empty and expired catalogues.
- [ ] No crash, ANR, leaked sharing service, permanent wake lock or unexpected background autoplay. Document any limitations per receiver.

## Hardening checkpoint from 971522bc

| Work | Source and test record | Remaining validation |
|---|---|---|
| H1–H2 | 24d02977 introduces an injectable DLNA control boundary, bounded startup, retained samples and a missing-media timeout. d2a10eb4 tests delayed, duplicate, stale and failed stop results. | Real Google SDK callbacks, service binds and process loss. |
| H3 | 2b3480ef closes the service lease permanently, bounds endpoint rotation, authenticates before lookup and tracks profile revisions. ReceiverSecurityTest uses loopback sockets and coordinated concurrent requests. | Two LAN clients, device profile changes, Secret and OS storage changes. |
| H4–H6 | 6252c6c7 bounds SSDP cancellation polling, clears stale choices, limits MediaSession commands, guards countdown and saves a pause flag across recreation. | OEM lock screen commands, Cast and DLNA capabilities, physical presentations and optics. |
| H7–H8 | Use the final PR head run and coverage artifact linked from PR 177. Review the changed paths against both 971522bc and 41868ace. | Do not infer hardware acceptance from host tests. |

### Additional acceptance checks

- [ ] On Xiaomi Pad 7 and Vivo X300 Pro lock and unlock during a paused handover. Kill the sender process during active sharing. Verify old grants fail and restored playback requires intentional restart. Repeat with Activity recreation and notification Stop sharing during preparation.
- [ ] Switch adult → Kids → same adult between reads. Confirm the old receiver cannot fetch fresh bytes. Retry simultaneous seek and playback requests, switch receiver, then change Wi-Fi while near expiry. Check the original deadline. Previously buffered bytes may remain playable.
- [ ] Cancel a discovery scan, change hotspot and refresh. Verify no old renderer remains selectable. Inspect unsupported mute, volume and seek controls and absence of DLNA queue actions on the lock screen.
- [ ] Replace Cast media from a second sender. Confirm CineVault does not control that title. Interrupt the receiver immediately after a seek and during a stop acknowledgement. Confirm one paused recovery at the last good sample.
- [ ] Cancel Up Next during credits, wait through EOF, then replay. Repeat at the final countdown tick while handing over to TV. Confirm no late local episode advance.
- [ ] Compare five display reconnects with and without Use Tablet while each receiver plays. Check that screen restoration never starts a second audio stream.

### Continuation

1. Fetch origin, verify draft 177 head against the integration branch and inspect local status. Preserve 41868ace and 7bab67f7. Do not merge into the comparison branch.
2. For a new revision use receiver-integration.yml for tests, JaCoCo, lint, instrumentation compilation, dependency review, secret guard and direct minified DEX checks. Dispatch verify-ffmpeg-native.yml with n7.1.1 on this branch. Run tools/check_glasses_shader.py with numpy, ModernGL and EGL. Avoid packaging tasks.
3. Inspect the JaCoCo XML for the three owners and their asynchronous methods. Exercise actual Cast SDK, notification, background, service and Presentation paths on authorized hardware. Record model, OS, receiver firmware, network and sanitized timeline.
4. Keep the original glasses candidate separate. Reconcile subsequent corrections on an isolated branch after review. Obtain explicit authorization before any APK or instrumentation installation requiring packaging.
