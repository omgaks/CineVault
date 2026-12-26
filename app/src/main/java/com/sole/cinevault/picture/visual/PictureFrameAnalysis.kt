package com.sole.cinevault.picture.visual

import com.sole.cinevault.picture.PictureConfidence
import com.sole.cinevault.picture.PictureContent
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Shared, Android-free frame analysis. Any frame source (background retriever today, the live
 * picture pipeline later) hands over small ARGB frames; everything below is deterministic.
 *
 * This is a heuristic measurement, not machine learning. The thresholds are starting points
 * that must be calibrated on real films before automatic routing leaves its experimental gate.
 */
class PictureFrame(val width: Int, val height: Int, val argb: IntArray) {
    init { require(width > 0 && height > 0 && argb.size == width * height) { "frame size mismatch" } }
}

/** How a packed stereo frame holds one eye. Only one eye is analysed. */
enum class PictureFrameLayout { FLAT, SIDE_BY_SIDE, TOP_BOTTOM }

enum class FrameRejection { TOO_SMALL, DARK, FLAT_OR_FADE, CREDITS, WASHED_OUT }

/** Measured characteristics of one accepted frame (all 0..1 ratios unless stated). */
data class FrameFeatures(
    /** Share of low-gradient pixels (flat or gently shaded). */
    val flatRatio: Float,
    /** Share of practically uniform pixels: single-colour cel fills. */
    val uniformRatio: Float,
    /** Share of smoothly shaded pixels (non-uniform but gentle): CGI shading. */
    val shadingRatio: Float,
    /** Share of strong-edge pixels. */
    val edgeRatio: Float,
    /** Among edge pixels, the share darker than their neighbourhood: ink outlines. */
    val darkLineRatio: Float,
    /** Mean deviation from the local mean in smooth areas: grain and sensor noise. */
    val noise: Float,
    /** Distinct colours (5 bits per channel) per pixel: compact palettes in cel animation. */
    val paletteRatio: Float,
    /** Share of pixels in a skin-tone range. */
    val skinRatio: Float,
    /** Mean saturation. */
    val saturation: Float,
)

sealed interface FrameReading {
    data class Accepted(val features: FrameFeatures, val vote: PictureContent?) : FrameReading
    data class Rejected(val reason: FrameRejection) : FrameReading
}

/** Aggregated answer from the accepted frames. [content] null means inconclusive or mixed. */
data class VisualVerdict(
    val content: PictureContent?,
    val confidence: PictureConfidence,
    val accepted: Int,
    val rejected: Int,
    val votes: Map<PictureContent, Int>,
    val reason: String,
    /** Median smooth-area noise of accepted frames: the grain indicator for source quality. */
    val medianNoise: Float? = null,
) {
    val mixed: Boolean get() = content == null && accepted >= PictureVisualThresholds.MIN_ACCEPTED
}

/** All tuning values in one place, so device calibration changes numbers, not logic. */
object PictureVisualThresholds {
    const val MIN_ACCEPTED = 3
    const val DARK_MEAN = 0.07f
    const val FLAT_STD = 0.035f
    const val CREDITS_DARK_SHARE = 0.75f
    const val WASHED_MEAN = 0.93f
    const val BAR_LUMA = 0.05f
    const val BAR_STD = 0.02f
    const val MAX_BAR_SHARE = 0.3f

    const val FLAT_GRADIENT = 0.012f
    const val EDGE_GRADIENT = 0.12f
    const val SMOOTH_GRADIENT = 0.04f
    const val INK_DROP = 0.06f

    const val UNIFORM_GRADIENT = 0.003f

    const val INK_EDGES = 0.02f
    const val ANIME_INK = 0.45f
    const val ANIME_UNIFORM = 0.40f
    const val ANIME_PALETTE = 0.06f
    const val CLEAN_NOISE = 0.0035f
    const val FILM_FLAT = 0.25f
    const val FILM_NOISE = 0.006f
    const val FILM_PALETTE = 0.12f
    const val FILM_SKIN = 0.08f
    const val FILM_POINTS = 2
    const val CGI_SHADING = 0.15f
}

object PictureFrameAnalyzer {
    private const val T = 0f

