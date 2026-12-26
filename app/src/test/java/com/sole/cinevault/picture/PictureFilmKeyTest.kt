package com.sole.cinevault.picture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** B13-12: one choice for every copy of a film, and never for another film. */
class PictureFilmKeyTest {
    @Test fun theFlatAnd3dCopiesShareOneChoice() {
        assertEquals(pictureFilmKey(null, "Film.Of.Spiders.2018.3D.HSBS.mp4"), pictureFilmKey(null, "Film Of Spiders (2018) 2160p HDR.mkv"))
        assertEquals("film7", pictureFilmKey(7, "anything.mkv"))
    }

    @Test fun otherFilmsAndUnclearNamesDoNot() {
        assertNotEquals(pictureFilmKey(null, "Dune.1984.mkv"), pictureFilmKey(null, "Dune.2021.mkv"))
        assertNull(pictureFilmKey(null, "Dune.mkv")); assertNull(pictureFilmKey(null, "Show.S01E02.2020.mkv"))
    }

    @Test fun theSharedChoiceIsAsGoodAsAManualOne() {
        assertTrue(PictureClassification.sameFilm(PictureContent.ANIME).heavyAnimeEligible)
        assertTrue(!PictureClassification.sameFilm(PictureContent.ANIMATION).conservative)
    }
}
