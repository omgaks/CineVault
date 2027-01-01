# Design and use: review and concepts

> "Now" pictures are redrawn from the b18 source, not screenshots. "Proposed" pictures are original ideas. Nothing is built. Phone sizes assume 392 × 852 dp. The July 2026 screenshots in the repository are older than the redesign and weren't used as evidence.

## Result

Home, Library, Settings, onboarding and profiles follow one clear system. The player and its older windows don't yet. Three causes explain most of it: size follows orientation instead of room, a fix reached one window and not the others, and new buttons weren't added to older rules.

**No redesign advised** for Home, Library, film details, Audio Output, Cinema Void's rail, Network pairing and the tablet's Picture Studio. Their problems are in ordering, rules or wording, listed in the register.

## Concepts

| | Concept | Fixes | Your choice? | Order |
|---|---|---|---|---|
| C4 | 3D layout question | E-01 | A or B below | 1 |
| C8 | First start | E-03 | No | 1 |
| C3 | Picture on a sideways phone | E-02 | A recommended | 1 |
| C1 | Player on the Pad 7 | E-04, E-05, E-06, E-12 | No | 2 |
| C9 | Capture Studio on a phone | E-10, C-03 | No | 3 |
| C7 | When a film won't play | E-11 | No | 3 |
| C10 | Glasses status card | D-05, D-15, B-04 | No | 3 |
| C6 | TV remote | E-07, E-14 | Full row or small step | After a TV test |
| C2 | Player on an upright phone | E-04, E-06, E-12 | **A or B** | After your choice |
| C5 | Controls in the glasses | E-04, E-12 | **Full or shorter set** | After a check in the glasses |

### C4. Which 3D layout is this film?
![C4](concepts/C4_3d_layout_question.png)
Option A (drawn): try it, then confirm. Option B: one tap saves at once, which is faster but stores mistakes more easily. I recommend A.

```mermaid
flowchart TB
  subgraph Now
    direction LR
    a1[Open film] --> a2[Message for 1.3 s] --> a3[Find the pill] --> a4[Read six names] --> a5[Tap]
    a2 -. missed .-> a6[Never asked again]
  end
  subgraph Proposed
    direction LR
    b1[Open film] --> b2[Card waits] --> b3[Tap a drawing] --> b4[Look in the glasses] --> b5[Yes, remember]
    b4 -- wrong --> b3
    b2 -- later --> b6[Asks next time]
  end
```

### C8. First start
![C8](concepts/C8_first_run.png)

```mermaid
flowchart TB
  subgraph Now
    direction LR
    a[Choose Folder] --> b[Empty Library] --> c[Search in Settings]
  end
  subgraph Proposed
    direction LR
    d[A folder I choose] --> e[Android folder picker] --> f[Folder added]
  end
```

### C3. Picture on a phone held sideways
![C3](concepts/C3_phone_sideways_picture.png)

### C1. Player on the Xiaomi Pad 7
![C1](concepts/C1_tablet_player.png)
Alternative: fewer pills with a More button. It gives a calmer picture but makes six tools two taps away. Not recommended for the tablet, where there is room.

### C2. Player on an upright phone
![C2](concepts/C2_phone_portrait.png)

### C5. Controls in the glasses
![C5](concepts/C5_glasses_each_eye.png)

### C6. Player with a TV remote
![C6](concepts/C6_tv_remote.png)

### C7. When a film won't play
![C7](concepts/C7_playback_problems.png)

### C9. Capture Studio on a phone
![C9](concepts/C9_capture_phone.png)

### C10. Glasses status card
![C10](concepts/C10_glasses_connect.png)

## Readability, computed

Small text should reach 4.5 to 1.

| Text | App background | Window over grey film | Window over white film | White film, window at 80% |
|---|---|---|---|---|
| Main text | 18.3 | 10.7 | 5.1 | 10.1 |
| Second text | 8.3 | 4.9 | **2.3** | 4.6 |
| Amber | 12.6 | 7.4 | 3.5 | 7.0 |
| Hints (TextFaint) | **3.7** | 2.2 | 1.0 | not advised |

## Accessibility
- 251 text sizes in 53 files are below the owner's 12 sp minimum. Some are in unused code.
- TalkBack users can't seek, and switches have no spoken name (E-09, E-13).
- The controls close 9 seconds after opening, even while they are being used (E-14).
