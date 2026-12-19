package com.sole.cinevault.picture

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackClassificationTest {
    @Test fun matchedTitles() {
        fun movie(title: String, id: Int, genre: String) = PictureContentDetector.classify(
            "movie.SBS.mkv", title, listOf(genre), "movie", id)
        assertEquals(PictureContent.FILM, movie("Avengers: Endgame", 299534, "Action"))
        assertEquals(PictureContent.ANIMATION, movie("Spider-Man: Into the Spider-Verse", 324857, "Animation"))
        assertEquals(PictureContent.ANIMATION, movie("Toy Story", 862, "Family"))
        assertEquals(PictureContent.ANIME, movie("Spirited Away", 129, "Animation"))
        assertEquals(PictureContent.ANIME, PictureContentDetector.classify("Demon.Slayer.mkv", genres = listOf("Animation")))
    }

    @Test fun uncertainThenEnrichedAndManualOverride() {
        val name = "日本.Half-SBS.3D.mp4"
        assertEquals(PictureContent.AUTO, PictureContentDetector.classify(name, language = "ja"))
        val enriched = PictureContentDetector.classify(name, language = "ja", genres = listOf("Animation"))
        assertEquals(PictureContent.ANIME, enriched)
        assertEquals(PictureContent.FILM, PictureProfiles.resolveContent(PictureContent.FILM, enriched))
        assertEquals(PictureContent.AUTO, PictureContentDetector.classify("short.mp4"))
    }
}
