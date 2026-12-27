package com.sole.cinevault.picture.stereo

import kotlin.math.abs
import kotlin.math.ln

/** What the device check found. [frameMs] is the pass alone at 1920 x 1080 packed, on this GPU. */
data class StereoGpu(val works: Boolean, val frameMs: Float?, val fault: Fault?) {
    enum class Fault { TOO_SMALL, IMPRECISE, WRONG_PICTURE, FAILED }

    fun write() = "$works;${frameMs ?: ""};${fault?.name ?: ""}"

    companion object {
        fun read(text: String?): StereoGpu? = text?.split(";")?.takeIf { it.size == 3 }?.let { (works, ms, fault) ->
            val time = ms.toFloatOrNull()?.takeIf { it.isFinite() && it > 0f }
            // A "works" without a time isn't an answer the check can give.
            if (works == "true" && time != null) StereoGpu(true, time, null)
            else if (works == "false") StereoGpu(false, null, Fault.entries.firstOrNull { it.name == fault } ?: Fault.FAILED) else null
        }
    }
}

/** The film as the decoder reports it, never its name. */
data class StereoRebuildSource(
    val width: Int, val height: Int, val pixelRatio: Float = 1f, val frameRate: Float = 0f, val rotation: Int = 0,
    val verifiedSdr: Boolean = false, val protectedFilm: Boolean = false, val eyeAspect: Float = 0f,
)

data class StereoRebuildPlan(val runs: Boolean, val reason: String)

enum class StereoPacking { HALF, FULL, UNSURE }

/** Pure rules: whether the columns are rebuilt for this film, and the plain reason either way. */
internal object StereoRebuildPolicy {
    /** Twice this must fit the largest texture the GPU offers; the device check asks for it. */
    const val MAX_PACKED_WIDTH = 2048
    const val CHECKING = "checking this device's graphics"
    /** The pass may take this share of a frame. The rest is for the decoder, the picture pass and the screen. */
    private const val MAX_SHARE = 0.3f
    /** Shapes one eye of a film can have. */
    private val EYE_SHAPES = 1.3f..2.8f

    fun plan(
        requested: Boolean, sideBySide: Boolean, source: StereoRebuildSource?, gpu: StereoGpu?,
        underPressure: Boolean, stopped: String?,
    ): StereoRebuildPlan {
        fun no(reason: String) = StereoRebuildPlan(false, reason)
        if (!requested) return no("off")
        if (!sideBySide) return no("requires a confirmed local Half SBS film on 3D glasses")
        if (source == null || source.width < 4 || source.height <= 0) return no("waiting for the film's format")
        if (source.protectedFilm) return no("protected films are left alone")
        if (!source.verifiedSdr) return no("the film isn't proven SDR")
        if (source.rotation % 360 != 0) return no("the film is stored rotated")
        when (packing(source)) {
            StereoPacking.FULL -> return no("Full side by side has every column already")
            StereoPacking.UNSURE -> return no("can't tell whether this film is Half or Full side by side")
            StereoPacking.HALF -> Unit
        }
        if (source.width % 2 != 0 || source.width > MAX_PACKED_WIDTH || source.height > MAX_PACKED_WIDTH) return no("this film's size isn't supported")
        if (gpu == null) return no(CHECKING)
        if (!gpu.works) return no(when (gpu.fault) {
            StereoGpu.Fault.TOO_SMALL -> "this device's graphics can't draw a picture that wide"
            StereoGpu.Fault.IMPRECISE -> "this device's graphics aren't precise enough"
            StereoGpu.Fault.WRONG_PICTURE -> "this device drew the test picture wrong"
            else -> "the test on this device's graphics failed"
        })
        val cost = cost(source, gpu)
        if (cost == null || cost > MAX_SHARE * 1000f / rate(source)) return no("too slow on this device for this film")
        if (stopped != null) return no("stopped for this film: $stopped")
        if (underPressure) return no("the device is under heavy load")
        return StereoRebuildPlan(true, "each eye rebuilt from ${source.width / 2} to ${source.width} columns")
    }

