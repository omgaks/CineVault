package com.sole.cinevault.glasses.capture

import org.junit.Assert.*
import org.junit.Test

class CapturePolicyTest {
    @Test fun packedEyesStayEqualWithoutStretchOrUpscaling() {
        assertEquals(listOf(FrameSize(1280,360), FrameSize(1920,540), FrameSize(3840,1080)),
            FrameSize(3840,1080).candidates())
        assertEquals(listOf(FrameSize(960,540)), FrameSize(960,540).candidates())
        assertEquals(FrameSize(1280,720), FrameSize(1920,1080).candidates().first())
        assertTrue(FrameSize(0,0).candidates().isEmpty())
    }

    @Test fun pauseExcludesIdleTimeAndCannotKeepResourcesForever() {
        val clock = CaptureClock()
        assertTrue(clock.tick(5000,true))
        assertTrue(clock.tick(60000,false))
        assertEquals(5000L,clock.elapsed)
        assertTrue(clock.tick(144999,false))
        assertFalse(clock.tick(145000,false))
        val idle = CaptureClock()
        assertTrue(idle.tick(0,true))
        assertFalse(idle.tick(180000,true))
    }
}
