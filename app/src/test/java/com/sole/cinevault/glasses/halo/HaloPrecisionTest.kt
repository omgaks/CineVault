package com.sole.cinevault.glasses.halo

import org.junit.Assert.*
import org.junit.Test

class HaloPrecisionTest {
    @Test fun travelUsesRawCoordinatesAndRemembersExcursion() {
        val c = HaloClickController()
        val origin = HaloVector(.2f, .2f)
        val accelerated = HaloVector(.4f, .4f)
        c.update(origin, true, 0)
        assertTrue(c.update(accelerated, false, 180, raw = origin).any { it.type == HaloClickEventType.CLICK })
        c.update(origin, true, 200)
        c.update(origin, true, 250, raw = accelerated)
        assertFalse(c.update(origin, false, 300).any { it.type == HaloClickEventType.CLICK })
    }
    @Test fun directionAndDistanceMustBothQualify() {
        fun drag(x: Float, y: Float) = HaloPlayerGestureRouter.classifyDrag(HaloVector(.5f,.2f), HaloVector(x,y))
        assertEquals(HaloPlayerGestureIntent.CanonicalUi, drag(.54f,.2f))
        assertEquals(HaloPlayerGestureIntent.CanonicalUi, drag(.60f,.26f))
        assertTrue(drag(.61f,.23f) is HaloPlayerGestureIntent.Seek)
    }
    @Test fun releaseCommitsLatestPreviewOnlyOnce() {
        val seek = PendingHaloSeek()
        seek.preview(4000)
        seek.preview(6000)
        assertEquals(6000L, seek.finish(true, false))
        assertNull(seek.finish(true, false))
        seek.preview(3000)
        assertNull(seek.finish(false, false))
        assertNull(seek.finish(true, false))
        seek.preview(5000)
        assertNull(seek.finish(true, true))
    }
}
