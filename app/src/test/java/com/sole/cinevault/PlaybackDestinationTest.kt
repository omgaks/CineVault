package com.sole.cinevault

import org.junit.Assert.*
import org.junit.Test

class PlaybackDestinationTest {
    @Test fun onlyConfirmedReceiverCanTakeOwnership() {
        assertEquals(PlaybackDestination.LOCAL, destination(false, false))
        assertEquals(PlaybackDestination.CAST, destination(true, false))
        assertEquals(PlaybackDestination.DLNA, destination(false, true))
        assertEquals(PlaybackDestination.CONFLICT, destination(true, true))
    }

    @Test fun reconnectAndTitleChangesRejectStaleEvents() {
        val lease = DestinationLease()
        val first = lease.bind(PlaybackDestination.CAST, "film")
        repeat(5) { assertEquals(first, lease.bind(PlaybackDestination.CAST, "film")) }
        lease.bind(PlaybackDestination.LOCAL, "film")
        val second = lease.bind(PlaybackDestination.CAST, "film")
        assertFalse(lease.accepts(first, "film"))
        assertTrue(lease.accepts(second, "film"))
        lease.bind(PlaybackDestination.CAST, "episode")
        assertFalse(lease.accepts(second, "film"))
        val conflict = lease.bind(PlaybackDestination.CONFLICT, "episode")
        assertFalse(lease.accepts(conflict, "episode"))
    }

    @Test fun completionAndRemotePlaybackBarLocalWrites() {
        assertTrue(canWriteLocalCheckpoint(false, false, false))
        assertFalse(canWriteLocalCheckpoint(true, false, false))
        assertFalse(canWriteLocalCheckpoint(false, true, false))
        assertFalse(canWriteLocalCheckpoint(false, false, true))
    }

    @Test fun disabledOrUnknownOrFinalHasNoSuccessor() {
        assertNull(completedNextIndex(false, 0, 2))
        assertNull(completedNextIndex(true, -1, 2))
        assertNull(completedNextIndex(true, 1, 2))
        assertEquals(1, completedNextIndex(true, 0, 2))
    }

    @Test fun returnRequiresConfirmedStopAndForegroundPlayIntent() {
        assertTrue(mayResumeAfterStop(true, true, 0, true))
        assertFalse(mayResumeAfterStop(false, true, 12000, true))
        assertFalse(mayResumeAfterStop(true, false, 12000, true))
        assertFalse(mayResumeAfterStop(true, true, 12000, false))
        assertFalse(mayResumeAfterStop(true, true, null, true))
    }

    @Test fun lateCatalogueLookupCannotTakeOverAnotherSession() {
        assertTrue(sameReturnTarget(1,1,"a","a","p","p",false))
        assertFalse(sameReturnTarget(1,2,"a","a","p","p",false))
        assertFalse(sameReturnTarget(1,1,"a","b","p","p",false))
        assertFalse(sameReturnTarget(1,1,"a","a","p","kids",false))
        assertFalse(sameReturnTarget(1,1,"a","a","p","p",true))
    }
}
