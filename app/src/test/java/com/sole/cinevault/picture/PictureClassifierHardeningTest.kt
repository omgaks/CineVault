package com.sole.cinevault.picture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regressions for the final hardening review of P0-P4. */
class PictureClassifierHardeningTest {
    private fun classify(
        file: String, genres: List<String> = emptyList(), type: String = "", id: Int? = null,
        language: String? = null, keywords: List<String> = emptyList(),
    ) = PictureContentDetector.classify(PictureEvidence(file, "", genres, type, id, language, keywords))

    @Test fun `release group alone drives ordinary anime processing but never Anime4K`() {
        val r = classify("[SubsPlease] Show - 01 (1080p).mkv")
        assertEquals(PictureContent.ANIME, r.content)
        assertEquals(PictureConfidence.MEDIUM, r.confidence)
        assertFalse("ordinary anime engine at full strength", r.conservative)
        assertFalse("filename-only evidence must not unlock Anime4K", r.heavyAnimeEligible)
    }

    @Test fun `corroborated library anime and explicit choices unlock Anime4K`() {
        assertTrue(classify("[SubsPlease] Show - 01.mkv", listOf("Animation"), "tv", 5).heavyAnimeEligible)
        assertTrue(classify("x.mkv", listOf("Animation"), "movie", 9, "ja").heavyAnimeEligible)
        assertTrue(PictureClassification.manual(PictureContent.ANIME).heavyAnimeEligible)
        assertTrue(PictureClassification.series(PictureContent.ANIME).heavyAnimeEligible)
    }

    @Test fun `visual-only or fallback anime never unlocks Anime4K`() {
        for (source in listOf(PictureEvidenceSource.VISUAL, PictureEvidenceSource.FALLBACK, PictureEvidenceSource.FILENAME)) {
            for (confidence in PictureConfidence.values()) {
                assertFalse("$source/$confidence",
                    PictureClassification(PictureContent.ANIME, confidence, source, "x").heavyAnimeEligible)
            }
        }
    }

    @Test fun `anime keyword on a live-action adaptation does not make it Anime`() {
        val r = classify("Show.S01E01.mkv", listOf("Action & Adventure", "Comedy"), "tv", 111110, "en",
            listOf("pirate", "based on manga", "anime"))
        assertEquals(PictureContent.FILM, r.content)
        assertTrue(r.conflict!!.contains("keyword"))
    }

    @Test fun `animation keywords decide only when genres are missing`() {
        assertEquals(PictureContent.ANIMATION, classify("x.mkv", keywords = listOf("computer animation")).content)
        assertEquals(PictureContent.FILM, classify("x.mkv", listOf("Drama"), keywords = listOf("computer animation")).content)
    }

    @Test fun `false-positive anime words are ignored`() {
        // "animal" must not match the word "anime"; a known title alone never decides.
        assertEquals(PictureClassification.SAFE_FALLBACK, classify("Animal.Kingdom.2010.mkv"))
        val known = classify("Akira.Live.Concert.2019.mkv")
        assertEquals(PictureEvidenceSource.FALLBACK, known.source)
        assertNotNull(known.conflict)
    }

    @Test fun `incomplete metadata is reported honestly`() {
        val matchedNoGenres = classify("x.mkv", type = "movie", id = 42)
        assertEquals(PictureEvidenceSource.FALLBACK, matchedNoGenres.source)
        assertEquals("library match has no genres yet", matchedNoGenres.reason)
        assertEquals("no library match yet", classify("Your.Name.mkv").reason)
        // Missing Animation metadata is not proof of live action: no genres means fallback.
        assertTrue(matchedNoGenres.conservative)
    }

    @Test fun `episode keeps its own choice and explicit Auto over a series choice`() {
        assertEquals(PictureContent.ANIME to PictureContent.ANIME,
            PictureSeriesPolicy.resolve(PictureContent.AUTO, explicitAuto = false, series = PictureContent.ANIME))
        assertEquals(PictureContent.AUTO to null,
            PictureSeriesPolicy.resolve(PictureContent.AUTO, explicitAuto = true, series = PictureContent.ANIME))
        assertEquals(PictureContent.FILM to null,
            PictureSeriesPolicy.resolve(PictureContent.FILM, explicitAuto = false, series = PictureContent.ANIME))
        assertEquals(PictureContent.AUTO to null,
            PictureSeriesPolicy.resolve(PictureContent.AUTO, explicitAuto = false, series = null))
    }

    @Test fun `inherited series choice is saved as follow-the-series, own choices are kept`() {
        assertEquals(PictureContent.AUTO, PictureSeriesPolicy.contentToSave(PictureContent.ANIME, inherited = PictureContent.ANIME))
        assertEquals(PictureContent.FILM, PictureSeriesPolicy.contentToSave(PictureContent.FILM, inherited = PictureContent.ANIME))
        assertEquals(PictureContent.ANIME, PictureSeriesPolicy.contentToSave(PictureContent.ANIME, inherited = null))
    }

    @Test fun `series choices are labelled as such and never overruled`() {
        assertEquals("Anime · Series choice", pictureProfileLine(PictureClassification.series(PictureContent.ANIME)))
        val series = PictureClassification.series(PictureContent.ANIME)
        assertEquals(series, PictureClassificationCombiner.combine(series, null))
        assertNull(series.conflict)
    }

    @Test fun `release name plus a positive visual verdict keeps provenance and never unlocks Anime4K`() {
        val filenameOnly = classify("[SubsPlease] Show - 01 (1080p).mkv")
        assertEquals(PictureEvidenceSource.FILENAME, filenameOnly.source)
        for (confidence in PictureConfidence.values()) {
            val visual = com.sole.cinevault.picture.visual.VisualVerdict(
                PictureContent.ANIME, confidence, 6, 0, mapOf(PictureContent.ANIME to 6), "6 of 6 frames agree")
            val combined = PictureClassificationCombiner.combine(filenameOnly, visual)
            assertEquals(PictureContent.ANIME, combined.content)
            assertEquals("$confidence", PictureEvidenceSource.FILENAME, combined.source)
            assertEquals("$confidence", PictureConfidence.MEDIUM, combined.confidence)
            assertFalse("$confidence", combined.heavyAnimeEligible)
        }
        // Reliable library evidence, or an explicit choice, still can.
        val library = classify("Show - 01.mkv", listOf("Animation"), "tv", 5, "ja")
        val agreeing = com.sole.cinevault.picture.visual.VisualVerdict(
            PictureContent.ANIME, PictureConfidence.MEDIUM, 6, 0, emptyMap(), "x")
        assertTrue(PictureClassificationCombiner.combine(library, agreeing).heavyAnimeEligible)
        assertTrue(PictureClassificationCombiner.combine(PictureClassification.manual(PictureContent.ANIME), agreeing).heavyAnimeEligible)
    }

    @Test fun `experimental visual detection stays off by default`() {
        assertFalse(com.sole.cinevault.picture.visual.PictureVisualGate.DEFAULT_ENABLED)
    }
}
