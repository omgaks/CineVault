package com.sole.cinevault.glasses.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteStatusTest {
    @Test fun onlyWhatAndroidReportsIsCalledPlaying() {
        assertEquals("Playing on Device speaker", routeStatus("Device speaker", "Device speaker"))
        assertEquals("Playing on Buds", routeStatus(null, "Buds"))
        assertTrue(routeStatus("Device speaker", "External display / HDMI audio").contains("hasn't switched"))
        assertTrue(routeStatus("Device speaker", null).contains("not confirmed"))
        assertTrue(routeStatus(null, null).startsWith("Playing on Android's"))
    }
}
