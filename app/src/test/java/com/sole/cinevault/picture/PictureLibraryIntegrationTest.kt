package com.sole.cinevault.picture

import com.google.gson.Gson
import com.sole.cinevault.VideoWithMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WP7: library record → library-cache JSON (as PlaybackMemory stores it) → the player's
 * evidence bridge → the single classifier. Catches field-name, Gson-null and genre-format
 * breaks that synthetic PictureEvidence tests cannot see. No movie-name special cases.
 */
class PictureLibraryIntegrationTest {
    private val gson = Gson()

    private fun stored(json: String): VideoWithMetadata =
        gson.fromJson(gson.toJson(gson.fromJson(json, VideoWithMetadata::class.java)), VideoWithMetadata::class.java)

    private fun auto(fileName: String, json: String?) =
        PictureContentDetector.classify(pictureEvidenceFor(fileName, json?.let(::stored)))

    @Test fun matchedLiveActionFilmIsFilmFromLibrary() {
        val c = auto("Avengers.Age.of.Ultron.2015.1080p.mkv", """{"video":{"name":"Avengers.Age.of.Ultron.2015.1080p.mkv","path":"/m/a.mkv"},
            "title":"Avengers: Age of Ultron","subtitle":"","type":"movie","tmdbId":99861,
            "genres":["Action","Adventure","Science Fiction"],"originalLanguage":"en"}""")
        assertEquals(PictureContent.FILM, c.content)
        assertEquals(PictureEvidenceSource.LIBRARY, c.source)
        assertFalse(c.heavyAnimeEligible)
    }

    @Test fun matchedJapaneseAnimationIsAnimeAndMayUseAnime4k() {
        val c = auto("Princess.Mononoke.1997.mkv", """{"video":{"name":"Princess.Mononoke.1997.mkv","path":"/m/p.mkv"},
            "title":"Princess Mononoke","subtitle":"","type":"movie","tmdbId":128,
            "genres":["Adventure","Fantasy","Animation"],"originalLanguage":"ja"}""")
        assertEquals(PictureContent.ANIME, c.content)
        assertEquals(PictureConfidence.HIGH, c.confidence)
        assertTrue(c.heavyAnimeEligible)
    }

    @Test fun matchedWesternAnimationIsAnimation() {
        val c = auto("Spider-Man.Across.the.Spider-Verse.2023.mkv", """{"video":{"name":"x.mkv","path":"/m/s.mkv"},
            "title":"Spider-Man: Across the Spider-Verse","subtitle":"","type":"movie","tmdbId":569094,
            "genres":["Animation","Action","Adventure","Science Fiction"],"originalLanguage":"en"}""")
        assertEquals(PictureContent.ANIMATION, c.content)
        assertEquals(PictureEvidenceSource.LIBRARY, c.source)
        assertFalse(c.heavyAnimeEligible)
    }

    @Test fun tvGenresCombinedWithAmpersandStillCount() {
        val c = auto("Show.S01E01.mkv", """{"video":{"name":"Show.S01E01.mkv","path":"/t/1.mkv"},
            "title":"Show","subtitle":"S1 E1","type":"tv","tmdbId":1429,
            "genres":["Animation","Action & Adventure","Sci-Fi & Fantasy"],"originalLanguage":"ja"}""")
        assertEquals(PictureContent.ANIME, c.content)
    }

    @Test fun unmatchedRecordWithoutProviderDataFallsBackHonestly() {
        // A test build without provider keys: the record exists but holds no identity or genres.
        val c = auto("Alita.Battle.Angel.2019.mkv", """{"video":{"name":"Alita.Battle.Angel.2019.mkv","path":"/m/al.mkv"},
            "title":"Alita Battle Angel","subtitle":"","type":"movie"}""")
        assertEquals(PictureContent.FILM, c.content)
        assertEquals(PictureEvidenceSource.FALLBACK, c.source)
        assertFalse(c.heavyAnimeEligible)
    }

    @Test fun noRecordAtAllFallsBackHonestly() {
        val c = auto("Some.Film.2020.mkv", null)
        assertEquals(PictureEvidenceSource.FALLBACK, c.source)
    }

    @Test fun releaseGroupWithoutLibraryDataStaysMediumAndIneligible() {
        val c = auto("[SubsPlease] Promare (1080p).mkv", null)
        assertEquals(PictureContent.ANIME, c.content)
        assertEquals(PictureEvidenceSource.FILENAME, c.source)
        assertFalse(c.heavyAnimeEligible)
    }

    @Test fun editorialAndPackingDecisionsStayIndependentAndRejectOtherVersions() {
        val row = stored("""{"video":{"name":"sample.mkv","path":"/movie/sample.mkv"},
            "title":"Sample","type":"movie","tmdbId":1,"genres":["Animation"],"originalLanguage":"ja"}""")
        val confirmed = com.sole.cinevault.glasses.stereo.PackingChoice.HALF_SBS
        val exact = contentSnapshot(row.video.path, row.video.name, row, null, confirmed)
        assertEquals(PictureContent.ANIME, exact.editorial.content)
        assertEquals(com.sole.cinevault.glasses.stereo.StereoEvidenceKind.CONFIRMED, exact.layout?.kind)
        val other = contentSnapshot("/alternate/sample.mkv", row.video.name, row, null, null)
        assertEquals(PictureEvidenceSource.FALLBACK, other.editorial.source)
        assertTrue(other.layout == null)
    }
}
