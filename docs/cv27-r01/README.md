# CV27-R01: research and design results

Claude, 2 January 2027. Baseline: b18, `3fd155e8`. Research, design and prototypes only. No app file, build, setting or look was changed.

**Words:** *source* = read in the code · *computer* = run on a computer · *physical* = seen on the owner's devices. Nothing here closes a physical incident.

## The short version

1. **The most likely reason for "four views":** b18 stopped using `HSBS` or `SBS` in a file name for 16:9 films. In the glasses' 3D mode such a film shows the whole frame to each eye until you confirm its layout. b17 played it in 3D. (V-01)
2. **StereoVision isn't what loads the Pad.** It needs 2.35 ms a frame; the picture look needs 13.78 ms.
3. **"Playback protection" weakens the look but saves no work.** Real work steps are proposed and measured. (PR-01)
4. **Adaptive now has a real meaning** and a tested prototype. Today it is the same as Balanced.
5. **Later library scans can turn an anime into "Animation"**, because they erase its stored language. (PI-01)
6. **Thirteen boards** show the whole app with your exact rails, full pills, the one-line Audio pill and a small StereoVision window.
7. **No glasses can be switched to 3D by CineVault today** with clear permission. VITURE's licence conflicts with our open-source licence. The engine therefore supports every pair as a display and explains the button.

## Correction to my own b18 review

My review of 30 December approved b18 and did warn that films with only `HSBS` in the name "now start flat" and wait for a confirmation. **That was too mild.** In the glasses' 3D mode they don't start flat; they show four views. I should have called it a problem to fix before testing. Whether it explains the owner's failed film still needs one screenshot or trace.

## Milestones

| | Milestone | State | Result |
|---|---|---|---|
| R01 | Reconciliation and security review | **Waiting for Codex** | F-11 clarified and levels rechecked, privately with the owner. Codex's private report and its corrections haven't reached me |
| R02 | Player design | Done, awaiting the owner | [DESIGN_SYSTEM.md](DESIGN_SYSTEM.md), boards D1 to D6 |
| R03 | Design system and 20 screens | Done, awaiting the owner | [SCREENS.md](SCREENS.md), boards D1 to D13 |
| R04 | Terminology | Done | [TERMINOLOGY.md](TERMINOLOGY.md), 616 exact replacements in [terminology.json](terminology.json) |
| R05 | StereoVision and PRISM | Research done | [STEREOVISION.md](STEREOVISION.md), prototype, five test tools |
| R06 | Picture Intelligence | Done | [INTELLIGENCE.md](INTELLIGENCE.md), prototype |
| R07 | Smart glasses engine | Done with mocks only | [GLASSES_ENGINE.md](GLASSES_ENGINE.md), prototype |
| R08 | Review of Codex's corrections | **Waiting for Codex** | The bar is ready: [VERIFICATION.md](VERIFICATION.md) |
| R09 | Performance and architecture | Done by reading | [PERFORMANCE.md](PERFORMANCE.md), Perfetto files |
| R10 | Test Lab and acceptance | Design done | [ACCEPTANCE.md](ACCEPTANCE.md) |

## New findings

Checked twice = read again in the source by the lead, or run by the lead.

