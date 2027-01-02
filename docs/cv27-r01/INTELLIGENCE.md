# Picture Intelligence (CV27 R06)

Baseline: b18, `3fd155e8`, read-only. Paths are under `app/src/main/java/com/sole/cinevault/`.
**Read** = from the code. **Host** = b18's own pure Kotlin rules run on the audit computer. No device was used.

## 1. Short answer

- The order of trust in b18 is sound: your choice, then the library, then the file name, then pixels. Pixels alone never unlock heavy work.
- The evidence under it leaks. A second library scan can erase a film's original language, so an anime becomes "Animation" with high confidence (PI-01).
- An old pixel answer can replace a newer, better library answer (PI-03).
- **Mononoke:** the app's decision was right. The word "mixed" was wrong or at least unproven (section 3).
- Section 6 defines one decision record that fixes these by design. A prototype passes 12 of 12 tests on the host.

## 2. How a decision is made today

```mermaid
flowchart TD
  Scan[Library scan] --> Row[(Library row<br/>genres, type, match)]
  Online[Online details] --> Lang[(Separate table<br/>language, keywords)]
  Row --> Detect
  Lang -->|only when the player looks it up| Detect
  Name[File name] --> Detect[PictureContentDetector]
  Tag[Genre tag in the file<br/>checked against file revision] --> Detect
  Detect --> Combine[Combiner]
  Pixels[Visual check, 6 frames<br/>off by default] --> Combine
  Combine -->|at a calm moment| Auto[Auto answer]
  You[Your choice: file, film or series] --> Final[What is used]
  Auto --> Final
  Final --> Plan[Fusion planner] --> Chain[Installed chain]
```

| Step | Where |
|---|---|
| Library row to evidence | `VideoPlayerScreen.kt:1138-1215`; `picture/PictureLibraryEvidence.kt:10-20`, `73-90` |
| Rules | `picture/PictureDetector.kt:135-216` |
| Combining with pixels | `picture/PictureDetector.kt:230-268` |
| Pixel votes | `picture/visual/PictureFrameAnalysis.kt:282-324` |
| Your choice, and its reach | `picture/PictureController.kt:108-114`, `620-654`; `picture/PictureReference.kt:98-110` |
| Waiting for a calm moment | `picture/PictureReference.kt:92-95`; `picture/PictureController.kt:544-566` |
| Requested and running passes | `picture/PictureLab.kt:58-59` |

**Already right in b18, keep it:** Auto is stored as Auto; an inherited series choice is stored as "follow the series" (`PictureReference.kt:108`); the pixel cache depends on path, size, date, layout and length; the embedded tag and its memo count only for the same file revision; status says "requested" for enlargement.

## 3. The Mononoke case

**The facts:** the library says anime; the visual analysis said "mixed". The raw trace is not available to me.

**What the code does (host, real rules)**

- Genre Animation and language Japanese give **Anime, high**. Without the language it is still Anime, medium, because the title is on a small built-in list (`PictureDetector.kt:103-110`).
- A "mixed" pixel answer changes nothing (`PictureDetector.kt:236-237`). The result stays Anime, high, and may be enlarged. It only adds "picture frames were mixed".

**Why it can say "mixed"**

1. **The word covers three different results.** The rule needs 60% of usable frames to agree, and undecided frames count against it (`PictureFrameAnalysis.kt:311-318`). Any result without a winner sets `mixed` (`:63`).

   | Six frames | What b18 says | What is true |
   |---|---|---|
   | 3 anime, 3 undecided | "frames disagree (mixed or hybrid)" | No frame disagreed |
   | 0 votes | "no frame was clear", and still marked mixed | Nothing was seen |
   | 3 anime, 3 film | "frames disagree (mixed or hybrid)" | A real split |

2. **Film grain blocks an anime vote.** Anime needs noise under 0.0035 (`:88`, `:285`). I added grain to the app's own test drawings, 30 frames per level:

   | Grain after shrinking (of 255) | Measured noise | Votes | Result for six frames |
   |---|---|---|---|
   | 0 to 0.75 | up to 0.0024 | 30 anime | Anime |
   | 1.0 | 0.0032 | 28 anime, 2 undecided | Anime |
   | 1.25 | 0.0039 | 30 undecided | "no frame was clear" |
   | 2.0 | 0.0061 | 8 film, 22 undecided | mostly "mixed or hybrid" |
   | 3.0 | 0.0090 | 9 film, 21 undecided | "mixed or hybrid" |

   So a grainy transfer of a hand-drawn film can give exactly the reported word.

