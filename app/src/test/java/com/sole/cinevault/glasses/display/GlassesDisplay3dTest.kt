package com.sole.cinevault.glasses.display

import com.sole.cinevault.glasses.halo.HaloSurfaceBounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassesDisplay3dTest {
    @Test fun timingBeforeLayoutAndReconnection() {
        assertTrue(outputLooksStereo(3840, 1080, 1920, 1080, false))
        assertFalse(outputLooksStereo(1920, 1080, 3840, 1080, true))
        assertTrue(outputLooksStereo(0, 0, 0, 0, true))
        assertFalse(outputLooksStereo(1920, 1080, 0, 0, true))
        assertFalse(outputLooksStereo(1920, 1080, 1920, 1080, true))
        assertTrue(outputLooksStereo(0, 0, 3840, 1080, false))
    }

    @Test
    fun pointerWidthIsHalfWhileSplit() {
        HaloSurfaceBounds.widthFraction = 0.5f
        assertEquals(960, HaloSurfaceBounds.projectedWidthPx(1920))
        HaloSurfaceBounds.widthFraction = 1f
        assertEquals(1920, HaloSurfaceBounds.projectedWidthPx(1920))
    }

    @Test
    fun veryWideScreenLooksLikeTheGlassesOwn3dMode() {
        assertTrue(looksLikeDualEyeDisplay(3840, 1080))
        assertFalse(looksLikeDualEyeDisplay(1920, 1080))
        assertFalse(looksLikeDualEyeDisplay(2560, 1080))
        assertFalse(looksLikeDualEyeDisplay(0, 0))
    }

    @Test
    fun transientInvalidDimensionsRetainLastValidMode() {
        assertTrue(resolveDualEyeDisplay(0, 1080, previous = true))
        assertFalse(resolveDualEyeDisplay(1920, 0, previous = false))
        assertTrue(resolveDualEyeDisplay(3840, 1080, previous = false))
        assertFalse(resolveDualEyeDisplay(1920, 1080, previous = true))
    }

    @Test
    fun returnToTwoDNoteOnlyForAFlatFilmInThe3dMode() {
        assertTrue(shouldShowReturnTo2dNote(display3dActive = true, filmShown = true, fullFrame3dFilm = false))
        assertFalse(shouldShowReturnTo2dNote(display3dActive = true, filmShown = true, fullFrame3dFilm = true))
        assertFalse(shouldShowReturnTo2dNote(display3dActive = true, filmShown = false, fullFrame3dFilm = false))
        assertFalse(shouldShowReturnTo2dNote(display3dActive = false, filmShown = true, fullFrame3dFilm = false))
    }

    @Test
    fun reconnectPromptOnlyWhen3dWasWantedAndIsNotBack() {
        assertTrue(shouldPromptReturnTo3d(wanted = true, dualNow = false, filmShown = true))
        assertFalse(shouldPromptReturnTo3d(wanted = true, dualNow = true, filmShown = true))
        assertFalse(shouldPromptReturnTo3d(wanted = false, dualNow = false, filmShown = true))
        assertFalse(shouldPromptReturnTo3d(wanted = true, dualNow = false, filmShown = false))
    }
}
