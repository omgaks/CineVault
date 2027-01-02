package com.sole.cinevault.glasses.stereo

import com.sole.cinevault.glasses.display.shouldPromptReturnTo3d
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class Blocked3dSessionTest {
    @Before fun reset() = Blocked3dSession.resetForTest()

    @Test
    fun oneGuardPausePerViewing() {
        assertTrue(Blocked3dSession.claimPause("player1:film"))
        // Surface or window rebuilt for the same viewing: no second pause.
        assertFalse(Blocked3dSession.claimPause("player1:film"))
        // The film reopened (new player owner): a fresh viewing is guarded again.
        assertTrue(Blocked3dSession.claimPause("player2:film"))
    }

    @Test
    fun incompatibleFilmNeverPromptsReturnTo3d() {
        // b9 031057 lines 589-620: Dolby Vision film, glasses back at 1920x1080.
        assertFalse(shouldPromptReturnTo3d(wanted = true, dualNow = false, filmShown = true, filmIncompatibleIn3d = true))
        assertTrue(shouldPromptReturnTo3d(wanted = true, dualNow = false, filmShown = true, filmIncompatibleIn3d = false))
    }

    @Test
    fun memoryIsBounded() {
        repeat(40) { Blocked3dSession.claimPause("p$it:f") }
        assertTrue(Blocked3dSession.claimPause("p0:f"))
    }
}
