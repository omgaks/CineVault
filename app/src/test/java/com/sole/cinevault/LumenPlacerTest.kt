package com.sole.cinevault

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LumenPlacerTest {
    private fun place(w: Float, h: Float, projected: Boolean = false, size: LumenSize = LumenSize.L, font: Float = 1f) =
        LumenPlacer.place(w, h, size, font, 14f, 150f, 226f, projected)

    @Test fun uprightPhoneUsesASheetBelowTheFilm() {
        val p = place(360f, 800f)
        assertEquals(LumenTakeover.TRANSPORT, p.takeover)
        assertEquals(344f, p.widthDp, 0.01f)
        assertTrue(p.maxHeightDp <= 800f / 2)
    }

    @Test fun sidewaysPhoneUsesTheRightSideAndLeavesTheFilm() {
        val p = place(800f, 360f)
        assertEquals(LumenTakeover.ALL, p.takeover)
        assertTrue(p.widthDp <= 800f / 2)
        assertEquals(344f, p.maxHeightDp, 0.01f)
    }

    @Test fun tabletKeepsPillsAndTransportAndStaysNearHalfHeight() {
        for ((w, h) in listOf(1067f to 711f, 711f to 1067f, 1280f to 800f)) {
            val p = place(w, h)
            assertEquals(LumenTakeover.NONE, p.takeover)
            assertEquals(226f, p.endDp, 0.01f)
            assertTrue(p.maxHeightDp <= h * 0.58f + 0.01f || p.maxHeightDp <= 260f)
        }
    }

    @Test fun glassesNeverLoseTheirControls() {
        assertEquals(LumenTakeover.NONE, LumenPlacer.takeover(480f, 540f, projected = true))
        assertEquals(LumenTakeover.NONE, LumenPlacer.takeover(960f, 400f, projected = true))
    }

    @Test fun everyWindowFitsOnItsScreen() {
        for (w in 320..1400 step 40) for (h in 320..1400 step 40) for (size in LumenSize.entries) for (font in listOf(1f, 1.6f)) {
            val p = place(w.toFloat(), h.toFloat(), size = size, font = font)
            assertTrue("$w x $h", p.widthDp + p.endDp <= w + 0.01f || p.takeover == LumenTakeover.NONE)
            assertTrue("$w x $h", p.widthDp <= w * 0.6f + 0.01f || p.takeover == LumenTakeover.TRANSPORT)
            assertTrue("$w x $h", p.maxHeightDp <= maxOf(h.toFloat(), 120f))
        }
    }
}
