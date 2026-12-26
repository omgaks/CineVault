package com.sole.cinevault.playback

import org.junit.Assert.*
import org.junit.Test

class EmergencyRefillTest {
    @Test fun stalledEndDoesNotRearmEvenWhenParentOscillates() {
        val floor = LoadFloor()
        val budget = EmergencyRefill(true)
        fun next(t: Long, parent: Boolean): Boolean {
            val request = floor.allow(parent, 650, 1f)
            return budget.permit(!parent && request, 650, 0, 0, Long.MAX_VALUE, t)
        }
        assertTrue(next(0, false))
        assertFalse(next(2000, false))
        repeat(10000) { assertFalse(next(3000L + it, it % 2 == 0)) }
    }

    @Test fun byteTimeAndHeapLimitsAreIndependent() {
        val b = EmergencyRefill(true)
        fun ask(t: Long, bytes: Int = 0, ahead: Long = 600) =
            b.permit(true, ahead, t, bytes, Long.MAX_VALUE, t)
        assertTrue(ask(0))
        assertFalse(ask(50, 4 shl 20))
        assertFalse(ask(60, ahead = 8000))
        assertTrue(ask(100))
        assertFalse(ask(8100))
        assertFalse(EmergencyRefill(false).permit(true, 10, 0, 0, 1, 0))
        assertFalse(EmergencyRefill(true).permit(true, 10, 0, 36 shl 20, Long.MAX_VALUE, 0))
    }

    @Test fun inFlightOvershootCannotBuyAnotherRefillAtTheAbsoluteCap() {
        val refill = EmergencyRefill(false)
        fun ask(t: Long, mb: Int, ahead: Long) =
            refill.permit(true, ahead, t, mb shl 20, Long.MAX_VALUE, t)
        assertTrue(ask(0, 155, 500))
        assertFalse(ask(100, 162, 800))
        assertFalse(ask(200, 150, 500))
        assertFalse(ask(300, 160, 8000))
        assertFalse(ask(400, 160, 500))
    }
}
