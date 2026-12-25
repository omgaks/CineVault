package com.sole.cinevault.mediainfo

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.source.TrackGroupArray
import androidx.media3.inspector.MetadataRetriever
import com.sole.cinevault.VideoDynamicRange
import com.sole.cinevault.classifyVideoDynamicRange
import com.sole.cinevault.library.readVersionFacts
import java.io.File
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * B12-17: reads a local file's headers with Media3's inspector: the same extractors the player
 * uses, no decoder, no player and no network. Call off the main thread. Network and provider
 * addresses are never opened here, so those files stay "not checked".
 */
internal object MediaInspector {
    private const val TIMEOUT_S = 20L

    @OptIn(UnstableApi::class)
    fun inspect(context: Context, path: String, now: Long = System.currentTimeMillis()): MediaInfoRecord {
        val name = path.substringAfterLast('/')
        if (!path.startsWith("/") || path.startsWith("//")) return MediaInfoRecord(name, inspectedAt = now)
        val file = File(path)
        if (!file.isFile) return MediaInfoRecord(name, inspectedAt = now, outcome = InspectOutcome.MISSING)
        val base = MediaInfoRecord(name, file.length(), file.lastModified(), now, InspectOutcome.UNREADABLE)
        val read: Pair<TrackGroupArray, Long>? = try {
            MetadataRetriever.Builder(context, MediaItem.fromUri(Uri.fromFile(file))).build().use { retriever ->
                retriever.retrieveTrackGroups().get(TIMEOUT_S, TimeUnit.SECONDS) to
                    retriever.retrieveDurationUs().get(TIMEOUT_S, TimeUnit.SECONDS)
            }
        } catch (_: ExecutionException) {
            null // Unsupported or damaged container; try Android's own reader below.
        } catch (_: TimeoutException) {
            null
        } catch (_: RuntimeException) {
            null
        }
        val found = read?.first
        val durationUs = read?.second ?: C.TIME_UNSET
        val tracks = if (found == null) emptyList() else (0 until found.length).flatMap { g ->
            (0 until found[g].length).mapNotNull { track(found[g].getFormat(it)) }
        }
        if (tracks.isNotEmpty()) return base.copy(
            outcome = InspectOutcome.READ, tracks = tracks,
            container = containerLabel(found?.takeIf { it.length > 0 }?.get(0)?.getFormat(0)?.containerMimeType, name),
            durationMs = durationUs.takeIf { it != C.TIME_UNSET && it > 0 }?.let { it / 1000 }
        )
        val basic = readVersionFacts(path)
        if (basic.videoMime == null && basic.audioMime == null) return base
        return base.copy(outcome = InspectOutcome.PARTIAL, container = containerLabel(null, name), tracks = listOfNotNull(
            basic.videoMime?.let { MediaTrack(MediaTrack.VIDEO, it, width = basic.width, height = basic.height, range = basic.range) },
            basic.audioMime?.let { MediaTrack(MediaTrack.AUDIO, it, channels = basic.audioChannels) }
        ))
    }

    @OptIn(UnstableApi::class)
    private fun track(f: Format): MediaTrack? {
        val kind = when (MimeTypes.getTrackType(f.sampleMimeType)) {
            C.TRACK_TYPE_VIDEO -> MediaTrack.VIDEO
            C.TRACK_TYPE_AUDIO -> MediaTrack.AUDIO
            C.TRACK_TYPE_TEXT -> MediaTrack.TEXT
            else -> return null
        }
        fun known(value: Int) = value.takeIf { it > 0 }
        val common = MediaTrack(kind, mimeOf(f), f.codecs, f.language, f.label, known(f.averageBitrate) ?: known(f.bitrate) ?: known(f.peakBitrate),
            default = (f.selectionFlags and C.SELECTION_FLAG_DEFAULT) != 0, forced = (f.selectionFlags and C.SELECTION_FLAG_FORCED) != 0)
        return when (kind) {
            MediaTrack.VIDEO -> common.copy(
                width = known(f.width), height = known(f.height), frameRate = f.frameRate.takeIf { it > 0f },
                pixelRatio = f.pixelWidthHeightRatio.takeIf { it > 0f }, rotation = f.rotationDegrees,
                range = when (classifyVideoDynamicRange(f.colorInfo?.colorTransfer)) {
                    VideoDynamicRange.SDR -> "SDR"
                    VideoDynamicRange.HDR10_OR_PQ -> "HDR10/PQ"
                    VideoDynamicRange.HLG -> "HLG"
                    VideoDynamicRange.UNKNOWN -> null
                },
                colourSpace = when (f.colorInfo?.colorSpace) {
                    C.COLOR_SPACE_BT601 -> "BT.601"
                    C.COLOR_SPACE_BT709 -> "BT.709"
                    C.COLOR_SPACE_BT2020 -> "BT.2020"
                    else -> null
                },
                bitDepth = f.colorInfo?.lumaBitdepth?.let(::known), hdrStatic = f.colorInfo?.hdrStaticInfo != null,
                stereo = when (f.stereoMode) {
                    C.STEREO_MODE_LEFT_RIGHT -> "sbs"
                    C.STEREO_MODE_TOP_BOTTOM -> "tb"
                    C.STEREO_MODE_MONO -> "mono"
                    else -> null
                }
            )
            MediaTrack.AUDIO -> common.copy(channels = known(f.channelCount), sampleRate = known(f.sampleRate))
            // Matroska subtitles are wrapped for Media3; the codecs field keeps the original type.
            else -> common
        }
    }

    @OptIn(UnstableApi::class)
    private fun mimeOf(f: Format): String? =
        if (f.sampleMimeType == MimeTypes.APPLICATION_MEDIA3_CUES) f.codecs ?: f.sampleMimeType else f.sampleMimeType
}

internal fun containerLabel(mime: String?, name: String): String? = when (mime) {
    "video/x-matroska" -> "Matroska"
    "video/mp4", "audio/mp4" -> "MP4"
    "video/webm" -> "WebM"
    "video/mp2t" -> "MPEG-TS"
    "video/avi", "video/x-msvideo" -> "AVI"
    else -> when (name.substringAfterLast('.', "").lowercase()) {
        "mkv" -> "Matroska"; "mp4", "m4v" -> "MP4"; "mov" -> "QuickTime"; "webm" -> "WebM"
        "ts", "m2ts", "mts" -> "MPEG-TS"; "avi" -> "AVI"; else -> null
    }
}
