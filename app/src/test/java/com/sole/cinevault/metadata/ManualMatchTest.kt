package com.sole.cinevault.metadata

import com.sole.cinevault.VideoWithMetadata
import com.sole.cinevault.library.VideoFile
import org.junit.Assert.assertEquals
import org.junit.Test

class ManualMatchTest {
    private fun item(type: String = "movie", subtitle: String = "S01E01 • ") = VideoWithMetadata(
        video = VideoFile(name = "Redline - E01 (Dub).mp4", path = "/m/Redline - E01 (Dub).mp4"),
        title = "Redline - E01 (Dub)", subtitle = subtitle, posterUrl = null, backdropUrl = "old-back",
        overview = null, rating = null, type = type,
    )

    @Test
    fun theChosenMatchReplacesTheAutomaticOne() {
        val manual = ManualMatch(
            videoPath = "/m/Redline - E01 (Dub).mp4", fileName = "Redline - E01 (Dub).mp4", tmdbId = 42,
            type = "movie", title = "Redline", subtitle = "2009", posterUrl = "poster", backdropUrl = null,
            overview = "A race.", rating = 7.1, imdbRating = "7.4", rottenTomatoesRating = null,
        )
        val result = applyManualMatchTo(item(), manual)
        assertEquals(42, result.tmdbId)
        assertEquals("Redline", result.title)
        assertEquals("2009", result.subtitle)
        assertEquals("poster", result.posterUrl)
        // Nothing chosen for the backdrop: what was there stays.
        assertEquals("old-back", result.backdropUrl)
        assertEquals("7.4", result.imdbRating)
    }

    @Test
    fun aSeriesChoiceKeepsEachEpisodesOwnSubtitle() {
        val manual = ManualMatch(
            videoPath = "p", fileName = "f", tmdbId = 7, type = "tv", title = "Overlord", subtitle = null,
            posterUrl = "p", backdropUrl = "b", overview = null, rating = null, imdbRating = null,
            rottenTomatoesRating = null,
        )
        val result = applyManualMatchTo(item(type = "tv", subtitle = "S01E03 • Battle"), manual)
        assertEquals("tv", result.type)
        assertEquals("Overlord", result.title)
        assertEquals("S01E03 • Battle", result.subtitle)
    }
}
