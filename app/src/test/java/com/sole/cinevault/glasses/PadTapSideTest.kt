package com.sole.cinevault.glasses

import com.sole.cinevault.glasses.halo.HaloSeekGeometry
import com.sole.cinevault.glasses.halo.padHoldMs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PadTapSideTest {
    @After fun reset() { PadTapSide.clear(); HaloSeekGeometry.clear() }

    /** What the film does with a double tap: the pad's finger if there was one, else the touch itself. */
    private fun zone(finger: Float?, pointer: Float): TapZone {
        var zone = tapZone(pointer)
        PadTapSide.duringRelease(finger) { zone = tapZone(PadTapSide.consume() ?: pointer) }
        return zone
    }

    @Test fun theFingersSideWinsWhereverThePointerRests() {
        for (pointer in listOf(0.05f, 0.5f, 0.119f, 0.785f, 0.98f)) {
            assertEquals(TapZone.LEFT, zone(0.1f, pointer))
            assertEquals(TapZone.RIGHT, zone(0.9f, pointer))
            assertEquals(TapZone.MIDDLE, zone(0.5f, pointer))
        }
    }

    @Test fun repeatedAndAlternatingTapsFollowEachFinger() {
        val taps = listOf(0.9f, 0.9f, 0.9f, 0.1f, 0.1f, 0.9f, 0.1f)
        assertEquals(taps.map { if (it > 0.5f) TapZone.RIGHT else TapZone.LEFT }, taps.map { x -> zone(x, 0.785f) })
    }

    @Test fun aTouchOnTheScreenItselfIsUnchangedAndOldPadTapsExpire() {
        assertEquals(TapZone.RIGHT, zone(null, 0.9f))
        PadTapSide.duringRelease(0.1f) { }
        assertNull(PadTapSide.consume())
        PadTapSide.duringRelease(0.9f) {
            assertEquals(0.9f, PadTapSide.consume()!!, 0f)
            assertNull(PadTapSide.consume())
        }
        runCatching { PadTapSide.duringRelease(0.9f) { error("cancel") } }
        assertNull(PadTapSide.consume())
    }

    @Test fun seekBarIsTakenSoonerOnlyWhileThePointerIsOnIt() {
        HaloSeekGeometry.track(100f, 900f, 500f, 538f)
        HaloSeekGeometry.pointerAt(400f, 520f); assertTrue(HaloSeekGeometry.pointerOnTrack); assertEquals(160L, padHoldMs(true))
        HaloSeekGeometry.pointerAt(400f, 450f); assertFalse(HaloSeekGeometry.pointerOnTrack); assertEquals(450L, padHoldMs(false))
        HaloSeekGeometry.pointerAt(400f, 520f); HaloSeekGeometry.clear()
        assertFalse("hidden controls leave no invisible seek bar", HaloSeekGeometry.pointerOnTrack)
    }
}
