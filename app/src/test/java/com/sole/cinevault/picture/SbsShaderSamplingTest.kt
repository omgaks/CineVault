package com.sole.cinevault.picture

import com.sole.cinevault.glasses.display.PackedEyeGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Pixel-level check of the side-by-side path, using a line-for-line CPU port of PictureShader's
 * eye mapping (GLSL lines "eyeSize = … ; eyeUv = fract(…); eyeOrigin = …; viewport …; swap …;
 * eyeSample clamp"). It runs every output pixel of a synthetic frame whose left half is "L" and
 * right half "R" and asserts what each eye shows. It tests the math, not the GPU: physical
 * calibration stays a b10 device check.
 */
class SbsShaderSamplingTest {
    private data class Uv(val u: Float, val v: Float)

    /** GLSL port for uLayout = 1 (side by side). Returns null where the shader draws black. */
    private fun sample(x: Int, y: Int, w: Int, h: Int, vx: Float, vy: Float, swap: Boolean, texelX: Float): Uv? {
        val cx = (x + 0.5f) / w
        val cy = (y + 0.5f) / h
        val sizeX = 0.5f
        var eu = (cx / sizeX) - floor(cx / sizeX)
        var ev = cy
        var originX = floor(cx / sizeX) * sizeX
        eu = (eu - 0.5f) / vx + 0.5f
        ev = (ev - 0.5f) / vy + 0.5f
        if (eu < 0f || ev < 0f || eu > 1f || ev > 1f) return null
        if (swap) originX = 0.5f - originX
        val u = originX + eu * sizeX
        // eyeSample clamp: every tap stays inside its source eye.
        val clamped = min(max(u, originX + 0.5f * texelX), originX + sizeX - 0.5f * texelX)
        return Uv(clamped, ev)
    }

    /** Shader viewport uniform as drawFrame computes it (no zoom or pan). */
    private fun viewport(filmAspect: Float, outputEyeAspect: Float): Pair<Float, Float> {
        val ratio = filmAspect / outputEyeAspect
        return min(1f, ratio) to min(1f, 1f / ratio)
    }

    private fun render(inputW: Int, inputH: Int, filmAspect: Float, swap: Boolean = false): Triple<Int, Int, Array<Array<Char?>>> {
        val (w, h) = PackedEyeGeometry.packedOutputSize(inputH, 16f / 9f)
        val (vx, vy) = viewport(filmAspect, 16f / 9f)
        val texel = 1f / inputW
        val out = Array(h) { y -> Array(w) { x -> sample(x, y, w, h, vx, vy, swap, texel)?.let { if (it.u < 0.5f) 'L' else 'R' } } }
        return Triple(w, h, out)
    }

    private fun assertNoCrosstalk(out: Array<Array<Char?>>, w: Int, leftShows: Char, rightShows: Char) {
        for (row in out) for (x in row.indices) {
            val c = row[x] ?: continue
            assertEquals("pixel x=$x", if (x < w / 2) leftShows else rightShows, c)
        }
    }

    @Test
    fun halfSbsScopeFilmFillsEachEyeWithNoCrosstalk() {
        // b9 Miles (1920x800 half SBS, 2.4:1 film): each eye 1920x800 after Media3's fit.
        val (w, h, out) = render(1920, 800, filmAspect = 2.4f)
        assertEquals(2844 to 800, w to h)
        assertNoCrosstalk(out, w, 'L', 'R')
        val drawnRows = out.count { row -> row[w / 4] != null }
        // 1920x800 inside a 1920x1080 eye is 74% of the eye's height.
        assertEquals(0.741f, drawnRows / h.toFloat(), 0.01f)
        assertNull(out[0][w / 4])
    }

    @Test
    fun fullSbsSixteenNineFillsTheWholeWindow() {
        val (w, h, out) = render(3840, 1080, filmAspect = 16f / 9f)
        assertEquals(3840 to 1080, w to h)
        assertNoCrosstalk(out, w, 'L', 'R')
        assertTrue(out.all { row -> row.all { it != null } })
    }

    @Test
    fun swapExchangesTheEyesOnly() {
        val (w, _, out) = render(1920, 1080, filmAspect = 16f / 9f, swap = true)
        assertNoCrosstalk(out, w, 'R', 'L')
    }

    @Test
    fun edgeTapsNeverReachTheOtherEye() {
        val (w, h) = PackedEyeGeometry.packedOutputSize(1080, 16f / 9f)
        val texel = 1f / 1920
        val lastLeft = sample(w / 2 - 1, h / 2, w, h, 1f, 1f, false, texel)!!
        assertTrue(lastLeft.u <= 0.5f - 0.5f * texel + 1e-6f)
        val firstRight = sample(w / 2, h / 2, w, h, 1f, 1f, false, texel)!!
        assertTrue(firstRight.u >= 0.5f + 0.5f * texel - 1e-6f)
    }

    @Test
    fun centreOfEachEyeSamplesTheCentreOfItsSourceEye() {
        val (w, h) = PackedEyeGeometry.packedOutputSize(1080, 16f / 9f)
        assertEquals(0.25f, sample(w / 4, h / 2, w, h, 1f, 1f, false, 1f / 1920)!!.u, 0.002f)
        assertEquals(0.75f, sample(3 * w / 4, h / 2, w, h, 1f, 1f, false, 1f / 1920)!!.u, 0.002f)
    }
}
