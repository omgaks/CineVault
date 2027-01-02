# CineVault performance and architecture (CV27 R09)

Baseline: b18, `3fd155e8`, read-only. Paths are under `app/src/main/java/com/sole/cinevault/`.

**How each number was made:** *read* = counted from the code. *Host* = measured on the audit computer, useful for ratios only, never for a phone. *Physical* = Sole's b18 summary. Nothing here was measured by me on a device, so no device problem is called proven or solved.

## 1. Short answer

- The player does not need a rewrite. It needs one place that may restart the film, one place that judges load, and a queue for background work.
- The busiest moment is the first 15 seconds of every film. Up to six jobs start with no shared limit (PERF-01, PERF-02).
- One short stutter can leave Picture in "playback protection" for the rest of the film (PERF-05). This is new and cheap to fix.
- Measure first: the app has no trace markers of its own (PERF-11). Step 0 below adds them.

## 2. New findings

| ID | P | Finding | Status |
|---|---|---|---|
| PERF-01 | P2 | 90 full-size preview pictures are decoded at every film opening, and leaving the film does not stop it | confirmed by reading, cost unknown |
| PERF-02 | P2 | Film-opening work has no shared limit, and only one job checks heat | confirmed by reading |
| PERF-03 | P2 | Position and history are written on the main thread every 5 seconds, also while paused | confirmed by reading |
| PERF-04 | P2 | The whole player screen function is asked to run again about 171 times a minute | confirmed by reading, cost unknown |
| PERF-05 | P2 | One burst of lost frames keeps the load level high until the next burst | confirmed, rule run on host |
| PERF-06 | P3 | Each diagnostic event can rewrite the whole session file | confirmed by reading |
| PERF-07 | P3 | With sound effects on, audio analysis reaches the main thread up to 20 times a second, even with its window closed | confirmed by reading |
| PERF-08 | P2 | Four owners can stop and restart the same film | confirmed by reading, harm is a hypothesis |
| PERF-09 | P3 | Five readers of heat and three readers of lost frames use different rules | confirmed by reading |
| PERF-10 | P3 | Nothing reacts when Android asks for memory back | confirmed by text search |
| PERF-11 | P2 | No trace markers, and release builds are not marked as measurable | confirmed by text search |

### PERF-01 Preview pictures
- **Where:** `PlayerTimelineEffects.kt:145-173`; `library/VideoThumbnailHelper.kt:62-130`, `393-404`.
- **What happens:** when the length is known, 18 key frames are read, then 72 exact frames. Each is decoded at full film size, then shrunk to 280 × 158.
- **Size (read):** 90 pictures a film. At 1080p that is 90 × 8.3 MB = 746 MB allocated and dropped; at 4K 2.99 GB. About 15.9 MB is kept.
- The shared limit is 20 MB (`:32`), so one film's set fits and two do not. Going back to the previous film decodes again. Nothing is kept on disk.
- On low-memory devices the limit is 6 MB (`DevicePolicy.kt:5`), smaller than the 12.7 MB dense set, so that set is never remembered.
- Exact frames need decoding from the key frame before them. If key frames are 250 frames apart (an assumption), 72 exact frames mean about 9,000 decoded frames.
- **Does not stop:** the loop has no cancellation check. Opening three films quickly can leave three loops running.
- The newer drag preview (`LivePreviewFrames`, `:425`) already reads frames on demand.
- **Suggestion:** keep the 18 key frames, read them already scaled (Android 8.1 or newer; the visual check does this at `picture/visual/PictureFrameSource.kt:127-129`), check for cancellation in the loop, and drop the 72 exact frames if dragging still looks right.

### PERF-02 Opening burst

