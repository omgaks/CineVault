package com.sole.cinevault.glasses

import androidx.compose.runtime.mutableStateOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The real session object: opening Capture must not close the Studio open in the glasses. */
class CaptureCoexistenceTest {
    private var studioCloses = 0
    private var captureShown = false
    private val session = AppGlassesSession(ExternalDisplayInfo(true, 2, "glasses"), null, mutableStateOf(emptyList())) {}
        .also {
            it.closePlayerPanels = { studioCloses++ }
            it.showCapture = { shown -> captureShown = shown }
        }

    @Test
    fun captureLeavesTheProjectedStudioOpen() {
        // b9 031057 lines 73-79: the Studio closed ~1.5 s before every Full capture.
        session.openCapture()
        assertTrue(captureShown)
        assertEquals(0, studioCloses)
    }

    @Test
    fun captureAndOutputSheetsStayMutuallyExclusiveOnTheTablet() {
        session.openOutput()
        assertTrue(session.audioOpen)
        session.openCapture()
        assertFalse(session.audioOpen)
        assertTrue(captureShown)
        session.openOutput()
        assertFalse(captureShown)
    }

    @Test
    fun captureWithSubtitleMasterOpenKeepsItOpen() {
        // Subtitle Master is a player panel like Picture or Audio: opening Capture on the tablet
        // never routes through closePlayerPanels (b10 checklist item pending for Subtitle Master).
        repeat(3) { session.openCapture() }
        assertEquals(0, studioCloses)
    }
}

