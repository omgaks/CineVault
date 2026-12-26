package com.sole.cinevault.picture

import org.junit.Assert.assertEquals
import org.junit.Test

class RequestedStatusLineTest {
    @Test
    fun requestedButUnavailableSaysSo() {
        assertEquals("Requested · not active · HDR passthrough", requestedStatusLine(true, "HDR passthrough"))
        assertEquals("Requested · not active", requestedStatusLine(true, ""))
    }

    @Test
    fun offStaysOff() {
        assertEquals("Off", requestedStatusLine(false, null))
        assertEquals("Not available", requestedStatusLine(false, "HDR passthrough"))
    }
}