| When | Job | Limit it has today |
|---|---|---|
| Player composed | Cast started twice (D-14) | none |
| Length known | 18 + 72 preview pictures (PERF-01) | none |
| Ready, if loudness is on and unmeasured | Decode 60 s of sound (`audiofx/AudioFxController.kt:517-545`) | none for heat or load |
| 4 s | Decode the **whole** soundtrack for the seek-bar wave (`PlayerSceneDetectionEffect.kt:38-48`, `segments/FilmLoudnessScanner.kt:63-115`) | one film at a time |
| After a set delay | Subtitle search, if switched on (`PlayerVideoSessionInitializationEffect.kt:336`) | none |
| 10 s of smooth film | Visual check, if switched on | stops for heat, load, background and low memory |

- The soundtrack result is saved only when every second is measured (`FilmLoudnessScanner.kt:112`). Leave early and the work starts again next time.
- **Suggestion:** one background queue for the player. One heavy job at a time; each job asks the same question the visual check already asks (`PictureVisualAnalysis.kt:41-51`). `MediaInfoScanner` already waits for playback (`mediainfo/MediaInfoStore.kt:169`), so the pattern exists.
- **Hypothesis:** this burst may disturb live graphics timings taken soon after opening. Take them after 2 minutes until tested.

### PERF-03 Writes every 5 seconds
- **Where:** `PlayerTimelineEffects.kt:187-207`; `library/PlaybackPositionDatabase.kt:88`; `WatchHistoryHelper.kt:53-69`; `WatchHistoryDatabase.kt:67`.
- Each round runs 3 database statements on the main thread: save position, save history, trim history. That is 36 a minute, 2,160 an hour.
- The test is "ready", not "playing". A paused film keeps writing the same position and keeps moving itself to the top of history.
- **Host:** 16.5 KB of database log per round, 11.3 MB an hour. The host time of 0.1 ms says nothing about a tablet whose storage is busy.
- **Suggestion:** save on the background dispatcher every 15 s while playing, and once on pause, seek, leaving and app stop. Write history once per viewing.
- **Risk:** a crash could lose up to 15 s of position instead of 5 s. Owner's choice.

### PERF-04 Player screen redraws
- **Where:** `PlayerTimelineEffects.kt:133-143` updates the position every 350 ms. `VideoPlayerScreen.kt:1118` and `:1251` read it in the body of the 2,100-line screen.
- **Read:** up to 171 runs a minute, about 20,600 in a 2-hour film, also with the controls hidden. Android may skip unchanged parts, so the cost must be measured.
- **Suggestion:** pass the position as a function (`() -> Long`) and compute segment changes with `derivedStateOf`, so the body runs only when a segment starts or ends.

### PERF-05 Load level sticks
- **Where:** `picture/PictureController.kt:350-369`; `picture/PicturePerformanceRuntime.kt:25-29`; `picture/PictureAdaptivePerformancePolicy.kt:35-42`.
- Media3 reports only when frames **were** lost. Smooth playback sends nothing, so nothing lowers the level. The counts also add up over the film, although the comment says "one measured window".
- Frames lost in the first 6 seconds count too: `recordWindow` runs at `:361`, before the start-up exception at `:364`.
- **Host, real rule:** 50 lost frames in about 2 seconds gives CRITICAL and strength 0.65. If smooth time were reported, 38 seconds would clear it. It is not reported.
- **Result for the viewer:** weaker look, no visual check, no anime enlargement at the next setup, StereoVision refused if it was not yet running. It clears only when the chain or tracks are set up again.
- This is separate from A-03, which is the pause counter. Both come from treating reports as a clock.
- **Suggestion:** one shared load judge (PERF-09) that uses lost share over the last 30 seconds of real playing time and steps down after 30 smooth seconds.

### PERF-06 Diagnostic file
- **Where:** `glasses/GlassesTrace.kt:55-69`, `165-172`. Any event rewrites the file with up to 600 lines of up to 512 characters, at most every 750 ms.
- **Read:** up to 307 KB per write. On glasses one line comes every 10 s (`glasses/PlaybackTrace.kt:57`): up to 6 writes and 1.8 MB a minute, 110 MB an hour. While a trace records, one line every 2 s: up to 9.2 MB a minute. These are upper limits; real lines are shorter.
- **Suggestion:** append new lines and rewrite only when the file passes twice its limit. Keep the crash-safe copy.

