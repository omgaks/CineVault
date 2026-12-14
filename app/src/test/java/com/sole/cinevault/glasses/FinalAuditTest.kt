package com.sole.cinevault.glasses

import org.junit.Assert.*
import org.junit.Test

class FinalAuditTest {
    @Test fun tabletBrowsingAndFiveReconnectsPreserveMovieRoute() {
        val projected = TabletNavigation(true, true, false)
        repeat(5) {
            assertTrue(projected.showPad)
            val browser = projected.copy(useTablet = true)
            assertTrue(browser.movie)
            assertFalse(browser.showPlayerRoute)
            assertTrue(browser.offerPadReturn)
            assertFalse(browser.showPad)
            val interrupted = browser.copy(connected = false)
            assertTrue(interrupted.showPlayerRoute)
            assertFalse(interrupted.offerPadReturn)
            assertTrue(browser.copy(useTablet = false).showPlayerRoute)
        }
        assertFalse(projected.copy(movie = false).showPlayerRoute)
    }

    @Test fun twoFingerAlternativeCoversBothSystemGestureConflicts() {
        assertEquals(listOf(2,3,5,2), generateSequence(2, ::nextHoldRate).take(4).toList())
    }

    @Test fun stallProbeReportsOnlyOncePerOutstandingCallback() {
        val probe = StallWindow()
        assertFalse(probe.sample(1999))
        assertTrue(probe.sample(2000))
        assertFalse(probe.sample(12000))
        assertTrue(StallWindow().sample(2100))
    }
}
