# Media information: what CineVault reads

Compared with the field groups of MediaInfo's public list. No MediaInfo code or library is included. Every value comes from the file on this device; a value the file doesn't state is left out on screen and marked `NOT_STATED` in the JSON export, which also says where each value came from.

| Field | Status | Source |
|---|---|---|
| File name, size, container, duration | Available | file system, Media3 inspector |
| Average bitrate | Calculated | size and duration, sound included |
| Track bitrate | Available when stated | container |
| Chapters | Available | Matroska/WebM; MP4 `chpl` list. Not read: MP4 chapters stored only as a text track |
| Video codec, profile, level | Available | codec header |
| HEVC tier | Available | codec setup data |
| Frame size, pixel shape, rotation | Available | container and codec header |
| Coded size and crop | Available for H.264 and HEVC | codec setup data |
| Frame rate | Nominal only | container. Average, minimum and variable rate need a full read: not done |
| Scan type | H.264 and HEVC | codec setup data. "Interlaced coding allowed" means H.264 may use fields, not that it does. Field order: not read |
| Bit depth, colour detail (4:2:0...) | H.264 and HEVC; depth also from the codec string | codec setup data |
| Colour space, transfer, limited/full levels | Available when stated | container and codec header. Exact primaries and matrix codes: Media3 reports only the group |
| HDR10/PQ, HLG, Dolby Vision, mastering data | Available when stated | HDR10+ and Dolby Vision profile compatibility: not read |
| 3D layout and eye order | Container signalling; H.264/HEVC frame-packing message in the first picture | separate-view formats (MVC, MV-HEVC) are named but play in 2D |
| Audio codec, channels, sample rate, language, title, default | Available when stated | container. Atmos and DTS:X only when the format itself names them |
| Subtitle type, language, title, forced | Available when stated | container. Text is never exported |
| Creation date, encoder settings, cover art | Not read on purpose | not needed, may be personal |
| VP9, AV1, MPEG-2, VC-1 setup detail | Not read | only what Media3 reports |
| Network and shared files | Not opened | stay "Not checked" |

Checked on 26 Dec 2026 against FFprobe with eight small encoded files (H.264 and HEVC; 8, 10 and 12 bit; 4:2:0, 4:2:2, 4:4:4; MKV and MP4). Not yet run on a phone or tablet.
