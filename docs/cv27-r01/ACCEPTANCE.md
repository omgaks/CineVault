# Test Lab review and physical acceptance

CV27-R01, lane V, 2 January 2027. Design and procedures for Codex and the owner. Based on b18, `3fd155e8`. No physical result is claimed here.

## 1. What is wrong today (read in source, last point host run)
- Three buttons per question, always open, and five questions even when one can't apply (`TestLab.kt:609-622`).
- Answers vanish when the page or Capture Studio is closed. Only numbered reference plans keep a one-line history.
- **Picture Quality and Complete System can never pass.** Two of their steps can only say `OBSERVED`, and the report counts that as incomplete (`LabPlan.kt:133-140`). Run 8dfe73a3 could not have ended better than `INCOMPLETE`.
- A film without subtitles can't pass either. One SKIP turns the human result into SKIP.
- `BLOCKED` also covers recordings that started and failed (C-06).
- The speed test on a test picture and the live time sit in the same result line.

## 2. Data model

Working Kotlin is in `prototypes/lab/LabVerdicts.kt`. 738 host checks passed.

### The nine things kept apart

| Shown as | Held in | Rule |
|---|---|---|
| Automated result | `Check.machine`: not run, pass, fail, observed, interrupted, not applicable | *Observed* never counts as passed by itself |
| Human verification | `Check.human`: awaiting, looks right, something's wrong, not sure | Can't change an automated failure. Can't be given before the check ran |
| Individual result | `Check.state` | Calculated, never stored |
| Overall result | `Run.overall` | Worst first. "Not for this film" isn't counted |
| Blocked | `Check.blocker`: 11 fixed reasons, each with its remedy | Only when the check could **not start** |
| Pending observation | state *Awaiting Your Review* | Stays until answered, over restarts |
| Physical acceptance | `Acceptance`: requirement, build, device, runs, who, when | **Separate record.** Never made from one run |
| Real GPU time | `Reading` with source *Real GPU time, film playing* | Shows number of readings. Two passes are never added |
| Speed test | `Reading` with source *Speed test, test picture, film paused* | Never under the live heading |

### States the owner sees

| Label | Meaning | Colour and sign |
|---|---|---|
| Passed | Ran and is right | Green, tick |
| Failed | Ran and is wrong, or you said so | Red, cross |
| Awaiting Your Review | Needs your eyes or ears | Amber, dot |
| Blocked · *connect the glasses* | Could not start. The reason is the remedy | Grey, lock |
| Partly tested · *38 of 60 s* | Stopped early, or you couldn't tell | Blue, half circle |
| Not run | Not started | Grey, ring |
| Not for this film | For example no subtitles | Grey, dash |

Every state has a sign and words. Colour is never alone.

**Overall line:** `Awaiting Your Review · 6 of 8 passed · 2 need you`.

### Saving
- Save after every tap and every finished step. One private file per run, written to a temporary file and then renamed.
- Keep: build, device, glasses name, plan, time, states, readings, and the one-way code of the film's revision that the Lab already uses. **Never** a film name, path or picture.
- Separate per profile. Not available in Kids. Keep the last 30 runs and every run an acceptance points to.
- Opening the Lab with open questions shows `Continue review · 2 left` first.
- If the app dies during a run: finished checks stay, the running one becomes *Partly tested*.
- An answer can be changed until the run is exported. Later changes add a new line with the time.
- Media from a run keeps today's rules: a separate yes, deleted with the run.

## 3. Compact controls

Use Codex's shared tokens if they differ. Sizes are dp, text is sp.

**Panel:** 360 wide at most, 320 at least, height up to 80% of the screen, scrolls down only. Padding 12. Gap 8. Corner 14.

| Part | Size | Exact text |
|---|---|---|
| Header | 40 high, text 15 bold | `Test Lab` and a 48 × 48 close button |
| Overall line | 32 high, text 13, icon 16 | `Awaiting Your Review · 6 of 8 passed · 2 need you` |
| Check row | 48 high, icon 20, name 13, result 12 right | `Picture moves` · `Passed` |
| Open detail | Under the row, text 12 | Readings, each with its source |
| Review card | 128 high, one question at a time | `2 of 4` at 12, question at 15, answers below |
| Answers | Three, equal width, 48 high, at least 92 wide, corner 10, gap 6, text 13 | `Looks right` · `Something's wrong` · `Not sure` |
| Answered | One 48 row | `Depth looks natural · Looks right` and `Change` |
| Problem choices | Appear only after `Something's wrong`. Two per row, 48 high | see below |
| Main button | Full width, 48 high, text 15 | `Start` · `Stop` · `Continue review` · `Save report` |

At 320 wide the three answers are 94 each, so all labels fit on one line at normal text size. At text scale 1.3 or more, stack them.

**Questions and problem choices**

