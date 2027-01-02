package com.sole.cinevault.glasses.continuity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** B12-01 Continuity: the two transition patterns seen on owner devices, from callbacks only. */
class DisplayContinuityTrackerTest {
    private fun snap(id: Int, product: String = "a1b2c3", w: Int = 1920, h: Int = 1080, hz: Float = 60f) =
        DisplaySnapshot(id, product, w, h, hz)

    @Test
    fun xiaomiPatternRemoveThenAddIsAReconnectOfTheSameProduct() {
        val t = DisplayContinuityTracker()
        assertEquals(DisplayTransition.NEW_DISPLAY, t.added(snap(2), 0))
        assertEquals(DisplayTransition.DISCONNECTED, t.removed(2, 10_000))
        // The glasses come back in 3D as a new logical display with the same product identity.
        assertEquals(DisplayTransition.RECONNECT_SAME_PRODUCT, t.added(snap(3, w = 3840), 11_500))
    }

    @Test
    fun modeChangeOnTheSameDisplayIsNotAReconnect() {
        val t = DisplayContinuityTracker()
        t.added(snap(2), 0)
        assertEquals(DisplayTransition.MODE_CHANGE_SAME_DISPLAY, t.changed(snap(2, w = 3840)))
        assertNull(t.changed(snap(2, w = 3840))) // nothing moved
        assertNull(t.changed(snap(9))) // another display
    }

    @Test
    fun aLongGapOrAnotherProductIsANewDisplay() {
        val t = DisplayContinuityTracker()
        t.added(snap(2), 0)
        t.removed(2, 1_000)
        assertEquals(DisplayTransition.NEW_DISPLAY, t.added(snap(3), 60_000))
        t.removed(3, 61_000)
        assertEquals(DisplayTransition.NEW_DISPLAY, t.added(snap(4, product = "ffffff"), 62_000))
    }

    @Test
    fun unknownProductIdentityNeverClaimsTheSameProduct() {
        val t = DisplayContinuityTracker()
        t.added(snap(2, product = "-"), 0)
        t.removed(2, 100)
        assertEquals(DisplayTransition.NEW_DISPLAY, t.added(snap(3, product = "-"), 500))
    }

    @Test
    fun productHashIsShortStableAndNeverTheRawIdentity() {
        val h = productHash("RNO", "1234", 2025)
        assertEquals(6, h.length)
        assertEquals(h, productHash("RNO", "1234", 2025))
        assertNotEquals(h, productHash("RNO", "1235", 2025))
        assertEquals("-", productHash(null, null, -1))
    }
}
