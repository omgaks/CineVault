package com.sole.cinevault.glasses.halo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HaloPlayerActionBridgeTest {

    @Test
    fun leftZoneUsesExistingBrightnessDragDirection() {
        val actions = RecordingActions()
        val bridge = HaloPlayerActionBridge(actions)

        bridge.begin(
            start = HaloVector(0.10f, 0.70f),
            viewportHeightPx = 1000,
            playbackPositionMs = 0L,
            durationMs = 100_000L,
        )
        bridge.update(HaloVector(0.10f, 0.50f))

        assertEquals(-200f, actions.brightnessDelta, 0.01f)
        assertEquals(0, actions.volumeCalls)
    }

    @Test
    fun rightZoneUsesExistingVolumeDragDirection() {
        val actions = RecordingActions()
        val bridge = HaloPlayerActionBridge(actions)

        bridge.begin(
            start = HaloVector(0.90f, 0.70f),
            viewportHeightPx = 800,
            playbackPositionMs = 0L,
            durationMs = 100_000L,
        )
        bridge.update(HaloVector(0.90f, 0.45f))

        assertEquals(-200f, actions.volumeDelta, 0.01f)
        assertEquals(0, actions.brightnessCalls)
    }

    @Test
    fun topZoneSeeksRelativeToPositionAtGestureStart() {
        val actions = RecordingActions()
        val bridge = HaloPlayerActionBridge(actions)

        bridge.begin(
            start = HaloVector(0.30f, 0.15f),
            viewportHeightPx = 1000,
            playbackPositionMs = 30_000L,
            durationMs = 100_000L,
        )
        bridge.update(HaloVector(0.50f, 0.15f))

        assertEquals(50_000L, actions.seekPositionMs)
    }

    @Test
    fun seekClampsAtMediaBounds() {
        assertEquals(
            100_000L,
            HaloSeekProjection.targetPositionMs(
                startPositionMs = 90_000L,
                durationMs = 100_000L,
                horizontalDeltaFraction = 0.50f,
            ),
        )
        assertEquals(
            0L,
            HaloSeekProjection.targetPositionMs(
                startPositionMs = 10_000L,
                durationMs = 100_000L,
                horizontalDeltaFraction = -0.50f,
            ),
        )
    }

    @Test
    fun canonicalCentreDoesNotInvokePlayerAdjustmentActions() {
        val actions = RecordingActions()
        val bridge = HaloPlayerActionBridge(actions)

        val zone = bridge.begin(
            start = HaloVector(0.50f, 0.60f),
            viewportHeightPx = 1000,
            playbackPositionMs = 40_000L,
            durationMs = 100_000L,
        )
        val intent = bridge.update(HaloVector(0.60f, 0.70f))

        assertEquals(HaloPlayerGestureZone.CANONICAL_UI, zone)
        assertTrue(intent is HaloPlayerGestureIntent.CanonicalUi)
        assertEquals(0, actions.brightnessCalls)
        assertEquals(0, actions.volumeCalls)
        assertEquals(0, actions.seekCalls)
    }

    @Test
    fun everyActivePlayerGestureBumpsExistingActivityPath() {
        val actions = RecordingActions()
        val bridge = HaloPlayerActionBridge(actions)

        bridge.begin(
            start = HaloVector(0.90f, 0.60f),
            viewportHeightPx = 1000,
            playbackPositionMs = 0L,
            durationMs = 100_000L,
        )
        bridge.update(HaloVector(0.90f, 0.50f))
        bridge.end()

        assertEquals(3, actions.activityCalls)
    }

    // B12-08: 1000247587.mp4, continuous forward/back scrub; b11 dropped the seek on reversal.
    private fun seekingBridge(actions: RecordingActions) = HaloPlayerActionBridge(actions).also {
        it.begin(HaloVector(0.50f, 0.20f), viewportHeightPx = 1000, playbackPositionMs = 50_000L, durationMs = 100_000L)
    }

    @Test
    fun aScrubKeepsSeekingWhenItReversesThroughTheStartPoint() {
        val actions = RecordingActions()
        val bridge = seekingBridge(actions)
        val path = listOf(0.60f, 0.70f, 0.60f, 0.51f, 0.50f, 0.49f, 0.40f, 0.30f, 0.45f, 0.65f)
        path.forEach { x ->
            assertTrue("x=$x", bridge.update(HaloVector(x, 0.20f)) is HaloPlayerGestureIntent.Seek)
        }
        assertEquals(65_000L, actions.seekPositionMs)
        assertEquals(path.size, actions.seekCalls)
    }

    @Test
    fun repeatedForwardAndBackScrubsNeverHandTheDragToThePointer() {
        val actions = RecordingActions()
        val bridge = seekingBridge(actions)
        bridge.update(HaloVector(0.60f, 0.20f))
        repeat(10) { round ->
            val x = if (round % 2 == 0) 0.40f else 0.60f
            for (step in 0..10) {
                val y = 0.20f + (if (step % 2 == 0) 0.03f else -0.03f) // vertical hand jitter
                val at = 0.50f + (x - 0.50f) * step / 10f
                assertTrue(bridge.update(HaloVector(at, y)) is HaloPlayerGestureIntent.Seek)
            }
        }
        assertEquals(0, actions.brightnessCalls + actions.volumeCalls)
    }

    @Test
    fun aScrubThatDriftsOffTheSeekAreaStaysASeek() {
        val actions = RecordingActions()
        val bridge = seekingBridge(actions)
        bridge.update(HaloVector(0.60f, 0.20f))
        // The finger wanders into the lower half and toward the volume edge.
        assertTrue(bridge.update(HaloVector(0.95f, 0.80f)) is HaloPlayerGestureIntent.Seek)
        assertEquals(95_000L, actions.seekPositionMs)
        assertEquals(0, actions.volumeCalls)
    }

    @Test
    fun theLockEndsWithTheDrag() {
        val actions = RecordingActions()
        val bridge = seekingBridge(actions)
        bridge.update(HaloVector(0.60f, 0.20f))
        bridge.end()
        bridge.begin(HaloVector(0.50f, 0.60f), viewportHeightPx = 1000, playbackPositionMs = 0L, durationMs = 100_000L)
        assertTrue(bridge.update(HaloVector(0.60f, 0.70f)) is HaloPlayerGestureIntent.CanonicalUi)
    }

    @Test
    fun cancelAlsoClearsTheLock() {
        val actions = RecordingActions()
        val bridge = seekingBridge(actions)
        bridge.update(HaloVector(0.60f, 0.20f))
        bridge.cancel()
        assertEquals(null, bridge.update(HaloVector(0.70f, 0.20f)))
    }

    @Test
    fun brightnessKeepsOwnershipThroughSidewaysJitter() {
        val actions = RecordingActions()
        val bridge = HaloPlayerActionBridge(actions)
        bridge.begin(HaloVector(0.10f, 0.70f), viewportHeightPx = 1000, playbackPositionMs = 0L, durationMs = 100_000L)
        bridge.update(HaloVector(0.10f, 0.60f))
        assertTrue(bridge.update(HaloVector(0.30f, 0.58f)) is HaloPlayerGestureIntent.Brightness)
        assertEquals(0, actions.seekCalls + actions.volumeCalls)
    }

    // B12-08: with the projected track known, thumb and preview sit exactly under the pointer.
    @Test
    fun withTheTrackKnownTheThumbFollowsThePointerExactly() {
        val actions = RecordingActions()
        val bridge = HaloPlayerActionBridge(actions)
        val track = 0.05f..0.95f
        bridge.begin(HaloVector(0.50f, 0.20f), 1000, playbackPositionMs = 10_000L, durationMs = 90_000L, seekTrack = track)
        listOf(0.60f, 0.80f, 0.40f, 0.10f, 0.55f, 0.95f, 0.02f).forEach { x ->
            bridge.update(HaloVector(x, 0.21f))
            val expected = (((x - 0.05f) / 0.90f).coerceIn(0f, 1f) * 90_000L).toLong()
            assertEquals("x=$x", expected.toDouble(), actions.seekPositionMs.toDouble(), 2.0)
        }
    }

    @Test
    fun releaseCommitsTheLastPreviewedPositionWithoutAJump() {
        val pending = PendingHaloSeek()
        val actions = object : HaloCanonicalPlayerActions {
            override fun onBrightnessDrag(deltaYPx: Float) {}
            override fun onVolumeDrag(deltaYPx: Float) {}
            override fun onSeekTo(positionMs: Long) = pending.preview(positionMs)
            override fun onUserActivity() {}
        }
        val bridge = HaloPlayerActionBridge(actions)
        bridge.begin(HaloVector(0.50f, 0.20f), 1000, 0L, 100_000L, seekTrack = 0f..1f)
        bridge.update(HaloVector(0.70f, 0.20f))
        bridge.update(HaloVector(0.30f, 0.20f))
        assertEquals(30_000L, pending.finish(commit = true, remote = false))
    }

    @Test
    fun trackGeometryOutsideTheSurfaceIsIgnored() {
        HaloSeekGeometry.track(100f, 1900f)
        assertEquals(0.05f, HaloSeekGeometry.trackFraction(0f, 2000)!!.start, 0.001f)
        assertEquals(null, HaloSeekGeometry.trackFraction(5000f, 1000)) // another surface
        HaloSeekGeometry.clear()
        assertEquals(null, HaloSeekGeometry.trackFraction(0f, 2000))
    }

    private class RecordingActions : HaloCanonicalPlayerActions {
        var brightnessCalls = 0
        var volumeCalls = 0
        var seekCalls = 0
        var activityCalls = 0
        var brightnessDelta = 0f
        var volumeDelta = 0f
        var seekPositionMs = -1L

        override fun onBrightnessDrag(deltaYPx: Float) {
            brightnessCalls++
            brightnessDelta = deltaYPx
        }

        override fun onVolumeDrag(deltaYPx: Float) {
            volumeCalls++
            volumeDelta = deltaYPx
        }

        override fun onSeekTo(positionMs: Long) {
            seekCalls++
            seekPositionMs = positionMs
        }

        override fun onUserActivity() {
            activityCalls++
        }
    }
}
