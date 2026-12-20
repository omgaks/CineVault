package com.sole.cinevault.picture

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackClassificationTest {
    @Test fun sparseMetadataRequiresCorroboration() {
        fun local(name: String) = PictureContentDetector.classify(name)
        assertEquals(PictureContent.FILM, local("Avengers.Endgame.2019.1080p.mkv"))
        assertEquals(PictureContent.ANIMATION, local("Spider-Man.Into.the.Spider-Verse.2018.mp4"))
        assertEquals(PictureContent.ANIME, local("Your.Name.(2016).mkv"))
        assertEquals(PictureContent.AUTO, local("Your Name.mkv"))
        assertEquals(PictureContent.AUTO, PictureContentDetector.classify(
            "Your.Name.2016.mkv", type = "movie", tmdbId = 42))
    }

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
