package com.sole.cinevault.glasses

import org.junit.Assert.*
import org.junit.Test

class DiagnosticBufferTest {
    @Test fun boundedAndClearable() {
        val log = DiagnosticBuffer(2)
        log.append("expired")
        log.append("start")
        log.append("x".repeat(700))
        assertEquals("start\n" + "x".repeat(512), log.text())
        log.clear()
        assertEquals("", log.text())
    }

    @org.junit.Test fun lostLinesAreCountedAndTheTraceSaysSo() {
        val log = DiagnosticBuffer(2)
        repeat(5) { log.append("$it") }
        org.junit.Assert.assertEquals(3, log.dropped)
        org.junit.Assert.assertTrue(droppedNote(3).contains("3 lines dropped"))
        org.junit.Assert.assertEquals("", droppedNote(0))
        log.clear(); org.junit.Assert.assertEquals(0, log.dropped)
    }
}
