package com.sole.cinevault.casting

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.SystemClock
import androidx.annotation.RequiresApi
import java.io.File
import java.nio.ByteBuffer
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex

internal enum class TransferPlan { DIRECT, COPY_TO_MP4, UNSUPPORTED }

internal const val MAX_COPY_BYTES = 128L * 1024 * 1024

/** Receiver must report support for the complete codec combination, not just a container. */
internal fun transferPlan(
    authorized: Boolean, isProtected: Boolean, directSupported: Boolean,
    receiverSupportsAvcAacMp4: Boolean, tracks: List<String>, sourceBytes: Long,
): TransferPlan = when {
    !authorized || isProtected -> TransferPlan.UNSUPPORTED
    directSupported -> TransferPlan.DIRECT
    receiverSupportsAvcAacMp4 && tracks.sorted() == listOf("audio/mp4a-latm", "video/avc") &&
        sourceBytes in 1..MAX_COPY_BYTES -> TransferPlan.COPY_TO_MP4
    else -> TransferPlan.UNSUPPORTED
}

// Change only after Android container, timestamp, sync and interruption tests pass.
internal const val VERIFIED_RECEIVER_COPY = false

internal fun TransferPlan.enabledForPlayback(): TransferPlan =
    if (this == TransferPlan.COPY_TO_MP4 && !VERIFIED_RECEIVER_COPY) TransferPlan.UNSUPPORTED else this

private val copySlot = Mutex()

/** Only for an explicitly requested fallback. The consumer owns no file after it returns. */
@RequiresApi(28)
internal suspend fun <T> withReceiverMp4(
    cacheDir: File, source: File, plan: TransferPlan, authorized: () -> Boolean,
    consume: suspend (File) -> T,
): T = withContext(Dispatchers.IO) {
    require(plan == TransferPlan.COPY_TO_MP4 && authorized())
    check(copySlot.tryLock())
    try {
        val length = source.length()
        require(length in 1..MAX_COPY_BYTES && cacheDir.usableSpace > length + 64L * 1024 * 1024)
        val scratch = File(cacheDir, "receiver-copy")
        check(scratch.isDirectory || scratch.mkdir())
        scratch.listFiles()?.filter { it.name.startsWith("receiver-") && it.extension == "mp4" }
            ?.forEach { check(it.delete()) }
        val target = File.createTempFile("receiver-", ".mp4", scratch)
        try {
            copySamples(source, target, authorized)
            ensureActive()
            check(authorized() && target.length() in 1..MAX_COPY_BYTES)
            consume(target)
        } finally {
            if (!target.delete() && target.exists()) target.outputStream().use { }
        }
    } finally {
        copySlot.unlock()
    }
}

@RequiresApi(28)
private suspend fun copySamples(source: File, target: File, authorized: () -> Boolean) {
    val extractor = MediaExtractor()
    val start = SystemClock.elapsedRealtime()
    try {
        extractor.setDataSource(source.absolutePath)
        require(extractor.drmInitData == null && extractor.trackCount == 2)
        val formats = List(2) { extractor.getTrackFormat(it) }
        val types = formats.map { it.getString(MediaFormat.KEY_MIME).orEmpty() }
        require(types.sorted() == listOf("audio/mp4a-latm", "video/avc"))
        val video = formats[types.indexOf("video/avc")]
        require(!video.containsKey(MediaFormat.KEY_HDR_STATIC_INFO))
        require(!video.containsKey(MediaFormat.KEY_COLOR_TRANSFER) ||
            video.getInteger(MediaFormat.KEY_COLOR_TRANSFER) == MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
        val mux = MediaMuxer(target.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            if (video.containsKey(MediaFormat.KEY_ROTATION)) mux.setOrientationHint(video.getInteger(MediaFormat.KEY_ROTATION))
            val indices = formats.mapIndexed { index, format ->
                extractor.selectTrack(index)
                mux.addTrack(format)
            }
            mux.start()
            val buffer = ByteBuffer.allocateDirect(4 * 1024 * 1024)
            val info = MediaCodec.BufferInfo()
            val last = longArrayOf(-1, -1)
            var bytes = 0L
            var samples = 0
            while (extractor.sampleTrackIndex >= 0) {
                currentCoroutineContext().ensureActive()
                check(SystemClock.elapsedRealtime() - start < 30_000L && ++samples <= 500_000)
                if (samples % 64 == 1) {
                    check(authorized())
                    check(target.parentFile!!.usableSpace > 32L * 1024 * 1024)
                }
                val index = extractor.sampleTrackIndex
                val pts = extractor.sampleTime
                val flags = extractor.sampleFlags
                require(flags == 0 || flags == MediaExtractor.SAMPLE_FLAG_SYNC)
                require(pts > last[index] && extractor.sampleSize in 1..buffer.capacity().toLong())
                last[index] = pts
                buffer.clear()
                val size = extractor.readSampleData(buffer, 0)
                check(size.toLong() == extractor.sampleSize)
                bytes += size
                check(bytes <= MAX_COPY_BYTES)
                info.set(0, size, pts, if (flags == 0) 0 else MediaCodec.BUFFER_FLAG_KEY_FRAME)
                mux.writeSampleData(indices[index], buffer, info)
                if (!extractor.advance()) break
            }
            check(last.all { it >= 0 })
            mux.stop()
        } finally { mux.release() }
    } finally { extractor.release() }
}
