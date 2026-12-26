package com.sole.cinevault.picture.visual

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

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
     * eye keeps full detail). [mayContinue] is asked before the decoder opens and before every
     * frame; false stops at once. Fewer frames than requested is normal. Cancellation of the
     * caller propagates; it is never swallowed.
     */
    suspend fun frames(timesMs: List<Long>, maxWidth: Int, layout: PictureFrameLayout,
                       mayContinue: suspend () -> Boolean): List<PictureFrame>
}

/**
 * One low-priority background thread for every native frame-extraction call in the app.
 * Serialising them bounds the work (never two decoders for analysis), and it guarantees that a
 * decoder's release() runs after any native call still in progress on it.
 */
internal object PictureVisualWorker {
    private val dispatcher = Executors.newSingleThreadExecutor { task ->
        Thread(task, "cinevault-picture-visual").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY
        }
    }.asCoroutineDispatcher()

    /** Not tied to any caller: a stuck native call may finish after its caller has gone. */
    val scope = CoroutineScope(SupervisorJob() + dispatcher)

    /** A native call that has not answered by then is abandoned (it keeps the thread until done). */
    const val NATIVE_CALL_TIMEOUT_MS = 4_000L

    /** Native jobs submitted and not yet finished (or removed by cancellation). */
    val outstanding = AtomicInteger(0)

    /** True while an earlier native call (possibly a stuck one) still occupies the worker. */
    val busy: Boolean get() = outstanding.get() > 0
}

/**
 * Reads a handful of key frames with Android's MediaMetadataRetriever, the same tool that makes
 * library thumbnails. It never touches the active player. Local files and SAF documents only.
 * Every native call, pixel copy and the final release run on [PictureVisualWorker], never the UI.
 */
class RetrieverFrameSource(private val context: Context, private val path: String) : PictureFrameSource {

    override suspend fun frames(
        timesMs: List<Long>, maxWidth: Int, layout: PictureFrameLayout,
        mayContinue: suspend () -> Boolean,
    ): List<PictureFrame> {
        // Revalidate before a decoder exists at all, and never open a new decoder while an
        // earlier (possibly stuck) native call still occupies the worker: no work piles up behind it.
        if (!mayContinue() || PictureVisualWorker.busy) return emptyList()
        val retriever = MediaMetadataRetriever()
        val abandoned = AtomicBoolean(false)
        val out = ArrayList<PictureFrame>(timesMs.size)
        try {
            native(abandoned) { open(retriever); true } ?: return emptyList()
            val width = if (layout == PictureFrameLayout.SIDE_BY_SIDE) maxWidth * 2 else maxWidth
            for (time in timesMs) {
                currentCoroutineContext().ensureActive()
                if (!mayContinue()) break
                val frame = native(abandoned) { grab(retriever, time * 1000L, width) }
                if (frame != null) out += frame else if (abandoned.get()) break
            }
        } finally {
            // Queued behind any native call still running on this retriever.
            PictureVisualWorker.scope.launch { runCatching { retriever.release() } }
        }
        return out
    }

    /**
     * Runs [block] on the worker. Null on failure or timeout. On timeout the retriever is marked
     * abandoned so no further call is queued on it. Caller cancellation propagates from await().
     */
    private suspend fun <T> native(abandoned: AtomicBoolean, block: () -> T?): T? = runBoundedNative(
        PictureVisualWorker.scope, PictureVisualWorker.NATIVE_CALL_TIMEOUT_MS, abandoned,
        PictureVisualWorker.outstanding, block)

    private fun open(retriever: MediaMetadataRetriever) {
        if (path.startsWith("content://")) retriever.setDataSource(context, Uri.parse(path))
        else retriever.setDataSource(File(path).absolutePath)
    }

    /** Decodes, scales and copies pixels on the worker; the bitmap never leaves this thread. */
    private fun grab(retriever: MediaMetadataRetriever, timeUs: Long, width: Int): PictureFrame? {
        val bitmap = decode(retriever, timeUs, width) ?: return null
        return try {
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            PictureFrame(bitmap.width, bitmap.height, pixels)
        } finally {
            bitmap.recycle()
        }
    }

    private fun decode(retriever: MediaMetadataRetriever, timeUs: Long, width: Int): Bitmap? {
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

/**
 * Runs a blocking native [block] on [scope]'s thread and waits at most [timeoutMs]. Null on
 * failure or timeout. Guarantees that no stale work accumulates on a blocked worker:
 * - nothing is submitted while [outstanding] shows earlier work still on the worker;
 * - a timed-out call marks the resource [abandoned], so nothing more is queued for it and a
 *   still-queued call becomes a no-op;
 * - if the caller is cancelled, its job is cancelled too: a queued job never runs its body (it
 *   completes once the worker reaches it, keeping new work refused until then) and the resource
 *   is abandoned; the cancellation is rethrown, never swallowed.
 * A call already running native code keeps its thread until it returns (it cannot be interrupted).
 */
internal suspend fun <T> runBoundedNative(
    scope: CoroutineScope, timeoutMs: Long, abandoned: AtomicBoolean, outstanding: AtomicInteger,
    block: () -> T?,
): T? {
    if (abandoned.get()) return null
    if (outstanding.get() > 0) {
        abandoned.set(true)
        return null
    }
    outstanding.incrementAndGet()
    val job = scope.async {
        if (abandoned.get()) null
        else try { block() } catch (_: RuntimeException) { null } // native/decoder failure only
    }
    job.invokeOnCompletion { outstanding.decrementAndGet() }
    try {
        val result = withTimeoutOrNull(timeoutMs) { job.await() }
        if (result == null && !job.isCompleted) abandoned.set(true)
        return result
    } catch (cancelled: CancellationException) {
        abandoned.set(true)
        job.cancel()
        throw cancelled
    }
}
