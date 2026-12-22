package com.sole.cinevault.picture.visual

import com.sole.cinevault.picture.PictureConfidence
import com.sole.cinevault.picture.PictureContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** WP8: the Picture Studio hint says honestly what "look at the film" is doing. */
class PictureVisualStatusTest {
    private fun verdict(content: PictureContent?, confidence: PictureConfidence = PictureConfidence.MEDIUM) =
        VisualVerdict(content, confidence, 6, 0, emptyMap(), "test")

    @Test fun offTellsWhereTheSwitchLives() {
        assertTrue(PictureVisualStatus.Off.label.contains("Settings › Quick switches"))
        assertFalse(PictureVisualStatus.Off.busy)
    }

    @Test fun onlyWaitingAndAnalysingShowASpinner() {
        assertTrue(PictureVisualStatus.Waiting.busy)
        assertTrue(PictureVisualStatus.Analysing.busy)
        assertFalse(PictureVisualStatus.Inconclusive.busy)
        assertFalse(PictureVisualStatus.Skipped("HDR").busy)
    }

    @Test fun resultNamesContentConfidenceAndWhetherRemembered() {
        assertEquals("Looked at the film: Anime · medium",
            PictureVisualStatus.of(verdict(PictureContent.ANIME), cached = false).label)
        assertEquals("Looked at the film: Film · low (remembered)",
            PictureVisualStatus.of(verdict(PictureContent.FILM, PictureConfidence.LOW), cached = true).label)
    }

    @Test fun noAnswerIsReportedAsInconclusiveNotAsFilm() {
        assertEquals(PictureVisualStatus.Inconclusive, PictureVisualStatus.of(verdict(null), cached = false))
    }

    @Test fun skippedCarriesItsReason() {
        assertEquals("Look at the film skipped: protected video",
            PictureVisualStatus.Skipped("protected video").label)
    }
}
