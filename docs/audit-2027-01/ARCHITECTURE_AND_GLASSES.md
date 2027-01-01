# Architecture, performance and glasses

> Source: b18, `3fd155e8`. Reading only. No device, no vendor app and no SDK was used.

## 1. Who owns what today

```mermaid
flowchart TD
  Intent[Open with, share, widget tap] --> MA[MainActivity and CineVaultApp]
  PS[ProfileSession, ProfileStore, ParentalPolicy<br/>process-wide] --> MA
  Lib[(Library database)] --> MA
  Sec[(Secret list, encrypted)] --> MA
  MA -->|filtered list| Screens[Home, Library, Search, Voice]
  Sec --> Screens
  MA --> VP[VideoPlayerScreen<br/>about 2,100 lines]
  VP --> Holder[CineVaultPlayerHolder] --> Svc[Playback service]
  VP --> Studios[Picture, Audio, Subtitle, Glasses, Cast]
  VP --> Hist[(History, positions per profile)]
  Lib --> Widget[Widget]
  Hist --> Widget
  Sec --> Widget
  Sync[SyncStores] <--> Hist
  Sync <--> PS
  Sync <--> Meta[(Matches, artwork)]
  Near[Nearby server] --> Lib
  Near --> Sec
```

Each reader applies the privacy rules itself, in about 70 places. A new feature is unsafe until someone remembers the filter. `VideoPlayerScreen` is about 2,100 lines, and 235 top-level objects hold state for the whole app. No automated test covers the joins between storage, sync, profiles and the widget.

## 2. Proposed target, in small steps

```mermaid
flowchart TD
  Start[Profile start-up, one path] --> VL[VisibleLibrary<br/>profile, Kids, Secret, restricted]
  Lib[(Library database)] --> VL
  Sec[(Secret store)] --> VL
  VL --> Screens[Screens, voice, widget]
  VL --> Share[Nearby, Cast, DLNA, capture, Trakt]
  Screens --> PO[PlayerOwner<br/>one ExoPlayer]
  PO --> Src[SourceRouter<br/>local, SMB, SFTP, web with login]
  PO --> Studios[Studios as clients]
  Share --> Http[One bounded local server core]
  Sync[Sync with safe file identity] --> Stores[(Per-profile stores)]
  PO --> Stores
```

1. Data and privacy repairs first. They matter more than structure.
2. Skip ambiguous file names in sync, then use a stronger identity (F-05).
3. Play network films through their own source, and send a login only to its own server (F-06).
4. Introduce one `VisibleLibrary`. Move the widget first, then sharing, then the screens.
5. Share one bounded local server between Cast and Nearby.
6. Take the player apart last, one piece at a time, repeating the b18 checks that passed. No rewrite.

## 3. Performance, from reading

None of this was measured. Measure before changing.

| Where | What the code does | Finding |
|---|---|---|
| Home | Asks for each film's position on every redraw, and the hero picture redraws every 7 seconds | G-04 |
| Library scan | Converts the whole library to text on the main thread every 8 updates, twice | G-04 |
| Scan | Repeats online lookups for data that doesn't exist, once per episode | G-14 |
| Picture under load | Weakens the look but keeps nearly all graphics work | A-10 |
| StereoVision | Its limit counts the rebuild alone, not rebuild plus PRISM | A-14 |
| Cast | Reads encrypted settings again for every 64 KB sent | D-12 |
| Opening a film | Starts the Cast service twice | D-14 |
| Glasses | Each pointer move redraws the Halo layer; 3840 × 1080 is drawn per film frame | Cost unknown |

**First measurements worth taking:** a Perfetto trace of Home with a large library, one of a scan, and the live graphics clock with Crystal plus Balanced at 24 and 60 frames a second.

## 4. Glasses: states and gaps

Lines starting with MISSING or AMBIGUOUS are the gaps. `PVS` is `PlayerVideoSurface.kt`, `PC` `picture/PictureController.kt`, `VPS` `VideoPlayerScreen.kt`, `Renderer` `glasses/display/CineVaultExternalComposeRenderer.kt`, `Runtime` `SharedCineVaultExternalRuntime.kt`, `Prefs` `glasses/stereo/StereoModePrefs.kt`.