| Question | Only asked when | After `Something's wrong` |
|---|---|---|
| `Is there one picture with natural depth?` | 3D film, glasses in 3D | `Two pictures in each eye` · `Too narrow` · `Black` · `Depth reversed` · `Hurts or flickers` |
| `Is the motion smooth?` | Always | `Small jumps` · `Freezes` |
| `Do lips and sound match?` | Sound is playing | `Sound early` · `Sound late` · `No sound` |
| `Can you read the subtitles?` | Subtitles are on | `Covered` · `Double` · `Too small` |
| `Does the saved video look and sound right?` | A clip was saved, with `Play clip` beside it | `No picture` · `No sound` · `Out of step` |

- "Eye alignment" and "comfort" become one question, as they are judged in the same moment.
- The first problem choice separates V-01, B-09 and B-06 without a trace.
- Buttons can't be pressed in the first 2 s of a card, to avoid a stray tap.
- Remote and keyboard: left and right move between answers, down goes on, focus ring 2 wide. TalkBack reads question, answer and "2 of 4".

**Trap to remove:** `Pause after step` becomes `Pause tests`. It waits for the running step to end and never marks it as interrupted.

## 4. From 46 pending checks to few owner actions

I don't have the list of 46, only its count. Sole should put each of its entries in one of these four boxes. The last column is the part I can derive from the b18 acceptance sheet.

| Box | Who closes it | What belongs there |
|---|---|---|
| **A. Computer** | Tests. The owner never sees it | Result rules, layout rules, truth table, file recovery, limits, text fit, file checks, packed/left/right identity |
| **B. Read along** | The app, while the owner does something else | Route, drops, heat, tier, GPU times, decoder, layout record, clip opened and decoded, length, screenshot size |
| **C. Your eyes and ears** | Owner, one tap | Depth, comfort, motion, lips, subtitles, saved clip |
| **D. Not now** | Waits | No hardware, not changed since last pass, or a Blocked item whose cause is unknown |

**Rules that shrink it**
1. One action may close many checks. Box B needs no extra step.
2. A check that passed on b18 stays passed in the next build, unless the change can reach it. Codex lists the touched requirements with each build. The 56 passes are not repeated.
3. Ask each question once per device and glasses mode, not once per feature or look.
4. Test the two ends, not every step between: Adaptive and Lite, 90 s and 180 s.
5. Vivo repeats only what depends on the device.
6. A failed or blocked check leaves the list only by a new run.

**Target: four sittings and no more than 16 owner answers.** Estimate, to be checked against Sole's list.

| Sitting | Time (estimate) | Owner answers | Closes |
|---|---|---|---|
| 1. Pad and RayNeo | 15 min | 7 | Native 3D, 2D in 3D mode, Rebuild, tiers (5.1) |
| 2. Pad, RayNeo for the clips | 25 min | 4 | 2D, sound switching, 3D and long clips (5.2, 5.3) |
| 3. Pad and RayNeo, one film | 35 min, mostly watching | 3 | 30-minute processing (5.4) |
| 4. Vivo | 8 min | 2 | Device differences (5.5) |

## 5. Procedures

**Before:** install the one named build. Charge above 50%. Screen at normal brightness. Use one confirmed Half SBS film, one with `HSBS` in its name that was never confirmed, and one 2D film. Start Record Trace before sitting 1. Stop at the first red result, save the trace, then go on with the next block.

"App" means CineVault reads the result. "You" means one tap.

### 5.1 Xiaomi Pad 7 and RayNeo: native 3D and 2D in 3D mode

| # | Do | Pass when | Who |
|---|---|---|---|
| 1 | Glasses in 2D, open the 2D film | One full picture, right shape | You |
| 2 | Switch the glasses to 3D while it plays | One picture in both eyes within 3 s, same place in the film, still playing | You |
| 3 | Open the never-confirmed `HSBS` film | One picture with depth, or a question that stays. **Never two pictures in an eye** | You |
| 4 | Capture Studio → Settings → `Left eye` → Screenshot | The image shows **one** picture | App, later you |
| 5 | Open the confirmed Half SBS film | One picture with depth, no black edges you didn't have before | You |
| 6 | Switch StereoVision on | Glows only when it really runs. Gap under 1 s, or none after the fix | App |
| 7 | Adaptive → Lite → Balanced | Film doesn't stop once the fix is in. On b18 a short gap is known (V-05) | App |
| 8 | Lab: Picture Quality, 60 s | 60 s measured, both live times shown with their counts | App |
| 9 | Answer the depth and motion questions | `Looks right` twice | You ×2 |
| 10 | Turn a subtitle on, show and hide the controls | Readable in both eyes, above the controls | You |
| 11 | Glasses to 2D, then 3D again | Returns to 3D by itself, no second question, a film you paused stays paused | App |
| 12 | Unplug for 5 s, plug in | Same film, same place. The app asks for 3D only for a 3D film (B-01) | App |

### 5.2 Ordinary 2D and sound switching, Pad 7

