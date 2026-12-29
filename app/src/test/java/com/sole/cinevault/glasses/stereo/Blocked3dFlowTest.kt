package com.sole.cinevault.glasses.stereo

import com.sole.cinevault.glasses.display.ExternalPlayerHudState
import com.sole.cinevault.glasses.display.shouldPromptReturnTo3d
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The b9 031057 sequence as state transitions: Dolby Vision opened in hardware 3D, guard,
 * decoder restart (0x0), owner switches the glasses to 2D, display returns at 1920x1080.
 */
class Blocked3dFlowTest {
    @After fun reset() {
        Blocked3dSession.resetForTest()
        ExternalPlayerHudState.reset()
    }

    @Test
    fun blockedFilmThroughManual2dRecovery() {
        val viewing = "player:dv-film"
        // 1. Format known, glasses dual: masked, per-eye controls, one pause.
        Blocked3dSession.incompatibleIn3d = true
        ExternalPlayerHudState.maskedDual = true
        assertTrue(ExternalPlayerHudState.perEyeHud)
        assertTrue(Blocked3dSession.claimPause(viewing))
        // 2. Audio sink retry / decoder restart rebuilds the surface: no second pause.
        assertFalse(Blocked3dSession.claimPause(viewing))
        // 3. Glasses switched to 2D by the owner: single HUD, film still incompatible in 3D.
        ExternalPlayerHudState.maskedDual = false
        assertFalse(ExternalPlayerHudState.perEyeHud)
        // 4. Display back at 1920x1080: whatever "wanted 3D" says, no return-to-3D prompt.
        assertFalse(shouldPromptReturnTo3d(wanted = true, dualNow = false, filmShown = true,
            filmIncompatibleIn3d = Blocked3dSession.incompatibleIn3d))
    }

    @Test
    fun ordinaryFilmStillGetsTheReconnectPrompt() {
        Blocked3dSession.incompatibleIn3d = false
        assertTrue(shouldPromptReturnTo3d(wanted = true, dualNow = false, filmShown = true,
            filmIncompatibleIn3d = Blocked3dSession.incompatibleIn3d))
    }
}
