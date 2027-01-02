# Screen specifications, boards D7 to D13 (CV27-R03)

For Codex. Sizes are dp, text is sp. Boards: `boards/D7…D13`. Drawing source: `boards/source/rest27.js`.
"Now" was read in the b18 source (`3fd155e8`) and redrawn. Nothing was seen on a device. Paths are under `app/src/main/java/com/sole/cinevault/`.

## 0. Rules for all seven boards

| Part | Value |
|---|---|
| Compact window | Cut corners 18 at top left and bottom right. Border 1.6 in the window's accent. Fill #080A10 at 80% |
| Title row | 44 high, icon 20, title 15 bold, Close icon 20 in a **48 × 48** touch area. The drawing shows 44; let the touch area reach past the row |
| Window padding | 14 left and right, 8 bottom. Gap between parts 8 |
| Row | 48 high, 56 with a second line. Name 14, second line 12 |
| Button | 48 high, corner 13, text 13 bold, gap 8. One filled button per window |
| Choice bar | 48 high, corner 12, inner corner 9. Selected: accent fill 20%, border 1.5 |
| Chip | 48 high and at least 48 wide, full round, 13 bold |
| Fonts | Manrope for text, Newsreader for page titles, Plex Mono for measured numbers |
| Smallest text | 12. The drawings of "Now" keep today's smaller text |
| Accents | Cinema Void: #E0A64A, #A58BFF, #63D2E6, #72E0B4, #D08B5B, #D9D9DE. Others: amber #FFC24D, sky #6FC3FF, violet #C792FF, rose #FF6E8C, mint #7CE0C3, coral #FF9F6E |

**States, same everywhere**

| State | Look |
|---|---|
| Selected | Accent border and 20% fill, plus a tick or the word |
| Active or recording | Full-strength border, and the word or clock |
| Pressed | Fill 24% |
| Focused | White ring 2.5, 2 outside the edge |
| Disabled | 50%, still readable, with the reason in words |
| Waiting for you | Amber, with the action as its name |

**Scrolling.** Windows grow down, at most 80% of the screen height, then the body scrolls. The title row stays. Nothing grows sideways.

**Opening.** One window at a time. Back closes the inner page first, then the window. Focus returns to the pill that opened it.

**Large text.** From 1.3, button rows stack and second lines may wrap. At 2.0 the whole window scrolls, including the main button.

**TalkBack.** One stop per row. Order: name, state, hint. Pictures and drawings are silent. New notices are read once, politely. Recording clocks are read at start, pause and stop, never every second.

**Glasses.** Everything is drawn once for each eye at the same place, 56 from the edges, with no added depth. Sizes need a check in the RayNeo.

---

## D7. Cinema Void

**Sizes**
- Status line: 36 high, text 13, name 14 bold. Left "Cinema Void", centre glasses mark 34 × 15 and "RayNeo Air 4 Pro · 3D", right time and battery. On a phone the centre shows only "3D" or "2D".
- Rail: six pills, 170 × 52, gap 8, at x 12, y 58. Full round. Icon 22, name 15, second line 12. Same order and accents as now.
- 3D Layout window: 392 × 322 at x 188, y 58. Six tiles in two columns, 178 × 56, gap 8. Drawing 44 wide, name 13.
- Check window: 392 × 166. After an answer: 392 × 424.
- Screen Size window: 360 × 402.
- In the glasses: card 380 × 138 at the top centre of each eye. Title 18, line 14, buttons 48 high.

**States**
- Pill: "Choose layout" in amber until answered, then the layout name.
- Tile: normal, suggested (dashed amber, never selected for you), selected.
- Status line: connected 3D, connected 2D, connecting or switching, not connected. Each has words.
- After a tap the film changes at once. "Yes, remember" saves. "Try another" goes back. "Swap Eyes" appears only when it can work; otherwise show the reason from the terminology register.
- "Ask me later" asks again the next time the film is opened.

**Focus order:** status line is skipped, pills 1 to 6, then the open window: Close, tiles by row, Ask me later. Left from the window returns to its pill.

**TalkBack:** "3D Layout, Choose layout, button". "Half SBS, suggested, not selected, 1 of 6". "Glasses connected, RayNeo Air 4 Pro, 3D".

**Responsive**

