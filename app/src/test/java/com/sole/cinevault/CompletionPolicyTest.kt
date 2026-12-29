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
    @Test fun parserRetriesSurviveBackwardKeyframesAndRejectUnsafeTails() {
        val recovery = ContainerRecovery()
        assertNull(recovery.claim(5_684_000, 5_690_000, true))
        assertNull(recovery.claim(1000, -1, true))
        assertNull(recovery.claim(1000, 900_000, false))
        assertEquals(0, recovery.attempts)
        assertEquals(33_000L, recovery.claim(30_000, 900_000, true))
        assertEquals(44_000L, recovery.claim(29_000, 900_000, true))
        assertNull(recovery.claim(28_000, 900_000, true))
        assertEquals(203_000L, recovery.claim(200_000, 900_000, true))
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

    @Test fun damagedElementSkipsTwiceThenStops() {
        val duration = 8_480_000L
        assertEquals(8_213_000L, containerSkipTarget(8_210_000L, duration, 0))
        assertEquals(8_225_000L, containerSkipTarget(8_210_000L, duration, 1))
        assertNull(containerSkipTarget(8_210_000L, duration, 2))
    }

    @Test fun damagedTailIsNeverSkippedIntoTheEnd() {
        assertNull(containerSkipTarget(8_478_000L, 8_480_000L, 0))
        assertEquals(10_003_000L, containerSkipTarget(10_000_000L, -1L, 0))
    }

    @Test fun causeTextLosesPathsAndNames() {
        val text = "ParserException: No valid varint length mask found ← /storage/emulated/0/Movies/Film.2015.mkv content://media/x"
        val clean = sanitizedCause(text)!!
        assertFalse(clean.contains("storage"))
        assertFalse(clean.contains("Film"))
        assertFalse(clean.contains("content://"))
        assertTrue(clean.contains("No valid varint length mask found"))
    }
}