### PERF-07 Audio analysis
- **Where:** `audiofx/PcmTap.kt:53-71`; `audiofx/AudioFxController.kt:808-828`, `738-775`.
- With effects on, each snapshot runs scene analysis on the main thread, up to 1,200 a minute, whether or not anyone is looking.
- With Adaptive Audio on, each step also sends up to 28 settings for stereo (6 bands and a limiter, read and written, for 2 channels), up to 560 a second, even when the value did not change.
- **Suggestion:** analyse off the main thread, publish the picture only while the window is open, and send a setting only when its rounded value changes.

### PERF-08 Who controls the film
By text search, 106 lines in 17 files play, pause, seek, stop or prepare. Most are honest button presses. The real problem is four independent owners of a **restart**:

| Owner | Where | Keeps |
|---|---|---|
| Picture and StereoVision | `picture/PictureController.kt:957-983`, `1012-1030`, `1109-1180`, `825-875` | position, play intent |
| Stall watch | `PlayerTimelineEffects.kt:104-116` | position |
| Error recovery | `PlayerEventListener.kt:181-187`, `224-228`, `261-267`, `284-296` | position, intent, retry count |
| Subtitle replay | `VideoPlayerScreen.kt:806-817` | position, subtitle |

- None knows that another has just started a restart. A Picture restart causes buffering, which starts the stall watch.
- Shared facts also have several writers: the current player is set in `PlayerSessionLifecycle.kt:39` and `PlayerPipLifecycle.kt:57`; "is playing" comes from a listener (`PlayerEventListener.kt:150`) and from the 350 ms loop (`PlayerTimelineEffects.kt:139`).
- **Link to the Lab result, hypothesis:** the rebuild trial ends with "SKIP · playback interrupted" if the film is not playing at **one instant** (`glasses/capture/TestLab.kt:511`, `:532`). Short buffering counts the same as a pause. The text cannot say which happened. Record player state, play intent and last restart owner next to that result.

### PERF-09 Heat and lost frames

| Reader | Heat | Lost frames |
|---|---|---|
| Picture (`PictureController.kt:350-369`, `1194-1202`) | pauses at SEVERE | 3 reports of 8 or more; also share 5% and 12% |
| StereoVision (`StereoRebuildSession.kt:78-96`, `StereoRebuild.kt:179-186`) | lighter at MODERATE, stops at SEVERE | twice above 8% |
| Visual check (`PictureVisualAnalysisEffect.kt:216`) | stops at MODERATE | uses Picture's answer |
| Recording (`GlassesCapture.kt:623`) and Test Lab (`TestLab.kt:353-365`) | own reading | own or none |
| Decoder statistics (`PlayerDecoderAnalytics.kt`) | none | own count |

Different limits can be right. Separate measurements are not. Share one reading and let each feature keep its own limit. **Do not relax any heat limit.**

### PERF-10 Memory

Estimates for 8-bit RGBA textures, one per pass. Media3's own first texture is from general knowledge of the library, not checked here. Screen and decoder buffers are not included.

| Case | Textures | Total |
|---|---|---|
| b18 Lab film, 1920 × 800 Half SBS, Balanced and Picture | input 6.1, brightness 6.2, rebuilt 3840 × 800 12.3, picture 3840 × 1080 16.6 MB | 41.2 MB |
| Anime 1080p enlarged on Pad 7 (3200 × 1800) | input 8.3, picture 8.3, enlarged 23.0 MB | 39.6 MB |
| Preview pictures | 15.9 MB | Java or native picture memory |
| Film buffer on larger devices | emergency ceiling 160 MB (`playback/CineLoadControl.kt:80`) | set by Media3 otherwise |

- Textures are freed in `release()` of each pass. I found no leak by reading. Only a heap comparison can show one.
- No class handles Android's low-memory signal. **Suggestion:** on that signal, clear thumbnails and previews; never touch the film buffer.

