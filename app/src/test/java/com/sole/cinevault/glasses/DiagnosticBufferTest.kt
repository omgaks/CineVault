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
}
