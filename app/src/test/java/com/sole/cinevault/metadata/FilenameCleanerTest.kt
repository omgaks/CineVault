package com.sole.cinevault.metadata

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FilenameCleanerTest {
    @Test
    fun numberLedTitleKeepsTitleNumberAndUsesReleaseYear() {
        val filename = "2001.A.Space.Odyssey.1968.1080p.BluRay.mkv"
        assertEquals("2001 A Space Odyssey", tmdbMovieSearchQuery(filename))
        assertEquals("1968", extractYearHint(filename))
    }

    @Test
    fun sequelNumberIsNotMistakenForReleaseYear() {
        val filename = "Blade.Runner.2049.2017.2160p.mkv"
        assertEquals("Blade Runner 2049", tmdbMovieSearchQuery(filename))
        assertEquals("2017", extractYearHint(filename))
    }

    @Test
    fun singleLeadingYearRemainsPartOfTitle() {
        assertEquals("1917", tmdbMovieSearchQuery("1917.mkv"))
        assertNull(extractYearHint("1917.mkv"))
    }

    @Test
    fun dubTagAndLoneEpisodeMarkerAreNotPartOfAFilmTitle() {
        assertEquals("Redline", cleanMovieFilename("Redline - E01 (Dub).mp4"))
        assertEquals("Overlord The Sacred Kingdom", cleanMovieFilename("Overlord The Sacred Kingdom - E01 (Dub).mp4"))
        assertEquals(
            "Chainsaw Man The Movie Reze Arc",
            cleanMovieFilename("Chainsaw Man the Movie Reze Arc - E01 (Dub).mp4"),
        )
    }

    @Test
    fun filmNameVariantsDropTheMovieWords() {
        val variants = movieQueryVariants("Chainsaw Man The Movie Reze Arc")
        assertEquals("Chainsaw Man The Movie Reze Arc", variants.first())
        assertTrue(variants.contains("Chainsaw Man Reze Arc"))
        assertEquals(listOf("Redline"), movieQueryVariants("Redline"))
    }

    @Test
    fun theBestResemblingShowIsPickedNotJustTheFirstResult() {
        fun show(id: Int, name: String) = TmdbTvShow(id, name, null, null, null, null, null)
        val results = listOf(show(1, "Something Else Entirely"), show(2, "Spare Me, Great Lord!"))
        assertEquals(2, selectBestTvMatch(results, "Spare Me Great Lord")!!.id)
        // Nothing resembles the query: TMDB's own order is kept.
        assertEquals(1, selectBestTvMatch(listOf(show(1, "Alpha"), show(2, "Beta")), "Zzz Qqq")!!.id)
        assertEquals(null, selectBestTvMatch(emptyList(), "x"))
    }
}
