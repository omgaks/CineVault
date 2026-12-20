package com.sole.cinevault.glasses.display

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassesWindowRepairTest {
    @After fun clear() { GlassesWindowRepair.handler = null }

    @Test fun dualEyeSurfaceIsRecognisedOnlyWithAutomaticDetection() {
        assertTrue(surfaceShowsDualEyeScreen(autoDetect = true, widthPx = 3840, heightPx = 1080))
        assertFalse(surfaceShowsDualEyeScreen(autoDetect = false, widthPx = 3840, heightPx = 1080))
        assertFalse(surfaceShowsDualEyeScreen(autoDetect = true, widthPx = 1920, heightPx = 1080))
        assertFalse(surfaceShowsDualEyeScreen(autoDetect = true, widthPx = 0, heightPx = 0))
    }

    @Test fun repairOnlyWhenTheAppLagsBehindTheScreen() {
        assertTrue(needsDualEyeRepair(appDualEye = false, surfaceDualEye = true))
        assertFalse(needsDualEyeRepair(appDualEye = true, surfaceDualEye = true))
        assertFalse(needsDualEyeRepair(appDualEye = false, surfaceDualEye = false))
        // A manual 3D override on a 2D screen is the user's choice, not a mismatch to repair.
        assertFalse(needsDualEyeRepair(appDualEye = true, surfaceDualEye = false))
    }

    @Test fun atMostOneRepairPerFilm() {
        assertTrue(GlassesWindowRepair.claim("content://film-a-unique-test-key"))
        assertFalse(GlassesWindowRepair.claim("content://film-a-unique-test-key"))
        assertTrue(GlassesWindowRepair.claim("content://film-b-unique-test-key"))
        assertFalse(GlassesWindowRepair.claim(""))
    }

    @Test fun rebuildReachesOnlyTheAttachedWindow() {
        assertFalse(GlassesWindowRepair.rebuild("no window"))
        var reasons = emptyList<String>()
        GlassesWindowRepair.handler = { reasons = reasons + it }
        assertTrue(GlassesWindowRepair.rebuild("mismatch"))
        assertEquals(listOf("mismatch"), reasons)
    }
}
