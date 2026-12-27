package com.sole.cinevault.picture.stereo

import kotlin.math.abs
import kotlin.math.ln

data class StereoRebuildPlan(val runs: Boolean, val reason: String)

/** Pure rules: whether the columns are rebuilt for this film, and the plain reason either way. */
internal object StereoRebuildPolicy {
    /** Twice this must fit the largest texture every supported GPU offers. */
    private const val MAX_PACKED_WIDTH = 2048

    fun plan(
        requested: Boolean, sideBySide: Boolean, verifiedSdr: Boolean, width: Int, height: Int, pixelRatio: Float,
        filmEyeAspect: Float, underPressure: Boolean, suspended: Boolean,
    ): StereoRebuildPlan = when {
        !requested -> StereoRebuildPlan(false, "off")
        !sideBySide -> StereoRebuildPlan(false, "only for side-by-side 3D films on 3D glasses")
        width < 4 || height <= 0 -> StereoRebuildPlan(false, "waiting for the film's format")
        !verifiedSdr -> StereoRebuildPlan(false, "the film isn't proven SDR")
        !isHalf(width, height, pixelRatio, filmEyeAspect) -> StereoRebuildPlan(false, "Full side by side has every column already")
        width % 2 != 0 || width > MAX_PACKED_WIDTH -> StereoRebuildPlan(false, "this film's size isn't supported")
        suspended -> StereoRebuildPlan(false, "stopped for this film to keep playback smooth")
        underPressure -> StereoRebuildPlan(false, "paused while the device is under heavy load")
        else -> StereoRebuildPlan(true, "each eye rebuilt from ${width / 2} to $width columns")
    }

    /** Half: one eye's true shape is the whole packed frame's. Full: it is half of that. The nearer one wins. */
    fun isHalf(width: Int, height: Int, pixelRatio: Float, filmEyeAspect: Float): Boolean {
        if (width <= 0 || height <= 0 || !(filmEyeAspect > 0f)) return false
        val packed = width.toFloat() / height * (pixelRatio.takeIf { it.isFinite() && it > 0f } ?: 1f)
        return abs(ln(filmEyeAspect / packed)) < abs(ln(filmEyeAspect / (packed / 2f)))
    }
}

/**
 * Two bad windows in a row, away from start-up, end the rebuild for this film. The player reports drops
 * in windows of any length, so the share of frames lost decides, never the bare count.
 */
internal class StereoRebuildGuard(private val settleMs: Long = 6_000L) {
    var suspended = false
        private set
    private var bad = 0

    fun newFilm() { suspended = false; bad = 0 }
    fun installed() { bad = 0 }
    fun suspend() { suspended = true }

    /** Returns true when the rebuild must stop now. */
    fun dropped(frames: Int, elapsedMs: Long, fps: Float, sinceInstallMs: Long): Boolean {
        if (suspended || sinceInstallMs < settleMs) return false
        val shown = (fps.takeIf { it.isFinite() && it > 0f } ?: 24f) * elapsedMs.coerceAtLeast(1L) / 1000f
        bad = if (frames >= 8 && frames / shown > MAX_LOST) bad + 1 else 0
        if (bad < 2) return false
        suspended = true
        return true
    }

    private companion object { const val MAX_LOST = 0.08f }
}
