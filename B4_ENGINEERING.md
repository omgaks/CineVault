# CineVault Test continuity, stereo interoperability and Studio audit

Audited [66b721fc75f8369d29e6f56fb5b9f57562ac749c](https://github.com/omgaks/CineVault/tree/66b721fc75f8369d29e6f56fb5b9f57562ac749c) and [b4 device run](https://github.com/omgaks/CineVault/actions/runs/50575193309). This is a policy and research checkpoint. No new build, device connection, proprietary APK inspection or runtime change.

## 1. Test identity and hard stop

| b4 record | Verified value |
|---|---|
| Package / version | com.sole.cinevault.testb4 / 2.0 / code 4, both variants |
| Signing certificate SHA-256 | `ba8c0173d09451e5b60dcc3108b5e93dce6737c3e5016395a8e5f547dd27df3c` |
| ARM64 APK SHA-256 | `99b4f6d0c9e1d78b86dd46a3e495a801779ddd4b88c0ba06b91d88849e5d7416` |
| Universal APK SHA-256 | `7d561696e150bc5879e3233e5339a8b233b7414e79c6a46d32feaae88a09775e` |

The [b4 workflow](https://github.com/omgaks/CineVault/blob/c2f72e76/.github/workflows/anime4k-device-apk.yml) checked out the pinned application commit, changed only test packaging and built both variants on one hosted runner. The two verified Android Debug signatures agree. The only retained Actions artifact contained two encrypted packages. The transfer key authenticates neither Android updates nor ownership of the app signer. No persistent Android debug keystore was provisioned by this workflow. A subsequent hosted runner ordinarily generates a different key. The installed APK and public certificate cannot sign an update. See [Android signing](https://developer.android.com/studio/publish/app-signing) and [hosted runner lifetime](https://docs.github.com/en/actions/concepts/runners/github-hosted-runners).

**Stop before building.** An owner with a pre-existing secure backup may check its certificate locally with `keytool -list -v -keystore <backup> -alias <alias>`. Require the exact SHA-256 above, a PrivateKeyEntry and proof of signing possession against a disposable non-APK challenge. Never transmit keys or passwords in chat. No matching backup was established. If missing, neither an incremented version nor re-signing with another key preserves the b4 installation. Keep b4 installed. Seek separate approval for a new permanent test-only identity alongside b4, plus a tested migration of supported exports. Inventory private preferences, model formats and storage grants before migration. Regrant SAF access and verify model hashes or re-download as necessary. No automatic transfer of app-private data, no forced uninstall and no production-key substitution.

### Future approved build gate

1. Use a protected, owner-reviewed signing job with a dedicated persistent signer, encrypted offline recovery backup and verified restore procedure. Never expose signing material to PR scripts. Validate exact ref and commit, green checks, package and pinned certificate before signing. Do not replay b4's ephemeral signing job.
2. Reserve one code atomically above the highest issued test code. 5 is provisional only. Keep the package constant, including its b4 suffix. Produce **one Universal APK** with the b4 Universal compressed JNI packaging. Validate both ELF inventories with scripts/verify_apk.py. Require all six libraries per ABI including speech, translation and FFmpeg. Confirm sufficient extraction space.
3. Check aapt package/version, embedded source, apksigner verification and SHA-256 against the private record. Exercise in-place updates on separate ARM64-b4 and Universal-b4 fixtures. Seed progress, profiles, settings, downloaded models and folder grants. Verify model checksums and actual offline recognition, database migrations, permissions, reboot and playback. Stop on any loss. Leave the owner's installations intact.
4. Keep intermediates encrypted. Deliver only the direct APK to unshared My Drive. Verify Drive SHA-256, byte count and sole owner permission before sharing the authenticated link. Preserve past artifacts and separate encrypted R8 mappings if applicable. The prior connector limit was 104,857,600 bytes. b4 Universal was 84,850,298 bytes. If exceeded, stop for an approved private transfer channel. Never strip libraries, split into user archives or publish plaintext to Actions.

## 2. RayNeo interoperability decision

**Use automatic layout detection today. Keep hardware writes disabled.** The owner observed XR Space requesting additional authorization, correct binocular mono, real SBS and persistent stereo even after a mono-only session. Session entry rather than title selection is a plausible activation point. The observations cannot distinguish an XR companion service, USB control, Android display negotiation or a retained firmware setting.

| Evidence reviewed | What it establishes | Remaining gap |
|---|---|---|
| [RayNeo developer index](https://rayneo-en.gitbook.io/rayneo-devdoc/llms.txt), [Air overview](https://rayneo-en.gitbook.io/rayneo-devdoc/air-series/unity-sdk/quick-start/overview), [NativeModule](https://rayneo-en.gitbook.io/rayneo-devdoc/air-series/unity-sdk/api/nativemodule) | Air documentation describes Unity, Android interaction, orientation and luminance. The indexed native Android SDK is for X series. | No verified standalone XRGF39 Android stereo setter, state getter, firmware matrix, physical volume API or distribution grant found. Android packaging does not establish these capabilities. |
| [Gabarsolon commands](https://github.com/Gabarsolon/rayneo-air-control/blob/cf0ee411208bf3b49208aff236c2e3b538504258/rayneo_control/commands.py#L115-L126), [device methods](https://github.com/Gabarsolon/rayneo-air-control/blob/cf0ee411208bf3b49208aff236c2e3b538504258/rayneo_control/device.py#L177-L200), [status](https://github.com/Gabarsolon/rayneo-air-control/tree/cf0ee411208bf3b49208aff236c2e3b538504258#protocol) | Desktop Air 4 Pro HID project includes separate 3D, 2D and toggle methods labelled TRACED. The methods return responses or timeout. Status exposes uptime, build date and refresh rate. | Response receipt does not prove optical state. The separate SDR/HDR picture controls have an OSD lockup warning in the latest commit. No commands were run. |
| [OpenVR](https://github.com/verncat/RayNeo-Air-3S-Pro-OpenVR/tree/bd8a42ef98a77f47f092b165f1682693237ab51a) | Reports Air 4 Pro IMU on macOS. Air 3S Pro and Air 4 Pro share VID/PID. | Identity requires more than a USB identifier. IMU access does not certify mode control. |
| [Stereoscope](https://github.com/airobotika/stereoscope/tree/5935b45553e795d7ab3ca96d52edef9334088863) | Experimental RayNeo WebHID switching on GT-family development hardware. | Air 4 Pro marked untested. Browser, desktop and native Android permissions differ. |

The community repositories report MIT licensing. Verify individual file notices and dependency terms before any reuse. Request written RayNeo confirmation for model/region/firmware support, Android bindings, companion versions, session ownership, readback, authorization, device data use, offline behavior, restoration and redistribution. Avoid shipping a Unity runtime solely for a speculative capability.

[USB host](https://developer.android.com/develop/connectivity/usb/host) permission is scoped to an attached device. Re-enumeration can invalidate it. USB host support and an accessible vendor interface must be checked separately from DisplayPort video output. A mirroring prompt alone does not establish USB permission. [Display.Mode](https://developer.android.com/reference/android/view/Display.Mode) reports active timing. Supported mode lists and preferred display-mode requests cannot certify eye order or command a vendor optical switch. Keep player volume, Android output volume and hardware controls distinct.

## 3. Proposed single-player stereo engine

Use existing PlayerOutput.Surface, GlassesFilmOwner, SharedCineVaultExternalRuntime and CineVaultExternalComposeRenderer. Add a small capability interface only after approval. The generic implementation observes displays. A future vendor adapter must declare discovery, identity confidence, permission, supported readback, explicit state selection and restoration independently. Fail closed on unknown firmware.

    Attachment → permission if needed → observe timing and vendor state
        → request stereo once if verified and opted in → await stable confirmation
        → choose layout → attach replaceable surface → first frame
        → suspend on loss → resolve new generation → restore or remain paused

- Keep media evidence, explicit per-title packing, preferred external layout, observed timing, confirmed vendor state and installed GPU effects separate. Serialize changes by player, media item and attachment generation. Ignore late permissions, effects, display callbacks and first frames from old generations. Never toggle blindly or loop on refusal.
- Prefer persistent hardware stereo only after confirmed support. Snapshot original state before changing it. Keep the session through title changes and Use Tablet. On exit restore only if CineVault changed the same attachment and the owner has not manually changed it. If readback is uncertain offer manual instructions. Reacquire after disconnect. Never infer new hardware state from the previous display ID.
- Resolve TechnicalMedia → OutputRequest → EyePresentation once. In confirmed wide output use one decoder, one video surface and the existing per-eye shader. Mono gets the full frame in each eye. SBS gets distinct, equally fitted halves. A 1920×1080 Half-SBS has 960×1080 samples per eye, expanded to 16:9 at square source pixels. A 3840×1080 Full-SBS has 1920×1080 per eye. Respect pixel aspect, rotation, cropping and explicit packing. Top/bottom requires verified repacking. Swap only source eye indices. Apply identical fit, zoom and pan in eye-local coordinates.
- Keep the packed surface independent of HUD visibility. Lay out one logical UI in half-width bounds and duplicate only its drawing. Use the same transform for Halo hit tests, dialog offsets and subtitles. Clamp to eye bounds. Never duplicate the SurfaceView with a Compose drawing transform. Keep dialogue panels, captured pointer state and eye order independent of decoder lifecycle.
- Protect HDR, Dolby Vision, DRM and unknown transfer. Preserve direct compatible native output. Mask unsupported single-eye conversion and offer hardware 2D or local fallback. Do not enable packed spatial upscaling. Log only coarse timing, generation, requested/effective layout, reason and frame progress.
- Recheck the unlocked foreground, current profile, player/item, receiver ownership and intentional pause before restoration. Confirm surface readiness and frame progress. Allow one bounded repair before a visible manual recovery option. No competing player or unexpected background audio.

## 4. Picture Enhancement and Audio Studio audit

Paths below are relative to app/src/main/java/com/sole/cinevault at the audited SHA. Costs are relative engineering estimates. Expected benefits require measurements.

| Priority / cost | Evidence and recommendation | Expected benefit and proof |
|---|---|---|
| P0 / medium | picture/PictureController.kt passes thermalLimited=false to PictureAnime4kPolicy despite thermal callbacks elsewhere. Feed real pressure into admission and recheck on transitions. Use sustained recovery hysteresis. | Avoid expensive starts while hot. Compare cold and preheated starts, dropped frames and reprepare counts. No evidence yet of device overheating. |
| P0 / medium | audiofx/AudioFxController.kt builds one DynamicsProcessing channel and addresses channel zero for compression and limiting. Inspect negotiated effect channels, vendor linking and effective PCM masks before changing configuration. | Reduce asymmetric gain risk. Confirm each channel with isolated tones, center speech and LFE. The code alone cannot prove audible imbalance. |
| P0 / medium | PlayerEventListener.kt retries one sink write per player/title. CineRenderersFactory.kt uses a shared DefaultAudioSink with default capabilities and PCM tap. AudioPlaybackRescueRequest.kt gates FFmpeg separately. Record format, route class, selected channel count, session replacement and retry result without identifiers. | Separate supported E-AC3 decoding from route/write failures. Reproduce Hindi 48 kHz 5.1, USB-C, Bluetooth, HDMI, lock and seek. No volume increases or retry storms. |
| P1 / medium | VideoPlayerScreen.kt uses live/episode metadata and exact-path Room fallback. picture/PictureDetector.kt also has title-specific year/ID exceptions. Add evidence provenance, metadata freshness and conflict tests before expanding heuristics. Keep explicit manual choices. | Prevent stale or incidental title matches. Benchmark a held-out multilingual set, remakes, sparse filenames, anime, western animation and Japanese live action. Track false positives and abstentions. |
| P1 / medium | PictureHdrPolicy.kt isolates PQ, HLG, Dolby Vision and unknown transfer. PictureAnime4kPolicy.kt caps scaling by surface and 4K bounds. PictureController excludes packed projections from spatial upscale. | Preserve HDR fidelity and native geometry. Compare SDR gradients, grain, thin line art, ringing, chroma edges and HDR transitions. No shader changes justified by synthetic changes alone. |
| P1 / medium | PictureAdaptivePerformancePolicy.kt varies intensity factors. Lower filter strength may still execute the same shader taps. Profile actual GPU cost before adding lower-sample variants or bypassing neutral passes. | Reduce GPU time only where measured. Keep required binocular mapping even when color processing is off. Compare frame-time percentiles, sustained power and thermal onset. |
| P1 / medium | audiofx/PcmTap.kt averages PCM channels and emits analysis no faster than every 50 ms. Opposite-phase signals can cancel. LoudnessAnalyzer.kt has weighting and gates, but AudioFxController uses a mono analysis input. | Evaluate energy-aware per-channel analysis and center-aware speech confidence. Preserve the audible signal and avoid labelling an estimate as verified multichannel LUFS. Test anti-phase stereo, silence, music and commentary. |
| P1 / medium | AudioSceneAnalyzer and AudioFxController adjust vocal presence, gain and dynamics. AudioSessionPolicy distinguishes PCM observation from effect availability. | Test level-matched speech intelligibility, clipping, pumping and A/V sync. Use linked gain limits, ramped transitions and optional processing. Avoid stacking virtualization with spatial headphones. Validate actual route, bypass and effect control before claiming processing. |
| P2 / small | PcmTap allocates an ordered analysis array for updates. Check allocations and visualizer activity with panels closed. | Measure GC and audio underruns before pooling. Keep any analysis required for adaptive processing and disable unused UI-only work. |

No power, temperature, listening or optical improvements are claimed. On Xiaomi Pad 7 and Vivo X300 Pro use the same local clip, display brightness, refresh rate, output route, battery range and ambient conditions. Alternate baseline and enhanced runs, repeat three times after cooldown. Run 30 minutes each of external 2D and SBS. Compare time to first frame, Media3 drops/underruns, p50/p95 frame time, thermal status, battery energy where exposed and memory. Use Perfetto FrameTimeline and device GPU counters where supported. USB power can confound battery measurements. Separate glasses power from processing overhead. Keep recordings off for the baseline, then measure their incremental cost.

## 5. Owner evidence collection

1. Record About build, Android version, RayNeo XR version, XRGF39 firmware, adapter and connection topology. Use nonprivate left/right labels, a circle/grid, ordinary 2D and known Half/Full-SBS clips. Start CineVault diagnostic trace before selecting media. Record timestamps with timezone.
2. Start each trial from physically confirmed 2D. Compare direct CineVault, XR Space entry without playback, mono-only XR, and XR SBS selection. At each step record the exact permission prompt and requesting app, Android output dimensions/Hz, whether left and right labels are correct and whether depth persists after leaving XR. Check each eye independently. Do not assume a screenshot represents optical output.
3. On your own approved computer, use Android Platform Tools with authorized wireless debugging if USB-C is occupied. Keep the connection on a trusted network. Repeat these read-only snapshots locally using a fresh trial name at each transition.

       adb shell date > trial-time.txt
       adb shell dumpsys display > trial-display.txt
       adb shell dumpsys usb > trial-usb.txt
       adb shell dumpsys audio > trial-audio.txt
       adb shell dumpsys thermalservice > trial-thermal.txt

4. Repeat after XR exit, CineVault launch, controls open/close ten times, Subtitle Master, Eye Swap, Use Tablet, lock/unlock while playing and paused, five reconnections and a full power disconnect. Note active versus supported mode, first-frame delay, position, audio, controls, optical outcome and recovery. Include a manual-button positive control. If unavailable record unknown. Never authorize a prompt merely to finish the trial.
5. Keep raw dumps local. Remove account names, serials, file paths, network addresses, paired devices, tokens and unrelated app information. Share only redacted deltas and timestamps privately. Disable wireless debugging and revoke temporary debugging trust afterward.

### Optional lawful interoperability review

No RayNeo APK was supplied for this audit. Use only a lawfully acquired copy and scope permitted by the license and applicable law. Prefer vendor documentation. Record version, SHA-256 and publisher certificate first. ADB package metadata can confirm the installed version. Android Studio APK Analyzer or Apktool can review declared USB features, attach filters, public intent contracts and packaged SDK names. JADX can help identify high-level reliance on Android USB permission, display callbacks, Unity or a companion service where permitted. Record observations and confidence only. A declared permission or library does not prove runtime use. Stop at protection boundaries. Do not extract secrets, copy code, replay traffic, patch, re-sign, probe private components or modify firmware. Obtain a supported public contract and owner approval before a prototype.

References include [ADB](https://developer.android.com/tools/adb), [dumpsys](https://developer.android.com/tools/dumpsys), [JADX](https://github.com/skylot/jadx), [Apktool](https://apktool.org/), [DynamicsProcessing](https://developer.android.com/reference/android/media/audiofx/DynamicsProcessing) and [Android power profiling](https://developer.android.com/studio/profile/power-profiler).

## 6. Verification and decision gates

38 focused JVM tests passed locally, covering playback repair, capture resources, eye mapping, technical media, content classification, HDR, adaptive budgets, Anime4K and audio sessions. The production GLSL harness passed on Mesa llvmpipe for 1920/3840 SBS swapping and seam isolation, sharpening delta, mono equality, fit and top/bottom reversal. These are software checks on b4 source. Existing [five-check CI](https://github.com/omgaks/CineVault/actions/runs/50569163610) covers that source. No APK-producing run was triggered for these documents.

Next priorities are signer custody confirmation, owner optical evidence and measured thermal/audio validation. Keep hardware writes, new DSP, HDR shader work and any identity migration separately gated. Bluetooth, capture, Fire TV, reconnection and optical acceptance remain pending where untested.
