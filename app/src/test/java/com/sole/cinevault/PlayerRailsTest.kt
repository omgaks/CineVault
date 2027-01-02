package com.sole.cinevault

import com.sole.cinevault.glasses.stereo.StereoEvidence
import com.sole.cinevault.glasses.stereo.StereoEvidenceKind
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerRailsTest {
    @After fun reset() { PlayerRailState.close() }

    @Test fun onlyOneGroupIsOpenAndTappingItAgainClosesIt() {
        PlayerRailState.toggle(PlayerRail.PLAYBACK)
        PlayerRailState.toggle(PlayerRail.STUDIOS)
        assertEquals(PlayerRail.STUDIOS, PlayerRailState.open)
        PlayerRailState.toggle(PlayerRail.STUDIOS)
        assertNull(PlayerRailState.open)
    }

    @Test fun closeReportsWhetherAnythingWasOpen() {
        assertFalse(PlayerRailState.close())
        PlayerRailState.sizes = true
        assertTrue(PlayerRailState.close())
        assertFalse(PlayerRailState.anyOpen)
    }

    @Test fun emptySpaceClosesOneLayerAtATime() {
        assertEquals(EmptyTap.CLOSE_WINDOW, emptyTap(windowOpen = true, railOpen = true, controlsShown = true))
        assertEquals(EmptyTap.CLOSE_RAIL, emptyTap(windowOpen = false, railOpen = true, controlsShown = true))
        assertEquals(EmptyTap.HIDE_CONTROLS, emptyTap(windowOpen = false, railOpen = false, controlsShown = true))
        assertEquals(EmptyTap.SHOW_CONTROLS, emptyTap(windowOpen = false, railOpen = false, controlsShown = false))
        // A group left open behind hidden controls never swallows the tap that shows them.
        assertEquals(EmptyTap.SHOW_CONTROLS, emptyTap(windowOpen = false, railOpen = true, controlsShown = false))
    }

    @Test fun stereoPillIsNeverOfferedForOrdinaryFilms() {
        assertFalse(showsStereoPill(null))
        for (kind in StereoEvidenceKind.entries) {
            val shown = showsStereoPill(evidence(kind))
            if (kind == StereoEvidenceKind.ORDINARY_2D) assertFalse(shown) else assertTrue(kind.name, shown)
        }
    }

    private fun evidence(kind: StereoEvidenceKind) =
        StereoEvidence(kind, com.sole.cinevault.glasses.stereo.StereoPlaybackMode.SIDE_BY_SIDE, "test")

    @Test fun closedPlaybackPillShowsWhatWasChanged() {
        assertNull(playbackBadge(1f, 0))
        assertEquals("1.5×", playbackBadge(1.5f, 20))
        assertEquals("2×", playbackBadge(2f, 0))
        assertEquals("20m", playbackBadge(1f, 20))
    }

    @Test fun bothGroupsFitSideBySideOnEveryPhone() {
        for (width in 320..1400 step 20) {
            val sizes = playerRailSizes(width.toFloat())
            assertTrue("$width", sizes.playback.value + sizes.studios.value + 14f + 14f <= width)
        }
    }

    @Test fun rolledDownPillsAlwaysKeepRoomForTwo() {
        assertTrue(railItemsMaxHeight(300f, 60f, 200f) >= 2 * 48f)
        assertEquals(800f - 60f - 48f - 150f, railItemsMaxHeight(800f, 60f, 150f), 0.01f)
    }
}
