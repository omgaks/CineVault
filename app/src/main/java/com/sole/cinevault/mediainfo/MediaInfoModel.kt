package com.sole.cinevault.mediainfo

import com.sole.cinevault.library.VersionFacts
import com.sole.cinevault.library.audioMimeLabel
import com.sole.cinevault.library.formatFileSize
import com.sole.cinevault.library.versionResolution
import com.sole.cinevault.library.videoMimeLabel
import com.sole.cinevault.parseVideoCodecDetails
import java.util.Locale

/**
 * B12-17/18: what one file says about itself. Every value is read from the file's headers;
 * null means the file (or the reader) didn't say, never a guess. Records come back through
 * Gson, which skips Kotlin defaults, so every field is nullable on purpose.
 */
internal data class MediaTrack(
    val kind: String?,
    val mime: String? = null,
    val codecs: String? = null,
    val language: String? = null,
    val label: String? = null,
    val bitrate: Int? = null,
    val width: Int? = null,
    val height: Int? = null,
    val frameRate: Float? = null,
    val pixelRatio: Float? = null,
    val rotation: Int? = null,
    /** SDR, HDR10/PQ or HLG; null when the header doesn't carry a transfer. */
    val range: String? = null,
    val colourSpace: String? = null,
    val bitDepth: Int? = null,
    val hdrStatic: Boolean? = null,
    /**
     * 3D signalling: "sbs", "tb" or "mono", "conflict" when container and stream disagree, or a kind
     * CineVault recognises but can't show in 3D ("mvc", "mvhevc", "frames", "interleaved").
     */
    val stereo: String? = null,
    val channels: Int? = null,
    val sampleRate: Int? = null,
    val default: Boolean? = null,
    val forced: Boolean? = null,
    /** "4:2:0", "4:2:2", "4:4:4" or "4:0:0" (no colour). */
    val chroma: String? = null,
    val scan: String? = null,
    /** HEVC tier, Main or High. */
    val tier: String? = null,
    val codedWidth: Int? = null,
    val codedHeight: Int? = null,
    /** Coded pixels that are never shown: left, top, right, bottom. */
    val crop: List<Int>? = null,
    val transfer: String? = null,
    /** True for full-range levels (0-255), false for limited video levels. */
    val fullRange: Boolean? = null,
    /** The 3D signalling came from inside the video stream; the container is silent. */
    val stereoInStream: Boolean? = null,
    val rightEyeFirst: Boolean? = null
) {
    val isVideo get() = kind == VIDEO
    val isAudio get() = kind == AUDIO
    val isText get() = kind == TEXT

    companion object { const val VIDEO = "video"; const val AUDIO = "audio"; const val TEXT = "text" }
}

internal enum class InspectOutcome { READ, PARTIAL, UNREADABLE, MISSING, NOT_CHECKED }

internal data class MediaInfoRecord(
    val name: String?,
    val sizeBytes: Long? = null,
    val modifiedAt: Long? = null,
    val inspectedAt: Long? = null,
    val outcome: InspectOutcome? = InspectOutcome.NOT_CHECKED,
    val container: String? = null,
    val durationMs: Long? = null,
    val tracks: List<MediaTrack>? = null,
    /** Empty when the file has none; null when this reader can't tell. */
    val chapters: List<MediaChapter>? = null,
    val version: Int? = VERSION,
    /** Private local revision hint only. Never export filesystem identifiers. */
    val localRevision: String? = null,
    val embeddedStyle: String? = null,
    val styleMemo: com.sole.cinevault.picture.StyleMemo? = null
) {
    val video get() = tracks?.firstOrNull { it.isVideo }
    val audio get() = tracks.orEmpty().filter { it.isAudio }
    val text get() = tracks.orEmpty().filter { it.isText }
    /** Whole-file average, sound included; an indicator, not the video bitrate. */
    val averageBitrate: Long? get() {
        val size = sizeBytes ?: return null
        val ms = durationMs?.takeIf { it > 0 } ?: return null
        return size * 8_000L / ms
    }

    /** Still describes the file on disk, and was made by the current reader. */
    fun matches(size: Long, modified: Long) = version == VERSION && sizeBytes == size && modifiedAt == modified

    fun facts() = VersionFacts(
        available = if (outcome == InspectOutcome.NOT_CHECKED) null else outcome != InspectOutcome.MISSING,
        sizeBytes = sizeBytes, width = video?.width, height = video?.height, videoMime = video?.mime,
        range = video?.let { rangeLabel(it) }, audioMime = audio.firstOrNull()?.mime, audioChannels = audio.firstOrNull()?.channels
    )

    companion object { /** 2: chapters, colour detail, scan type, tier, crop and levels. Older records are read again. */
    const val VERSION = 2 }
}

