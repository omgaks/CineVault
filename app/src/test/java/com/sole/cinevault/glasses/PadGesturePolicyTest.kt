package com.sole.cinevault.glasses

import com.sole.cinevault.glasses.halo.*
import org.junit.Assert.*
import org.junit.Test

class PadGesturePolicyTest {
    @Test fun sideLocksUntilEveryFingerIsUp() {
        val pad = PadGesturePolicy(.14f)
        assertEquals(PadAction.UNDECIDED, pad.update(2, 0f, .001f, 0f))
        assertEquals(PadAction.BRIGHTNESS, pad.update(2, 0f, .1f, 0f))
        assertEquals(PadAction.BRIGHTNESS, pad.update(2, .9f, .1f, 0f))
        assertEquals(PadAction.CANCELLED, pad.update(1, 0f, .1f, 0f))
        assertEquals(PadAction.CANCELLED, pad.update(2, 0f, .1f, 0f))
        assertEquals(PadAction.VOLUME, PadGesturePolicy(.83f).update(2, 0f, -.2f, 0f))
        assertEquals(PadAction.TRANSFORM, PadGesturePolicy(.1f).update(2, 0f, .02f, .2f))
        assertEquals(PadAction.CANCELLED, PadGesturePolicy(.1f).update(3, 0f, .1f, 0f))
    }

    @Test fun releaseAndCancellationEndSeekOwnership() {
        for (cancel in listOf(false, true)) {
            val drag = HaloDragController()
            drag.update(HaloVector(.2f,.5f), true)
            drag.update(HaloVector(.7f,.5f), true)
            assertTrue(drag.isDragging())
            if (cancel) drag.cancel() else drag.update(HaloVector(.7f,.5f), false)
            assertFalse(drag.isDragging())
            assertTrue(drag.update(HaloVector(.9f,.9f), true).isEmpty())
        }
    }

    @Test fun onlyLocalMenusTimeOut() {
        assertTrue(allowMenuTimeout(false))
        assertFalse(allowMenuTimeout(true))
    }

    @Test fun controlsHideAfterInactivityUnlessSomethingIsInUse() {
        assertTrue(controlsMayAutoHide(draggingSeekbar = false, menuOpen = false, glassesPanelOpen = false))
        assertFalse(controlsMayAutoHide(draggingSeekbar = true, menuOpen = false, glassesPanelOpen = false))
        assertFalse(controlsMayAutoHide(draggingSeekbar = false, menuOpen = true, glassesPanelOpen = false))
        assertFalse(controlsMayAutoHide(draggingSeekbar = false, menuOpen = false, glassesPanelOpen = true))
    }

    @Test fun interactionCountsAtMostOncePerWindow() {
        assertTrue(com.sole.cinevault.glasses.display.interactionShouldCount(Long.MIN_VALUE / 2, 1_000L))
        assertFalse(com.sole.cinevault.glasses.display.interactionShouldCount(1_000L, 1_200L))
        assertTrue(com.sole.cinevault.glasses.display.interactionShouldCount(1_000L, 1_400L))
    }
}
