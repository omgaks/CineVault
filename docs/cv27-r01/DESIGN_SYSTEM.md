# CineVault design system proposal (CV27 R02, R03)

For Codex to build in Compose, and for Ash to approve by looking at boards D1 to D13. Proposal only: no interface file was changed. Sizes are dp, text is sp. Tokens keep b18's Space Glass colours; only sizes, darkness and states change.

## 1. Rails, exactly as ordered

| | Left | Right |
|---|---|---|
| 1 | HARDWARE | CONNECT |
| 2 | AUTOPLAY | AUDIO ¦ *device* ▾ |
| 3 | SPEED 1× | SOUND FX |
| 4 | SLEEP | PICTURE |
| 5 | PIP | STEREOVISION *(3D films only)* |
| 6 | LOCK | SUB STUDIO |

Every pill is full: icon and word. No "More". When StereoVision is hidden, Sub Studio moves up; no gap stays.

| | Tablet | Phone upright | Phone sideways | Glasses, each eye |
|---|---|---|---|---|
| Pill height / gap | 48 / 8 | 48 / 4 | 48 / 4 | 48 / 6 |
| Left width | 148 | 126 | 138 | 142 |
| Right width | 168 | 160 | 160 | 168 |
| Audio width | 200 | 188 | 188 | 200 |
| Text / icon | 13 / 20 | 12 / 18 | 12 / 18 | 13 / 20 |
| From the edge | 16 | 14 | 12 | 56 |
| First pill at y | 58 | 72 | 8 | 72 |

Right pills align to the right edge, so the longer Audio pill grows inward only.

## 2. Tokens

| Token | Value | Use |
|---|---|---|
| Pill fill | `#141822` at 78% (now 40%) | On a pure white scene, text contrast rises from 2.3 to 7.9 (calculated). Coloured icons reach 3.3 to 5.7; 3 is the minimum |
| Window fill | `#080A10` at 80% or more (now 62%) | |
| Border | 1.2, accent at 80% | Selected: 2, accent at 100% |
| Text | `#F5F3EE`, second line `#A8A6A0` | Never under 12 sp |
| Radius | Pills round; rows 12; buttons 13 | Windows keep the cut corners, 18 |
| Spacing | 4, 8, 12, 16 | |
| Type | 15 bold title, 14 row, 13 pill and button, 12 detail | System text size respected up to 200% |
| Motion | 120 ms press, 180 ms window | None with "reduce motion" |

**Accents by job:** mint = device and window, gold = time and text, violet = sound effects and sleep, sky = connection and audio, rose = picture, StereoVision amber `#FFB74D`, coral `#FF9F6E` = attention and Lock. Red is only for a real failure. An accent never carries meaning alone; a word or sign goes with it.

## 3. States for every control

| State | Look |
|---|---|
| Normal | Accent border 80% |
| Pressed | Accent fill 24% |
| Focused (remote, keyboard, glasses pointer) | White ring 2.5, outside the border |
| Selected | Accent border 2, fill 15% |
| Active | Selected, plus a small light only if it is really running |
| Standby | Hollow sign and a reason in the window |
| Not available | Grey icon, reason on tap. Never silent |
| Stopped | Coral border, sign, reason |

## 4. Audio pill (D3)

```
[ 11 | ♪18 | 4 | AUDIO | 7 ] │1 [ 7 | device 18 | 4 | name, flexible | 14 ▾ | 7 ]
```

- One `Row` with two clickable children, each with its own ripple, focus and spoken name. Divider 1 wide, 10 in from top and bottom, white at 23%.
- Left: at least 80 × 48. Right: the rest, never under 96.
- Name = the output Android reports as the one in use, not the last tap. Short name: remove the maker, then the model number, then cut with "…". Table for known devices first ("RayNeo", "Speaker", "TV").
- **Switching:** grey name and a turning sign from the tap until Android confirms, at most 5 s. Then either the new name, or the old one with the coral sign.
- **Fallback:** coral sign. Right half offers the earlier device first.
- Spoken: "Audio tracks, Japanese. Button." and "Audio output, RayNeo Air 4 Pro. Opens list."
- Width under 360: right half shows icon and arrow only.
- The same output list is a page inside Audio Studio. One source of truth for both.

## 5. StereoVision (D4)

