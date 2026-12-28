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
}