```mermaid
stateDiagram-v2
    [*] --> NoGlasses
    NoGlasses --> AskType: unknown display added, DisplayChoice.kt 45
    AskType --> Browse2D: user picks Glasses, DisplayChoice.kt 57-60
    NoGlasses --> Browse2D: known glasses, 16 by 9 timing, Runtime 60-67
    NoGlasses --> Browse3D: known glasses, 3 to 1 timing, Renderer 232
    Browse2D --> Browse3D: mode change on same display, Renderer 160-181 and 279-292
    Browse3D --> Browse2D: mode change on same display, Renderer 279-292
    Browse2D --> Film2D: film opened, PlayerOutput.kt 28-43
    Browse3D --> EyePending: film opened, PVS 107-113

    state "Film, glasses in 2D, whole frame shown" as Film2D
    state "Black mask, waiting for eye stage" as EyePending
    state "Flat film copied to each eye" as Copy3D
    state "SBS or T/B shown per eye" as Stereo3D
    state "Blocked, HDR or protected" as Blocked3D
    state "Display lost, film paused" as Lost

    EyePending --> Copy3D: Auto or 2D layout, first frame shown, PC 342-347
    EyePending --> Stereo3D: SBS or T/B layout, first frame shown, PC 342-347
    EyePending --> EyePending: 8 s timeout, text shown, mask kept, PC 254-259
    EyePending --> Blocked3D: HDR or DRM, flat or T/B film, PVS 164-175 and 213-220
    Copy3D --> EyePending: layout chosen, AppCinemaVoidPad.kt 151, Prefs 47-60
    Stereo3D --> EyePending: set back to Auto or new film, Prefs 47-60, VPS 450-460
    Film2D --> EyePending: glasses to 3D, same display, PVS 87-88 and 107-113
    Copy3D --> Film2D: glasses to 2D, same display, PC 1010-1030
    Stereo3D --> Film2D: glasses to 2D, same display, PC 1010-1030
    Blocked3D --> Film2D: glasses to 2D, user presses Play

    Film2D --> Lost: unplug, ExternalDisplayState.kt 64-68, VPS 526-531
    Copy3D --> Lost: unplug or switch, 3D wanted flag set, Renderer 506-511
    Stereo3D --> Lost: unplug or switch, 3D wanted flag set, Renderer 506-511
    Lost --> Film2D: back in 2D within 45 s and 3D not wanted, VPS 521-523
    Lost --> EyePending: back in 3D within 45 s, Renderer 293-296, VPS 521-523
    Lost --> Prompt3D: back in 2D with 3D wanted, Display3d 87-89
    Prompt3D --> EyePending: glasses switched to 3D, Renderer 293-296
    Prompt3D --> Film2D: user presses Play, VPS 497-500
    state "Prompt to return to 3D, film paused" as Prompt3D

    Copy3D --> Prompt3D: AMBIGUOUS a 2D film also lands here, B-01
    EyePending --> BlackForever: MISSING exit for SBS over 4096 wide, B-06
    Stereo3D --> FlatWrong: AMBIGUOUS detection saved off, B-04
    Stereo3D --> Copy3D: AMBIGUOUS global 3D Off or lost confirmation, B-02 and B-08
    state "Black with sound" as BlackForever
    state "One flat frame across both eyes" as FlatWrong
```

### Special cases

| Case | What the code does | Verdict |
|---|---|---|
| Unplug while in 3D | Pauses, remembers that 3D was wanted, resumes only if 3D returns within 45 s | Works for 3D films. **Wrong for 2D films** (B-01) |
| App closed by Android | The film route is plain in-memory state (`MainActivity.kt:645`), so the app reopens on a browse screen. Layout choice is saved; "3D was wanted" is not | **Missing** film restore |
| Display ID reused | A disconnect clears the disabled flag (`ExternalDisplayLifecyclePolicy.kt:24-29`) | Handled. **Ambiguous** if removal and return arrive in one update |
| Rotation of the tablet | The activity handles it itself (`AndroidManifest.xml:58`); the glasses window is separate | Handled by reading |
| Multi-window | Resizable, same handling. The glasses window stays while the app is only in the background (Runtime:48, 94-95) | Handled. Running the app itself *on* the external display is **not covered** |
| Half-SBS set back to Auto | Saves Auto for this file, rebuilds to a flat copy. The layout prompt will not return unless "Forget" is used. Eye Swap is kept | Clear in code, **unclear to the user** |
| 3D film then 2D film | Per-film binding is replaced, zoom reset, old effects removed (PC:499-508) | No carry-over found. It may rebuild twice |


