# Smart 3D and universal glasses control

## Decision for the Build 1985 corrective branch

Keep the generic external display path and manual mode control. A persistent stereo session looks feasible when the glasses and Android already expose dual-eye output. Automatic entry, mode readback and restoration on RayNeo Air 4 Pro XRGF39 remain unverified. No device commands, firmware changes, SDK integration or physical tests were performed for this report.

## What XR Space tells us

The owner reports a second mirroring prompt on entering XR Space from hardware 2D, correct mono duplication, successful SBS without button input and dual-eye output persisting after exit even after a mono-only session. This makes entry into XR Space or initialization of its compositor plausible switch points. Selecting SBS in the movie player is not a necessary condition in the reported trials. The evidence does not identify the transport, exact timing, requesting package, persistence across power loss or whether a companion service continues to own the session.

Distinguish four observations. A physical mode reported by the manufacturer, Android display geometry, a user-forced output layout and a movie packing selection can disagree. Reading 3840 × 1080 on this hardware supports a dual-eye inference. It cannot establish firmware state, eye order or authorization.

## Evidence and constraints

| Evidence | Implication for CineVault |
|---|---|
| [RayNeo Open Platform](https://open.rayneo.com/) and [official documentation index](https://rayneo.gitbook.io/rayneo-devdoc/llms.txt) | The index lists native Android development under X series. The Air section documents Unity. No standalone Android Air 4 Pro mode-control SDK was verified in these documents. |
| [Air setup](https://rayneo.gitbook.io/rayneo-devdoc/air-xi-lie/unity-kai-fa/kuai-su-kai-shi/gai-shu.md) and [Android–Unity messaging](https://rayneo.gitbook.io/rayneo-devdoc/air-xi-lie/unity-kai-fa/api/android-he-unity-tong-xun.md) | Android phones, RayNeo XR and Unity are documented. Android deployment and cross-runtime messaging do not establish a Kotlin API for direct control. Embedding Unity would require separate lifecycle, footprint, privacy and licensing review. |
| [Air NativeModule reference](https://rayneo.gitbook.io/rayneo-devdoc/air-xi-lie/unity-kai-fa/api/nativemodule.md) | Documents orientation, recentering and SetLuminanceMode. No verified XRGF39 support matrix, stereo setter, reliable mode getter, or physical volume contract was established here. |
| [Gabarsolon Air control](https://github.com/Gabarsolon/rayneo-air-control/tree/cf0ee411208bf3b49208aff236c2e3b538504258) | Air 4 Pro desktop HID evidence. SDR/HDR display settings are distinct from binocular layout. Brightness scale is uncertain and the volume table and quick-start comments disagree on verification. Insufficient for shipping controls. |
| [OpenVR driver](https://github.com/verncat/RayNeo-Air-3S-Pro-OpenVR/tree/bd8a42ef98a77f47f092b165f1682693237ab51a) | Reports Air 4 Pro IMU operation on macOS. Air 3S Pro and Air 4 Pro share 1bbb:af50. Never authorize model-specific control from these identifiers alone. |
| [Stereoscope](https://github.com/airobotika/sbs-3d-viewer/tree/5935b45553e795d7ab3ca96d52edef9334088863) | Offers experimental RayNeo 3D switching through WebHID. Its table explicitly marks Air 3S Pro and Air 4 Pro untested. The development hardware is GT/GT Max. A useful lead for vendor questions only. |

The three projects report MIT licensing in repository metadata. Check pinned file notices and transitive dependencies before reuse. This provides no redistribution rights for a vendor SDK or firmware. Obtain written manufacturer terms covering Android distribution, open-source compatibility, companion services, telemetry, supported regions and firmware, native binaries and required notices. Do not introduce these dependencies into the corrective branch.

## Android boundaries

- [USB host](https://developer.android.com/develop/connectivity/usb/host) provides device discovery and explicit user permission for permitted interfaces. A video connection does not guarantee access to a separate control interface. Permission may end on detach. Respect denial and existing ownership by another application.
- [DisplayManager](https://developer.android.com/reference/android/hardware/display/DisplayManager) and [Display.Mode](https://developer.android.com/reference/android/view/Display.Mode) expose display changes and advertised modes. A window mode preference does not guarantee an optical stereo switch. [Presentation](https://developer.android.com/reference/android/app/Presentation) is a display target, not a vendor hardware API.
- [MediaProjection](https://developer.android.com/media/grow/media-projection) is a consent-based screen capture mechanism. A mirroring prompt alone does not identify MediaProjection or USB consent. Never request capture access just to activate stereo. Respect system display consent independently.
- Keep software brightness, Android media volume and physical glasses controls distinct. Offer hardware adjustments only after supported ranges, readback, permission and disconnect behavior are validated. Preserve existing gestures and never increase hardware volume automatically.

## Targeted observation plan before requesting integration approval

Use Xiaomi Pad 7 API 36 first, then Vivo X300 Pro where compatible. Record RayNeo XR version, XRGF39 firmware, connection topology and Android build. Avoid serial numbers, media paths and identifiers in exports. Use regular application controls and passive Android display information only.

1. Start each trial from confirmed hardware 2D. Record external display ID, current and supported modes, logical window size and user-confirmed optical output. Run a manual hardware switch as the control.
2. Compare connecting alone, opening XR without entering Space, entering Space without a movie, playing mono only and selecting labeled SBS. Record timestamps before and after each action, exact permission wording and requesting package where visible. Include a denied-consent run. Do not circumvent the prompt.
3. Observe display removal, addition, mode changes and first stable frames independently of player events. Compare Home, normal XR exit and reopening CineVault. Repeat after physical reconnect. Distinguish retained mode from a companion service reapplying it.
4. Validate identical complete mono eyes and independent labeled stereo eyes. Confirm both through the optics. Recordings of the app surface alone cannot establish this.
5. Ask RayNeo for a supported native Android session API, model and firmware identification, activation acknowledgement, readback, companion requirements, permissions, concurrent ownership and restoration semantics. Require supported documentation and separate approval before any device writes.

## Proposed optional adapter contract

Retain the host player and replaceable Presentation. Scope a capability provider to the physical attachment, independent of movie changes, pad visibility and recomposition. The generic provider observes Android display geometry and offers manual instructions. RayNeo, XREAL, VITURE and Rokid require separate evidence per model and firmware. Default every unknown capability to unavailable.

Use independent capabilities for model identity, mode observation, stereo entry, restoration, physical luminance and volume. Each observation records provenance and freshness. Invalidate pending responses after detach. A future approved adapter would follow this sequence.

1. Identify exact supported hardware, offer opt-in and request only the required permission.
2. Read original mode and ownership. If already stereo, reuse it without taking ownership of restoration. If the mode cannot be established, stay manual.
3. On explicit supported entry, wait for vendor acknowledgement, stable display geometry and matching output frames. Bound the wait. On denial, mismatch, contention or timeout return to manual guidance without repeated requests.
4. Keep one session through mono and native films, Use Tablet and temporary backgrounding. Project compatible content through the existing renderer. Preserve secure and HDR restrictions. Retain playback position, paused state and audio ownership during display recreation.
5. On reconnect revalidate identity, permission and mode before trusting the new surface. Never replay a pending write from an earlier attachment.
6. Offer Restore original, Keep current or Ask on explicit session exit. Restore only changes made by CineVault on that same authorized attachment when the user has not since changed mode. On unplug, process death or lost authority, restoration may be impossible. Explain manual recovery.

**Acceptance gate:** no automatic control until exact model and firmware support, licensing, authorization, readback, denial, manual override, five reconnects, background recovery, session handoff and safe exit have been demonstrated on hardware. Continue generic rendering fixes independently.

## Post-b7 update · 22 December 2026 · XRGF39, firmware 20260110

Confirmed setup (owner): RayNeo / TCL Air 4 Pro, model XRGF39, firmware 20260110 (the official app reports it as the latest), official app RayNeo XR Glasses 2.1.2. Hosts: Xiaomi Pad 7 (primary) and Vivo X300 Pro, over USB-C DisplayPort.

**What public sources add (22 Dec search):**
- **Firmware:** no public changelog or release notes for 20260110 were found. No claim is made about what it changed.
- **3D switch:** RayNeo's own console article describes entering 3D on Air 4 Pro with **one press of the Volume and Spatial Mode buttons together** ([RayNeo blog](https://www.rayneo.com/blogs/news/ar-glasses-side-by-side-3d-movies-console-gaming)). The owner reports the same combination as brightness plus volume; it may be the same physical button pair. A hardware press is still the documented manual route.
- **Companion app:** RayNeo pairs native 3D and AI 2D-to-3D on Air 4 Pro with its **RayNeo Air Series App**, and states that Air 4 Pro works as a plain external display without it ([RayNeo blog](https://www.rayneo.com/en-ca/blogs/news/wearable-display-glasses-3d-video-phone-laptop)). The owner's app reports itself as RayNeo XR Glasses 2.1.2, so name and version should be read from the device, not assumed. The Japanese manual says 3D mode on some Android devices needs the RayNeo XR app ([manual PDF](https://www.mediaexpert.pl/products/files/96/9666312/Instrukcja-obslugi-RAYNEO-Air-4-Pro.pdf)).
- **Output timings:** retail specifications list 3840 × 1080 for 3D content, 1080p for 2D and 60–120 Hz refresh ([B&H listing](https://www.bhphotovideo.com/c/product/803487403-USE/rayneo_rayneo_air_4_pro_air_4_pro_ar.html)). This matches CineVault's dual-eye inference from a ≥3:1 mode.
- **Developer access:** RayNeo's documented SDKs (Android and the OpenXR Unity ARDK) target the standalone X3 Pro ([Qualcomm guide](https://www.qualcomm.com/developer/project/get-started-with-rayneo-x3-pro-ar-development)). No public Android API to read or set Air 4 Pro stereo mode was found. Android XR's Jetpack Projected targets Android XR display glasses, not DisplayPort glasses such as XRGF39.

**Conclusions for CineVault (unchanged direction):**
- Automatic hardware-stereo activation cannot be done through any documented, licensed API today. CineVault keeps detecting the mode from Android's display mode and window geometry, and relies on the documented button press. No HID or WebHID commands are sent: hardware-writing experiments stay gated behind written vendor terms and owner approval.
- **Read-only diagnostics now available to the owner** (b8, no extra tools):
  - Capture Studio › Record Trace (with the before-Start pre-roll) and Settings › Diagnostics › Session record display mode, physical timing, refresh rate, window size, the dual-eye decision, every glasses geometry decision, first frame, and decoded or effect output size.
  - Full experience › Packed 3D captures the exact packed frame CineVault sends.
- **Android-only evidence guide (for a WP1 run):**
  1. Connect the glasses in 2D.
  2. Start Record Trace.
  3. Press the 3D combination.
  4. Open the 3D film and wait for the split.
  5. Show, then hide, the controls.
  6. Minimize, then return.
  7. Take a Full experience › Packed 3D screenshot.
  8. Stop the trace and share `Downloads/CineVault/Traces/CineVault_b<build>_Trace_….txt` with the screenshot.

  The trace's `mode=` / `refresh=` / `geometry` lines and the packed frame tell CineVault-side geometry apart from glasses-side optical behaviour.
- **Capability report:**

  | Capability | Status |
  |---|---|
  | Dual-eye output (detected from Android geometry) | Supported |
  | Manual hardware 3D (button) | Supported |
  | Automatic activation | Not available through a documented API |
  | Mode readback | Inference only |
  | Firmware-specific behaviour | Unknown |
  | Companion-app interaction | Not used |

- **Reconnect behaviour (b8, firmware 20260110):** after an unplug in 3D the glasses can come back at 1920 × 1080 (dual=false). CineVault separates the desired state (3D before the unplug) from the confirmed state (Android geometry now) and prompts for the glasses' own control. No HID or USB mode command is sent. No vendor API for mode readback or activation was found, so the confirmed state stays an inference from geometry.

- **b9 observation (timing only, not readback):** mode IDs 57/59/60/62/63 alternate between 3840 × 1080 and 1920 × 1080 in step with the owner's manual switches. Display ID 2 is reused and presentation instances change. A quick display removal and re-add is not taken as a manual choice; the reconnect prompt is decided by what the film allows. No device commands were added in b10.
