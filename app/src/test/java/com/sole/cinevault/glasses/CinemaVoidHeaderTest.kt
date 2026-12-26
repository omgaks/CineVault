package com.sole.cinevault.glasses

import org.junit.Assert.assertEquals
import org.junit.Test

/** B12-13: the A2 header's status rules (drawing and formatting use the device's locale). */
class CinemaVoidHeaderTest {
    @Test
    fun greenOnlyWhenConnectedAndDrawing() {
        assertEquals(GlassesLink.CONNECTED, glassesLink(displayConnected = true, presentationShowing = true))
        assertEquals(GlassesLink.WAITING, glassesLink(displayConnected = true, presentationShowing = false))
        assertEquals(GlassesLink.DISCONNECTED, glassesLink(displayConnected = false, presentationShowing = true))
        assertEquals(GlassesLink.DISCONNECTED, glassesLink(displayConnected = false, presentationShowing = false))
    }

    @Test
    fun theClockWakesAtEachMinuteBoundaryOnly() {
        assertEquals(60_000L, untilNextMinute(1_800_000L))
        assertEquals(1L, untilNextMinute(1_859_999L))
        assertEquals(30_000L, untilNextMinute(1_830_000L))
    }

    @Test
    fun timeComesBeforeTheDateInOneRow() {
        assertEquals("10:30 PM · Saturday, 26 December 2026", statusLine("10:30 PM", "Saturday, 26 December 2026"))
    }
}
