package com.sole.cinevault.glasses.display

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** WP2/WP10/WP11: the glasses window survives CineVault going to the background. */
class GlassesSessionRetentionTest {

    @Test fun foregroundAlwaysAllowsTheGlassesWindow() {
        assertTrue(keepsGlassesSession(foreground = true, showing = false, finishing = false))
        assertTrue(keepsGlassesSession(foreground = true, showing = true, finishing = false))
    }

    @Test fun minimisePickerOrLockKeepsAWindowThatIsAlreadyShowing() {
        assertTrue(keepsGlassesSession(foreground = false, showing = true, finishing = false))
    }

    @Test fun backgroundNeverOpensANewWindow() {
        assertFalse(keepsGlassesSession(foreground = false, showing = false, finishing = false))
    }

    @Test fun closingCineVaultReleasesTheWindow() {
        assertFalse(keepsGlassesSession(foreground = false, showing = true, finishing = true))
        assertFalse(keepsGlassesSession(foreground = true, showing = true, finishing = true))
    }
}
