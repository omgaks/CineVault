# Prioritised backlog

Proposals only. Each item is a separate small change with its own test. S means hours, M days, L longer. Order follows harm first, then how often it is met, then effort.

## Wave 1: protect data (mostly S)
| Items | What | Effort |
|---|---|---|
| F-01, F-08, F-11 | Stored private data and device identity | S each |
| F-02, F-04, F-12 | Profiles | S each |
| F-03, F-13 | Local sharing | S, M |
| F-05 with A-07 | Sync skips file names that match several films | M |
| F-14 | Widget follows the active profile | S |

## Wave 2: quick wins (S)
| Items | What you would notice |
|---|---|
| G-01, G-03 | Next episode and Continue Watching are in the right order |
| E-03 (C8) | First-start buttons do what they say |
| E-02 (C3), E-14, E-06 | Picture usable on a sideways phone, controls stay while used, StereoVision pill only for 3D |
| C-05 | Film pauses when headphones come out |
| C-03, C-06, C-10 | Recording shows its limit, and the Lab names the real reason |
| B-02, B-03, B-04 | 3D settings no longer contradict each other silently |
| G-06, G-08, G-10, G-12 | Short titles are matched, subtitle drift and ratings stay right |
| F-07 | The next production build isn't stopped by an old version check |

## Wave 3: main features (S to M)
| Items | What |
|---|---|
| E-01 (C4), B-01, B-08 | A 3D question that waits, correct resume for 2D films, a confirmation that survives a restart |
| C-01, C-02, C-09 | Early endings save the recording. Only privacy, profile or film changes discard it |
| A-01, A-05, A-06 **together** | Picture choices survive reopening, Off and Reset. Fixing only A-01 makes A-06 more visible |
| A-02, A-03, A-04 | Animation recognised in every language, and fair pause and return rules |
| F-06, D-01, D-02 | Network films play, and DLNA folders open |
| G-02, G-04, G-05 | Anime seasons, faster Home, and a sleeping NAS doesn't empty the library |

## Wave 4: reading size and access (M)
E-04, E-05 and E-12 (C1), E-10 (C9), E-11 (C7), E-09, E-13, E-07 (C6 after a TV test), G-07, G-09, G-11, G-15. Copy the saved subtitle sizes when fixing E-05, or the owner's own setting will seem to change.

## Research, larger or unproven
| Topic | Next step | Stop if |
|---|---|---|
| StereoVision's real value (A-13) | Blind five-picture test with 6 to 8 owned or open clips | Viewers can't tell the rebuild from the original |
| StereoVision with PRISM (A-14) | Live timing at 24, 30 and 60, then 30 minutes | Measured share is small |
| Sync in long recordings (C-04) | Log the clock difference first | No drift appears |
| Universal Glasses Connect (D-15, C10) | Generic adapter and a fake one for tests; ask VITURE and RayNeo for written terms | Terms conflict with GPL-3.0 |
| One eye as 2D (B-10) | Prototype after Wave 3 | |
| Progress follows moved files (G-13) | Owner decides first | |
| Visual classifier (A-11) | 30 to 50 labelled titles | Error table too high |

All other P3 items wait until a nearby part is being changed. Everything not named here is in the register.

## Please don't do
- Raise the StereoVision limit, add looks or add sharpening. Nothing here supports it.
- Widen the sound sync tolerance to make recordings pass. It would hide the fault.
- Add a vendor library before its licence is settled.
- Split the player into modules now.

## Decisions for the owner
1. Upright phone: shelf above the film (A) or fewer pills (B)?
2. Glasses controls: today's full set, or a shorter set with More?
3. Should Off keep your picture tuning for that film? I recommend yes.
4. Should progress follow a film when its file moves?
5. Should hidden films appear in watch history at all?
