package com.sole.cinevault.picture.visual

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/**
 * Anything that can supply small frames to the shared [PictureFrameAnalyzer].
 *
 * Option B (today): [RetrieverFrameSource], a short background read of a local file.
 * Option A (documented future work): frames read back from the running picture pipeline, for
 * network files and devices where a second decoder is too expensive. It would implement this
 * same interface, so the analysis and classification code stay unchanged.
 */
interface PictureFrameSource {
    /**
     * Frames near [timesMs], each at most [maxWidth] wide (twice that for side-by-side so each
     * eye keeps full detail). [mayContinue] is asked before every frame; returning false stops
     * the read immediately. Fewer frames than requested is normal.
     */
    suspend fun frames(timesMs: List<Long>, maxWidth: Int, layout: PictureFrameLayout,
                       mayContinue: suspend () -> Boolean): List<PictureFrame>
}

/**
 * Reads a handful of key frames with Android's MediaMetadataRetriever, the same tool that makes
 * library thumbnails. It never touches the active player. Local files and SAF documents only.
 */
class RetrieverFrameSource(private val context: Context, private val path: String) : PictureFrameSource {

    override suspend fun frames(
        timesMs: List<Long>, maxWidth: Int, layout: PictureFrameLayout,
        mayContinue: suspend () -> Boolean,
    ): List<PictureFrame> {
        val out = ArrayList<PictureFrame>(timesMs.size)
        val retriever = MediaMetadataRetriever()
        try {
            withContext(Dispatchers.IO) {
                if (path.startsWith("content://")) retriever.setDataSource(context, Uri.parse(path))
                else retriever.setDataSource(File(path).absolutePath)
            }
            val width = if (layout == PictureFrameLayout.SIDE_BY_SIDE) maxWidth * 2 else maxWidth
            for (time in timesMs) {
                coroutineContext.ensureActive()
                if (!mayContinue()) break
                val bitmap = withContext(Dispatchers.IO) { grab(retriever, time * 1000L, width) } ?: continue
                try {
                    val pixels = IntArray(bitmap.width * bitmap.height)
                    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                    out += PictureFrame(bitmap.width, bitmap.height, pixels)
                } finally {
                    bitmap.recycle()
                }
            }
        } catch (_: IllegalArgumentException) {
            // Unreadable source: analysis is simply unavailable.
        } catch (_: RuntimeException) {
            // Retriever failures vary by device; never let them reach playback.
        } finally {
            runCatching { retriever.release() }
        }
        return out
    }

    private fun grab(retriever: MediaMetadataRetriever, timeUs: Long, width: Int): Bitmap? {
        val option = MediaMetadataRetriever.OPTION_CLOSEST_SYNC
        if (Build.VERSION.SDK_INT >= 27) {
            val (w, h) = scaledSize(retriever, width) ?: return null
            return retriever.getScaledFrameAtTime(timeUs, option, w, h)
        }
        val full = retriever.getFrameAtTime(timeUs, option) ?: return null
        val scale = width.toFloat() / full.width
        if (scale >= 1f) return full
        val small = Bitmap.createScaledBitmap(full, width, (full.height * scale).toInt().coerceAtLeast(1), true)
        if (small !== full) full.recycle()
        return small
    }

    private fun scaledSize(retriever: MediaMetadataRetriever, width: Int): Pair<Int, Int>? {
        val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: return null
        val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: return null
        if (w <= 0 || h <= 0) return null
        val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        val (sw, sh) = if (rotation % 180 != 0) h to w else w to h
        val targetW = minOf(width, sw)
        return targetW to (sh.toLong() * targetW / sw).toInt().coerceAtLeast(1)
    }
}