### PERF-11 Nothing to measure with
No `Trace` or `androidx.tracing` call exists, and the manifest has no `profileable` entry. Add `<profileable android:shell="true"/>` and the markers in step 0. This is a small app change for Codex. It lets a computer with USB debugging measure the app; it does not make the app debuggable.

## 3. Numbers for earlier findings

| ID | Amount | Kind |
|---|---|---|
| G-04 Home | One lookup per film on each redraw. 3,000 films and a new picture every 7 s: about 25,700 lookups a minute while Home is open | read |
| G-04 scan | Up to 375 rounds × 2 saves × 3,000 = 2.25 million rows turned into text; 3,000 are needed. About 4.5 GB of text | read, 1,992 characters a row on made-up rows |
| G-04 converter | 3,000 rows: 156 ms with a new converter per row, 58 ms with one shared | host |
| G-14 | About 4 calls per new episode once the show is known: 200 episodes, 800 calls. Show details are fetched twice per episode (`metadata/MetadataCache.kt:621` and `:683`). Needed: 1 show, 1 ratings and 200 episode calls | read |
| G-14 side effect | The repeated ratings path also erases the film's language. See PI-01 in INTELLIGENCE.md | confirmed |
| D-12 | 80 Mbit/s is 153 pieces a second, about 6 encrypted reads each: about 915 a second | read |
| D-14 | 2 starts per film opening | read |
| A-10 | Eco (strength 0.62) also keeps the same passes, so "Lightest processing · maximum headroom" (`PictureQualityPresentation.kt:14`) is not supported | read |
| A-14 | Picture alone: 13.78 ms typical, 18.80 ms slow. At 24 fps a frame has 41.7 ms; at 60 fps 16.7 ms, so the slow case is over by itself. The two passes must not simply be added | physical |

**Heat and battery:** the b18 sample had no heat or lost frames, but it was short. It says nothing about a 2-hour film.

## 4. Steps, each with a pass mark

Order matters: step 0 first, and record b18 numbers before changing anything. Pass marks are proposals; reset them if the b18 number is already better. Run each three times and use the middle one. Devices: Xiaomi Pad 7 and Vivo X300 Pro.

| Step | Change | Pass mark | How |
|---|---|---|---|
| 0 | Markers: `cv.home.lookup`, `cv.db.position`, `cv.scan.save`, `cv.preview.frame`, `cv.player.body`, `cv.restart.<owner>`; counters `cv.trace.bytesWritten`, `cv.gpu.picture_us`, `cv.load` | Every marker appears in one trace. Frame p95 within 5% of b18 | `cv_ui.pbtx`, Q1, Q2, Q8 |
| 1 | PERF-05 load judge, with A-03 | Unit tests: burst, then 30 smooth seconds gives NORMAL; steady 10% loss stays high. On device: `cv.load` returns to 0 within 40 s | JVM, then Q8 |
| 2 | PERF-03 writes off the main thread | 0 `cv.db.position` on the main thread; at most 4 a minute playing, 0 while paused for 2 minutes | Q2 |
| 3 | G-04 Home and scan | 0 `cv.home.lookup` during 60 s on Home with 3,000 films. Scan: rows saved at most 2 × library size. Main-thread frame p95 at most 16.7 ms | Q1, Q2, JVM count |
| 4 | PERF-01 and PERF-02 queue | At most 18 `cv.preview.frame` per opening, none later than 1 s after leaving. Never two heavy jobs at once. First picture on screen no later than b18 | Q2, Q3 |
| 5 | G-14, D-14, D-12 | Fake server: 200 episodes of one show make at most 205 calls; a second scan makes 0. One Cast start per app run. Encrypted reads at most 1 a second while nothing changes, and access still ends at once | JVM |
| 6 | PERF-04 redraws | `cv.player.body` at most 10 a minute with controls hidden | Q2 |
| 7 | PERF-08 one restart gate | A restart asked for while one runs is joined or refused. At most 1 `cv.restart.*` per event; position within 500 ms and play intent kept | JVM with a fake player, then Q2 |
| 8 | PERF-06, PERF-07 | Trace file at most 200 KB a minute on glasses. At most 1 analysis a second on the main thread with the window closed | Q8, Q2 |
| 9 | A-10 real work steps | Each step down lowers `cv.gpu.picture_us` by at least 15% on the same film. Normal look unchanged, pixel for pixel | Q8, GPU test |
| 10 | Long session, no change | 2 h film, unplugged, screen 50%: memory growth at most 30 MB an hour after the first 10 minutes; lost frames under 0.1%; heat never SEVERE. Report battery per hour with Picture off, on, and on with StereoVision | `cv_long.pbtx`, Q5, Q6, Q7 |
| 11 | Leak check, no change | After 10 films, 0 extra player screens, players or Picture controllers compared with after 1 | `cv_heap.pbtx` |

