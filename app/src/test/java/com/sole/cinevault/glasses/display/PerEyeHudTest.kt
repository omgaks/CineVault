package com.sole.cinevault.glasses.display

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Freezes b9 behaviour: packed films split the HUD per eye; b10 adds the masked case only. */
class PerEyeHudTest {
    @After fun reset() = ExternalPlayerHudState.reset()

    @Test
    fun nativePackedFilmSplitsTheHudAsInB9() {
        ExternalPlayerHudState.fullFrame3d = true
        assertTrue(ExternalPlayerHudState.perEyeHud)
    }

    @Test
    fun maskedFilmInHardware3dAlsoSplitsTheHud() {
        // b9 1000247525: Dolby Vision masked in 3D, notice per eye, controls once across both.
        ExternalPlayerHudState.fullFrame3d = false
        ExternalPlayerHudState.maskedDual = true
        assertTrue(ExternalPlayerHudState.perEyeHud)
    }

    @Test
    fun ordinary2dKeepsOneHud() {
        assertFalse(ExternalPlayerHudState.perEyeHud)
    }

    @Test
    fun resetClearsTheMaskedState() {
        ExternalPlayerHudState.maskedDual = true
        ExternalPlayerHudState.reset()
        assertFalse(ExternalPlayerHudState.perEyeHud)
    }
}
