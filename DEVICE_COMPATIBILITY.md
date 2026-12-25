# CineVault device compatibility

One application ID, one source tree, Android 7.0 (API 24) minimum. Select by **Android userspace ABI**, not the CPU marketing name. A 64-bit chip can run a 32-bit OS. The Universal package contains both ARM variants. It does not enable x86 or non-Android systems.

| Device | Selection | Evidence and limits |
|---|---|---|
| Modern Android phones and tablets | arm64 | Default. Existing b2 evidence is separate from this build. |
| Older Android phones, tablets and TV boxes | arm32 if armeabi-v7a is advertised | API 24 or later. Decoder, memory, SAF and service availability vary. |
| Amazon Fire TV Stick 4K Plus on Fire OS 8 | universal initially, or arm32 on 32-bit userspace | Target for testing. No physical installation or playback claim. |
| Other Android-based Fire TV and Android TV | Match the reported ARM ABI | Amazon feature flag, Android TV mode, Leanback or television feature activate TV paths. Check actual API and ABI on each model. |
| Vega OS, Android below 24, x86-only, armeabi without v7a | Unsupported | No compatible package. |

## Building and installing

For an explicitly approved production release the architecture selector is independent of private testing. For all future private physical builds follow [the b4 signing gate](B4_ENGINEERING.md). Deliver a single Universal APK through owner-only My Drive after verifying both ABIs. The historic Anime4K runner and private production-signing workflow do not establish b4 update continuity. Do not use either as a replacement signer.

Local unsigned verification on a clean machine without a release keystore uses `bash gradlew :app:assembleRelease -PcinevaultArch=arm32` or the other choices. Unsigned outputs cannot be installed. CI independently checks each ABI set, shared object type, ELF class and machine, version code and embedded commit. Package names use CineVault-2.0-bBUILD-ARCH-SHA.apk. Unsigned checks use an ephemeral CI number, not a release reservation.

On an authorized device inspect `adb shell getprop ro.product.cpu.abilist` and `adb shell getprop ro.build.version.sdk`. Use the approved signed file through Android's installer or `adb install -r FILE.apk` from a trusted computer. On Fire TV authorize developer access for that computer only, revoke debugging afterward and launch via Apps. Keep the same signer and a nondecreasing version code. Never uninstall or clear data to bypass a mismatch. Keep 1986 and b2 intact on their reference devices. Use a spare device for downgrade testing.

## Native and feature boundaries

| Component | arm64-v8a | armeabi-v7a | Runtime policy |
|---|---|---|---|
| Media3 1.9.0 and ExoPlayer | Platform | Platform | MediaCodec probing and existing decoder fallback. Test exact profile, audio, HDR and subtitle format. |
| Jellyfin Media3 FFmpeg 1.9.0+1 | libffmpegJNI.so | Same | Audio extension. No general FFmpeg video decoder guarantee. |
| Sherpa ONNX 1.13.4 and ONNX Runtime | libsherpa-onnx-jni.so and libonnxruntime.so | Same | Whisper, keyword spotting and speech timing require loadable JNI and models. No automatic model download. Speech failure leaves manual timing and existing tracks available. |
| ML Kit | libtranslate_jni.so and liblanguage_id_l2c_jni.so | Same | Language detection and translation require runtime and appropriate models. Offline availability depends on prior provisioning. |
| AndroidX graphics | libandroidx.graphics.path.so | Same | Required for both packages. |
| Picture, Anime4K, Audio FX and displays | Device-dependent | Device-dependent | Actual GPU, thermal load, effects, audio session and external display probes remain authoritative. Preserve protected playback, HDR and packed-eye restrictions. |
| Optional FFmpeg container SDK | Separate ARM64 opt-in | Unsupported | Excluded from standard builds. Mixed ABI opt-in rejected. Receiver sample-copy capability remains gated off. |

