package com.sole.cinevault.glasses.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** B12-06: automatic trace saving, default restore and interrupted-trace recovery. */
class TraceSavingTest {
    @get:Rule val temp = TemporaryFolder()

    @Test
    fun privateTestPackagesAreRecognisedWithOrWithoutTheChannel() {
        assertTrue(isPrivateTestIdentity("com.sole.cinevault.testb4", "CI"))
        assertTrue(isPrivateTestIdentity("com.sole.cinevault.test", "Local"))
        assertTrue(isPrivateTestIdentity("com.sole.cinevault", "Private test"))
        assertFalse(isPrivateTestIdentity("com.sole.cinevault", "Production"))
        assertFalse(isPrivateTestIdentity("com.sole.cinevault.testing.extra", "Production"))
        assertFalse(isPrivateTestIdentity("com.sole.cinevaulttest", "Production"))
    }

    @Test
    fun aStoredOffIsRestoredOnceInPrivateTestBuilds() {
        // b11 owner state: "off" stored before b12.
        assertEquals(true to true, traceExportPreference(stored = false, restored = false, privateTest = true))
        // After the one-time restore an explicit opt-out is respected.
        assertEquals(false to false, traceExportPreference(stored = false, restored = true, privateTest = true))
        assertEquals(true to false, traceExportPreference(stored = null, restored = true, privateTest = true))
    }

    @Test
    fun productionKeepsItsOffDefaultAndAnyExplicitChoice() {
        assertEquals(false to false, traceExportPreference(stored = null, restored = false, privateTest = false))
        assertEquals(true to false, traceExportPreference(stored = true, restored = false, privateTest = false))
        assertEquals(false to false, traceExportPreference(stored = false, restored = false, privateTest = false))
    }

    @Test
    fun checkpointsReplaceAtomicallyAndLeaveNoTemporaryFile() {
        val dir = temp.newFolder("p")
        val store = TraceCheckpoints(dir)
        store.write("t1", "first")
        store.write("t1", "second")
        assertEquals("second", store.file("t1").readText())
        assertEquals(listOf("t1"), store.pending())
        assertFalse(File(dir, "t1.trace.ckpt.tmp").exists())
    }

    @Test
    fun anInterruptedTraceIsRecoveredAsAPrivateTextFileWithANote() {
        val dir = temp.newFolder("p")
        val store = TraceCheckpoints(dir)
        store.write("t1", "header\nline 1\nline 2\n")
        val text = store.recover("t1", "--- interrupted ---")
        assertEquals("header\nline 1\nline 2\n--- interrupted ---\n", text)
        assertEquals(text, File(dir, "t1.txt").readText())
        assertTrue(store.pending().isEmpty())
    }

    @Test
    fun recoveryNeverOverwritesATraceThatWasAlreadySaved() {
        val dir = temp.newFolder("p")
        File(dir, "t1.txt").writeText("complete")
        val store = TraceCheckpoints(dir)
        store.write("t1", "partial")
        assertNull(store.recover("t1", "note"))
        assertEquals("complete", File(dir, "t1.txt").readText())
        assertTrue(store.pending().isEmpty())
    }

    @Test
    fun aNormalStopClearsItsCheckpoint() {
        val dir = temp.newFolder("p")
        val store = TraceCheckpoints(dir)
        store.write("t1", "x")
        store.clear("t1")
        assertTrue(store.pending().isEmpty())
    }

    @Test
    fun twoRecordingsInTheSameSecondKeepSeparateCheckpoints() {
        val dir = temp.newFolder("p")
        val store = TraceCheckpoints(dir)
        store.write("CineVault_b12_Trace_20261226_101500_ab12", "a")
        store.write("CineVault_b12_Trace_20261226_101500_cd34", "b")
        assertEquals(2, store.pending().size)
        store.recover("CineVault_b12_Trace_20261226_101500_ab12", "n")
        store.recover("CineVault_b12_Trace_20261226_101500_cd34", "n")
        assertEquals(2, dir.listFiles()!!.count { it.name.endsWith(".txt") })
    }

    @Test
    fun checkpointsBelongToTheirProfileFolder() {
        val main = TraceCheckpoints(temp.newFolder("main"))
        val other = TraceCheckpoints(temp.newFolder("other"))
        main.write("t1", "x")
        assertTrue(other.pending().isEmpty())
    }

    @Test
    fun latestTraceReportsTheExactPublicPathOnlyWhenSavedThere() {
        val public = LatestTrace("CineVault_b12_Trace_x", "CineVault_b12_Trace_x.txt", "content://x", 1L, false)
        assertEquals("Downloads/CineVault/Traces/CineVault_b12_Trace_x.txt", public.publicPath)
        assertTrue(public.inDownloads)
        val private = public.copy(downloadsName = null, uri = null)
        assertNull(private.publicPath)
        assertFalse(private.inDownloads)
    }

    @Test
    fun theStatusLineSaysWhenATraceIsFullPausedOrStillRunning() {
        assertTrue(traceStatusLine(false, false, 0, "").contains("before connecting"))
        assertTrue(traceStatusLine(true, false, 0, "").contains("Recording"))
        assertTrue(traceStatusLine(true, true, 0, "").contains("paused"))
        assertTrue(traceStatusLine(true, false, 12, "").contains("12 lines"))
        assertEquals("Trace saved privately · x.txt", traceStatusLine(false, false, 0, "Trace saved privately · x.txt"))
        assertFalse(traceStatusLine(false, false, 0, "Saved to Gallery").contains("Gallery"))
    }
}
