package com.sole.cinevault.glasses.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** B12-15: in-tile timers and the audited, truthful capture copy. */
class CaptureStudioCopyTest {
    @Test
    fun tileClockShowsMinutesAndSeconds() {
        assertEquals("00:00", captureClock(0))
        assertEquals("00:24", captureClock(24))
        assertEquals("01:12", captureClock(72))
        assertEquals("20:00", captureClock(1200))
        assertEquals("00:00", captureClock(-3))
    }

    @Test
    fun modeLineNamesTheRealModeAndEye() {
        assertTrue(captureModeLine(full = true, eye = StereoView.LEFT, stereo = true).endsWith("left eye"))
        assertTrue(captureModeLine(full = false, eye = StereoView.PACKED, stereo = false).startsWith("Clean Movie"))
        assertFalse(captureModeLine(full = true, eye = StereoView.PACKED, stereo = false).contains("eye"))
    }

    @Test
    fun helpNoLongerContradictsFullExperienceVideo() {
        // b11 said "Video excludes Halo and menus" while Full Experience video uses the same compositor.
        assertFalse(CAPTURE_HELP.contains("excludes Halo"))
        assertFalse(CAPTURE_HELP.contains("screenshot cannot be taken while video records"))
        assertTrue(CAPTURE_HELP.contains("screenshots use the next video frame"))
        assertTrue(CAPTURE_HELP.contains("Closing Capture Studio stops nothing"))
    }
}
