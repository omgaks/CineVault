package com.sole.cinevault.picture

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PictureTransitionPolicyTest {
    private fun wait(changes: Boolean = true, active: Boolean = true, playing: Boolean = true,
                     panel: Boolean = false, shown: Boolean = true) =
        PictureTransitionPolicy.mustWait(changes, active, playing, panel, shown)

    @Test fun `visible change mid-playback waits for a calm moment`() = assertTrue(wait())

    @Test fun `changes apply at once when nothing visible would jump`() {
        assertFalse("no change on screen", wait(changes = false))
        assertFalse("enhancement not running", wait(active = false))
        assertFalse("paused", wait(playing = false))
        assertFalse("Studio open", wait(panel = true))
        assertFalse("before the first frame", wait(shown = false))
    }

    @Test fun `grain and source-quality adjustments differ only where the picture changes`() {
        val clean = PictureSourceQualityProfile.UNKNOWN.copy(resolution = PictureSourceResolution.FULL_HD, grain = PictureGrain.NONE)
        val grainy = clean.copy(grain = PictureGrain.HEAVY)
        // Film: grain changes the adjustment, so mid-playback it must wait.
        val filmChange = PictureSourceQualityPolicy.adjust(PictureContent.FILM, clean) !=
            PictureSourceQualityPolicy.adjust(PictureContent.FILM, grainy)
        assertTrue(filmChange)
        assertTrue(wait(changes = filmChange))
        // Anime ignores grain: same adjustment, nothing visible, applies at once.
        val animeChange = PictureSourceQualityPolicy.adjust(PictureContent.ANIME, clean) !=
            PictureSourceQualityPolicy.adjust(PictureContent.ANIME, grainy)
        assertFalse(animeChange)
        assertFalse(wait(changes = animeChange))
    }
}
