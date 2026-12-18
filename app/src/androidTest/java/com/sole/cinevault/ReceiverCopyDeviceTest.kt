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
        } finally { source.delete() }
    }
}
