package com.sole.cinevault.glasses.capture

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.*

// Identity, never the latest Gallery file, binds a Lab run to its own completed output.
internal class LabEvidence {
    var video: File? = null
    var still: File? = null
    var packed = false

    fun append(zip: ZipOutputStream, dir: File, authorized: () -> Boolean) {
        fun allowed(file: File) = authorized() && file.parentFile == dir && file.isFile &&
            file.length() in 1L..64_000_000L && file.canonicalFile.parentFile == dir.canonicalFile
        fun copy(file: File, name: String) {
            check(allowed(file))
            zip.putNextEntry(ZipEntry(name))
            file.inputStream().use { input ->
                val bytes = ByteArray(65536)
                var remaining = file.length()
                while (remaining > 0) {
                    check(authorized())
                    val read = input.read(bytes, 0, minOf(remaining, bytes.size.toLong()).toInt())
                    check(read > 0)
                    zip.write(bytes, 0, read)
                    remaining -= read
                }
            }
            zip.closeEntry()
        }
        copy(checkNotNull(video), "recordings/playback.mp4")
        val image = checkNotNull(still)
        copy(image, if (packed) "stereo/packed.png" else "screenshots/output.png")
        if (!packed) return
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(image.path, options)
        check(options.outWidth in 2..1280 && options.outWidth % 2 == 0 && options.outHeight in 1..720)
        val frame = checkNotNull(BitmapFactory.decodeFile(image.path))
        try {
            val half = frame.width / 2
            for ((index, side) in listOf("left", "right").withIndex()) {
                check(authorized())
                val eye = Bitmap.createBitmap(frame, index * half, 0, half, frame.height)
                try {
                    zip.putNextEntry(ZipEntry("stereo/$side.png"))
                    check(eye.compress(Bitmap.CompressFormat.PNG, 100, zip))
                    zip.closeEntry()
                } finally { eye.recycle() }
            }
        } finally { frame.recycle() }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal suspend fun recordEvidence(context: Context, source: Source, evidence: LabEvidence,
                                    current: () -> Boolean): String {
    val state = GlassesCapture
    if (Build.VERSION.SDK_INT < 29 || !source.valid() || !source.filmEligible() || !source.allowed(context))
        return "BLOCKED · needs eligible clean SDR surface"
    val size = source.size
    val selected = withContext(Dispatchers.Default) { supportedSizes(size).firstOrNull() }
        ?.takeIf { it.width <= 1280 && it.height <= 720 } ?: return "BLOCKED · no bounded AVC size"
    if (!current() || state.source !== source || state.active != null) return "BLOCKED · capture busy or changed"
    state.start(context, CaptureKind.Clip, selected, lab = evidence)
    try {
        val finished = withTimeoutOrNull(20_000L) {
            while (state.labOwner === evidence && state.seconds < 5) {
                if (!current() || state.source !== source || state.paused) return@withTimeoutOrNull false
                if (state.seconds >= 1 && evidence.still == null && !state.snapshotBusy) state.requestVideoFrame()
                delay(100)
            }
            if (state.labOwner === evidence) state.stop("user")
            while (state.labOwner === evidence) delay(100)
            current() && evidence.video != null && evidence.still != null
        }
        return if (finished == true) "PASS · finalized AVC/AAC and output frame · verify sync manually"
            else "BLOCKED · recording or screenshot incomplete"
    } finally {
        if (state.labOwner === evidence) state.stop("lab cancelled")
    }
}
