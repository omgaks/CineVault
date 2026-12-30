package com.sole.cinevault.glasses.capture

import android.media.*
import com.sole.cinevault.glasses.GlassesTrace
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.nio.ByteBuffer

/** Source AAC, before Studio and hardware effects. No recording permission or additional decoder. */
internal class MovieSound(private val path: String, private val phase: (String) -> Unit = {}) : AutoCloseable {
    private val revision = checkNotNull(com.sole.cinevault.mediainfo.MediaInspector.revision(path))
    private val input = MediaExtractor()
    private val spans = mutableListOf<Pair<Long, Long>>() // recorded clock -> movie clock, microseconds
    private lateinit var audio: MediaFormat
    private var first = -1L
    private var last = -1L

    fun prepare() {
        phase("audio-open")
        input.setDataSource(path)
        check(revision == com.sole.cinevault.mediainfo.MediaInspector.revision(path))
        val index = (0 until input.trackCount).filter {
            input.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        }.singleOrNull() ?: error("One audio track required")
        audio = input.getTrackFormat(index)
        check(audio.getString(MediaFormat.KEY_MIME) == MediaFormat.MIMETYPE_AUDIO_AAC)
        check(audio.getInteger(MediaFormat.KEY_CHANNEL_COUNT) in 1..2)
        input.selectTrack(index)
    }

    fun frame(elapsedMs: Long, movieMs: Long, resumed: Boolean) {
        if (first < 0) first = elapsedMs
        val time = (elapsedMs - first) * 1000
        val position = movieMs * 1000
        if (spans.isEmpty() || resumed) {
            check(spans.size < 128 && time > last)
            spans.add(time to position)
        }
        val anchor = spans.last()
        check(kotlin.math.abs(position - anchor.second - (time - anchor.first)) <= 120_000)
        last = time
    }

    suspend fun finish(video: File, output: File) {
        phase("duration")
        check(last in 200_000L..180_000_000L)
        val frames = MediaExtractor()
        try {
            phase("video-open")
            frames.setDataSource(video.path)
            val videoIndex = (0 until frames.trackCount).single {
                frames.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
            }
            val format = frames.getTrackFormat(videoIndex)
            frames.selectTrack(videoIndex)
            GlassesTrace.event("avc input bytes=${video.length()} free=${video.usableSpace} tracks=${frames.trackCount} selected=$videoIndex csd=${format.containsKey("csd-0")}/${format.containsKey("csd-1")} firstUs=${frames.sampleTime}")
            check(frames.sampleTime >= 0 && frames.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0)
            val mux = MediaMuxer(output.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            try {
                phase("video-track")
                val v = mux.addTrack(frames.getTrackFormat(videoIndex))
                phase("audio-track")
                val a = mux.addTrack(audio)
                phase("mux-start")
                mux.start()
                val buffer = ByteBuffer.allocateDirect(4 * 1024 * 1024)
                val info = MediaCodec.BufferInfo()
                val job = currentCoroutineContext()
                fun copy(track: MediaExtractor, dst: Int, pts: Long) {
                    job.ensureActive()
                    check(track.sampleFlags and MediaExtractor.SAMPLE_FLAG_ENCRYPTED == 0)
                    check(track.sampleFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME == 0)
                    if (android.os.Build.VERSION.SDK_INT >= 28) {
                        check(track.sampleSize in 1..buffer.capacity().toLong()) {
                            "sample size=${track.sampleSize} cap=${buffer.capacity()} flags=${track.sampleFlags}".also(GlassesTrace::event)
                        }
                    }
                    buffer.clear()
                    val n = track.readSampleData(buffer, 0)
                    check(n in 1..buffer.capacity())
                    info.set(0, n, pts, if (track.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0)
                        MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                    mux.writeSampleData(dst, buffer, info)
                    track.advance()
                }
                phase("video-copy")
                val start = frames.sampleTime
                var videoEnd = -1L
                var videoCount = 0
                while (frames.sampleTime >= 0) {
                    val pts = frames.sampleTime - start
                    check(frames.sampleTrackIndex == videoIndex && pts > videoEnd && pts <= 181_000_000) {
                        "avc invalid n=$videoCount prevUs=$videoEnd ptsUs=$pts flags=${frames.sampleFlags} track=${frames.sampleTrackIndex}".also(GlassesTrace::event)
                    }
                    videoCount++
                    copy(frames, v, pts)
                    videoEnd = pts
                }
                GlassesTrace.event("mux videoUs=$videoEnd clockUs=$last frames=$videoCount spans=${spans.size}")
                phase("clock-match")
                check(kotlin.math.abs(videoEnd - last) <= 120_000)
                phase("audio-copy")
                var previous = -1L
                for ((i, span) in spans.withIndex()) {
                    val end = spans.getOrNull(i + 1)?.first ?: videoEnd + 1
                    input.seekTo(span.second, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                    var skipped = 0
                    while (input.sampleTime >= 0 && input.sampleTime < span.second) {
                        job.ensureActive()
                        check(++skipped <= 4096)
                        input.advance()
                    }
                    while (input.sampleTime >= 0) {
                        val pts = span.first + input.sampleTime - span.second
                        if (pts >= end) break
                        check(pts > previous && pts - previous <= 60_000)
                        copy(input, a, pts)
                        previous = pts
                    }
                }
                GlassesTrace.event("mux audioUs=$previous videoUs=$videoEnd")
                check(previous > 0 && videoEnd - previous <= 60_000)
                check(revision == com.sole.cinevault.mediainfo.MediaInspector.revision(path))
                phase("mux-stop")
                mux.stop()
            } finally { mux.release() }
        } finally { frames.release() }
        // Reopen after finalization, before History or MediaStore can see this file.
        phase("verify-container")
        val result = MediaExtractor()
        try {
            result.setDataSource(output.path)
            check(result.trackCount == 2)
            val types = (0..1).map { idx ->
                val format = result.getTrackFormat(idx)
                result.selectTrack(idx)
                result.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                check(result.sampleTime >= 0 && result.sampleTrackIndex == idx)
                result.unselectTrack(idx)
                format.getString(MediaFormat.KEY_MIME)
            }
            check(MediaFormat.MIMETYPE_VIDEO_AVC in types && MediaFormat.MIMETYPE_AUDIO_AAC in types)
            GlassesTrace.event("mux verified AVC + AAC")
        } finally { result.release() }
    }

    override fun close() = input.release()
}
