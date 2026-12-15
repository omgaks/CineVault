package com.sole.cinevault
import org.junit.Assert.*
import org.junit.Test

class CompletionPolicyTest {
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
