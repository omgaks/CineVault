package com.sole.cinevault.glasses.capture

import org.junit.Assert.assertEquals
import org.junit.Test

class CaptureIndicatorTest {
    @Test
    fun idleShowsCapture() =
        assertEquals("Capture", captureIndicator(null, false, 0, false, false, 0))

    @Test
    fun traceAloneShowsItsClock() =
        assertEquals("● Trace 1:05", captureIndicator(null, false, 0, true, false, 65))

    @Test
    fun videoDuringATraceShowsBoth() =
        assertEquals("● Clip 0:09 · ● Trace 2:00", captureIndicator(CaptureKind.Clip, false, 9, true, false, 120))

    @Test
    fun pausedTraceIsLabelled() =
        assertEquals("Trace paused 0:30", captureIndicator(null, false, 0, true, true, 30))
}