| Screen | Rule |
|---|---|
| Phone upright | Rail on the left. The window opens under it, 368 wide, 12 from the edges |
| Phone sideways | Rail scrolls. Window beside it, full height less 24 |
| Tablet | As drawn. The free area stays touchpad |
| Glasses | The card only. The tiles open there after "Choose" |

**Where the rest is:** Guide, Keyboard, Use Tablet and five-finger return are unchanged. The chips shown while the tablet is in use (size, 3D screen, Back to Glasses, capture) also stay.

**Files:** `glasses/PlatinumPad.kt`, `glasses/AppCinemaVoidPad.kt`, `glasses/CinemaVoidHeader.kt`, the 3D question in `PlayerStereoPlaybackRuntime.kt`, `glasses/stereo/` (choice store), `glasses/display/ExternalPlayerHud.kt`.

**Risk: medium.** A trial layout that isn't saved is new state. StereoVision must still accept only a saved "Yes". Only real controls may take touches, or the touchpad stops working behind the window. "3D Layout" as the pill name awaits the owner's yes (terminology, open point 3).

## D8. Capture Studio

**Sizes**
- Phone window: 368 wide, content about 490 high. Two choice bars (48, gap 6). Three rows 336 × 66, corner 18, gap 8, icon 28, name 15, state 12. Pause and Stop: 48 round, gap 12.
- Four places: 78 × 52, icon 20 over text 12.
- Tablet window: 580 × 346 at x 188, y 58. The three accepted tiles stay, 177 × 128, corner 22. Below them four buttons, 48 high.
- Saved notice: 368 × 66, 12 from the top edge.

**States**

| State | Row text | Button |
|---|---|---|
| Ready | `Up to 1:30`, or `Up to 3:00` when extended | Whole row |
| Recording | `● REC 0:42 of 1:30` | Pause, Stop |
| Paused | `Paused` · `0:42 of 1:30` | Resume, Stop |
| Saved | `Video saved · 0:42` · `In CineVault and your gallery` | View |
| Saved, film paused | `0:20, up to the pause` | View |
| Saved, limit reached | `1:30. Longer clips are in Settings` | Settings |
| Saved, one place only | `Gallery copy failed. Check free space` | Retry |
| Saved early | `The device is hot`, or `Low space` | View |
| Not saved | `The sound was interrupted` | Record again |
| Limited | `HDR film` · `It will be black. Menus are recorded` | Record |
| Blocked | `Copy-protected film` · `Clean Movie can't record it` | None |
| No glasses | `Connect the glasses to capture. A trace can start now.` | Trace row stays active |

- Mode and eye can't change while recording. Eye choice shows only when the glasses are in 3D.
- Trace has its own clock and can run with a clip.

**Focus order:** Close, mode, eye, Screenshot, Video (Pause, Stop), Trace (Pause, Stop), Gallery, History, Settings, Test Lab. First focus: Screenshot, or Stop while recording.

**TalkBack:** "Record Video, ready, up to one minute thirty". "Pause video". "Stop video". "Stop trace". Never just "Pause", because there can be two.

**Responsive:** phone upright as drawn. Phone sideways: rows in one column, window scrolls. Tablet from 600 wide: tiles. In the glasses nothing is shown except the small recording sign, as now.

**Where the rest is:** Settings keeps resolution, extended recording, both auto-save switches, attach trace, keep a failed video, delete the kept video, pad brightness, latest trace actions and the help text. Only mode and eye move to the front.

**Files:** `glasses/capture/CapturePanel.kt`, `CaptureReason.kt`, `GlassesCapture.kt` (status text), `CaptureResources.kt`.

**Risk: medium to high for the truth, low for the layout.** "Saved · film paused" and "Saved early" must not ship before C-01 and C-02 are fixed. Today those clips are lost. The page is now a full-screen dialog; a window needs its own touch handling beside the pad.

## D9. Gallery and History

**Sizes**
- Phone: window fills the page less 8. Two columns, picture 92 high, corner 12, gap 10. Name 13, kind 12. Length badge 46 × 20.
- Tablet: window 800 × 606. Three columns, 152 wide, pictures 96 high. Item panel 272 wide, picture 272 × 153.
- Action bar: 52 high cells, icon 20 over text 12, fixed at the bottom.
- History row: 56 high.
- Small windows: 326 wide. Lab report 212, trace 246, rename 166, delete 156, empty 152 high.

