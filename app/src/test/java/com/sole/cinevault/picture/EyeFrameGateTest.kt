package com.sole.cinevault.picture

import org.junit.Assert.*
import org.junit.Test

class EyeFrameGateTest {
    private val gate = EyeFrameGate()
    private val surface = Any()

    @Test fun oldPipelineCannotRevealEvenAfterDelay() {
        val ticket = gate.restarted(889)
        assertFalse(gate.frameShown(880, surface, surface))
        assertFalse(gate.frameShown(1363, surface, surface))
        gate.stoppedThrough(ticket, 920)
        assertFalse(gate.frameShown(919, surface, surface))
        assertTrue(gate.frameShown(1363, surface, surface))
        assertFalse(gate.pending)
    }

    @Test fun soleFastFrameAfterFenceNeedsNoDisableEvent() {
        val ticket = gate.restarted(1000)
        gate.stoppedThrough(ticket, 1001)
        assertFalse(gate.frameShown(1050, surface, Any()))
        assertTrue(gate.frameShown(1100, surface, surface))
        assertFalse(gate.frameShown(1300, surface, surface))
    }

    @Test fun staleFenceAndSurfaceReplacement() {
        val stale = gate.restarted(0)
        val active = gate.restarted(50)
        gate.stoppedThrough(stale, 60)
        assertFalse(gate.frameShown(61, surface, surface))
        gate.stoppedThrough(active, 70)
        assertFalse(gate.frameShown(8000, surface, null))
        gate.abandon()
        assertFalse(gate.pending)
    }

    @Test fun ordinaryPlaybackIsNeverHidden() {
        assertFalse(gate.pending)
        assertFalse(gate.frameShown(5000, surface, surface))
    }

    @Test fun replacementWhilePausedRequiresMatchingFrameEvenAfterDeadline() {
        val old = gate.restarted(0)
        val next = gate.restarted(100)
        gate.stoppedThrough(next, 120)
        gate.stoppedThrough(old, 121)
        val replacement = Any()
        assertFalse(gate.frameShown(9000, surface, replacement))
        assertTrue(gate.pending)
        assertTrue(gate.frameShown(9100, replacement, replacement))
    }
}
