package com.sole.cinevault
import org.junit.Assert.*
import org.junit.Test

class CompletionPolicyTest {
    @Test fun invalidContainerRetryIsBoundedAndSeparateFromOrdinaryErrors() {
        val failure = IllegalStateException("IO", IllegalStateException("No valid varint length mask found"))
        assertEquals(1504000L, retryCheckpoint(1534000L, failure))
        assertEquals(0L, retryCheckpoint(8000L, failure))
        assertEquals(8000L, retryCheckpoint(8000L, java.io.IOException()))
    }
    @Test fun unknownAndLastNeverWrap() {
        assertNull(nextPlaylistIndex(-1, 3))
        assertNull(nextPlaylistIndex(2, 3))
        assertEquals(1, nextPlaylistIndex(0, 3))
    }
    @Test fun failureNearEndStillResumes() {
        assertNull(resumeCheckpoint(1542000, true, false))
        assertEquals(1534000L, resumeCheckpoint(1534000, false, false))
        assertNull(resumeCheckpoint(10000, false, true))
    }
}
