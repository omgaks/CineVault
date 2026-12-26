package com.sole.cinevault.glasses.display

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

/** b8 P0: native SBS geometry. Rectangles are pixels on the 3840x1080 dual-eye surface. */
class PackedEyeGeometryTest {
    private val surfaceW = 3840
    private val surfaceH = 1080
    private val surfaceEyeAspect = surfaceW / 2f / surfaceH // 1.7778

    /**
     * Model of what reaches the glasses: Media3 fits the last pass's frame onto the surface with
     * its shape kept (Presentation.LAYOUT_SCALE_TO_FIT), and inside that frame the enhancement
     * pass letterboxes each eye to [filmAspect]. Returns the left eye's picture (x, y, w, h).
     */
    private fun leftEyeOnSurface(frameW: Int, frameH: Int, filmAspect: Float): IntArray {
        val frameAspect = frameW.toFloat() / frameH
        val surfaceAspect = surfaceW.toFloat() / surfaceH
        val drawnW = if (frameAspect >= surfaceAspect) surfaceW.toFloat() else surfaceH * frameAspect
        val drawnH = if (frameAspect >= surfaceAspect) surfaceW / frameAspect else surfaceH.toFloat()
        val drawnX = (surfaceW - drawnW) / 2
        val drawnY = (surfaceH - drawnH) / 2
        // Per-eye letterbox inside the frame, using the surface's eye shape (shader ratio).
        val ratio = filmAspect / surfaceEyeAspect
        val fx = minOf(1f, ratio)
        val fy = minOf(1f, 1f / ratio)
        val eyeW = drawnW / 2
        val x = drawnX + eyeW * (1 - fx) / 2
        val y = drawnY + drawnH * (1 - fy) / 2
        return intArrayOf(x.roundToInt(), y.roundToInt(), (eyeW * fx).roundToInt(), (drawnH * fy).roundToInt())
    }

    @Test fun b8DefectIsReproducedByTheOldSourceShapedOutput() {
        // b8: half-SBS 1920x800 film; the pass returned its input size.
        val eye = leftEyeOnSurface(1920, 800, filmAspect = 2.4f)
        assertEquals(624f, eye[0].toFloat(), 2f)   // screenshot: picture starts at x 624
        assertEquals(140f, eye[1].toFloat(), 2f)   // and y 140
        assertEquals(1296f, eye[2].toFloat(), 2f)  // each eye only 1296 wide, against the seam
        assertEquals(800f, eye[3].toFloat(), 2f)
    }

    @Test fun surfaceShapedOutputFillsEachEyeAt2point4() {
        val (w, h) = PackedEyeGeometry.packedOutputSize(800, surfaceEyeAspect)
        assertEquals(2844 to 800, w to h)
        val eye = leftEyeOnSurface(w, h, filmAspect = 2.4f)
        assertEquals(0f, eye[0].toFloat(), 2f)
        assertEquals(140f, eye[1].toFloat(), 2f)
        assertEquals(1920f, eye[2].toFloat(), 2f)
        assertEquals(800f, eye[3].toFloat(), 2f)
    }

    @Test fun expectedRectsCentreEachEyeInItsOwnHalf() {
        val (left, right) = PackedEyeGeometry.eyeRects(surfaceW, surfaceH, 2.4f)
        assertEquals(PackedEyeGeometry.EyeRect(0, 140, 1920, 800), left)
        assertEquals(PackedEyeGeometry.EyeRect(1920, 140, 1920, 800), right)
    }

    @Test fun narrowerFilmsArePillarboxedPerEyeNotAcrossTheSeam() {
        val (left, right) = PackedEyeGeometry.eyeRects(surfaceW, surfaceH, 4f / 3f)
        assertEquals(1440, left.width)
        assertEquals(240, left.left)              // centred in 0..1920
        assertEquals(1920 + 240, right.left)      // centred in 1920..3840
        assertEquals(1080, left.height)
    }

    @Test fun screenSizeShrinksEachEyeAroundItsOwnCentre() {
        val (left, right) = PackedEyeGeometry.eyeRects(surfaceW, surfaceH, 2.4f, scale = 0.95f)
        assertEquals(1824, left.width)
        assertEquals(48, left.left)
        assertEquals(1920 + 48, right.left)
        assertTrue(left.top > 140)
    }

    @Test fun lastValidShapeIsHeldThroughTransientZeroSize() {
        assertEquals(2.4f, PackedEyeGeometry.heldAspect(sourceKnown = false, computed = 16f / 9, lastValid = 2.4f), 0f)
        assertEquals(1.85f, PackedEyeGeometry.heldAspect(sourceKnown = true, computed = 1.85f, lastValid = 2.4f), 0f)
        assertEquals(16f / 9, PackedEyeGeometry.heldAspect(sourceKnown = false, computed = 16f / 9, lastValid = null), 0f)
    }

    @Test fun monoAndSbsShareTheSameOutputShape() {
        // The 2D mono stage was already surface-shaped; both now use one helper.
        assertEquals(PackedEyeGeometry.packedOutputSize(692, surfaceEyeAspect).first.toFloat() / 692,
            2 * surfaceEyeAspect, 0.01f)
    }

    @Test fun nativeSbsDrawsAtFullRowsWithoutMovingEitherEye() {
        for ((rows, film) in listOf(800 to 2.4f, 1080 to 16f / 9f, 692 to 2.77f, 720 to 16f / 9f)) {
            val (oldW, oldH) = PackedEyeGeometry.packedOutputSize(rows, surfaceEyeAspect)
            val (w, h) = PackedEyeGeometry.nativeSbsOutputSize(rows, surfaceEyeAspect)
            assertEquals(3840 to 1080, w to h)
            val before = leftEyeOnSurface(oldW, oldH, film); val after = leftEyeOnSurface(w, h, film)
            for (k in 0..3) assertEquals("film $film edge $k", before[k].toFloat(), after[k].toFloat(), 2f)
        }
    }
}
