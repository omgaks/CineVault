# CineVault complete audit, January 2027 (Claude)

Independent audit of the signed b18 source, `3fd155e80a4a69679b7b7417e63c3a3c0bc433be`. Research only: no application file changed, no APK, no merge. Nothing here was tested on a device.

## Short version

**The base is sound.** There is one player, one glasses window, strict checks before films are cast or shared, protected Fix Match choices, and careful limits for StereoVision. No finding asks for a rebuild or a redesign of an accepted screen.

**The faults sit between features.** A rule is correct in one place and missing in the next: the Library sorts Continue Watching correctly and Home doesn't, the Subtitle window fits a sideways phone and the Picture window doesn't, sync and profiles each work but not together.

| | P0 | P1 | P2 | P3 | Total |
|---|---|---|---|---|---|
| Findings after merging duplicates | 2 | 19 | 61 | 17 | 99 |

Two of the P1 items are hypotheses (A-09, C-04). Eight findings concern privacy or security. Because this repository is public, their details went to the owner only.

## What matters most

| Order | Finding | In plain words |
|---|---|---|
| 1 | F-01, F-02 (P0), F-03, F-04, F-08 (P1) | Private data and profiles. Details withheld |
| 2 | F-05, with A-07 | Sync mixes up episodes that share a file name |
| 3 | G-01 | In shows with 100 or more episodes, Next goes from 10 to 100 |
| 4 | G-03 | Continue Watching on Home isn't the most recent |
| 5 | C-01, C-02, C-03 | A pause, seek, heat or switching apps deletes the whole recording. The 90-second limit is silent |
| 6 | C-05 | Nothing pauses the film when headphones are removed |
| 7 | F-06, D-01 | Some network sources list films that can't play, and DLNA shows only the top folder |
| 8 | E-01, E-02, E-03 | The 3D question vanishes, Picture is unusable on a sideways phone, and three first-start buttons go to the wrong place |
| 9 | G-02 | Anime names such as "Show S2 - 05" become season 1 |
| 10 | F-07 | The release check still expects version 2.0, so the next production build stops |

## The two open physical cases

**Half SBS confirmed, failed.** Not explained. Lanes A and B each ranked causes. Both put "the confirmation was not in force" near the top, next to "3D worked but StereoVision stayed on standby". One plain answer decides most of it: two small pictures, black, wrong shape, reversed depth, or good 3D without StereoVision?

**180-second recording, blocked.** Not explained. The simplest reading is that long recording was off in Capture Studio, Settings. Then it stops and saves just before 90 seconds. The History row and the message on screen would show it. The Test Lab itself can't help: it only records 5 seconds (C-06).

## Corrections to my own earlier work

- **Full SBS (A-08):** I reported better handling of 3840 × 1080 3D films in Milestone 4. The app refuses Picture above 2560 pixels wide, so that code never runs there.
- **Evidence for StereoVision (A-13):** the test photos were not used to fit the filter, but they did guide which design I kept. So they are not fully unseen. A blind test with viewers is the right next step.
- **b18 approval:** it stands for physical testing. It covered the difference to my milestone, not the whole app, so it could not have found most of what is listed here.

## Files

| File | Content |
|---|---|
| [REGISTER.md](REGISTER.md) | All findings with place, evidence, suggestion and check |
| [FEATURES.md](FEATURES.md) | 88 features: state, gaps, recommendation, and what wasn't audited |
| [UX.md](UX.md) | Ten visual concepts and the reasons |
| [ARCHITECTURE_AND_GLASSES.md](ARCHITECTURE_AND_GLASSES.md) | Diagrams, performance, RayNeo and universal glasses |
| [BACKLOG.md](BACKLOG.md) | What to do in which order |
| [LEDGER_AND_EVIDENCE.md](LEDGER_AND_EVIDENCE.md) | Who found what, tools, tests, links, limits |
| [register.json](register.json) | The public findings as data |

Nothing should be built from this until Sole has compared it with the physical results and the owner has approved a new assignment.
