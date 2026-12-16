package com.sole.cinevault

import org.junit.Assert.*
import org.junit.Test

class EndOfPlaybackTest {
    @Test fun exactEofOnlyResetsStartupWithoutRoundingOrPercentage() {
        assertEquals(0L, startupPosition(1_542_000L, 1_542_000L))
        assertEquals(1_534_000L, startupPosition(1_534_000L, 1_542_000L))
        assertEquals(1_541_999L, startupPosition(1_541_999L, 1_542_000L))
        assertEquals(1_534_000L, startupPosition(1_534_000L, 0L))
    }

    @Test fun interruptedOrStaleOrDuplicateCompletionCannotAdvance() {
        val latch = CompletionLatch()
        assertFalse(latch.accept(false, true, false))
        assertFalse(latch.accept(true, true, true))
        assertFalse(latch.accept(true, false, false))
        assertTrue(latch.accept(true, true, false))
        assertFalse(latch.accept(true, true, false))
        latch.playing()
        assertTrue(latch.accept(true, true, false))
    }
}
