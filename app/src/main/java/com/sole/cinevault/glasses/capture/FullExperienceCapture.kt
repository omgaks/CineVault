package com.sole.cinevault.glasses.capture

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.Window
import androidx.annotation.RequiresApi
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

/** Clean Movie copies the film alone; Full Experience copies what the glasses window shows. */
internal enum class CaptureView(val label: String) { CLEAN("Clean"), FULL("Full") }

/** In the glasses' hardware 3D mode: the whole packed frame, or one eye's half. */
internal enum class StereoView(val label: String) { PACKED("Packed"), LEFT("Left"), RIGHT("Right") }

/** Plain pixel rectangle (testable without Android). */
internal data class CaptureRegion(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = right - left
    val height get() = bottom - top
    fun toRect() = Rect(left, top, right, bottom)
}

/** Region of the glasses window to keep. Packed and 2D keep everything; an eye keeps its half. */
internal fun fullCaptureRegion(windowWidth: Int, windowHeight: Int, dual: Boolean, eye: StereoView): CaptureRegion {
    if (!dual || eye == StereoView.PACKED) return CaptureRegion(0, 0, windowWidth, windowHeight)
    val half = windowWidth / 2
    return if (eye == StereoView.LEFT) CaptureRegion(0, 0, half, windowHeight)
    else CaptureRegion(half, 0, half * 2, windowHeight)
}

/** "Clean", "Full", "Full-Packed", "Full-Left" or "Full-Right" for names and History. */
internal fun captureModeLabel(view: CaptureView, dual: Boolean, eye: StereoView): String =
    if (view == CaptureView.FULL && dual) "${view.label}-${eye.label}" else view.label

/** "CineVault_b8_Full-Packed_20261222_183025": build, mode and local time, no media names. */
internal fun captureBaseName(buildNumber: Int, mode: String, atMillis: Long, locale: Locale = Locale.ROOT): String =
    "CineVault_b${buildNumber}_${mode}_" + SimpleDateFormat("yyyyMMdd_HHmmss", locale).format(Date(atMillis))

/**
 * Whether the window copy left the movie area see-through. Sampled alpha values from inside the
 * movie rectangle: all below 255 means the film layer can simply go underneath the interface.
 */
internal fun movieHoleIsTransparent(sampledAlpha: List<Int>): Boolean =
    sampledAlpha.isNotEmpty() && sampledAlpha.all { it < 255 }

/**
 * Builds one Full Experience frame: the glasses window (controls, Studios, Halo, subtitles,
 * notices, exactly as composed) with the film layer placed beneath it. Buffers are reused
 * across frames. Nothing is hidden or dismissed first.
 */
@RequiresApi(26)
internal class FullFrameCompositor {
    private val callbacks = Handler(Looper.getMainLooper())
    private var windowFrame: Bitmap? = null
    private var movieFrame: Bitmap? = null
    private var composed: Bitmap? = null
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    /** "alpha" or "key", reported once per capture so the trace shows which path was used. */
    var method: String? = null
        private set
    /**
     * Why the film layer is or isn't in the last frame: "drawn", "excluded" (protected or
     * ineligible), "no film view", "film not in this window", or "copy failed <code>". b9
     * Full captures 1000247524/27 had black film areas with no way to tell which.
     */
    var filmStatus: String = "not captured"
        private set

    /** Main-thread snapshot of where the film sits in the window. */
    data class Layout(val windowWidth: Int, val windowHeight: Int, val movie: Rect?)

    fun layout(window: Window, film: SurfaceView?): Layout {
        val decor = window.decorView
        val movie = film?.takeIf { it.isShown && it.width > 0 && it.height > 0 && it.rootView === decor }?.let {
            val at = IntArray(2)
            it.getLocationInWindow(at)
            Rect(at[0], at[1], at[0] + it.width, at[1] + it.height)
        }
        return Layout(decor.width, decor.height, movie)
    }

    private fun buffer(current: Bitmap?, width: Int, height: Int): Bitmap =
        current?.takeIf { it.width == width && it.height == height && !it.isRecycled }
            ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { current?.recycle() }

    private suspend fun copyWindow(window: Window, into: Bitmap): Int = suspendCoroutine { done ->
        try {
            PixelCopy.request(window, into, { result -> done.resume(result) }, callbacks)
        } catch (_: IllegalArgumentException) {
            done.resume(PixelCopy.ERROR_SOURCE_INVALID)
        }
    }

    private suspend fun copyFilm(film: SurfaceView, into: Bitmap): Int = suspendCoroutine { done ->
        val surface = film.holder.surface
        try {
            PixelCopy.request(surface, into, { result -> done.resume(result) }, callbacks)
        } catch (_: IllegalArgumentException) {
            done.resume(PixelCopy.ERROR_SOURCE_INVALID)
        }
    }