### The failed Half SBS film: ranked guesses

| Rank | Possible cause | What would settle it in a trace |
|---|---|---|
| 1 | Saved confirmation not in force, so the film opened in Auto (B-07, B-08) | `packing=AUTO` |
| 2 | Automatic 3D detection saved as off (B-04) | `auto=false` with `surface=3840x1080` |
| 3 | Global 3D Off (B-02) | `global=OFF packing=HALF_SBS` |
| 4 | Glasses came back in 2D | `timing=1920x1080 dual=false` |
| 5 | First frame not accepted, so the black mask stayed | `eye frame timeout` |
| 6 | Eyes reversed by a stored swap (B-03) | `swap=true` |
| 7 | HDR, Dolby Vision or BT.2020 file, stretched (B-13) | `protectedHdr=true installed=false` |
| 8 | Wrong 3D frame shape from window timing (B-09) | `eye stage sbs ... output=2160x1080` |
| 9 | 3D was right, but StereoVision stayed on Standby | Reason text on the Rebuild page |


None is proven. Lane A adds two: untagged 10-bit HEVC may skip the picture stage, and a 2:1 pixel shape in the file would make it look twice too wide.

## What is new on the glasses

- **RayNeo:** the [official download page](https://www.rayneo.com/pages/download) offers the RayNeo XR app for Air glasses on Android 8+. It looks legitimately obtainable, though the link leads to a leiniao.com host. The page does not name Air 4 Pro. The compatibility list was not opened.
- **RayNeo terms:** the [website terms](https://www.rayneo.com/policies/terms-of-service) cover the site and shop. They do not name the app and have no reverse-engineering clause, but copying the service needs permission. The app's own licence was not read. Static analysis is therefore **unclear**: do not start it until that licence is read or RayNeo agrees in writing.
- **VITURE:** the [SDK page](https://www.viture.com/en-SG/developer/glasses-sdk/glasses) lists models with USB IDs, Android arm libraries, brightness, volume and a display-mode header. An [earlier post](https://www.viture.com/blog/developer/viture-xr-glasses-sdk-for-android) says 2D/3D switching works on Android 8+. Neither page states licence, readback or error codes. It also includes an opt-in usage reporter, which CineVault should leave off.
- **XREAL:** [SDK 3.1.0](https://docs.xreal.com/Getting%20Started%20with%20XREAL%20SDK) is Unity-only, needs a companion app and supports selected hosts. No native route or mode-switch call was found on that page.
- **Rokid:** two searches found manuals and third-party pages, but no official native SDK page. That does not prove none exists.

## Capability matrix

"Detect" means recognising the model. "Switch" means a supported call exists. "Confirm" means the hardware itself reports the result. These are three separate facts.

| Brand / model | Detect | Read mode | Switch by supported API | Confirm by hardware | IMU | Brightness / volume | Licence | Evidence | Confidence |
|---|---|---|---|---|---|---|---|---|---|
| RayNeo Air 4 Pro | Display name or product key. USB ID is shared with Air 3S Pro | Inferred from screen shape | None found | None found | Unity docs, model support unverified | Unity luminance only; no volume API | SDK terms unread | RAYNEO_FEASIBILITY.md, B4 section 2 | High that none was found |
| VITURE One, Lite, Pro, Luma, Beast | Vendor publishes USB IDs | Not stated; shape inference possible | Vendor claims yes; per-model support unverified | Not stated | Yes | Yes, details not on page | Not stated | Links above | Medium |
| XREAL Air 2, One | Display only, unverified | Shape inference, unverified | Not found | Not found | Yes, in Unity | Not found | Not on page | Link above | Medium |
| XREAL Air 2 Ultra | Same | Same | Not found | Not found | Yes, 6DoF in Unity | Not found | Not on page | Link above | Medium |
| Rokid Max, Max 2 | Display only, unverified | Shape inference, unverified | Not found | Not found | Not established | Not established | Not found | Search only | Low |
| Unknown USB-C display | Android display event; product identity on Android 12+ when reported | Width to height of 3:1 or more suggests 3D | None | Ask the user | No | Android volume only | Not needed | DisplayChoice.kt, GlassesDisplay3d.kt | High |

**GPL-3.0:** closed vendor libraries inside a GPL app are a licensing conflict unless terms and an exception allow it. This needs written vendor terms and proper legal advice. Talking to a separately installed vendor app is cleaner only if the vendor documents that interface.

**Testing without hardware:** no vendor emulator for the glasses was found on the pages read. Use a fake adapter for logic. Android's simulated secondary display can test layout, but it cannot prove optics, USB or vendor behaviour.

## Proposed Universal Glasses Connect

```mermaid
flowchart LR
  A[Android display events] --> R[GlassesConnection]
  U[USB list, no permission needed to read IDs] --> R
  R --> G[Generic adapter: default]
  R -. written terms + approval .-> V[Vendor adapter]
  G --> S[State: model, mode, source, age]
  V --> S
  S --> X[Existing renderer and glasses session]
  S --> P[Guidance: press the glasses button]
```

```kotlin
interface GlassesAdapter {
  val id: String
  fun match(d: DisplayFacts, usb: UsbFacts?): Match          // NONE, POSSIBLE, EXACT
  val capabilities: Set<Capability>                          // empty unless proven for model + firmware
  fun observe(): Flow<ModeReading>
  suspend fun requestMode(mode: EyeMode, attachment: Long): SwitchResult
}
data class ModeReading(val mode: EyeMode, val source: Source, val atMs: Long)
enum class Source { USER_SAID, SCREEN_SHAPE, VENDOR_REPLY, HARDWARE_READBACK }
enum class SwitchResult { CONFIRMED, SENT_UNCONFIRMED, DENIED, TIMED_OUT, UNSUPPORTED }
```

```mermaid
stateDiagram-v2
  [*] --> Disconnected
  Disconnected --> Identifying: display added
  Identifying --> Ready: known or user chose Glasses
  Identifying --> PlainScreen: TV or Monitor
  Ready --> Asking: user taps Switch, adapter supports it
  Ready --> Guided: no supported switch
  Asking --> Switching: USB permission granted
  Asking --> Guided: denied
  Switching --> Ready: confirmed
  Switching --> Guided: timeout or mismatch
  Guided --> Ready: screen shape changes
  Ready --> Disconnected: unplugged
  Switching --> Disconnected: unplugged
  PlainScreen --> Disconnected: unplugged
```

Rules:

- **Unknown displays:** ask once, remember for the session, then use the generic adapter and manual guidance.
- **Permission:** ask only when the user taps Switch. Never at plug-in. A denial is not repeated during that connection.
- **Failure:** wait a few seconds at most, never retry by itself, keep the film position and paused state, then show the button instructions.
- **Unplug:** cancel pending requests. Each request carries the attachment number, so an old one cannot act on a new connection.
- **Honest wording:** "3D detected from screen shape" is different from "3D confirmed by the glasses".

**Fit with current code:** `ExternalDisplayState` already supplies events, `DisplayContinuity` already recognises quick reconnects, and `GlassesDisplay3d` becomes the screen-shape source. `DisplayChoice` becomes the generic matcher. Nothing in the renderer needs to change for the first stage.

**Order:** fix D-05 and D-11, add the interface and fake adapter, then ask VITURE and RayNeo for terms. Add no vendor code before that.


## 5. Is RayNeo's own app open for study?

**Not yet.** It looks officially obtainable, but the site terms don't mention it and its own licence wasn't read. I did not download it. What is needed first: the licence text from the owner's own copy, or written consent from RayNeo. REA, JADX, Apktool and Ghidra are ready if that is settled.
