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
    private fun zone(finger: Float?, pointer: Float, now: Long = 1_000): TapZone {
        PadTapSide.clear()
        finger?.let { PadTapSide.record(it, now - 5) }
        return tapZone(PadTapSide.recent(now) ?: pointer)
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
        assertEquals(taps.map { if (it > 0.5f) TapZone.RIGHT else TapZone.LEFT }, taps.mapIndexed { i, x -> zone(x, 0.785f, 1_000L + i * 300) })
    }

    @Test fun aTouchOnTheScreenItselfIsUnchangedAndOldPadTapsExpire() {
        assertEquals(TapZone.RIGHT, zone(null, 0.9f))
        PadTapSide.record(0.1f, 1_000)
        assertNull(PadTapSide.recent(1_701))
        assertNull("clock going backwards", PadTapSide.recent(900))
    }

    @Test fun seekBarIsTakenSoonerOnlyWhileThePointerIsOnIt() {
        HaloSeekGeometry.track(100f, 900f, 500f, 538f)
        HaloSeekGeometry.pointerAt(400f, 520f); assertTrue(HaloSeekGeometry.pointerOnTrack); assertEquals(160L, padHoldMs(true))
        HaloSeekGeometry.pointerAt(400f, 450f); assertFalse(HaloSeekGeometry.pointerOnTrack); assertEquals(450L, padHoldMs(false))
        HaloSeekGeometry.pointerAt(400f, 520f); HaloSeekGeometry.clear()
        assertFalse("hidden controls leave no invisible seek bar", HaloSeekGeometry.pointerOnTrack)
    }
}