/** Dolby Vision is a format of its own; "HDR" is only said when the header proves it. */
internal fun rangeLabel(track: MediaTrack): String? = when {
    track.mime == "video/dolby-vision" -> "Dolby Vision"
    track.range == "SDR" -> null
    else -> track.range
}

internal fun bitDepthOf(track: MediaTrack): Int? =
    track.bitDepth ?: parseVideoCodecDetails(track.mime, track.codecs).inferredBitDepth

internal fun bitrateLabel(bitsPerSecond: Long?): String? = bitsPerSecond?.takeIf { it > 0 }?.let {
    if (it >= 1_000_000) String.format(Locale.ROOT, "%.1f Mbps", it / 1_000_000.0) else "${it / 1000} kbps"
}

internal fun durationLabel(ms: Long?): String? = ms?.takeIf { it > 0 }?.let {
    val s = it / 1000
    if (s >= 3600) "%d:%02d:%02d".format(Locale.ROOT, s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(Locale.ROOT, s / 60, s % 60)
}

internal fun frameRateLabel(fps: Float?): String? = fps?.takeIf { it.isFinite() && it > 0f }?.let {
    String.format(Locale.ROOT, "%.3f", it).trimEnd('0').trimEnd('.') + " fps"
}

internal fun stereoLabel(code: String?): String? = when (code) {
    "sbs" -> "Side by side"; "tb" -> "Top/bottom"; "mono" -> "2D"
    "conflict" -> "Container and video stream disagree"
    "mvc" -> "Two views (MVC), plays in 2D"; "mvhevc" -> "Two views (MV-HEVC), plays in 2D"
    "frames" -> "Alternating frames, no 3D playback"; "interleaved" -> "Interleaved, no 3D playback"
    else -> null
}

/** Container and stream are two separate statements: when they differ, neither is trusted. */
internal fun mergedStereo(track: MediaTrack, stream: StreamStereo?): MediaTrack = when {
    stream == null -> track
    track.stereo == null -> track.copy(stereo = stream.code, stereoInStream = true, rightEyeFirst = stream.rightEyeFirst)
    track.stereo == stream.code -> track.copy(rightEyeFirst = stream.rightEyeFirst)
    else -> track.copy(stereo = "conflict")
}

/** One line for lists: "4K · HEVC 10-bit · HDR10/PQ · Dolby Atmos 5.1 · 2:20:11 · 18.2 GB". */
internal fun summaryLine(record: MediaInfoRecord): String = when (record.outcome) {
    InspectOutcome.MISSING -> "File not found"
    InspectOutcome.UNREADABLE -> "Header couldn't be read"
    InspectOutcome.NOT_CHECKED, null -> "Not checked"
    else -> listOfNotNull(
        versionResolution(record.video?.width, record.video?.height),
        record.video?.let { v -> listOfNotNull(videoMimeLabel(v.mime), bitDepthOf(v)?.let { "$it-bit" }).joinToString(" ").ifBlank { null } },
        record.video?.let(::rangeLabel),
        record.audio.firstOrNull()?.let { audioMimeLabel(it.mime, it.channels) },
        durationLabel(record.durationMs), record.sizeBytes?.let(::formatFileSize)
    ).joinToString(" · ")
}

internal data class InfoSection(val title: String, val rows: List<Pair<String, String>>)

/** Everything known about the file, grouped for the Studio and the TXT export. Unknown rows are left out. */
internal fun infoSections(record: MediaInfoRecord): List<InfoSection> {
    fun rows(vararg pairs: Pair<String, String?>) = pairs.mapNotNull { (k, v) -> v?.takeIf(String::isNotBlank)?.let { k to it } }
    val out = mutableListOf(InfoSection("File", rows(
        "Name" to record.name, "Size" to record.sizeBytes?.let(::formatFileSize), "Container" to record.container,
        "Duration" to durationLabel(record.durationMs), "Average bitrate" to bitrateLabel(record.averageBitrate)?.let { "$it, calculated" },
        "Chapters" to record.chapters?.let { if (it.isEmpty()) "None" else "${it.size}" },
        "Reader" to when (record.outcome) {
            InspectOutcome.READ -> "Complete"
            InspectOutcome.PARTIAL -> "Partial (Android reader)"
            InspectOutcome.UNREADABLE -> "This device can't read the header"
            InspectOutcome.MISSING -> "File not found"
            InspectOutcome.NOT_CHECKED, null -> "Not checked"
        }
    )))
    record.tracks.orEmpty().filter { it.isVideo }.forEachIndexed { i, t ->
        val codec = parseVideoCodecDetails(t.mime, t.codecs)
        out += InfoSection(if (i == 0) "Video" else "Video ${i + 1}", rows(
            "Codec" to videoMimeLabel(t.mime), "Profile" to listOfNotNull(codec.profileLabel, codec.levelLabel, t.tier?.let { "$it tier" }).joinToString(" "),
            "Codec string" to t.codecs,
            "Frame" to if (t.width != null && t.height != null) "${t.width} × ${t.height}" else null,
            "Coded frame" to if (t.crop != null && t.codedWidth != null) "${t.codedWidth} × ${t.codedHeight}, ${cropLabel(t.crop)} hidden" else null,
            "Frame rate" to frameRateLabel(t.frameRate), "Scan" to t.scan, "Bit depth" to bitDepthOf(t)?.let { "$it-bit" },
            "Colour detail" to t.chroma, "Range" to (rangeLabel(t) ?: t.range), "Colour" to t.colourSpace, "Transfer" to t.transfer,
            "Levels" to t.fullRange?.let { if (it) "Full" else "Limited" },
            "HDR mastering data" to if (t.hdrStatic == true) "Present" else null,
            "Pixel shape" to t.pixelRatio?.takeIf { it > 0f && it != 1f }?.let { String.format(Locale.ROOT, "%.3f", it) },
            "Rotation" to t.rotation?.takeIf { it != 0 }?.let { "$it°" },
            "3D signalling" to stereoLabel(t.stereo)?.let { it + (if (t.stereoInStream == true) ", from the video stream" else "") },
            "Eye order" to t.rightEyeFirst?.let { if (it) "Right eye first" else "Left eye first" }, "Bitrate" to bitrateLabel(t.bitrate?.toLong())
        ))
    }
    record.audio.forEachIndexed { i, t ->
        out += InfoSection("Audio ${i + 1}", rows(
            "Format" to audioMimeLabel(t.mime, t.channels), "Language" to t.language, "Title" to t.label,
            "Sample rate" to t.sampleRate?.let { "${it / 1000.0} kHz".replace(".0 ", " ") }, "Bitrate" to bitrateLabel(t.bitrate?.toLong()),
            "Default" to if (t.default == true) "Yes" else null
        ))
    }
    if (record.text.isNotEmpty()) out += InfoSection("Subtitles", record.text.mapIndexed { i, t ->
        "${i + 1}" to listOfNotNull(t.language, t.label, t.mime?.substringAfterLast('/')?.removePrefix("x-"),
            "forced".takeIf { t.forced == true }).joinToString(" · ").ifBlank { "Unnamed" }
    })
    record.chapters?.takeIf { it.isNotEmpty() }?.let { list ->
        out += InfoSection("Chapters", list.mapIndexed { i, c ->
            (chapterTime(c.startMs)) to (c.title ?: "Chapter ${i + 1}")
        })
    }
    return out.filter { it.rows.isNotEmpty() }
}

internal fun chapterTime(ms: Long?): String = durationLabel(ms) ?: "0:00"

/** "6 rows at the bottom": which edges of the coded frame are cut off. */
internal fun cropLabel(crop: List<Int>): String = listOf("left", "top", "right", "bottom").mapIndexedNotNull { i, side ->
    crop.getOrNull(i)?.takeIf { it > 0 }?.let { "$it ${if (i % 2 == 0) "columns" else "rows"} $side" }
}.joinToString(", ")

/** Where each value of a record comes from, and what the file left unsaid. Written to the JSON export. */
internal enum class Provenance { CONTAINER_OR_CODEC_HEADER, CODEC_SETUP, CODEC_STRING, VIDEO_STREAM, CALCULATED, NOT_STATED }

internal fun provenanceOf(record: MediaInfoRecord): Map<String, Provenance> {
    fun header(v: Any?) = if (v == null) Provenance.NOT_STATED else Provenance.CONTAINER_OR_CODEC_HEADER
    fun setup(v: Any?) = if (v == null) Provenance.NOT_STATED else Provenance.CODEC_SETUP
    val v = record.video
    return linkedMapOf(
        "container" to header(record.container), "durationMs" to header(record.durationMs), "chapters" to header(record.chapters),
        "averageBitrate" to if (record.averageBitrate == null) Provenance.NOT_STATED else Provenance.CALCULATED,
    ).apply {
        if (v == null) return@apply
        putAll(listOf("width" to header(v.width), "height" to header(v.height), "frameRate" to header(v.frameRate), "bitrate" to header(v.bitrate),
            "range" to header(v.range), "colourSpace" to header(v.colourSpace), "transfer" to header(v.transfer), "fullRange" to header(v.fullRange),
            "stereo" to if (v.stereoInStream == true) Provenance.VIDEO_STREAM else header(v.stereo), "chroma" to setup(v.chroma), "scan" to setup(v.scan), "tier" to setup(v.tier), "crop" to setup(v.crop),
            "bitDepth" to when {
                v.bitDepth != null -> Provenance.CONTAINER_OR_CODEC_HEADER
                bitDepthOf(v) != null -> Provenance.CODEC_STRING
                else -> Provenance.NOT_STATED
            }))
    }
}

/** Library-wide counts for the Studio's header. Only files that were actually read are counted. */
internal data class LibraryStats(
    val read: Int, val uhd: Int, val hdr: Int, val dolbyVision: Int, val tenBit: Int,
    val native3d: Int, val surround: Int, val unreadable: Int, val bytes: Long
)

internal fun libraryStats(records: Collection<MediaInfoRecord>): LibraryStats {
    val read = records.filter { it.outcome == InspectOutcome.READ || it.outcome == InspectOutcome.PARTIAL }
    fun count(test: (MediaTrack) -> Boolean) = read.count { r -> r.video?.let(test) == true }
    return LibraryStats(
        read = read.size,
        uhd = count { versionResolution(it.width, it.height) == "4K" },
        hdr = count { it.range?.startsWith("H") == true || it.mime == "video/dolby-vision" },
        dolbyVision = count { it.mime == "video/dolby-vision" },
        tenBit = count { (bitDepthOf(it) ?: 0) >= 10 },
        native3d = count { it.stereo == "sbs" || it.stereo == "tb" },
        surround = read.count { r -> r.audio.any { (it.channels ?: 0) >= 6 } },
        unreadable = records.count { it.outcome == InspectOutcome.UNREADABLE },
        bytes = read.sumOf { it.sizeBytes ?: 0L }
    )
}
