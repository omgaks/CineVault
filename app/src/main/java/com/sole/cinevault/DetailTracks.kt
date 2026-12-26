package com.sole.cinevault

import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.io.IOException

internal fun detailLocation(path: String): String = when {
    path.startsWith("//") -> "Network source"
    path.startsWith("/") -> path
    path.startsWith("content:", true) -> "Document provider"
    else -> "Linked source"
}

internal fun detailExtension(name: String): String? =
    name.substringBefore('?').substringBefore('#').substringAfterLast('.', "")
        .takeIf { it.matches(Regex("[a-zA-Z0-9]{1,8}")) }?.uppercase()

// Probe only an opened local file descriptor. Never resolve provider or network URLs on this screen.
internal fun detailTracks(path: String): List<String> {
    if (!path.startsWith("/") || path.startsWith("//")) return emptyList()
    val file = File(path)
    val extractor = MediaExtractor()
    try {
        if (!file.isFile) return emptyList()
        file.inputStream().use { extractor.setDataSource(it.fd) }
        return (0 until extractor.trackCount.coerceAtMost(64)).mapNotNull { i ->
            val f = extractor.getTrackFormat(i)
            val mime = f.getString(MediaFormat.KEY_MIME) ?: return@mapNotNull null
            val language = f.getString(MediaFormat.KEY_LANGUAGE)?.takeIf {
                it.matches(Regex("[a-zA-Z-]{2,16}")) && it != "und"
            }
            val label = when {
                mime.startsWith("video/") -> {
                    val w = f.optionalInt(MediaFormat.KEY_WIDTH)
                    val h = f.optionalInt(MediaFormat.KEY_HEIGHT)
                    val transfer = when (f.optionalInt(MediaFormat.KEY_COLOR_TRANSFER)) {
                        MediaFormat.COLOR_TRANSFER_ST2084 -> " · PQ"
                        MediaFormat.COLOR_TRANSFER_HLG -> " · HLG"
                        else -> ""
                    }
                    "Video" + (if (w > 0 && h > 0) " $w × $h" else "") + transfer
                }
                mime.startsWith("audio/") -> "Audio"
                mime.startsWith("text/") || mime in setOf("application/x-subrip", "application/ttml+xml") -> "Subtitles"
                else -> return@mapNotNull null
            }
            listOfNotNull(label, mime.substringAfter('/').take(32), language).joinToString(" · ")
        }
    } catch (_: IOException) {
        return emptyList()
    } catch (_: RuntimeException) {
        // Device extractors may reject an otherwise playable FFmpeg source.
        return emptyList()
    } finally {
        extractor.release()
    }
}

private fun MediaFormat.optionalInt(key: String) = if (containsKey(key)) getInteger(key) else 0