**States**
- Tap opens. Long press, or the menu key, picks. Close ends picking.
- "With trace" shows only when a trace has the same name. On the phone it becomes a sixth cell; the bar then uses two rows of three.
- Saving: "Saving…" on the button, other buttons disabled for that file.
- Delete asks first. The gallery copy is not deleted.
- Lab report: Awaiting Your Review, Passed, a problem was found, incomplete.
- History result: Saved, Not saved, Stopped, Gone.

**Focus order:** Close, Gallery or History, filters, pictures by row, then the item panel. On the tablet, Right from the last column goes to Share.

**TalkBack:** "Video, 3D, 42 seconds, today 21:43. Double tap to open, hold to pick". "1 selected" is read as the title changes.

**Responsive:** phone upright two columns, sideways four, tablet three plus item panel. Not shown in the glasses.

**Where the rest is:** the full file name is in the item panel, and under the picture after opening on a phone. "Retry saving to Downloads" and "Open folder" are in the trace window.

**Files:** `glasses/capture/CapturePanel.kt` (`Gallery`, `History`, `LatestTraceActions`), `CaptureHistory.kt`, `CaptureExport.kt`.

**Risk: low to medium.** Lab reports in this list, and reasons in History rows, are new data: an event today has no reason field (`CaptureHistory.kt`). Small pictures must load off the main thread. Picking several items at once is left out on purpose.

## D10. Test Lab

Follows `ACCEPTANCE.md`.

**Sizes**
- Window 360 wide, 320 at least. Up to 560 high on the tablet, 80% of the screen elsewhere.
- Overall line: 48 high, state 14 bold, count 12, icon 22.
- Test row: 48 high, icon 20, name 13, result 12 at the right.
- Review card: padding 10, question 15, "1 of 2" 12, three answers 48 high, gap 6, text 13. At 360 wide they measure about 88, 127 and 80.
- Problem choices: two per row, 48 high, gap 6.
- Time boxes: real time has a solid border, test picture a dashed one.

**Three separate results**

| What | Where | Rule |
|---|---|---|
| Automatic result | "Checked by CineVault" | Your answer can't change it |
| Your review | "Your review" | One open question. Saved at each tap |
| Overall result | Top line | Calculated, worst first |

Each test keeps its own row. Passed tests fold into "Other tests · 5 passed". A failed, blocked or partly tested one always stays open. Physical acceptance is a separate record and is not shown as a Lab result.

**States:** Passed (tick), Failed (cross), Awaiting Your Review (dot), Blocked · remedy (lock), Partly tested · 38 of 60 s (half circle), Not run (ring), Not for this film (dash).

**Answers:** `Looks right` · `Something's wrong` · `Not sure`. These are the words given for this board. `ACCEPTANCE.md` says Good, Problem, Can't tell, and `TERMINOLOGY.md` says Looks right, Problem, Couldn't check. **One set must be chosen before coding.** At 320 wide "Something's wrong" doesn't fit beside two others, so stack the answers there.

**Problem choices:** the board shows four. The fifth, "Hurts or flickers", sits below after scrolling.

**Focus order:** Close, Continue review, tests, options, Start. After a run: overall line, problem rows, the question, answers left to right, Save report, Details. Answers ignore taps for the first 2 seconds.

**TalkBack:** "Is there one picture with natural depth? Question 1 of 2. Looks right, button". The overall line is read when it changes.

**Responsive:** phone upright 360 wide and centred. Phone sideways scrolls, main button last. Tablet beside the rail. In the glasses nothing is drawn, so the Lab never covers what you judge.

**Where the rest is:** under "Technical details": import and export a plan, test film list, use this film for a slot, recent results and clear. Also a 5-second recording and five comparison pictures, each with its own yes. "Delete this test" is in the Lab report window (D9).

**Files:** `glasses/capture/TestLab.kt`, `LabPlan.kt`, `LabEvidence.kt`, a new private store for runs, `code/laneV/LabVerdicts.kt` as the proposed model.

**Numbers on the board:** 2.35, 3.22, 13.78 and 18.80 ms with 75 readings come from Sole's summary of run 8dfe73a3. 6.37 ms is the separate speed test. All others are examples.

**Risk: medium.** Saved runs, continue review and "Partly tested" are new. Stored codes must stay, because other code reads them.

## D11. Home and All films

