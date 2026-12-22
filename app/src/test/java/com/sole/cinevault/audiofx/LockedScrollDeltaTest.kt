package com.sole.cinevault.audiofx

import org.junit.Assert.assertEquals
import org.junit.Test

/** WP4: the locked Audio Studio section forwards only real finger movement to the window. */
class LockedScrollDeltaTest {
    @Test fun movingFingerForwardsItsVerticalDelta() {
        assertEquals(-24f, lockedScrollDelta(true, true, 100f, 76f), 0f)
        assertEquals(12f, lockedScrollDelta(true, true, 100f, 112f), 0f)
    }

    @Test fun pressAndReleaseForwardNothing() {
        assertEquals(0f, lockedScrollDelta(true, false, 0f, 50f), 0f)
        assertEquals(0f, lockedScrollDelta(false, true, 50f, 90f), 0f)
    }
}
