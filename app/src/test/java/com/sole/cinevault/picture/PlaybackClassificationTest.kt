package com.sole.cinevault.picture

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackClassificationTest {
    @Test fun sparseMetadataRequiresCorroboration() {
        fun local(name: String) = PictureContentDetector.classify(name)
        assertEquals(PictureContent.AUTO, local("Avengers.Endgame.2019.1080p.mkv"))
        assertEquals(PictureContent.AUTO, local("Spider-Man.Into.the.Spider-Verse.2018.mp4"))
        assertEquals(PictureContent.AUTO, local("Your.Name.(2016).mkv"))
        assertEquals(PictureContent.AUTO, local("Your Name.mkv"))
        assertEquals(PictureContent.AUTO, PictureContentDetector.classify(
            "Your.Name.2016.mkv", type = "movie", tmdbId = 42))
    }

    @Test fun normalizedMetadataWithoutTitleHints() {
        assertEquals(PictureContent.ANIME, PictureContentDetector.classify(
            "001.mkv", genres = listOf("Family|Animation"), language = "ja_JP"))
        assertEquals(PictureContent.ANIMATION, PictureContentDetector.classify(
            "002.mkv", type = " Movie ", tmdbId = 11, keywords = listOf(" animation ")))
        assertEquals(PictureContent.FILM, PictureContentDetector.classify(
            "003.mkv", type = "movie", tmdbId = 12, genres = listOf("Drama"), language = "ja"))
    }

    @Test fun localGenresWithoutOnlineIdentity() {
        assertEquals(PictureContent.ANIME, PictureContentDetector.classify(
            "Your.Name.2016.mkv", genres = listOf("Animation"), language = "jpn"))
        assertEquals(PictureContent.ANIMATION, PictureContentDetector.classify(
            "Spider-Man.Into.the.Spider-Verse.2018.mp4", genres = listOf("Animation")))
        assertEquals(PictureContent.FILM, PictureContentDetector.classify(
            "Avengers.Endgame.2019.mkv", type = "movie", genres = listOf("Action")))
        assertEquals(PictureContent.AUTO, PictureContentDetector.classify("opaque.mkv", type="movie", genres=listOf("Family")))
        assertEquals(PictureContent.FILM, PictureContentDetector.classify("Your.Name.2016.mkv", type="movie", genres=listOf("Drama"), language="ja"))
    }

    @Test fun matchedTitles() {
        fun movie(title: String, id: Int, genre: String) = PictureContentDetector.classify(
            "movie.SBS.mkv", title, listOf(genre), "movie", id)
        assertEquals(PictureContent.FILM, movie("Avengers: Endgame", 299534, "Action"))
        assertEquals(PictureContent.ANIMATION, movie("Spider-Man: Into the Spider-Verse", 324857, "Animation"))
        assertEquals(PictureContent.ANIMATION, movie("Toy Story", 862, "Animation"))
        assertEquals(PictureContent.ANIME, PictureContentDetector.classify("Spirited Away", genres = listOf("Animation"), language = "ja"))
        assertEquals(PictureContent.ANIME, PictureContentDetector.classify("[SubsPlease] Demon.Slayer.mkv", genres = listOf("Animation")))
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
