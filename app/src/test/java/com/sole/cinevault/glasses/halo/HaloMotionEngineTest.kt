package com.sole.cinevault.glasses.halo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HaloMotionEngineTest {
    @Test fun firstSampleAnchorsCursorWithoutJump() {
        val point = HaloMotionEngine().update(0.4f, 0.6f, 16L)
        assertEquals(0.4f, point.x, 0.0001f)
        assertEquals(0.6f, point.y, 0.0001f)
    }

    @Test fun tinyMovementIsNotDiscardedByDeadZone() {
        val engine = HaloMotionEngine()
        engine.update(0.5f, 0.5f, 16L)
        assertTrue(engine.update(0.501f, 0.5f, 16L).x > 0.5f)
    }

    @Test fun decisiveMovementReceivesAcceleration() {
        val engine = HaloMotionEngine()
        engine.update(0.2f, 0.5f, 16L)
        assertTrue(engine.update(0.4f, 0.5f, 16L).x > 0.39f)
    }

    @Test fun cursorAlwaysRemainsInsideNormalisedViewport() {
        val engine = HaloMotionEngine()
        engine.update(0.9f, 0.9f, 16L)
        val point = engine.update(1f, 1f, 4L)
        assertTrue(point.x in 0f..1f)
        assertTrue(point.y in 0f..1f)
    }

    @Test fun resetCanReanchorAfterOrientationOrDisplayChange() {
        val engine = HaloMotionEngine()
        engine.update(0.1f, 0.1f, 16L)
        engine.update(0.8f, 0.8f, 16L)
        engine.reset(HaloVector(0.25f, 0.75f))
        val point = engine.update(0.25f, 0.75f, 16L)
        assertEquals(0.25f, point.x, 0.0001f)
        assertEquals(0.75f, point.y, 0.0001f)
    }

    @Test fun motionIntoEdgeIsSoftened() {
        val normal = HaloMotionEngine(HaloMotionConfig(softEdgeFraction = 0f))
        normal.update(0.96f, 0.5f, 16L)
        val normalPoint = normal.update(0.97f, 0.5f, 16L)

        val softened = HaloMotionEngine()
        softened.update(0.96f, 0.5f, 16L)
        val softenedPoint = softened.update(0.97f, 0.5f, 16L)

        assertTrue(softenedPoint.x < normalPoint.x)
        assertTrue(softenedPoint.x > 0.96f)
    }

    @Test fun motionAwayFromEdgeIsNotSoftened() {
        val normal = HaloMotionEngine(HaloMotionConfig(softEdgeFraction = 0f))
        normal.update(0.96f, 0.5f, 16L)
        val normalPoint = normal.update(0.94f, 0.5f, 16L)

        val softened = HaloMotionEngine()
        softened.update(0.96f, 0.5f, 16L)
        val softenedPoint = softened.update(0.94f, 0.5f, 16L)

        assertEquals(normalPoint.x, softenedPoint.x, 0.0001f)
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidGainConfigurationIsRejected() {
        HaloMotionConfig(precisionGain = 1.2f, fastGain = 1.0f)
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidSoftEdgeConfigurationIsRejected() {
        HaloMotionConfig(softEdgeFraction = 0.30f)
    }

    @Test fun newTouchElsewhereDoesNotJumpTheCursor() {
        val engine = HaloMotionEngine()
        engine.update(0.2f, 0.2f, 16L)
        engine.anchorRaw(0.9f, 0.9f)
        val point = engine.update(0.9f, 0.9f, 16L)
        assertEquals(0.2f, point.x, 0.0001f)
        assertEquals(0.2f, point.y, 0.0001f)
    }

    @Test fun accumulatedTravelIsConsistentAcrossSamplingRates() {
        fun travel(stepMillis: Long): HaloVector {
            val engine = HaloMotionEngine(HaloMotionConfig(
                precisionGain = 1f, fastGain = 1f, softEdgeFraction = 0f,
            ))
            engine.update(0.2f, 0.3f, stepMillis)
            var point = HaloVector(0.2f, 0.3f)
            for (elapsed in stepMillis..160L step stepMillis) {
                point = engine.update(0.2f + elapsed / 800f, 0.3f, stepMillis)
            }
            repeat(12) { point = engine.update(0.4f, 0.3f, stepMillis) }
            return point
        }
        assertEquals(0.4f, travel(4L).x, 0.0002f)
        assertEquals(travel(16L).x, travel(4L).x, 0.0002f)
    }

    @Test fun reanchoringDiscardsResidualMotion() {
        val engine = HaloMotionEngine(HaloMotionConfig(smoothingAt60Hz = 0.5f))
        engine.update(0.2f, 0.2f, 16L)
        val before = engine.update(0.3f, 0.2f, 4L)
        engine.anchorRaw(0.8f, 0.8f)
        val after = engine.update(0.8f, 0.8f, 16L)
        assertEquals(before.x, after.x, 0.0001f)
        assertEquals(before.y, after.y, 0.0001f)
    }
    @Test fun invalidRemoteSampleDoesNotPoisonCursor() {
        val engine = HaloMotionEngine()
        val initial = engine.update(0.4f, 0.5f, 16L)
        assertEquals(initial, engine.update(Float.NaN, 0.5f, 16L))
        assertEquals(initial, engine.update(0.4f, Float.POSITIVE_INFINITY, 16L))
        assertTrue(engine.update(0.41f, 0.5f, 16L).x > initial.x)
    }

    @Test fun directionReversalRespondsImmediatelyDespiteResidualMotion() {
        val engine = HaloMotionEngine(HaloMotionConfig(smoothingAt60Hz = 0.2f))
        engine.update(0.3f, 0.5f, 16L)
        val forward = engine.update(0.4f, 0.5f, 16L)
        val reverse = engine.update(0.39f, 0.5f, 16L)
        assertTrue(reverse.x < forward.x)
    }
}
