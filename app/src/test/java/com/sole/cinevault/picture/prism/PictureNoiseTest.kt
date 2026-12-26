package com.sole.cinevault.picture.prism

import com.sole.cinevault.picture.PictureNoise
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

/** PRISM-05 F5: the grain is even, unbiased, uncorrelated, and exact in 32-bit float. */
class PictureNoiseTest {
    private val w = 640
    private val h = 360
    private fun field(frame: Float) = FloatArray(w * h) { PictureNoise.noise01(it % w, it / w, frame) }

    private fun correlation(a: FloatArray, b: FloatArray, dx: Int, dy: Int): Double {
        val ma = a.average(); val mb = b.average(); var sum = 0.0; var va = 0.0; var n = 0
        for (y in 0 until h - dy) for (x in 0 until w - dx) {
            val u = a[y * w + x] - ma
            sum += u * (b[(y + dy) * w + x + dx] - mb); va += u * u; n++
        }
        return sum / va
    }

    @Test
    fun uniformAcrossTenEqualBands() {
        val counts = IntArray(10); field(7f).forEach { assertTrue(it >= 0f && it < 1f); counts[(it * 10).toInt()]++ }
        counts.forEach { assertEquals(1.0, it * 10.0 / (w * h), 0.03) }
    }

    @Test
    fun neighboursAndPeriodsDoNotRepeat() {
        val f = field(7f)
        listOf(1 to 0, 0 to 1, 1 to 1, 361 to 0, 529 to 0, 0 to 19, 23 to 0).forEach { (dx, dy) ->
            assertTrue("shift $dx,$dy", abs(correlation(f, f, dx, dy)) < 0.02)
        }
    }

    @Test
    fun framesDifferInsteadOfSliding() {
        val a = field(PictureNoise.frameIndex(0)); val b = field(PictureNoise.frameIndex(41_667))
        for (dy in 0..3) for (dx in 0..3) assertTrue(abs(correlation(a, b, dx, dy)) < 0.02)
    }

    @Test
    fun grainKeepsItsOldStrengthAndDoesNotTintBrightness() {
        val g = field(7f).map { PictureNoise.triangular(it).toDouble() }
        assertTrue(g.all { it in -1.0..1.0 })
        assertEquals(0.0, g.average(), 0.004)
        assertEquals(0.408, sqrt(g.sumOf { it * it } / g.size), 0.005) // the sum of two hashes was .408
    }

    @Test
    fun everyIntermediateIsExactIn32BitFloat() {
        assertTrue((46L * 528 + 1) * 528 < 1L shl 24)
        assertTrue((38L * 360 + 1) * 360 < 1L shl 24)
        // Both polynomials really are permutations: no value is lost or repeated.
        assertEquals(529, (0L until 529).map { (46 * it + 1) * it % 529 }.toSet().size)
        assertEquals(361, (0L until 361).map { (38 * it + 1) * it % 361 }.toSet().size)
    }

    @Test
    fun frameIndexStaysInRangeForAnyTimestamp() {
        listOf(0L, 41_667L, 7_200_000_000L, -5_000L, Long.MAX_VALUE).forEach {
            assertTrue(PictureNoise.frameIndex(it) in 0f..528f)
        }
        assertNotEquals(PictureNoise.frameIndex(0), PictureNoise.frameIndex(41_667))
        assertFalse(PictureNoise.GLSL.contains("sin("))
    }
}
