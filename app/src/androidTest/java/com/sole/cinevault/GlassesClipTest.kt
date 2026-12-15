package com.sole.cinevault

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.MediaMetadataRetriever
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sole.cinevault.glasses.capture.Clip
import com.sole.cinevault.glasses.capture.FrameSize
import com.sole.cinevault.glasses.capture.supportedSizes
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Exercise a real encoder, muxer and decoder with four labeled colour regions.
 * Does not need a movie, glasses, microphone, network or storage permission. */
@RunWith(AndroidJUnit4::class)
class GlassesClipTest {
    @Test fun packedOrientationSurvivesPauseAndEncoderReuse() {
        if (Build.VERSION.SDK_INT < 29) {
            assumeTrue("Requires hardware encoder reporting", false)
            return
        }
        val size = FrameSize(1280, 360)
        assumeTrue("No compatible hardware encoder", size in supportedSizes(size))
        val cache = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val bitmap = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.BLUE)
            canvas.drawRect(0f, 0f, 640f, 360f, Paint().apply { color = Color.RED })
            canvas.drawRect(0f, 180f, 640f, 360f, Paint().apply { color = Color.GREEN })
            canvas.drawRect(640f, 180f, 1280f, 360f, Paint().apply { color = Color.WHITE })
            repeat(2) {
                val file = File.createTempFile("clip-test", ".mp4", cache)
                try {
                    Clip().use { clip ->
                        clip.begin(file, size)
                        repeat(30) { index ->
                            if (index == 15) {
                                clip.pause(true)
                                Thread.sleep(150)
                                clip.pause(false)
                            }
                            clip.draw(bitmap)
                            Thread.sleep(34)
                        }
                    }
                    val decoder = MediaMetadataRetriever()
                    try {
                        decoder.setDataSource(file.absolutePath)
                        val frame = checkNotNull(decoder.getFrameAtTime(0))
                        try {
                            assertEquals(size.width, frame.width)
                            assertEquals(size.height, frame.height)
                            val left = frame.getPixel(320, 90)
                            val right = frame.getPixel(960, 90)
                            assertTrue(Color.red(left) > 180 && Color.blue(left) < 60)
                            assertTrue(Color.blue(right) > 180 && Color.red(right) < 60)
                            assertTrue(Color.green(frame.getPixel(320, 270)) > 180)
                            assertTrue(Color.red(frame.getPixel(960, 270)) > 180)
                        } finally {
                            frame.recycle()
                        }
                    } finally {
                        decoder.release()
                    }
                } finally {
                    file.delete()
                }
            }
        } finally {
            bitmap.recycle()
        }
    }
}
