package com.sole.cinevault.mediainfo

import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import com.google.gson.GsonBuilder
import com.sole.cinevault.library.versionResolution
import com.sole.cinevault.library.videoMimeLabel
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal const val MEDIA_INFO_FOLDER = "Download/CineVault/MediaInfo/"

internal enum class MediaInfoFormat(val extension: String, val mime: String) {
    TXT("txt", "text/plain"), JSON("json", "application/json"), CSV("csv", "text/csv")
}

/** One exported row. File names and film titles only: no folders, addresses or profile data. */
internal data class ExportEntry(val title: String, val record: MediaInfoRecord,
    val resolved: Map<String, String> = emptyMap())

private val intelligenceKeys = listOf("Revision fingerprint", "Inspected ms", "TMDB id", "Style", "Confidence",
    "Evidence", "Conflict", "Stereo assessment", "Confirmed packing", "Eye pixels", "Reconstruction", "Transfer evidence")

internal fun resolveExport(row: com.sole.cinevault.VideoWithMetadata, r: MediaInfoRecord,
                           choice: com.sole.cinevault.glasses.stereo.PackingChoice?): ExportEntry {
    val snapshot = com.sole.cinevault.picture.contentSnapshot(row.video.path, row.video.name, row, r, choice)
    val v = r.video
    val w = v?.width ?: 0
    val h = v?.height ?: 0
    val eye = when {
        w <= 0 || h <= 0 -> null
        choice?.mode == com.sole.cinevault.glasses.stereo.StereoPlaybackMode.SIDE_BY_SIDE && w % 2 == 0 -> "${w / 2}×$h"
        choice?.mode == com.sole.cinevault.glasses.stereo.StereoPlaybackMode.TOP_BOTTOM && h % 2 == 0 -> "$w×${h / 2}"
        else -> null
    }
    val fingerprint = r.localRevision?.let { rev ->
        java.security.MessageDigest.getInstance("SHA-256").digest(rev.toByteArray()).joinToString("") { "%02x".format(it) }
    }
    val style = snapshot.editorial
    val values = listOf(fingerprint, r.inspectedAt, row.tmdbId?.takeIf { it > 0 }, style.content.name,
        style.confidence.name, "${style.source.name} · ${style.reason}", style.conflict,
        snapshot.layout?.status, choice?.label, eye,
        if (choice == com.sole.cinevault.glasses.stereo.PackingChoice.HALF_SBS)
            "Requires live SDR, protection and GPU checks" else "Requires confirmed Half SBS",
        v?.transfer)
    return ExportEntry(row.title, r, intelligenceKeys.zip(values.map { it?.toString() ?: "Unknown" }).toMap())
}

internal fun mediaInfoFileName(format: MediaInfoFormat, atMillis: Long): String =
    "CineVault_MediaInfo_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date(atMillis)) + "." + format.extension

internal fun renderMediaInfo(format: MediaInfoFormat, entries: List<ExportEntry>): String = when (format) {
    MediaInfoFormat.TXT -> entries.joinToString("\n\n") { e ->
        e.title + "\n" + infoSections(e.record).joinToString("\n") { s ->
            "  ${s.title}\n" + s.rows.joinToString("\n") { (k, v) -> "    $k: $v" }
        } + e.resolved.entries.joinToString("") { "\n    ${it.key}: ${it.value}" }
    } + "\n"
    MediaInfoFormat.JSON -> GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()
        .toJson(mapOf("format" to "cinevault-media-info", "version" to MediaInfoRecord.VERSION,
            "files" to entries.map { mapOf("title" to it.title, "record" to it.record.copy(localRevision = null, styleMemo = null), "provenance" to provenanceOf(it.record), "resolved" to it.resolved) }))
    MediaInfoFormat.CSV -> (listOf(CSV_HEADER) + entries.map(::csvRow)).joinToString("\r\n") { row -> row.joinToString(",", transform = ::csvCell) } + "\r\n"
}

private val CSV_HEADER = listOf("Title", "File", "Status", "Size (bytes)", "Duration (s)", "Container", "Resolution", "Width", "Height",
    "Video codec", "Bit depth", "Range", "Frame rate", "3D signalling", "Average bitrate (bps)", "Audio", "Subtitles",
    "Colour detail", "Scan", "Transfer", "Levels", "Chapters") + intelligenceKeys

private fun csvRow(e: ExportEntry): List<String> {
    val r = e.record; val v = r.video
    return listOf(e.title, r.name, r.outcome?.name, r.sizeBytes, r.durationMs?.let { it / 1000 }, r.container,
        versionResolution(v?.width, v?.height), v?.width, v?.height, videoMimeLabel(v?.mime), v?.let(::bitDepthOf),
        v?.let { rangeLabel(it) ?: it.range }, frameRateLabel(v?.frameRate)?.removeSuffix(" fps"), stereoLabel(v?.stereo), r.averageBitrate,
        r.audio.joinToString(" | ") { t -> listOfNotNull(com.sole.cinevault.library.audioMimeLabel(t.mime, t.channels), t.language).joinToString(" ") },
        r.text.joinToString(" | ") { it.language ?: "unknown" },
        v?.chroma, v?.scan, v?.transfer, v?.fullRange?.let { if (it) "Full" else "Limited" }, r.chapters?.size
    ).map { it?.toString().orEmpty() } + intelligenceKeys.map { e.resolved[it] ?: "Unknown" }
}

/**
 * RFC 4180 quoting. A cell that a spreadsheet would run as a formula (a file can be named
 * "=HYPERLINK(…)") gets a leading apostrophe so it opens as plain text.
 */
internal fun csvCell(value: String): String {
    val safe = if (value.firstOrNull() in setOf('=', '+', '-', '@', '\t', '\r')) "'$value" else value
    return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
}

/** New file in Downloads/CineVault/MediaInfo through MediaStore; hidden until complete, no permission. */
@RequiresApi(29)
internal fun saveMediaInfo(context: Context, format: MediaInfoFormat, entries: List<ExportEntry>, atMillis: Long, allowed: () -> Boolean): String {
    if (!allowed()) throw IOException("Visibility changed")
    val name = mediaInfoFileName(format, atMillis)
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, name)
        put(MediaStore.MediaColumns.MIME_TYPE, format.mime)
        put(MediaStore.MediaColumns.RELATIVE_PATH, MEDIA_INFO_FOLDER)
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }
    val resolver = context.contentResolver
    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: throw IOException("Downloads unavailable")
    var done = false
    try {
        resolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { out ->
            // Excel reads a CSV as UTF-8 only with this mark; titles often carry accents.
            if (format == MediaInfoFormat.CSV) out.write("\uFEFF")
            out.write(renderMediaInfo(format, entries))
        } ?: throw IOException("Downloads unavailable")
        if (!allowed()) throw IOException("Visibility changed")
        values.clear()
        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
        done = resolver.update(uri, values, null, null) == 1 && allowed()
        if (!done) throw IOException("Downloads unavailable")
        return name
    } finally {
        if (!done) resolver.delete(uri, null, null)
    }
}
