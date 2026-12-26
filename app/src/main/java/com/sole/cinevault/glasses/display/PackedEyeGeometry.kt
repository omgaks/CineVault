package com.sole.cinevault.glasses.display

/**
 * One authoritative eye geometry for packed glasses output (b8 native 3D defect).
 *
 * Media3 draws the last effect's frame onto the glasses surface with a shape-preserving fit
 * (FinalShaderProgramWrapper, Presentation.LAYOUT_SCALE_TO_FIT), never a stretch. Every packed
 * eye stage therefore has to output a frame shaped exactly like the dual-eye surface; otherwise
 * the fit shrinks the pair into one centred box (b8: 2592x800 on 3840x1080).
 */
internal object PackedEyeGeometry {
    /** Output size for a packed two-eye frame [height] pixels tall, each eye [eyeAspect] wide. */
    fun packedOutputSize(height: Int, eyeAspect: Float): Pair<Int, Int> {
        val h = height.coerceIn(2, 1080)
        val eyeWidth = ((h * eyeAspect.coerceIn(1f, 3f)).toInt() / 2 * 2).coerceAtLeast(2)
        return (eyeWidth * 2) to h
    }

    /**
     * Native side by side: the same dual-eye shape, drawn at the glasses' full 1080 rows. A 2.40
     * film used to be squeezed into a frame only as tall as the file (800 rows, 593 of them used)
     * and enlarged again afterwards. Where each eye lands does not change; only the detail does.
     */
    fun nativeSbsOutputSize(inputHeight: Int, eyeAspect: Float): Pair<Int, Int> =
        packedOutputSize(maxOf(inputHeight, 1080), eyeAspect)

    /** A pixel rectangle on the glasses surface. */
    data class EyeRect(val left: Int, val top: Int, val width: Int, val height: Int) {
        override fun toString() = "${left},${top},${width}x${height}"
    }

    /**
     * Where each eye's picture lands on a [surfaceWidth] x [surfaceHeight] dual-eye surface for
     * a film whose per-eye shape is [filmAspect], at screen-size [scale]. Each eye is fitted and
     * centred in its own half. Used for tracing and tests; the shaders implement the same fit.
     */
    fun eyeRects(surfaceWidth: Int, surfaceHeight: Int, filmAspect: Float, scale: Float = 1f): Pair<EyeRect, EyeRect> {
        val half = surfaceWidth / 2
        if (half <= 0 || surfaceHeight <= 0 || filmAspect <= 0f) return EyeRect(0, 0, 0, 0) to EyeRect(half, 0, 0, 0)
        val viewAspect = half.toFloat() / surfaceHeight
        val s = scale.coerceIn(0.1f, 1f)
        val w = (if (filmAspect >= viewAspect) half.toFloat() else surfaceHeight * filmAspect) * s
        val h = (if (filmAspect >= viewAspect) half / filmAspect else surfaceHeight.toFloat()) * s
        // Rounded, not truncated: 1920 / 2.4f is 799.99994 in float.
        val wi = kotlin.math.round(w).toInt()
        val hi = kotlin.math.round(h).toInt()
        val x = (half - wi) / 2
        val y = (surfaceHeight - hi) / 2
        return EyeRect(x, y, wi, hi) to EyeRect(half + x, y, wi, hi)
    }

    /**
     * Keeps the last valid per-eye shape while the player briefly reports no picture (0x0
     * during a pipeline restart), so the eyes never jump to a 16:9 default and back.
     */
    fun heldAspect(sourceKnown: Boolean, computed: Float, lastValid: Float?): Float =
        if (sourceKnown || lastValid == null) computed else lastValid
}