**Likely cause, hypothesis:** grain or soft ink lines in the transfer, not mixed content. To prove it, read the trace line `picture visual frames … frames=[…]`, which lists noise and ink for each frame (`PictureFrameAnalysis.kt:160-171`). It needs one new trace from the owner.

**Do not** loosen the limit for one film. First calibrate on labelled films (A-11).

## 4. New findings

| ID | P | Finding | Status |
|---|---|---|---|
| PI-01 | P2 | Later scans erase language and keywords, and anime becomes Animation | confirmed by reading; result run on host |
| PI-02 | P2 | Fix Match keeps the old film's language and keywords | confirmed by reading |
| PI-03 | P2 | An old waiting pixel answer can overwrite a newer library answer | confirmed by reading; both answers run on host |
| PI-04 | P2 | "Mixed" is shown for frames that were only unclear | confirmed on host |
| PI-05 | P2 | A graphics failure is saved as if you had switched Picture off | confirmed by reading |
| PI-06 | P3 | A late library answer changes the picture in the middle of a scene | confirmed by reading |
| PI-07 | P3 | Size labels describe the packed 3D frame, not what each eye gets | confirmed on host |
| PI-08 | P3 | The source line and "Recommended" ignore your own choice, and hint at a rebuild that does not run | confirmed by reading |
| PI-09 | P3 | A shared film choice is filed under a key that can change | confirmed by reading |
| PI-10 | P3 | "Look again" skips the memory for the rest of the session | confirmed by reading |
| PI-11 | P3 | Anime is "enlarged" even by 1% | confirmed on host; cost unknown |

### PI-01 Scans erase the evidence
- **Where:** `metadata/MetadataCache.kt:144-180`, `191-215`, `512-575`; `metadata/AnimationMetadata.kt:33-34`.
- A scan builds each row fresh, without language or keywords. The cached details it adds do not contain them either.
- If the title only needs ratings or artwork, the row is then saved. That save replaces the language table row with empty values.
- **Who is hit:** any automatically matched title that has genres, director and cast, but has neither an IMDb nor a Rotten Tomatoes rating or lacks artwork, from its second scan on. In a build without a ratings key that is every such title. The library row is rewritten without the language too. Genres, director and cast stay, so nothing asks for the details again.
- **Host, same film record with and without language:**

  | Title | With "ja" | Without |
  |---|---|---|
  | Redline | Anime, high, may be enlarged | **Animation, high, no enlargement** |
  | Princess Mononoke | Anime, high | Anime, medium, saved by the title list |

- `refreshTvArtwork` (`metadata/RematchViewModel.kt:313-323`) saves rows the same way, so it can have the same effect.
- **Fix:** on save, keep the stored language and keywords when the match is the same and the new values are empty. Put them in the cached details. Treat a missing language as "look up once". Same effect as A-02, so the same priority, but it is the first one to fix: it silently undoes correct data.
- **Check:** JVM test with a fake database: enrich, rescan with no ratings, expect "ja" to survive.

### PI-02 Fix Match
`RematchViewModel.kt:229-251` copies the old item and replaces genres, but not language or keywords. A Western animation first matched to a Japanese film keeps "ja" and becomes Anime, high. A manual match is never looked up again (`MetadataCache.kt:508-510`), so it stays. Same family as G-12.

### PI-03 Stale answer wins
- **Where:** `PictureController.kt:544-552` stores a finished **answer** to apply later. `bindVideo` (`:485-492`) works out a new answer when the library arrives but does not clear the waiting one. Only a new film clears it (`:475-484`). The next pause or seek applies the old one (`:563-566`).
- **Host:** waiting answer Anime, pixels, low. Correct answer after the library: Film, library, high. The pause would restore the first.
- **Fix:** keep the evidence, not the answer, and decide again at the calm moment.