    fun read(frame: PictureFrame, layout: PictureFrameLayout = PictureFrameLayout.FLAT): FrameReading {
        val eye = cropEye(frame, layout)
        if (eye.width < 16 || eye.height < 9) return FrameReading.Rejected(FrameRejection.TOO_SMALL)
        val picture = cropLetterbox(eye) ?: return FrameReading.Rejected(FrameRejection.DARK)
        if (picture.width < 16 || picture.height < 9) return FrameReading.Rejected(FrameRejection.TOO_SMALL)

        val w = picture.width
        val h = picture.height
        val luma = FloatArray(w * h) { luma(picture.argb[it]) }
        val mean = luma.average().toFloat()
        val std = kotlin.math.sqrt(luma.fold(0.0) { a, v -> a + (v - mean) * (v - mean) } / luma.size).toFloat()
        val darkShare = luma.count { it < 0.1f }.toFloat() / luma.size
        when {
            mean < PictureVisualThresholds.DARK_MEAN -> return FrameReading.Rejected(FrameRejection.DARK)
            darkShare > PictureVisualThresholds.CREDITS_DARK_SHARE -> return FrameReading.Rejected(FrameRejection.CREDITS)
            mean > PictureVisualThresholds.WASHED_MEAN && std < 0.05f -> return FrameReading.Rejected(FrameRejection.WASHED_OUT)
            std < PictureVisualThresholds.FLAT_STD -> return FrameReading.Rejected(FrameRejection.FLAT_OR_FADE)
        }
        val features = measure(picture, luma)
        return FrameReading.Accepted(features, vote(features))
    }

    /**
     * One eye at its true shape. A half-packed file stores each eye squeezed to half width (or
     * half height); measured squeezed, every horizontal step looks twice as sharp, which reads
     * as ink outlines or grain (b8 audit). Half packing is restored by doubling pixels; a full
     * packed frame (each eye at full size, so a very wide or very tall frame) is left alone.
     */
    fun cropEye(frame: PictureFrame, layout: PictureFrameLayout): PictureFrame = when (layout) {
        PictureFrameLayout.FLAT -> frame
        PictureFrameLayout.SIDE_BY_SIDE -> crop(frame, 0, 0, frame.width / 2, frame.height).let {
            if (halfPacked(frame, layout)) stretch(it, 2, 1) else it
        }
        PictureFrameLayout.TOP_BOTTOM -> crop(frame, 0, 0, frame.width, frame.height / 2).let {
            if (halfPacked(frame, layout)) stretch(it, 1, 2) else it
        }
    }

    /** Half-SBS frames keep an ordinary film shape (up to ~2.6:1); full SBS is at least ~2.67:1. */
    fun halfPacked(frame: PictureFrame, layout: PictureFrameLayout): Boolean {
        val aspect = frame.width.toFloat() / max(1, frame.height)
        return when (layout) {
            PictureFrameLayout.FLAT -> false
            PictureFrameLayout.SIDE_BY_SIDE -> aspect < 2.6f
            PictureFrameLayout.TOP_BOTTOM -> aspect > 1.2f
        }
    }

    private fun stretch(frame: PictureFrame, sx: Int, sy: Int): PictureFrame {
        val w = frame.width * sx
        val h = frame.height * sy
        val out = IntArray(w * h)
        for (y in 0 until h) {
            val row = (y / sy) * frame.width
            for (x in 0 until w) out[y * w + x] = frame.argb[row + x / sx]
        }
        return PictureFrame(w, h, out)
    }

    /** One line for diagnostics: why frames were set aside, how accepted ones voted, key traits. */
    fun summary(readings: List<FrameReading>): String {
        val rejected = readings.filterIsInstance<FrameReading.Rejected>().groupingBy { it.reason }.eachCount()
        val accepted = readings.filterIsInstance<FrameReading.Accepted>()
        val perFrame = accepted.joinToString(",") { a ->
            val f = a.features
            "${a.vote ?: "undecided"}(noise=${"%.3f".format(java.util.Locale.ROOT, f.noise)} " +
                "ink=${"%.2f".format(java.util.Locale.ROOT, f.darkLineRatio)} " +
                "uniform=${"%.2f".format(java.util.Locale.ROOT, f.uniformRatio)})"
        }
        return "rejectedBy=$rejected frames=[$perFrame]"
    }

