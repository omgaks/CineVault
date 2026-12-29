package com.sole.cinevault.glasses

import org.junit.Assert.*
import org.junit.Test

class DisplayChoiceTest {
    @Test fun zoomRailRespectsFilmAndInterfaceLimits() {
        assertEquals(2f, railScale(-1f, true), 0f)
        assertEquals(.5f, railScale(2f, true), 0f)
        assertEquals(.9f, railScale(.4f, false), .001f)
        assertEquals(.75f, railScale(1f, false), 0f)
    }
    @Test fun onlyActiveLocalPlaybackPausesOnSinkLoss() {
        assertTrue(lostLocalDisplay(2, null, false, true))
        assertTrue(lostLocalDisplay(2, 3, false, true))
        assertFalse(lostLocalDisplay(2, 2, false, true))
        assertFalse(lostLocalDisplay(2, null, true, true))
        assertFalse(lostLocalDisplay(2, null, false, false))
        assertFalse(lostLocalDisplay(null, 2, false, true))
    }
    @Test fun onlyRecognizedNamesActivateAutomatically() {
        assertTrue(knownGlasses(" RayNeo Air 4 Pro "))
        assertTrue(knownGlasses("XRGF39"))
        assertFalse(knownGlasses("TV XRGF39"))
        assertFalse(knownGlasses("External display"))
        assertFalse(knownGlasses(null))
    }

    @Test fun missingProductIdentityIsNotPersisted() {
        assertNull(productKey("UNK", "123"))
        assertNull(productKey("ABC", "000"))
        assertNull(productKey(null, "123"))
        assertNotEquals(productKey("ABC", "123"), productKey("DEF", "123"))
    }
}