| # | Do | Pass when | Who |
|---|---|---|---|
| 1 | Play the 2D film on the tablet, Picture on, then Off | No stop after the first time | App |
| 2 | Play on the tablet speaker for 20 s | Audio pill names the real output | App |
| 3 | Connect Bluetooth while it plays | Sound moves within 3 s, name changes, film goes on | App |
| 4 | Watch a talking face for 20 s | Lips match | You |
| 5 | Pick another output in the Audio pill | "Switching" until Android confirms. If it fails, the old name returns | App |
| 6 | Turn the Bluetooth device off | The film **pauses** and the speaker stays silent (C-05) | App |
| 7 | Press Play, connect the glasses | Sound goes to the output shown, lips match | You |

### 5.3 Capture Studio

| # | Do | Pass when | Who |
|---|---|---|---|
| 1 | 2D, Clean, 5 s | Saved, opens, has sound | App |
| 2 | Glasses in 3D, Full, 20 s. Pause 5 s in the middle. Take 2 screenshots. Trace on | Length = recorded time, all files open | App |
| 3 | Play that clip, with a clap or a talking face | No jump at the pause, lips match at the start and the end | You |
| 4 | Start a take, pause the **film** at 20 s | A 20 s clip is saved: "Saved · film paused" | App |
| 5 | Start a take, press Home at 20 s | Saved, or a reason that is true | App |
| 6 | Extended on, 180 s, glasses in 3D | 3:00 clip, limit named, lips match in the last 10 s | App, You |
| 7 | During a take, change the look and then the tier | The take goes on | App |

Steps 4, 5 and 7 are known to fail on b18 (C-01, C-02, V-05). Run them only on the corrected build.

### 5.4 Thirty minutes of picture processing, Pad 7 and RayNeo

**b18 can't record this by itself.** The Lab measures 60 s, its table holds 120 s, and a trace stops at 20 minutes (`TestLab.kt:356,506`; `GlassesCapture.kt:41`). On b18 use two traces, 0 to 15 and 15 to 30 minutes. The corrected build should have a `30 minutes` plan that saves one line every 10 s (180 lines) plus every tier change, stop and heat change.

| # | Do | Pass when | Who |
|---|---|---|---|
| 1 | Confirmed Half SBS film, Crystal, StereoVision on Adaptive, room about 25 °C | Runs within 5 s | App |
| 2 | Play 30 minutes, touch nothing, not charging | Film never stops or pauses by itself | App |
| 3 | | Dropped pictures: at most 1% in total, and no minute above 3% *(proposed)* | App |
| 4 | | Heat never reaches *Severe*. Protection acting is **not** a failure if it is shown and playback stays smooth | App |
| 5 | | Real GPU times: last 5 minutes at most 20% slower than the first 5 *(proposed)*. Each pass alone | App |
| 6 | At 1, 15 and 29 minutes look at a face, hair and a dark scene | Comfortable, no flicker, no halo | You, once at the end |
| 7 | At the end watch lips for 20 s | Match | You |
| 8 | Switch StereoVision off and on | Normal picture, then back. No black screen | You |

Repeat with Lite only if step 3, 4 or 5 fails. One film and one rate (24 fps) says nothing about 60 fps.

### 5.5 Vivo X300 Pro

| # | Do | Pass when | Who |
|---|---|---|---|
| 1 | 2D film on the phone screen, portrait and landscape | All rail pills reachable, nothing overlaps | You |
| 2 | 5 s and 90 s Clean clips | Saved, open, have sound | App |
| 3 | Bluetooth on and off while playing | Same as 5.2 steps 3 and 6 | App |
| 4 | Lab: Playback, 60 s | No drops above 1%, own GPU numbers or "no graphics clock on this device" | App |
| 5 | If the glasses work with this phone: 5.1 steps 3, 5 and 9 | Same | You |

Without glasses on the Vivo, step 5 is *Blocked · connect the glasses*, not failed.

## 6. When something may be called accepted
- The requirement names the exact build and device, at least one saved run, and the owner's yes.
- No open *Failed* or *Partly tested* in it.
- The four-view fault closes only after 5.1 steps 3, 4 and 5 on the corrected build, **and** the earlier case is matched to a cause by its trace or screenshot. Otherwise write "not seen again, cause unproven".
- A computer or emulator result is never listed under physical acceptance.

## 7. Needed from Sole or the owner
1. `telemetry.tsv` and `report.json` of run 8dfe73a3. They settle the "playback interrupted" cause.
2. One trace or screenshot of the four-view picture, or a yes/no: was it a film with `SBS` in the name, or one confirmed before b18?
3. The list of 46 pending checks, to fill section 4.
4. One decision: the accepted sound offset in saved clips.

## Contribution
- **Role:** lane V, verification specialist (Claude subagent, read-only on the app).
- **Scope:** assignment section 13, with the capture parts of section 11.
- **Tools really used:** source reading, Kotlin compiler on the host for the data model and today's report rule.
- **Not checked:** the 46 entries, real screen fit of the controls, text scale on a device, any physical step. Times and the limits marked *proposed* are estimates to agree on.
