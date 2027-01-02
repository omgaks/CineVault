# StereoVision and PRISM research (CV27 R05)

Baseline b18, `3fd155e8`. Nothing in the app changed and no look changed. 2 January 2027.

**How to read the numbers.** *Physical* = Sole's Pad report. *Computer* = the app's own shaders in software graphics; good for comparing, never for speed on a device. "Visible" = FLIP × 1000 at the glasses' 49 pixels per degree: a model of what an eye notices, not an eye.

## 1. Answers first

1. **The rebuild holds on pictures it never saw.** Two real stereo photographs and HEVC, which no filter was fitted, chosen or tried with, confirm the gain.
2. **Balanced is better than Lite in all 14 test cases**, by a small, visible amount. So Adaptive should prefer Balanced and use Lite only when the device needs it.
3. **StereoVision isn't the expensive part.** On the Pad it takes 2.35 ms; the picture look takes 13.78 ms.
4. **"Playback protection" makes the look weaker but saves no graphics work.** All the same steps still run.
5. A lighter picture step exists that changes the picture about as much as today's protection and cost 23% less on the computer.
6. Adaptive now has a real definition and a tested prototype.

## 2. Held-out check (`heldout.py`)

Sources: *Motorcycle* (Middlebury 2014, in scikit-image) and *Aloe* (Middlebury 2006, from OpenCV's samples; used for the test only, not stored here). Each eye is scored against the real full-width eye.

| Film quality | App without rebuild | Lanczos | Lite | Balanced | Fine detail kept, without → Balanced |
|---|---|---|---|---|---|
| Uncompressed | 38.82 dB | 39.78 | **40.96** | 40.71 | 0.845 → 0.935 |
| H.264, 29 Mbps | 36.24 | 36.70 | 37.11 | **37.17** | 0.836 → 0.923 |
| H.264, 6.5 Mbps | 31.89 | 32.02 | 32.02 | **32.14** | 0.752 → 0.820 |
| HEVC, 9.9 Mbps | 34.49 | 34.82 | 35.15 | **35.22** | 0.788 → 0.866 |
| HEVC, 3.7 Mbps | 30.39 | 30.49 | 30.54 | **30.60** | 0.667 → 0.725 |

- **Strong compression leaves little to rebuild:** 0.2 dB. Say so in the app's help; don't promise more.
- **Against plain Lanczos** the gain on low bitrates is 0.1 dB. It is larger on good files (0.4 to 0.9 dB).
- **Depth is safe.** Balanced moved no eye by more than 0.02 pixel compared with the app without rebuild. With one eye replaced by noise, the other did not change by one bit (`seam.py`).
- **False detail** rose slightly on compressed H.264 (0.414 → 0.418) and HEVC low (0.426 → 0.438), and fell elsewhere.
- **Limits:** two photographs, moved sideways by the test. No real camera motion, hair in motion or film grain from a real film. Your eyes in the glasses stay the final judge.

## 3. When is Balanced worth it? (`tier_choice.py`)

Same frame, both tiers. "Better" = Balanced minus Lite, with the Auto look.

| Scene | Low bitrate | High bitrate | Visible difference |
|---|---|---|---|
| Real stereo photographs | +0.18 dB | +0.16 | 22 to 25 |
| Free photographs | +0.19 | +0.19 | 15 to 17 |
| Live-action scene | +0.15 | +0.39 | 19 to 24 |
| Dark scene | +0.11 | +0.12 | 8 to 12 |
| Film grain | +0.12 | +0.51 | 19 to 27 |
| Drawn, known shapes | +0.36 | +0.57 | 9 to 12 |
| Drawn, unseen shapes | +0.17 | +0.37 | 16 to 20 |

The whole rebuild measures 10 to 37 on the same scale. Balanced also had less false detail every time. **Correction:** I first told the owner that Lite "almost matches" Balanced on real photographs. In decibels it does; on the visible scale the difference is more than half of the rebuild's own effect.

Content is therefore no reason to choose Lite. Only the device is.

## 4. Where the time goes (`picture_cost.py`, `picture_savings.py`)

Film as in the Pad report: 1920 × 800, rebuilt to 3840 × 800, drawn at 3840 × 1080. Computer, share of the Auto look's time:

| Picture pass | Time | Comment |
|---|---|---|
| Off, fit only | 20% | |
| Natural / Comfort | 61 to 63% | no clarity |
| Crystal | 95% | |
| **Auto** | 100% | |
| Auto under "playback protection" today | **107%** | No saving (the 7% is measuring noise) |
| Auto, one-to-one shortcut | 93% | 0.06% of pixels differ, by 1 of 255 |
| Auto, shortcut and near clarity | 77% | Visible change 0 to 31, close to today's protection (0 to 35) |
| Auto, shortcut, no clarity | 56% | Visible change 0 to 75 |
| Auto without gradient repair | 69% | See PR-03 |

### New findings

**PR-01 · P2 · Protection weakens the look and saves nothing.** Confirmed in source; cost on the computer. `PictureController.kt:924-933` sends 0.65 and `PictureShader.kt` multiplies strengths with it, but every step still runs while its strength is above zero. This gives A-10 a measured cause.
- *Fix:* real work steps. Under load use "near clarity" (leave out the six far reads); under heavy load skip clarity and noise reduction. Normal look stays pixel for pixel.
- *Accept when:* the live picture time on the Pad falls at least 15% per step on the same film.

**PR-02 · P3 · Wasted reads after the rebuild.** The rebuilt film already has one column for each screen column, yet the picture pass still resamples it with four reads. One line returns the pixel directly. *Accept when:* difference at most 1 of 255 in the GPU test. Safe to take first.

**PR-03 · P3 · Gradient repair may not earn its cost.** With its dither kept and the repair left out, the visible change was 1 to 2.5, and false steps in smooth areas were equal in two cases and rose by only 0.001 to 0.003 of 255 in six. It costs about a third of the pass. **This would change a look in principle, so nothing is proposed yet.** Next: one blind comparison by the owner on a dark sky, then decide.

**PR-04 · P3 · Clarity trades accuracy for punch.** With clarity, Auto sits 0.2 to 2.1 dB further from the true picture on photographs. That is what the look was approved to do, but texts must not call it "recovered detail".

### What the Pad's 13.78 ms means
- At 24 frames a second a frame has 41.7 ms. Slow rebuild plus slow picture is at most 22.0 ms, 53%. There is room.
- At 60 frames a second a frame has 16.7 ms, so the picture's slow case alone is too long.
- The chip lowers its own speed when it isn't busy, so a long time is not proof of overload. Lost frames and heat are.
- The live 2.35 ms is lower than the test's 6.37 ms because the test measures a larger picture and waits for the chip. **Keep the 12.5 ms entry limit as it is**; it errs on the safe side.

## 5. A real Adaptive

Today Adaptive and Balanced run the same code. Proposed meaning:

| Choice | Meaning |
|---|---|
| **Lite** | Always Lite |
| **Balanced** | Always Balanced. Only protection may ease or stop it, and says so |
| **Adaptive** | Starts at Balanced and looks at the whole picture budget. Eases before frames are lost, and comes back when things stay calm |

```mermaid
stateDiagram-v2
  Full: Balanced, full picture
  Eased: Balanced, near clarity
  Light: Lite, near clarity
  [*] --> Full
  Full --> Eased: busy for 10 s
  Eased --> Light: busy for 10 s
  Light --> Eased: calm for 60 s, predicted under 60%
  Eased --> Full: calm for 60 s, predicted under 60%
```

| Rule | Value | Why |
|---|---|---|
| Busy | over 70% of a frame, over 2% lost, or heat *Moderate* | Leaves time for the decoder and the screen |
| Return | predicted under 60% | The owner's own film needs 53%, so it can return |
| Order | picture first, then Lite | On the Pad's numbers, near clarity frees about 3 ms and Lite about 1.4 ms |
| Settle | 6 s ignored after each change | The change may cost a few frames |
| Undone returns | wait doubles, then triples; none after the second | No flapping |
| No graphics clock | eases on loss and heat, never climbs | A blind try could cost frames |

- It can only choose **less** than the present protection allows. Entry limit, heat stop, lost-frame stop and the confirmation rule stay with the existing code.
- Level changes happen between two frames, without a restart. Build both shader sets at the start, so that a switch doesn't wait for a compiler.
- It needs the graphics clock outside the Lab: one frame in 48 is enough. Measure that the clock itself costs nothing visible.

**Prototype:** `prototypes/adaptive/StereoAdaptive.kt`, 9 of 9 tests. Simulated two-hour films: the owner's film never changes; a 60 fps film settles after two changes; one hitch changes nothing; swinging heat causes at most 8 changes and then rests; warm for 10 minutes eases and later returns. The simulated device is made up. The thresholds need the 30-minute run on the Pad.

## 6. Other questions in the assignment

| Topic | Answer |
|---|---|
| Duplicate processing | Rebuild, picture fit and eye copy never run twice in one chain (13,824 combinations, VERIFICATION.md). The only waste found is PR-02 |
| Sharpening interaction | The rebuilt film gets half sharpening on live action, as approved in b18. The player's `.25` against the Lab's `.50` explains why "Combined" and "Player" differ; the Lab must label it |
| Full SBS | Nothing to rebuild: every column exists. What is missing is the picture look, which is blocked above 2560 wide (A-08). A 3840 × 1080 Full SBS film costs the same picture pass as the Pad's film does now. *Proposal:* allow up to 3840 × 1080 for **confirmed Full SBS, SDR, on devices whose live picture time at 3840 × 1080 stays under 50% of a frame**; 4K flat films stay blocked |
| More Half SBS sizes | The limit is 2048 wide because the output is twice as wide. 2560 × 1080 would need a 5120-wide target and about 1.6 times the time of 1600 × 1080. Few films need it: not now |
| Half top and bottom | A different missing direction. Needs its own filters. Not now |
| Hair, highlights, halo | Halo on photographs rose by 0.01 to 0.04 of 255, far below visible. Hair in motion is untested |
| Noise and grain | Balanced lifts grain less than Lite (false detail 0.679 against 0.751) |

## 7. Next steps, in order
1. PR-02, then PR-01 with two real steps. Codex, small.
2. Tier change without restart (V-05). Codex, small.
3. Adaptive as in section 5, behind the existing experimental switch.
4. One 30-minute run on the Pad with the new numbers. Set thresholds from it.
5. Owner's blind comparison for PR-03.

## Contribution
- **Role:** lead, picture engineering (Claude).
- **Tools really used:** the repository's own test bench with software graphics in Chromium, OpenCV, FFmpeg with x264 and x265, FLIP, Kotlin and JUnit on the host.
- **Not checked:** any device, real films, moving hair, heat, Adreno or Immortalis cost.
