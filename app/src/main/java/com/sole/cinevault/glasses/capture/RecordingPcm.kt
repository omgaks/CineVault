package com.sole.cinevault.glasses.capture

import android.media.*
import androidx.media3.exoplayer.audio.AudioOutput
import androidx.media3.exoplayer.audio.ForwardingAudioOutput
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Single playback writer, capture worker reader. Never wait on disk, a lock or the encoder on playback. */
internal class RecordingPcm(val rate: Int, val channels: Int) {
    private val stride = channels * 2
    private val capacity = rate * 2
    private val bytes = ByteArray(capacity * stride)
    private val mix = com.sole.cinevault.audiofx.stereoDownmixMatrix(channels)
    @Volatile private var reserved = 0L
    @Volatile private var committed = 0L
    @Volatile var first = Long.MAX_VALUE
        private set
    @Volatile var valid = true

    fun accept(buffer: ByteBuffer, start: Long) {
        val frames = buffer.remaining() / stride
        if (frames > capacity || buffer.remaining() % stride != 0 ||
            (first != Long.MAX_VALUE && start != committed)) {
            valid = false
            return
        }
        reserved = start + frames
        val offset = (start % capacity).toInt() * stride
        val size = minOf(buffer.remaining(), bytes.size - offset)
        buffer.get(bytes, offset, size)
        if (buffer.hasRemaining()) buffer.get(bytes, 0, buffer.remaining())
        committed = start + frames
        if (first == Long.MAX_VALUE) first = start
    }

    fun stereo(start: Long, count: Int): ByteBuffer {
        check(valid && start >= first && start + count <= committed && count in 1..capacity)
        val input = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val output = ByteBuffer.allocate(count * 4).order(ByteOrder.LITTLE_ENDIAN)
        input.position((start % capacity).toInt() * stride)
        repeat(count) {
            if (!input.hasRemaining()) input.rewind()
            if (channels <= 2) {
                val left = input.short
                output.putShort(left).putShort(if (channels == 2) input.short else left)
            } else {
                val matrix = checkNotNull(mix)
                var l = 0f
                var r = 0f
                repeat(channels) { c ->
                    val sample = input.short.toFloat()
                    l += matrix[c * 2] * sample
                    r += matrix[c * 2 + 1] * sample
                }
                output.putShort(l.toInt().coerceIn(-32768, 32767).toShort())
                output.putShort(r.toInt().coerceIn(-32768, 32767).toShort())
            }
        }
        check(valid && reserved - start <= capacity)
        output.flip()
        return output
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal class RecordingOutput(output: AudioOutput, val track: AudioTrack) : ForwardingAudioOutput(output) {
    @Volatile var recording: RecordingPcm? = null
    private var frames = 0L
    private val stride = track.channelCount.coerceAtLeast(1) * 2

    override fun write(buffer: ByteBuffer, encodedAccessUnitCount: Int, presentationTimeUs: Long): Boolean {
        val start = buffer.position()
        val done = super.write(buffer, encodedAccessUnitCount, presentationTimeUs)
        val end = buffer.position()
        if (end > start) {
            recording?.let { it.accept(buffer.duplicate().apply { limit(end); position(start) }, frames) }
            frames += (end - start) / stride
        }
        return done
    }

    override fun flush() {
        recording?.valid = false
        frames = 0
        super.flush()
    }
    override fun release() {
        recording?.valid = false
        super.release()
    }
}

/** Encode on the capture worker. Keep the private sidecar until the existing mux checks pass. */
internal class CaptureAac(private val file: File, private val rate: Int) : AutoCloseable {
    private var codec: MediaCodec? = null
    private var mux: MediaMuxer? = null
    private var track = -1
    private var submitted = 0L
    private val info = MediaCodec.BufferInfo()

    fun start() {
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, rate, 2).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 160000)
        }
        mux = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        codec = encoder
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        encoder.start()
    }

    suspend fun feed(samples: ByteBuffer?, phase: ((String) -> Unit)? = null) {
        val encoder = checkNotNull(codec)
        val writer = checkNotNull(mux)
        var eos = false
        val limit = android.os.SystemClock.elapsedRealtime() + 3000
        while (true) {
            currentCoroutineContext().ensureActive()
            phase?.invoke("aac-deadline")
            check(android.os.SystemClock.elapsedRealtime() <= limit)
            if (!eos && samples?.hasRemaining() != false) {
                phase?.invoke("aac-input")
                val index = encoder.dequeueInputBuffer(5000)
                if (index >= 0) {
                    val pts = submitted * 1000000 / rate
                    if (samples == null) {
                        phase?.invoke("aac-signal-eos")
                        encoder.queueInputBuffer(index, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        eos = true
                    } else {
                        val dst = checkNotNull(encoder.getInputBuffer(index))
                        val n = minOf(dst.remaining(), samples.remaining()) / 4 * 4
                        check(n > 0)
                        dst.put(samples.duplicate().apply { limit(samples.position() + n) })
                        samples.position(samples.position() + n)
                        encoder.queueInputBuffer(index, 0, n, pts, 0)
                        submitted += n / 4
                    }
                }
            }
            phase?.invoke("aac-drain")
            when (val index = encoder.dequeueOutputBuffer(info, if (eos) 5000L else 0L)) {
                MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    phase?.invoke("aac-add-track")
                    track = writer.addTrack(encoder.outputFormat)
                    phase?.invoke("aac-start")
                    writer.start()
                }
                MediaCodec.INFO_TRY_AGAIN_LATER -> if (samples?.hasRemaining() == false) return
                else -> if (index >= 0) {
                    try {
                        if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                            phase?.invoke("aac-sample")
                            writer.writeSampleData(track, checkNotNull(encoder.getOutputBuffer(index)), info)
                        }
                    } finally { encoder.releaseOutputBuffer(index, false) }
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        check(eos)
                        phase?.invoke("aac-stop")
                        writer.stop()
                        return
                    }
                }
            }
        }
    }

    override fun close() {
        val c = codec
        val m = mux
        codec = null
        mux = null
        try { c?.release() } finally { m?.release() }
    }
}

