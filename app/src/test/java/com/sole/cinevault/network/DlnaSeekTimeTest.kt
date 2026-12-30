package com.sole.cinevault.network

import org.junit.Assert.*
import org.junit.Test

class DlnaSeekTimeTest {
    @Test fun formatsWholeSecondsAndBoundaries() {
        assertEquals("00:00:00", formatDlnaSeekTime(0L))
        assertEquals("00:00:59", formatDlnaSeekTime(59000L))
        assertEquals("00:01:00", formatDlnaSeekTime(60000L))
        assertEquals("01:00:00", formatDlnaSeekTime(3600000L))
        assertEquals("01:15:00", formatDlnaSeekTime(4500000L))
        assertEquals("100:00:00", formatDlnaSeekTime(360000000L))
    }

    @Test fun truncatesFractionalSecondsWithoutOvershooting() {
        assertEquals("00:00:00", formatDlnaSeekTime(999L))
        assertEquals("00:00:59", formatDlnaSeekTime(59999L))
        assertEquals("00:59:59", formatDlnaSeekTime(3599999L))
    }

    @Test fun rejectsNegativeAndExcessivePositions() {
        assertNull(formatDlnaSeekTime(-1L))
        assertNull(formatDlnaSeekTime(Long.MIN_VALUE))
        assertNull(formatDlnaSeekTime(Long.MAX_VALUE))
        assertNull(formatDlnaSeekTime(3600000000000000L))
        assertEquals("999999999:59:59", formatDlnaSeekTime(3599999999999999L))
    }

    @Test fun roundTripsThroughPositionParser() {
        listOf(0L, 999L, 1001L, 59999L, 3600123L, 360000000L,
            3599999999999999L).forEach { position ->
            val target = formatDlnaSeekTime(position)!!
            assertEquals(position / 1000L * 1000L, parseDlnaTimeMs(target))
        }
    }
}
