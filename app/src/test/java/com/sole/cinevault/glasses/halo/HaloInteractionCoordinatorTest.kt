package com.sole.cinevault.glasses.halo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HaloInteractionCoordinatorTest {

    private fun sample(x: Float, y: Float, pressed: Boolean) = HaloPointerSample(
        xPx = x * 1000f,
        yPx = y * 500f,
        xFraction = x,
        yFraction = y,
        pressed = pressed,
    )

    @Test fun touchProducesActivityForAutoHideIntegration() {
        val coordinator = HaloInteractionCoordinator()
        val frame = coordinator.update(sample(0.5f, 0.5f, true), 1000L, 16L)
        assertNotNull(frame.activity)
        assertTrue(HaloActivityReason.TOUCH in frame.activity!!.reasons)
    }

    @Test fun clickProducesClickActivity() {
        val coordinator = HaloInteractionCoordinator()
        coordinator.update(sample(0.5f, 0.5f, true), 1000L, 16L)
        val frame = coordinator.update(sample(0.5f, 0.5f, false), 1100L, 16L)
        assertTrue(frame.clickEvents.any { it.type == HaloClickEventType.CLICK })
        assertTrue(HaloActivityReason.CLICK in frame.activity!!.reasons)
    }

    @Test fun releaseMarkedAsMoveOnlyStillEndsAnExistingSeek() {
        val coordinator = HaloInteractionCoordinator()
        coordinator.update(sample(.2f, .2f, true), 1000L, 16L)
        coordinator.update(sample(.4f, .2f, true), 1050L, 16L)
        val up = coordinator.update(sample(.4f, .2f, false).copy(moveOnly = true), 1100L, 16L)
        assertTrue(up.dragEvents.any { it.type == HaloDragEventType.DRAG_END })
        assertTrue(up.clickEvents.isEmpty())
        val moved = coordinator.update(sample(.9f, .9f, true).copy(moveOnly = true), 1200L, 16L)
        assertTrue(moved.dragEvents.isEmpty())
    }

    @Test fun dragWinsAndPreventsAccidentalClick() {
        val coordinator = HaloInteractionCoordinator()
        coordinator.update(sample(0.2f, 0.2f, true), 1000L, 16L)
        val dragFrame = coordinator.update(sample(0.4f, 0.2f, true), 1050L, 16L)
        val releaseFrame = coordinator.update(sample(0.4f, 0.2f, false), 1100L, 16L)

        assertTrue(dragFrame.dragEvents.isNotEmpty())
        assertTrue(HaloActivityReason.DRAG in dragFrame.activity!!.reasons)
        assertFalse(releaseFrame.clickEvents.any { it.type == HaloClickEventType.CLICK })
    }

    @Test fun settledPointerExposesPrecisionStabilityState() {
        val coordinator = HaloInteractionCoordinator()
        coordinator.update(sample(0.5f, 0.5f, false), 1000L, 16L)
        val frame = coordinator.update(sample(0.5f, 0.5f, false), 1150L, 16L)
        assertTrue(frame.stability.isStable)
    }

    @Test fun pressedPointerCannotRemainVisiblyStable() {
        val coordinator = HaloInteractionCoordinator()
        coordinator.update(sample(0.5f, 0.5f, false), 1000L, 16L)
        coordinator.update(sample(0.5f, 0.5f, false), 1150L, 16L)
        val frame = coordinator.update(sample(0.5f, 0.5f, true), 1160L, 16L)
        assertFalse(frame.stability.isStable)
        assertEquals(HaloFocusConfidence.NONE, frame.focusConfidence)
    }

    @Test fun stableBeforePressUsesPrecisionClickEnvelope() {
        val coordinator = HaloInteractionCoordinator()
        coordinator.update(sample(0.50f, 0.5f, false), 1000L, 16L)
        coordinator.update(sample(0.50f, 0.5f, false), 1150L, 16L)

        coordinator.update(sample(0.50f, 0.5f, true), 1160L, 16L)
        val release = coordinator.update(sample(0.52f, 0.5f, false), 1200L, 16L)

        assertFalse(release.clickEvents.any { it.type == HaloClickEventType.CLICK })
    }

    @Test fun nonStablePressKeepsStandardClickEnvelope() {
        val coordinator = HaloInteractionCoordinator()
        coordinator.update(sample(0.50f, 0.5f, true), 1000L, 16L)
        val release = coordinator.update(sample(0.51f, 0.5f, false), 1100L, 16L)
        assertTrue(release.clickEvents.any { it.type == HaloClickEventType.CLICK })
    }

    @Test fun canonicalFrameExposesFocusConfidence() {
        val coordinator = HaloInteractionCoordinator()
        coordinator.update(sample(0.5f, 0.5f, false), 1000L, 16L)
        coordinator.update(sample(0.5f, 0.5f, false), 1150L, 16L)
        val frame = coordinator.update(sample(0.5f, 0.5f, false), 1320L, 16L)

        assertEquals(HaloFocusConfidence.STRONG, frame.focusConfidence)
    }

    @Test fun dragCancelsFocusConfidence() {
        val coordinator = HaloInteractionCoordinator()
        coordinator.update(sample(0.2f, 0.2f, false), 1000L, 16L)
        coordinator.update(sample(0.2f, 0.2f, false), 1150L, 16L)
        coordinator.update(sample(0.2f, 0.2f, true), 1160L, 16L)
        val frame = coordinator.update(sample(0.45f, 0.2f, true), 1200L, 16L)

        assertTrue(frame.dragEvents.isNotEmpty())
        assertFalse(frame.stability.isStable)
        assertEquals(HaloFocusConfidence.NONE, frame.focusConfidence)
    }

    @Test fun resetClearsPendingGestureOwnershipAndStability() {
        val coordinator = HaloInteractionCoordinator()
        coordinator.update(sample(0.5f, 0.5f, true), 1000L, 16L)
        coordinator.reset(HaloVector(0.5f, 0.5f))
        val frame = coordinator.update(sample(0.5f, 0.5f, false), 1100L, 16L)

        assertFalse(frame.clickEvents.any { it.type == HaloClickEventType.CLICK })
        assertFalse(frame.stability.isStable)
        assertEquals(HaloFocusConfidence.NONE, frame.focusConfidence)
    }

    @Test fun stationaryCompareHoldDispatchesDownAndReleaseWithoutClick() {
        val coordinator = HaloInteractionCoordinator()
        val down = sample(.5f, .5f, true)
        coordinator.update(down.copy(moveOnly = true), 1L, 1L)
        val start = coordinator.update(down, 400L, 399L) { true }
        assertEquals(HaloDragEventType.DRAG_START, start.dragEvents.single().type)
        val end = coordinator.update(down.copy(pressed = false), 450L, 50L)
        assertEquals(HaloDragEventType.DRAG_END, end.dragEvents.single().type)
        assertTrue(end.clickEvents.isEmpty())
    }
}
