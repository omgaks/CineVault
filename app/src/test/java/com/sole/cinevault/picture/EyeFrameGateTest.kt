package com.sole.cinevault.picture

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EyeFrameGateTest {
    @Test fun theOldPipelinesLateFirstFrameDoesNotOpenThePicture() {
        // b12 trace 6262: install .889, stale first frame .894, renderer off, real frame 53.363.
        val gate = EyeFrameGate()
        gate.restarted(889)
        assertFalse(gate.frameShown(880)); assertTrue(gate.pending)
        gate.rendererStopped()
        assertTrue(gate.frameShown(1363)); assertFalse(gate.pending)
    }

    @Test fun aMissingStopReportCannotLeaveTheScreenBlack() {
        val gate = EyeFrameGate()
        gate.restarted(1_000)
        assertFalse(gate.frameShown(1_100))
        assertTrue(gate.frameShown(1_300))
    }

    @Test fun aSecondRestartWaitsAgainAndFailureOpens() {
        val gate = EyeFrameGate()
        gate.restarted(0); gate.rendererStopped()
        gate.restarted(50)
        assertFalse("stop belonged to the first restart", gate.frameShown(60))
        gate.abandon(); assertFalse(gate.pending)
    }

    @Test fun ordinaryPlaybackIsNeverHidden() {
        val gate = EyeFrameGate()
        gate.rendererStopped()
        assertFalse(gate.pending); assertFalse(gate.frameShown(5_000)); assertFalse(gate.pending)
    }
}
