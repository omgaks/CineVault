package com.sole.cinevault.glasses.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/** Full Experience capture: regions, names and the film-layer composite decision. */
class FullExperienceCaptureTest {
    @Test fun packedKeepsTheWholeDualEyeWindowWithoutScaling() {
        assertEquals(CaptureRegion(0, 0, 3840, 1080), fullCaptureRegion(3840, 1080, dual = true, eye = StereoView.PACKED))
    }

    @Test fun eachEyeKeepsItsOwnHalf() {
        assertEquals(CaptureRegion(0, 0, 1920, 1080), fullCaptureRegion(3840, 1080, dual = true, eye = StereoView.LEFT))
        assertEquals(CaptureRegion(1920, 0, 3840, 1080), fullCaptureRegion(3840, 1080, dual = true, eye = StereoView.RIGHT))
    }

    @Test fun eyeChoiceIsIgnoredOutsideHardware3d() {
        assertEquals(CaptureRegion(0, 0, 1920, 1080), fullCaptureRegion(1920, 1080, dual = false, eye = StereoView.LEFT))
    }

    @Test fun fittingKeepsTheRegionShape() {
        // A packed 32:9 frame into a 1920x1080 encoder: letterboxed, never stretched.
        assertEquals(CaptureRegion(0, 270, 1920, 810), fitInside(CaptureRegion(0, 0, 3840, 1080), 1920, 1080))
        assertEquals(CaptureRegion(0, 0, 1920, 1080), fitInside(CaptureRegion(1920, 0, 3840, 1080), 1920, 1080))
    }

    @Test fun modeLabelsNameTheViewAndEye() {
        assertEquals("Clean", captureModeLabel(CaptureView.CLEAN, dual = true, eye = StereoView.LEFT))
        assertEquals("Full", captureModeLabel(CaptureView.FULL, dual = false, eye = StereoView.PACKED))
        assertEquals("Full-Packed", captureModeLabel(CaptureView.FULL, dual = true, eye = StereoView.PACKED))
        assertEquals("Full-Right", captureModeLabel(CaptureView.FULL, dual = true, eye = StereoView.RIGHT))
    }

    @Test fun captureNamesCarryBuildModeAndTime() {
        val default = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Apia"))
            val at = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 22, 18, 30, 25) }.timeInMillis
            assertEquals("CineVault_b8_Full-Packed_20261222_183025", captureBaseName(8, "Full-Packed", at))
        } finally {
            TimeZone.setDefault(default)
        }
    }

    @Test fun filmGoesUnderTheInterfaceOnlyWhenTheHoleIsSeeThrough() {
        assertTrue(movieHoleIsTransparent(listOf(0, 0, 12)))
        assertFalse(movieHoleIsTransparent(listOf(0, 255, 0)))
        assertFalse(movieHoleIsTransparent(emptyList()))
    }
}
