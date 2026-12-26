package com.sole.cinevault.picture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The single classifier. Titles here are ordinary test inputs, not hardcoded answers:
 * every decision comes from genres, language, keywords and release evidence.
 */
class PictureClassifierTest {
    private fun classify(
        file: String, genres: List<String> = emptyList(), type: String = "", id: Int? = null,
        language: String? = null, keywords: List<String> = emptyList(), title: String = "",
    ) = PictureContentDetector.classify(PictureEvidence(file, title, genres, type, id, language, keywords))

    @Test fun `combined TV genres are split and recognised`() {
        assertEquals(setOf("action", "adventure", "science fiction", "fantasy", "war", "politics"),
            PictureContentDetector.normalizeGenres(listOf("Action & Adventure", "Sci-Fi & Fantasy", "War & Politics")))
        val series = classify("S01E01.mkv", listOf("Sci-Fi & Fantasy", "Action & Adventure"), "tv", 1399)
        assertEquals(PictureContent.FILM, series.content)
        assertEquals(PictureConfidence.HIGH, series.confidence)
        assertEquals(PictureEvidenceSource.LIBRARY, series.source)
    }

    @Test fun `every non-animation TMDB genre now resolves to Film`() {
        for (genre in listOf("Fantasy", "Family", "Mystery", "Music", "Western", "TV Movie", "Kids", "Reality", "Soap")) {
            val result = classify("x.mkv", listOf(genre), "movie", 7)
            assertEquals(genre, PictureContent.FILM, result.content)
            assertEquals(genre, PictureEvidenceSource.LIBRARY, result.source)
        }
    }

    @Test fun `Japanese live action stays Film despite language and script`() {
        val result = classify("映画テスト.mkv", listOf("Drama", "Thriller"), "movie", 9, "ja")
        assertEquals(PictureContent.FILM, result.content)
        assertEquals(PictureConfidence.HIGH, result.confidence)
        assertNotNull(result.conflict)
    }

    @Test fun `live-action remake keyword wins over an anime-sounding title`() {
        val result = classify("Ghost.in.the.Shell.2017.mkv", listOf("Action", "Science Fiction"), "movie", 315837,
            "en", listOf("based on manga", "live action remake"))
        assertEquals(PictureContent.FILM, result.content)
    }

    @Test fun `animated Japanese original is Anime with high confidence`() {
        val result = classify("Movie.2016.mkv", listOf("Animation", "Romance", "Drama"), "movie", 372058, "ja")
        assertEquals(PictureContent.ANIME, result.content)
        assertEquals(PictureConfidence.HIGH, result.confidence)
        assertTrue(result.heavyAnimeEligible)
    }

    @Test fun `known romanised anime title corroborates Animation metadata`() {
        val result = classify("Princess Mononoke 1997 1080p BluRay.mkv", listOf("Animation", "Adventure", "Fantasy"))
        assertEquals(PictureContent.ANIME, result.content)
        assertEquals(PictureEvidenceSource.COMBINED, result.source)
    }

    @Test fun `western and CGI animation stay Animation`() {
        val result = classify("Movie.2018.mp4", listOf("Animation", "Action", "Science Fiction"), "movie", 324857, "en")
        assertEquals(PictureContent.ANIMATION, result.content)
        assertEquals(PictureConfidence.HIGH, result.confidence)
        assertFalse(result.heavyAnimeEligible)
    }

    @Test fun `Chinese and Korean animation is Animation with medium confidence and a note`() {
        for (lang in listOf("zh", "zh-CN", "ko")) {
            val result = classify("Ep01.mkv", listOf("Animation", "Action & Adventure"), "tv", 5, lang)
            assertEquals(lang, PictureContent.ANIMATION, result.content)
            assertEquals(lang, PictureConfidence.MEDIUM, result.confidence)
            assertNotNull(lang, result.conflict)
        }
    }

    @Test fun `explicit anime genre or keyword is Anime`() {
        assertEquals(PictureContent.ANIME, classify("x.mkv", listOf("Anime", "Action")).content)
        assertEquals(PictureContent.ANIME, classify("x.mkv", listOf("Animation"), "tv", 3, "en", listOf("anime")).content)
    }

    @Test fun `anime release group alone is medium anime evidence`() {
        val result = classify("[SubsPlease] Example - 01 (1080p).mkv")
        assertEquals(PictureContent.ANIME, result.content)
        assertEquals(PictureConfidence.MEDIUM, result.confidence)
        assertEquals(PictureEvidenceSource.FILENAME, result.source)
    }

    @Test fun `Japanese script or a known title alone never decides`() {
        for (name in listOf("映画テスト.mkv", "Your.Name.2016.mkv", "Some anime collection.mkv")) {
            val result = classify(name)
            assertEquals(name, PictureContent.FILM, result.content)
            assertEquals(name, PictureEvidenceSource.FALLBACK, result.source)
            assertTrue(name, result.conservative)
            assertNotNull(name, result.conflict)
        }
    }

    @Test fun `no evidence is an honest conservative Film fallback, never AUTO`() {
        val result = classify("opaque.mkv")
        assertEquals(PictureClassification.SAFE_FALLBACK, result)
        assertEquals(PictureContent.FILM, result.content)
        assertTrue(result.conservative)
        assertFalse(result.heavyAnimeEligible)
        assertNull(result.conflict)
    }

    @Test fun `unmatched local genres are medium confidence`() {
        val result = classify("opaque.mkv", listOf("Family"), "movie")
        assertEquals(PictureContent.FILM, result.content)
        assertEquals(PictureConfidence.MEDIUM, result.confidence)
    }

    @Test fun `manual choice is always eligible and never conservative`() {
        val manual = PictureClassification.manual(PictureContent.ANIME)
        assertTrue(manual.heavyAnimeEligible)
        assertFalse(manual.conservative)
        assertEquals(PictureEvidenceSource.MANUAL, manual.source)
    }

    @Test fun `fallback runs the Film engine at restrained strength instead of disabling engines`() {
        val settings = PictureSettings(preset = PicturePreset.NATURAL, intensity = 1f)
        val safe = PictureProfiles.toShaderParams(settings, comparing = false, active = true,
            detectedContent = PictureClassification.SAFE_FALLBACK.content, conservative = true)
        assertEquals(PictureContent.FILM, safe.content)
        assertEquals(PictureProfiles.CONSERVATIVE_STRENGTH, safe.amount, 0.0001f)
        val sure = PictureProfiles.toShaderParams(settings, comparing = false, active = true,
            detectedContent = PictureContent.FILM)
        assertEquals(1f, sure.amount, 0.0001f)
    }
}
