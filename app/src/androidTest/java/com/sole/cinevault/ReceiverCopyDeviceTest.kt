package com.sole.cinevault

import android.media.MediaExtractor
import android.media.MediaFormat
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.sole.cinevault.casting.TransferPlan
import com.sole.cinevault.casting.withReceiverMp4
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

@SdkSuppress(minSdkVersion = 28)
class ReceiverCopyDeviceTest {
    private fun timestamps(file: File): Map<String, List<Long>> {
        val ex = MediaExtractor()
        try {
            ex.setDataSource(file.absolutePath)
            val tracks = List(ex.trackCount) { i ->
                ex.selectTrack(i)
                ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty()
            }
            val values = tracks.associateWith { mutableListOf<Long>() }
            while (ex.sampleTrackIndex >= 0) {
                val pts = values.getValue(tracks[ex.sampleTrackIndex])
                assertTrue(pts.isEmpty() || ex.sampleTime > pts.last())
                pts.add(ex.sampleTime)
                if (!ex.advance()) break
            }
            return values
        } finally { ex.release() }
    }

    @Test fun sampleCopyPreservesBothTracksAndReleasesTemporaryFile() {
        val runner = InstrumentationRegistry.getInstrumentation()
        val cache = runner.targetContext.cacheDir
        val source = File.createTempFile("source", ".mkv", cache)
        try {
            runner.context.assets.open("receiver-copy.mkv").use { input ->
                source.outputStream().use { input.copyTo(it) }
            }
            val copy = runBlocking {
                withReceiverMp4(cache, source, TransferPlan.COPY_TO_MP4, { true }) { file ->
                    val input = timestamps(source)
                    val output = timestamps(file)
                    assertEquals(input.keys, output.keys)
                    input.forEach { (mime, pts) ->
                        val actual = output.getValue(mime)
                        assertTrue(pts.isNotEmpty())
                        assertEquals(pts.size, actual.size)
                        pts.zip(actual).forEach { (a,b) -> assertTrue(kotlin.math.abs(a-b) <= 2000) }
                    }
                    assertEquals("ftyp", file.inputStream().use { stream ->
                        val header = ByteArray(8)
                        java.io.DataInputStream(stream).readFully(header)
                        String(header, 4, 4, Charsets.US_ASCII)
                    })
                    val extractor = MediaExtractor()
                    try {
                        extractor.setDataSource(file.absolutePath)
                        assertEquals(listOf("audio/mp4a-latm", "video/avc"),
                            List(extractor.trackCount) { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty() }.sorted())
                    } finally { extractor.release() }
                    file
                }
            }
            assertFalse(copy.exists())
            var interrupted: File? = null
            try {
                runBlocking {
                    withReceiverMp4(cache, source, TransferPlan.COPY_TO_MP4, { true }) { file ->
                        interrupted = file
                        throw kotlinx.coroutines.CancellationException("simulated loss")
                    }
                }
            } catch (_: kotlinx.coroutines.CancellationException) {
                assertNotNull(interrupted)
            }
            assertEquals(false, interrupted?.exists())
        } finally { source.delete() }
    }
}