**Sizes, phone 392 wide**
- Home: greeting row 52 (Newsreader 24). Resume card 368 × 168, corner 18. Continue cards 156 wide, picture 87 high. Time chips 48. Tip 72 high. Section titles 20.
- All films: search 48. Scan 48. Four pills 48, gap 6. Collections 150 × 76. Posters 116 × 174, three columns, gap 10.
- Poster: corner 12. Play sign 36 inside a 48 touch area. Name 13, line under it 12. Progress line 4. "3D" sign 32 × 22.

**Sizes, tablet 1103 × 736**
- Side bar 84. Resume card 560 × 178, time choice beside it. Posters 112 × 168, eight columns.
- One tool row: search, four pills, Scan.

**Windows:** 300 to 350 wide, about 262 high. Show, Filter results, Genre, Sort, View, Scan. Sort and View are drawn together but open separately.

**States**
- Pill text is the current choice: "All films", "A-Z", "Grid". A genre replaces the word "Genre".
- Any filter on: a "Clear filters" chip stands first in the grid, as today.
- Scanning: a dot on Scan, progress in its window.
- Nothing to resume: the Resume card is absent and "How long tonight?" moves up.
- Empty library: today's first-start page (board C8).

**Scrolling:** the page scrolls down. Only Continue and Collections move sideways, as they do now. Search and the four pills stay at the top.

**Focus order:** side bar or dock, search, pills, Scan, collections, films by row. First focus on Home: Resume.

**TalkBack:** "The Salt Lantern, 2021, rating 7.4, 4K, 57 percent watched". "Play The Salt Lantern" is a second action, not a second stop. "Show, All films, button".

**Responsive**

| Screen | Rule |
|---|---|
| Phone upright | As drawn, dock at the bottom |
| Phone sideways | Side bar, one tool row that wraps, posters at least 100 wide |
| Tablet | As drawn |
| Glasses | The tablet page in each eye. Keep 56 free at the edges |

**Where the rest is:** Details and Compact views, versions, main copy, file menu (long press), Secret and the 3D layout filters stay as they are. The date line and the turning dial leave Home. Only the picture of the dial goes, not its function.

**Files:** `HomeScreen.kt`, `HomeContinueWatching.kt`, `HomeTonightGauge.kt`, `LocalVideoLibraryScreen.kt`, `LibraryPill.kt`, `LibrarySearchPanel.kt`, `LocalLibraryCollectionsShelf.kt`, `Screens.kt` (`LibraryGridCard`, dock), `LibraryListRows.kt`.

**Risk: medium.** The library file is large and holds much state. Do the tool row first, then cards, then Home. `"3D Movies"` and `"Favorites"` are also saved keys (`LibraryLogic.kt:26, 32`): change what is shown, not what is saved. Only the phone "Now" screens are drawn; the tablet uses the same parts with a side bar.

## D12. Profiles and Settings

**Sizes**
- Picker: title 28, faces 92, name 15, need line 12 with icon 14.
- PIN page: face 64, dots 14, message 13 bold, keys 68 × 60, gaps 12 and 26, Unlock 312 × 48, Forgot PIN? 48 high.
- Settings: profile row 66, group rows 62, gap 8, name 15, contents line 12.
- Page: title 24, rows 54, switch 46 × 26 inside the row. The whole row switches.
- Tablet: list 260 wide, page 690 wide, group rows 48, cards with corner 18.

**States**
- Face: PIN, PIN or fingerprint, Kids, Adult.
- PIN: empty, typing, wrong ("That PIN isn't right. Try again."), unlock disabled under 4 digits.
- Voice: the three lines below it show only while Voice is on.

**Focus order:** picker: faces by row. PIN: keys, Unlock, Forgot PIN?, Back. Settings: Switch, Profiles, groups, then the page. On the tablet Right enters the page and Left returns to the group.

**TalkBack:** "Mara, PIN or fingerprint". Dots: "2 digits entered", never the digits. The wrong-PIN line is read at once. Switch: "Reduce player motion, off, switch" (E-13).

**Where each present section goes**

| Group | Holds |
|---|---|
| Library | Select folders, Library tools, Secret folder |
| Network | Network Hub, Stream a link |
| Playback | Glasses, Audio output, Match film frame rate, Reduce player motion, Visual Analysis, Voice |
| Tutorial | Tutorial, Replay welcome tour |
| You and app | Online details, New collection page, Your name, Manage profiles, Backup and sync, Diagnostics, About, Support CineVault, Reset settings |

