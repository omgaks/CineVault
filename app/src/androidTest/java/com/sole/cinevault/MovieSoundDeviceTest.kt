package com.sole.cinevault

import android.media.MediaExtractor
import android.media.MediaFormat
import androidx.test.platform.app.InstrumentationRegistry
import com.sole.cinevault.glasses.capture.MovieSound
import java.io.File
import java.nio.ByteBuffer
import kotlinx.coroutines.runBlocking
import org.junit.Test

class MovieSoundDeviceTest {
    @Test fun encodeDecodedSurroundAndMuxWithRealFrames() = runBlocking {
        val test = InstrumentationRegistry.getInstrumentation()
        val dir = test.targetContext.cacheDir
        val src = File(dir, "source-clock.mp4")
        val dst = File(dir, "pcm-clock.mp4")
        val audio = File(dir, "sample.audio.part")
        try {
            test.context.assets.open("av-clock.mp4").use { input -> src.outputStream().use { input.copyTo(it) } }
            val ring = com.sole.cinevault.glasses.capture.RecordingPcm(48000, 6)
            com.sole.cinevault.glasses.capture.CaptureAac(audio, 48000).use { encoder ->
                encoder.start()
                repeat(200) { block ->
                    val bytes = ByteBuffer.allocate(960 * 12).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                    repeat(960) { i -> bytes.putShort(i * 12 + 4, (if (i % 48 < 24) 8000 else -8000).toShort()) }
                    ring.accept(bytes, block * 960L)
                    encoder.feed(ring.stereo(block * 960L, 960))
                }
                encoder.feed(null)
            }
            MovieSound(audio.path).use {
                it.prepare()
                it.frame(0, 0, true)
                it.frame(3967, 3967, false)
                it.finish(src, dst)
            }
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(dst.path)
                check(extractor.trackCount == 2)
                val format = extractor.getTrackFormat(1)
                check(format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) == 2)
                check(format.getInteger(MediaFormat.KEY_SAMPLE_RATE) == 48000)
                extractor.selectTrack(1)
                var last = -1L
                while (extractor.sampleTime >= 0) {
                    check(extractor.sampleTime - last in 1..50000L)
                    last = extractor.sampleTime
                    extractor.advance()
                }
                check(last in 3900000L..4000000L)
            } finally { extractor.release() }
        } finally { src.delete(); dst.delete(); audio.delete() }
        Unit
    }

    @Test fun pausedClockCopiesRealAacWithContinuousVideo() = runBlocking {
        val test = InstrumentationRegistry.getInstrumentation()
        val src = File(test.targetContext.cacheDir, "av-clock.mp4")
        val out = File(test.targetContext.cacheDir, "captured-clock.mp4")
        try {
            test.context.assets.open(src.name).use { input -> src.outputStream().use { input.copyTo(it) } }
            MovieSound(src.path).use { sound ->
                sound.prepare()
                sound.frame(0, 0, true)
                sound.frame(1900, 1900, false)
                sound.frame(2000, 2000, true)
                sound.frame(3967, 3967, false)
                sound.finish(src, out)
            }
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(out.path)
                check(extractor.trackCount == 2)
                check(extractor.getTrackFormat(0).getString(MediaFormat.KEY_MIME) == "video/avc")
                check(extractor.getTrackFormat(1).getString(MediaFormat.KEY_MIME) == "audio/mp4a-latm")
                extractor.selectTrack(1)
                val buf = ByteBuffer.allocate(65536)
                var last = -1L
                var largest = 0
                while (extractor.sampleTime >= 0) {
                    check(extractor.sampleTime - last in 1L..50_000L)
                    last = extractor.sampleTime
                    largest = maxOf(largest, extractor.readSampleData(buf, 0))
                    extractor.advance()
                }
                check(last in 3_900_000L..4_000_000L && largest > 50)
            } finally { extractor.release() }
        } finally { src.delete(); out.delete() }
        Unit
    }

    /** Accelerated media time. Reuse the real 30 fps AVC fixture; do not sleep for the clip duration. */
    @Test fun longAndShortDecodedClipsSurviveFinalization() = runBlocking {
        val test = InstrumentationRegistry.getInstrumentation()
        val dir = File(test.targetContext.cacheDir, "mux-test").apply { mkdirs() }
        val source = File(dir, "original.mp4")
        val video = File(dir, "video.part")
        val sound = File(dir, "audio.part")
        val output = File(dir, "muxed.part")
        try {
            test.context.assets.open("av-clock.mp4").use { input -> source.outputStream().use { input.copyTo(it) } }
            val sample = ByteBuffer.allocateDirect(4800 * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            repeat(4800) { i ->
                val level = (if (i % 48 < 24) 6000 else -6000).toShort()
                sample.putShort(level).putShort(level)
            }
            com.sole.cinevault.glasses.capture.CaptureAac(sound, 48000).use { encoder ->
                encoder.start()
                repeat(1800) { sample.rewind(); encoder.feed(sample) }
                encoder.feed(null)
            }
            for (seconds in listOf(3, 5, 23, 30, 60, 89, 90, 180)) {
                val input = MediaExtractor()
                val mux = android.media.MediaMuxer(video.path, android.media.MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                try {
                    input.setDataSource(source.path)
                    val index = (0 until input.trackCount).single {
                        input.getTrackFormat(it).getString(MediaFormat.KEY_MIME) == "video/avc"
                    }
                    input.selectTrack(index)
                    val track = mux.addTrack(input.getTrackFormat(index))
                    mux.start()
                    val buf = ByteBuffer.allocateDirect(65536)
                    val info = android.media.MediaCodec.BufferInfo()
                    repeat(seconds * 30) { n ->
                        if (input.sampleTime < 0) input.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                        buf.clear()
                        val count = input.readSampleData(buf, 0)
                        check(count > 0)
                        info.set(0, count, n * 1000000L / 30, input.sampleFlags and 1)
                        mux.writeSampleData(track, buf, info)
                        input.advance()
                    }
                    mux.stop()
                } finally { input.release(); mux.release() }
                var stage = "start"
                try {
                    MovieSound(sound.path) { stage = it }.use {
                        it.prepare()
                        it.frame(0, 0, true)
                        val end = seconds * 1000L - 33
                        it.frame(end, end, false)
                        it.finish(video, output)
                    }
                    val reader = android.media.MediaMetadataRetriever()
                    try {
                        reader.setDataSource(output.path)
                        check(reader.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes")
                        checkNotNull(reader.getFrameAtTime(0)).recycle()
                    } finally { reader.release() }
                    requireNonSilentDecode(output)
                    if (seconds == 3) verifyEyes(output)
                } catch (failure: Exception) {
                    throw AssertionError("seconds=$seconds phase=$stage", failure)
                }
            }
        } finally { dir.deleteRecursively() }
        Unit
    }

    // Exercise actual MediaRecorder + EGL timestamps, including the first upload.
    // An emulator's software AVC encoder is acceptable here only, never in the production admission gate.
    @Test fun liveEncoderAndDecodedPcmShareOneClock() = runBlocking {
        liveClip(640, 180, 3000)
        liveClip(1280, 360, 5000)
        liveClip(1280, 720, 5000)
    }

    private suspend fun liveClip(width: Int, height: Int, durationMs: Long) {
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "live-mux")
        check(dir.mkdirs() || dir.isDirectory)
        val video = File(dir, "video.part")
        val sound = File(dir, "audio.part")
        val out = File(dir, "joined.mp4")
        val frame = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
        frame.eraseColor(android.graphics.Color.GREEN)
        var phase = "start"
        var elapsed = 0L
        try {
            com.sole.cinevault.glasses.capture.CaptureAac(sound, 48000).use { aac ->
                aac.start()
                com.sole.cinevault.glasses.capture.Clip().use { clip ->
                    clip.begin(video, com.sole.cinevault.glasses.capture.FrameSize(width, height), requireHardware = false)
                    val start = System.nanoTime()
                    val clock = com.sole.cinevault.glasses.capture.CaptureClock()
                    var interrupted = false
                    while (elapsed < durationMs) {
                        if (width == 1280 && elapsed >= 1000 && !interrupted) {
                            check(clock.tick((System.nanoTime() - start) / 1000000, true))
                            Thread.sleep(350)
                            interrupted = true
                        }
                        check(clock.tick((System.nanoTime() - start) / 1000000, false))
                        val now = clock.elapsed
                        val acquired = now * 1_000_000
                        val frames = ((now - elapsed) * 48).toInt()
                        if (frames > 0) {
                            val pcm = ByteBuffer.allocate(frames * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                            repeat(frames) { n ->
                                val v = (if (n % 48 < 24) 6000 else -6000).toShort()
                                pcm.putShort(v).putShort(v)
                            }
                            pcm.flip()
                            aac.feed(pcm)
                        }
                        clip.draw(frame, acquired)
                        elapsed = now
                        Thread.sleep(40)
                    }
                }
                aac.feed(null) { phase = it }
            }
            MovieSound(sound.path) { phase = it }.use {
                it.prepare()
                it.frame(0, 0, true)
                it.frame(elapsed, elapsed, false)
                it.finish(video, out)
            }
            requireNonSilentDecode(out)
            val decoder = android.media.MediaMetadataRetriever()
            try {
                decoder.setDataSource(out.path)
                check(decoder.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH) == width.toString())
                check(decoder.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT) == height.toString())
                val image = checkNotNull(decoder.getFrameAtTime(0))
                try { check(android.graphics.Color.green(image.getPixel(100, 100)) > 180) }
                finally { image.recycle() }
            } finally { decoder.release() }
        } catch (e: Exception) {
            throw AssertionError("live capture ${width}x$height stage=$phase elapsed=$elapsed", e)
        } finally {
            frame.recycle()
            video.delete()
            sound.delete()
            out.delete()
        }
    }

    private fun verifyEyes(movie: File) {
        val dir = checkNotNull(movie.parentFile)
        val image = File(dir, "eyes.png")
        val archive = File(dir, "eyes.zip")
        val frame = android.graphics.Bitmap.createBitmap(32, 16, android.graphics.Bitmap.Config.ARGB_8888)
        try {
            val colors = listOf(android.graphics.Color.RED, android.graphics.Color.BLUE)
            for (x in 0..31) for (y in 0..15) frame.setPixel(x, y, colors[x / 16])
            image.outputStream().use { check(frame.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)) }
            val files = com.sole.cinevault.glasses.capture.LabEvidence().apply {
                packed = true
                still = image
                video = movie
            }
            java.util.zip.ZipOutputStream(archive.outputStream()).use { files.append(it, dir) { true } }
            java.util.zip.ZipFile(archive).use { zip ->
                for ((index, side) in listOf("left", "right").withIndex()) {
                    val entry = checkNotNull(zip.getEntry("stereo/$side.png"))
                    val eye = zip.getInputStream(entry).use { checkNotNull(android.graphics.BitmapFactory.decodeStream(it)) }
                    try { check(eye.width == 16 && eye.getPixel(8, 8) == colors[index]) }
                    finally { eye.recycle() }
                }
            }
        } finally { image.delete(); archive.delete(); frame.recycle() }
    }

    private fun requireNonSilentDecode(file: File) {
        val reader = MediaExtractor()
        try {
            reader.setDataSource(file.path)
            val index = (0 until reader.trackCount).single {
                reader.getTrackFormat(it).getString(MediaFormat.KEY_MIME) == MediaFormat.MIMETYPE_AUDIO_AAC
            }
            reader.selectTrack(index)
            val decoder = android.media.MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            try {
                decoder.configure(reader.getTrackFormat(index), null, null, 0)
                decoder.start()
                val info = android.media.MediaCodec.BufferInfo()
                repeat(200) {
                    val slot = decoder.dequeueInputBuffer(5000)
                    if (slot >= 0) {
                        val count = reader.readSampleData(checkNotNull(decoder.getInputBuffer(slot)), 0)
                        check(count > 0)
                        decoder.queueInputBuffer(slot, 0, count, reader.sampleTime, 0)
                        reader.advance()
                    }
                    val out = decoder.dequeueOutputBuffer(info, 5000)
                    if (out >= 0) {
                        try {
                            val pcm = checkNotNull(decoder.getOutputBuffer(out)).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                            while (pcm.remaining() >= 2) if (kotlin.math.abs(pcm.short.toInt()) > 500) return
                        } finally { decoder.releaseOutputBuffer(out, false) }
                    }
                }
                error("No decoded audio above threshold")
            } finally { decoder.release() }
        } finally { reader.release() }
    }
}
