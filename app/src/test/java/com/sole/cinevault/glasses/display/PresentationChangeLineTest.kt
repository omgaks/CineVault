package com.sole.cinevault.glasses.display

import org.junit.Assert.assertTrue
import org.junit.Test

class PresentationChangeLineTest {
    @Test
    fun windowStillAtOldModeIsFlagged() {
        val line = presentationChangeLine(60, 3840, 1080, 1919, 1079, 4, "RESUMED")
        assertTrue(line, line.contains("matches=false"))
    }

    @Test
    fun windowThatFollowedTheModeMatches() {
        val line = presentationChangeLine(62, 1920, 1080, 1919, 1079, 5, "RESUMED")
        assertTrue(line, line.contains("matches=true"))
        assertTrue(line, line.contains("generation=5"))
    }
}