internal class ProcessedSound(private val output: RecordingOutput, private val file: File) : AutoCloseable {
    private val track = output.track
    private val pcm = RecordingPcm(track.sampleRate, track.channelCount)
    private val encoder = CaptureAac(file, pcm.rate)
    private var firstMs = -1L
    private var lastMs = 0L
    private var next = 0L
    private var anchor = 0L
    private fun head() = track.playbackHeadPosition.toLong() and 0xffffffffL

    fun start() {
        encoder.start()
        check(output.recording == null)
        output.recording = pcm
    }

    fun ready() = pcm.valid && head() >= pcm.first

    suspend fun frame(ms: Long, movieMs: Long, resume: Boolean) {
        check(pcm.valid)
        val now = head()
        if (firstMs < 0) firstMs = ms
        val elapsed = ms - firstMs
        if (resume || next == 0L) {
            next = now
            anchor = movieMs - elapsed
            check(elapsed == lastMs)
        }
        check(kotlin.math.abs(movieMs - elapsed - anchor) <= 120)
        val frames = ((elapsed * pcm.rate / 1000) - (lastMs * pcm.rate / 1000)).toInt()
        check(kotlin.math.abs(now - next - frames) <= pcm.rate / 10)
        if (frames > 0) encoder.feed(pcm.stereo(next, frames))
        next += frames
        lastMs = elapsed
    }

    suspend fun finish(video: File, dest: File, phase: (String) -> Unit = {}) {
        phase("pcm-detach")
        check(pcm.valid)
        output.recording = null
        phase("aac-eos")
        encoder.feed(null, phase)
        phase("aac-release")
        encoder.close()
        phase("aac-reopen")
        MovieSound(file.path, phase).use {
            it.prepare()
            it.frame(0, 0, true)
            it.frame(lastMs, lastMs, false)
            it.finish(video, dest)
        }
    }

    override fun close() {
        if (output.recording === pcm) output.recording = null
        try { encoder.close() } finally { file.delete() }
    }
}
