package com.sole.cinevault.glasses.capture

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.os.SystemClock
import android.view.Surface
import com.sole.cinevault.glasses.GlassesTrace
import java.io.File

/** Match every encoded access unit to its acquisition. No sorting, clamping or invented frames. */
internal class CapturePts {
    private val queue = java.util.ArrayDeque<Long>()
    var submitted = 0
        private set
    var written = 0
        private set
    var lastInput = -1L
        private set
    var lastOutput = -1L
        private set

    fun submit(us: Long) {
        check(us in 0L..180_000_000L && us > lastInput && queue.size < 64)
        queue.addLast(us)
        submitted++
        lastInput = us
    }

    fun accept(us: Long) {
        check(queue.peekFirst() == us && us > lastOutput)
        queue.removeFirst()
        written++
        lastOutput = us
    }

    fun complete() = submitted > 0 && queue.isEmpty() && written == submitted
}

/** Single worker, input surface and synchronous drain. Baseline AVC has no re-ordered B frames. */
internal class CaptureVideo : AutoCloseable {
    private var codec: MediaCodec? = null
    private var mux: MediaMuxer? = null
    private var track = -1
    private val info = MediaCodec.BufferInfo()
    private val timeline = CapturePts()
    private var eos = false

    fun open(file: File, size: FrameSize, requireHardware: Boolean): Surface {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, size.width, size.height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, (size.width * size.height * 5).coerceIn(2_000_000, 16_000_000))
            setInteger(MediaFormat.KEY_FRAME_RATE, 30)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.AVCProfileBaseline)
            if (Build.VERSION.SDK_INT >= 29) setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
        }
        val chosen = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.first {
            it.isEncoder && (!requireHardware || (Build.VERSION.SDK_INT >= 29 && it.isHardwareAccelerated)) &&
                MediaFormat.MIMETYPE_VIDEO_AVC in it.supportedTypes &&
                it.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC).isFormatSupported(format)
        }
        val encoder = MediaCodec.createByCodecName(chosen.name)
        codec = encoder
        mux = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        return encoder.createInputSurface()
    }

    fun start() = checkNotNull(codec).start()
    fun submit(us: Long) {
        drain(false)
        timeline.submit(us)
    }

    fun finish() {
        try {
            checkNotNull(codec).signalEndOfInputStream()
            drain(true)
            check(eos && track >= 0 && timeline.complete())
            checkNotNull(mux).stop()
        } finally {
            GlassesTrace.event("AVC submitted=${timeline.submitted} written=${timeline.written} inputUs=${timeline.lastInput} outputUs=${timeline.lastOutput} eos=$eos")
        }
    }

    private fun drain(end: Boolean) {
        val encoder = checkNotNull(codec)
        val writer = checkNotNull(mux)
        val deadline = SystemClock.elapsedRealtime() + 4_000
        while (!eos) {
            check(SystemClock.elapsedRealtime() < deadline)
            when (val index = encoder.dequeueOutputBuffer(info, if (end) 10_000L else 0L)) {
                MediaCodec.INFO_TRY_AGAIN_LATER -> if (!end) return
                MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    check(track == -1)
                    val output = encoder.outputFormat
                    check(output.containsKey("csd-0"))
                    track = writer.addTrack(output)
                    writer.start()
                }
                else -> if (index >= 0) {
                    try {
                        if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                            check(track >= 0 && (timeline.written > 0 || info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0))
                            check(info.flags and MediaCodec.BUFFER_FLAG_PARTIAL_FRAME == 0)
                            timeline.accept(info.presentationTimeUs)
                            writer.writeSampleData(track, checkNotNull(encoder.getOutputBuffer(index)), info)
                        }
                        eos = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                        check(!eos || end)
                    } finally { encoder.releaseOutputBuffer(index, false) }
                }
            }
        }
    }

    override fun close() {
        try { codec?.release() } finally { mux?.release() }
    }
}