    /**
     * Copies into [output] (any size; the region is fitted without changing its shape when the
     * encoder needs a smaller size). [includeFilm] is false for protected or ineligible films,
     * whose area then stays black.
     */
    suspend fun copy(
        window: Window, film: SurfaceView?, layout: Layout, includeFilm: Boolean, region: CaptureRegion,
        output: Bitmap, worker: CoroutineDispatcher,
    ): Int = withContext(worker) {
        if (layout.windowWidth < 16 || layout.windowHeight < 16) return@withContext PixelCopy.ERROR_SOURCE_INVALID
        val ui = buffer(windowFrame, layout.windowWidth, layout.windowHeight).also { windowFrame = it }
        val uiResult = copyWindow(window, ui)
        if (uiResult != PixelCopy.SUCCESS) return@withContext uiResult
        val frame = buffer(composed, layout.windowWidth, layout.windowHeight).also { composed = it }
        val canvas = Canvas(frame)
        canvas.drawColor(Color.BLACK)
        val movieRect = layout.movie
        var filmDrawn = false
        filmStatus = filmLayerStatus(includeFilm, film != null, movieRect != null, null)
        if (includeFilm && film != null && movieRect != null) {
            val source = buffer(movieFrame, movieRect.width(), movieRect.height()).also { movieFrame = it }
            val result = copyFilm(film, source)
            filmStatus = filmLayerStatus(true, true, true, result)
            if (result == PixelCopy.SUCCESS) {
                canvas.drawBitmap(source, null, movieRect, paint)
                filmDrawn = true
            }
        }
        if (filmDrawn && movieRect != null && !holeTransparent(ui, movieRect)) {
            // The window copy came back opaque over the film: keep the interface, and show the
            // film where the window is plain black (its empty movie area). Pure-black interface
            // pixels over the film can show film there instead; noted in the register.
            method = method ?: "key"
            keyBlackOverFilm(ui, frame, movieRect)
        } else {
            if (filmDrawn) method = method ?: "alpha"
            canvas.drawBitmap(ui, 0f, 0f, null)
        }
        Canvas(output).apply {
            drawColor(Color.BLACK)
            drawBitmap(frame, region.toRect(), fitInside(region, output.width, output.height).toRect(), paint)
        }
        PixelCopy.SUCCESS
    }

    private fun holeTransparent(ui: Bitmap, movie: Rect): Boolean {
        val samples = ArrayList<Int>(25)
        for (i in 1..5) for (j in 1..5) {
            val x = (movie.left + movie.width() * i / 6).coerceIn(0, ui.width - 1)
            val y = (movie.top + movie.height() * j / 6).coerceIn(0, ui.height - 1)
            samples += Color.alpha(ui.getPixel(x, y))
        }
        return movieHoleIsTransparent(samples)
    }

    private fun keyBlackOverFilm(ui: Bitmap, frame: Bitmap, movie: Rect) {
        val bounds = Rect(movie).apply { intersect(0, 0, ui.width, ui.height) }
        val row = IntArray(bounds.width())
        val under = IntArray(bounds.width())
        val canvasOutside = Canvas(frame)
        // Outside the film rectangle the interface is drawn as is.
        canvasOutside.save()
        canvasOutside.clipOutRectCompat(bounds)
        canvasOutside.drawBitmap(ui, 0f, 0f, null)
        canvasOutside.restore()
        for (y in bounds.top until bounds.bottom) {
            ui.getPixels(row, 0, row.size, bounds.left, y, row.size, 1)
            frame.getPixels(under, 0, under.size, bounds.left, y, under.size, 1)
            for (x in row.indices) if (row[x] != Color.BLACK) under[x] = row[x]
            frame.setPixels(under, 0, under.size, bounds.left, y, under.size, 1)
        }
    }

    fun release() {
        windowFrame?.recycle(); movieFrame?.recycle(); composed?.recycle()
        windowFrame = null; movieFrame = null; composed = null
    }
}

@Suppress("DEPRECATION")
private fun Canvas.clipOutRectCompat(rect: Rect) {
    if (Build.VERSION.SDK_INT >= 26) clipOutRect(rect) else clipRect(rect, android.graphics.Region.Op.DIFFERENCE)
}

/** Largest rectangle with [region]'s shape centred in a [width]×[height] output. */
internal fun fitInside(region: CaptureRegion, width: Int, height: Int): CaptureRegion {
    if (region.width <= 0 || region.height <= 0) return CaptureRegion(0, 0, width, height)
    val scale = minOf(width.toFloat() / region.width, height.toFloat() / region.height)
    val w = (region.width * scale).toInt()
    val h = (region.height * scale).toInt()
    val left = (width - w) / 2
    val top = (height - h) / 2
    return CaptureRegion(left, top, left + w, top + h)
}

/** Plain reason for the film layer's state in a Full capture, for the trace and the status line. */
internal fun filmLayerStatus(included: Boolean, hasFilmView: Boolean, inWindow: Boolean, copyResult: Int?): String = when {
    !included -> "excluded"
    !hasFilmView -> "no film view"
    !inWindow -> "film not in this window"
    copyResult == null -> "pending"
    copyResult == 0 -> "drawn"
    else -> "copy failed $copyResult"
}
