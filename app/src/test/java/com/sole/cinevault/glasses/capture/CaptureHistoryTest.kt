package com.sole.cinevault.glasses.capture

import org.junit.Assert.*
import org.junit.Test

class CaptureHistoryTest {
    @Test fun boundedTimelineRejectsTraversalMalformedAndCrossTypeReferences() {
        val sample = CaptureEvent(1234, CaptureKind.Frame, CaptureResult.SAVED, 0, true, "A.png")
        assertEquals(sample, CaptureEvent.decode(sample.encode()))
        for (bad in listOf("../A.png", "file:///A.png", "A.txt", "A|B.png", "/private.png")) {
            assertNull(CaptureEvent.decode(sample.copy(reference = bad).encode()))
        }
        assertNull(CaptureEvent.decode(sample.copy(result = CaptureResult.FAILED).encode()))
        val rows = historyRows((230L downTo 1L).asSequence().map { sample.copy(timestamp = it).encode() })
        assertEquals(200, rows.size)
        assertEquals(31L, rows.last().timestamp)
    }

    @Test fun eventsSurviveMissingFilesAndInterruptions() {
        for (kind in CaptureKind.entries) for (result in CaptureResult.entries) {
            val event = CaptureEvent(2, kind, result, 14, false)
            assertEquals(event, CaptureEvent.decode(event.encode()))
        }
    }

    @Test fun filtersRetainInterruptionsAndIncludeMidnight() {
        val entry = CaptureEvent(1000, CaptureKind.Clip, CaptureResult.INTERRUPTED, 3, false)
        assertTrue(entry.matches(null, 0))
        assertTrue(entry.matches(CaptureKind.Clip, 1000))
        assertFalse(entry.matches(CaptureKind.Frame, 0))
        assertFalse(entry.matches(null, 1001))
    }
}
