package com.sole.cinevault

import com.sole.cinevault.glasses.stereo.ownsPackedWindow
import org.junit.Assert.*
import org.junit.Test

class PlaybackRepairTest {
    @Test fun onlyLocalWriteFailureConsumesRetry() {
        val budget = SinkRepair()
        assertFalse(budget.claim(false, true, false))
        assertFalse(budget.claim(true, false, false))
        assertFalse(budget.claim(true, true, true))
        assertTrue(budget.claim(true, true, false))
        repeat(5) { assertFalse(budget.claim(true, true, false)) }
    }

    @Test fun unlockRequiresSamePlayingLocalProjection() {
        assertTrue(mayResumeProjection(true, true, true, true, false))
        assertFalse(mayResumeProjection(false, true, true, true, false))
        assertFalse(mayResumeProjection(true, false, true, true, false))
        assertFalse(mayResumeProjection(true, true, false, true, false))
        assertFalse(mayResumeProjection(true, true, true, false, false))
        assertFalse(mayResumeProjection(true, true, true, true, true))
    }

    @Test fun hudResetsCannotRepackProjectedMovie() {
        for (hud in listOf(true, false, true)) {
            assertTrue(ownsPackedWindow(true, true, true, hud))
            assertFalse(ownsPackedWindow(false, true, true, hud))
            assertFalse(ownsPackedWindow(true, false, false, hud))
        }
    }

    @Test fun eachPlayerOwnerGetsItsOwnSingleAudioRepair() {
        // B11-05 (b10 T3 82-93): one write failure, one retry. SinkRepair is remembered per
        // (player, title), so a handover gives the new owner one attempt and the old, exhausted
        // budget can neither block it nor be reused by a stale callback.
        val outgoing = SinkRepair()
        assertTrue(outgoing.claim(true, true, false))
        assertFalse(outgoing.claim(true, true, false))
        val incoming = SinkRepair()
        assertTrue(incoming.claim(true, true, false))
        assertFalse(incoming.claim(true, true, false))
        assertFalse(outgoing.claim(true, true, false))
    }
}

