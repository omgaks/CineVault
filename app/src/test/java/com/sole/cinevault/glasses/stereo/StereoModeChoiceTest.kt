package com.sole.cinevault.glasses.stereo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class StereoModeChoiceTest {
    @Test fun storedValuesRoundTripAndUnknownFallsBackToAuto() {
        StereoModeChoice.entries.forEach { assertEquals(it, StereoModeChoice.fromStored(it.stored)) }
        assertEquals(StereoModeChoice.AUTO, StereoModeChoice.fromStored(null))
        assertEquals(StereoModeChoice.AUTO, StereoModeChoice.fromStored("unknown"))
    }

    @Test fun manualOverridesMapToPlaybackModes() {
        assertNull(StereoModeChoice.AUTO.toOverride())
        assertEquals(StereoPlaybackMode.NORMAL_2D, StereoModeChoice.OFF.toOverride())
        assertEquals(StereoPlaybackMode.SIDE_BY_SIDE, StereoModeChoice.SIDE_BY_SIDE.toOverride())
        assertEquals(StereoPlaybackMode.TOP_BOTTOM, StereoModeChoice.TOP_BOTTOM.toOverride())
    }

    @Test fun forcedSbsOnPlainFilmStillPlansNativeSbs() {
        val decision = StereoPlaybackPolicy.resolve(
            detected = StereoPlaybackDetector.detect("holiday.mkv"),
            externalDisplayActive = true,
            userOverride = StereoModeChoice.SIDE_BY_SIDE.toOverride(),
        )
        val plan = ExternalStereoRenderPlanner.plan(decision, externalDisplayDestination = true)
        assertEquals(StereoPlaybackMode.SIDE_BY_SIDE, plan.mode)
        assertEquals(true, plan.forceFillExternalFrame)
    }

    @Test fun offOverridesAMarkedSbsFile() {
        val decision = StereoPlaybackPolicy.resolve(
            detected = StereoPlaybackDetector.detect("movie.3D.SBS.mkv"),
            externalDisplayActive = true,
            userOverride = StereoModeChoice.OFF.toOverride(),
        )
        assertEquals(StereoPlaybackMode.NORMAL_2D, decision.mode)
    }

    @Test fun noticesAreHonest() {
        val sbs = ExternalStereoRenderPlanner.plan(
            StereoPlaybackDetector.detect("a.sbs.mkv"), externalDisplayDestination = true)
        val tab = ExternalStereoRenderPlanner.plan(
            StereoPlaybackDetector.detect("a.tab.mkv"), externalDisplayDestination = true)
        val flat = ExternalStereoRenderPlanner.plan(
            StereoPlaybackDetector.detect("a.mkv"), externalDisplayDestination = true)
        assertNotNull(StereoNoticeResolver.resolve(sbs))
        assertNull(StereoNoticeResolver.resolve(sbs, hardware3d = true))
        assert(StereoNoticeResolver.resolve(tab)!!.detail.contains("original"))
        assert(StereoNoticeResolver.resolve(tab, hardware3d = true)!!.detail.contains("not active"))
        assert(StereoNoticeResolver.resolve(tab, convertedTopBottom = true, hardware3d = true)!!.detail.contains("Converted"))
        assertNull(StereoNoticeResolver.resolve(flat))
    }

    @org.junit.Test
    fun aBlockedFilmKeepsItsInstructionsButNeverCoversTheControls() {
        val blocked = StereoNotice("Can't show", "HDR", steps = listOf("Switch to 2D", "Press Play"))
        val info = StereoNotice("3D", "Side-by-side")
        assert(stereoNoticeVisible(blocked, fresh = true, controlsVisible = true))
        assert(stereoNoticeVisible(blocked, fresh = false, controlsVisible = false))
        assert(!stereoNoticeVisible(blocked, fresh = false, controlsVisible = true))
        assert(!stereoNoticeVisible(info, fresh = false, controlsVisible = false))
        assert(!stereoNoticeVisible(null, fresh = true, controlsVisible = false))
    }
}