| ID | P | Finding | Checked twice |
|---|---|---|---|
| V-01 | P1 | 16:9 films with a 3D marker in the name show four views in b18 | Yes |
| PI-01 | P2 | Scans erase a film's language and keywords | Yes, source |
| PI-02 | P2 | Fix Match keeps the old film's language | No |
| PI-03 | P2 | An old waiting pixel answer can replace a newer library answer | No |
| PI-04 | P2 | "Mixed" is shown when frames were only unclear | No |
| PI-05 | P2 | A graphics failure is saved as the viewer's "Off" and deletes the tuning | No |
| PR-01 | P2 | Protection saves no graphics work (cause of A-10) | Yes, run |
| PERF-01 | P2 | 90 full-size previews at every film opening, not stopped on leaving | No |
| PERF-02 | P2 | Film-opening jobs share no limit | No |
| PERF-03 | P2 | Position and history written on the main thread every 5 s, also paused | No |
| PERF-04 | P2 | The player screen is asked to redraw about 171 times a minute | No |
| PERF-05 | P2 | One stutter keeps "protection" on for the film | Yes, source |
| PERF-08 | P2 | Four owners can restart the same film | No |
| PERF-11 | P2 | No trace markers, so most of this can't be measured on a device | No |
| V-02 | P2 | `Full` or `Half` in a title distorts the 3D shape | Yes, source |
| V-05 | P2 | Changing Lite, Balanced or Adaptive restarts the film | Yes, source |
| V-06 | P2 | One non-playing moment discards a good Lab measurement | No |
| V-07 | P2 | A Lab trial can destroy a running recording | Yes, source |
| V-08 | P2 | Two Lab plans can never pass | No |
| V-09 | P2 | Lab answers are lost when the page closes | No |
| V-10 | P2 | No tool covers a 30-minute test | No |
| PR-02, 03, 04 | P3 | Wasted reads; gradient repair; clarity against accuracy | Yes, run |
| U-01 to U-05 | P3 | Half SBS glasses modes, start-up label, two displays, audio names | No |
| V-04, PERF-06, 07, 09, 10, PI-06 to 11 | P3 | In the reports | No |

## What Codex can take now, in this order

1. V-01 with a question that stays on screen. Rebuild keeps its strict confirmation rule.
2. Recording fixes against REC-01 to REC-20.
3. V-05 and PR-02: small, no look change.
4. PI-01, then PERF-05.
5. `RailPill` and `SplitPill`, then the rails, after the owner's yes to the boards.
6. Priority 1 wording.

Each step is one commit with its own test. Files owned by Codex were not touched.

## Needed from the owner and Sole

| From | What | For |
|---|---|---|
| Owner | Yes or changes to boards D1 to D13 | R02, R03 |
| Owner | The private Codex report, in the chat | R01 |
| Owner | `telemetry.tsv` and `report.json` of run 8dfe73a3, and one "Left eye" screenshot or trace of the four-view film | R08 |
| Sole | The list of 46 open checks | R10 |
| Sole | One accepted sound offset for saved clips; whether a genre tag inside a file may unlock anime enlargement | R06, R08 |

## Specialist contribution register

| Specialist | Scope | Tools | Main result | Confirmed by | Limits |
|---|---|---|---|---|---|
| Lead | R01, R02, R05, boards D1 to D6, review | Repository test bench, software graphics, Kotlin, JUnit | PR-01 to 04, held-out check, Adaptive, component rules | Runs repeatable from the tools | No device |
| T, wording | R04 | Source search, checking script | 616 replacements | Lead: every text found again at its place | No text-width check in the app |
| U, glasses | R07 | Source, 10 web calls, Kotlin | Matrix, engine, mocks | Lead: 26 of 26 tests rerun; VITURE licence read | No glasses, no SDK |
| V, verification | R08, R10 | Source, the app's own rules on a computer, b17 traces | V-01 to V-10, truth table, REC list | Lead: V-01, 02, 05, 07 read again | Drawing steps are a model |
| P, performance | R06, R09 | Source, Kotlin, SQLite, Perfetto's trace processor | PERF and PI findings, decision record | Lead: PI-01 and PERF-05 read again; 12 of 12 tests rerun | No real trace |
| W, design | R03, boards D7 to D13 | Source, drawing kit | Seven boards, SCREENS | Lead: every board looked at, wording aligned | No app run |

Not used, because nothing needed them: Graphify, Archify, Maestro, REA, JADX, Apktool, Ghidra, emulator. No APK or SDK was downloaded.

## Files
- `boards/` D1 to D13, and `boards/source/` to redraw them.
- `prototypes/` `adaptive`, `decision`, `glassesengine`, `lab`, `perfetto`. **Research code, not part of the app build.**
- `tools/stereovision/` `heldout.py`, `tier_choice.py`, `picture_cost.py`, `picture_savings.py`, `seam.py`.
- Two stereo photographs used for the held-out test are not stored here; the tool says where they come from.

Private security notes are not in this repository.
