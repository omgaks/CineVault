package com.sole.cinevault.library

import android.media.MediaExtractor
import android.media.MediaFormat
import com.sole.cinevault.classifyVideoDynamicRange
import com.sole.cinevault.VideoDynamicRange
import java.io.File
import java.io.IOException

/** What the file itself says. Unknown stays null; nothing is guessed from the name. */
internal data class VersionFacts(
    val available: Boolean?,
    val sizeBytes: Long? = null,
    val width: Int? = null,
    val height: Int? = null,
    val videoMime: String? = null,
    /** "HDR10/PQ", "HLG", "Dolby Vision"; null when SDR or unknown. */
    val range: String? = null,
    val audioMime: String? = null,
    val audioChannels: Int? = null
)

/**
 * Header-only read of a local file; call off the main thread. Like the film page's track list it
 * never opens provider or network addresses, so those versions show as "not checked".
 */
internal fun readVersionFacts(path: String): VersionFacts {
    if (!path.startsWith("/") || path.startsWith("//")) return VersionFacts(available = null)
    val file = File(path)
    if (!file.isFile) return VersionFacts(available = false)
    var facts = VersionFacts(available = true, sizeBytes = file.length())
    val extractor = MediaExtractor()
    try {
        file.inputStream().use { extractor.setDataSource(it.fd) }
        for (i in 0 until extractor.trackCount.coerceAtMost(64)) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
            fun int(key: String) = if (format.containsKey(key)) format.getInteger(key).takeIf { it > 0 } else null
            if (mime.startsWith("video/") && facts.videoMime == null) {
                facts = facts.copy(videoMime = mime, width = int(MediaFormat.KEY_WIDTH), height = int(MediaFormat.KEY_HEIGHT),
                    range = when (classifyVideoDynamicRange(int(MediaFormat.KEY_COLOR_TRANSFER))) {
                        VideoDynamicRange.HDR10_OR_PQ -> "HDR10/PQ"
                        VideoDynamicRange.HLG -> "HLG"
                        else -> null
                    })
            } else if (mime.startsWith("audio/") && facts.audioMime == null) {
                facts = facts.copy(audioMime = mime, audioChannels = int(MediaFormat.KEY_CHANNEL_COUNT))
            }
        }
    } catch (_: IOException) {
        // The device can't read this container's header; the file may still play through FFmpeg.
    } catch (_: RuntimeException) {
    } finally {
        extractor.release()
    }
    return facts
}

/** Packed frames are judged per eye, so a 1920x1080 Half SBS file still reads as 1080p. */
internal fun versionResolution(width: Int?, height: Int?): String? {
    if (width == null || height == null || width <= 0 || height <= 0) return null
    return when {
        height >= 4320 || width >= 7680 && height >= 3000 -> "8K"
        height >= 2000 || width in 3200..4400 && height >= 1500 -> "4K"
        height >= 1000 && width in 2400..3199 -> "1440p"
        height >= 780 && width >= 1400 || width in 1800..3999 -> "1080p"
        height >= 540 || width in 1200..1799 -> "720p"
        else -> "${width}×$height"
    }
}

internal fun videoMimeLabel(mime: String?): String? = when (mime) {
    null -> null
    "video/hevc" -> "HEVC"
    "video/avc" -> "H.264"
    "video/mvc" -> "H.264 MVC"
    "video/av01" -> "AV1"
    "video/x-vnd.on2.vp9" -> "VP9"
    "video/mp4v-es" -> "MPEG-4"
    "video/dolby-vision" -> "Dolby Vision"
    else -> mime.substringAfter('/').take(16).uppercase()
}

internal fun audioMimeLabel(mime: String?, channels: Int?): String? {
    val name = when (mime) {
        null -> return null
        "audio/mp4a-latm" -> "AAC"
        "audio/ac3" -> "Dolby Digital"
        "audio/eac3" -> "Dolby Digital Plus"
        "audio/eac3-joc" -> "Dolby Atmos"
        "audio/true-hd" -> "TrueHD"
        "audio/vnd.dts" -> "DTS"
        "audio/vnd.dts.hd" -> "DTS-HD"
        "audio/flac" -> "FLAC"
        "audio/opus" -> "Opus"
        "audio/mpeg" -> "MP3"
        else -> mime.substringAfter('/').take(16).uppercase()
    }
    val layout = when (channels) { null -> null; 1 -> "mono"; 2 -> "2.0"; 6 -> "5.1"; 8 -> "7.1"; else -> "$channels ch" }
    return listOfNotNull(name, layout).joinToString(" ")
}

/** One line per version: picture, codec, range, sound, size, availability. Known facts only. */
internal fun versionSummary(facts: VersionFacts?): List<String> {
    if (facts == null) return emptyList()
    if (facts.available == false) return listOf("File not found")
    return listOfNotNull(
        versionResolution(facts.width, facts.height), videoMimeLabel(facts.videoMime),
        facts.range.takeIf { it != videoMimeLabel(facts.videoMime) },
        audioMimeLabel(facts.audioMime, facts.audioChannels), facts.sizeBytes?.let(::formatFileSize)
    ).ifEmpty { listOf("Linked source, not checked") }
}