### PI-05 Failure saved as a choice
`PictureController.kt:850-853` sets Off and saves after a graphics failure outside glasses output. Saving Off deletes the whole row (`PictureMemory.kt:30-31`), including Fine Tune and the kind you chose for an episode. This is an automatic decision stored as yours. **Fix:** keep the row, and add a separate "failed on this file revision" note that Auto reads.

### PI-06 Late library answer
The calm-moment rule covers pixel answers and source quality. `bindVideo` skips it (`:489-492`), so a library answer that arrives after the first picture changes the look at once.

### PI-07 Packed sizes
Host: 1280 × 360 is called HD and shown as "720p", but each eye has 640 × 360, which is SD. 3840 × 1080 is shown as "4K", but each eye has 1920 × 1080. The 3D looks use the per-eye facts correctly; the label does not. Where: `PictureSourceIntelligence.kt:21-32`, `PictureReference.kt:113-122`. The b18 Lab picture was 1280 × 360.

### PI-08 Words that promise too much
- `PicturePanel.kt:362-376` uses the detected kind, so choosing Anime can still show "Movie" above it.
- "Strong reconstruction recommended" (`PictureSourceBadge.kt:38-44`) appears for any small film. Only anime can be enlarged by CineVault, and only flat.

### PI-09 to PI-11
- **PI-09:** the film key is the online match, or the name and year without one (`PictureReference.kt:63-65`). Choose Anime before the match arrives and the shared choice is filed under the name; later it is looked up under the match and not found. A wrong match also shares the choice with the wrong film.
- **PI-10:** `PictureVisualAnalysisEffect.kt:114` treats the film as "look again" for the whole session. Each Picture off and on then decodes six new frames and may replace a clear answer with a weaker one.
- **PI-11:** `PictureAnime4kPolicy.kt:34-35` enlarges whenever the factor is above 1.0. 1920 × 1080 on a 1944-wide surface gives 1944 × 1092: a full extra pass for 1%. Measure, then consider a minimum such as 1.2. That would still keep 1.67 on a 3200-wide tablet.

## 5. Low resolution, size and "what really runs"

| Question | Today | Needed |
|---|---|---|
| Is it really enlarged? | Anime only, flat only, if the surface size was known at setup (A-15) | Say "Enlarged to 2560 × 1440" from the installed pass |
| Otherwise? | The screen stretches the picture; not said | "Not enlarged: the screen stretches the picture" |
| Requested or active? | Lab shows both; the main page shows one line | Two fields everywhere |
| Eco, Balanced, Max | Strength 0.62, 0.90, 1.00 of the same passes | Call it strength, or make it change the work (A-10) |
| Load level | Can stick after one stutter (PERF-05) | Shared load judge |

The chain is fixed when it is set up. A later Anime answer changes the look but not the enlargement. Show "starts next time you open this film" instead of restarting mid-film.

## 6. One decision record

Prototype: `prototypes/decision/PictureDecision.kt` (173 lines) and `PictureDecisionTest.kt` (100 lines). It is a design proof, not app code.

| Field | Meaning |
|---|---|
| `kind` | Film, Anime or Animation |
| `source` | Where it came from; empty when you decided |
| `choice` | Your own choice and its reach; empty when automatic |
| `confidence` | Low, medium, high |
| `reason`, `supporting`, `disagreeing`, `ignored` | For the short explanation and the trace |
| `revision` | The file it was decided for |
| `revisable` | True for every automatic decision |
| `Selected` | What you asked for: on or off, kind or Auto, strength |
| `Active` | What runs now: kind, strength, real scaling, standby reason |

**Order of precedence**

1. Your choice for this file. An explicit Auto here stops wider choices.
2. Your choice for this film, then for the series.
3. Library evidence. High is never overruled by pixels.
4. Medium library evidence: agreement raises it to high. "Animated, Chinese or Korean" plus a clear anime look becomes Anime, medium.
5. A genre tag inside the file.
6. Release name.
7. Pixels alone: low, gentle strength, never heavy stages.
8. Film as a safe default, with the reason.

**Rules that make it safe**

