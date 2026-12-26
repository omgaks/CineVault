package com.sole.cinevault.glasses.capture

import com.sole.cinevault.glasses.preRoll
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/** Session diagnostics and automatic trace export (post-b7 package). */
class TraceExportTest {
    @Test fun fileNameCarriesBuildKindAndLocalTimeOnly() {
        val default = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Apia"))
            val at = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 22, 18, 30, 25) }.timeInMillis
            assertEquals("CineVault_b8_Trace_20261222_183025.txt", traceFileName(8, "Trace", at))
            assertEquals("CineVault_b8_Session_20261222_183025.txt", traceFileName(8, "Session", at))
        } finally {
            TimeZone.setDefault(default)
        }
    }

    @Test fun tracesGoToTheCineVaultTracesFolderInDownloads() {
        assertEquals("Download/CineVault/Traces/", TRACE_DOWNLOADS_FOLDER)
    }

    @Test fun preRollIsMarkedAndKeepsOrder() {
        val lines = preRoll(listOf("a", "b"))
        assertEquals("--- before trace start (2 session events) ---", lines.first())
        assertEquals(listOf("[before] a", "[before] b"), lines.subList(1, 3))
        assertEquals("--- trace ---", lines.last())
        assertTrue(preRoll(emptyList()).isEmpty())
    }

    @Test fun manualTraceRunsMuchLongerThanVideo() {
        val video = CaptureClock.forKind(CaptureKind.Clip)
        assertTrue(video.tick(0, false))
        assertFalse(video.tick(91_000, false))
        val trace = CaptureClock.forKind(CaptureKind.Trace)
        assertTrue(trace.tick(0, false))
        assertTrue(trace.tick(10 * 60_000L, false))
        assertFalse(trace.tick(21 * 60_000L, false))
    }
}