"Glasses" opens its own page with: nod gesture, screen size, scroll direction, 3D screen, 3D films (Auto, Off, Side by side), Swap Eyes, calibration, display type and intro. All present choices stay.

**Responsive:** phone upright and sideways use list, then page. Two panes as the app decides today. In the glasses the tablet layout is shown in each eye. The PIN page on a short screen puts the face at the left and the keys at the right.

**Files:** `profiles/ProfileGate.kt`, `profiles/ui/PinScreens.kt`, `profiles/ui/ProfileKit.kt`, `SettingsScreen.kt`, `SettingsVisualComponents.kt`.

**Risk: low to medium.** Profile and PIN rules don't change, only what is said. Keep `SettingsSectionMemory`, so the last group still opens. On a phone settings are now one tap deeper.

## D13. Problems and recovery

**Sizes**
- Panel: 380 wide on the tablet, screen less 24 on a phone, 420 at most. 164 high with up to two lines. Icon ring 42, title 16, text 13, buttons 48.
- Short notice: up to 406 × 66, at the top. Title 14, text 12, one button at most.
- Loading line: 290 × 48, full round, text 13.

**When which**

| Situation | Shown |
|---|---|
| Still trying | Loading line. No button |
| Its one automatic retry didn't help | Panel "This part isn't loading" |
| The film stopped | Panel with the right button |
| The film goes on | Short notice. 6 seconds, or 10 with a button *(proposed times)* |

- The first button is the best next step, always at the left. If nothing helps, only Back.
- Follow Android's accessibility timeout when it is longer.
- A cause is named only when the error code shows it. Otherwise: "Something stopped the film. Try again."
- If a second problem comes, it replaces the first. Panels never stack.

**Texts:** the panels follow `TERMINOLOGY.md` section 7. Some notices join texts from 7.1 and 7.2. The last panel ("The film stopped", reason unknown) uses the register's general sentence.

**Focus order:** first button, then to the right. First focus is the first button. Back on the remote does the same as the Back button.

**TalkBack:** the panel is read as an alert: title, text, then the first button. Notices are read politely and don't take the focus.

**Responsive:** phone upright: centred; three buttons stack if they don't fit. Phone sideways: same panel, the seek bar hides. Glasses: same panel in both eyes, 380 wide, centre. Tablet as drawn.

**Files:** `PlayerPlaybackStatusOverlays.kt`, `CineExperiencePanel.kt`, `PlaybackErrorFormatting.kt`, `PlayerPlaybackHealthState.kt`, `PlayerVideoSurface.kt` (3D cases), `glasses/display/ExternalPlayerHud.kt`.

**Risk: medium.** Today the player passes one sentence, not a kind of error (`playerErrorMessage: String?`). A small list of error kinds is needed so that the right button can follow. "Play in 2D" and "Turn on again" are new functions. Don't show them before they work.

---

## Order of work
1. D13 error kinds and panel, D12 wrong-PIN line. Small.
2. D8 phone layout, D7 status line and the waiting 3D question.
3. D10 result model, then its window.
4. D9, then D11 and D12 pages.

## Owner decisions
1. The three answer words in the Test Lab (D10).
2. "3D Layout" as the name of the pill (D7).
3. Capture Studio on the tablet: window beside the touchpad, as drawn, or the full page as now (D8).
4. Home without the moving banner and without the dial (D11).

## Contribution
- **Role:** lane W, visual design (Claude subagent).
- **Scope:** boards D7 to D13 and this file. Assignment sections 6 and 13. D1 to D6 and their components were reused, not changed.
- **Tools really used:** reading of the Compose source, the HTML drawing kit, Chromium for the pictures, a script that looks for cut text and text under 12. Every picture was looked at, and corrected over several rounds.
- **Original work:** scenery, posters, film titles, profile names and avatars are invented. No real posters, logos or characters. Device names are the owner's own devices. Icons: Material Symbols, Apache-2.0.
- **Not checked:** no app was run. No size was tried on the Pad 7, the Vivo or the RayNeo. Phone sideways and larger text are rules here, not drawings. TalkBack, remote focus and contrast were not measured. "Now" screens follow the source values, with simplified icons and fonts from the drawing kit.