    /** Removes black bars (up to 30% per side). Null when the frame is effectively all black. */
    fun cropLetterbox(frame: PictureFrame): PictureFrame? {
        val w = frame.width
        val h = frame.height
        fun rowIsBar(y: Int) = isBar(IntArray(w) { frame.argb[y * w + it] })
        fun colIsBar(x: Int) = isBar(IntArray(h) { frame.argb[it * w + x] })
        val maxRows = (h * PictureVisualThresholds.MAX_BAR_SHARE).toInt()
        val maxCols = (w * PictureVisualThresholds.MAX_BAR_SHARE).toInt()
        var top = 0
        while (top < maxRows && rowIsBar(top)) top++
        var bottom = 0
        while (bottom < maxRows && rowIsBar(h - 1 - bottom)) bottom++
        var left = 0
        while (left < maxCols && colIsBar(left)) left++
        var right = 0
        while (right < maxCols && colIsBar(w - 1 - right)) right++
        if (top == maxRows && bottom == maxRows) return null
        return crop(frame, left, top, w - left - right, h - top - bottom)
    }

    private fun isBar(pixels: IntArray): Boolean {
        val values = pixels.map { luma(it) }
        val mean = values.average().toFloat()
        if (mean > PictureVisualThresholds.BAR_LUMA) return false
        val std = kotlin.math.sqrt(values.fold(0.0) { a, v -> a + (v - mean) * (v - mean) } / values.size).toFloat()
        return std < PictureVisualThresholds.BAR_STD
    }

    private fun crop(frame: PictureFrame, x0: Int, y0: Int, cw: Int, ch: Int): PictureFrame {
        val w = max(1, cw)
        val h = max(1, ch)
        val out = IntArray(w * h)
        for (y in 0 until h) System.arraycopy(frame.argb, (y0 + y) * frame.width + x0, out, y * w, w)
        return PictureFrame(w, h, out)
    }

    private fun luma(c: Int): Float =
        (0.299f * ((c shr 16) and 0xFF) + 0.587f * ((c shr 8) and 0xFF) + 0.114f * (c and 0xFF)) / 255f

