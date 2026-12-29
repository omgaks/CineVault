package com.sole.cinevault

import org.junit.Assert.*
import org.junit.Test

class TraktSyncTest {
    @Test fun progressCannotTurnEofOrUnknownDurationIntoCompletion() {
        assertNull(traktProgress(0, 100))
        assertNull(traktProgress(5, -1))
        assertNull(traktProgress(100, 100))
        assertNull(traktProgress(101, 100))
        assertEquals(75.0, traktProgress(75, 100)!!, 0.0)
    }

    @Test fun respectServerDelayAndBackOffWhenMissing() {
        assertEquals(3600L, retrySeconds("3600", 0, 4))
        assertEquals(30L, retrySeconds(null, 0, 0))
        assertEquals(125L, retrySeconds("bad", 2, 5))
        assertEquals(1950L, retrySeconds(null, Int.MAX_VALUE, 90))
    }

    @Test fun neverReplayAmbiguousHistoryOrImportEof() {
        assertNull(retryableChange("pending-history-45", "HISTORY"))
        assertNull(retryableChange("pending-watchlist-45", "PROGRESS"))
        assertEquals(TraktChange.PROGRESS, retryableChange("pending-progress-45", "123"))
        assertEquals(TraktChange.REMOVE, retryableChange("pending-watchlist-45", "REMOVE"))
        assertNull(recoverProgress(Double.NaN, 2000))
        assertNull(recoverProgress(100.0, 2000))
        assertEquals(500L, recoverProgress(25.0, 2000))
    }
}