- **Automatic is never stored as manual.** Only `ManualChoice.byViewer(...)` creates a stored choice, and `toStore()` returns nothing for an automatic decision.
- **Always decide from all evidence.** No finished answer waits, so order of arrival cannot matter (PI-03).
- **File evidence needs the same file.** Tags and pixels from another revision, or with no known revision, are left out and listed.
- **"No answer" is not evidence.** Unknown genre words are not proof of Film (A-02).
- **Your choice survives a replaced file**, with the note "The file has changed since you chose". It is not changed silently.
- **Unclear and split are different words.**

**Example from the tests:** "Anime, from your library: animated, Japanese original language. Visual analysis gave no clear answer: most frames gave no clear answer."

**Differences from b18, on purpose:** the series label and film label are separate reaches; a file choice is always stronger; an embedded tag is a source of its own and, as it is not library evidence, does not unlock enlargement. In b18 it can, through `resolveStyle` (`PictureLibraryEvidence.kt:87-89`). That last point needs Sole's decision, because some untagged anime would lose enlargement.

**Result (host, 2 January 2027):** Kotlin 2.2.20, Java 21, JUnit 4.13.2: `OK (12 tests)`, 0 failures. The tests prove the rules agree with this document. They do not prove accuracy on real films.

```sh
kotlinc PictureDecision.kt PictureDecisionTest.kt -cp junit-4.13.2.jar:hamcrest-core-1.3.jar -d out
java -cp out:junit-4.13.2.jar:hamcrest-core-1.3.jar:kotlin-stdlib.jar org.junit.runner.JUnitCore \
  com.sole.cinevault.picture.decision.PictureDecisionTest
```

## 7. What the viewer should see

| Case | Line |
|---|---|
| Clear library answer | Anime · from your library |
| Pixels unclear | Anime · from your library. Visual analysis: no clear answer |
| Real disagreement | Film · from your library. Visual analysis saw anime |
| Nothing known | Film · safe default, gentle strength |
| Your choice | Anime · chosen by you for this film. **Use Auto** |
| Not running | Standby · too hot |

Show one line. Keep the rest under Details.

## 8. Order of work, with pass marks

| Step | Change | Pass mark |
|---|---|---|
| 1 | PI-01, PI-02 | JVM: language and keywords survive 3 rescans with no ratings; Fix Match leaves none of the old film's values |
| 2 | PI-04 words | 3 anime and 3 undecided never shows "mixed" |
| 3 | Decision record in the controller, covers PI-03 and A-01 | All orders of arrival give one answer; 0 automatic decisions in saved settings |
| 4 | PI-05, with A-05 | Forced graphics failure keeps Fine Tune and your kind |
| 5 | PI-06, PI-07, PI-08, PI-10 | Pure tests for labels; a late answer waits for a pause |
| 6 | Calibrate the visual check, with A-11 and A-12 | 30 to 50 labelled films not used for tuning. At least 95% right when it gives an answer; report the undecided share. Otherwise it stays off |

One file revision, not several: the visual cache, media inspection and thumbnails each define "same file" differently (`PictureVisualAnalysis.kt:55-57`, `mediainfo/MediaInspector.kt:33-44`, `library/VideoThumbnailHelper.kt:283-287`). Use the inspector's, which notices a replaced file even with the same size and date.

**Owner check, 5 minutes:** open one affected anime that has no rating, look at the kind, rescan, open it again. If Anime turned into Animation, PI-01 is confirmed on the device. Then record one trace of Mononoke with the visual check on.

## 9. Limits

- No device, no real frames. Drawings with added grain are not Mononoke.
- PI-01 was traced through the code and the outcome run on the host; the database step itself was not run.
- Title, genre and language values were typed in by me, not fetched.

## Contribution

- **Role:** lane P, Picture Intelligence specialist (Claude).
- **Scope:** R06, from library row to installed chain, plus one decision prototype.
- **Tools really used:** source reading and text search; Kotlin 2.2.20, Java 21 and JUnit 4.13.2 on the host, running b18's detector, combiner, frame analysis, size rules and enlargement rule unchanged, with small stand-ins for Android classes.
- **Not used:** Gradle, emulator, device, web, Graphify.
- **Not checked:** the accuracy of the visual check on real films, provider wording, sync of picture settings between devices. No second specialist has confirmed PI-01 to PI-11.