ARM32 speech binaries come from the [official 1.13.4 AAR](https://github.com/k2-fsa/sherpa-onnx/releases/tag/v1.13.4), SHA-256 `03f9c4df965f21c71269365a7951a7f23b5696fddd093fa318c80d65550ab780`. Both corresponding ARM64 files matched the existing repository byte for byte. Only the two required libraries were extracted. See scripts/speech-libs.sha256. Retain Sherpa Apache 2.0 and ONNX Runtime MIT notices.

Android low-RAM status, up to 2 GiB RAM or a heap class up to 128 MiB selects smaller preview and thumbnail caches (6 + 10 MiB instead of 20 + 28), two metadata workers instead of six, a 5-second back buffer, 25-second maximum forward buffer and 32 MiB buffer target. Speech prefetch is disabled under this budget. These targets do not cap total process memory. High-bitrate Wi-Fi playback requires measurement. No ABI disables a quality preset.

## TV streaming and acceptance

1. On the trusted sender use Network → Share My Library. Choose selected movies, selected folders or the entire eligible library, then Start Sharing. Alternatively open CONNECT in local playback and choose Pause and share this movie with CineVault. Sharing is permission to browse, not a synchronized transport transfer.
2. On TV open Network → Find Devices. Select the sender, compare the code on both screens, approve only the intended device, open the connected library and select a movie. Use D-pad, OK, Back and media keys. Retry after temporary loss. Stop sharing and approve afresh when access expires or privacy changes.
3. Use a trusted private LAN or hotspot with peer connectivity. Existing Nearby uses HTTP bearer access, without TLS confidentiality. Avoid untrusted networks and never log URLs. Revocation cannot recall buffered bytes. Discovery can fail under client isolation or multicast filtering. Offline LAN playback does not require Cast, Google QR scanning, internet metadata or online translation. Only indexed, readable local files are eligible. SAF-only and network URLs are not automatically republished. No independent sender transport control or cross-device position transfer is promised for Nearby.

### Physical checklist · all pending

- [ ] API 24 ARM32 phone, Android TV, Fire OS 8 and ARM64 tablet. Install, cold start, deny permissions, grant supported storage, navigate without touch, check overscan, focus and Back. Repeat without Play Services.
- [ ] Run DeviceCompatibilityTest and CastRouteButtonTest on matching Android hardware. Confirm ARM32 and ARM64 process loading, ordinary local video, short selected-folder clips, embedded and sidecar subtitles, speech model setup, audio effects and route changes.
- [ ] Test all four sharing choices on Wi-Fi and offline hotspot. Reject wrong peer, secret items, kids profile, empty scope, grant expiry and revoked ranges. Interrupt Wi-Fi, retry, verify a single audible player, poster focus and local resume.
- [ ] During a 30-minute 1080p session inspect `adb shell dumpsys meminfo com.sole.cinevault`, stalls, thermal throttling and decoder changes. Repeat after seek, background, process recreation and exit. Test 4K and HDR only on supported outputs.
- [ ] Repeat b2 corrective checklist, Cinema Void, reconnect, Capture History and Gallery, Cast on a supported device, DLNA, Trakt and NFO. Record failures by exact SHA, OS, ABI and codec without private paths.

## Diagnostics and capture boundaries (post-b7)

- **Trace export to Downloads/CineVault/Traces** uses MediaStore Downloads and needs Android 10 (API 29) or newer. Older devices keep the private copy in Capture Studio History. No storage permission is requested.
- **Full experience capture** needs Android 8 (API 26) or newer, because it relies on PixelCopy of a window. Whether a device's window copy keeps the film area transparent varies; the trace records `capture full composite=alpha|key`.
- Protected (DRM), HDR, remote and non-local films are never copied in any capture view.
- **RayNeo Air 4 Pro (XRGF39, firmware 20260110):** dual-eye output is detected from Android geometry (3840 × 1080 in 3D). Entering 3D uses the glasses' button combination. No vendor control API is used (see RAYNEO_FEASIBILITY.md).
- **Audio route names:** some devices report a SoC node as the HDMI/USB-C display output name (Xiaomi 2410CRP4CI with RayNeo: "soc:qcom,msm-ext-…"). CineVault shows a plain description and keeps the raw name in diagnostics. Precise route type needs Android 14 (API 34); older versions fall back to name rules.
- **HDR in glasses 3D:** HDR10, HLG and Dolby Vision are not copied to both eyes. Playback pauses with a notice. Live HDR→SDR tone-mapping is not enabled on any device until verified.
- **Actual audio device:** the pill reads Android's media routing (Android 13+). On older versions it falls back to the selected route name, which may not be where sound plays.
- **Halo long-press:** the Halo pointer drifts while held, so hold gestures are unreliable in the glasses; tap equivalents are provided where removal needs it.
- **Back on Home (Android 12+):** a root launcher activity is backgrounded, not finished, by Back. CineVault's 3D exit prompt is the only point where it explicitly finishes; task swipe and force stop run no app code, so no prompt can appear there.
- **Mirror prompt on hardware mode change (Xiaomi Pad 7):** Android asks to mirror the display after each RayNeo 2D↔3D switch. CineVault does not answer, suppress or imitate it.

