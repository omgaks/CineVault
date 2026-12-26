package com.sole.cinevault.glasses.continuity

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ResumeAfterReconnectTest {
    private val r = ResumeAfterReconnect()

    @Test fun interventionWhileDetachedInvalidatesEvenASecondLoss() {
        r.paused("a", 0)
        r.forget()
        r.lostAgain(44_000)
        assertFalse(r.shouldPlay("a", false, false, 45_000))
    }

    @Test fun aShortReconnectPlaysOnExactlyOnce() {
        r.paused("a", 0)
        assertTrue(r.shouldPlay("a", false, false, 6_500))
        assertFalse(r.shouldPlay("a", false, false, 6_600))
    }

    @Test fun a3dFilmWaitsForThe3dModeAcrossASecondReconnect() {
        r.paused("a", 0)
        assertFalse(r.shouldPlay("a", false, true, 7_000))
        r.lostAgain(40_000)
        assertTrue(r.shouldPlay("a", false, false, 60_000))
    }

    @Test fun neverAfterTheUserPlayedChangedFilmOrLeftItLong() {
        r.paused("a", 0); assertFalse(r.shouldPlay("a", true, false, 100)); assertFalse(r.shouldPlay("a", false, false, 200))
        r.paused("a", 0); assertFalse(r.shouldPlay("b", false, false, 100)); assertFalse(r.shouldPlay("a", false, false, 200))
        r.paused("a", 0); assertFalse(r.shouldPlay("a", false, false, 46_000))
    }

    @Test fun aFilmPausedByTheUserStaysPaused() {
        r.lostAgain(10); assertFalse(r.shouldPlay("a", false, false, 20))
    }
}
