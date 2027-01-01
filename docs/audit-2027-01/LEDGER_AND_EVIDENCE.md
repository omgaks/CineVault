# Who did what, evidence and limits

## Specialists

Seven subagents ran at the same time, all Claude general-purpose agents started by the lead for this audit. They had no names beyond their lane letter. Each worked alone, read-only, and was told to try to disprove its own findings. G was added so the library and subtitles weren't skipped.

| Lane | Role | Findings | Tools really used |
|---|---|---|---|
| A | Picture, PRISM, StereoVision, classification | 15 | Source reading, call search, own port of the classifier on six free photos, own model of the drop rules, 3 web calls |
| B | Glasses geometry, HDR, display states | 14 | Source reading, call search, arithmetic, 2 web searches |
| C | Sound, recording, clocks, lifecycle | 14 | Source reading, call search, calculations, 2 web calls |
| D | RayNeo, universal glasses, casting, TV | 15 | Source reading, call search, 9 web calls |
| E | Product and design | 15 | Source reading, contrast and layout arithmetic, 3 web calls |
| F | Structure, privacy, network, sync, builds | 15 | Source reading, a small model of the storage logic, 1 web search |
| G | Library, metadata, subtitles | 15 | Source reading, Python port of the name rules, 1 web search |
| Lead | Brief, second check, drawings, reports | Merged 103 to 99 | See below |

**Found twice, independently:** E-01 and B-07, F-05 and A-07, E-08 and D-03, D-05 and B-11. Lanes A and B both ranked causes for the Half SBS case.

**Codex:** no audit report from Codex was on GitHub when this was written, so there is nothing to compare yet. I'll review it for blind spots when it appears.

## Second check by the lead

- **Both P0 and 17 of 19 P1** were traced again in the source. The other two are hypotheses: A-09 is a list of causes, and C-04 was not checked again.
- **F-02, G-01 and G-02** were reproduced by compiling and running the app's own Kotlin files.
  - G-01 play order: 9, 10, 100, 101, 11, 110, 99.
  - G-02: `[SubsPlease] Jujutsu Kaisen S2 - 05` gives show "Jujutsu Kaisen S2", season 1. `[Judas] Frieren - S01E05` gives show "[Judas] Frieren".
- Several P2 items were also checked. The register says which. **Most P2 and all P3 rest on one specialist.**

## Tools

| Tool | Status |
|---|---|
| Workbench `48780d6e` core: Graphify, RTK, Archify | Smoke passed on this revision. Call search used for candidates only |
| REA, JADX, Apktool, Ghidra | Checked ready on 31 December. Not used: no b18 APK and no cleared vendor app here |
| Maestro, Perfetto | Syntax and sample checks on 31 December. No flow or trace was run |
| ADB | Not installed. Not needed, no device |
| ZSG | Not found in the workbench or this environment. I don't know which tool is meant, so it was skipped |
| App tests, lint, GitHub checks | Not run for this audit. No application file changed |

## Sources read on 2 January 2027
- **A:** https://ar5iv.labs.arxiv.org/html/2107.04510 · Study "Hacking VMAF and VMAF NEG": contrast and sharpening steps raise both scores without reliably looking better; combine scores with viewers · Licence: paper; not copied · A-13: do not accept a look on VMAF alone
- **A:** local copy: Media3 1.9.0 DefaultRenderersFactory.java:104, MediaCodecVideoRenderer.java:2365 · Dropped frames are reported in batches of 50, or what is left at a stop · Licence: Apache-2.0 · A-03
- **A:** search only: Android FUSE file identity across restart · One web search; results were not opened, so nothing is concluded from them · Licence: n/a · A-09 row 2 stays a hypothesis
- **B:** https://developer.android.com/reference/android/app/Presentation · Android Presentation reference; search result only, page not opened · Licence: not checked · Background only; no claim rests on it
- **B:** https://lore.kernel.org/all/d2daf328-69ab-c540-aaf3-97e4a6ea4355@cas.homelinux.org/T/ · Mailing-list thread titled 'Inconsistent device numbers after reboot'; title seen only, not Android-specific · Licence: not checked · Lead for B-08, not proof
- **C:** https://raw.githubusercontent.com/aosp-mirror/platform_frameworks_base/master/media/java/android/media/AudioManager.java · Registering an audio device callback sends the current device list to that callback. Dispatch to onAudioDevicesAdded was not visible in the text returned. The app's own 'initial' handling in PlayerGlassesMode.kt supports it. · Licence: Apache-2.0 (AOSP) · C-07
- **D:** https://www.rayneo.com/pages/download · Official page: RayNeo XR app (Air series, Android 8+), separate X-series app, firmware web tools, developer portal link · Licence: Site terms · App looks officially obtainable; the link leads to a leiniao.com host
- **D:** https://www.rayneo.com/policies/terms-of-service · Site terms. Do not name the XR app; no reverse-engineering clause; copying the service needs permission; Hong Kong law; no date shown · Licence: Site terms · Static analysis of the app stays unclear
- **D:** https://www.viture.com/blog/developer/viture-xr-glasses-sdk-for-android · Android SDK overview: IMU, 2D/3D switch, 3840x1080 and 1920x1080, Android 8+; 1.0.7 dated Jun 2024 · Licence: Not stated · Supported switching exists by vendor claim; signatures not public on the page
- **D:** https://www.viture.com/en-SG/developer/glasses-sdk/glasses · Current SDK page: models, USB IDs, Android arm libraries, brightness, volume, display-mode header, optional usage reporting · Licence: Not stated · Model detection and capability list
- **D:** https://docs.xreal.com/Getting%20Started%20with%20XREAL%20SDK · XREAL SDK 3.1.0 docs: Unity only, Android 10+, selected hosts, companion app · Licence: Not on page · No native Kotlin route found
- **E:** https://developer.android.com/develop/ui/compose/accessibility/api-defaults · 48 dp minimum, touch area grows beyond small controls but can overlap, toggleable parent row · Licence: See developer.android.com/license (page names none) · E-05, E-13
- **E:** https://developer.android.com/design/ui/tv/guides/styles/focus-system · Found in search, page not opened · Licence: not checked · E-07, to read before building
- **E:** https://developer.android.com/design/ui/tv/guides/styles/layouts · Found in search, page not opened · Licence: not checked · C6, to read before building
- **F:** https://developers.google.com/ml-kit/android-data-disclosure · Google's data disclosure page for ML Kit on Android. Located by search; the page text was not read, so no claim here rests on it. · Licence: not checked · F-09
- **G:** https://developer.themoviedb.org/reference/search-tv · Official page for the TV search call; appeared in the one search, page not opened. Relevant to using a year when choosing a show. · Licence: TMDB terms (not reviewed) · G-02
- **G:** https://www.themoviedb.org/talk/65af32bfd100b6010c82cc2d · Forum thread titled as a report that the year parameter has no effect in TV search; title seen only. Suggests also comparing first_air_date in the app. · Licence: forum post · G-02

Drawings use Material Symbols (Apache-2.0) and the fonts Manrope, Newsreader and IBM Plex Mono (OFL). The film picture and its title are invented.

## Limits
- No device, emulator, TV, glasses, server, backup or restore was used.
- Heat, sound, comfort, speed and real text size need physical tests.
- Dependency weaknesses (CVEs), GitHub settings and the licence question in F-10 were not settled. F-10 needs someone with licence knowledge.
- Areas only skimmed are listed at the end of [FEATURES.md](FEATURES.md).

## Status
Application source, `main`, Build 1986, PRs #179, #181 and #182, signing and packaging: unchanged. These files are on the audit-only branch `audit/claude-2027-01`.
