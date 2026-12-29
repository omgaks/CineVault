package com.sole.cinevault

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AvSyncProbeTest {
    @Test
    fun summarisesOffsetDropsAndUnderruns() {
        val probe = AvSyncProbe()
        probe.dropped(3)
        probe.underrun()
        assertEquals("frames=100 avgOffsetMs=12.5 (video on time) dropsSoFar=3 underrunsSoFar=1",
            probe.offset(totalOffsetUs = 1_250_000, frames = 100))
    }

    @Test
    fun lateVideoIsNamed() =
        assertEquals("frames=10 avgOffsetMs=-4.0 (video late) dropsSoFar=0 underrunsSoFar=0",
            AvSyncProbe().offset(-40_000, 10))

    @Test
    fun emptyReportIsSkipped() = assertNull(AvSyncProbe().offset(0, 0))
}
