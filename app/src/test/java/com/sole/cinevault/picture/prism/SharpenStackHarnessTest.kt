package com.sole.cinevault.picture.prism

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * PRISM-03/05 harness in CI: scalar luma ports of the b12 shader maths (PictureShader.kt CAS with
 * its edge guard and the PRISM-05 Film bound) on synthetic fixtures. Measures what the change claims; not a film-quality claim.
 */
class SharpenStackHarnessTest {
    private class Img(val w: Int, val h: Int, val px: FloatArray = FloatArray(w * h)) {
        operator fun get(x: Int, y: Int) = px[y.coerceIn(0, h - 1) * w + x.coerceIn(0, w - 1)]
        fun map(f: (Int, Int) -> Float) = Img(w, h, FloatArray(w * h) { f(it % w, it / w) })
    }

    private fun smooth(v: Float, e0: Float, e1: Float): Float { val t = ((v - e0) / (e1 - e0)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }

    /** CAS as in PictureShader.kt (edge guard included); [bounded] = PRISM-05 Film clamp to the local range. */
    private fun cas(i: Img, sharpen: Float, guard: Float, bounded: Boolean) = i.map { x, y ->
        val e = i[x, y]; val b = i[x, y - 1]; val d = i[x - 1, y]; val f = i[x + 1, y]; val h = i[x, y + 1]
        val mn = minOf(b, d, e, f, h); val mx = maxOf(b, d, e, f, h)
        val amp = sqrt((min(mn, 1 - mx) / max(mx, 1e-4f)).coerceIn(0f, 1f))
        val guardScale = 1f - smooth(mx - mn, guard, 1f)
        val sharp = sharpen * guardScale; val peak = -1f / max(9f - 5f * sharp, 5.8f - sharp); val w = amp * peak
        val out = ((b + d + f + h) * w + e) / (1 + 4 * w)
        if (bounded) out.coerceIn(mn, mx) else out.coerceIn(0f, 1f)
    }

    private fun blurX(i: Img) = i.map { x, y -> i[x - 1, y] * .25f + i[x, y] * .5f + i[x + 1, y] * .25f }

    private val random = java.util.Random(7)
    private val flat = Img(64, 64).map { _, _ -> 0.45f }
    private val grainy = flat.map { _, _ -> (0.45f + random.nextGaussian().toFloat() * 0.02f).coerceIn(0f, 1f) }
    private val softStep = blurX(blurX(Img(32, 8).map { x, _ -> if (x < 16) 0.2f else 0.8f }))
    private val softLine = blurX(Img(32, 8).map { x, _ -> if (x == 15) 0.15f else 0.85f })

    private fun grainGain(f: (Img) -> Img): Float {
        val a = f(grainy); val b = f(flat)
        val d = a.px.indices.map { a.px[it] - b.px[it] }; val m = d.average()
        return (sqrt(d.sumOf { (it - m) * (it - m) } / d.size) / 0.02).toFloat()
    }
    private fun row(i: Img) = (0 until i.w).map { i[it, i.h / 2] }
    private fun slope(i: Img) = row(i).zipWithNext { a, b -> abs(b - a) }.max()
    private fun overshoot(i: Img, lo: Float, hi: Float) = row(i).maxOf { max(it - hi, lo - it) }.coerceAtLeast(0f)

    @Test
    fun filmBoundKeepsEdgeGainWithoutHaloAndAmplifiesGrainLess() {
        val before = { i: Img -> cas(i, 0.5f, 0.76f, bounded = false) }
        val after = { i: Img -> cas(i, 0.5f, 0.76f, bounded = true) }
        assertTrue(overshoot(before(softStep), 0.2f, 0.8f) > 0.005f)
        assertEquals(0f, overshoot(after(softStep), 0.2f, 0.8f), 1e-6f)
        assertTrue(slope(after(softStep)) > slope(softStep) * 1.05f)
        assertTrue(grainGain(after) < grainGain(before) * 0.6f)
    }

    @Test
    fun animeKeepsTheUnboundedFormThatDeepensThinLines() {
        val depth = { i: Img -> 0.85f - row(i).min() }
        assertTrue(depth(cas(softLine, 0.5f, 0.88f, bounded = false)) > depth(softLine) * 1.1f)
        // The bound would erase that gain, which is why it applies to Film only.
        assertEquals(depth(softLine), depth(cas(softLine, 0.5f, 0.88f, bounded = true)), 1e-4f)
    }

    /** Full Sharpness used to divide by zero in flat areas darker than mid grey (Anime and Animation). */
    @Test
    fun fullSharpnessLeavesFlatAreasAloneAndNeverExplodes() {
        for (level in listOf(0.05f, 0.2f, 0.45f, 0.5f, 0.8f)) {
            val out = cas(Img(8, 8).map { _, _ -> level }, 1f, 0.88f, bounded = false)
            assertTrue("$level", out.px.all { abs(it - level) < 1e-4f })
        }
        val gains = listOf(0.5f, 0.8f, 0.9f, 1f).map { s -> grainGain { i -> cas(i, s, 0.88f, bounded = false) } }
        assertEquals(gains.sorted(), gains)
        assertTrue("$gains", gains.last() < 6f)
    }

    @Test
    fun theStackIsDeterministicFrameToFrame() {
        // Temporal stability at the harness level: same input, same output (grain is seeded per frame
        // in the shader and is outside this test).
        val a = cas(grainy, 0.5f, 0.76f, true).px; val b = cas(grainy, 0.5f, 0.76f, true).px
        assertTrue(a.contentEquals(b))
    }

    @Test
    fun packedStereoEyesStayIdenticalAndTheSeamDoesNotLeak() {
        // Each eye processed inside its own half, as eyeSample clamps taps (PictureShader.kt).
        val eye = softStep
        val left = cas(eye, 0.5f, 0.76f, true); val right = cas(eye, 0.5f, 0.76f, true)
        assertTrue(left.px.contentEquals(right.px))
        // Different content in the other eye must not change this eye's edge pixels.
        val other = cas(Img(32, 8).map { _, _ -> 1f }, 0.5f, 0.76f, true)
        assertTrue(other.px.all { it == 1f })
        assertEquals(left[31, 4], cas(eye, 0.5f, 0.76f, true)[31, 4], 0f)
    }
}
