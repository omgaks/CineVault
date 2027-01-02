# R07: Universal Smart Glasses Engine

> Source: b18, `3fd155e8`, read only. Web pages read 2 January 2027 (several came from stored copies dated October 2026 to January 2027). No glasses, phone, vendor app or SDK was used. The prototype runs on a computer with mocks only.

## In short

1. **CineVault should support any glasses as a display, and switch none of them by itself.** No maker was found offering CineVault a switch whose licence and confirmation are both settled.
2. **Screen shape can miss 3D.** XREAL One and Rokid Max document a side-by-side mode that can use normal 1920 × 1080 timing. Android then sees an ordinary screen. CineVault must say "normal picture", not "2D confirmed".
3. **VITURE documents 2D/3D switching, but its licence is a serious obstacle.** The agreement ([read 2 January 2027](https://www.viture.com/en-SG/viture-sdk-license-agreement), effective September 2025) lets an app ship the compiled library, but section 2.1.8 forbids using it in a way that puts the SDK under an open-source licence, and it asks businesses to contact them. CineVault is GPL-3.0, whose own terms cover the whole app. **Don't add the SDK without VITURE's written exception** and, if it matters, legal advice; I'm not a lawyer.
4. **XREAL's own phone tool does switch its glasses to 3D.** That is new compared with the last audit. No call for other apps was found.
5. **A small prototype works.** It has 366 lines of plain Kotlin and 26 passing simulated tests. It proves the logic, not the hardware.

## 1. New public evidence

| Source | What it adds | What it leaves out |
|---|---|---|
| [XREAL One 3D guide](https://tutorials.xreal.com/docs/glasses/one-series/osd/3d-mode/) | 3D is chosen in the glasses' menu. Full SBS is 3840 × 1080, Half SBS is 1920 × 1080 | Whether Android sees a reconnect; any app call |
| [XREAL ControlGlasses](https://docs.xreal.com/Tools/ControlGlasses) | XREAL's helper app can put the glasses in 3D on connection and start a chosen AR app. It also checks firmware and refresh rate | Call names, readback, licence, model list |
| [Rokid Max manual](https://cdn.shopify.com/s/files/1/0628/5636/4211/files/Rokid_Max_User_Manual.pdf) | Hold the brightness button 2 s for an SBS mode, 8 s for 3840 × 1080. Needs USB-C video. The Rokid AR app needs Android 10 | Timing of the 2 s mode; any API |
| [VITURE SDK page](https://www.viture.com/en-SG/developer/glasses-sdk/glasses) | USB numbers now cover Pro 2, Luma family, Beast and Phantom Beast. Mode, brightness and volume share one public header | Mode call names, readback, licence |
| [VITURE Android post](https://www.viture.com/blog/developer/viture-xr-glasses-sdk-for-android) | 2D/3D switching was listed in version 1.0.1, and 3840 × 1080 or 1920 × 1080 can be chosen | Return values, permission steps, licence. The API guide is inside the download, which was not taken |
| [VITURE SDK licence](https://www.viture.com/en-SG/viture-sdk-license-agreement) | Read by the lead: object code only, inside your own app, for VITURE products; not under open-source terms; VITURE may end access at any time | Whether an exception for GPL apps is possible. The page first found by search is only a list of open-source parts |
| [RayNeo XR on the App Store](https://apps.apple.com/us/app/rayneo-xr/id6504473085) | Search shows an iPhone listing | The app's licence was not found. No Google Play listing appeared in this search |

**Android pages.** The [DeviceProductInfo page](https://developer.android.com/reference/android/hardware/display/DeviceProductInfo) was tried, but the tool returned only a menu. Android facts here come from the code and from links in `RAYNEO_FEASIBILITY.md`. No new Android audio or USB page was read.

**Open-source references.** [XRLinuxDriver](https://www.github.com/wheaney/XRLinuxDriver), [Breezy Desktop](https://www.github.com/wheaney/breezy-desktop) and [ar-drivers](https://docs.rs/crate/ar-drivers/latest) appeared in search. I opened none of them and copied nothing. **Their licences must be read before any use.** They can suggest questions for vendors, but they do not authorise sending commands.

## 2. Compatibility matrix

**D** documented by the maker · **R** retail or third-party text · **I** inferred · **S** simulated in our prototype · **P** physically seen by the owner · **?** unknown · **none found** means searched, not proven absent.

| | RayNeo Air 4 Pro | XREAL One series | XREAL Air 2 / Ultra | VITURE One, Lite, Pro, Luma, Beast | Rokid Max | Any USB-C display |
|---|---|---|---|---|---|---|
| Works as an external screen | P | I | I | I | D | I |
| Recognised by name | P (`XRGF39`) | ? | ? | ? | ? | Ask the owner |
| USB number published | Shared with Air 3S Pro, so not proof | ? | ? | D | ? | No |
| Full SBS, 3840 × 1080 | P, R | D | ? | D for the SDK, per model ? | D | I from shape |
| Half SBS at 1920 × 1080 | ? | D | ? | ? | I | Cannot be seen |
| Mode seen from shape | P for Full SBS | I for Full, **not possible for Half** | I | I | I for Full only | I |
| Switch by button | D | D | ? | ? | D | ? |
| Switch by the maker's own app | I | D on the tool page, model ? | D on the tool page, model ? | ? | D for "AR mode" | No |
| **Switch by CineVault** | none found | none found | none found | D that the SDK can, S here, **not allowed yet** | none found | No |
| **Mode confirmed by glasses** | none found | none found | none found | ?, S here | none found | No |
| Brightness / volume from an app | Brightness in Unity only | none found | none found | D, details ? | Buttons D, app ? | Android volume |
| Sound through the glasses | ? here | ? | ? | ? | D (has speakers) | I from Android's list |
| Same display id after a switch | P: id reused, or removed and added | ? | ? | ? | ? | ? |
| Licence for our use | Unread | Unread | Unread | Read: conflicts with open-source terms | none found | Not needed |

Sources: the links above, [RayNeo's 3D button article](https://www.rayneo.com/blogs/news/ar-glasses-side-by-side-3d-movies-console-gaming), the [retail listing](https://www.bhphotovideo.com/c/product/803487403-USE/rayneo_rayneo_air_4_pro_air_4_pro_ar.html) and the owner evidence in `RAYNEO_FEASIBILITY.md`. The last audit recorded no XREAL mode-switch call; that still holds **for third-party apps**.

## 3. Findings in the present code

| ID | Finding | Evidence | Status |
|---|---|---|---|
| U-01 | Half SBS at normal timing is invisible to detection. Only 3:1 or wider counts as 3D | `GlassesDisplay3d.kt:66-67, 79-84` | Confirmed by reading |
| U-02 | The manual "On" switch may draw that mode too wide. It treats each 960 × 1080 half as true shape, while the glasses would stretch it | `PlayerVideoSurface.kt:112`, `PackedEyeGeometry.kt` (`eyeRects`) | **Hypothesis**, needs such glasses |
| U-03 | The reconnect classifier is never told about glasses already connected when the app starts. Their first unplug and return is logged as a new display. This affects the trace and a counter, not the picture | `ExternalDisplayState.kt:36, 95-96`; `DisplayContinuity.kt:49-53, 69-70` | Confirmed by reading |
| U-04 | Only the first external display is used. With a TV and glasses together, Android's order decides | `ExternalDisplayState.kt:110-114` | Confirmed by reading; rare |
| U-05 | Glasses sound is recognised by three name fragments, mainly RayNeo. Other brands' USB sound counts as wired headphones. It may still play correctly, but under the wrong label | `AndroidAudioRouteDiscovery.kt:32-52` | Confirmed by reading; effect unknown |

D-05 (asked again after switching) and D-11 (weak calibration identity) still stand. The prototype shows a cure for D-05.

## 4. Architecture: the 12 parts

```mermaid
flowchart LR
  A[Android display callbacks] --> C[1 Connection]
  C --> I[2 Identity]
  I --> AD[5 Vendor adapter, if exact]
  I --> G[6 Generic fallback]
  AD --> CAP[3 Capabilities with evidence]
  G --> CAP
  REG[4 Mode registry] --> ST
  CAP --> ST[State machine]
  C --> RE[9 Reconnection label] --> ST
  U[11 Your choice] --> ST
  ST --> V[10 Verification] --> ST
  V --> SR[12 Safe recovery: show the button]
  ST --> L[7 Stereo layout: existing renderer]
  AU[8 Sound route: existing audio code] -.->|shown beside, never decides the mode| ST
```

| Part | Rule | Prototype | Today |
|---|---|---|---|
| 1 Connection | Each connection gets a new number, even if Android reuses the id | `Added`, `Removed`, `Snapshot` | `ExternalDisplayState.kt:55-96` |
| 2 Identity | A product key names a model, never a unit. A shared USB number is not enough | `DisplayFacts`, `Match` | `DisplayChoice.kt:17-25` |
| 3 Capabilities | Every claim carries its source. Unknown means unavailable | `CapabilityClaim` | Missing |
| 4 Mode registry | Lists what a model can do. Never says what is on now | `ModeRegistry` | Missing |
| 5 Vendor adapters | One per maker, only after written terms | `GlassesAdapter` and three mocks | Missing |
| 6 Generic fallback | Watches and explains. Sends nothing | `GenericDisplayAdapter` | The present behaviour |
| 7 Stereo layout | The renderer stays the single owner. The engine only informs it | `mode` | `PlayerVideoSurface.kt:87-92`, `PackedEyeGeometry.kt` |
| 8 Sound | Follows Android's audio list only | `AudioChanged` | `CineAudioRoutePolicy.kt:55-61` |
| 9 Reconnection | A label for the trace. It may carry "these are glasses", never "these are in 3D" | `Link` | `DisplayContinuity.kt:49-58` |
| 10 Verification | A reply counts only if it agrees with the screen shape | `fitsShape`, `settle` | `CineVaultExternalComposeRenderer.kt:279-296` |
| 11 Manual override | You win, until the shape changes or the glasses go | `UserSaysMode` | `GlassesDisplay3d.kt:21, 47-50`; renderer `:175-176, 230` |
| 12 Safe recovery | One request, one time limit, no retry, then the button line | `expire`, `Phase.GUIDED` | `GlassesDisplay3d.kt:87-89`, `ResumeAfterReconnect.kt:22-28` |

```mermaid
stateDiagram-v2
  [*] --> Disconnected
  Disconnected --> Identifying: unknown display added
  Disconnected --> Ready: known glasses added
  Disconnected --> Guided: same model back quickly, 3D before, normal shape now
  Identifying --> Ready: you choose Glasses
  Identifying --> PlainScreen: you choose TV or Monitor
  Ready --> Ready: shape changes, or you set the mode
  Ready --> Switching: you tap Switch and every gate passes
  Ready --> Guided: you tap Switch and a gate fails
  Switching --> Ready: reply and shape agree, or the shape reaches the target
  Switching --> Guided: refused, failed or 4 s passed
  Guided --> Ready: shape becomes 3D, or you set the mode
  Ready --> Disconnected: removed
  Guided --> Disconnected: removed
  Switching --> Disconnected: removed, request dropped
  PlainScreen --> Disconnected: removed
  Ready --> Ready: removal and return in one update, new connection number
```

**Gates before any command:** exact model, the maker's documentation, a hardware check of that model, and your tap. All four are needed. Mocks work only inside a simulation and are labelled "simulated".

## 5. The prototype

Folder: `prototypes/glassesengine/`. Main code is three files: `GlassesModel.kt` (58 lines), `GlassesAdapters.kt` (79) and `GlassesEngine.kt` (229). It has no imports at all, so no Android code. The mocks contain no vendor code, command or protocol.

Result of `run.sh` on the host, 2 January 2027:

```
JUnit version 4.13.2
..........................
OK (26 tests)
```

The tests cover attach, detach, 2D/3D return with the same or a new id, merged remove and add, add before remove, unknown display, TV, override, refusal, timeout, late reply, a failing adapter, restart and sound alongside. I also broke seven safety rules one at a time in a copy. Six were caught at once. The seventh, a late reply finishing a newer request, was missed, so I added a test that now catches it.

**Limits of the prototype**

- It does not yet take the saved "Detect automatically: Off" choice (`GlassesDisplay3d.kt:41-45`). That must be kept when it is connected.
- With two displays it stays on the first, as the app does now (U-04).
- It expects the caller to send a `Tick` when the time limit passes, and to use one thread.
- It was not compiled into the app or checked with the app's own tests.

## 6. Moving there without breaking b18

Each step ships alone and can be switched off. **Codex owns the changes.**

| Step | Change | Must stay the same | Proof needed |
|---|---|---|---|
| 1 | Add the files and tests. Nothing uses them | Everything | Host tests |
| 2 | Feed the same callbacks to the engine, beside the present code. Write its answer to the trace only | Picture, sound, window | On both phones, engine and app agree on every switch |
| 3 | Let the engine remember the display type through a quick return (D-05), and seed the start list (U-03) | Mode still comes from the screen shape | The question appears once per model |
| 4 | Show the one-line status | No new window or pop-up | Screens on phone, tablet and glasses |
| 5 | Make `GlassesDisplay3d` read its state from the engine | 3:1 rule, per-eye shape, black mask, manual switch, Detect Off | Repeat the b18 glasses checks that passed |
| 6 | Add Half SBS layout for 1920 × 1080 glasses, chosen by hand | RayNeo output unchanged | A person with such glasses |
| 7 | One vendor adapter, off by default | Generic route still works | Written terms, then hardware checks |

**Accepted behaviour to protect**

- **Native 3D shape:** the engine never sets sizes. `PackedEyeGeometry.kt` stays in charge.
- **Single window:** never use the connection number as a reason to open a window. Keep the "already showing" check (`CineVaultExternalComposeRenderer.kt:71-73`) and the single repair (`SharedCineVaultExternalRuntime.kt:60-66`).
- **Same-id return in one update:** today the app's display record can look unchanged, and the lost-window repair handles it. Step 2 should record how often this happens.
- **Quick return:** no mode is guessed. Earlier 3D only leads to a question, and only if the film allows it (`GlassesDisplay3d.kt:87-89`).
- **Play after return:** keep the 45-second rule in `ResumeAfterReconnect.kt`. The engine does not start or pause films.

## 7. What you would see

**Quick Connect:** one new line at the top, above Cast. It is hidden when nothing is connected.

| Situation | The line |
|---|---|
| Glasses, ordinary picture | Glasses · normal picture |
| Screen turned wide | Glasses · 3D, seen from the screen shape |
| You set it | Glasses · 3D, set by you |
| 3D was lost | The button to press for that model |
| Unknown display | What did you connect? |

Tapping the line opens three choices: **Follow the screen**, **I see 3D**, **I see 2D**. A **Switch** button exists only when every gate has passed, so today nobody would see it.

**Cinema Void:** no new panel. The 3D Cinema pill already says "Glasses 3D" or "Glasses 2D" (`PlatinumPad.kt:87-89`). Change "Glasses 2D" to **"Normal picture"**, because Android cannot prove 2D. The glasses icon in the header keeps its colours.

**Settings:** the two present switches, manual 3D and automatic detection, could later become the same three choices.

## 8. The RayNeo app question

**Do not download or open the app for study yet.**

- **Where it comes from:** RayNeo's [download page](https://www.rayneo.com/pages/download) offers it, and its link leads to a leiniao.com address. The owner already has version 2.1.2 installed. An APK from a mirror site is not acceptable.
- **Licence:** still unread. The website terms do not answer it. This web search did not find the app's own agreement.
- **What is needed:** the agreement text from the owner's own app, or RayNeo's written consent. Then record the version, source, file fingerprint and signer, and work in an isolated copy.
- **What it could tell us:** whether the app switches the glasses, and roughly how. It would **not** give CineVault permission to send the same command.
- **Better first step:** ask RayNeo four questions. Is there an Android call to set the mode? Does it read the mode back? Which models and firmware? May a GPL-3.0 app use it?

## 9. Stop conditions

Stop, and keep the generic route, if any of these is true:

1. The maker's licence is unread, unclear, or conflicts with GPL-3.0.
2. The only source for a command is an open-source project, a forum, a captured signal or an opened APK.
3. The model cannot be told apart from another one. RayNeo Air 4 Pro and Air 3S Pro share a USB number.
4. The glasses cannot confirm their mode and the screen shape does not settle it.
5. A request would write firmware, settings that survive unplugging, or anything undocumented.
6. A step changes native 3D shape, opens a second window, or guesses a mode from a quick return.
7. Step 2 shows the engine and the app disagreeing, until the reason is known.
8. Anyone wants to advertise "automatic 3D for all glasses". It is not true today.

## 10. Recommended next steps

1. If VITURE support is wanted, ask VITURE in writing for an exception for a GPL-3.0 app. No SDK download before that.
2. The owner copies the RayNeo app's agreement text from its About or Settings screen, if it is shown there.
3. Codex takes step 1, then step 2, after the present b18 work.

## Contribution

- **Role:** lane U, glasses engine research and prototype.
- **Scope:** assignment section 10 only.
- **Tools used:** source reading, ten web calls (six page reads, four searches), host Kotlin compiler and JUnit 4.13.2. REA, JADX, Apktool and Ghidra were not used.
- **Not checked:** any glasses, phone or emulator; any APK or SDK; open-source licences; Android's own audio and USB pages; the app's existing tests; U-02.
- **From earlier work:** the RayNeo device facts, the RayNeo and retail links, and the D-05 and D-11 findings. I did not reopen those links.
- **Changed:** nothing in the app source.