    /** Expected milliseconds per frame, scaled from the check's size to this film's. */
    fun cost(source: StereoRebuildSource, gpu: StereoGpu): Float? =
        gpu.frameMs?.let { it * (source.width.toFloat() * source.height) / (1920f * 1080f) }

    /** Unknown counts as 30: a wrong guess then costs quality, not smooth playback. */
    private fun rate(s: StereoRebuildSource) = s.frameRate.takeIf { it.isFinite() && it in 1f..240f } ?: 30f

    /**
     * Half: one eye's true shape is the whole packed frame's. Full: it is half of that. The shape alone
     * settles nearly every film; where both are possible the library's eye shape decides, if it is clear.
     */
    fun packing(s: StereoRebuildSource): StereoPacking {
        if (s.width <= 0 || s.height <= 0) return StereoPacking.UNSURE
        val packed = s.width.toFloat() / s.height * (s.pixelRatio.takeIf { it.isFinite() && it > 0f } ?: 1f)
        val half = packed in EYE_SHAPES
        val full = packed / 2f in EYE_SHAPES
        if (half != full) return if (half) StereoPacking.HALF else StereoPacking.FULL
        if (!half || !(s.eyeAspect > 0f)) return StereoPacking.UNSURE
        val toHalf = abs(ln(s.eyeAspect / packed))
        val toFull = abs(ln(s.eyeAspect / (packed / 2f)))
        return if (abs(toHalf - toFull) < 0.2f) StereoPacking.UNSURE else if (toHalf < toFull) StereoPacking.HALF else StereoPacking.FULL
    }
}

/** Two bad windows in a row, away from start-up, end the rebuild for this film. */
internal class StereoRebuildGuard(private val settleMs: Long = 6_000L) {
    var stopped: String? = null
        private set
    private var bad = 0

    fun newFilm() { stopped = null; bad = 0 }
    fun installed() { bad = 0 }
    fun stop(reason: String) { if (stopped == null) stopped = reason }

    /**
     * Returns true when the rebuild must stop now. The player reports drops in windows of any length, so the
     * share of frames lost decides, never the bare count.
     */
    fun dropped(frames: Int, elapsedMs: Long, fps: Float, sinceInstallMs: Long): Boolean {
        if (stopped != null || sinceInstallMs < settleMs) return false
        val shown = (fps.takeIf { it.isFinite() && it > 0f } ?: 24f) * elapsedMs.coerceAtLeast(1L) / 1000f
        bad = if (frames >= 8 && frames / shown > MAX_LOST) bad + 1 else 0
        if (bad < 2) return false
        stop("too many dropped frames")
        return true
    }

    private companion object { const val MAX_LOST = 0.08f }
}

/**
 * For the Test Lab and shared snapshots: requested and effective are separate, times and counts are measured
 * or null, and nothing here can name a film. [generation] rises with every change of the chain.
 */
data class StereoRebuildState(
    val requested: Boolean, val effective: Boolean, val reason: String, val stopped: String?,
    val generation: Int, val frames: Long, val lastFrameTimeUs: Long?, val gpuFrameMs: Float?,
    /** Packed film pixels: left, top, right, bottom of each eye. Empty while no film format is known. */
    val eyes: List<List<Int>>, val outputWidth: Int?, val outputHeight: Int?,
) {
    /**
     * One Test Lab step in the Lab's own words, compared with a state read a moment [before] while the film
     * played. Passing means that this pass really drew frames, not that they looked right on the glasses.
     */
    fun labResult(before: StereoRebuildState): String = when {
        !requested -> "SKIP · off"
        before.generation != generation -> "SKIP · interrupted"
        !effective -> "BLOCKED · $reason"
        frames > before.frames -> "PASS · +${frames - before.frames} frames rebuilt"
        else -> "FAIL · no new frames"
    }
}

/** Shape is not consent to reconstruct. Require the controller, title binding and local item to agree. */
internal fun confirmedRebuildSource(
    bound: String, scheme: String?, playing: String?, drm: Boolean, confirmedHalf: Boolean,
): Boolean = confirmedHalf && !drm && bound.startsWith("/") && !bound.startsWith("//") &&
    (scheme == null || scheme == "file") && playing == bound
