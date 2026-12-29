package com.sole.cinevault.glasses.capture

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import com.sole.cinevault.picture.stereo.StereoArm
import com.sole.cinevault.picture.stereo.StereoComparison
import com.sole.cinevault.picture.stereo.StereoTier
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.*
import org.json.JSONObject

/** Single-run cache. No Gallery publication or player mutation. Caller checks revision and authorization. */
internal class LabComparison(cache: File, id: String) {
    private val folder = File(cache, "lab-comparison-$id")
    private val names = StereoArm.entries.map { "${it.name}.png" } + "comparison.json"

    fun discard() { names.forEach { File(folder, it).delete() }; folder.delete() }

    fun append(zip: ZipOutputStream, allowed: () -> Boolean) {
        for (name in names) {
            check(allowed())
            zip.putNextEntry(ZipEntry("comparison/$name"))
            File(folder, name).inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
        check(allowed())
    }

    suspend fun render(path: String, targetUs: Long, look: StereoComparison.Look, tier: StereoTier,
                       permitted: suspend () -> Boolean): Map<String, String> = withContext(Dispatchers.IO) {
        val job = currentCoroutineContext()
        check(folder.mkdir() && folder.usableSpace > 144_000_000L)
        val runtime = Runtime.getRuntime()
        check(runtime.maxMemory() - runtime.totalMemory() + runtime.freeMemory() > 96_000_000L)
        val reader = MediaMetadataRetriever()
        val frame = try {
            reader.setDataSource(path)
            fun dimension(key: Int) = reader.extractMetadata(key)?.toIntOrNull() ?: 0
            check(dimension(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH) in 4..2048 &&
                dimension(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT) in 1..2048)
            val bitmap = checkNotNull(reader.getFrameAtTime(targetUs, MediaMetadataRetriever.OPTION_CLOSEST))
            try {
                val w = bitmap.width
                val h = bitmap.height
                check(w in 4..2048 && h in 1..2048 && w % 2 == 0)
                val pixels = IntArray(w * h)
                bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
                StereoComparison.Frame(pixels, w, h, targetUs)
            } finally { bitmap.recycle() }
        } finally { reader.release() }
        check(withContext(Dispatchers.Main) { permitted() })
        val report = StereoComparison.run(frame, look, tier) { picture ->
            job.ensureActive()
            val image = Bitmap.createBitmap(picture.width, picture.height, Bitmap.Config.ARGB_8888)
            try {
                image.copyPixelsFromBuffer(picture.rgba.duplicate().apply { rewind() })
                File(folder, "${picture.arm.name}.png").outputStream().buffered().use {
                    check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
            } finally { image.recycle() }
        }.toMutableMap()
        check(report["valid"] == "true")
        report.remove("frame.timeUs")
        report["requestedTimeUs"] = targetUs.toString()
        report["source"] = "Android closest RGB frame; actual PTS unknown; one immutable input"
        File(folder, "comparison.json").writeText(JSONObject(report).toString())
        report
    }
}