**When shown:** the film is confirmed 3D, or its file name or file says 3D, or the owner chose a 3D layout. Hidden for ordinary 2D, also when the glasses are in 3D. A film with unknown layout shows *Standby*, so the layout question can be reached there.

| State from the engine | Pill | Window line | Button |
|---|---|---|---|
| Switch off | Grey, no sign | Off | Details |
| On, not running, can be fixed | Amber, clock | Standby · *reason* | The remedy, for example **Confirm layout** |
| Running, Adaptive chosen | Glow, A | Active · Balanced *(or Lite)* | Hold to compare |
| Running, Lite / Balanced chosen | Glow, one / two bars | Active · Lite / Balanced | Hold to compare |
| Eased | Glow, small arrow | Reduced · Lite · *reason* | Hold to compare |
| Film can't use it | Grey, barred circle | Not available · *reason* | Details |
| Heat / lost frames ended it | Coral, sign | Stopped for this film · *reason* | Details |

- Glow = frames were rebuilt in the last second, from the engine's own count. Never from the switch.
- Window 312 wide, 240 high, 334 with Details; scrolls below that. Opens beside the pill; Picture Studio stays closed.
- **Hold to compare** must be a plain bypass inside the running pass. Switching the effect off, as today, restarts the film (VERIFICATION.md, section 5).
- It reads and writes the same saved setting as Picture Studio. No second switch state.
- The engine must give two things it lacks today: the reason for *Reduced*, and a remedy code beside each standby reason (TERMINOLOGY.md, section 3).

## 6. Windows

| Window | Size | Scrolls |
|---|---|---|
| Picture Studio | 392 × 420 | Right side, tabs stay |
| Sound FX Studio | 340 × 372 | Yes |
| Sub Studio | 340 × 372 | List only, tabs stay |
| Quick Connect | 320 × 372 | List only |
| Audio Studio | 340 × 344 | Yes |
| Audio output | 300 × 262 | Yes |
| StereoVision | 312 × 240 | Details only |

- One 44-high title row: icon, name, switch if any, Close. Close is a 48 touch target.
- Height is never more than the free space: on a sideways phone the play buttons and seek bar hide while a window is open.
- One window at a time. Opening another replaces it. Tap outside or Back closes it and focus returns to its pill.
- Controls stay visible while a window is open or while any remote key was pressed in the last 9 s.

## 7. Remote, keyboard and glasses pointer
- Play has focus first. Left goes to the left rail, right to the right rail, down to the seek bar. Within a rail up and down move; the ends don't wrap.
- On Audio, left and right move between the two halves before leaving the rail.
- In the glasses both eyes get one drawing at the same place, no added depth, 56 from the edge.

## 8. Order of work for Codex

| Step | What | Files (b18) | Risk |
|---|---|---|---|
| 1 | One `RailPill` and one `SplitPill` component with all states, and screenshot tests | new file | Low |
| 2 | Rails in the approved order from one list | `PlayerLeftPills.kt`, `PlayerTopIconCluster.kt` | Medium: muscle memory |
| 3 | Real audio route name and "switching" state | output panel | Medium: needs devices |
| 4 | StereoVision window and pill states from the engine | `PicturePanel`, engine state | Medium |
| 5 | Window sizes and the height rule | each studio | Medium |
| 6 | Other screens, SCREENS.md | per screen | Low each |

Each step is its own commit, with Ash's look at real screenshots before the next. `PlayerDisplayLayout.kt` decides "small phone" by height under 760; the Pad sideways falls under it, which is why its pills shrink (E-04). Use width and height together.

**Accept when:** nothing is clipped at 320, 360, 392, 600 and 1103 wide and at text size 100, 130 and 200%; every target is at least 48; a film in 2D never shows StereoVision; the Audio name equals Android's route in all five switches of ACCEPTANCE.md 5.2.

## 9. Owner decisions
1. The boards themselves.
2. On an upright phone, may a wide film sit about 70 dp lower, so that the pills don't cover it (D6)?
3. Names: "Light, Standard, Max" for picture strength, and "3D Layout" for the layout panel (TERMINOLOGY.md).
4. Sizes in the glasses, after a look through the RayNeo.

## Contribution
- **Role:** lead, interface design (Claude). Screens D7 to D13 by the design specialist (SCREENS.md).
- **Tools really used:** b18 Compose source, HTML drawing kit, Chromium screenshots.
- **Not checked:** no app run, no Compose code, no device. Text fit and real contrast must be measured in the real app.