**Restart gate (step 7), the only structural step.** `PlayerOwner` holds the player and offers `restart(reason, change)`. It notes position and intent once, runs one restart at a time, and tells the stall watch and the Lab who asked. Move Picture first, then the stall watch, then errors, then subtitles. Each move is its own commit and can be undone. No other part of the player moves.

**Duplicate shared state:** let `PlayerOwner` be the only writer of the current player, and the listener the only writer of "is playing". Remove the others in step 7, not before.

## 5. Ready-to-use files

In `prototypes/perfetto/`:

- `cv_ui.pbtx`: 60 s for Home, scan, opening a film.
- `cv_long.pbtx`: a whole film, light, limited to 300 MB.
- `cv_heap.pbtx`: one Java memory picture.
- `cv_queries.sql`: Q1 to Q9.

```sh
adb push cv_ui.pbtx /data/local/tmp/
adb shell 'cat /data/local/tmp/cv_ui.pbtx | perfetto --txt -c - -o /data/misc/perfetto-traces/cv.pftrace'
adb pull /data/misc/perfetto-traces/cv.pftrace
trace_processor_shell query -f cv_queries.sql cv.pftrace
```

The main question, from `cv_queries.sql`:

```sql
SELECT name, is_main, count(*) AS n, round(count(*) / (SELECT minutes FROM cv_span), 1) AS per_min
FROM cv_slice WHERE name GLOB 'cv.*' GROUP BY name, is_main;
```

Without a computer, Android's own "System Tracing" in Developer options records a similar trace on the device.

**What was checked**

- SQL: all nine ran in trace_processor v60.0 on a made-up trace written for this purpose. Q1 to Q6 and Q8 returned the values I had planted. Q7 (graphics clock) and Q9 (late frames) ran but returned no rows, because the made-up trace could not hold that data.
- The workbench sample `frame-trace.json` is a test fixture, not CineVault data.
- Settings files: all three were accepted by the same Perfetto version on Linux, with the time cut to 1.5 s. Linux has no Android data sources, so their content needs a first run on the Pad.
- Not every phone reports graphics clock, heat or battery current. An empty answer means "not available", not "zero".

## 6. Limits

- No device, no real trace, no Gradle build. Compose redraw cost, decode cost and heat are unknown.
- Background loops may slow or stop when Android freezes the app. Not tested.
- Host test rows are made up; real libraries differ.

## Contribution

- **Role:** lane P, performance and architecture specialist (Claude).
- **Scope:** R09 on b18 source, building on G-04, G-05, G-14, D-12, D-14, A-03, A-10, A-14.
- **Tools really used:** source reading and text search; Kotlin 2.2.20 and Java 21 on the host, running the app's own load rule and a JSON cost test; SQLite through Python for write size; Perfetto v60.0 trace_processor and tracebox.
- **Not used:** Graphify, Archify, Maestro, an emulator or a device.
- **Not checked:** C findings beyond their effect here, network servers under load, TV mode, speech recognition memory, real frame times. No second specialist has confirmed PERF-01 to PERF-11.
