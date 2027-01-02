package com.sole.cinevault

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatingNavTest {
    private val button = 58f
    private val pair = 128f

    private fun inside(areaW: Float, areaH: Float, stackH: Float, spot: FloatSpot) {
        val (x, y) = FloatingNavMath.corner(spot, areaW, areaH, button, stackH, 14f)
        assertTrue("$spot in $areaW x $areaH", x >= 0f && y >= 0f && x + button <= areaW + 0.01f && y + stackH <= areaH + 0.01f)
    }

    /** The product owner's rule: both buttons may go anywhere, and neither ever goes under the edge. */
    @Test fun noSpotAndNoDragEverLeavesTheScreen() {
        val screens = listOf(360f to 780f, 780f to 360f, 1067f to 711f, 711f to 1067f, 320f to 480f)
        val random = java.util.Random(27)
        for ((w, h) in screens) for (stack in listOf(button, pair)) {
            var spot = FloatSpot(1f, 0.94f)
            repeat(400) {
                spot = FloatingNavMath.dragged(spot, (random.nextFloat() - 0.5f) * 3000, (random.nextFloat() - 0.5f) * 3000, w, h, button, stack, 14f)
                // The same spot must also be safe after turning the device or leaving the Library.
                for ((w2, h2) in screens) for (other in listOf(button, pair)) inside(w2, h2, other, spot)
            }
        }
    }

    @Test fun aDragMovesTheButtonByTheSameDistance() {
        val from = FloatSpot(0.5f, 0.5f)
        val before = FloatingNavMath.corner(from, 1000f, 700f, button, pair, 14f)
        val after = FloatingNavMath.corner(FloatingNavMath.dragged(from, 100f, -60f, 1000f, 700f, button, pair, 14f), 1000f, 700f, button, pair, 14f)
        assertEquals(before.first + 100f, after.first, 0.5f)
        assertEquals(before.second - 60f, after.second, 0.5f)
    }

    @Test fun brokenSavedValuesStillGiveAVisibleButton() = inside(360f, 780f, pair, FloatSpot(99f, -4f))
}