    private fun measure(frame: PictureFrame, luma: FloatArray): FrameFeatures {
        val w = frame.width
        val h = frame.height
        var interior = 0
        var flat = 0
        var uniform = 0
        var shading = 0
        var edges = 0
        var ink = 0
        var smooth = 0
        var noiseSum = 0f
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            val gx = abs(luma[i + 1] - luma[i - 1])
            val gy = abs(luma[i + w] - luma[i - w])
            val gradient = (gx + gy) * 0.5f
            var local = 0f
            for (dy in -1..1) for (dx in -1..1) local += luma[i + dy * w + dx]
            local /= 9f
            interior++
            if (gradient < PictureVisualThresholds.FLAT_GRADIENT) flat++
            if (gradient < PictureVisualThresholds.UNIFORM_GRADIENT) uniform++
            else if (gradient < PictureVisualThresholds.SMOOTH_GRADIENT) shading++
            if (gradient > PictureVisualThresholds.EDGE_GRADIENT) {
                edges++
                if (luma[i] < local - PictureVisualThresholds.INK_DROP) ink++
            }
            if (gradient < PictureVisualThresholds.SMOOTH_GRADIENT) {
                smooth++
                noiseSum += abs(luma[i] - local)
            }
        }
        val colours = HashSet<Int>()
        var skin = 0
        var saturation = 0f
        for (c in frame.argb) {
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            colours.add(((r shr 3) shl 10) or ((g shr 3) shl 5) or (b shr 3))
            val hi = max(r, max(g, b))
            val lo = min(r, min(g, b))
            if (hi > 0) saturation += (hi - lo).toFloat() / hi
            // Classic YCbCr skin box.
            val cb = 128 - 0.168736f * r - 0.331264f * g + 0.5f * b
            val cr = 128 + 0.5f * r - 0.418688f * g - 0.081312f * b
            if (cb in 77f..127f && cr in 133f..173f && hi > 60) skin++
        }
        val n = frame.argb.size.toFloat()
        val denom = max(1, interior).toFloat()
        return FrameFeatures(
            flatRatio = flat / denom,
            uniformRatio = uniform / denom,
            shadingRatio = shading / denom,
            edgeRatio = edges / denom,
            darkLineRatio = if (edges == 0) T else ink.toFloat() / edges,
            noise = if (smooth == 0) T else noiseSum / smooth,
            paletteRatio = colours.size / n,
            skinRatio = skin / n,
            saturation = saturation / n,
        )
    }

    /**
     * One frame's vote, or null when undecided. Gates rather than points, because the traits
     * overlap (smooth CGI shading looks "flat"; grain shading looks "smooth"):
     * - Anime: ink outlines on clean fills (uniform areas or a compact palette).
     * - Film: real grain/noise plus at least two natural-image traits.
     * - Animation (CGI/stylised): clean and smooth, without ink outlines.
     * Low-grain digital live action often stays undecided, which is the honest answer.
     */
    fun vote(f: FrameFeatures): PictureContent? {
        val t = PictureVisualThresholds
        val inkOutlines = f.edgeRatio > t.INK_EDGES && f.darkLineRatio > t.ANIME_INK
        val clean = f.noise < t.CLEAN_NOISE
        // Parenthesised: "a < b, c > d" inside a call would parse as type arguments.
        val filmTraits = listOf(
            (f.flatRatio < t.FILM_FLAT), (f.noise > t.FILM_NOISE),
            (f.paletteRatio > t.FILM_PALETTE), (f.skinRatio > t.FILM_SKIN),
        ).count { it }
        return when {
            inkOutlines && clean && (f.uniformRatio > t.ANIME_UNIFORM || f.paletteRatio < t.ANIME_PALETTE) -> PictureContent.ANIME
            !clean && filmTraits >= t.FILM_POINTS -> PictureContent.FILM
            clean && !inkOutlines && (f.shadingRatio > t.CGI_SHADING || f.uniformRatio > t.ANIME_UNIFORM) -> PictureContent.ANIMATION
            else -> null
        }
    }

    /**
     * Majority across accepted frames. A clear majority of at least four frames is MEDIUM,
     * three is LOW; a split (no 60% majority, or a rival above 30%) is mixed/inconclusive.
     */
    fun verdict(readings: List<FrameReading>): VisualVerdict {
        val accepted = readings.filterIsInstance<FrameReading.Accepted>()
        val rejected = readings.size - accepted.size
        val votes = accepted.mapNotNull { it.vote }.groupingBy { it }.eachCount()
        if (accepted.size < PictureVisualThresholds.MIN_ACCEPTED) {
            return VisualVerdict(null, PictureConfidence.LOW, accepted.size, rejected, votes, "too few usable frames")
        }
        val noise = accepted.map { it.features.noise }.sorted()[accepted.size / 2]
        val (top, count) = votes.maxByOrNull { it.value }?.toPair() ?: return VisualVerdict(
            null, PictureConfidence.LOW, accepted.size, rejected, votes, "no frame was clear", noise)
        val rival = votes.filterKeys { it != top }.values.maxOrNull() ?: 0
        val share = count.toFloat() / accepted.size
        if (share < 0.6f || rival.toFloat() / accepted.size > 0.3f) {
            return VisualVerdict(null, PictureConfidence.LOW, accepted.size, rejected, votes,
                "frames disagree (mixed or hybrid)", noise)
        }
        val confidence = if (count >= 4) PictureConfidence.MEDIUM else PictureConfidence.LOW
        return VisualVerdict(top, confidence, accepted.size, rejected, votes, "$count of ${accepted.size} frames agree", noise)
    }

    private val LOOK_SHIFTS = floatArrayOf(.65f, .3f, .85f, .5f)

    /**
     * Where to sample: about six points spread across the film, skipping the opening (logos)
     * and the end (credits). Empty for clips too short to sample meaningfully.
     *
     * [look] counts earlier looks at this film. Each look uses other moments: repeating the same six
     * frames could only repeat an unclear answer (B13-12).
     */
    fun sampleTimesMs(durationMs: Long, count: Int = 6, look: Int = 0): List<Long> {
        if (durationMs < 120_000L || count <= 0) return emptyList()
        val start = durationMs * 0.12
        val end = durationMs * 0.85
        val step = (end - start) / max(1, count - 1)
        if (look <= 0) return List(count) { (start + step * it).toLong() }
        val shift = LOOK_SHIFTS[(look - 1) % LOOK_SHIFTS.size]
        return List(count) { (start + (end - start) * (it + shift) / count).toLong() }
    }
}
